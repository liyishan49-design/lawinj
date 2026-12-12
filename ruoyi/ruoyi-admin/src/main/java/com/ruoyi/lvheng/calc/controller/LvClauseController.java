package com.ruoyi.lvheng.calc.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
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
import com.ruoyi.lvheng.core.util.LvJson;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 标准条款库（模块四）
 *
 * 条款维护 + 分类统计 + 「导出原生 Word 批注修订版」。
 * 批注版由本地 Python 侧车（tools/sidecar/export_annotated_docx.py）生成：
 * Word 里是真正的批注气泡与修订痕迹，而不是在正文里追加一段红字。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/clause")
public class LvClauseController extends BaseController
{
    private static final String[] DEFAULT_CATEGORIES = { "合同主体", "价款与支付", "履行与交付", "违约与赔偿",
            "解除与终止", "保密与合规", "知识产权", "争议解决" };

    @Value("${lvheng.ocr.base-url:http://127.0.0.1:18083}")
    private String sidecarBase;

    @Value("${lvheng.ocr.timeout-seconds:180}")
    private int sidecarTimeout;

    @Autowired
    private JdbcTemplate jdbc;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) String favourable)
    {
        startPage();
        StringBuilder sql = new StringBuilder(
                "SELECT id, category, title, content, tags, risk_level AS riskLevel, favourable, note,"
                        + " built_in AS builtIn, user_id AS userId, create_time AS createTime, update_time AS updateTime"
                        + " FROM lv_clause WHERE del_flag = '0'");
        List<Object> args = new ArrayList<>();
        if (notBlank(category))
        {
            sql.append(" AND category = ?");
            args.add(category.trim());
        }
        if (notBlank(keyword))
        {
            sql.append(" AND (title LIKE ? OR content LIKE ? OR tags LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (notBlank(riskLevel))
        {
            sql.append(" AND risk_level = ?");
            args.add(riskLevel.trim());
        }
        if (notBlank(favourable))
        {
            sql.append(" AND favourable = ?");
            args.add(favourable.trim());
        }
        sql.append(" ORDER BY built_in DESC, category, id");
        return getDataTable(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/categories")
    public AjaxResult categories()
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT category AS name, COUNT(*) AS count FROM lv_clause WHERE del_flag = '0' GROUP BY category");
        Map<String, Object> counts = new LinkedHashMap<>();
        for (Map<String, Object> r : rows)
        {
            counts.put(String.valueOf(r.get("name")), r.get("count"));
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (String c : DEFAULT_CATEGORIES)
        {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c);
            m.put("count", counts.getOrDefault(c, 0));
            list.add(m);
        }
        for (Map<String, Object> r : rows)
        {
            String name = String.valueOf(r.get("name"));
            if (!java.util.Arrays.asList(DEFAULT_CATEGORIES).contains(name))
            {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", name);
                m.put("count", r.get("count"));
                list.add(m);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("categories", list);
        data.put("total", jdbc.queryForObject("SELECT COUNT(*) FROM lv_clause WHERE del_flag = '0'", Integer.class));
        return AjaxResult.success(data);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, category, title, content, tags, risk_level AS riskLevel, favourable, note,"
                        + " built_in AS builtIn, create_time AS createTime, update_time AS updateTime"
                        + " FROM lv_clause WHERE id = ?", id);
        return rows.isEmpty() ? AjaxResult.error("条款不存在") : AjaxResult.success(rows.get(0));
    }

    @PostMapping("")
    public AjaxResult save(@RequestBody Map<String, Object> body)
    {
        Long id = longOf(body.get("id"));
        String title = str(body.get("title"));
        String content = str(body.get("content"));
        if (title.isEmpty())
        {
            return AjaxResult.error("请填写条款标题");
        }
        if (content.isEmpty())
        {
            return AjaxResult.error("请填写条款正文");
        }
        String category = str(body.get("category")).isEmpty() ? "其他" : str(body.get("category"));
        String riskLevel = str(body.get("riskLevel")).isEmpty() ? "中" : str(body.get("riskLevel"));
        String favourable = str(body.get("favourable")).isEmpty() ? "中立" : str(body.get("favourable"));
        if (id == null)
        {
            jdbc.update("INSERT INTO lv_clause (category, title, content, tags, risk_level, favourable, note, built_in,"
                    + " user_id, create_time, del_flag) VALUES (?,?,?,?,?,?,?,0,?,NOW(),'0')",
                    category, title, content, str(body.get("tags")), riskLevel, favourable, str(body.get("note")),
                    getUserId());
            id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        }
        else
        {
            jdbc.update("UPDATE lv_clause SET category=?, title=?, content=?, tags=?, risk_level=?, favourable=?, note=?,"
                    + " update_time=NOW() WHERE id=? AND built_in = 0",
                    category, title, content, str(body.get("tags")), riskLevel, favourable, str(body.get("note")), id);
        }
        return AjaxResult.success("已保存", id);
    }

    @DeleteMapping("/{ids}")
    public AjaxResult delete(@PathVariable String ids)
    {
        int n = 0;
        for (String s : ids.split(","))
        {
            Long id = longOf(s);
            if (id != null)
            {
                // 内置条款只允许停用，不允许删除
                n += jdbc.update("UPDATE lv_clause SET del_flag = '2' WHERE id = ? AND built_in = 0", id);
            }
        }
        return AjaxResult.success(n > 0 ? "已删除 " + n + " 条" : "内置条款不可删除，可复制后修改");
    }

    /** 一键套用到审查清单：把条款正文作为建议文本 */
    @PostMapping("/apply-preview")
    public AjaxResult applyPreview(@RequestBody Map<String, Object> body)
    {
        @SuppressWarnings("unchecked")
        List<Object> ids = body.get("ids") instanceof List ? (List<Object>) body.get("ids") : new ArrayList<>();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : ids)
        {
            Long id = longOf(o);
            if (id == null)
            {
                continue;
            }
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT category, title, content, risk_level AS riskLevel, note FROM lv_clause WHERE id = ? AND del_flag='0'",
                    id);
            if (rows.isEmpty())
            {
                continue;
            }
            Map<String, Object> r = rows.get(0);
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("clauseTitle", r.get("title"));
            it.put("clauseContent", r.get("content"));
            it.put("comment", "建议采用标准条款：" + str(r.get("title")) + "（" + str(r.get("category")) + "）。"
                    + (notBlank(str(r.get("note"))) ? str(r.get("note")) : ""));
            it.put("suggestion", r.get("content"));
            it.put("level", "高风险".equals(str(r.get("riskLevel"))) ? "high" : "medium");
            it.put("basis", "LawinJ 标准条款库 · " + str(r.get("category")));
            items.add(it);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("count", items.size());
        return AjaxResult.success(data);
    }

    /**
     * 导出原生 Word 批注修订版
     * body: { title, contractText, ids:[条款id], items:[自定义意见], author }
     * 返回 .docx 字节流（Content-Type 为 wordprocessingml.document）
     */
    @PostMapping("/export-annotated")
    public void exportAnnotated(@RequestBody Map<String, Object> body, HttpServletResponse response)
    {
        List<Map<String, Object>> items = new ArrayList<>();
        Object raw = body.get("items");
        if (raw instanceof List)
        {
            for (Object o : (List<?>) raw)
            {
                if (o instanceof Map)
                {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) o;
                    items.add(m);
                }
            }
        }
        if (items.isEmpty() && body.get("ids") instanceof List)
        {
            @SuppressWarnings("unchecked")
            List<Object> ids = (List<Object>) body.get("ids");
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("ids", ids);
            Object pr = applyPreview(req).get("data");
            if (pr instanceof Map)
            {
                Object list = ((Map<?, ?>) pr).get("items");
                if (list instanceof List)
                {
                    for (Object o : (List<?>) list)
                    {
                        if (o instanceof Map)
                        {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> m = (Map<String, Object>) o;
                            items.add(m);
                        }
                    }
                }
            }
        }
        if (items.isEmpty())
        {
            writeError(response, "没有可导出的审查意见，请先选择条款或生成审查结果");
            return;
        }

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("title", str(body.get("title")).isEmpty() ? "合同条款审查意见（批注修订版）" : str(body.get("title")));
        req.put("contractText", str(body.get("contractText")));
        req.put("items", items);
        req.put("author", str(body.get("author")).isEmpty() ? ("LawinJ · " + getUsername()) : str(body.get("author")));

        try
        {
            byte[] docx = callSidecar("/api/docx/annotate", LvJson.toJson(req));
            if (docx == null || docx.length == 0)
            {
                writeError(response, "批注版生成失败：侧车返回空内容");
                return;
            }
            String name = req.get("title") + ".docx";
            response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                    + java.net.URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"));
            response.setContentLength(docx.length);
            response.getOutputStream().write(docx);
            response.getOutputStream().flush();
        }
        catch (Exception e)
        {
            writeError(response, "批注版生成失败：" + e.getMessage()
                    + "（请确认 OCR 侧车已启动：tools\\start-sidecar.ps1）");
        }
    }

    // ------------------------------------------------------------------ 内部

    private byte[] callSidecar(String path, String json) throws Exception
    {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(sidecarBase + path))
                .timeout(Duration.ofSeconds(Math.max(20, sidecarTimeout)))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> resp = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() != 200)
        {
            String msg = new String(resp.body(), StandardCharsets.UTF_8);
            throw new IllegalStateException("侧车返回 HTTP " + resp.statusCode() + "：" + msg);
        }
        return resp.body();
    }

    private static void writeError(HttpServletResponse response, String msg)
    {
        try
        {
            response.setStatus(200);
            response.setContentType("application/json; charset=utf-8");
            response.getWriter().write(LvJson.toJson(AjaxResult.error(msg)));
            response.getWriter().flush();
        }
        catch (Exception ignored)
        {
        }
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

    private static String str(Object v)
    {
        return v == null ? "" : String.valueOf(v);
    }
}
