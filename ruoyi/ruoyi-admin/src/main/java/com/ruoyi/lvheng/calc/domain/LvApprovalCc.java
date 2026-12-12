package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批抄送 lv_approval_cc
 */
public class LvApprovalCc implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long approvalId;
    private Long userId;
    private Date readAt;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;

    /** 非表字段（展示用） */
    private String userName;
    private String nickName;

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

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public Date getReadAt()
    {
        return readAt;
    }

    public void setReadAt(Date readAt)
    {
        this.readAt = readAt;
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

    public String getUserName()
    {
        return userName;
    }

    public void setUserName(String userName)
    {
        this.userName = userName;
    }

    public String getNickName()
    {
        return nickName;
    }

    public void setNickName(String nickName)
    {
        this.nickName = nickName;
    }
}
