package com.ruoyi.lvheng.cases.domain;

import java.io.Serializable;
import java.util.Date;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 案件期限 lv_deadline
 */
public class LvDeadline implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long caseId;
    private String label;
    private String assignee;
    private String deadlineType;
    private Date date;
    private Integer done;
    private Integer reminderDays;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String remark;
    /** 非表字段（关联/计算用，仅序列化） */
    private String caseName;
    /** 非表字段（关联/计算用，仅序列化） */
    private String caseType;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getCaseId()
    {
        return caseId;
    }

    public void setCaseId(Long caseId)
    {
        this.caseId = caseId;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public String getAssignee()
    {
        return assignee;
    }

    public void setAssignee(String assignee)
    {
        this.assignee = assignee;
    }

    public String getDeadlineType()
    {
        return deadlineType;
    }

    public void setDeadlineType(String deadlineType)
    {
        this.deadlineType = deadlineType;
    }

    public Date getDate()
    {
        return date;
    }

    public void setDate(Object date)
    {
        this.date = LvJson.toDate(date);
    }

    public Integer getDone()
    {
        return done;
    }

    public void setDone(Object done)
    {
        this.done = LvJson.toInt(done);
    }

    public Integer getReminderDays()
    {
        return reminderDays;
    }

    public void setReminderDays(Integer reminderDays)
    {
        this.reminderDays = reminderDays;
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

    public String getUpdateBy()
    {
        return updateBy;
    }

    public void setUpdateBy(String updateBy)
    {
        this.updateBy = updateBy;
    }

    public Date getUpdateTime()
    {
        return updateTime;
    }

    public void setUpdateTime(Date updateTime)
    {
        this.updateTime = updateTime;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
    }

    public String getCaseName()
    {
        return caseName;
    }

    public void setCaseName(String caseName)
    {
        this.caseName = caseName;
    }

    public String getCaseType()
    {
        return caseType;
    }

    public void setCaseType(String caseType)
    {
        this.caseType = caseType;
    }
}
