package com.ruoyi.lvheng.cases.domain;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import com.ruoyi.lvheng.cases.domain.LvCaseParty;
import com.ruoyi.lvheng.cases.domain.LvDeadline;

/**
 * 案件台账 lv_case
 */
public class LvCase implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private String name;
    private String caseType;
    /** 民事 / 刑事 */
    private String caseCategory;
    /** 级联选中的最后一级 */
    private String caseSubtype;
    /** 级联路径 JSON */
    private String caseSubtypePath;
    /** 手填的更具体类型 */
    private String caseTypeCustom;
    /** 关联客户ID（历史字段，新录入走当事人） */
    private Long clientId;

    /** 关联客户名称（列表回显，非表字段） */
    private String clientName;
    /** 负责律师 sys_user.user_id */
    private Long lawyerId;
    /** 负责律师姓名（列表回显，非表字段） */
    private String lawyerName;
    private String party;
    private String court;
    private String status;
    private String note;
    /** 案号（阶段 1 新增列） */
    private String caseNo;
    /** 案由代码：injury / labor / general ... */
    private String caseTypeCode;
    /** 标的额 */
    private BigDecimal amount;
    /** 阶段：intake / hearing / appeal ... */
    private String stage;
    /** 开庭日期 */
    private Date hearingDate;
    /** 立案日期 */
    private Date filingDate;
    /** 案情摘要（AI 提取的 facts） */
    private String facts;
    /** 数据来源：manual / lvcheng / ai-extract */
    private String source;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String remark;
    /** 非表字段（关联/计算用，仅序列化） */
    private List<LvDeadline> deadlines;
    /** 非表字段：当事人行 */
    private List<LvCaseParty> parties;

    public String getCaseNo()
    {
        return caseNo;
    }

    public void setCaseNo(String caseNo)
    {
        this.caseNo = caseNo;
    }

    public String getCaseTypeCode()
    {
        return caseTypeCode;
    }

    public void setCaseTypeCode(String caseTypeCode)
    {
        this.caseTypeCode = caseTypeCode;
    }

    public BigDecimal getAmount()
    {
        return amount;
    }

    public void setAmount(BigDecimal amount)
    {
        this.amount = amount;
    }

    public String getStage()
    {
        return stage;
    }

    public void setStage(String stage)
    {
        this.stage = stage;
    }

    public Date getFilingDate()
    {
        return filingDate;
    }

    public void setFilingDate(Date filingDate)
    {
        this.filingDate = filingDate;
    }

    public String getFacts()
    {
        return facts;
    }

    public void setFacts(String facts)
    {
        this.facts = facts;
    }

    public String getSource()
    {
        return source;
    }

    public void setSource(String source)
    {
        this.source = source;
    }

    public Date getHearingDate()
    {
        return hearingDate;
    }

    public void setHearingDate(Date hearingDate)
    {
        this.hearingDate = hearingDate;
    }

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

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
    public String getCaseType()
    {
        return caseType;
    }

    public String getClientName() {
        return clientName;
    }

    public void setClientName(String clientName) {
        this.clientName = clientName;
    }

    public void setCaseType(String caseType)
    {
        this.caseType = caseType;
    }

    public String getCaseCategory()
    {
        return caseCategory;
    }

    public void setCaseCategory(String caseCategory)
    {
        this.caseCategory = caseCategory;
    }

    public String getCaseSubtype()
    {
        return caseSubtype;
    }

    public void setCaseSubtype(String caseSubtype)
    {
        this.caseSubtype = caseSubtype;
    }

    public String getCaseSubtypePath()
    {
        return caseSubtypePath;
    }

    public void setCaseSubtypePath(String caseSubtypePath)
    {
        this.caseSubtypePath = caseSubtypePath;
    }

    public String getCaseTypeCustom()
    {
        return caseTypeCustom;
    }

    public void setCaseTypeCustom(String caseTypeCustom)
    {
        this.caseTypeCustom = caseTypeCustom;
    }

    public Long getLawyerId()
    {
        return lawyerId;
    }

    public void setLawyerId(Long lawyerId)
    {
        this.lawyerId = lawyerId;
    }

    public String getLawyerName()
    {
        return lawyerName;
    }

    public void setLawyerName(String lawyerName)
    {
        this.lawyerName = lawyerName;
    }

    public String getParty()
    {
        return party;
    }

    public void setParty(String party)
    {
        this.party = party;
    }

    public String getCourt()
    {
        return court;
    }

    public void setCourt(String court)
    {
        this.court = court;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public String getNote()
    {
        return note;
    }

    public void setNote(String note)
    {
        this.note = note;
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

    public List<LvDeadline> getDeadlines()
    {
        return deadlines;
    }

    public void setDeadlines(List<LvDeadline> deadlines)
    {
        this.deadlines = deadlines;
    }

    public List<LvCaseParty> getParties()
    {
        return parties;
    }

    public void setParties(List<LvCaseParty> parties)
    {
        this.parties = parties;
    }
}
