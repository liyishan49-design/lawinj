package com.ruoyi.lvheng.calc.controller;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.core.util.LvDocx;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 常顾服务工时月报 + 结案电子卷宗（模块五）
 *
 * 1. 常顾工时：录入、按月汇总、Word 月报；
 * 2. 结案卷宗：按「诉讼文书 / 证据材料 / 庭审笔录 / 裁判文书」四分册自动归类，
 *    一键打包 .zip（含《卷宗目录》Word 与 manifest.json）。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/archive")
public class LvArchiveReportController extends BaseController
{
    private static final List<String> VOLUMES = Arrays.asList("诉讼文书", "证据材料", "庭审笔录", "裁判文书");

    private static final String[] LITIGATION_WORDS = { "起诉状", "答辩状", "上诉状", "申请书", "代理词", "授权委托书",
            "送达地址确认书", "举证通知书", "受理通知书", "应诉通知书", "传票", "管辖异议", "保全申请" };

    private static final String[] JUDGMENT_WORDS = { "判决书", "裁定书", "调解书", "决定书", "支付令", "仲裁裁决书" };

    private static final String[] HEARING_WORDS = { "庭审笔录", "开庭笔录", "庭审记录", "质证笔录", "调查笔录" };

    @Value("${lvheng.file.root:D:/律衡/data/files}")
    private String fileRoot;

    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------------ 常顾工时

    @GetMapping("/retainer/list")
    public TableDataInfo retainerList(@RequestParam(required = false) Long clientId,
            @RequestParam(required = false) String clientName,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String lawyer)
    {
        startPage();
        StringBuilder sql = new StringBuilder(
                "SELECT id, client_id AS clientId, client_name AS clientName, case_id AS caseId, work_date AS workDate,"
                        + " lawyer, hours, item, note, billable, create_time AS createTime FROM lv_retainer_hour WHERE del_flag = '0'");
        List<Object> args = new ArrayList<>();
        if (clientId != null)
        {
            sql.append(" AND client_id = ?");
            args.add(clientId);
        }
        if (notBlank(clientName))
        {
            sql.append(" AND client_name LIKE ?");
            args.add("%" + clientName.trim() + "%");
        }
        if (notBlank(month))
        {
            sql.append(" AND DATE_FORMAT(work_date, '%Y-%m') = ?");
            args.add(month.trim());
        }
        if (notBlank(lawyer))
        {
            sql.append(" AND lawyer = ?");
            args.add(lawyer.trim());
        }
        sql.append(" ORDER BY work_date DESC, id DESC");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());
        return getDataTable(rows);
    }

    @PostMapping("/retainer")
    @Transactional
    public AjaxResult saveRetainer(@RequestBody Map<String, Object> body)
    {
        Long id = longOf(body.get("id"));
        String clientName = str(body.get("clientName"));
        String workDate = str(body.get("workDate"));
        BigDecimal hours = bdOf(body.get("hours"));
        if (clientName.isEmpty())
        {
            return AjaxResult.error("请填写客户名称");
        }
        if (workDate.isEmpty())
        {
            return AjaxResult.error("请填写工作日期");
        }
        if (hours.signum() <= 0)
        {
            return AjaxResult.error("工时应大于 0");
        }
        Object billable = truthy(body.get("billable")) || body.get("billable") == null ? "1" : "0";
        if (id == null)
        {
            jdbc.update("INSERT INTO lv_retainer_hour (client_id, client_name, case_id, work_date, lawyer, hours, item, note,"
                    + " billable, create_by, create_time) VALUES (?,?,?,?,?,?,?,?,?,?,NOW())",
                    longOf(body.get("clientId")), clientName, longOf(body.get("caseId")), workDate,
                    str(body.get("lawyer")), hours, str(body.get("item")), str(body.get("note")), billable,
                    getUsername());
            id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        }
        else
        {
            jdbc.update("UPDATE lv_retainer_hour SET client_id=?, client_name=?, case_id=?, work_date=?, lawyer=?,"
                    + " hours=?, item=?, note=?, billable=? WHERE id=?",
                    longOf(body.get("clientId")), clientName, longOf(body.get("caseId")), workDate,
                    str(body.get("lawyer")), hours, str(body.get("item")), str(body.get("note")), billable, id);
        }
        return AjaxResult.success("已保存", id);
    }

    @DeleteMapping("/retainer/{ids}")
    public AjaxResult deleteRetainer(@PathVariable String ids)
    {
        for (String s : ids.split(","))
        {
            Long id = longOf(s);
            if (id != null)
            {
                jdbc.update("UPDATE lv_retainer_hour SET del_flag = '2' WHERE id = ?", id);
            }
        }
        return AjaxResult.success("已删除");
    }

    @GetMapping("/retainer/summary")
    public AjaxResult retainerSummary(@RequestParam String month)
    {
        List<Map<String, Object>> byClient = jdbc.queryForList(
                "SELECT client_name AS name, SUM(hours) AS hours, COUNT(*) AS entries,"
                        + " SUM(CASE WHEN billable = '1' THEN hours ELSE 0 END) AS billableHours"
                        + " FROM lv_retainer_hour WHERE del_flag='0' AND DATE_FORMAT(work_date,'%Y-%m')=? GROUP BY client_name"
                        + " ORDER BY hours DESC",
                month);
        List<Map<String, Object>> byLawyer = jdbc.queryForList(
                "SELECT lawyer AS name, SUM(hours) AS hours, COUNT(*) AS entries FROM lv_retainer_hour"
                        + " WHERE del_flag='0' AND DATE_FORMAT(work_date,'%Y-%m')=? GROUP BY lawyer ORDER BY hours DESC",
                month);
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> m : byClient)
        {
            total = total.add(bdOf(m.get("hours")));
        }
        // 逐日明细（Word 月报用）
        List<Map<String, Object>> daily = jdbc.queryForList(
                "SELECT work_date AS workDate, client_name AS clientName, lawyer, hours, item, note, billable"
                        + " FROM lv_retainer_hour WHERE del_flag='0' AND DATE_FORMAT(work_date,'%Y-%m')=?"
                        + " ORDER BY work_date, client_name, id",
                month);
        for (Map<String, Object> m : daily)
        {
            m.put("hours", bdOf(m.get("hours")).setScale(2, RoundingMode.HALF_UP));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("month", month);
        data.put("totalHours", total.setScale(2, RoundingMode.HALF_UP));
        data.put("clientCount", byClient.size());
        data.put("entryCount", daily.size());
        data.put("byClient", byClient);
        data.put("byLawyer", byLawyer);
        data.put("daily", daily);
        return AjaxResult.success(data);
    }

    /** 常顾服务工时月报 Word */
    @GetMapping("/retainer/monthly-word")
    public void monthlyWord(@RequestParam String month, HttpServletResponse response) throws Exception
    {
        AjaxResult r = retainerSummary(month);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) r.get("data");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> byClient = (List<Map<String, Object>>) data.get("byClient");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> byLawyer = (List<Map<String, Object>>) data.get("byLawyer");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> daily = (List<Map<String, Object>>) data.get("daily");

        XWPFDocument doc = LvDocx.create();
        LvDocx.title(doc, "常年法律顾问服务工时月报");
        LvDocx.subtitle(doc, "统计期间：" + month + "　　出具日期：" + LocalDate.now() + "　　制表：" + getUsername());
        LvDocx.section(doc, "一、总体情况");
        LvDocx.para(doc, "本月共为 " + data.get("clientCount") + " 家顾问单位提供服务，登记工作记录 "
                + data.get("entryCount") + " 条，累计工时 " + data.get("totalHours") + " 小时。");

        LvDocx.section(doc, "二、按客户汇总");
        LvDocx.table(doc, byClient,
                new String[] { "顾问单位", "工时（小时）", "记录数", "计费工时" },
                new String[] { "name", "hours", "entries", "billableHours" },
                new float[] { 3f, 1.4f, 1f, 1.4f });

        LvDocx.section(doc, "三、按承办人汇总");
        LvDocx.table(doc, byLawyer,
                new String[] { "承办人", "工时（小时）", "记录数" },
                new String[] { "name", "hours", "entries" },
                new float[] { 2.4f, 1.6f, 1.2f });

        LvDocx.section(doc, "四、工作明细");
        for (Map<String, Object> m : daily)
        {
            String line = str(m.get("workDate")) + "　" + str(m.get("clientName")) + "　"
                    + str(m.get("lawyer")) + "　" + str(m.get("hours")) + " 小时　"
                    + str(m.get("item"));
            if (notBlank(str(m.get("note"))))
            {
                line += "（" + str(m.get("note")) + "）";
            }
            LvDocx.small(doc, line);
        }

        LvDocx.section(doc, "五、确认");
        LvDocx.para(doc, "以上工时记录经承办律师核对无误，作为顾问服务履约与结算依据。");
        LvDocx.para(doc, "");
        LvDocx.para(doc, "客户确认（签章）：____________________　　　　顾问单位（盖章）：____________________");
        LvDocx.para(doc, "日期：____________________　　　　　　　　　日期：____________________");

        LvDocx.download(response, doc, "顾问服务工时月报_" + month + ".docx");
    }

    // ------------------------------------------------------------------ 结案卷宗

    @GetMapping("/volume/list")
    public AjaxResult volumeList(@RequestParam Long caseId)
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, case_id AS caseId, volume, doc_name AS docName, doc_path AS docPath, source, sort_no AS sortNo,"
                        + " create_time AS createTime FROM lv_archive_volume WHERE case_id = ? ORDER BY"
                        + " FIELD(volume,'诉讼文书','证据材料','庭审笔录','裁判文书'), sort_no, id",
                caseId);
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (String v : VOLUMES)
        {
            grouped.put(v, new ArrayList<>());
        }
        for (Map<String, Object> row : rows)
        {
            grouped.computeIfAbsent(str(row.get("volume")), k -> new ArrayList<>()).add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseId", caseId);
        data.put("volumes", VOLUMES);
        data.put("grouped", grouped);
        data.put("total", rows.size());
        data.put("case", caseBrief(caseId));
        return AjaxResult.success(data);
    }

    @PostMapping("/volume")
    public AjaxResult saveVolume(@RequestBody Map<String, Object> body)
    {
        Long caseId = longOf(body.get("caseId"));
        if (caseId == null)
        {
            return AjaxResult.error("请先选择案件");
        }
        String volume = str(body.get("volume"));
        if (!VOLUMES.contains(volume))
        {
            return AjaxResult.error("分册应为：" + String.join(" / ", VOLUMES));
        }
        String docName = str(body.get("docName"));
        if (docName.isEmpty())
        {
            return AjaxResult.error("请填写材料名称");
        }
        Long id = longOf(body.get("id"));
        if (id == null)
        {
            jdbc.update("INSERT INTO lv_archive_volume (case_id, volume, doc_name, doc_path, source, sort_no, create_time)"
                    + " VALUES (?,?,?,?,?,?,NOW())", caseId, volume, docName, str(body.get("docPath")),
                    str(body.get("source")).isEmpty() ? "manual" : str(body.get("source")), intOf(body.get("sortNo")));
            id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        }
        else
        {
            jdbc.update("UPDATE lv_archive_volume SET volume=?, doc_name=?, doc_path=?, sort_no=? WHERE id=?",
                    volume, docName, str(body.get("docPath")), intOf(body.get("sortNo")), id);
        }
        return AjaxResult.success("已保存", id);
    }

    @DeleteMapping("/volume/{ids}")
    public AjaxResult deleteVolume(@PathVariable String ids)
    {
        for (String s : ids.split(","))
        {
            Long id = longOf(s);
            if (id != null)
            {
                jdbc.update("DELETE FROM lv_archive_volume WHERE id = ?", id);
            }
        }
        return AjaxResult.success("已删除");
    }

    /** 自动归类：案卷文件 + 已生成文书 + 时间轴 */
    @PostMapping("/volume/auto")
    @Transactional
    public AjaxResult autoClassify(@RequestBody Map<String, Object> body)
    {
        Long caseId = longOf(body.get("caseId"));
        if (caseId == null)
        {
            return AjaxResult.error("请先选择案件");
        }
        boolean replace = truthy(body.get("replace"));
        if (replace)
        {
            jdbc.update("DELETE FROM lv_archive_volume WHERE case_id = ? AND source = 'auto'", caseId);
        }

        int added = 0;
        // 1) 案卷文件（lv_evidence_doc）
        List<Map<String, Object>> docs = jdbc.queryForList(
                "SELECT id, name, stored_path AS storedPath, kind FROM lv_evidence_doc WHERE case_id = ? AND del_flag = '0'",
                caseId);
        for (Map<String, Object> d : docs)
        {
            String name = str(d.get("name"));
            String volume = classify(name, str(d.get("kind")));
            added += insertIfAbsent(caseId, volume, name, str(d.get("storedPath")), "auto");
        }
        // 2) 已生成文书（lv_document）
        List<Map<String, Object>> documents = jdbc.queryForList(
                "SELECT id, title FROM lv_document WHERE case_id = ? AND del_flag = '0'", caseId);
        for (Map<String, Object> d : documents)
        {
            String title = str(d.get("title"));
            String volume = classify(title, "");
            added += insertIfAbsent(caseId, volume, title + "（系统文书）", "doc:" + d.get("id"), "auto");
        }
        // 3) 时间轴中的庭审 / 裁判节点
        List<Map<String, Object>> events = jdbc.queryForList(
                "SELECT id, kind, title, event_date AS eventDate FROM lv_timeline WHERE case_id = ?", caseId);
        for (Map<String, Object> e : events)
        {
            String kind = str(e.get("kind"));
            String volume = "litigation".equals(kind) || "hearing".equals(kind) || "trial".equals(kind) ? "庭审笔录" : null;
            if (volume != null)
            {
                added += insertIfAbsent(caseId, volume,
                        str(e.get("eventDate")) + " " + str(e.get("title")) + "（时间轴节点）", "timeline:" + e.get("id"), "auto");
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseId", caseId);
        data.put("added", added);
        data.put("replace", replace);
        return AjaxResult.success("自动归类完成，新增 " + added + " 条", data);
    }

    private int insertIfAbsent(Long caseId, String volume, String docName, String path, String source)
    {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lv_archive_volume WHERE case_id = ? AND volume = ? AND doc_name = ?",
                Integer.class, caseId, volume, docName);
        if (c != null && c > 0)
        {
            return 0;
        }
        jdbc.update("INSERT INTO lv_archive_volume (case_id, volume, doc_name, doc_path, source, sort_no, create_time)"
                + " VALUES (?,?,?,?,?,0,NOW())", caseId, volume, docName, path, source);
        return 1;
    }

    private String classify(String name, String kind)
    {
        String text = (name == null ? "" : name) + (kind == null ? "" : kind);
        for (String w : JUDGMENT_WORDS)
        {
            if (text.contains(w))
            {
                return "裁判文书";
            }
        }
        for (String w : HEARING_WORDS)
        {
            if (text.contains(w))
            {
                return "庭审笔录";
            }
        }
        for (String w : LITIGATION_WORDS)
        {
            if (text.contains(w))
            {
                return "诉讼文书";
            }
        }
        return "证据材料";
    }

    /** 卷宗目录预览（不打包） */
    @GetMapping("/volume/preview")
    public AjaxResult volumePreview(@RequestParam Long caseId)
    {
        Map<String, Object> data = volumeList(caseId).get("data") == null ? new LinkedHashMap<>()
                : castMap(volumeList(caseId).get("data"));
        return AjaxResult.success(data);
    }

    /** 结案电子卷宗四分册 zip */
    @GetMapping("/volume/zip")
    public void volumeZip(@RequestParam Long caseId, HttpServletResponse response) throws Exception
    {
        Map<String, Object> caseInfo = caseBrief(caseId);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, case_id AS caseId, volume, doc_name AS docName, doc_path AS docPath, source, sort_no AS sortNo"
                        + " FROM lv_archive_volume WHERE case_id = ? ORDER BY"
                        + " FIELD(volume,'诉讼文书','证据材料','庭审笔录','裁判文书'), sort_no, id",
                caseId);

        String caseName = str(caseInfo.get("caseName"));
        String caseNo = str(caseInfo.get("caseNo"));
        String zipName = "电子卷宗_" + (caseNo.isEmpty() ? caseName : caseNo) + ".zip";

        response.setContentType("application/zip");
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + java.net.URLEncoder.encode(zipName, StandardCharsets.UTF_8).replace("+", "%20"));

        List<String> missing = new ArrayList<>();
        List<Map<String, Object>> manifest = new ArrayList<>();
        try (ZipOutputStream zos = new ZipOutputStream(response.getOutputStream(), StandardCharsets.UTF_8))
        {
            // 四分册目录占位
            for (String v : VOLUMES)
            {
                zos.putNextEntry(new ZipEntry(v + "/"));
                zos.closeEntry();
            }

            Map<String, Integer> counters = new LinkedHashMap<>();
            for (String v : VOLUMES)
            {
                counters.put(v, 0);
            }

            for (Map<String, Object> row : rows)
            {
                String volume = str(row.get("volume"));
                if (!VOLUMES.contains(volume))
                {
                    volume = "证据材料";
                }
                String docName = str(row.get("docName"));
                String path = str(row.get("docPath"));
                int seq = counters.get(volume) + 1;
                counters.put(volume, seq);
                String safe = docName.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (safe.length() > 70)
                {
                    safe = safe.substring(0, 70);
                }
                String entryName = volume + "/" + String.format("%02d_", seq) + safe;

                boolean written = false;
                byte[] content = null;
                if (path.startsWith("doc:"))
                {
                    Long docId = longOf(path.substring(4));
                    List<Map<String, Object>> ds = jdbc.queryForList(
                            "SELECT title, CAST(content AS CHAR) AS content FROM lv_document WHERE id = ?", docId);
                    if (!ds.isEmpty())
                    {
                        String body = str(ds.get(0).get("content"));
                        content = body.getBytes(StandardCharsets.UTF_8);
                        entryName = entryName.endsWith(".txt") ? entryName : entryName + ".txt";
                        written = true;
                    }
                }
                else if (!path.isEmpty() && !path.startsWith("timeline:"))
                {
                    Path p = resolve(path);
                    if (p != null && Files.isRegularFile(p))
                    {
                        content = Files.readAllBytes(p);
                        String ext = extension(p.getFileName().toString());
                        if (!entryName.toLowerCase().endsWith(ext))
                        {
                            entryName += ext;
                        }
                        written = true;
                    }
                    else
                    {
                        missing.add(volume + " / " + docName + "（原文件缺失：" + path + "）");
                    }
                }
                else
                {
                    // 时间轴节点：写一条索引文本
                    content = ("案件：" + caseName + "\n节点：" + docName + "\n来源：时间轴（无独立文件）")
                            .getBytes(StandardCharsets.UTF_8);
                    entryName = entryName.endsWith(".txt") ? entryName : entryName + ".txt";
                    written = true;
                }

                if (written && content != null)
                {
                    zos.putNextEntry(new ZipEntry(entryName));
                    zos.write(content);
                    zos.closeEntry();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("volume", volume);
                    m.put("seq", seq);
                    m.put("name", docName);
                    m.put("entry", entryName);
                    m.put("bytes", content.length);
                    manifest.add(m);
                }
            }

            // 卷宗目录 Word
            XWPFDocument doc = LvDocx.create();
            LvDocx.title(doc, "结案电子卷宗目录");
            LvDocx.subtitle(doc, "案件：" + caseName + "　　案号：" + caseNo + "　　归档日期：" + LocalDate.now());
            LvDocx.para(doc, "本卷宗共 " + VOLUMES.size() + " 册，" + manifest.size() + " 份材料，按下列顺序排列：");
            for (String v : VOLUMES)
            {
                LvDocx.section(doc, v + "（" + counters.get(v) + " 份）");
                List<Map<String, Object>> sub = manifest.stream().filter(m -> v.equals(m.get("volume")))
                        .collect(Collectors.toList());
                if (sub.isEmpty())
                {
                    LvDocx.small(doc, "（本册暂无材料）");
                }
                for (Map<String, Object> m : sub)
                {
                    LvDocx.small(doc, "第" + m.get("seq") + "份　" + m.get("name"));
                }
            }
            if (!missing.isEmpty())
            {
                LvDocx.section(doc, "缺失材料提示");
                for (String s : missing)
                {
                    LvDocx.small(doc, s);
                }
            }
            zos.putNextEntry(new ZipEntry("卷宗目录.docx"));
            zos.write(LvDocx.bytes(doc));
            zos.closeEntry();

            StringBuilder json = new StringBuilder("{\n  \"caseId\": " + caseId + ",\n  \"caseName\": \""
                    + escape(caseName) + "\",\n  \"caseNo\": \"" + escape(caseNo) + "\",\n  \"archivedAt\": \""
                    + LocalDate.now() + "\",\n  \"volumes\": [");
            for (int i = 0; i < VOLUMES.size(); i++)
            {
                json.append(i == 0 ? "" : ", ").append("\"").append(VOLUMES.get(i)).append("\"");
            }
            json.append("],\n  \"files\": [");
            for (int i = 0; i < manifest.size(); i++)
            {
                Map<String, Object> m = manifest.get(i);
                json.append(i == 0 ? "" : ",").append("\n    {\"volume\": \"").append(escape(str(m.get("volume"))))
                        .append("\", \"name\": \"").append(escape(str(m.get("name")))).append("\", \"entry\": \"")
                        .append(escape(str(m.get("entry")))).append("\"}");
            }
            json.append("\n  ]\n}\n");
            zos.putNextEntry(new ZipEntry("manifest.json"));
            zos.write(json.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }

    // ------------------------------------------------------------------ 内部

    private Map<String, Object> caseBrief(Long caseId)
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name AS caseName, case_no AS caseNo, case_type_code AS caseTypeCode, amount, stage, status, court,"
                        + " hearing_date AS hearingDate FROM lv_case WHERE id = ?", caseId);
        return rows.isEmpty() ? new LinkedHashMap<>() : rows.get(0);
    }

    private Path resolve(String storedPath)
    {
        try
        {
            Path p = Paths.get(storedPath);
            if (p.isAbsolute())
            {
                return p;
            }
            File base = new File(fileRoot);
            return new File(base, storedPath).toPath();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static String extension(String name)
    {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i).toLowerCase();
    }

    private static String escape(String s)
    {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static boolean notBlank(String s)
    {
        return s != null && !s.trim().isEmpty();
    }

    private static Long longOf(Object v)
    {
        if (v == null)
        {
            return null;
        }
        if (v instanceof Number)
        {
            return ((Number) v).longValue();
        }
        try
        {
            String s = String.valueOf(v).trim();
            return s.isEmpty() ? null : Long.valueOf(s);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static Integer intOf(Object v)
    {
        if (v == null)
        {
            return 0;
        }
        if (v instanceof Number)
        {
            return ((Number) v).intValue();
        }
        try
        {
            return Integer.valueOf(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    private static BigDecimal bdOf(Object v)
    {
        if (v == null)
        {
            return BigDecimal.ZERO;
        }
        if (v instanceof BigDecimal)
        {
            return (BigDecimal) v;
        }
        if (v instanceof Number)
        {
            return new BigDecimal(String.valueOf(v));
        }
        try
        {
            return new BigDecimal(String.valueOf(v).replace(",", "").trim());
        }
        catch (NumberFormatException e)
        {
            return BigDecimal.ZERO;
        }
    }

    private static String str(Object v)
    {
        return v == null ? "" : String.valueOf(v);
    }

    private static boolean truthy(Object v)
    {
        if (v == null)
        {
            return false;
        }
        if (v instanceof Boolean)
        {
            return (Boolean) v;
        }
        String s = String.valueOf(v).trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s) || "是".equals(s);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o)
    {
        return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
    }
}
