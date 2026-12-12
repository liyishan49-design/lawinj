package com.ruoyi.lvheng.knowledge.domain;

import java.io.Serializable;
import java.util.Date;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 版本对比记录 lv_version_compare
 */
public class LvVersionCompare implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private Long contractId;
    private String oldContent;
    private String newContent;
    private String diff;
    private Integer scoreOld;
    private Integer scoreNew;
    private String createBy;
    private Date createTime;
    private String remark;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public Long getContractId()
    {
        return contractId;
    }

    public void setContractId(Long contractId)
    {
        this.contractId = contractId;
    }

    public String getOldContent()
    {
        return oldContent;
    }

    public void setOldContent(String oldContent)
    {
        this.oldContent = oldContent;
    }

    public String getNewContent()
    {
        return newContent;
    }

    public void setNewContent(String newContent)
    {
        this.newContent = newContent;
    }

    public String getDiff()
    {
        return diff;
    }

    public void setDiff(Object diff)
    {
        this.diff = LvJson.toJson(diff);
    }

    public Integer getScoreOld()
    {
        return scoreOld;
    }

    public void setScoreOld(Integer scoreOld)
    {
        this.scoreOld = scoreOld;
    }

    public Integer getScoreNew()
    {
        return scoreNew;
    }

    public void setScoreNew(Integer scoreNew)
    {
        this.scoreNew = scoreNew;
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
}
