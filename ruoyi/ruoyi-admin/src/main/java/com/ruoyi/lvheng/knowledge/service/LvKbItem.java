package com.ruoyi.lvheng.knowledge.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 抓取到的一条原始口径/法规条目（解析器输出，尚未入库）。
 */
public class LvKbItem
{
    /** 原始页面地址，用于去重与溯源。 */
    public String url;

    public String title;

    /** 文号，如「法释〔2026〕3号」。 */
    public String docNo;

    public LocalDate publishDate;

    /** 制定 / 发布机关。 */
    public String department;

    /** 正文纯文本。 */
    public String body = "";

    /** 业务分类：labor/commercial/criminal/enforcement/other。 */
    public String category = "other";

    /** 文书性质：interpretation/reply/fada/law/regulation。 */
    public String docCategory = "interpretation";

    /** 效力层级：binding/guidance/refer。 */
    public String authorityLevel = "binding";

    /** 时效状态：valid/abolished。 */
    public String validityStatus = "valid";

    /** 是否属于对既有规则的修订 / 替代（写入口径演进表）。 */
    public boolean revision;

    /** 抽取到的条文（no, content），为空表示非条文型文件。 */
    public List<String[]> articles = new ArrayList<>();

    /** 正文去掉首尾空白与多余换行，便于计算指纹。 */
    public String normalizedBody()
    {
        if (body == null)
        {
            return "";
        }
        return body.replaceAll("[ \\t\\u3000]+", " ").replaceAll("\\n{2,}", "\n").trim();
    }
}
