package com.ruoyi.lvheng.cases.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.core.util.LvDocx;

/**
 * 证据目录与质证意见表（模块二）
 *
 * 1. 汇总某案全部证据（我方 our / 对方 theirs），带出证明目的与既有质证意见；
 * 2. 质证意见可挂接「最高法实务答复库」条目（kbId + 条号 + 说理），形成可引用的质证段落；
 * 3. 一键导出《证据目录及质证意见表》Word，可直接用于开庭。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/evidence-doc")
public class LvEvidenceDocController
{
    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------------ 目录

    @GetMapping("/directory")
    public AjaxResult directory(@RequestParam Long caseId, @RequestParam(required = false) String side)
    {
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> caseRow = first(jdbc.queryForList(
                "SELECT id, name AS caseName, case_no AS caseNo, court, case_type_code AS caseTypeCode, stage FROM lv_case WHERE id = ?", caseId));
        data.put("caseInfo", caseRow == null ? new LinkedHashMap<>() : caseRow);

        List<Map<String, Object>> exams = jdbc.queryForList(
                "SELECT id, case_id AS caseId, evidence_id AS evidenceId, side, stance, kb_id AS kbId, kb_title AS kbTitle,"
                        + " kb_no AS kbNo, kb_article AS kbArticle, argument, basis, sort_no AS sortNo"
                        + " FROM lv_evidence_exam WHERE case_id = ? AND (del_flag IS NULL OR del_flag = '0') ORDER BY sort_no, id",
                caseId);
        Map<Long, List<Map<String, Object>>> examMap = new LinkedHashMap<>();
        for (Map<String, Object> e : exams)
        {
            Long evId = e.get("evidenceId") == null ? -1L : ((Number) e.get("evidenceId")).longValue();
            examMap.computeIfAbsent(evId, k -> new ArrayList<>()).add(e);
        }

        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT id, case_id AS caseId, side, seq, name, kind, pages, original, purpose, cross_exam AS crossExam,"
                        + " cross_exam_real AS crossExamReal, cross_exam_legal AS crossExamLegal, cross_exam_relevance AS crossExamRelevance,"
                        + " verified, doc_id AS docId FROM lv_evidence WHERE case_id = ?"
                        + " AND (del_flag IS NULL OR del_flag = '0') AND (? IS NULL OR side = ?) ORDER BY side DESC, seq, id",
                caseId, blankToNull(side), blankToNull(side));
        for (Map<String, Object> it : items)
        {
            Long id = ((Number) it.get("id")).longValue();
            it.put("exams", examMap.getOrDefault(id, new ArrayList<>()));
        }
        data.put("items", items);
        data.put("exams", exams);
        data.put("ourCount", items.stream().filter(i -> "our".equals(String.valueOf(i.get("side")))).count());
        data.put("theirCount", items.stream().filter(i -> "theirs".equals(String.valueOf(i.get("side")))).count());
        return AjaxResult.success(data);
    }

    // ------------------------------------------------------------------ 质证意见 CRUD

    @GetMapping("/exam/list")
    public AjaxResult examList(@RequestParam Long caseId)
    {
        return AjaxResult.success(jdbc.queryForList(
                "SELECT id, case_id AS caseId, evidence_id AS evidenceId, side, stance, kb_id AS kbId, kb_title AS kbTitle,"
                        + " kb_no AS kbNo, kb_article AS kbArticle, argument, basis, sort_no AS sortNo"
                        + " FROM lv_evidence_exam WHERE case_id = ? AND (del_flag IS NULL OR del_flag = '0') ORDER BY sort_no, id",
                caseId));
    }

    @PostMapping("/exam")
    public AjaxResult saveExam(@RequestBody Map<String, Object> body)
    {
        Long caseId = toLong(body.get("caseId"));
        if (caseId == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        Long id = toLong(body.get("id"));
        String side = body.get("side") == null ? "our" : String.valueOf(body.get("side"));
        Long evidenceId = toLong(body.get("evidenceId"));
        Long kbId = toLong(body.get("kbId"));
        String stance = str(body.get("stance"));
        String kbTitle = str(body.get("kbTitle"));
        String kbNo = str(body.get("kbNo"));
        String kbArticle = str(body.get("kbArticle"));
        String argument = str(body.get("argument"));
        String basis = str(body.get("basis"));
        int sortNo = body.get("sortNo") == null ? 0 : ((Number) body.get("sortNo")).intValue();

        if (id == null)
        {
            jdbc.update("INSERT INTO lv_evidence_exam (case_id, evidence_id, side, stance, kb_id, kb_title, kb_no, kb_article, argument, basis, sort_no, create_time)"
                    + " VALUES (?,?,?,?,?,?,?,?,?,?,?,NOW())",
                    caseId, evidenceId, side, stance, kbId, kbTitle, kbNo, kbArticle, argument, basis, sortNo);
            List<Map<String, Object>> r = jdbc.queryForList("SELECT LAST_INSERT_ID() AS id");
            id = ((Number) r.get(0).get("id")).longValue();
        }
        else
        {
            jdbc.update("UPDATE lv_evidence_exam SET evidence_id = ?, side = ?, stance = ?, kb_id = ?, kb_title = ?, kb_no = ?,"
                    + " kb_article = ?, argument = ?, basis = ?, sort_no = ?, update_time = NOW() WHERE id = ?",
                    evidenceId, side, stance, kbId, kbTitle, kbNo, kbArticle, argument, basis, sortNo, id);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        return AjaxResult.success("已保存", data);
    }

    @DeleteMapping("/exam/{ids}")
    public AjaxResult removeExam(@PathVariable String ids)
    {
        for (String s : ids.split(","))
        {
            if (!s.trim().isEmpty())
            {
                jdbc.update("UPDATE lv_evidence_exam SET del_flag = '2' WHERE id = ?", Long.valueOf(s.trim()));
            }
        }
        return AjaxResult.success("已删除");
    }

    // ------------------------------------------------------------------ 答复库联动

    /** 按关键词在最高法实务答复库中检索可引用的说理段落 */
    @GetMapping("/kb-suggest")
    public AjaxResult kbSuggest(@RequestParam(required = false) String keyword, @RequestParam(required = false) String category)
    {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty())
        {
            return AjaxResult.success(new ArrayList<>());
        }
        String like = "%" + kw + "%";
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, short_title AS shortTitle, core_article AS coreArticle, doc_number AS docNumber, category,"
                        + " gist, argument_text AS argumentText, validity_status AS validityStatus"
                        + " FROM lv_kb_doc WHERE (short_title LIKE ? OR core_article LIKE ? OR gist LIKE ? OR argument_text LIKE ? OR keywords LIKE ?)"
                        + " AND (? IS NULL OR category = ?) ORDER BY CASE WHEN short_title LIKE ? THEN 0 ELSE 1 END, id DESC LIMIT 12",
                like, like, like, like, like, blankToNull(category), blankToNull(category), like);
        return AjaxResult.success(rows);
    }

    // ------------------------------------------------------------------ Word 导出

    @GetMapping("/export/word")
    public void exportWord(@RequestParam Long caseId, @RequestParam(required = false, defaultValue = "both") String side,
            HttpServletResponse response) throws Exception
    {
        Map<String, Object> caseRow = first(jdbc.queryForList(
                "SELECT name AS caseName, case_no AS caseNo, court FROM lv_case WHERE id = ?", caseId));
        String caseName = caseRow == null ? "案件" : LvDocx.str(caseRow, "caseName");
        String caseNo = caseRow == null ? "" : LvDocx.str(caseRow, "caseNo");
        String court = caseRow == null ? "" : LvDocx.str(caseRow, "court");

        String sideFilter = "both".equals(side) ? null : side;
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT id, side, seq, name, kind, pages, original, purpose, cross_exam AS crossExam, verified"
                        + " FROM lv_evidence WHERE case_id = ? AND (del_flag IS NULL OR del_flag = '0')"
                        + " AND (? IS NULL OR side = ?) ORDER BY side DESC, seq, id",
                caseId, sideFilter, sideFilter);

        Map<Long, String> examText = new LinkedHashMap<>();
        for (Map<String, Object> e : jdbc.queryForList(
                "SELECT evidence_id AS evidenceId, argument, basis, kb_no AS kbNo, kb_article AS kbArticle, stance"
                        + " FROM lv_evidence_exam WHERE case_id = ? AND (del_flag IS NULL OR del_flag = '0') ORDER BY sort_no, id", caseId))
        {
            Object ev = e.get("evidenceId");
            if (ev == null)
            {
                continue;
            }
            Long k = ((Number) ev).longValue();
            StringBuilder sb = new StringBuilder();
            if (!LvDocx.str(e, "stance").isEmpty())
            {
                sb.append("【").append(LvDocx.str(e, "stance")).append("】");
            }
            sb.append(LvDocx.str(e, "argument"));
            if (!LvDocx.str(e, "basis").isEmpty())
            {
                sb.append(" 依据：").append(LvDocx.str(e, "basis"));
            }
            String no = LvDocx.str(e, "kbNo");
            String art = LvDocx.str(e, "kbArticle");
            if (!no.isEmpty() || !art.isEmpty())
            {
                sb.append("（").append(no).append(no.isEmpty() || art.isEmpty() ? "" : " ").append(art).append("）");
            }
            examText.merge(k, sb.toString(), (a, b) -> a + "\n" + b);
        }

        XWPFDocument doc = LvDocx.create();
        LvDocx.title(doc, "证据目录及质证意见表");
        LvDocx.subtitle(doc, "案件：" + caseName + "　案号：" + (caseNo.isEmpty() ? "未立案" : caseNo)
                + (court.isEmpty() ? "" : "　受理法院：" + court));
        LvDocx.para(doc, "现就本案证据提交及对方证据的质证意见，列表说明如下：");

        int ourSeq = 0;
        int theirSeq = 0;
        for (String group : new String[] { "our", "theirs" })
        {
            List<Map<String, Object>> groupItems = new ArrayList<>();
            for (Map<String, Object> it : items)
            {
                if (group.equals(String.valueOf(it.get("side"))))
                {
                    groupItems.add(it);
                }
            }
            if (groupItems.isEmpty())
            {
                continue;
            }
            LvDocx.section(doc, "our".equals(group) ? "一、我方证据" : "二、对方证据及质证意见");
            XWPFTable table = LvDocx.table(doc, groupItems.size() + 1, 7,
                    new String[] { "序号", "证据名称", "种类", "页数", "原件", "证明目的", "质证意见" });
            int row = 1;
            for (Map<String, Object> it : groupItems)
            {
                String label;
                if ("our".equals(group))
                {
                    label = "证据" + (++ourSeq);
                }
                else
                {
                    label = "被" + (++theirSeq);
                }
                String exam = examText.get(((Number) it.get("id")).longValue());
                if (exam == null || exam.isEmpty())
                {
                    exam = LvDocx.str(it, "crossExam");
                }
                LvDocx.fillRow(table, row++, new Object[] { label, LvDocx.str(it, "name"), LvDocx.str(it, "kind"),
                        LvDocx.str(it, "pages"), LvDocx.str(it, "original"), LvDocx.str(it, "purpose"), exam });
            }
        }
        if (items.isEmpty())
        {
            LvDocx.para(doc, "本案尚未登记证据材料，请先在「案件中心 — 证据链」中录入后再导出。");
        }

        LvDocx.section(doc, "三、说明");
        LvDocx.para(doc, "1. 上表所列证据均已在案卷中登记，原件（或原始载体）在开庭时出示核对；");
        LvDocx.para(doc, "2. 质证意见部分引用的裁判规则，可在「最高法实务答复库」中检索原文并插入文书；");
        LvDocx.para(doc, "3. 本表由 LawinJ 依据案卷证据清单生成，如有补充以当庭提交为准。");

        LvDocx.small(doc, "提交人（签字）：＿＿＿＿＿＿＿＿＿＿　　日期：＿＿＿＿年＿＿月＿＿日");
        String stamp = new SimpleDateFormat("yyyyMMdd").format(new Date());
        LvDocx.download(response, doc, "证据目录及质证意见表-" + caseId + "-" + stamp + ".docx");
    }

    // ------------------------------------------------------------------ 内部

    private static Map<String, Object> first(List<Map<String, Object>> rows)
    {
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    private static String str(Object o)
    {
        return o == null ? "" : String.valueOf(o);
    }

    private static Long toLong(Object o)
    {
        if (o == null || String.valueOf(o).trim().isEmpty())
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(o).trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static String blankToNull(String s)
    {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
