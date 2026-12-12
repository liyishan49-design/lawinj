package com.ruoyi.lvheng.cases.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 案件当事人 lv_case_party
 */
public class LvCaseParty implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long caseId;
    /** 委托人 / 对方当事人 / 第三人 */
    private String role;
    private String name;
    /** 个人 / 单位 */
    private String partyKind;
    private String phone;
    /** 身份证号或统一社会信用代码 */
    private String idCode;
    private String note;
    /** 客户等级，如 A/B/C/普通 */
    private String level;
    /** 由 lv_client 迁入时记下原客户 ID */
    private Long clientId;
    private Integer sortNo;
    private Date createTime;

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

    public String getRole()
    {
        return role;
    }

    public void setRole(String role)
    {
        this.role = role;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getPartyKind()
    {
        return partyKind;
    }

    public void setPartyKind(String partyKind)
    {
        this.partyKind = partyKind;
    }

    public String getPhone()
    {
        return phone;
    }

    public void setPhone(String phone)
    {
        this.phone = phone;
    }

    public String getIdCode()
    {
        return idCode;
    }

    public void setIdCode(String idCode)
    {
        this.idCode = idCode;
    }

    public String getNote()
    {
        return note;
    }

    public void setNote(String note)
    {
        this.note = note;
    }

    public String getLevel()
    {
        return level;
    }

    public void setLevel(String level)
    {
        this.level = level;
    }

    public Long getClientId()
    {
        return clientId;
    }

    public void setClientId(Long clientId)
    {
        this.clientId = clientId;
    }

    public Integer getSortNo()
    {
        return sortNo;
    }

    public void setSortNo(Integer sortNo)
    {
        this.sortNo = sortNo;
    }

    public Date getCreateTime()
    {
        return createTime;
    }

    public void setCreateTime(Date createTime)
    {
        this.createTime = createTime;
    }
}
