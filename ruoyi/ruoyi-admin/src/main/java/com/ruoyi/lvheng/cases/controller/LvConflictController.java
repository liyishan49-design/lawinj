package com.ruoyi.lvheng.cases.controller;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.lvheng.core.util.LvDocx;

/**
 * 利益冲突检索（模块一）
 *
 * 1. 按「我方当事人 / 对方当事人 / 第三人」交叉检索全所案件台账与客户档案；
 * 2. 判定风险等级：HIGH（既有当事人在其他案件中处于对立面）、MEDIUM（存在同名记录）、CLEAR（无命中）；
 * 3. 检索结果落 lv_conflict_log，可导出带签章的《利益冲突核查单》Word。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/conflict")
public class LvConflictController
{
    /** 命中明细最多返回条数，防止超大结果集 */
    private static final int MAX_HITS = 200;

    /** 对立面角色关键字 */
    private static final String[] OPPOSITE_ROLES = { "对方", "被告", "被申请人", "第三人", "被执行人" };

    /** 我方角色关键字 */
    private static final String[] OUR_ROLES = { "委托人", "原告", "申请人" };

    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------------ 检索

    @PostMapping("/check")
    public AjaxResult check(@RequestBody Map<String, Object> body)
    {
        List<String> ours = splitParties(asStr(body.get("ourParties")));
        List<String> opps = splitParties(asStr(body.get("oppParties")));
        List<String> thirds = splitParties(asStr(body.get("thirdParties")));
        if (ours.isEmpty() && opps.isEmpty() && thirds.isEmpty())
        {
            return AjaxResult.error("请至少填写一个当事人名称");
        }

        List<Map<String, Object>> hits = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String p : ours)
        {
            collectHits(p, "我方", hits, seen);
        }
        for (String p : opps)
        {
            collectHits(p, "对方", hits, seen);
        }
        for (String p : thirds)
        {
            collectHits(p, "第三人", hits, seen);
        }

        String risk = decideRisk(hits);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("hits", hits);
        detail.put("ourParties", ours);
        detail.put("oppParties", opps);
        detail.put("thirdParties", thirds);
        detail.put("advice", advice(risk, hits));

        String operator = safeUsername();
        jdbc.update("INSERT INTO lv_conflict_log (our_parties, opp_parties, third_parties, risk_level, hit_count, detail_json, operator, create_time) VALUES (?,?,?,?,?,?,?,NOW())",
                cut(LvDocx.join(ours), 500), cut(LvDocx.join(opps), 500), cut(LvDocx.join(thirds), 500),
                risk, hits.size(), JSON.toJSONString(detail), cut(operator, 64));

        Long logId = null;
        try
        {
            logId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        }
        catch (Exception ignored)
        {
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("logId", logId);
        result.put("id", logId);
        result.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        result.put("riskLevel", risk);
        result.put("riskText", riskText(risk));
        result.put("hitCount", hits.size());
        result.put("hits", hits);
        result.put("advice", detail.get("advice"));
        result.put("ourParties", ours);
        result.put("oppParties", opps);
        result.put("thirdParties", thirds);
        return AjaxResult.success(result);
    }

    /** 最近核查记录（数组形式，供旧版前端 / 快速调用） */
    @GetMapping("/history")
    public AjaxResult history()
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, our_parties AS ourParties, opp_parties AS oppParties, third_parties AS thirdParties,"
                        + " risk_level AS riskLevel, hit_count AS hitCount, operator, create_time AS createTime"
                        + " FROM lv_conflict_log ORDER BY id DESC LIMIT 30");
        return AjaxResult.success(rows);
    }

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize)
    {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1 ");
        if (notBlank(keyword))
        {
            where.append(" AND (our_parties LIKE ? OR opp_parties LIKE ? OR third_parties LIKE ?) ");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (notBlank(riskLevel))
        {
            where.append(" AND risk_level = ? ");
            args.add(riskLevel.trim());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM lv_conflict_log" + where, Long.class, args.toArray());
        int pn = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int ps = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 200);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, our_parties AS ourParties, opp_parties AS oppParties, third_parties AS thirdParties,"
                        + " risk_level AS riskLevel, hit_count AS hitCount, operator, create_time AS createTime"
                        + " FROM lv_conflict_log" + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                pageArgs.toArray());
        TableDataInfo t = new TableDataInfo();
        t.setCode(200);
        t.setMsg("查询成功");
        t.setRows(rows);
        t.setTotal(total == null ? 0 : total);
        return t;
    }

    @GetMapping("/detail/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lv_conflict_log WHERE id = ?", id);
        if (rows.isEmpty())
        {
            return AjaxResult.error("记录不存在");
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.get("id"));
        data.put("ourParties", row.get("our_parties"));
        data.put("oppParties", row.get("opp_parties"));
        data.put("thirdParties", row.get("third_parties"));
        data.put("riskLevel", row.get("risk_level"));
        data.put("hitCount", row.get("hit_count"));
        data.put("operator", row.get("operator"));
        data.put("createTime", row.get("create_time"));
        Map<String, Object> detail = null;
        Object raw = row.get("detail_json");
        if (raw != null && !String.valueOf(raw).isEmpty())
        {
            try
            {
                detail = JSON.parseObject(String.valueOf(raw));
            }
            catch (Exception ignore)
            {
                detail = null;
            }
        }
        data.put("detail", detail);
        return AjaxResult.success(data);
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable String ids)
    {
        for (String s : ids.split(","))
        {
            if (notBlank(s))
            {
                jdbc.update("DELETE FROM lv_conflict_log WHERE id = ?", Long.valueOf(s.trim()));
            }
        }
        return AjaxResult.success("已删除");
    }

    // ------------------------------------------------------------------ 核查单导出

    @GetMapping("/export/{id}")
    public void export(@PathVariable Long id, HttpServletResponse response) throws Exception
    {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lv_conflict_log WHERE id = ?", id);
        if (rows.isEmpty())
        {
            response.sendError(404, "记录不存在");
            return;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> detail = null;
        if (row.get("detail_json") != null)
        {
            try
            {
                detail = JSON.parseObject(String.valueOf(row.get("detail_json")));
            }
            catch (Exception ignore)
            {
                detail = null;
            }
        }

        XWPFDocument doc = LvDocx.create();
        LvDocx.title(doc, "利益冲突核查单");
        String when = row.get("create_time") == null ? "" : String.valueOf(row.get("create_time"));
        LvDocx.subtitle(doc, "核查编号 CF-" + id + "　核查时间 " + when + "　核查人 " + LvDocx.str(row, "operator"));

        LvDocx.section(doc, "一、核查对象");
        LvDocx.para(doc, "我方当事人：" + LvDocx.str(row, "our_parties"));
        LvDocx.para(doc, "对方当事人：" + LvDocx.str(row, "opp_parties"));
        LvDocx.para(doc, "第三人 / 关联方：" + (LvDocx.str(row, "third_parties").isEmpty() ? "无" : LvDocx.str(row, "third_parties")));

        String risk = LvDocx.str(row, "risk_level");
        LvDocx.section(doc, "二、核查结论");
        LvDocx.para(doc, "经在全所案件台账与客户档案中交叉检索，风险等级判定为：" + riskText(risk) + "；命中记录共 "
                + LvDocx.str(row, "hit_count") + " 条。");
        String advice = "";
        if (detail != null && detail.get("advice") != null)
        {
            advice = String.valueOf(detail.get("advice"));
        }
        if (!advice.isEmpty())
        {
            LvDocx.para(doc, "处理建议：" + advice);
        }

        LvDocx.section(doc, "三、命中明细");
        List<Map<String, Object>> hits = new ArrayList<>();
        if (detail != null && detail.get("hits") instanceof List)
        {
            for (Object o : (List<?>) detail.get("hits"))
            {
                if (o instanceof Map)
                {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) o;
                    hits.add(m);
                }
            }
        }
        if (hits.isEmpty())
        {
            LvDocx.para(doc, "未命中任何既有案件或客户记录。");
        }
        else
        {
            XWPFTable table = LvDocx.table(doc, hits.size() + 1, 6,
                    new String[] { "序号", "命中当事人", "本案角色", "所在案件", "案号", "所处立场" });
            int i = 1;
            for (Map<String, Object> h : hits)
            {
                LvDocx.fillRow(table, i++, new Object[] { i - 1, LvDocx.str(h, "partyName"), LvDocx.str(h, "querySide"),
                        LvDocx.str(h, "caseName"), LvDocx.str(h, "caseNo"), LvDocx.str(h, "role") });
            }
        }

        LvDocx.section(doc, "四、声明");
        LvDocx.para(doc, "本核查基于所内案件台账、当事人信息与客户档案的现有登记数据进行，如当事人名称存在简称、错字或未登记情形，可能导致漏检。承办律师应在立案前再次口头核对，并对核查结果的完整性负责。");

        LvDocx.small(doc, "承办律师（签字）：＿＿＿＿＿＿＿＿＿＿　　日期：＿＿＿＿年＿＿月＿＿日");
        LvDocx.small(doc, "本单由 LawinJ 自动生成，数据来源：lv_case / lv_case_party / lv_client。");

        String stamp = new SimpleDateFormat("yyyyMMdd").format(new Date());
        LvDocx.download(response, doc, "利益冲突核查单-" + id + "-" + stamp + ".docx");
    }

    @GetMapping("/export-latest")
    public void exportLatest(HttpServletResponse response) throws Exception
    {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id FROM lv_conflict_log ORDER BY id DESC LIMIT 1");
        if (rows.isEmpty())
        {
            response.sendError(404, "暂无核查记录");
            return;
        }
        export(((Number) rows.get(0).get("id")).longValue(), response);
    }

    // ------------------------------------------------------------------ 内部

    private void collectHits(String party, String querySide, List<Map<String, Object>> hits, Set<String> seen)
    {
        if (hits.size() >= MAX_HITS)
        {
            return;
        }
        String like = "%" + party + "%";
        // 当事人表命中
        List<Map<String, Object>> partyRows = jdbc.queryForList(
                "SELECT p.id AS partyId, p.case_id AS caseId, p.role AS role, p.name AS partyName, p.party_kind AS partyKind,"
                        + " c.name AS caseName, c.case_no AS caseNo, c.court AS court, c.status AS status"
                        + " FROM lv_case_party p JOIN lv_case c ON c.id = p.case_id"
                        + " WHERE (c.del_flag IS NULL OR c.del_flag = '0') AND p.name LIKE ?"
                        + " ORDER BY p.case_id DESC LIMIT 50",
                like);
        for (Map<String, Object> r : partyRows)
        {
            String key = "P:" + r.get("partyId");
            if (seen.add(key))
            {
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("source", "案件当事人");
                h.put("caseId", r.get("caseId"));
                h.put("caseName", r.get("caseName"));
                h.put("caseNo", r.get("caseNo"));
                h.put("court", r.get("court"));
                h.put("partyName", r.get("partyName"));
                h.put("role", r.get("role"));
                h.put("querySide", querySide);
                h.put("opposite", isOpposite(String.valueOf(r.get("role"))));
                hits.add(h);
            }
        }
        // 案件当事人文本字段命中（历史数据只写在 lv_case.party）
        List<Map<String, Object>> caseRows = jdbc.queryForList(
                "SELECT id, name AS caseName, case_no AS caseNo, court, party, status FROM lv_case"
                        + " WHERE (del_flag IS NULL OR del_flag = '0') AND party LIKE ? ORDER BY id DESC LIMIT 20",
                like);
        for (Map<String, Object> r : caseRows)
        {
            String key = "C:" + r.get("id");
            if (seen.add(key))
            {
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("source", "案件当事人栏");
                h.put("caseId", r.get("id"));
                h.put("caseName", r.get("caseName"));
                h.put("caseNo", r.get("caseNo"));
                h.put("court", r.get("court"));
                h.put("partyName", party);
                h.put("role", r.get("party"));
                h.put("querySide", querySide);
                h.put("opposite", true);
                hits.add(h);
            }
        }
        // 客户档案命中
        List<Map<String, Object>> clientRows = jdbc.queryForList(
                "SELECT id, name, short_name AS shortName, client_type AS clientType, credit_code AS creditCode"
                        + " FROM lv_client WHERE (del_flag IS NULL OR del_flag = '0') AND (name LIKE ? OR short_name LIKE ?) LIMIT 20",
                like, like);
        for (Map<String, Object> r : clientRows)
        {
            String key = "L:" + r.get("id");
            if (seen.add(key))
            {
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("source", "客户档案");
                h.put("caseId", null);
                h.put("caseName", "客户：" + LvDocx.str(r, "name"));
                h.put("caseNo", LvDocx.str(r, "creditCode"));
                h.put("court", "");
                h.put("partyName", party);
                h.put("role", LvDocx.str(r, "clientType"));
                h.put("querySide", querySide);
                h.put("opposite", false);
                hits.add(h);
            }
        }
    }

    private boolean isOpposite(String role)
    {
        if (role == null)
        {
            return false;
        }
        for (String k : OPPOSITE_ROLES)
        {
            if (role.contains(k))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * HIGH：我方名单中的当事人在其他案件/文本中出现于对立面；
     * MEDIUM：有命中但不构成对立；CLEAR：无命中。
     */
    private String decideRisk(List<Map<String, Object>> hits)
    {
        if (hits.isEmpty())
        {
            return "CLEAR";
        }
        for (Map<String, Object> h : hits)
        {
            boolean ours = "我方".equals(h.get("querySide"));
            boolean opposite = Boolean.TRUE.equals(h.get("opposite"));
            if (ours && opposite)
            {
                return "HIGH";
            }
        }
        // 对方名单命中既往客户档案，同样提示关注
        for (Map<String, Object> h : hits)
        {
            if ("对方".equals(h.get("querySide")) && "客户档案".equals(h.get("source")))
            {
                return "MEDIUM";
            }
        }
        return "MEDIUM";
    }

    private String advice(String risk, List<Map<String, Object>> hits)
    {
        if ("CLEAR".equals(risk))
        {
            return "未发现冲突，可正常承接；建议留存本核查单备查。";
        }
        if ("HIGH".equals(risk))
        {
            return "存在实质冲突风险：我方拟委托方与既存案件的对立面当事人重合，应立即停止接洽，按《律师执业行为规范》进行冲突审查并取得书面豁免后方可承接。";
        }
        return "存在同名记录但未能在对立面确认，建议核对当事人全称、统一社会信用代码与住所，必要时取得对方书面确认后再行承接。";
    }

    private String riskText(String risk)
    {
        if ("HIGH".equals(risk))
        {
            return "高风险（存在对立面重合）";
        }
        if ("MEDIUM".equals(risk))
        {
            return "中风险（存在同名记录）";
        }
        if ("CLEAR".equals(risk))
        {
            return "无冲突";
        }
        return risk == null ? "" : risk;
    }

    private static List<String> splitParties(String raw)
    {
        List<String> list = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty())
        {
            return list;
        }
        for (String s : raw.split("[,，;；、\\s]+"))
        {
            String t = s.trim();
            if (t.length() >= 2 && !list.contains(t))
            {
                list.add(t);
            }
        }
        return list;
    }

    private static String asStr(Object o)
    {
        return o == null ? null : String.valueOf(o);
    }

    private static String cut(String s, int max)
    {
        if (s == null)
        {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static boolean notBlank(String s)
    {
        return s != null && !s.trim().isEmpty();
    }

    private static String safeUsername()
    {
        try
        {
            String u = SecurityUtils.getUsername();
            return u == null ? "admin" : u;
        }
        catch (Exception e)
        {
            return "admin";
        }
    }
}
