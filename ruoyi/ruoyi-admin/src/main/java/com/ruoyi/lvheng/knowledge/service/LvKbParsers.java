package com.ruoyi.lvheng.knowledge.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 官方信源解析器（策略集合）。
 *
 * <p>每个解析器只做「列表页 → 详情页 → 结构化条目」，抓不到就抛
 * {@link LvHttp.FetchException} 说明真实原因；<b>任何情况下都不构造假数据</b>。</p>
 *
 * <p>已登记：</p>
 * <ul>
 *   <li>{@code court_gengduo} 最高人民法院「司法解释 / 司法文件」栏目
 *       （{@code /fabu/gengduo/16.html}、{@code /fabu/gengduo/17.html}）；</li>
 *   <li>{@code mohrss_list} 人社部政策法规栏目；</li>
 *   <li>{@code spp_list} 最高检法律法规栏目；</li>
 *   <li>{@code flk_api} 国家法律法规数据库 JSON 接口；</li>
 *   <li>{@code generic} 仅做连通性检查（不解析正文）。</li>
 * </ul>
 */
public final class LvKbParsers
{
    /** 单次同步每个信源最多解析的条目数，避免一次抓取把外网站点打满。 */
    private static final int MAX_ITEMS = 12;

    private static final Pattern A_HREF = Pattern.compile(
            "(?is)<a\\s[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>");

    /** 反爬挑战页特征（人社部等站点会返回 JS 校验壳）。 */
    private static final String[] BOT_MARKERS = { "_0x649a(", "EO_Bot_Ssid", "acw_sc__v2", "captcha",
            "<title>403", "访问异常" };

    private LvKbParsers()
    {
    }

    /** 按 parser 标识解析一个信源，返回条目（空列表表示本轮没有新内容）。 */
    public static List<LvKbItem> parse(String parser, String code, String label, String url, int timeoutSeconds)
    {
        String p = parser == null ? "" : parser.trim();
        if (p.isEmpty())
        {
            p = "generic";
        }
        switch (p)
        {
            case "court_gengduo":
                return courtGengduo(code, label, url, timeoutSeconds);
            case "mohrss_list":
                return genericList(code, label, url, timeoutSeconds, "regulation", "binding");
            case "spp_list":
                return genericList(code, label, url, timeoutSeconds, "interpretation", "guidance");
            case "flk_api":
                return flkApi(code, label, url, timeoutSeconds);
            default:
                return generic(code, label, url, timeoutSeconds);
        }
    }

    // ------------------------------------------------------------------ 最高法

    private static List<LvKbItem> courtGengduo(String code, String label, String urls, int timeout)
    {
        List<LvKbItem> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int budget = MAX_ITEMS;
        for (String listUrl : splitUrls(urls))
        {
            if (budget <= 0)
            {
                break;
            }
            String html = LvHttp.getText(listUrl, timeout);
            assertHuman(html, listUrl);
            for (Map.Entry<String, String> link : links(html, "/fabu/xiangqing/"))
            {
                if (budget-- <= 0)
                {
                    break;
                }
                String abs = absolute(listUrl, link.getKey());
                if (!seen.add(abs))
                {
                    continue;
                }
                try
                {
                    LvKbItem item = courtDetail(abs, link.getValue(), timeout);
                    if (item != null)
                    {
                        item.url = abs;
                        item.category = classify(item.title);
                        item.docCategory = listUrl.contains("/17.") ? "reply" : "interpretation";
                        item.authorityLevel = listUrl.contains("/17.") ? "guidance" : "binding";
                        out.add(item);
                    }
                }
                catch (LvHttp.FetchException ignored)
                {
                    // 单条详情失败不影响整轮，继续下一条
                }
            }
        }
        return out;
    }

    private static LvKbItem courtDetail(String url, String listTitle, int timeout)
    {
        String html = LvHttp.getText(url, timeout);
        assertHuman(html, url);
        String bodyHtml = LvHtml.innerByClass(html, "txt_txt");
        if (bodyHtml == null)
        {
            bodyHtml = LvHtml.innerByClass(html, "detail");
        }
        if (bodyHtml == null)
        {
            return null;
        }
        String body = LvHtml.text(bodyHtml);
        if (body.length() < 60)
        {
            return null;
        }
        LvKbItem item = new LvKbItem();
        String title = LvHtml.firstGroup(html, "(?is)<div[^>]*class=\"title\"[^>]*>(.*?)</div>", 1);
        item.title = clean(title == null ? listTitle : title);
        if (item.title.isEmpty())
        {
            return null;
        }
        String meta = LvHtml.text(LvHtml.innerByClass(html, "detail_mes"));
        item.publishDate = LvHtml.date(meta);
        if (item.publishDate == null)
        {
            item.publishDate = LvHtml.date(body.length() > 400 ? body.substring(0, 400) : body);
        }
        item.docNo = LvHtml.docNo(body);
        item.department = LvHtml.firstGroup(meta, "来源[:：]\\s*([^\\s]+)", 1);
        item.body = body;
        item.articles = LvHtml.articles(body);
        item.revision = item.title.matches(".*(修改|修订|替代|废止|时间效力).*");
        return item;
    }

    // ------------------------------------------------------- 通用列表站（人社部 / 最高检）

    private static List<LvKbItem> genericList(String code, String label, String url, int timeout,
            String docCategory, String authority)
    {
        String html = LvHttp.getText(url, timeout);
        assertHuman(html, url);
        List<LvKbItem> out = new ArrayList<>();
        int budget = MAX_ITEMS;
        for (Map.Entry<String, String> link : links(html, null))
        {
            String title = clean(link.getValue());
            if (title.length() < 8 || !looksLikeRule(title))
            {
                continue;
            }
            if (budget-- <= 0)
            {
                break;
            }
            String abs = absolute(url, link.getKey());
            try
            {
                String detail = LvHttp.getText(abs, timeout);
                assertHuman(detail, abs);
                String bodyHtml = LvHtml.innerByClass(detail, "TRS_Editor");
                if (bodyHtml == null)
                {
                    bodyHtml = LvHtml.innerByClass(detail, "content");
                }
                if (bodyHtml == null)
                {
                    bodyHtml = LvHtml.innerByClass(detail, "article");
                }
                String body = bodyHtml == null ? "" : LvHtml.text(bodyHtml);
                if (body.length() < 60)
                {
                    continue;
                }
                LvKbItem item = new LvKbItem();
                item.url = abs;
                item.title = title;
                item.body = body;
                item.publishDate = LvHtml.date(body.length() > 400 ? body.substring(0, 400) : body);
                item.docNo = LvHtml.docNo(body);
                item.category = classify(title);
                item.docCategory = docCategory;
                item.authorityLevel = authority;
                item.articles = LvHtml.articles(body);
                item.revision = title.matches(".*(修改|修订|替代|废止).*");
                out.add(item);
            }
            catch (LvHttp.FetchException ignored)
            {
                // 单条失败继续
            }
        }
        return out;
    }

    // ------------------------------------------------- 国家法律法规数据库（flk）

    private static List<LvKbItem> flkApi(String code, String label, String url, int timeout)
    {
        // flk.npc.gov.cn 前端是 SPA，历史公开接口为 /api/?type=... 与 /api/detail?id=...
        // 若接口返回 HTML 壳（说明官方已改版或按 UA 拦截），如实抛出原因，不伪造条目。
        String[] probes = {
                url + "?type=flfg&searchType=title;vague&sortTr=f_bbrq_s;desc&sort=true&page=1&size=10",
                url + "list?type=flfg&page=1&size=10" };
        for (String probe : probes)
        {
            String text = LvHttp.getText(probe, timeout);
            String trimmed = text.trim();
            if (trimmed.startsWith("{"))
            {
                // 走到真 JSON：交给极简解析（result.data[] 的 title/office/publish/status）
                return flkJson(trimmed);
            }
            if (trimmed.startsWith("<") && (trimmed.contains("<div id=\"app\"") || trimmed.contains("<!doctype html")))
            {
                continue;
            }
        }
        throw new LvHttp.FetchException("flk.npc.gov.cn 公开 JSON 接口未返回数据（站点已改为 SPA/接口鉴权），"
                + "本轮跳过该信源；如需法规正文可先启用最高法「司法解释」信源");
    }

    private static List<LvKbItem> flkJson(String json)
    {
        List<LvKbItem> out = new ArrayList<>();
        // 只做最小必要字段提取，避免引入 JSON 解析依赖差异
        Matcher rows = Pattern.compile("\\{[^{}]*\"title\"\\s*:\\s*\"([^\"]+)\"[^{}]*\\}").matcher(json);
        while (rows.find() && out.size() < MAX_ITEMS)
        {
            String segment = rows.group();
            LvKbItem item = new LvKbItem();
            item.title = unescapeJson(rows.group(1));
            item.docNo = jsonField(segment, "office");
            String publish = jsonField(segment, "publish");
            item.publishDate = LvHtml.date(publish);
            item.body = item.title;
            item.category = classify(item.title);
            item.docCategory = "law";
            item.authorityLevel = "binding";
            item.url = "https://flk.npc.gov.cn/detail2.html?id=" + nvl(jsonField(segment, "id"));
            out.add(item);
        }
        if (out.isEmpty())
        {
            throw new LvHttp.FetchException("flk 接口返回 JSON 但未匹配到条目结构，疑似接口字段变更");
        }
        return out;
    }

    // ------------------------------------------------------------- 仅连通性

    private static List<LvKbItem> generic(String code, String label, String url, int timeout)
    {
        String html = LvHttp.getText(url, timeout);
        assertHuman(html, url);
        // generic 信源只验证可达性，不解析正文（parser 未登记时不冒充有数据）
        return new ArrayList<>();
    }

    // --------------------------------------------------------------- 工具

    private static void assertHuman(String html, String url)
    {
        if (html == null)
        {
            throw new LvHttp.FetchException("空响应 @" + url);
        }
        for (String marker : BOT_MARKERS)
        {
            if (html.contains(marker))
            {
                throw new LvHttp.FetchException("站点返回反爬/验证页（" + marker + "），本轮如实跳过 @" + url);
            }
        }
        if (html.length() < 800)
        {
            throw new LvHttp.FetchException("响应过短（" + html.length() + " 字节），疑似被拦截 @" + url);
        }
    }

    private static List<String> splitUrls(String urls)
    {
        List<String> list = new ArrayList<>();
        if (urls == null)
        {
            return list;
        }
        for (String part : urls.split("[,\\s]+"))
        {
            String p = part.trim();
            if (p.startsWith("http"))
            {
                list.add(p);
            }
        }
        return list;
    }

    private static List<Map.Entry<String, String>> links(String html, String mustContain)
    {
        Map<String, String> map = new LinkedHashMap<>();
        Matcher m = A_HREF.matcher(html);
        while (m.find())
        {
            String href = m.group(1).trim();
            String title = LvHtml.text(m.group(2));
            if (title.length() < 8)
            {
                continue;
            }
            if (mustContain != null && !href.contains(mustContain))
            {
                continue;
            }
            if (href.startsWith("javascript:") || href.startsWith("#") || href.isEmpty())
            {
                continue;
            }
            map.putIfAbsent(href, title);
        }
        return new ArrayList<>(map.entrySet());
    }

    private static String absolute(String base, String href)
    {
        if (href.startsWith("http"))
        {
            return href;
        }
        try
        {
            return java.net.URI.create(base).resolve(href).toString();
        }
        catch (Exception e)
        {
            return href;
        }
    }

    private static boolean looksLikeRule(String title)
    {
        return title.matches(".*(法|条例|规定|办法|解释|意见|通知|细则|决定|答复|答问|政策).*");
    }

    private static String classify(String title)
    {
        String t = title == null ? "" : title;
        if (t.matches(".*(劳动|工伤|社保|社会保险|工资|就业|职工|人事|仲裁).*"))
        {
            return "labor";
        }
        if (t.matches(".*(刑事|犯罪|刑罚|侦查|逮捕|量刑|毒品|走私|诈骗).*"))
        {
            return "criminal";
        }
        if (t.matches(".*(执行|查封|拍卖|失信|限高|强制执行|破产).*"))
        {
            return "enforcement";
        }
        if (t.matches(".*(公司|合同|担保|票据|保险|证券|破产|知识产权|商标|专利|竞争|破产).*"))
        {
            return "commercial";
        }
        return "other";
    }

    private static String clean(String s)
    {
        if (s == null)
        {
            return "";
        }
        return s.replaceAll("[\\s\\u3000]+", " ").trim();
    }

    private static String jsonField(String segment, String key)
    {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(segment);
        return m.find() ? unescapeJson(m.group(1)) : null;
    }

    private static String unescapeJson(String s)
    {
        return s.replace("\\\"", "\"").replace("\\/", "/").replace("\\\\", "\\");
    }

    private static String nvl(String s)
    {
        return s == null ? "" : s;
    }

    /** 供上层判断「本轮是否有真实条目」，保留给未来解析器扩展。 */
    public static LocalDate today()
    {
        return LocalDate.now();
    }
}
