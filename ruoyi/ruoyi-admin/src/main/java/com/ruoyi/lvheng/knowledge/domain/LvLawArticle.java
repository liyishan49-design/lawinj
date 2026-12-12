package com.ruoyi.lvheng.knowledge.domain;

import java.io.Serializable;

/**
 * 法条 lv_law_article
 */
public class LvLawArticle implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long lawId;
    private String no;
    private String content;

    /** 查询用：法律名（非表字段） */
    private String lawName;
    private String lawShort;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getLawId() { return lawId; }
    public void setLawId(Long lawId) { this.lawId = lawId; }

    public String getNo() { return no; }
    public void setNo(String no) { this.no = no; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getLawName() { return lawName; }
    public void setLawName(String lawName) { this.lawName = lawName; }

    public String getLawShort() { return lawShort; }
    public void setLawShort(String lawShort) { this.lawShort = lawShort; }
}
