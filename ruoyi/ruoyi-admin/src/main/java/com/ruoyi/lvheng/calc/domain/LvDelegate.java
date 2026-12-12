package com.ruoyi.lvheng.calc.domain;

import java.util.Date;
import org.springframework.format.annotation.DateTimeFormat;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

/**
 * 审批委托（代理审批）
 *
 * 律师出差/开庭时，把「待我审批」临时托付给同事；到期自动失效，不用记得关。
 *
 * @author lvheng
 */
public class LvDelegate extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;

    /** 委托人（原审批人） */
    private Long userId;

    /** 代理人（代为审批的人） */
    private Long delegateId;

    /** 适用范围：空=全部类型；否则逗号分隔的审批类型 code */
    private String typeScope;

    /** 生效日（前端传 yyyy-MM-dd） */
    @JsonFormat(pattern = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date startDate;

    /** 失效日（含当天，前端传 yyyy-MM-dd） */
    @JsonFormat(pattern = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date endDate;

    /** 委托原因 */
    private String reason;

    /** 1 生效 0 停用 */
    private Integer enabled;

    /** pending 待被委托人确认 / accepted 已接受（真正生效）/ rejected 已拒绝 */
    private String status;

    /** 被委托人接受的时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date acceptedTime;

    /** 非表字段：姓名展示 */
    private String userName;

    private String delegateName;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Date getAcceptedTime()
    {
        return acceptedTime;
    }

    public void setAcceptedTime(Date acceptedTime)
    {
        this.acceptedTime = acceptedTime;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public Long getDelegateId()
    {
        return delegateId;
    }

    public void setDelegateId(Long delegateId)
    {
        this.delegateId = delegateId;
    }

    public String getTypeScope()
    {
        return typeScope;
    }

    public void setTypeScope(String typeScope)
    {
        this.typeScope = typeScope;
    }

    public Date getStartDate()
    {
        return startDate;
    }

    public void setStartDate(Date startDate)
    {
        this.startDate = startDate;
    }

    public Date getEndDate()
    {
        return endDate;
    }

    public void setEndDate(Date endDate)
    {
        this.endDate = endDate;
    }

    public String getReason()
    {
        return reason;
    }

    public void setReason(String reason)
    {
        this.reason = reason;
    }

    public Integer getEnabled()
    {
        return enabled;
    }

    public void setEnabled(Integer enabled)
    {
        this.enabled = enabled;
    }

    public String getUserName()
    {
        return userName;
    }

    public void setUserName(String userName)
    {
        this.userName = userName;
    }

    public String getDelegateName()
    {
        return delegateName;
    }

    public void setDelegateName(String delegateName)
    {
        this.delegateName = delegateName;
    }
}
