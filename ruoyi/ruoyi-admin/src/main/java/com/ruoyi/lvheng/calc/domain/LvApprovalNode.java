package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批节点 lv_approval_node
 * 一个节点（seq）下按审批人拆行：mode=any 任一行通过即推进，mode=all 需本节点所有行都通过。
 */
public class LvApprovalNode implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long approvalId;
    private Integer seq;
    private String nodeName;
    private String approverType;
    private String approverValue;
    private String mode;
    private String action;
    private Long approverId;

    /** 实际处理人（代理审批时与 approverId 不同） */
    private Long actedBy;
    private String opinion;
    private Date actedAt;
    private Date deadline;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;

    /** 非表字段（列表/详情展示用） */
    private String approverName;

    /** 非表字段：实际处理人姓名 */
    private String actedByName;

    /** 非表字段：是否由他人代理处理 */
    private Integer delegated;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getApprovalId()
    {
        return approvalId;
    }

    public void setApprovalId(Long approvalId)
    {
        this.approvalId = approvalId;
    }

    public Integer getSeq()
    {
        return seq;
    }

    public void setSeq(Integer seq)
    {
        this.seq = seq;
    }

    public String getNodeName()
    {
        return nodeName;
    }

    public void setNodeName(String nodeName)
    {
        this.nodeName = nodeName;
    }

    public String getApproverType()
    {
        return approverType;
    }

    public void setApproverType(String approverType)
    {
        this.approverType = approverType;
    }

    public String getApproverValue()
    {
        return approverValue;
    }

    public void setApproverValue(String approverValue)
    {
        this.approverValue = approverValue;
    }

    public String getMode()
    {
        return mode;
    }

    public void setMode(String mode)
    {
        this.mode = mode;
    }

    public String getAction()
    {
        return action;
    }

    public void setAction(String action)
    {
        this.action = action;
    }

    public Long getApproverId()
    {
        return approverId;
    }

    public void setApproverId(Long approverId)
    {
        this.approverId = approverId;
    }

    public String getOpinion()
    {
        return opinion;
    }

    public void setOpinion(String opinion)
    {
        this.opinion = opinion;
    }

    public Date getActedAt()
    {
        return actedAt;
    }

    public void setActedAt(Date actedAt)
    {
        this.actedAt = actedAt;
    }

    public Date getDeadline()
    {
        return deadline;
    }

    public void setDeadline(Date deadline)
    {
        this.deadline = deadline;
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


    public Long getActedBy()
    {
        return actedBy;
    }

    public void setActedBy(Long actedBy)
    {
        this.actedBy = actedBy;
    }

    public String getActedByName()
    {
        return actedByName;
    }

    public void setActedByName(String actedByName)
    {
        this.actedByName = actedByName;
    }

    public Integer getDelegated()
    {
        return delegated;
    }

    public void setDelegated(Integer delegated)
    {
        this.delegated = delegated;
    }

    public String getApproverName()
    {
        return approverName;
    }

    public void setApproverName(String approverName)
    {
        this.approverName = approverName;
    }
}
