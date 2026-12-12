package com.ruoyi.lvheng.knowledge.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 政府站点 HTML → 纯文本的轻量工具（不引入 jsoup，保持依赖面最小）。
 *
 * <p>只做抓取入库需要的三件事：取正文段落、抽文号、抽日期。</p>
 */
public final class LvHtml
{
    private static final Pattern SCRIPT_STYLE = Pattern.compile(
            "(?is)<script[^>]*>.*?</script>|<style[^>]*>.*?</style>|<!--.*?-->");

    private static final Pattern BLOCK = Pattern.compile(
            "(?is)<\\s*(p|div|br|li|tr|h[1-6]|section|article)\\b[^>]*>");

    private static final Pattern TAG = Pattern.compile("(?s)<[^>]+>");

    private static final Pattern SPACES = Pattern.compile("[ \\t\\x0B\\f\\r]+");

    private static final Pattern MANY_BLANK = Pattern.compile("\\n{3,}");

    /** 文号：法释〔2024〕12 号 / 人社部发〔2026〕8 号 / 法发〔2023〕1 号 等。 */
    private static final Pattern DOC_NO = Pattern.compile(
            "([\\u4e00-\\u9fa5]{2,12}[〔\\[\\u3014]\\s*(?:19|20)\\d{2}\\s*[〕\\]\\u3015]\\s*\\d{1,4}\\s*号)");

    private static final Pattern DATE_CN = Pattern.compile(
            "((?:19|20)\\d{2})\\s*[年\\-/\\.]\\s*(\\d{1,2})\\s*[月\\-/\\.]\\s*(\\d{1,2})");

    private static final Pattern ARTICLE_NO = Pattern.compile(
            "第([一二三四五六七八九十百零〇两]{1,8})条");

    private LvHtml()
    {
    }

    /** HTML → 带换行的纯文本（块级标签转换行，去标签、压缩空白）。 */
    public static String text(String html)
    {
        if (html == null || html.isEmpty())
        {
            return "";
        }
        String s = SCRIPT_STYLE.matcher(html).replaceAll(" ");
        s = BLOCK.matcher(s).replaceAll("\n");
        s = TAG.matcher(s).replaceAll("");
        s = unescape(s);
        s = SPACES.matcher(s).replaceAll(" ");
        s = s.replace('\u00a0', ' ').replace('\u3000', ' ');
        StringBuilder sb = new StringBuilder(s.length());
        for (String line : s.split("\n"))
        {
            String t = line.trim();
            if (!t.isEmpty())
            {
                sb.append(t).append('\n');
            }
        }
        return MANY_BLANK.matcher(sb.toString()).replaceAll("\n\n").trim();
    }

    /** 只取指定 class 的容器内部 HTML（找不到返回 null）。 */
    public static String innerByClass(String html, String className)
    {
        if (html == null)
        {
            return null;
        }
        Pattern open = Pattern.compile("(?is)<div[^>]*class=\"[^\"]*" + Pattern.quote(className) + "[^\"]*\"[^>]*>");
        Matcher m = open.matcher(html);
        if (!m.find())
        {
            return null;
        }
        int from = m.end();
        int depth = 1;
        int i = from;
        Pattern div = Pattern.compile("(?is)</?div\\b[^>]*>");
        Matcher d = div.matcher(html);
        d.region(from, html.length());
        while (d.find())
        {
            String tag = d.group();
            if (tag.startsWith("</"))
            {
                depth--;
                if (depth == 0)
                {
                    return html.substring(from, d.start());
                }
            }
            else
            {
                depth++;
            }
            i = d.end();
        }
        return html.substring(from, Math.min(i, html.length()));
    }

    /** 抽取文号（找不到返回 null）。 */
    public static String docNo(String text)
    {
        if (text == null)
        {
            return null;
        }
        Matcher m = DOC_NO.matcher(text);
        return m.find() ? m.group(1).replace(" ", "") : null;
    }

    /** 抽取首个日期（找不到返回 null）。 */
    public static LocalDate date(String text)
    {
        if (text == null)
        {
            return null;
        }
        Matcher m = DATE_CN.matcher(text);
        if (!m.find())
        {
            return null;
        }
        try
        {
            return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3)));
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** 从正文里切出「第X条 …」条文，用于写入法条表；无条文结构返回空列表。 */
    public static List<String[]> articles(String text)
    {
        List<String[]> list = new ArrayList<>();
        if (text == null || text.isEmpty())
        {
            return list;
        }
        Matcher m = ARTICLE_NO.matcher(text);
        List<int[]> marks = new ArrayList<>();
        List<String> nos = new ArrayList<>();
        while (m.find())
        {
            marks.add(new int[] { m.start(), m.end() });
            nos.add("第" + m.group(1) + "条");
        }
        for (int i = 0; i < marks.size(); i++)
        {
            int start = marks.get(i)[1];
            int end = i + 1 < marks.size() ? marks.get(i + 1)[0] : Math.min(text.length(), start + 4000);
            String body = text.substring(start, end).trim();
            if (body.length() < 4)
            {
                continue;
            }
            list.add(new String[] { nos.get(i), body });
        }
        return list;
    }

    /** 取第一个匹配组的文本。 */
    public static String firstGroup(String text, String regex, int group)
    {
        if (text == null)
        {
            return null;
        }
        Matcher m = Pattern.compile(regex).matcher(text);
        if (m.find())
        {
            String v = m.group(group);
            return v == null ? null : v.trim();
        }
        return null;
    }

    private static String unescape(String s)
    {
        return s.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&ldquo;", "“")
                .replace("&rdquo;", "”")
                .replace("&mdash;", "—")
                .replace("&hellip;", "…");
    }
}
