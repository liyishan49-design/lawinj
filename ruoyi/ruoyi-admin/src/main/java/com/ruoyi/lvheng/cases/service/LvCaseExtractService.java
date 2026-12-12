package com.ruoyi.lvheng.cases.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.lvheng.cases.domain.LvCase;
import com.ruoyi.lvheng.cases.domain.LvCaseParty;
import com.ruoyi.lvheng.cases.mapper.LvCaseMapper;
import com.ruoyi.lvheng.cases.mapper.LvCasePartyMapper;
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.cases.mapper.LvExtractSettingMapper;
import com.ruoyi.lvheng.cases.mapper.LvTimelineMapper;
import com.ruoyi.lvheng.core.service.LvOcrService;

/**
 * 案件材料智能抽取：文档取词 → 规则引擎（本地离线）→ 可选大模型引擎 → 结构化案件字段。
 *
 * <p>设计原则：任何异常都不得中断流程。大模型不可用时静默降级到本地规则引擎，
 * 返回结果里带 engine / engineNote 说明实际使用的引擎与降级原因。</p>
 */
@Service
public class LvCaseExtractService
{
    private static final Logger log = LoggerFactory.getLogger(LvCaseExtractService.class);

    /** 单份材料最多保留的字符数，避免超大 PDF 拖垮内存 */
    private static final int MAX_CHARS_PER_DOC = 200_000;
    /** 送进大模型的文本上限 */
    private static final int AI_INPUT_CHARS = 12_000;

    private static final Pattern P_CASE_NO = Pattern.compile("[（(]\\s*(?:19|20)\\d{2}\\s*[）)][^\\s，。；、]{0,24}?号");
    private static final Pattern P_COURT = Pattern.compile("([\\u4e00-\\u9fa5]{2,15}(?:人民法院|仲裁委员会))");
    private static final Pattern P_PLAINTIFF = Pattern.compile("(?:原告|申请人|起诉人|上诉人)[：:\\s]*([^\\s，,。；;：:（(]{2,30})");
    private static final Pattern P_DEFENDANT = Pattern.compile("(?:被告|被申请人|被上诉人)[：:\\s]*([^\\s，,。；;：:（(]{2,30})");
    private static final Pattern P_THIRD = Pattern.compile("第三人[：:\\s]*([^\\s，,。；;：:（(]{2,30})");
    private static final Pattern P_CAUSE = Pattern.compile("案\\s*由[：:\\s]*([^\\n，。；;]{2,40})");
    private static final Pattern P_CAUSE2 = Pattern.compile("([\\u4e00-\\u9fa5]{2,10}(?:纠纷|争议))");
    private static final Pattern P_AMOUNT = Pattern.compile("([0-9][0-9，,\\.]{2,})\\s*元");
    private static final Pattern P_AMOUNT_CN = Pattern.compile("([零壹贰叁肆伍陆柒捌玖拾佰仟万亿元圆整角分]{4,})");
    private static final Pattern P_DATE = Pattern.compile("(20\\d{2})\\s*[-/年.]\\s*(\\d{1,2})\\s*[-/月.]\\s*(\\d{1,2})");

    @Autowired
    private LvOcrService ocrService;
    @Autowired
    private LvExtractSettingMapper settingMapper;
    @Autowired
    private LvCaseMapper caseMapper;
    @Autowired
    private LvCasePartyMapper partyMapper;
    @Autowired
    private LvEvidenceMapper evidenceMapper;
    @Autowired
    private LvTimelineMapper timelineMapper;

    @Value("${lvheng.file.root:D:/律衡/data/files}")
    private String fileRoot;

    /** 一份待解析材料 */
    public static class Material
    {
        public String name;
        public byte[] bytes;

        public Material(String name, byte[] bytes)
        {
            this.name = name;
            this.bytes = bytes;
        }
    }

    // ------------------------------------------------------------------ 配置

    /** 读取配置（apiKey 不回显明文，只回显是否已配置） */
    public Map<String, Object> settings()
    {
        Map<String, Object> out = new LinkedHashMap<>();
        String enabled = get("ai_enabled");
        String baseUrl = get("ai_base_url");
        String key = get("ai_api_key");
        String model = get("ai_model");
        String timeout = get("ai_timeout");
        out.put("aiEnabled", "1".equals(enabled) || "true".equalsIgnoreCase(enabled));
        out.put("aiBaseUrl", nvl(baseUrl));
        out.put("aiModel", nvl(model));
        out.put("aiTimeout", parseLong(timeout, 45L));
        out.put("apiKeyConfigured", key != null && !key.isEmpty());
        out.put("ocr", ocrService.health());
        return out;
    }

    /** 保存配置；apiKey 传空字符串表示「不改动」，传 "-" 表示清除 */
    public Map<String, Object> saveSettings(Map<String, Object> body)
    {
        if (body == null)
        {
            return settings();
        }
        Object enabled = body.get("aiEnabled");
        if (enabled != null)
        {
            boolean on = enabled instanceof Boolean ? (Boolean) enabled : "1".equals(String.valueOf(enabled)) || "true".equalsIgnoreCase(String.valueOf(enabled));
            settingMapper.upsert("ai_enabled", on ? "1" : "0");
        }
        if (body.get("aiBaseUrl") != null)
        {
            settingMapper.upsert("ai_base_url", cleanUrl(String.valueOf(body.get("aiBaseUrl"))));
        }
        if (body.get("aiModel") != null)
        {
            settingMapper.upsert("ai_model", nvl(body.get("aiModel")).trim());
        }
        if (body.get("aiTimeout") != null)
        {
            settingMapper.upsert("ai_timeout", String.valueOf(parseLong(String.valueOf(body.get("aiTimeout")), 45L)));
        }
        if (body.get("aiApiKey") != null)
        {
            String k = String.valueOf(body.get("aiApiKey")).trim();
            if ("-".equals(k))
            {
                settingMapper.upsert("ai_api_key", "");
            }
            else if (!k.isEmpty())
            {
                settingMapper.upsert("ai_api_key", k);
            }
        }
        return settings();
    }

    private String get(String k)
    {
        try
        {
            return settingMapper.selectValue(k);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    // ------------------------------------------------------------------ 抽取

    /**
     * 主入口：解析材料 → 结构化字段。
     *
     * @param materials 上传的材料
     * @param fileIds   已归档案卷文件 ID（与 materials 二选一或并用）
     * @param body      可选的本次调用覆盖参数（aiEnabled/aiBaseUrl/aiApiKey/aiModel）
     */
    public Map<String, Object> extract(List<Material> materials, List<Long> fileIds, Map<String, Object> body)
    {
        List<Map<String, Object>> sources = new ArrayList<>();
        StringBuilder merged = new StringBuilder();
        List<Material> all = new ArrayList<>();
        if (materials != null)
        {
            all.addAll(materials);
        }
        if (fileIds != null)
        {
            for (Long id : fileIds)
            {
                try
                {
                    Map<String, Object> doc = evidenceMapper.selectDocById(id);
                    if (doc == null)
                    {
                        continue;
                    }
                    Path p = resolveStored(doc);
                    if (p == null || !Files.exists(p))
                    {
                        continue;
                    }
                    all.add(new Material(nvl(doc.get("name")), Files.readAllBytes(p)));
                }
                catch (Exception e)
                {
                    log.warn("读取案卷文件失败 id={}: {}", id, e.getMessage());
                }
            }
        }

        if (all.isEmpty())
        {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("ok", false);
            err.put("message", "没有可解析的材料，请上传文件或选择已归档案卷文件");
            return err;
        }

        for (Material m : all)
        {
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("name", m.name);
            meta.put("size", m.bytes == null ? 0 : m.bytes.length);
            meta.put("ext", extOf(m.name));
            String text = "";
            String note = "";
            try
            {
                TextResult tr = textOf(m.name, m.bytes);
                text = tr.text;
                note = tr.note;
                meta.put("ocr", tr.ocr);
            }
            catch (Exception e)
            {
                note = "解析失败： " + e.getMessage();
                log.warn("解析材料失败 {}: {}", m.name, e.getMessage());
            }
            if (text != null && text.length() > MAX_CHARS_PER_DOC)
            {
                text = text.substring(0, MAX_CHARS_PER_DOC);
            }
            meta.put("chars", text == null ? 0 : text.length());
            meta.put("note", note);
            sources.add(meta);
            if (text != null && !text.trim().isEmpty())
            {
                merged.append("\n\n==== 材料：").append(m.name).append(" ====\n").append(text);
            }
        }

        String fullText = merged.toString();
        Map<String, Object> fields = ruleExtract(fullText);
        String engine = "local-rule";
        String engineNote = "本地离线规则引擎（正则 + 法律文书版式规则）";

        if (aiAllowed(body))
        {
            try
            {
                Map<String, Object> ai = aiExtract(fullText, body);
                if (ai != null && !ai.isEmpty())
                {
                    mergeFields(fields, ai);
                    engine = "llm";
                    engineNote = "AI 大模型引擎（" + nvl(resolveCfg(body).get("model")) + "）";
                }
            }
            catch (Exception e)
            {
                engineNote = "本地离线规则引擎（大模型不可用，已静默降级：" + shortMsg(e) + "）";
                log.warn("AI 抽取失败，降级到本地规则引擎: {}", e.getMessage());
            }
        }
        else
        {
            engineNote = "本地离线规则引擎（未启用大模型）";
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("engine", engine);
        out.put("engineNote", engineNote);
        out.put("fields", fields);
        out.put("keyDates", fields.remove("_keyDates"));
        out.put("snippets", snippets(fields, fullText));
        out.put("sources", sources);
        out.put("textLength", fullText.length());
        out.put("confidence", confidence(fields));
        return out;
    }

    private int confidence(Map<String, Object> f)
    {
        int hit = 0;
        String[] keys = { "caseName", "caseNo", "plaintiff", "defendant", "causeOfAction", "claimAmount", "court", "stage" };
        for (String k : keys)
        {
            Object v = f.get(k);
            if (v != null && !String.valueOf(v).isEmpty() && !"0".equals(String.valueOf(v)))
            {
                hit++;
            }
        }
        return Math.min(99, 40 + hit * 8);
    }

    /** 原文关键片段，供核对弹窗左侧展示 */
    private Map<String, Object> snippets(Map<String, Object> f, String text)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        String[] needle = { "原告", "被告", "案由", "诉讼请求", "此致", "开庭", "举证" };
        for (String n : needle)
        {
            int i = text.indexOf(n);
            if (i >= 0)
            {
                int from = Math.max(0, i - 40);
                int to = Math.min(text.length(), i + 220);
                out.put(n, text.substring(from, to).replaceAll("\\s+", " ").trim());
            }
        }
        return out;
    }

    private void mergeFields(Map<String, Object> base, Map<String, Object> ai)
    {
        for (Map.Entry<String, Object> e : ai.entrySet())
        {
            Object v = e.getValue();
            if (v == null)
            {
                continue;
            }
            if (v instanceof String && ((String) v).trim().isEmpty())
            {
                continue;
            }
            base.put(e.getKey(), v);
        }
    }

    // ------------------------------------------------------------------ 文本层

    private static class TextResult
    {
        String text = "";
        boolean ocr = false;
        String note = "";
    }

    private TextResult textOf(String name, byte[] bytes) throws Exception
    {
        TextResult r = new TextResult();
        String ext = extOf(name);
        if (bytes == null || bytes.length == 0)
        {
            r.note = "空文件";
            return r;
        }
        if ("txt".equals(ext) || "md".equals(ext) || "csv".equals(ext))
        {
            r.text = decodeText(bytes);
            return r;
        }
        if ("docx".equals(ext))
        {
            r.text = readDocx(bytes);
            return r;
        }
        if ("doc".equals(ext))
        {
            r.text = readDocLegacy(bytes);
            r.note = r.text.isEmpty() ? "旧版 .doc 建议另存为 .docx 后重新识别" : "旧版 .doc 按文本流读取，格式可能不完整";
            return r;
        }
        if ("pdf".equals(ext))
        {
            Map<String, Object> resp = ocrService.parsePdf(bytes, 150, "auto");
            r.text = collectOcrText(resp);
            r.ocr = textHasOcr(resp);
            if (!Boolean.TRUE.equals(resp.get("ok")))
            {
                r.note = nvl(resp.get("error"));
            }
            return r;
        }
        if ("jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "bmp".equals(ext) || "webp".equals(ext) || "tif".equals(ext) || "tiff".equals(ext))
        {
            Map<String, Object> resp = ocrService.parseImage(bytes);
            r.text = collectOcrText(resp);
            r.ocr = true;
            if (!Boolean.TRUE.equals(resp.get("ok")))
            {
                r.note = nvl(resp.get("error"));
            }
            return r;
        }
        // 未知类型：尽力按文本解码
        r.text = decodeText(bytes);
        r.note = "未识别的扩展名 ." + ext + "，已按纯文本尝试读取";
        return r;
    }

    private String collectOcrText(Map<String, Object> resp)
    {
        if (resp == null)
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Object pages = resp.get("pages");
        if (pages instanceof List)
        {
            for (Object o : (List<?>) pages)
            {
                if (o instanceof Map)
                {
                    Object t = ((Map<?, ?>) o).get("text");
                    if (t != null)
                    {
                        if (sb.length() > 0)
                        {
                            sb.append('\n');
                        }
                        sb.append(t);
                    }
                }
            }
        }
        if (sb.length() == 0 && resp.get("text") != null)
        {
            sb.append(resp.get("text"));
        }
        return sb.toString();
    }

    private boolean textHasOcr(Map<String, Object> resp)
    {
        Object pages = resp == null ? null : resp.get("pages");
        if (pages instanceof List)
        {
            for (Object o : (List<?>) pages)
            {
                if (o instanceof Map && "1".equals(String.valueOf(((Map<?, ?>) o).get("ocr"))))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private String readDocx(byte[] bytes) throws Exception
    {
        StringBuilder sb = new StringBuilder();
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes)))
        {
            for (XWPFParagraph p : doc.getParagraphs())
            {
                String t = p.getText();
                if (t != null && !t.trim().isEmpty())
                {
                    sb.append(t.trim()).append('\n');
                }
            }
            for (XWPFTable table : doc.getTables())
            {
                for (XWPFTableRow row : table.getRows())
                {
                    List<String> cells = new ArrayList<>();
                    for (XWPFTableCell c : row.getTableCells())
                    {
                        cells.add(c.getText() == null ? "" : c.getText().trim());
                    }
                    sb.append(String.join(" | ", cells)).append('\n');
                }
            }
        }
        return sb.toString();
    }

    /** .doc：优先 HWPF（若依赖存在），否则按文本流抽取可读中文 */
    private String readDocLegacy(byte[] bytes)
    {
        try
        {
            Class<?> clazz = Class.forName("org.apache.poi.hwpf.extractor.WordExtractor");
            Object ex = clazz.getConstructor(java.io.InputStream.class).newInstance(new ByteArrayInputStream(bytes));
            Object text = clazz.getMethod("getText").invoke(ex);
            return text == null ? "" : String.valueOf(text);
        }
        catch (Throwable ignore)
        {
            // 无 HWPF 依赖或文件损坏：退回文本流
        }
        String raw = decodeText(bytes);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++)
        {
            char c = raw.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || (c >= 0x20 && c < 0x7f) || (c >= 0x4e00 && c <= 0x9fa5) || (c >= 0x3000 && c <= 0x303f) || (c >= 0xff00 && c <= 0xffef))
            {
                sb.append(c);
            }
        }
        return sb.toString().replaceAll("[\\x00-\\x1f&&[^\\n\\r\\t]]", "").replaceAll("\\n{3,}", "\n\n").trim();
    }

    private String decodeText(byte[] bytes)
    {
        for (String cs : new String[] { "UTF-8", "GB18030" })
        {
            try
            {
                String s = new String(bytes, Charset.forName(cs));
                if (!s.contains("\uFFFD"))
                {
                    return s;
                }
            }
            catch (Exception ignore)
            {
            }
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ 规则引擎

    /** 本地离线规则引擎：中国法律文书常用版式 */
    public Map<String, Object> ruleExtract(String text)
    {
        Map<String, Object> f = new LinkedHashMap<>();
        String t = text == null ? "" : text;

        f.put("caseNo", first(P_CASE_NO, t, 0));
        String court = first(P_COURT, t, 1);
        f.put("court", court);
        String plaintiff = first(P_PLAINTIFF, t, 1);
        String defendant = first(P_DEFENDANT, t, 1);
        String third = first(P_THIRD, t, 1);
        f.put("plaintiff", plaintiff);
        f.put("defendant", defendant);
        f.put("thirdParty", third);

        String cause = first(P_CAUSE, t, 1);
        if (isBlank(cause))
        {
            cause = first(P_CAUSE2, t, 1);
        }
        if (!isBlank(cause))
        {
            cause = cause.replaceAll("^[：:\\s]+", "").trim();
        }
        f.put("causeOfAction", isBlank(cause) ? "" : cause);

        BigDecimal amount = detectAmount(t);
        f.put("claimAmount", amount == null ? null : amount.toPlainString());

        String typeCode = mapCaseType(cause, t);
        f.put("caseType", typeCode);
        f.put("caseTypeCode", typeCode);
        f.put("caseCategory", "刑事".equals(typeCode) || t.contains("刑事") || t.contains("公诉") ? "刑事" : "民事");

        f.put("stage", detectStage(t));
        f.put("caseName", buildCaseName(plaintiff, defendant, cause));
        f.put("summary", buildSummary(t));

        List<Map<String, Object>> dates = detectDates(t);
        f.put("_keyDates", dates);
        if (!dates.isEmpty())
        {
            for (Map<String, Object> d : dates)
            {
                String kind = String.valueOf(d.get("kind"));
                if ("hearing".equals(kind) && f.get("hearingDate") == null)
                {
                    f.put("hearingDate", d.get("date"));
                }
                if ("filing".equals(kind) && f.get("filingDate") == null)
                {
                    f.put("filingDate", d.get("date"));
                }
            }
        }
        return f;
    }

    private BigDecimal detectAmount(String t)
    {
        BigDecimal max = null;
        Matcher m = P_AMOUNT.matcher(t);
        int hits = 0;
        while (m.find() && hits < 40)
        {
            hits++;
            String raw = m.group(1).replaceAll("[，,]", "");
            try
            {
                BigDecimal v = new BigDecimal(raw);
                if (v.compareTo(BigDecimal.ONE) > 0 && (max == null || v.compareTo(max) > 0))
                {
                    max = v;
                }
            }
            catch (Exception ignore)
            {
            }
        }
        if (max == null)
        {
            Matcher cn = P_AMOUNT_CN.matcher(t);
            while (cn.find())
            {
                BigDecimal v = parseCnAmount(cn.group(1));
                if (v != null && (max == null || v.compareTo(max) > 0))
                {
                    max = v;
                }
            }
        }
        return max;
    }

    /** 中文大写金额转数值（支持 壹拾贰万叁仟肆佰伍拾陆元整） */
    public static BigDecimal parseCnAmount(String cn)
    {
        if (isBlank(cn))
        {
            return null;
        }
        Map<Character, Integer> digit = new LinkedHashMap<>();
        String ds = "零壹贰叁肆伍陆柒捌玖";
        for (int i = 0; i < ds.length(); i++)
        {
            digit.put(ds.charAt(i), i);
        }
        ds = "零一二三四五六七八九";
        for (int i = 0; i < ds.length(); i++)
        {
            digit.put(ds.charAt(i), i);
        }
        long total = 0;
        long section = 0;
        long number = 0;
        BigDecimal fraction = BigDecimal.ZERO;
        boolean afterDecimal = false;
        for (char c : cn.toCharArray())
        {
            if (digit.containsKey(c))
            {
                number = digit.get(c);
            }
            else if (c == '拾' || c == '十')
            {
                section += (number == 0 ? 1 : number) * 10;
                number = 0;
            }
            else if (c == '佰' || c == '百')
            {
                section += (number == 0 ? 1 : number) * 100;
                number = 0;
            }
            else if (c == '仟' || c == '千')
            {
                section += (number == 0 ? 1 : number) * 1000;
                number = 0;
            }
            else if (c == '万')
            {
                section += number;
                total += section * 10000L;
                section = 0;
                number = 0;
            }
            else if (c == '亿')
            {
                section += number;
                total = (total + section) * 100_000_000L;
                section = 0;
                number = 0;
            }
            else if (c == '元' || c == '圆')
            {
                section += number;
                total += section;
                section = 0;
                number = 0;
            }
            else if (c == '角')
            {
                fraction = fraction.add(new BigDecimal(number).divide(BigDecimal.TEN));
                number = 0;
                afterDecimal = true;
            }
            else if (c == '分')
            {
                fraction = fraction.add(new BigDecimal(number).divide(new BigDecimal(100)));
                number = 0;
                afterDecimal = true;
            }
        }
        if (!afterDecimal)
        {
            total += section + number;
        }
        BigDecimal v = BigDecimal.valueOf(total).add(fraction);
        return v.compareTo(BigDecimal.ZERO) > 0 ? v : null;
    }

    private String mapCaseType(String cause, String text)
    {
        String s = (cause == null ? "" : cause) + " " + (text == null ? "" : text);
        if (s.contains("工伤") || s.contains("伤残") || s.contains("职业病"))
        {
            return "gongshang";
        }
        if (s.contains("劳动") || s.contains("工资") || s.contains("加班") || s.contains("未签") || s.contains("经济补偿") || s.contains("违法解除"))
        {
            return "labor_arbitration";
        }
        if (s.contains("刑事") || s.contains("公诉") || s.contains("取保候审") || s.contains("辩护"))
        {
            return "criminal";
        }
        if (s.contains("执行") || s.contains("强制执行") || s.contains("被执行人"))
        {
            return "enforcement";
        }
        if (s.contains("合同") || s.contains("买卖") || s.contains("租赁") || s.contains("承揽") || s.contains("服务"))
        {
            return "commercial";
        }
        return "civil";
    }

    private String detectStage(String t)
    {
        if (t.contains("执行通知书") || t.contains("被执行人") || t.contains("强制执行"))
        {
            return "enforce";
        }
        if (t.contains("二审") || t.contains("上诉状") || t.contains("开庭传票") && t.contains("二审"))
        {
            return "appeal";
        }
        if (t.contains("开庭") || t.contains("传票") || t.contains("庭审"))
        {
            return "hearing";
        }
        if (t.contains("立案") || t.contains("受理通知书") || t.contains("举证通知书"))
        {
            return "filing";
        }
        return "intake";
    }

    private String buildCaseName(String plaintiff, String defendant, String cause)
    {
        String p = isBlank(plaintiff) ? "" : plaintiff.trim();
        String d = isBlank(defendant) ? "" : defendant.trim();
        String c = isBlank(cause) ? "" : cause.trim();
        if (!p.isEmpty() && !d.isEmpty())
        {
            StringBuilder sb = new StringBuilder(p).append("与").append(d);
            if (!c.isEmpty())
            {
                sb.append(c.startsWith("纠纷") || c.endsWith("纠纷") || c.endsWith("争议") ? "" : c);
                if (!c.endsWith("纠纷") && !c.endsWith("争议"))
                {
                    sb.append("纠纷");
                }
            }
            sb.append("案");
            return clip(sb.toString(), 120);
        }
        if (!c.isEmpty())
        {
            return clip(c + "案", 120);
        }
        return "";
    }

    private String buildSummary(String t)
    {
        if (isBlank(t))
        {
            return "";
        }
        int i = t.indexOf("诉讼请求");
        if (i < 0)
        {
            i = t.indexOf("请求");
        }
        String s = i >= 0 ? t.substring(i) : t;
        s = s.replaceAll("\\s+", " ").trim();
        return clip(s, 200);
    }

    private List<Map<String, Object>> detectDates(String t)
    {
        List<Map<String, Object>> out = new ArrayList<>();
        addDate(out, t, "开庭", "hearing", "开庭时间");
        addDate(out, t, "举证", "evidence", "举证期限届满");
        addDate(out, t, "立案", "filing", "立案日期");
        addDate(out, t, "受理", "filing", "受理日期");
        addDate(out, t, "上诉", "appeal", "上诉期截止");
        addDate(out, t, "判决", "judgment", "判决日期");
        // 兜底：文书里只出现一个日期时，作为立案日
        if (out.isEmpty())
        {
            Matcher m = P_DATE.matcher(t);
            if (m.find())
            {
                out.add(dateItem(m.group(1), m.group(2), m.group(3), "filing", "文书日期"));
            }
        }
        return out;
    }

    private void addDate(List<Map<String, Object>> out, String text, String keyword, String kind, String label)
    {
        int i = text.indexOf(keyword);
        if (i < 0)
        {
            return;
        }
        // 优先取关键字「之后」出现的日期（如「开庭时间：2026年12月20日」），没有再回看前文
        String after = text.substring(i, Math.min(text.length(), i + 120));
        String before = text.substring(Math.max(0, i - 40), i);
        Matcher m = P_DATE.matcher(after);
        boolean found = m.find();
        if (!found)
        {
            m = P_DATE.matcher(before);
            found = m.find();
        }
        if (found)
        {
            Map<String, Object> item = dateItem(m.group(1), m.group(2), m.group(3), kind, label);
            for (Map<String, Object> exist : out)
            {
                if (String.valueOf(exist.get("kind")).equals(kind) && String.valueOf(exist.get("date")).equals(item.get("date")))
                {
                    return;
                }
            }
            out.add(item);
        }
    }

    private Map<String, Object> dateItem(String y, String mo, String d, String kind, String label)
    {
        Map<String, Object> item = new LinkedHashMap<>();
        String date = String.format("%04d-%02d-%02d", Integer.parseInt(y), Integer.parseInt(mo), Integer.parseInt(d));
        item.put("date", date);
        item.put("kind", kind);
        item.put("label", label);
        item.put("selected", true);
        return item;
    }

    // ------------------------------------------------------------------ 大模型引擎

    private boolean aiAllowed(Map<String, Object> body)
    {
        Map<String, Object> cfg = resolveCfg(body);
        Object enabled = cfg.get("enabled");
        boolean on = enabled instanceof Boolean ? (Boolean) enabled : "1".equals(String.valueOf(enabled)) || "true".equalsIgnoreCase(String.valueOf(enabled));
        return on && !isBlank(String.valueOf(cfg.get("url"))) && !isBlank(String.valueOf(cfg.get("model")));
    }

    private Map<String, Object> resolveCfg(Map<String, Object> body)
    {
        Map<String, Object> cfg = new LinkedHashMap<>();
        String enabled = get("ai_enabled");
        String url = get("ai_base_url");
        String model = get("ai_model");
        String timeout = get("ai_timeout");
        String key = get("ai_api_key");
        if (body != null)
        {
            if (body.get("aiEnabled") != null)
            {
                enabled = String.valueOf(body.get("aiEnabled"));
            }
            if (body.get("aiBaseUrl") != null && !String.valueOf(body.get("aiBaseUrl")).trim().isEmpty())
            {
                url = String.valueOf(body.get("aiBaseUrl"));
            }
            if (body.get("aiModel") != null && !String.valueOf(body.get("aiModel")).trim().isEmpty())
            {
                model = String.valueOf(body.get("aiModel"));
            }
            if (body.get("aiApiKey") != null && !String.valueOf(body.get("aiApiKey")).trim().isEmpty())
            {
                key = String.valueOf(body.get("aiApiKey"));
            }
        }
        cfg.put("enabled", enabled);
        cfg.put("url", cleanUrl(url));
        cfg.put("model", nvl(model).trim());
        cfg.put("timeout", parseLong(timeout, 45L));
        cfg.put("key", nvl(key).trim());
        return cfg;
    }

    private Map<String, Object> aiExtract(String text, Map<String, Object> body) throws Exception
    {
        Map<String, Object> cfg = resolveCfg(body);
        String base = String.valueOf(cfg.get("url"));
        String model = String.valueOf(cfg.get("model"));
        long timeout = parseLong(String.valueOf(cfg.get("timeout")), 45L);
        String endpoint = base.endsWith("/chat/completions") ? base
                : (base.endsWith("/v1") ? base + "/chat/completions" : base + "/v1/chat/completions");

        String input = text.length() > AI_INPUT_CHARS ? text.substring(0, AI_INPUT_CHARS) : text;
        String system = "你是中国法律文书结构化抽取器。只输出 JSON，不要解释、不要 markdown。"
                + "字段：caseName(拟定案件名称,如\"张三与某公司劳动争议案\")、caseType(取值 labor_arbitration|gongshang|civil|commercial|criminal|enforcement)、"
                + "caseNo(案号原文)、plaintiff(原告/申请人全称)、defendant(被告/被申请人全称)、thirdParty(第三人，可为空)、"
                + "causeOfAction(案由)、claimAmount(数字，单位元，没有则 0)、court(受理法院或仲裁委)、stage(intake|filing|hearing|appeal|enforce)、"
                + "summary(200字以内案情与诉请摘要)、keyDates(数组，元素 {date:\"YYYY-MM-DD\",kind:hearing|evidence|filing|appeal|judgment,label:\"事项\"})。"
                + "缺失字段用空字符串或空数组，禁止编造。";

        JSONObject payload = new JSONObject();
        payload.put("model", model);
        payload.put("temperature", 0.1);
        payload.put("stream", false);
        JSONArray messages = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", system);
        messages.add(sys);
        JSONObject usr = new JSONObject();
        usr.put("role", "user");
        usr.put("content", "以下是中国法律文书正文，请抽取：\n" + input);
        messages.add(usr);
        payload.put("messages", messages);

        java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(8)).build();
        java.net.http.HttpRequest.Builder rb = java.net.http.HttpRequest.newBuilder(java.net.URI.create(endpoint))
                .timeout(java.time.Duration.ofSeconds(Math.max(10, timeout)))
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(payload.toJSONString(), StandardCharsets.UTF_8));
        String apiKey = String.valueOf(cfg.get("key"));
        if (!apiKey.isEmpty())
        {
            rb.header("Authorization", "Bearer " + apiKey);
        }
        java.net.http.HttpResponse<String> resp = client.send(rb.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() / 100 != 2)
        {
            throw new IOException("HTTP " + resp.statusCode() + " " + clip(resp.body(), 160));
        }
        JSONObject json = JSON.parseObject(resp.body());
        JSONArray choices = json.getJSONArray("choices");
        if (choices == null || choices.isEmpty())
        {
            throw new IOException("模型未返回 choices");
        }
        String content = choices.getJSONObject(0).getJSONObject("message").getString("content");
        int s = content.indexOf('{');
        int e = content.lastIndexOf('}');
        if (s < 0 || e <= s)
        {
            throw new IOException("模型输出不是 JSON");
        }
        JSONObject obj = JSON.parseObject(content.substring(s, e + 1));
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : new String[] { "caseName", "caseType", "caseTypeCode", "caseNo", "plaintiff", "defendant", "thirdParty",
                "causeOfAction", "claimAmount", "court", "stage", "summary", "caseCategory" })
        {
            if (obj.containsKey(k) && obj.get(k) != null)
            {
                out.put(k, obj.get(k));
            }
        }
        if (obj.get("keyDates") instanceof JSONArray)
        {
            List<Map<String, Object>> dates = new ArrayList<>();
            for (Object o : obj.getJSONArray("keyDates"))
            {
                if (o instanceof JSONObject)
                {
                    JSONObject d = (JSONObject) o;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("date", d.getString("date"));
                    item.put("kind", d.getString("kind") == null ? "other" : d.getString("kind"));
                    item.put("label", d.getString("label") == null ? "关键期限" : d.getString("label"));
                    item.put("selected", true);
                    if (!isBlank(d.getString("date")))
                    {
                        dates.add(item);
                    }
                }
            }
            if (!dates.isEmpty())
            {
                out.put("_keyDates", dates);
            }
        }
        if (out.containsKey("caseType") && !out.containsKey("caseTypeCode"))
        {
            out.put("caseTypeCode", out.get("caseType"));
        }
        return out;
    }

    // ------------------------------------------------------------------ 暂存与落库

    /** 文件名 → 材料类型（用于案卷文件分类） */
    public static String kindOf(String name)
    {
        String n = name == null ? "" : name;
        if (n.contains("起诉状") || n.contains("起诉书"))
        {
            return "起诉状";
        }
        if (n.contains("仲裁申请"))
        {
            return "仲裁申请书";
        }
        if (n.contains("答辩"))
        {
            return "答辩状";
        }
        if (n.contains("判决"))
        {
            return "判决书";
        }
        if (n.contains("裁定"))
        {
            return "裁定书";
        }
        if (n.contains("传票"))
        {
            return "传票";
        }
        if (n.contains("举证"))
        {
            return "举证通知书";
        }
        if (n.contains("合同") || n.contains("协议"))
        {
            return "合同";
        }
        if (n.contains("证据"))
        {
            return "证据材料";
        }
        return "案卷材料";
    }

    /** 材料暂存到 <fileRoot>/_stash/<token>/，返回 token 与文件清单 */
    public Map<String, Object> stash(List<Material> materials) throws IOException
    {
        String token = UUID.randomUUID().toString().replace("-", "");
        Path dir = Paths.get(fileRoot, "_stash", token);
        Files.createDirectories(dir);
        List<Map<String, Object>> files = new ArrayList<>();
        for (Material m : materials)
        {
            String safe = sanitize(m.name);
            String stored = UUID.randomUUID().toString().replace("-", "") + "_" + safe;
            Files.write(dir.resolve(stored), m.bytes);
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("original", m.name);
            meta.put("stored", stored);
            meta.put("size", m.bytes.length);
            meta.put("ext", extOf(m.name));
            meta.put("hash", sha256(m.bytes));
            files.add(meta);
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("token", token);
        meta.put("files", files);
        meta.put("createdAt", new Date().getTime());
        Files.write(dir.resolve("meta.json"), JSON.toJSONString(meta).getBytes(StandardCharsets.UTF_8));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("count", files.size());
        out.put("files", files);
        return out;
    }

    /**
     * 把抽取结果写入案件台账：可新建案件，也可回填已有案件。
     *
     * @param body fields / keyDates / token / caseId / lawyerId
     */
    public Map<String, Object> apply(Map<String, Object> body, Long userId, String username) throws IOException
    {
        Map<String, Object> fields = asMap(body.get("fields"));
        List<Map<String, Object>> dates = asList(body.get("keyDates"));
        String token = body.get("token") == null ? null : String.valueOf(body.get("token"));
        Long caseId = parseLongObj(body.get("caseId"));
        boolean created = false;

        LvCase c = new LvCase();
        c.setId(caseId);
        boolean create = caseId == null;
        String name = str(fields, "caseName");
        if (isBlank(name))
        {
            name = create ? ("AI 识别建档 " + new SimpleDateFormat("MM-dd HH:mm").format(new Date())) : null;
        }
        c.setName(name);
        String typeCode = str(fields, "caseTypeCode");
        if (isBlank(typeCode))
        {
            typeCode = str(fields, "caseType");
        }
        if (isBlank(typeCode))
        {
            if (create)
            {
                typeCode = "general";
            }
            else
            {
                typeCode = null;
            }
        }
        c.setCaseTypeCode(typeCode);
        c.setCaseType(typeCode);
        String category = str(fields, "caseCategory");
        if (isBlank(category) && create)
        {
            category = "民事";
        }
        c.setCaseCategory(isBlank(category) ? null : category);
        c.setCaseNo(emptyToNull(str(fields, "caseNo")));
        c.setCourt(emptyToNull(str(fields, "court")));
        c.setParty(emptyToNull(str(fields, "plaintiff")));
        c.setFacts(emptyToNull(str(fields, "facts")));
        c.setNote(emptyToNull(str(fields, "summary")));
        String stage = str(fields, "stage");
        if (isBlank(stage))
        {
            stage = create ? "intake" : null;
        }
        c.setStage(stage);
        if (create)
        {
            String cat = c.getCaseCategory() == null ? "民事" : c.getCaseCategory();
            c.setStatus("刑事".equals(cat) ? "侦查" : ("hearing".equals(stage) ? "开庭" : "立案"));
        }
        String amount = str(fields, "claimAmount");
        if (!isBlank(amount))
        {
            try
            {
                c.setAmount(new BigDecimal(amount.replaceAll("[^0-9.]", "")));
            }
            catch (Exception ignore)
            {
            }
        }
        if (body.get("hearingDate") != null && !String.valueOf(body.get("hearingDate")).isEmpty())
        {
            c.setHearingDate(parseDate(String.valueOf(body.get("hearingDate"))));
        }
        Object lawyer = body.get("lawyerId");
        if (lawyer != null && !"".equals(String.valueOf(lawyer)))
        {
            c.setLawyerId(parseLongObj(lawyer));
        }
        c.setUpdateBy(username);
        c.setUpdateTime(new Date());

        if (caseId == null)
        {
            c.setUserId(userId);
            c.setSource("ai-extract");
            c.setCreateBy(username);
            c.setCreateTime(new Date());
            caseMapper.insertCase(c);
            caseId = c.getId();
            created = true;
        }
        else
        {
            caseMapper.updateCase(c);
        }

        // 当事人：原告 / 被告 / 第三人（已存在同名则跳过）
        int parties = 0;
        parties += addParty(caseId, "原告", str(fields, "plaintiff"), "1", username);
        parties += addParty(caseId, "被告", str(fields, "defendant"), "2", username);
        parties += addParty(caseId, "第三人", str(fields, "thirdParty"), "3", username);

        // 归档材料
        int docs = 0;
        if (!isBlank(token))
        {
            docs = archive(token, caseId, username);
        }

        // 关键期限写入时间轴
        int timeline = 0;
        for (Map<String, Object> d : dates)
        {
            if (d == null)
            {
                continue;
            }
            Object sel = d.get("selected");
            if (sel != null && !Boolean.parseBoolean(String.valueOf(sel)) && !"1".equals(String.valueOf(sel)))
            {
                continue;
            }
            String date = str(d, "date");
            if (isBlank(date))
            {
                continue;
            }
            try
            {
                Integer exist = timelineMapper.countSame(caseId, date, str(d, "kind"));
                if (exist != null && exist > 0)
                {
                    continue;
                }
            }
            catch (Exception ignore)
            {
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("caseId", caseId);
            row.put("eventDate", date);
            row.put("kind", isBlank(str(d, "kind")) ? "other" : str(d, "kind"));
            row.put("title", isBlank(str(d, "label")) ? "关键期限" : str(d, "label"));
            row.put("detail", "AI 识别建档自动写入");
            row.put("verified", 1);
            row.put("createBy", username);
            timelineMapper.insertTimeline(row);
            timeline++;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("caseId", caseId);
        out.put("created", created);
        out.put("parties", parties);
        out.put("documents", docs);
        out.put("timeline", timeline);
        return out;
    }

    private int addParty(Long caseId, String role, String name, String level, String username)
    {
        if (isBlank(name))
        {
            return 0;
        }
        try
        {
            LvCaseParty p = new LvCaseParty();
            p.setCaseId(caseId);
            p.setRole(role);
            p.setName(clip(name, 100));
            p.setPartyKind("个人");
            p.setLevel(level);
            p.setSortNo(0);
            p.setCreateTime(new Date());
            partyMapper.insertParty(p);
            return 1;
        }
        catch (Exception e)
        {
            log.warn("写入当事人失败 caseId={} role={}: {}", caseId, role, e.getMessage());
            return 0;
        }
    }

    /** 把暂存材料归档进案件的「案卷文件」 */
    private int archive(String token, Long caseId, String username) throws IOException
    {
        Path dir = Paths.get(fileRoot, "_stash", token);
        if (!Files.isDirectory(dir))
        {
            return 0;
        }
        Path metaFile = dir.resolve("meta.json");
        if (!Files.exists(metaFile))
        {
            return 0;
        }
        JSONObject meta = JSON.parseObject(new String(Files.readAllBytes(metaFile), StandardCharsets.UTF_8));
        JSONArray files = meta.getJSONArray("files");
        Path caseDir = Paths.get(fileRoot, "case-" + caseId);
        Files.createDirectories(caseDir);
        int count = 0;
        if (files != null)
        {
            for (int i = 0; i < files.size(); i++)
            {
                JSONObject f = files.getJSONObject(i);
                String stored = f.getString("stored");
                Path src = dir.resolve(stored);
                if (!Files.exists(src))
                {
                    continue;
                }
                String hash = f.getString("hash");
                Long dup = evidenceMapper.selectDocIdByHash(caseId, hash);
                if (dup != null)
                {
                    continue;
                }
                Path dst = caseDir.resolve(stored);
                Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
                Map<String, Object> doc = new LinkedHashMap<>();
                doc.put("caseId", caseId);
                doc.put("name", f.getString("original"));
                doc.put("storedPath", "case-" + caseId + "/" + stored);
                doc.put("ext", f.getString("ext"));
                doc.put("size", f.getLongValue("size"));
                doc.put("kind", kindOf(f.getString("original")));
                doc.put("pagesCount", 0);
                doc.put("ocrStatus", "none");
                doc.put("note", "AI 识别建档导入");
                doc.put("hash", hash);
                doc.put("createBy", username);
                doc.put("orgId", 0);
                evidenceMapper.insertDoc(doc);
                count++;
            }
        }
        try
        {
            Files.deleteIfExists(metaFile);
            if (Files.isDirectory(dir) && isEmptyDir(dir))
            {
                Files.deleteIfExists(dir);
            }
        }
        catch (Exception ignore)
        {
        }
        return count;
    }

    private boolean isEmptyDir(Path dir) throws IOException
    {
        try (java.util.stream.Stream<Path> s = Files.list(dir))
        {
            return !s.findAny().isPresent();
        }
    }

    private Path resolveStored(Map<String, Object> doc)
    {
        Object sp = doc.get("storedPath");
        if (sp == null)
        {
            return null;
        }
        Path p = Paths.get(String.valueOf(sp));
        if (p.isAbsolute())
        {
            return p;
        }
        return Paths.get(fileRoot).resolve(String.valueOf(sp));
    }

    // ------------------------------------------------------------------ 小工具

    private static String extOf(String name)
    {
        if (name == null)
        {
            return "";
        }
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase();
    }

    private static String sanitize(String name)
    {
        String n = name == null ? "file" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
        return clip(n, 120);
    }

    private static String sha256(byte[] bytes)
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : d)
            {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        }
        catch (Exception e)
        {
            return UUID.randomUUID().toString().replace("-", "");
        }
    }

    private static String first(Pattern p, String text, int group)
    {
        Matcher m = p.matcher(text);
        if (m.find())
        {
            String v = m.group(group);
            return v == null ? "" : v.trim();
        }
        return "";
    }

    private static String emptyToNull(String s)
    {
        return isBlank(s) ? null : s.trim();
    }

    private static boolean isBlank(String s)
    {
        return s == null || s.trim().isEmpty();
    }

    private static String nvl(Object o)
    {
        return o == null ? "" : String.valueOf(o);
    }

    private static String cleanUrl(String url)
    {
        if (url == null)
        {
            return "";
        }
        String u = url.trim();
        while (u.endsWith("/"))
        {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String clip(String s, int n)
    {
        if (s == null)
        {
            return "";
        }
        return s.length() <= n ? s : s.substring(0, n);
    }

    private static long parseLong(String s, long def)
    {
        try
        {
            return Long.parseLong(String.valueOf(s).trim());
        }
        catch (Exception e)
        {
            return def;
        }
    }

    private static Long parseLongObj(Object o)
    {
        if (o == null)
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(o).trim());
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static Date parseDate(String s)
    {
        try
        {
            String v = s.trim().replace('/', '-').replace('.', '-');
            return new SimpleDateFormat("yyyy-MM-dd").parse(v);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o)
    {
        if (o instanceof Map)
        {
            return (Map<String, Object>) o;
        }
        if (o instanceof String && !((String) o).isEmpty())
        {
            return JSON.parseObject((String) o);
        }
        return new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asList(Object o)
    {
        List<Map<String, Object>> out = new ArrayList<>();
        Object arr = o;
        if (o instanceof String)
        {
            try
            {
                arr = JSON.parseArray((String) o);
            }
            catch (Exception e)
            {
                return out;
            }
        }
        if (arr instanceof List)
        {
            for (Object item : (List<?>) arr)
            {
                if (item instanceof Map)
                {
                    out.add((Map<String, Object>) item);
                }
            }
        }
        return out;
    }

    private static String str(Map<String, Object> m, String k)
    {
        Object v = m == null ? null : m.get(k);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String shortMsg(Exception e)
    {
        String m = e.getMessage();
        return clip(m == null ? e.getClass().getSimpleName() : m, 120);
    }
}
