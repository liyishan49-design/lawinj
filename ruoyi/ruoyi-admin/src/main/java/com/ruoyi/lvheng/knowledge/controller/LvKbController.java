package com.ruoyi.lvheng.knowledge.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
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
import com.ruoyi.lvheng.core.service.LvAuditService;
import com.ruoyi.lvheng.knowledge.mapper.LvKbMapper;
import com.ruoyi.lvheng.knowledge.service.LvKbSyncService;

/**
 * 实务口径库接口（原「最高法实务答复与口径库」单文件 HTML 的后端化）
 *
 * GET    /lv/kb/search          关键词检索（多词 AND、命中词高亮、可只检索「我的案卷」）
 * GET    /lv/kb/doc/{id}        条目详情（含说理段落 argumentText，供编辑器一键引用）
 * GET    /lv/kb/facets          分面计数（分类/年份/效力/性质/信源/文书类型）
 * GET    /lv/kb/evolution/list  口径演进（新旧规则对照）
 * GET    /lv/kb/bookmark/list   我的案卷
 * POST   /lv/kb/bookmark        收藏（可挂 case_id）
 * DELETE /lv/kb/bookmark/{docId} 取消收藏
 * POST   /lv/kb/sync            信源巡检（真实发起 HTTP 连通性检查并写日志，不伪造抓取结果）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/kb")
public class LvKbController extends BaseController
{
    @Autowired
    private LvKbMapper kbMapper;

    @Autowired
    private LvAuditService auditService;

    @Autowired
    private LvKbSyncService syncService;

    @GetMapping("/search")
    public TableDataInfo search(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String docCategory,
            @RequestParam(required = false) String validity,
            @RequestParam(required = false) String authority,
            @RequestParam(required = false) String sourceChannel,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false, defaultValue = "false") boolean onlyBookmarked,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize)
    {
        List<String> tokens = tokenize(keyword);
        List<Map<String, Object>> rows;
        if (onlyBookmarked)
        {
            rows = new ArrayList<>();
            for (Map<String, Object> bookmark : kbMapper.selectBookmarks(getUserId(), null))
            {
                Map<String, Object> doc = kbMapper.selectById(((Number) bookmark.get("docId")).longValue());
                if (doc != null && matches(doc, tokens, category, validity, authority, year))
                {
                    rows.add(doc);
                }
            }
        }
        else
        {
            rows = kbMapper.search(tokens, category, docCategory, validity, authority, sourceChannel, year);
            if (rows.isEmpty())
            {
                // 长词严格匹配落空时退一步：切成二元片段按 OR 召回，再由相关度排序
                List<String> loose = bigrams(tokens);
                if (!loose.isEmpty())
                {
                    rows = kbMapper.searchAny(loose, category, docCategory, validity, authority, sourceChannel, year);
                }
            }
        }
        for (Map<String, Object> row : rows)
        {
            decorate(row, tokens);
        }
        rows.sort((a, b) -> Integer.compare((Integer) b.get("score"), (Integer) a.get("score")));
        // 内存分页：先按相关度排序再切页，避免「首页全是低相关条目」
        int pn = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 200);
        int total = rows.size();
        int from = Math.min((pn - 1) * size, total);
        int to = Math.min(from + size, total);
        TableDataInfo table = new TableDataInfo();
        table.setCode(200);
        table.setMsg("查询成功");
        table.setRows(new ArrayList<>(rows.subList(from, to)));
        table.setTotal(total);
        return table;
    }

    @GetMapping("/doc/{id}")
    public AjaxResult doc(@PathVariable Long id)
    {
        Map<String, Object> doc = kbMapper.selectById(id);
        if (doc == null)
        {
            return AjaxResult.error("口径条目不存在");
        }
        Map<String, Object> data = new LinkedHashMap<>(doc);
        data.put("bookmarked", kbMapper.selectBookmarkId(getUserId(), id) != null);
        return AjaxResult.success(data);
    }

    @GetMapping("/facets")
    public AjaxResult facets()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", kbMapper.countAll());
        data.put("category", kbMapper.facetCategory());
        data.put("year", kbMapper.facetYear());
        data.put("validity", kbMapper.facetValidity());
        data.put("authority", kbMapper.facetAuthority());
        data.put("source", kbMapper.facetSource());
        data.put("docCategory", kbMapper.facetDocCategory());
        data.put("sources", kbMapper.selectSources());
        return AjaxResult.success(data);
    }

    @GetMapping("/evolution/list")
    public TableDataInfo evolution(@RequestParam(required = false) String keyword)
    {
        startPage();
        return getDataTable(kbMapper.searchEvolution(tokenize(keyword)));
    }

    @GetMapping("/bookmark/list")
    public AjaxResult bookmarks(@RequestParam(required = false) Long caseId)
    {
        return AjaxResult.success(kbMapper.selectBookmarks(getUserId(), caseId));
    }

    @PostMapping("/bookmark")
    public AjaxResult bookmark(@RequestBody Map<String, Object> body)
    {
        Long docId = longOf(body.get("docId"));
        if (docId == null)
        {
            return AjaxResult.error("缺少 docId");
        }
        Long caseId = longOf(body.get("caseId"));
        boolean cancel = Boolean.parseBoolean(String.valueOf(body.getOrDefault("cancel", "false")));
        if (cancel)
        {
            kbMapper.deleteBookmark(getUserId(), docId);
            return AjaxResult.success("已移出我的案卷");
        }
        kbMapper.insertBookmark(getUserId(), docId, caseId);
        auditService.audit(getUserId(), "kb.bookmark", "kb:" + docId, caseId == null ? "收藏" : "收藏并挂案件 " + caseId);
        return AjaxResult.success("已加入我的案卷");
    }

    @DeleteMapping("/bookmark/{docId}")
    public AjaxResult unbookmark(@PathVariable Long docId)
    {
        kbMapper.deleteBookmark(getUserId(), docId);
        return AjaxResult.success("已移出我的案卷");
    }

    /**
     * 立即巡检：对启用的信源做真实的「列表页 → 详情页 → 正文」抓取，按指纹增量入库。
     * 离线时静默跳过并写「离线跳过」日志，不向前端抛异常。
     */
    @PostMapping("/sync")
    public AjaxResult sync()
    {
        if (kbMapper.selectEnabledSources().isEmpty())
        {
            return AjaxResult.error("no-remote-source：没有启用的信源，请先在「信源管理」中启用");
        }
        Map<String, Object> data = syncService.syncAll(true);
        Map<String, Object> logs = new LinkedHashMap<>();
        String summary = "巡检 " + data.get("checked") + " 个信源：新增 " + data.get("inserted")
                + " 条，更新 " + data.get("updated") + " 条，失败 " + data.get("fail") + " 个";
        if (Boolean.TRUE.equals(data.get("offline")))
        {
            summary = "本机当前离线，本轮已静默跳过（不打扰办案）";
        }
        auditService.audit(getUserId(), "kb.sync", "kb:sync", summary);
        return AjaxResult.success(summary, data);
    }

    /** 信源全量列表（含停用的，供「信源管理」页展示与恢复）。 */
    @GetMapping("/sources")
    public AjaxResult sources()
    {
        return AjaxResult.success(syncService.sources());
    }

    /** 启用 / 停用信源。 */
    @PostMapping("/source/{id}/enable")
    public AjaxResult enableSource(@PathVariable Long id,
            @RequestParam(required = false, defaultValue = "1") Integer enabled)
    {
        return AjaxResult.success(syncService.enableSource(id, enabled != null && enabled == 1));
    }

    /** 单信源「立即重测」：真实抓取一次并刷新状态。 */
    @PostMapping("/source/{id}/retest")
    public AjaxResult retestSource(@PathVariable Long id)
    {
        Map<String, Object> one = syncService.syncSource(id);
        String summary = "重测「" + one.get("label") + "」：" + one.get("message");
        auditService.audit(getUserId(), "kb.retest", "kb:source:" + id, summary);
        return AjaxResult.success(summary, one);
    }

    /** 自动更新设置（开关 / 间隔 / 启动检查 / 最近一次结果）。 */
    @GetMapping("/settings")
    public AjaxResult settings()
    {
        return AjaxResult.success(syncService.settings());
    }

    /** 保存自动更新设置。 */
    @PostMapping("/settings")
    public AjaxResult saveSettings(@RequestBody Map<String, Object> body)
    {
        syncService.saveSettings(body);
        return AjaxResult.success("设置已保存", syncService.settings());
    }

    /** 巡检日志（最近 50 条），供「轮询任务」页独立刷新。 */
    @GetMapping("/logs")
    public AjaxResult logs()
    {
        return AjaxResult.success(syncService.logs());
    }

    // ---------------------------------------------------------------- 内部

    private static final java.util.Set<String> STOP_WORDS = new java.util.HashSet<>(Arrays.asList(
            "的", "是", "与", "和", "及", "在", "对", "了", "吗", "呢", "问题", "如何", "怎样", "什么"));

    private List<String> tokenize(String keyword)
    {
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        if (keyword != null)
        {
            for (String raw : keyword.split("[\\s,，、;；]+"))
            {
                String token = raw.trim();
                if (token.isEmpty() || STOP_WORDS.contains(token) || token.length() > 30)
                {
                    continue;
                }
                tokens.add(token);
                if (tokens.size() >= 5)
                {
                    break;
                }
            }
        }
        return new ArrayList<>(tokens);
    }

    /**
     * 把长 token 拆成两字片段（最多 8 个），用于严格检索落空后的宽松召回。
     * 说明：中文不用分词器，二元切分对「违法解除劳动」这类短句足够用。
     */
    private static List<String> bigrams(List<String> tokens)
    {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String token : tokens)
        {
            if (token == null)
            {
                continue;
            }
            if (token.length() <= 3)
            {
                out.add(token);
                continue;
            }
            for (int i = 0; i + 2 <= token.length(); i++)
            {
                String part = token.substring(i, i + 2);
                if (!STOP_WORDS.contains(part))
                {
                    out.add(part);
                }
                if (out.size() >= 8)
                {
                    return new ArrayList<>(out);
                }
            }
        }
        return new ArrayList<>(out);
    }

    private boolean matches(Map<String, Object> doc, List<String> tokens, String category,
            String validity, String authority, Integer year)
    {
        if (category != null && !category.isBlank() && !category.equals(doc.get("category")))
        {
            return false;
        }
        if (validity != null && !validity.isBlank() && !validity.equals(doc.get("validityStatus")))
        {
            return false;
        }
        if (authority != null && !authority.isBlank() && !authority.equals(doc.get("authorityLevel")))
        {
            return false;
        }
        if (year != null && !String.valueOf(year).equals(String.valueOf(doc.get("year"))))
        {
            return false;
        }
        if (tokens.isEmpty())
        {
            return true;
        }
        String haystack = String.valueOf(doc.get("shortTitle")) + " " + doc.get("gist") + " "
                + doc.get("rationale") + " " + doc.get("question") + " " + doc.get("argumentText") + " "
                + doc.get("keywords");
        for (String token : tokens)
        {
            if (!haystack.contains(token))
            {
                return false;
            }
        }
        return true;
    }

    /** 计算相关度 + 生成带 <em> 的高亮片段 */
    @SuppressWarnings("unchecked")
    private void decorate(Map<String, Object> row, List<String> tokens)
    {
        int score = 0;
        for (String token : tokens)
        {
            if (contains(row.get("shortTitle"), token))
            {
                score += 10;
            }
            if (contains(row.get("coreArticle"), token) || contains(row.get("docNumber"), token))
            {
                score += 6;
            }
            if (contains(row.get("gist"), token))
            {
                score += 4;
            }
            if (contains(row.get("keywords"), token))
            {
                score += 3;
            }
            if (contains(row.get("argumentText"), token))
            {
                score += 2;
            }
            if (contains(row.get("question"), token) || contains(row.get("rationale"), token))
            {
                score += 1;
            }
        }
        row.put("score", tokens.isEmpty() ? 1 : score);
        String field = null;
        if (!tokens.isEmpty())
        {
            String[] priority = { "gist", "argumentText", "rationale", "question", "practiceConnection" };
            for (String key : priority)
            {
                String value = row.get(key) == null ? null : String.valueOf(row.get(key));
                if (value != null && tokens.stream().anyMatch(value::contains))
                {
                    field = key;
                    break;
                }
            }
        }
        if (field != null)
        {
            row.put("snippet", highlight(String.valueOf(row.get(field)), tokens));
        }
        else
        {
            String gist = row.get("gist") == null ? "" : String.valueOf(row.get("gist"));
            row.put("snippet", gist.length() > 120 ? gist.substring(0, 120) + "…" : gist);
        }
        row.put("bookmarked", kbMapper.selectBookmarkId(getUserId(), ((Number) row.get("id")).longValue()) != null);
    }

    private static boolean contains(Object value, String token)
    {
        return value != null && String.valueOf(value).contains(token);
    }

    private static String highlight(String text, List<String> tokens)
    {
        if (text == null)
        {
            return "";
        }
        String snippet = text;
        int first = -1;
        for (String token : tokens)
        {
            int idx = snippet.indexOf(token);
            if (idx >= 0 && (first < 0 || idx < first))
            {
                first = idx;
            }
        }
        if (first > 60)
        {
            snippet = "…" + snippet.substring(first - 40);
        }
        if (snippet.length() > 160)
        {
            snippet = snippet.substring(0, 160) + "…";
        }
        for (String token : tokens)
        {
            snippet = snippet.replace(token, "<em>" + token + "</em>");
        }
        return snippet;
    }

    private static String brief(String message)
    {
        if (message == null)
        {
            return "";
        }
        return message.length() > 200 ? message.substring(0, 200) : message;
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
}
