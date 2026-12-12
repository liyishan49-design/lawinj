package com.ruoyi.lvheng.knowledge.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.ruoyi.lvheng.core.service.LvAuditService;
import com.ruoyi.lvheng.knowledge.mapper.LvKbSyncMapper;

/**
 * 法条库 / 口径库「自动联网增量更新」编排器。
 *
 * <p>流程：联网探测 → 逐信源调解析器 → 指纹去重 → 条目 Upsert → 条文写入 lv_law/lv_law_article
 * → 修订类条目写 lv_kb_evolution → 写 lv_kb_task_log（真实抓取数与真实失败原因）。</p>
 *
 * <p>离线时<b>静默跳过</b>：只写「离线跳过」日志，不抛异常、不弹窗。</p>
 */
@Service
public class LvKbSyncService
{
    private static final Logger log = LoggerFactory.getLogger(LvKbSyncService.class);

    /** 抓取超时（秒）。 */
    private static final int TIMEOUT = 20;

    /** 指数退避阶梯（分钟）：5 → 15 → 60 → 360，与前端展示一致 */
    private static final int[] BACKOFF_MINUTES = { 5, 15, 60, 360 };

    @Autowired
    private LvKbSyncMapper syncMapper;

    @Autowired
    private LvAuditService auditService;

    // ------------------------------------------------------------------ 设置

    public Map<String, Object> settings()
    {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> row : syncMapper.selectSettings())
        {
            out.put(String.valueOf(row.get("k")), row.get("v"));
        }
        out.putIfAbsent("auto_enabled", "1");
        out.putIfAbsent("interval_hours", "24");
        out.putIfAbsent("boot_check", "1");
        out.put("recentNew", syncMapper.countRecentDocs(7));
        out.put("online", LvHttp.online());
        return out;
    }

    public Map<String, Object> saveSettings(Map<String, Object> body)
    {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> changed = new ArrayList<>();
        for (String key : new String[] { "auto_enabled", "interval_hours", "boot_check" })
        {
            if (body == null || body.get(key) == null)
            {
                continue;
            }
            String value = String.valueOf(body.get(key)).trim();
            if ("interval_hours".equals(key))
            {
                int hours;
                try
                {
                    hours = Integer.parseInt(value);
                }
                catch (NumberFormatException e)
                {
                    continue;
                }
                hours = Math.max(1, Math.min(168, hours));
                value = String.valueOf(hours);
            }
            else
            {
                value = ("1".equals(value) || "true".equalsIgnoreCase(value)) ? "1" : "0";
            }
            syncMapper.upsertSetting(key, value);
            changed.add(key + "=" + value);
        }
        auditService.audit(null, "kb.settings", "kb:settings", String.join(",", changed));
        result.put("changed", changed);
        result.putAll(settings());
        return result;
    }

    // ------------------------------------------------------------------ 同步

    /** 自动巡检入口：读设置决定本轮是否执行。 */
    public Map<String, Object> syncIfDue()
    {
        Map<String, Object> cfg = settings();
        if (!"1".equals(String.valueOf(cfg.get("auto_enabled"))))
        {
            Map<String, Object> skip = new LinkedHashMap<>();
            skip.put("skipped", "auto-disabled");
            return skip;
        }
        int intervalHours = parseInt(String.valueOf(cfg.getOrDefault("interval_hours", "24")), 24);
        String last = String.valueOf(cfg.getOrDefault("last_sync_at", ""));
        if (last != null && !last.isEmpty() && !"null".equals(last))
        {
            try
            {
                LocalDateTime lastAt = LocalDateTime.parse(last.replace(' ', 'T').substring(0, 19));
                if (lastAt.plusHours(intervalHours).isAfter(LocalDateTime.now()))
                {
                    Map<String, Object> skip = new LinkedHashMap<>();
                    skip.put("skipped", "not-due");
                    return skip;
                }
            }
            catch (Exception ignored)
            {
                // 时间格式异常则照常执行
            }
        }
        return syncAll(false);
    }

    /** 全量同步（enabled 的信源）。 */
    public Map<String, Object> syncAll(boolean manual)
    {
        long begin = System.currentTimeMillis();
        List<Map<String, Object>> results = new ArrayList<>();
        int ok = 0;
        int fail = 0;
        int inserted = 0;
        int updated = 0;
        int fetched = 0;

        if (!LvHttp.online())
        {
            List<Map<String, Object>> sources = syncMapper.selectEnabledSources();
            for (Map<String, Object> source : sources)
            {
                logSkip(source, "离线跳过");
                results.add(result(source, "skip", "离线跳过：本机当前无可用外网连接"));
            }
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("offline", true);
            summary.put("checked", sources.size());
            summary.put("ok", 0);
            summary.put("fail", 0);
            summary.put("fetched", 0);
            summary.put("inserted", 0);
            summary.put("updated", 0);
            summary.put("results", results);
            summary.put("elapsedMs", System.currentTimeMillis() - begin);
            syncMapper.upsertSetting("last_sync_at", LocalDateTime.now().withNano(0).toString().replace('T', ' '));
            syncMapper.upsertSetting("last_sync_result", "离线跳过");
            summary.put("logs", syncMapper.selectTaskLogs(50));
            return summary;
        }

        for (Map<String, Object> source : syncMapper.selectEnabledSources())
        {
            Map<String, Object> one = runSource(source);
            results.add(one);
            String status = String.valueOf(one.get("status"));
            if ("ok".equals(status))
            {
                ok++;
            }
            else
            {
                fail++;
            }
            fetched += parseInt(one.get("fetched"), 0);
            inserted += parseInt(one.get("inserted"), 0);
            updated += parseInt(one.get("updated"), 0);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("offline", false);
        summary.put("checked", results.size());
        summary.put("ok", ok);
        summary.put("fail", fail);
        summary.put("fetched", fetched);
        summary.put("inserted", inserted);
        summary.put("updated", updated);
        summary.put("results", results);
        summary.put("elapsedMs", System.currentTimeMillis() - begin);
        String text = "巡检 " + results.size() + " 个信源：新增 " + inserted + " 条，更新 " + updated + " 条";
        syncMapper.upsertSetting("last_sync_at", LocalDateTime.now().withNano(0).toString().replace('T', ' '));
        syncMapper.upsertSetting("last_sync_result", text);
        summary.put("logs", syncMapper.selectTaskLogs(50));
        if (manual)
        {
            auditService.audit(null, "kb.sync", "kb:sync", text);
        }
        syncMapper.purgeTaskLogs(180);
        return summary;
    }

    /** 单信源重测 / 恢复：用于「立即重测」与「启用并恢复」。 */
    public Map<String, Object> syncSource(Long sourceId)
    {
        Map<String, Object> source = syncMapper.selectSource(sourceId);
        if (source == null)
        {
            throw new IllegalArgumentException("信源不存在：" + sourceId);
        }
        if (!LvHttp.online())
        {
            logSkip(source, "离线跳过");
            return result(source, "skip", "离线跳过：本机当前无可用外网连接");
        }
        return runSource(source);
    }

    public Map<String, Object> enableSource(Long sourceId, boolean enabled)
    {
        syncMapper.updateSourceEnabled(sourceId, enabled ? 1 : 0);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", sourceId);
        out.put("enabled", enabled ? 1 : 0);
        return out;
    }

    public List<Map<String, Object>> sources()
    {
        return syncMapper.selectAllSources();
    }

    public List<Map<String, Object>> logs()
    {
        return syncMapper.selectTaskLogs(50);
    }

    // ------------------------------------------------------------------ 单信源执行

    private Map<String, Object> runSource(Map<String, Object> source)
    {
        Long id = toLong(source.get("id"));
        String code = String.valueOf(source.get("code"));
        String label = String.valueOf(source.get("label"));
        String parser = source.get("parser") == null ? "" : String.valueOf(source.get("parser"));
        String url = source.get("url") == null ? "" : String.valueOf(source.get("url"));
        LocalDateTime startedAt = LocalDateTime.now().withNano(0);

        int fetched = 0;
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        String status;
        String message;
        try
        {
            List<LvKbItem> items = LvKbParsers.parse(parser, code, label, url, TIMEOUT);
            fetched = items.size();
            for (LvKbItem item : items)
            {
                String hash = sha256(item.normalizedBody().isEmpty() ? item.title : item.normalizedBody());
                Long sameHash = syncMapper.selectDocIdByHash(hash);
                if (sameHash != null)
                {
                    skipped++;
                    continue;
                }
                Map<String, Object> existing = item.url == null ? null : syncMapper.selectDocByUrl(item.url);
                Map<String, Object> row = toDocRow(item, code, label, hash);
                if (existing != null)
                {
                    row.put("id", toLong(existing.get("id")));
                    syncMapper.updateDoc(row);
                    updated++;
                }
                else
                {
                    syncMapper.insertDoc(row);
                    inserted++;
                }
                writeLaw(item);
                writeEvolution(item, hash);
            }
            status = "ok";
            message = fetched == 0
                    ? "已连通，本栏目录暂无新增条目"
                    : "抓取 " + fetched + " 条：新增 " + inserted + "，更新 " + updated + "，跳过重复 " + skipped;
        }
        catch (LvHttp.FetchException e)
        {
            status = "fail";
            message = e.getMessage();
            log.warn("口径库信源抓取失败 {}: {}", code, message);
        }
        catch (Exception e)
        {
            status = "fail";
            message = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("口径库信源抓取异常 {}", code, e);
        }

        Map<String, Object> logRow = new LinkedHashMap<>();
        logRow.put("sourceId", id);
        logRow.put("startedAt", startedAt);
        logRow.put("fetched", fetched);
        logRow.put("inserted", inserted);
        logRow.put("updated", updated);
        logRow.put("skipped", skipped);
        logRow.put("result", "fail".equals(status) ? "fail" : (inserted + updated > 0 ? "ok" : "partial"));
        logRow.put("message", truncate(message, 900));
        syncMapper.insertTaskLog(logRow);
        int prevFail = source.get("failCount") == null ? 0 : Integer.parseInt(String.valueOf(source.get("failCount")));
        if ("ok".equals(status))
        {
            syncMapper.updateSourceRunFull(id, status, null, 0, "HEALTHY", null);
        }
        else
        {
            int failCount = prevFail + 1;
            String health = failCount >= 3 ? "FAILED" : "DEGRADED";
            int wait = BACKOFF_MINUTES[Math.min(failCount - 1, BACKOFF_MINUTES.length - 1)];
            java.util.Date next = new java.util.Date(System.currentTimeMillis() + wait * 60_000L);
            syncMapper.updateSourceRunFull(id, status, truncate(message, 900), failCount, health, next);
        }

        Map<String, Object> out = result(source, status, message);
        out.put("fetched", fetched);
        out.put("inserted", inserted);
        out.put("updated", updated);
        out.put("skipped", skipped);
        return out;
    }

    /**
     * 到期信源的自动探活（Self-Healing）。
     * 断网时直接跳过，绝不累加 fail_count —— 离线办案不该被记成信源故障。
     */
    public Map<String, Object> healDue()
    {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!LvHttp.online())
        {
            out.put("skipped", "offline");
            out.put("message", "当前无外网连通性，自动探活跳过（不计入失败次数）");
            return out;
        }
        List<Map<String, Object>> candidates = syncMapper.selectHealCandidates();
        int recovered = 0;
        int stillBad = 0;
        List<Map<String, Object>> results = new ArrayList<>();
        for (Map<String, Object> source : candidates)
        {
            Map<String, Object> one = runSource(source);
            if ("ok".equals(one.get("status")))
            {
                recovered++;
                Map<String, Object> logRow = new LinkedHashMap<>();
                logRow.put("sourceId", toLong(source.get("id")));
                logRow.put("startedAt", LocalDateTime.now().withNano(0));
                logRow.put("fetched", one.get("fetched"));
                logRow.put("inserted", one.get("inserted"));
                logRow.put("updated", one.get("updated"));
                logRow.put("skipped", one.get("skipped"));
                logRow.put("result", "ok");
                logRow.put("message", "信源自动恢复成功：" + source.get("label") + " · " + one.get("message"));
                syncMapper.insertTaskLog(logRow);
            }
            else
            {
                stillBad++;
            }
            results.add(one);
        }
        out.put("checked", candidates.size());
        out.put("recovered", recovered);
        out.put("stillBad", stillBad);
        out.put("results", results);
        if (!candidates.isEmpty())
        {
            log.info("信源自动探活：候选 {}，恢复 {}，仍异常 {}", candidates.size(), recovered, stillBad);
        }
        return out;
    }

    private void logSkip(Map<String, Object> source, String message)
    {
        Map<String, Object> logRow = new LinkedHashMap<>();
        logRow.put("sourceId", toLong(source.get("id")));
        logRow.put("startedAt", LocalDateTime.now().withNano(0));
        logRow.put("fetched", 0);
        logRow.put("inserted", 0);
        logRow.put("updated", 0);
        logRow.put("skipped", 0);
        logRow.put("result", "partial");
        logRow.put("message", message);
        syncMapper.insertTaskLog(logRow);
        syncMapper.updateSourceRun(toLong(source.get("id")), "skip", message);
    }

    // ------------------------------------------------------------------ 映射

    private Map<String, Object> toDocRow(LvKbItem item, String code, String label, String hash)
    {
        String body = item.normalizedBody();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("extId", hash.substring(0, 24));
        row.put("category", item.category);
        row.put("docCategory", item.docCategory);
        row.put("sourceChannel", code);
        row.put("sourceChannelLabel", label);
        row.put("year", item.publishDate == null ? LocalDate.now().getYear() : item.publishDate.getYear());
        row.put("validityStatus", item.validityStatus);
        row.put("validityBadge", "valid".equals(item.validityStatus) ? "现行有效" : "已废止");
        row.put("authorityLevel", item.authorityLevel);
        row.put("authorityBadge", "binding".equals(item.authorityLevel) ? "司法解释" : "答复/指导");
        row.put("coreArticle", item.docNo != null ? item.docNo : "全文");
        row.put("docNumber", item.docNo);
        row.put("shortTitle", truncate(item.title, 250));
        row.put("department", item.department != null ? truncate(item.department, 110) : label);
        row.put("publishDate", item.publishDate);
        row.put("publishRaw", item.publishDate == null ? null : item.publishDate.toString());
        row.put("question", null);
        row.put("gist", truncate(body, 3000));
        row.put("rationale", truncate(body, 12000));
        row.put("practiceConnection", null);
        row.put("actionSteps", null);
        row.put("citedLaws", JSON.toJSONString(collectLawNames(body)));
        row.put("argumentText", truncate(body, 6000));
        row.put("keywords", JSON.toJSONString(keywords(item.title)));
        row.put("sourceUrl", item.url);
        row.put("hash", hash);
        return row;
    }

    /** 条文型文件写入法条库，保证「法条检索 / 法条核对」能搜到最新条文。 */
    private void writeLaw(LvKbItem item)
    {
        if (item.articles == null || item.articles.size() < 3 || item.title == null)
        {
            return;
        }
        try
        {
            Map<String, Object> law = new LinkedHashMap<>();
            law.put("name", truncate(item.title, 290));
            law.put("docNo", item.docNo);
            law.put("shortName", truncate(item.title, 90));
            law.put("lawType", "judicial");
            law.put("effectiveDate", item.publishDate);
            law.put("source", "kb-sync:" + (item.url == null ? "" : truncate(item.url, 40)));
            law.put("remark", "自动联网入库（" + LocalDate.now() + "）");
            syncMapper.upsertLaw(law);
            Long lawId = syncMapper.selectLawIdByName(truncate(item.title, 290));
            if (lawId == null)
            {
                return;
            }
            for (String[] article : item.articles)
            {
                if (syncMapper.countArticle(lawId, article[0]) > 0)
                {
                    continue;
                }
                syncMapper.insertArticle(lawId, article[0], truncate(article[1], 8000));
            }
            syncMapper.refreshArticleCount(lawId);
        }
        catch (Exception e)
        {
            log.warn("条文入库失败 {}: {}", item.title, e.getMessage());
        }
    }

    /** 修订 / 替代类文件写入口径演进对照表。 */
    private void writeEvolution(LvKbItem item, String hash)
    {
        if (!item.revision || item.title == null)
        {
            return;
        }
        try
        {
            String extId = "auto-" + hash.substring(0, 20);
            if (syncMapper.selectEvolutionId(extId) != null)
            {
                return;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("extId", extId);
            row.put("disputeTopic", truncate(item.title, 480));
            row.put("oldRule", String.join("、", collectLawNames(item.title)));
            row.put("newRule", truncate(item.title, 4000));
            row.put("docRef", item.docNo);
            row.put("effectiveDate", item.publishDate == null ? "" : item.publishDate.toString());
            row.put("legalBasis", item.url);
            row.put("transitionGuidance", "系统自动关联：新旧规则见本条与所引用法律；建议按新文施行日期分段适用。");
            row.put("category", item.category);
            row.put("hash", hash);
            syncMapper.insertEvolution(row);
        }
        catch (Exception e)
        {
            log.warn("口径演进入库失败 {}: {}", item.title, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ 工具

    private static List<String> collectLawNames(String text)
    {
        List<String> names = new ArrayList<>();
        if (text == null)
        {
            return names;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("《([^》]{2,60})》").matcher(text);
        while (m.find() && names.size() < 12)
        {
            String name = m.group(1).trim();
            if (!names.contains(name))
            {
                names.add(name);
            }
        }
        return names;
    }

    private static List<String> keywords(String title)
    {
        List<String> list = new ArrayList<>();
        if (title == null)
        {
            return list;
        }
        for (String key : new String[] { "工伤", "劳动", "社保", "合同", "公司", "担保", "破产", "执行",
                "刑事", "知识产权", "民事诉讼", "时间效力", "司法解释" })
        {
            if (title.contains(key))
            {
                list.add(key);
            }
        }
        if (list.isEmpty())
        {
            list.add(title.length() > 8 ? title.substring(0, 8) : title);
        }
        return list;
    }

    private static Map<String, Object> result(Map<String, Object> source, String status, String message)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sourceId", toLong(source.get("id")));
        out.put("code", source.get("code"));
        out.put("label", source.get("label"));
        out.put("status", status);
        out.put("message", truncate(message, 500));
        return out;
    }

    private static String sha256(String text)
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest)
            {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        }
        catch (Exception e)
        {
            return Integer.toHexString((text == null ? "" : text).hashCode());
        }
    }

    private static String truncate(String text, int max)
    {
        if (text == null)
        {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static int parseInt(Object value, int fallback)
    {
        try
        {
            return Integer.parseInt(String.valueOf(value));
        }
        catch (Exception e)
        {
            return fallback;
        }
    }

    private static Long toLong(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof Number)
        {
            return ((Number) value).longValue();
        }
        try
        {
            return Long.valueOf(String.valueOf(value).trim());
        }
        catch (Exception e)
        {
            return null;
        }
    }
}
