package com.ruoyi.lvheng.knowledge.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 法律主表 lv_law
 */
public class LvLaw implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String name;
    private String shortName;
    private String lawType;
    private String status;
    private String docNo;
    private String retiredLaw;
    private String replaceBy;
    private Date effectiveDate;
    private Integer articleCount;
    private String source;
    private String remark;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getShortName() { return shortName; }
    public void setShortName(String shortName) { this.shortName = shortName; }

    public String getLawType() { return lawType; }
    public void setLawType(String lawType) { this.lawType = lawType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getDocNo() { return docNo; }
    public void setDocNo(String docNo) { this.docNo = docNo; }

    public String getRetiredLaw() { return retiredLaw; }
    public void setRetiredLaw(String retiredLaw) { this.retiredLaw = retiredLaw; }

    public String getReplaceBy() { return replaceBy; }
    public void setReplaceBy(String replaceBy) { this.replaceBy = replaceBy; }

    public Date getEffectiveDate() { return effectiveDate; }
    public void setEffectiveDate(Date effectiveDate) { this.effectiveDate = effectiveDate; }

    public Integer getArticleCount() { return articleCount; }
    public void setArticleCount(Integer articleCount) { this.articleCount = articleCount; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
