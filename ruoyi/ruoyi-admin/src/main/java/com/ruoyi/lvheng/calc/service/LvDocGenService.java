package com.ruoyi.lvheng.calc.service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.lvheng.calc.mapper.LvCalcMapper;
import com.ruoyi.lvheng.calc.mapper.LvDocGenMapper;
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.cases.mapper.LvLaborMapper;
import com.ruoyi.lvheng.cases.service.LvEvidenceService;

/**
 * 文书生成服务。
 *
 * 模板用 {{变量}} 占位；生成时把案件事实、证据目录、精算结果填进去。
 * 内置模板写在代码里（不依赖 lv_template 是否被用户改坏），用户自建模板优先级更高。
 *
 * @author lvheng
 */
@Service
public class LvDocGenService
{
    private static final String FONT = "仿宋_GB2312";

    @Autowired
    private LvDocGenMapper docGenMapper;

    @Autowired
    private LvEvidenceMapper evidenceMapper;

    @Autowired
    private LvEvidenceService evidenceService;

    @Autowired
    private LvLaborMapper laborMapper;

    @Autowired
    private LvCalcService calcService;

    @Autowired
    private LvCalcMapper calcMapper;

    /** 内置模板（key → 元信息 + 正文） */
    private static final Map<String, Map<String, Object>> BUILTIN = new LinkedHashMap<>();

    static
    {
        BUILTIN.put("arbitration", template("劳动仲裁申请书", "劳动", "labor", """
                劳动仲裁申请书

                申请人：{{applicant}}，{{applicantIdNo}}，联系电话：{{applicantPhone}}，住址：{{applicantAddress}}。
                被申请人：{{respondent}}，统一社会信用代码：{{respondentCreditCode}}，住所地：{{respondentAddress}}，
                法定代表人：{{respondentLegalRep}}。

                仲裁请求
                {{requests}}

                事实与理由
                {{facts}}

                证据清单
                {{evidence}}

                此致
                {{courtName}}

                                    申请人：{{applicant}}
                                    {{date}}
                """));
        BUILTIN.put("injury", template("工伤待遇仲裁申请书", "工伤", "injury", """
                工伤待遇仲裁申请书

                申请人：{{applicant}}，{{applicantIdNo}}，联系电话：{{applicantPhone}}。
                被申请人：{{respondent}}，统一社会信用代码：{{respondentCreditCode}}，
                法定代表人：{{respondentLegalRep}}，住所地：{{respondentAddress}}。

                仲裁请求
                {{requests}}

                事实与理由
                {{facts}}

                赔偿项目与计算依据
                {{calcRows}}
                合计：{{total}} 元（大写：{{totalUpper}}）

                证据清单
                {{evidence}}

                此致
                {{courtName}}

                                    申请人：{{applicant}}
                                    {{date}}
                """));
        BUILTIN.put("complaint", template("民事起诉状", "民事", null, """
                民事起诉状

                原告：{{applicant}}，{{applicantIdNo}}，联系电话：{{applicantPhone}}，住址：{{applicantAddress}}。
                被告：{{respondent}}，{{respondentCreditCode}}，住所地：{{respondentAddress}}。

                诉讼请求
                {{requests}}

                事实与理由
                {{facts}}

                证据清单
                {{evidence}}

                此致
                {{courtName}}

                                    具状人：{{applicant}}
                                    {{date}}
                """));
        BUILTIN.put("evidence_catalog", template("证据目录", "通用", null, """
                证据目录

                案号：{{caseNo}}
                案件名称：{{caseName}}

                {{evidence}}

                                    提交人：{{applicant}}
                                    {{date}}
                """));
        BUILTIN.put("calc_sheet", template("赔偿项目计算清单", "通用", null, """
                赔偿项目计算清单

                案件：{{caseName}}（{{caseNo}}）
                地区规则：{{region}}（社平工资 {{socialAvgWage}} 元/月）

                {{calcRows}}
                合计：{{total}} 元
                大写：{{totalUpper}}

                说明：{{calcWarnings}}

                                    制表人：{{lawyer}}
                                    {{date}}
                """));
        BUILTIN.put("cross_exam", template("质证意见", "通用", null, """
                质证意见

                案号：{{caseNo}}

                一、对申请人/原告提交证据的质证意见
                {{evidence}}

                二、综合质证意见
                {{facts}}

                                    质证人：{{lawyer}}
                                    {{date}}
                """));
        BUILTIN.put("agency", template("代理词", "通用", null, """
                代理词

                尊敬的审判长、审判员：

                我受{{applicant}}的委托，担任其与{{respondent}}一案的代理人。现结合庭审情况发表如下代理意见：

                一、案件事实
                {{facts}}

                二、证据情况
                {{evidence}}

                三、法律适用与计算
                {{calcRows}}
                合计：{{total}} 元（大写：{{totalUpper}}）

                综上，请求法庭支持申请人的全部请求。

                                    代理人：{{lawyer}}
                                    {{date}}
                """));
    }

    private static Map<String, Object> template(String name, String category, String caseType, String content)
    {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", name);
        map.put("category", category);
        map.put("caseType", caseType);
        map.put("content", content);
        return map;
    }

    /** 模板清单：内置 + 数据库自建 */
    public List<Map<String, Object>> templates(Long userId)
    {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> entry : BUILTIN.entrySet())
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", entry.getKey());
            row.put("id", null);
            row.put("name", entry.getValue().get("name"));
            row.put("category", entry.getValue().get("category"));
            row.put("caseType", entry.getValue().get("caseType"));
            row.put("builtin", true);
            list.add(row);
        }
        for (Map<String, Object> row : docGenMapper.selectTemplates(userId, null))
        {
            row.put("key", "db-" + row.get("id"));
            row.put("builtin", "1".equals(String.valueOf(row.get("builtin"))));
            list.add(row);
        }
        return list;
    }

    /**
     * 生成文书。
     *
     * body: caseId, templateKey（或 templateId）, title, calcId, save(默认 true), extra{变量覆盖}
     */
    public Map<String, Object> generate(Map<String, Object> body, Long userId, String username)
    {
        Long caseId = longOf(body.get("caseId"));
        if (caseId == null)
        {
            return error("缺少 caseId");
        }
        String key = str(body.get("templateKey"));
        Long templateId = longOf(body.get("templateId"));
        String templateContent;
        String templateName;
        Long finalTemplateId = null;
        if (templateId != null)
        {
            Map<String, Object> dbTemplate = docGenMapper.selectTemplateById(templateId);
            if (dbTemplate == null)
            {
                return error("模板不存在");
            }
            templateContent = str(dbTemplate.get("content"));
            templateName = str(dbTemplate.get("name"));
            finalTemplateId = templateId;
        }
        else
        {
            if (key == null)
            {
                key = "evidence_catalog";
            }
            Map<String, Object> builtin = BUILTIN.get(key);
            if (builtin == null)
            {
                return error("未知模板：" + key);
            }
            templateContent = str(builtin.get("content"));
            templateName = str(builtin.get("name"));
        }

        Map<String, Object> vars = buildVars(caseId, longOf(body.get("calcId")), username);
        @SuppressWarnings("unchecked")
        Map<String, Object> extra = body.get("extra") instanceof Map ? (Map<String, Object>) body.get("extra") : null;
        if (extra != null)
        {
            extra.forEach((k, v) -> {
                if (v != null)
                {
                    vars.put(k, v);
                }
            });
        }
        String title = str(body.get("title"));
        if (title == null)
        {
            title = templateName + "·" + vars.getOrDefault("caseName", "未命名案件");
        }
        String content = renderText(templateContent, vars);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateName", templateName);
        result.put("title", title);
        result.put("content", content);
        result.put("vars", vars);
        boolean save = body.get("save") == null || Boolean.parseBoolean(String.valueOf(body.get("save")));
        if (save)
        {
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("caseId", caseId);
            doc.put("templateId", finalTemplateId);
            doc.put("title", title);
            doc.put("content", content);
            doc.put("status", "draft");
            doc.put("createBy", username);
            docGenMapper.insertDoc(doc);
            result.put("id", doc.get("id"));
            result.put("saved", true);
        }
        else
        {
            result.put("saved", false);
        }
        return result;
    }

    /** 用最新案件事实重渲染一篇已存文书（保留用户手工改过的部分：仅在 content 为空或 force=true 时覆盖） */
    public Map<String, Object> render(Long id, boolean force, Long userId, String username)
    {
        Map<String, Object> doc = docGenMapper.selectDocById(id);
        if (doc == null)
        {
            return error("文书不存在");
        }
        Map<String, Object> vars = buildVars(longOf(doc.get("caseId")), null, username);
        String content = str(doc.get("content"));
        String rendered = renderText(content, vars);
        boolean changed = !rendered.equals(content);
        if (changed || force)
        {
            Map<String, Object> update = new LinkedHashMap<>();
            update.put("id", id);
            update.put("content", rendered);
            update.put("updateBy", username);
            docGenMapper.updateDoc(update);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("changed", changed);
        result.put("content", rendered);
        return result;
    }

    /** 证据目录专用：直接取本案证据链生成规范目录文书 */
    public Map<String, Object> evidenceCatalog(Long caseId, String side, String title, Long userId, String username)
    {
        Map<String, Object> catalog = evidenceService.catalog(caseId, side);
        if (catalog.containsKey("error"))
        {
            return catalog;
        }
        String text = str(catalog.get("text"));
        String docTitle = title == null ? "证据目录·" + catalog.get("caseName") : title;
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("caseId", caseId);
        doc.put("templateId", null);
        doc.put("title", docTitle);
        doc.put("content", text);
        doc.put("status", "draft");
        doc.put("createBy", username);
        docGenMapper.insertDoc(doc);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", doc.get("id"));
        result.put("title", docTitle);
        result.put("content", text);
        result.put("count", catalog.get("count"));
        return result;
    }

    /** 导出 .docx（司法文书习惯：仿宋_GB2312 三号，标题居中加粗） */
    public byte[] toDocx(String title, String content) throws Exception
    {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream())
        {
            if (title != null && !title.isBlank())
            {
                XWPFParagraph head = document.createParagraph();
                head.setAlignment(ParagraphAlignment.CENTER);
                XWPFRun run = head.createRun();
                run.setText(title);
                run.setBold(true);
                run.setFontFamily(FONT);
                run.setFontSize(18);
            }
            String body = content == null ? "" : content.replace("\r\n", "\n");
            for (String line : body.split("\n", -1))
            {
                XWPFParagraph paragraph = document.createParagraph();
                paragraph.setFirstLineIndent(0);
                paragraph.setSpacingBetween(1.5);
                XWPFRun run = paragraph.createRun();
                run.setText(line.isEmpty() ? " " : line);
                run.setFontFamily(FONT);
                run.setFontSize(14);
                boolean isHeading = line.startsWith("一、") || line.startsWith("二、") || line.startsWith("三、")
                        || line.startsWith("四、") || line.startsWith("仲裁请求") || line.startsWith("事实与理由")
                        || line.startsWith("证据清单") || line.startsWith("诉讼请求");
                if (isHeading)
                {
                    run.setBold(true);
                }
            }
            document.write(out);
            return out.toByteArray();
        }
    }

    // ---------------- 变量组装 ----------------

    public Map<String, Object> buildVars(Long caseId, Long calcId, String username)
    {
        Map<String, Object> vars = new LinkedHashMap<>();
        Map<String, Object> caseCtx = caseId == null ? null : evidenceMapper.selectCaseContext(caseId);
        String caseName = caseCtx == null ? null : str(caseCtx.get("name"));
        vars.put("caseName", caseName == null ? "未命名案件" : caseName);
        vars.put("caseNo", caseCtx == null ? "" : nvl(caseCtx.get("caseNo")));
        vars.put("courtName", caseCtx == null || str(caseCtx.get("court")) == null
                ? "____人民法院" : str(caseCtx.get("court")));

        Map<String, Object> labor = caseId == null ? null : laborMapper.selectByCase(caseId);
        vars.put("region", labor == null ? "" : nvl(labor.get("region")));
        vars.put("applicant", labor == null ? (caseCtx == null ? "" : nvl(caseCtx.get("party"))) : nvl(labor.get("workerName")));
        vars.put("applicantIdNo", labor == null ? "" : nvl(labor.get("workerIdNo")));
        vars.put("applicantPhone", labor == null ? "" : nvl(labor.get("workerPhone")));
        vars.put("applicantAddress", labor == null ? "" : nvl(labor.get("workerAddress")));
        vars.put("respondent", labor == null ? "" : nvl(labor.get("employerName")));
        vars.put("respondentCreditCode", labor == null ? "" : nvl(labor.get("employerCreditCode")));
        vars.put("respondentLegalRep", labor == null ? "" : nvl(labor.get("employerLegalRep")));
        vars.put("respondentAddress", labor == null ? "" : nvl(labor.get("employerAddress")));
        vars.put("lawyer", labor == null ? nvl(username) : nvl(labor.get("lawyer"), username));
        vars.put("socialAvgWage", "");

        List<Map<String, Object>> parties = caseId == null ? new ArrayList<>() : evidenceMapper.selectCaseParties(caseId);
        if (!parties.isEmpty() && labor == null)
        {
            for (Map<String, Object> party : parties)
            {
                String role = str(party.get("role"));
                if ("our".equals(role) || "client".equals(role) || "申请人".equals(role) || "原告".equals(role))
                {
                    vars.put("applicant", nvl(party.get("name")));
                    vars.put("applicantIdNo", nvl(party.get("idNo")));
                    vars.put("applicantPhone", nvl(party.get("phone")));
                    vars.put("applicantAddress", nvl(party.get("address")));
                }
                else
                {
                    vars.put("respondent", nvl(party.get("name")));
                    vars.put("respondentAddress", nvl(party.get("address")));
                }
            }
        }

        Map<String, Object> calc = null;
        if (calcId != null)
        {
            Map<String, Object> saved = calcMapper.selectById(calcId);
            if (saved != null)
            {
                calc = parseJson(str(saved.get("resultJson")));
            }
        }
        if (calc == null && labor != null && caseId != null)
        {
            calc = calcService.compute(labor, null);
        }

        vars.put("requests", "待填写仲裁/诉讼请求");
        vars.put("facts", "待填写案件事实");
        vars.put("calcRows", "");
        vars.put("total", "");
        vars.put("totalUpper", "");
        vars.put("calcWarnings", "");
        if (calc != null)
        {
            vars.put("socialAvgWage", nvl(((Map<?, ?>) calc.get("meta")).get("social_avg_wage")));
            vars.put("total", nvl(calc.get("total")));
            vars.put("totalUpper", nvl(calc.get("total_upper")));
            vars.put("calcRows", calcTable(calc));
            Object warnings = calc.get("warnings");
            vars.put("calcWarnings", warnings instanceof List && !((List<?>) warnings).isEmpty()
                    ? String.join("；", ((List<?>) warnings).stream().map(String::valueOf).toList()) : "无");
            if (labor != null)
            {
                Map<String, Object> drafted = calcService.draftRequests(labor, calc);
                vars.put("requests", requestsText(drafted));
                Object facts = drafted.get("facts");
                vars.put("facts", facts instanceof List ? String.join("\n", ((List<?>) facts).stream().map(String::valueOf).toList()) : "");
            }
        }
        Map<String, Object> catalog = caseId == null ? null : evidenceService.catalog(caseId, null);
        vars.put("evidence", catalog == null || catalog.containsKey("error") ? "（本案尚未录入证据）" : nvl(catalog.get("text")));
        vars.put("date", LocalDate.now().getYear() + "年" + LocalDate.now().getMonthValue() + "月"
                + LocalDate.now().getDayOfMonth() + "日");
        return vars;
    }

    private String requestsText(Map<String, Object> drafted)
    {
        Object requests = drafted.get("requests");
        if (!(requests instanceof List))
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Object item : (List<?>) requests)
        {
            Map<?, ?> req = (Map<?, ?>) item;
            sb.append(req.get("no")).append("、").append(req.get("title"));
            if (req.get("amount") != null)
            {
                sb.append("：").append(req.get("amount")).append(" 元");
                if (req.get("amountUpper") != null)
                {
                    sb.append("（").append(req.get("amountUpper")).append("）");
                }
            }
            sb.append("；\n");
        }
        return sb.toString().trim();
    }

    @SuppressWarnings("unchecked")
    public String calcTable(Map<String, Object> calc)
    {
        Object items = calc.get("items");
        if (!(items instanceof List))
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int i = 1;
        for (Object obj : (List<?>) items)
        {
            Map<String, Object> item = (Map<String, Object>) obj;
            sb.append(i++).append("、").append(item.get("label"))
                    .append("：").append(item.get("formula"))
                    .append(" = ").append(item.get("amount")).append(" 元（").append(item.get("bearer")).append("承担）\n");
        }
        Object monthly = calc.get("monthly_items");
        if (monthly instanceof List && !((List<?>) monthly).isEmpty())
        {
            for (Object obj : (List<?>) monthly)
            {
                Map<String, Object> item = (Map<String, Object>) obj;
                sb.append(i++).append("、").append(item.get("label"))
                        .append("：按月支付 ").append(item.get("amount")).append(" 元/月（")
                        .append(item.get("bearer")).append("承担）\n");
            }
        }
        return sb.toString().trim();
    }

    /** {{var}} 替换；未提供的变量原样保留，提醒使用者补全 */
    public String renderText(String template, Map<String, Object> vars)
    {
        if (template == null)
        {
            return "";
        }
        String out = template;
        for (Map.Entry<String, Object> entry : vars.entrySet())
        {
            String token = "{{" + entry.getKey() + "}}";
            if (out.contains(token))
            {
                out = out.replace(token, nvl(entry.getValue()));
            }
        }
        return out;
    }

    private static Map<String, Object> error(String msg)
    {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("error", msg);
        return map;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseJson(String json)
    {
        if (json == null || json.isBlank())
        {
            return null;
        }
        try
        {
            return com.alibaba.fastjson2.JSON.parseObject(json, Map.class);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static Long longOf(Object v)
    {
        if (v == null)
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static String str(Object v)
    {
        if (v == null)
        {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static String nvl(Object v)
    {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String nvl(Object v, String dft)
    {
        String s = nvl(v);
        return s.isEmpty() ? dft : s;
    }

    /** 供控制器列出模板分类 */
    public static List<String> categories()
    {
        return Arrays.asList("劳动", "工伤", "民事", "通用");
    }
}
