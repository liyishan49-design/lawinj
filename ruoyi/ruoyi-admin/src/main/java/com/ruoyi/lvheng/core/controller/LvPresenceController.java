package com.ruoyi.lvheng.core.controller;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.lvheng.core.domain.LvPresence;
import com.ruoyi.lvheng.core.mapper.LvAuditLogMapper;
import com.ruoyi.lvheng.core.service.LvPresenceService;
import com.ruoyi.lvheng.core.util.LvJson;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.lvheng.core.domain.LvAuditLog;

/**
 * 成员在岗状态
 * POST   /lv/presence/ping      心跳（前端每 5 分钟一次，15 分钟内算在所）
 * GET    /lv/presence/me        我的真实状态
 * PUT    /lv/presence/me        设置手动状态 {state,note,until,isPublic}
 * DELETE /lv/presence/me        清除手动状态，回到自动
 * GET    /lv/presence/board     成员看板（脱敏后）
 * GET    /lv/presence/summary   聚合数量
 * GET    /lv/presence/labels    状态叫法
 * PUT    /lv/presence/labels    改叫法（所主任）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/presence")
public class LvPresenceController extends BaseController
{
    private static final String LABELS_KEY = "lv.presence.labels";

    @Autowired
    private LvPresenceService presenceService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private LvAuditLogMapper auditLogMapper;

    /** 心跳 */
    @PostMapping("/ping")
    public AjaxResult ping()
    {
        LvPresence row = presenceService.ping(getUserId(), nickName());
        return AjaxResult.success("ok", meView(row));
    }

    /** 我的状态 */
    @GetMapping("/me")
    public AjaxResult me()
    {
        LvPresence row = presenceService.ping(getUserId(), nickName());
        return AjaxResult.success(meView(row));
    }

    /** 设置手动状态 */
    @PutMapping("/me")
    public AjaxResult setMe(@RequestBody Map<String, Object> body)
    {
        String state = LvJson.str(body.get("state"));
        if (!presenceService.validState(state))
        {
            return AjaxResult.error("状态不合法");
        }
        String note = LvJson.str(body.get("note"));
        if (note != null && note.length() > 40)
        {
            note = note.substring(0, 40);
        }
        Date until = parseTime(body.get("until"));
        Integer isPublic = LvJson.integer(body.get("isPublic"));
        LvPresence row = presenceService.setManual(getUserId(), nickName(), state, note, until, isPublic);
        audit("presence.set", "设置状态为 " + state + (note == null ? "" : "（" + note + "）"));
        return AjaxResult.success("已更新", meView(row));
    }

    /** 清除手动状态 */
    @DeleteMapping("/me")
    public AjaxResult clearMe()
    {
        LvPresence row = presenceService.clearManual(getUserId(), nickName());
        audit("presence.clear", "清除手动状态");
        return AjaxResult.success("已恢复自动", meView(row));
    }

    /** 成员看板 */
    @GetMapping("/board")
    public AjaxResult board()
    {
        Map<String, String> labels = labels();
        List<LvPresence> rows = presenceService.board(getUserId(), isAdmin(), labels);
        return AjaxResult.success(rows);
    }

    /** 聚合统计 */
    @GetMapping("/summary")
    public AjaxResult summary()
    {
        return AjaxResult.success(presenceService.summary(labels()));
    }

    /** 状态叫法 */
    @GetMapping("/labels")
    public AjaxResult getLabels()
    {
        return AjaxResult.success(labels());
    }

    /** 改叫法（只改显示名，不改状态值） */
    @PutMapping("/labels")
    public AjaxResult setLabels(@RequestBody Map<String, Object> body)
    {
        if (!isAdmin())
        {
            return AjaxResult.error("只有所主任可以改状态叫法");
        }
        Map<String, String> merged = presenceService.defaultLabels();
        for (String key : merged.keySet())
        {
            String v = LvJson.str(body.get(key));
            if (StringUtils.isNotEmpty(v))
            {
                merged.put(key, v.length() > 8 ? v.substring(0, 8) : v);
            }
        }
        String json = LvJson.toJson(merged);
        try
        {
            com.ruoyi.system.domain.SysConfig cfg = null;
            List<com.ruoyi.system.domain.SysConfig> all = configService
                    .selectConfigList(new com.ruoyi.system.domain.SysConfig());
            for (com.ruoyi.system.domain.SysConfig one : all)
            {
                if (LABELS_KEY.equals(one.getConfigKey()))
                {
                    cfg = one;
                    break;
                }
            }
            if (cfg == null)
            {
                cfg = new com.ruoyi.system.domain.SysConfig();
                cfg.setConfigName("成员状态叫法");
                cfg.setConfigKey(LABELS_KEY);
                cfg.setConfigValue(json);
                cfg.setConfigType("N");
                cfg.setRemark("成员在岗状态的显示名称（JSON）");
                configService.insertConfig(cfg);
            }
            else
            {
                cfg.setConfigValue(json);
                configService.updateConfig(cfg);
            }
            configService.resetConfigCache();
            audit("presence.labels", "改状态叫法");
            return AjaxResult.success("已保存", merged);
        }
        catch (Exception e)
        {
            return AjaxResult.error("保存失败：" + e.getMessage());
        }
    }

    // ---------- 内部工具 ----------

    private Map<String, Object> meView(LvPresence row)
    {
        Map<String, String> labels = labels();
        Date now = new Date();
        String real = presenceService.resolve(row, now);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("userId", getUserId());
        res.put("state", real);
        res.put("label", labels.getOrDefault(real, real));
        res.put("source", row.getSource());
        res.put("note", row.getNote());
        res.put("until", row.getUntil());
        res.put("isPublic", row.getIsPublic());
        res.put("lastPing", row.getLastPing());
        res.put("labels", labels);
        return res;
    }

    private Map<String, String> labels()
    {
        Map<String, String> merged = presenceService.defaultLabels();
        try
        {
            String raw = configService.selectConfigByKey(LABELS_KEY);
            Map<String, Object> parsed = LvJson.toMap(raw);
            for (Map.Entry<String, Object> e : parsed.entrySet())
            {
                if (merged.containsKey(e.getKey()) && e.getValue() != null)
                {
                    merged.put(e.getKey(), String.valueOf(e.getValue()));
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return merged;
    }

    private Date parseTime(Object v)
    {
        String s = v == null ? null : String.valueOf(v).trim();
        if (StringUtils.isEmpty(s))
        {
            return null;
        }
        try
        {
            if (s.length() == 10)
            {
                return new SimpleDateFormat("yyyy-MM-dd").parse(s + " 23:59:59");
            }
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(s.replace('T', ' '));
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private String nickName()
    {
        try
        {
            SysUser user = getLoginUser().getUser();
            return user == null || user.getNickName() == null ? "system" : user.getNickName();
        }
        catch (Exception e)
        {
            return "system";
        }
    }

    /** 超管 + 所主任（roleKey = firmAdmin）都可改成员状态叫法 */
    private boolean isAdmin()
    {
        try
        {
            SysUser user = getLoginUser().getUser();
            if (user == null)
            {
                return false;
            }
            if (user.isAdmin())
            {
                return true;
            }
            if (user.getRoles() != null)
            {
                for (com.ruoyi.common.core.domain.entity.SysRole role : user.getRoles())
                {
                    String key = role.getRoleKey();
                    if ("firmAdmin".equals(key) || "finance".equals(key))
                    {
                        return true;
                    }
                }
            }
            return false;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private void audit(String action, String detail)
    {
        try
        {
            com.ruoyi.lvheng.core.domain.LvAuditLog log = new com.ruoyi.lvheng.core.domain.LvAuditLog();
            log.setUserId(getUserId());
            log.setAction(action);
            log.setTarget("presence");
            log.setResult(detail);
            log.setCreateTime(new Date());
            auditLogMapper.insertAuditLog(log);
        }
        catch (Exception ignored)
        {
        }
    }
}
