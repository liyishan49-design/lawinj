package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 审查结果 lv_review_result
 */
public class LvReviewResult implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long contractId;
    private Long userId;
    private Integer score;
    private String level;
    private Integer totalClauses;
    private Integer hitCount;
    private Integer highCount;
    private Integer midCount;
    private Integer lowCount;
    private Integer missingCount;
    private String contractType;
    private String stance;
    private String detail;
    private String createBy;
    private Date createTime;
    private String remark;

    /** 关联案件（阶段3） */
    private Long caseId;
    /** 非表字段（关联/计算用，仅序列化） */
    private String contractTitle;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getContractId()
    {
        return contractId;
    }

    public void setContractId(Long contractId)
    {
        this.contractId = contractId;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public Integer getScore()
    {
        return score;
    }

    public void setScore(Integer score)
    {
        this.score = score;
    }

    public String getLevel()
    {
        return level;
    }

    public void setLevel(String level)
    {
        this.level = level;
    }

    public Integer getTotalClauses()
    {
        return totalClauses;
    }

    public void setTotalClauses(Integer totalClauses)
    {
        this.totalClauses = totalClauses;
    }

    public Integer getHitCount()
    {
        return hitCount;
    }

    public void setHitCount(Integer hitCount)
    {
        this.hitCount = hitCount;
    }

    public Integer getHighCount()
    {
        return highCount;
    }

    public void setHighCount(Integer highCount)
    {
        this.highCount = highCount;
    }

    public Integer getMidCount()
    {
        return midCount;
    }

    public void setMidCount(Integer midCount)
    {
        this.midCount = midCount;
    }

    public Integer getLowCount()
    {
        return lowCount;
    }

    public void setLowCount(Integer lowCount)
    {
        this.lowCount = lowCount;
    }

    public Integer getMissingCount()
    {
        return missingCount;
    }

    public void setMissingCount(Integer missingCount)
    {
        this.missingCount = missingCount;
    }

    public String getContractType()
    {
        return contractType;
    }

    public void setContractType(String contractType)
    {
        this.contractType = contractType;
    }

    public String getStance()
    {
        return stance;
    }

    public void setStance(String stance)
    {
        this.stance = stance;
    }

    public String getDetail()
    {
        return detail;
    }

    public void setDetail(Object detail)
    {
        this.detail = LvJson.toJson(detail);
    }

    public String getCreateBy()
    {
        return createBy;
    }

    public void setCreateBy(String createBy)
    {
        this.createBy = createBy;
    }

    public Date getCreateTime()
    {
        return createTime;
    }

    public void setCreateTime(Date createTime)
    {
        this.createTime = createTime;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
    }

    public String getContractTitle()
    {
        return contractTitle;
    }

    public void setContractTitle(String contractTitle)
    {
        this.contractTitle = contractTitle;
    }

    public Long getCaseId()
    {
        return caseId;
    }

    public void setCaseId(Long caseId)
    {
        this.caseId = caseId;
    }
}
