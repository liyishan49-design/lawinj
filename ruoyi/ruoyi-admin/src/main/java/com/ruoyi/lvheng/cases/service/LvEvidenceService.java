package com.ruoyi.lvheng.cases.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.cases.mapper.LvTimelineMapper;
import com.ruoyi.lvheng.core.service.LvRulesService;

/**
 * 证据链业务：证据缺口诊断 + 规范证据目录生成。
 *
 * 缺口规则来自律诚 rules.json 的 gap_rules（按案由取必备证据），再叠加通用检查：
 * 无证明目的、无原件、未质证、未核实、无关联文件、时间轴事件缺证据。
 *
 * @author lvheng
 */
@Service
public class LvEvidenceService
{
    @Autowired
    private LvEvidenceMapper evidenceMapper;

    @Autowired
    private LvTimelineMapper timelineMapper;

    @Autowired
    private LvRulesService rulesService;

    /** 证据缺口诊断：返回 score(0-100)、missing[]、issues[]、coverage */
    public Map<String, Object> gaps(Long caseId)
    {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> caseContext = evidenceMapper.selectCaseContext(caseId);
        if (caseContext == null)
        {
            result.put("error", "案件不存在或已删除");
            return result;
        }
        String caseType = caseContext.get("caseTypeCode") == null ? "general" : String.valueOf(caseContext.get("caseTypeCode"));
        List<Map<String, Object>> evidence = evidenceMapper.selectEvidenceBrief(caseId);
        List<Map<String, Object>> orphanEvents = timelineMapper.selectOrphanEvents(caseId);

        List<Map<String, Object>> missing = new ArrayList<>();
        List<Map<String, Object>> issues = new ArrayList<>();
        int required = 0;
        int matched = 0;

        JSONArray requiredRules = rulesService.gapRules(caseType);
        for (int i = 0; i < requiredRules.size(); i++)
        {
            JSONObject rule = requiredRules.getJSONObject(i);
            required++;
            String key = rule.getString("key");
            String label = rule.getString("label");
            String severity = rule.getString("severity");
            List<String> keywords = new ArrayList<>();
            JSONArray kw = rule.getJSONArray("keywords");
            if (kw != null)
            {
                for (int j = 0; j < kw.size(); j++)
                {
                    keywords.add(kw.getString(j));
                }
            }
            Map<String, Object> hit = match(evidence, keywords, label);
            if (hit != null)
            {
                matched++;
            }
            else
            {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", key);
                row.put("label", label);
                row.put("severity", severity == null ? "mid" : severity);
                row.put("keywords", keywords);
                row.put("suggestion", rule.getString("advice") == null
                        ? "补充提交「" + label + "」，并归入本案证据清单" : rule.getString("advice"));
                missing.add(row);
            }
        }

        for (Map<String, Object> item : evidence)
        {
            Object id = item.get("id");
            String name = item.get("name") == null ? "未命名证据" : String.valueOf(item.get("name"));
            if (isBlank(item.get("purpose")))
            {
                issues.add(issue(id, name, "purpose", "缺证明目的", "mid", "写明该证据证明的事实，便于举证质证"));
            }
            if (isBlank(item.get("crossExam")))
            {
                issues.add(issue(id, name, "crossExam", "未准备质证意见", "low", "预判对方真实性/合法性/关联性质证并写应对"));
            }
            if (item.get("docId") == null)
            {
                issues.add(issue(id, name, "docId", "未关联案卷文件", "low", "导入原件扫描件，便于当庭出示与页码定位"));
            }
            Object verified = item.get("verified");
            if (verified == null || "0".equals(String.valueOf(verified)))
            {
                issues.add(issue(id, name, "verified", "未核实", "low", "核对原件后标记已核实"));
            }
        }

        for (Map<String, Object> event : orphanEvents)
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("evidenceId", null);
            row.put("name", event.get("title"));
            row.put("field", "timeline:" + event.get("id"));
            row.put("message", "时间轴事件无关联证据：" + event.get("title"));
            row.put("severity", "mid");
            row.put("suggestion", "为该事件挂上支撑证据，或标注为无需举证的程序性事实");
            issues.add(row);
        }

        int score;
        if (evidence.isEmpty())
        {
            score = 0;
        }
        else
        {
            int base = required == 0 ? 60 : (int) Math.round(matched * 60.0 / required);
            int penalty = Math.min(40, missing.size() * 8 + issues.size() * 2);
            score = Math.max(0, Math.min(100, base + 40 - penalty));
        }

        result.put("caseId", caseId);
        result.put("caseTypeCode", caseType);
        result.put("evidenceCount", evidence.size());
        result.put("requiredCount", required);
        result.put("matchedCount", matched);
        result.put("score", score);
        result.put("missing", missing);
        result.put("issues", issues);
        result.put("orphanEvents", orphanEvents.size());
        result.put("summary", buildSummary(evidence.size(), required, matched, missing.size(), issues.size(), score));
        return result;
    }

    /**
     * 规范证据目录：按我方/对方分组编号，含名称、种类、页码、原件、证明目的、质证意见，
     * 可直接粘贴进文书或作为「证据目录」页。
     */
    public Map<String, Object> catalog(Long caseId, String side)
    {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> caseContext = evidenceMapper.selectCaseContext(caseId);
        if (caseContext == null)
        {
            result.put("error", "案件不存在或已删除");
            return result;
        }
        List<Map<String, Object>> evidence = evidenceMapper.selectEvidence(caseId, side, null, null);
        Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();
        groups.put("our", new ArrayList<>());
        groups.put("opp", new ArrayList<>());
        groups.put("third", new ArrayList<>());
        for (Map<String, Object> item : evidence)
        {
            String group = item.get("side") == null ? "our" : String.valueOf(item.get("side"));
            groups.computeIfAbsent(group, k -> new ArrayList<>()).add(item);
        }

        StringBuilder text = new StringBuilder();
        String caseName = str(caseContext.get("name"));
        String caseNo = str(caseContext.get("caseNo"));
        text.append("证据目录\n\n");
        text.append("案件：").append(caseName).append('\n');
        if (!caseNo.isEmpty())
        {
            text.append("案号：").append(caseNo).append('\n');
        }
        text.append("提交人：").append("opp".equals(side) ? "对方当事人" : "本方当事人").append("\n\n");

        List<Map<String, Object>> flat = new ArrayList<>();
        appendGroup(text, flat, "一、我方证据", groups.get("our"), "our");
        appendGroup(text, flat, "二、对方证据", groups.get("opp"), "opp");
        appendGroup(text, flat, "三、第三人证据", groups.get("third"), "third");

        result.put("caseId", caseId);
        result.put("caseName", caseName);
        result.put("caseNo", caseNo);
        result.put("count", flat.size());
        result.put("items", flat);
        result.put("text", text.toString());
        return result;
    }

    private void appendGroup(StringBuilder text, List<Map<String, Object>> flat, String title,
            List<Map<String, Object>> items, String side)
    {
        if (items == null || items.isEmpty())
        {
            return;
        }
        text.append(title).append('\n');
        int index = 0;
        for (Map<String, Object> item : items)
        {
            index++;
            String seqLabel = "our".equals(side) ? String.valueOf(index) : ("opp".equals(side) ? "被" + index : "三" + index);
            String name = str(item.get("name"));
            String kind = str(item.get("kind"));
            String pages = str(item.get("pages"));
            String original = str(item.get("original"));
            String purpose = str(item.get("purpose"));
            String cross = str(item.get("crossExam"));
            StringBuilder line = new StringBuilder();
            line.append("证据").append(seqLabel).append("：").append(name);
            line.append("（").append(kind.isEmpty() ? "书证" : kind);
            if (!pages.isEmpty())
            {
                line.append("，").append(pages).append("页");
            }
            if (!original.isEmpty())
            {
                line.append("，").append(original);
            }
            line.append("）");
            text.append(line).append('\n');
            if (!purpose.isEmpty())
            {
                text.append("    证明目的：").append(purpose).append('\n');
            }
            if (!cross.isEmpty())
            {
                text.append("    质证意见：").append(cross).append('\n');
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("seq", seqLabel);
            row.put("side", side);
            row.put("id", item.get("id"));
            row.put("name", name);
            row.put("kind", kind);
            row.put("pages", pages);
            row.put("original", original);
            row.put("purpose", purpose);
            row.put("crossExam", cross);
            row.put("docId", item.get("docId"));
            flat.add(row);
        }
        text.append('\n');
    }

    /** 证据与必备规则的关键词匹配：命中名称/种类/证明目的任一即视为已有 */
    private Map<String, Object> match(List<Map<String, Object>> evidence, List<String> keywords, String label)
    {
        for (Map<String, Object> item : evidence)
        {
            String haystack = (str(item.get("name")) + "|" + str(item.get("kind")) + "|" + str(item.get("purpose")) + "|" + label);
            for (String keyword : keywords)
            {
                if (!keyword.isEmpty() && haystack.contains(keyword))
                {
                    return item;
                }
            }
            if (label != null && !label.isEmpty() && haystack.contains(label))
            {
                return item;
            }
        }
        return null;
    }

    private Map<String, Object> issue(Object evidenceId, String name, String field, String message,
            String severity, String suggestion)
    {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("evidenceId", evidenceId);
        row.put("name", name);
        row.put("field", field);
        row.put("message", message);
        row.put("severity", severity);
        row.put("suggestion", suggestion);
        return row;
    }

    private String buildSummary(int evidenceCount, int required, int matched, int missing, int issues, int score)
    {
        if (evidenceCount == 0)
        {
            return "本案尚无证据记录：建议先从案卷材料导入原件，再按必备清单补齐。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(evidenceCount).append(" 份证据");
        if (required > 0)
        {
            sb.append("，必备清单命中 ").append(matched).append('/').append(required);
        }
        sb.append("，缺口 ").append(missing).append(" 项，待整改 ").append(issues).append(" 项，完整度 ").append(score).append("%");
        return sb.toString();
    }

    private boolean isBlank(Object value)
    {
        return value == null || String.valueOf(value).trim().isEmpty();
    }

    private String str(Object value)
    {
        return value == null ? "" : String.valueOf(value).trim();
    }

    /** 证据统计：按侧别与种类汇总，前端列表页顶部用 */
    public Map<String, Object> stats(Long caseId)
    {
        List<Map<String, Object>> evidence = evidenceMapper.selectEvidenceBrief(caseId);
        Map<String, Integer> bySide = new LinkedHashMap<>();
        Map<String, Integer> byKind = new LinkedHashMap<>();
        int verified = 0;
        for (Map<String, Object> item : evidence)
        {
            bySide.merge(str(item.get("side")).isEmpty() ? "our" : str(item.get("side")), 1, Integer::sum);
            byKind.merge(str(item.get("kind")).isEmpty() ? "其他" : str(item.get("kind")), 1, Integer::sum);
            if ("1".equals(String.valueOf(item.get("verified"))))
            {
                verified++;
            }
        }
        Map<String, Object> result = new HashMap<>();
        result.put("total", evidence.size());
        result.put("verified", verified);
        result.put("bySide", bySide);
        result.put("byKind", byKind);
        result.put("timelineEvents", timelineMapper.countByCase(caseId));
        return result;
    }

    /** 证据金额合计（证据中登记的金额，用于与标的额核对） */
    public BigDecimal evidenceAmount(Long caseId)
    {
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> item : evidenceMapper.selectFinance(caseId))
        {
            Object amount = item.get("amount");
            if (amount != null)
            {
                try
                {
                    total = total.add(new BigDecimal(String.valueOf(amount)));
                }
                catch (NumberFormatException ignored)
                {
                    // 脏值跳过，不让接口 500
                }
            }
        }
        return total;
    }
}
