package com.ruoyi.lvheng.core.service;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.lvheng.core.domain.LvLicense;
import com.ruoyi.lvheng.core.mapper.LvLicenseMapper;
import com.ruoyi.lvheng.core.util.LvJson;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.lvheng.core.service.LvSeatPolicy;

/**
 * 律衡软件授权：机器码、.lic 校验、试用期与只读状态。
 *
 * 三种模式：
 *   licensed —— 已导入授权且未到期（readonly = false）
 *   trial    —— 未导入授权，试用 30 天内（readonly = false，席位按 3 算）
 *   expired  —— 试用满 30 天，或授权已过期（readonly = true，写操作被拦截）
 *
 * 机器码算法（与 tools/license/keygen.py 保持一致）：
 *   输入串 = 主机名(小写) + "|" + 非回环网卡 MAC(大写十六进制无分隔符，排序后逗号连接) + "|" + PROCESSOR_IDENTIFIER
 *   SHA-256 十六进制大写前 16 位，每 4 位加连字符，形如 ABCD-EFGH-IJKL-MNOP。
 *   因为插拔网线/切换 Wi-Fi 会改变网卡集合，服务端额外生成「候选集合」：
 *   每个单独 MAC 各算一份 + 全部 MAC 合算一份，导入时命中任一候选即算本机授权。
 *
 * @author lvheng
 */
@Service
public class LvLicenseService
{
    /** 签名密钥，必须与 tools/license/keygen.py 中的 SECRET 完全一致。
     *  生产环境从环境变量 LVHENG_LICENSE_SECRET 或配置 lvheng.license.secret 覆盖；
     *  默认值保留旧密钥以兼容已签发的授权文件。 */
    private static String LICENSE_SECRET = ""; // set via env LVHENG_LICENSE_SECRET

    @Value("${lvheng.license.secret:}")
    public void setLicenseSecret(String v)
    {
        if (v != null && !v.isBlank())
        {
            LICENSE_SECRET = v.trim();
        }
    }

    private static String licenseSecret()
    {
        String env = System.getenv("LVHENG_LICENSE_SECRET");
        return (env == null || env.isBlank()) ? LICENSE_SECRET : env.trim();
    }

    /** 试用开始时间在 sys_config 里的键 */
    public static final String TRIAL_KEY = "lv.license.trial_start";

    /** 试用天数 */
    public static final int TRIAL_DAYS = 30;

    /** 试用席位上限 */
    public static final int TRIAL_SEATS = 3;

    /** 站点授权：不绑机器 */
    public static final String ANY_MACHINE = "*";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 机器码缓存时间（毫秒）：网卡变化后最多 1 分钟自动刷新 */
    private static final long MACHINE_TTL_MS = 60_000L;

    private static volatile String machineCache = null;
    private static volatile List<String> candidatesCache = null;
    private static volatile long machineCacheAt = 0L;

    @Autowired
    private LvLicenseMapper licenseMapper;

    @Autowired
    private ISysConfigService configService;

    // ------------------------------------------------------------------
    // 机器码
    // ------------------------------------------------------------------

    /** 本机机器码（全部网卡合算的那一份），形如 ABCD-EFGH-IJKL-MNOP */
    public String machineCode()
    {
        ensureMachineCache();
        return machineCache == null ? "" : machineCache;
    }

    /** 机器码候选集合：全部 MAC 合算 1 份 + 每个单独 MAC 各 1 份 */
    public List<String> candidates()
    {
        ensureMachineCache();
        return candidatesCache == null ? new ArrayList<String>() : new ArrayList<String>(candidatesCache);
    }

    /** license 里的 machine 是否匹配本机（* 表示不绑机器） */
    public boolean machineMatches(String machine)
    {
        if (StringUtils.isEmpty(machine))
        {
            return false;
        }
        String m = machine.trim();
        if (ANY_MACHINE.equals(m))
        {
            return true;
        }
        for (String c : candidates())
        {
            if (c.equalsIgnoreCase(m))
            {
                return true;
            }
        }
        return false;
    }

    private void ensureMachineCache()
    {
        if (machineCache != null && System.currentTimeMillis() - machineCacheAt < MACHINE_TTL_MS)
        {
            return;
        }
        synchronized (LvLicenseService.class)
        {
            if (machineCache != null && System.currentTimeMillis() - machineCacheAt < MACHINE_TTL_MS)
            {
                return;
            }
            String host = hostName();
            List<String> macs = macAddresses();
            String processor = processorIdentifier();
            String combined = hash16(host + "|" + String.join(",", macs) + "|" + processor);
            LinkedHashSet<String> set = new LinkedHashSet<String>();
            set.add(combined);
            for (String mac : macs)
            {
                set.add(hash16(host + "|" + mac + "|" + processor));
            }
            machineCache = combined;
            candidatesCache = new ArrayList<String>(set);
            machineCacheAt = System.currentTimeMillis();
        }
    }

    private String hostName()
    {
        String host = "";
        try
        {
            host = InetAddress.getLocalHost().getHostName();
        }
        catch (Exception ignored)
        {
        }
        if (StringUtils.isEmpty(host))
        {
            host = System.getenv("COMPUTERNAME");
        }
        if (host == null)
        {
            host = "";
        }
        return host.trim().toLowerCase(Locale.ROOT);
    }

    private List<String> macAddresses()
    {
        List<String> macs = new ArrayList<String>();
        try
        {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements())
            {
                NetworkInterface ni = nis.nextElement();
                if (ni == null || ni.isLoopback() || !ni.isUp())
                {
                    continue;
                }
                byte[] addr = ni.getHardwareAddress();
                if (addr == null || addr.length < 6)
                {
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                for (byte b : addr)
                {
                    sb.append(String.format("%02X", b & 0xFF));
                }
                macs.add(sb.toString());
            }
        }
        catch (Exception ignored)
        {
        }
        Collections.sort(macs);
        return macs;
    }

    private String processorIdentifier()
    {
        String v = System.getenv("PROCESSOR_IDENTIFIER");
        return v == null ? "" : v;
    }

    /** SHA-256 十六进制大写前 16 位，按 4 位分组 */
    private static String hash16(String input)
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest)
            {
                sb.append(String.format("%02X", b & 0xFF));
            }
            String hex = sb.substring(0, 16);
            return hex.substring(0, 4) + "-" + hex.substring(4, 8) + "-" + hex.substring(8, 12) + "-"
                    + hex.substring(12, 16);
        }
        catch (Exception e)
        {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // 签名
    // ------------------------------------------------------------------

    /**
     * 签名串 = v|customer|machine|seats|edition|issued|expire|features（features 按原顺序逗号连接，空数组为空串）
     * 返回值 = HMAC-SHA256(签名串, SECRET) 的小写十六进制
     */
    public static String sign(int v, String customer, String machine, int seats, String edition, String issued,
            String expire, List<String> features)
    {
        String featureText = features == null ? "" : String.join(",", features);
        String payload = v + "|" + nvl(customer) + "|" + nvl(machine) + "|" + seats + "|" + nvl(edition) + "|"
                + nvl(issued) + "|" + nvl(expire) + "|" + featureText;
        try
        {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(licenseSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : out)
            {
                sb.append(String.format("%02x", b & 0xFF));
            }
            return sb.toString();
        }
        catch (Exception e)
        {
            throw new ServiceException("授权签名计算失败：" + e.getMessage(), 500);
        }
    }

    // ------------------------------------------------------------------
    // 授权状态
    // ------------------------------------------------------------------

    /**
     * GET /lv/license 返回的状态 DTO。
     * 前端顶部横幅只认 mode 与 readonly 两个字段，其余用于展示。
     */
    public Map<String, Object> status()
    {
        Map<String, Object> dto = new LinkedHashMap<String, Object>();
        int used = usedSeats();
        String trialStart = ensureTrialStart();
        LocalDateTime trialStartTime = parseDateTime(trialStart);
        if (trialStartTime == null)
        {
            trialStartTime = LocalDateTime.now();
        }
        LocalDateTime now = LocalDateTime.now();
        long elapsed = Duration.between(trialStartTime, now).toDays();
        if (elapsed < 0)
        {
            elapsed = 0;
        }
        boolean trialExpired = !now.isBefore(trialStartTime.plusDays(TRIAL_DAYS));
        int trialDaysLeft = (int) Math.max(0L, TRIAL_DAYS - elapsed);

        LvLicense lic = selectSafe();
        if (lic != null && StringUtils.isNotEmpty(lic.getMachine()))
        {
            LocalDate expire = parseDate(lic.getExpire());
            boolean expired = expire == null || expire.isBefore(LocalDate.now());
            long daysLeft = expire == null ? 0L : ChronoUnit.DAYS.between(LocalDate.now(), expire);

            dto.put("mode", expired ? "expired" : "licensed");
            dto.put("customer", nvl(lic.getCustomer()));
            dto.put("edition", nvl(lic.getEdition()));
            dto.put("seats", lic.getSeats() == null ? 0 : lic.getSeats().intValue());
            dto.put("used", used);
            dto.put("expire", nvl(lic.getExpire()));
            dto.put("daysLeft", daysLeft);
            dto.put("machine", machineCode());
            dto.put("features", splitFeatures(lic.getFeatures()));
            dto.put("trialStart", trialStart);
            dto.put("trialDaysLeft", trialDaysLeft);
            dto.put("readonly", expired);
            if (expired)
            {
                dto.put("message", expire == null ? "授权文件格式不对（到期日缺失或非法）"
                        : "授权已于 " + lic.getExpire() + " 到期");
            }
            else
            {
                dto.put("message", "授权有效，剩 " + daysLeft + " 天");
            }
            return dto;
        }

        dto.put("mode", trialExpired ? "expired" : "trial");
        dto.put("customer", "试用版");
        dto.put("edition", "trial");
        dto.put("seats", TRIAL_SEATS);
        dto.put("used", used);
        dto.put("expire", "");
        dto.put("daysLeft", 0L);
        dto.put("machine", machineCode());
        dto.put("features", new ArrayList<String>());
        dto.put("trialStart", trialStart);
        dto.put("trialDaysLeft", trialDaysLeft);
        dto.put("readonly", trialExpired);
        dto.put("message", trialExpired ? "试用已到期（30 天试用期已用完），请导入授权文件"
                : "试用中，剩 " + trialDaysLeft + " 天（最多 " + TRIAL_SEATS + " 个席位）");
        return dto;
    }

    /** 拦截器用的轻量状态：是否只读 / 席位上上限 / 已用席位 */
    public GuardState guardState()
    {
        GuardState state = new GuardState();
        state.used = usedSeats();
        LvLicense lic = selectSafe();
        if (lic != null && StringUtils.isNotEmpty(lic.getMachine()))
        {
            LocalDate expire = parseDate(lic.getExpire());
            state.seats = lic.getSeats() == null ? 0 : lic.getSeats().intValue();
            state.readonly = expire == null || expire.isBefore(LocalDate.now());
        }
        else
        {
            state.seats = TRIAL_SEATS;
            state.readonly = trialExpired();
        }
        return state;
    }

    /** 试用是否已满 30 天 */
    public boolean trialExpired()
    {
        LocalDateTime start = parseDateTime(ensureTrialStart());
        if (start == null)
        {
            start = LocalDateTime.now();
        }
        return !LocalDateTime.now().isBefore(start.plusDays(TRIAL_DAYS));
    }

    /** 已用席位：sys_user 中未删除且启用的账号数 */
    public int usedSeats()
    {
        try
        {
            return licenseMapper.countActiveUsers();
        }
        catch (Exception e)
        {
            return 0;
        }
    }

    /** 该账号现在是不是启用状态（已经占着席位） */
    public boolean occupiesSeat(Long userId)
    {
        if (userId == null)
        {
            return false;
        }
        try
        {
            return licenseMapper.countActiveUser(userId) > 0;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    /**
     * 登录发 token 之前调用。超出席位抛 ServiceException，文案直接给登录页。
     * admin 不查名次，避免席位统计异常时把超级管理员关在外面。
     */
    public void assertLoginAllowed(Long userId, String userName)
    {
        if (LvSeatPolicy.isAdminAccount(userId, userName))
        {
            return;
        }
        GuardState state = guardState();
        int rank;
        try
        {
            rank = licenseMapper.rankOfActiveUser(userId);
        }
        catch (Exception e)
        {
            throw new ServiceException("席位校验暂时不可用，请稍后重试或联系管理员。");
        }
        if (!LvSeatPolicy.admitsLogin(userId, userName, rank, state.seats))
        {
            throw new ServiceException(LvSeatPolicy.loginDeniedMessage(state.used, state.seats));
        }
    }

    // ------------------------------------------------------------------
    // .lic 解析 / 导入 / 清除
    // ------------------------------------------------------------------

    /**
     * 校验 .lic 文本（顺序：JSON 能解析 → v==1 → 签名匹配 → 机器码匹配 → 未到期）。
     * 任一失败抛 ServiceException，消息直接给用户看。
     */
    public LvLicense parseAndVerify(String text)
    {
        if (StringUtils.isEmpty(text))
        {
            throw new ServiceException("授权文件格式不对（内容为空）", 500);
        }
        String raw = stripBom(text).trim();
        JSONObject obj;
        try
        {
            obj = JSON.parseObject(raw);
        }
        catch (Exception e)
        {
            throw new ServiceException("授权文件格式不对", 500);
        }
        if (obj == null)
        {
            throw new ServiceException("授权文件格式不对", 500);
        }

        Integer v = LvJson.integer(obj.get("v"));
        if (v == null || v.intValue() != 1)
        {
            throw new ServiceException("授权文件格式不对（版本号 v 必须为 1）", 500);
        }

        String customer = LvJson.str(obj.get("customer"));
        String machine = LvJson.str(obj.get("machine"));
        Integer seats = LvJson.integer(obj.get("seats"));
        String edition = LvJson.str(obj.get("edition"));
        String issued = LvJson.str(obj.get("issued"));
        String expire = LvJson.str(obj.get("expire"));
        String sig = LvJson.str(obj.get("sig"));
        List<String> features = parseFeatures(obj.get("features"));

        if (StringUtils.isEmpty(machine) || seats == null || seats.intValue() < 1 || StringUtils.isEmpty(expire)
                || StringUtils.isEmpty(issued) || StringUtils.isEmpty(sig))
        {
            throw new ServiceException("授权文件格式不对（缺少 machine/seats/issued/expire/sig 字段）", 500);
        }
        if (parseDate(issued) == null || parseDate(expire) == null)
        {
            throw new ServiceException("授权文件格式不对（签发/到期日期应为 yyyy-MM-dd）", 500);
        }

        String expected = sign(v.intValue(), customer, machine, seats.intValue(), edition, issued, expire, features);
        if (!expected.equalsIgnoreCase(sig))
        {
            throw new ServiceException("授权文件签名不对，可能被改过", 500);
        }

        if (!machineMatches(machine))
        {
            throw new ServiceException("这份授权不是给这台机器的（本机机器码 " + machineCode() + "）", 500);
        }

        LocalDate expireDate = parseDate(expire);
        if (expireDate.isBefore(LocalDate.now()))
        {
            throw new ServiceException("授权已于 " + expire + " 到期", 500);
        }

        LvLicense lic = new LvLicense();
        lic.setId(Long.valueOf(1L));
        lic.setCustomer(customer == null ? "" : customer);
        lic.setMachine(machine);
        lic.setSeats(seats);
        lic.setEdition(edition == null ? "" : edition);
        lic.setFeatures(String.join(",", features));
        lic.setIssued(issued);
        lic.setExpire(expire);
        lic.setSig(sig);
        lic.setRawText(raw);
        return lic;
    }

    /** 校验通过后写入（upsert 单行） */
    public LvLicense importLicense(String text)
    {
        LvLicense lic = parseAndVerify(text);
        Date now = new Date();
        LvLicense existing = selectSafe();
        lic.setCreateTime(existing != null && existing.getCreateTime() != null ? existing.getCreateTime() : now);
        lic.setUpdateTime(now);
        licenseMapper.upsert(lic);
        return lic;
    }

    /** 清空授权，回到试用 */
    public void removeLicense()
    {
        licenseMapper.deleteOne();
    }

    // ------------------------------------------------------------------
    // 试用开始时间（存 sys_config）
    // ------------------------------------------------------------------

    /** 首次查询时写入试用开始时间；已有则原样返回 */
    public String ensureTrialStart()
    {
        try
        {
            String v = configService.selectConfigByKey(TRIAL_KEY);
            if (StringUtils.isNotEmpty(v))
            {
                return v.trim();
            }
        }
        catch (Exception ignored)
        {
        }
        String now = LocalDateTime.now().format(DATETIME_FMT);
        try
        {
            SysConfig cfg = new SysConfig();
            cfg.setConfigName("授权试用开始时间");
            cfg.setConfigKey(TRIAL_KEY);
            cfg.setConfigValue(now);
            cfg.setConfigType("N");
            cfg.setCreateBy("system");
            cfg.setRemark("LawinJ 软件授权试用开始时间（首次查询授权状态时自动写入，勿删）");
            configService.insertConfig(cfg);
            configService.resetConfigCache();
        }
        catch (Exception e)
        {
            // 并发首次访问可能撞唯一键：重读一次，仍拿不到就返回本次时间（仅影响展示）
            try
            {
                String v = configService.selectConfigByKey(TRIAL_KEY);
                if (StringUtils.isNotEmpty(v))
                {
                    return v.trim();
                }
            }
            catch (Exception ignored)
            {
            }
        }
        return now;
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    private LvLicense selectSafe()
    {
        try
        {
            return licenseMapper.selectOne();
        }
        catch (Exception e)
        {
            // 表还没建/库暂不可用时按「未导入授权」处理，不让整个 /lv/** 全挂
            return null;
        }
    }

    private static List<String> parseFeatures(Object value)
    {
        List<String> list = new ArrayList<String>();
        if (value == null)
        {
            return list;
        }
        if (value instanceof List)
        {
            for (Object one : (List<?>) value)
            {
                String s = LvJson.str(one);
                if (s != null)
                {
                    list.add(s);
                }
            }
            return list;
        }
        String s = LvJson.str(value);
        if (s != null)
        {
            for (String one : s.split(","))
            {
                String t = one.trim();
                if (!t.isEmpty())
                {
                    list.add(t);
                }
            }
        }
        return list;
    }

    private static List<String> splitFeatures(String features)
    {
        List<String> list = new ArrayList<String>();
        if (StringUtils.isEmpty(features))
        {
            return list;
        }
        for (String one : features.split(","))
        {
            String t = one.trim();
            if (!t.isEmpty())
            {
                list.add(t);
            }
        }
        return list;
    }

    private static LocalDate parseDate(String value)
    {
        if (StringUtils.isEmpty(value))
        {
            return null;
        }
        try
        {
            return LocalDate.parse(value.trim(), DATE_FMT);
        }
        catch (DateTimeParseException e)
        {
            return null;
        }
    }

    private static LocalDateTime parseDateTime(String value)
    {
        if (StringUtils.isEmpty(value))
        {
            return null;
        }
        try
        {
            return LocalDateTime.parse(value.trim(), DATETIME_FMT);
        }
        catch (DateTimeParseException e)
        {
            return null;
        }
    }

    private static String stripBom(String text)
    {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF')
        {
            return text.substring(1);
        }
        return text;
    }

    private static String nvl(String v)
    {
        return v == null ? "" : v;
    }

    /** 拦截器使用的轻量授权状态 */
    public static class GuardState
    {
        /** 是否处于只读（试用到期 / 授权过期） */
        public boolean readonly;
        /** 席位上上限 */
        public int seats;
        /** 已用席位 */
        public int used;
    }
}
