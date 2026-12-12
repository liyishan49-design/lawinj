package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import com.ruoyi.lvheng.calc.domain.LvApprovalCc;
import com.ruoyi.lvheng.calc.domain.LvApprovalNode;

/**
 * 审批单 lv_approval
 */
public class LvApproval implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private String typeCode;
    private String title;
    private Long applicantId;
    private Long applicantDeptId;
    private String bizModule;
    private Long bizId;
    private String formData;
    private String status;
    private Integer currentNode;
    private Integer urgent;
    private Date finishTime;
    private String summary;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;

    /** 非表字段（列表/详情展示用） */
    private String typeName;
    private String groupCode;
    private String applicantName;
    private String deptName;
    private Integer canAct;
    private List<LvApprovalNode> nodes;
    private List<LvApprovalCc> ccUsers;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getTypeCode()
    {
        return typeCode;
    }

    public void setTypeCode(String typeCode)
    {
        this.typeCode = typeCode;
    }

    public String getTitle()
    {
        return title;
    }

    public void setTitle(String title)
    {
        this.title = title;
    }

    public Long getApplicantId()
    {
        return applicantId;
    }

    public void setApplicantId(Long applicantId)
    {
        this.applicantId = applicantId;
    }

    public Long getApplicantDeptId()
    {
        return applicantDeptId;
    }

    public void setApplicantDeptId(Long applicantDeptId)
    {
        this.applicantDeptId = applicantDeptId;
    }

    public String getBizModule()
    {
        return bizModule;
    }

    public void setBizModule(String bizModule)
    {
        this.bizModule = bizModule;
    }

    public Long getBizId()
    {
        return bizId;
    }

    public void setBizId(Long bizId)
    {
        this.bizId = bizId;
    }

    public String getFormData()
    {
        return formData;
    }

    public void setFormData(String formData)
    {
        this.formData = formData;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Integer getCurrentNode()
    {
        return currentNode;
    }

    public void setCurrentNode(Integer currentNode)
    {
        this.currentNode = currentNode;
    }

    public Integer getUrgent()
    {
        return urgent;
    }

    public void setUrgent(Integer urgent)
    {
        this.urgent = urgent;
    }

    public Date getFinishTime()
    {
        return finishTime;
    }

    public void setFinishTime(Date finishTime)
    {
        this.finishTime = finishTime;
    }

    public String getSummary()
    {
        return summary;
    }

    public void setSummary(String summary)
    {
        this.summary = summary;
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

    public String getTypeName()
    {
        return typeName;
    }

    public void setTypeName(String typeName)
    {
        this.typeName = typeName;
    }

    public String getGroupCode()
    {
        return groupCode;
    }

    public void setGroupCode(String groupCode)
    {
        this.groupCode = groupCode;
    }

    public String getApplicantName()
    {
        return applicantName;
    }

    public void setApplicantName(String applicantName)
    {
        this.applicantName = applicantName;
    }

    public String getDeptName()
    {
        return deptName;
    }

    public void setDeptName(String deptName)
    {
        this.deptName = deptName;
    }

    public Integer getCanAct()
    {
        return canAct;
    }

    public void setCanAct(Integer canAct)
    {
        this.canAct = canAct;
    }

    public List<LvApprovalNode> getNodes()
    {
        return nodes;
    }

    public void setNodes(List<LvApprovalNode> nodes)
    {
        this.nodes = nodes;
    }

    public List<LvApprovalCc> getCcUsers()
    {
        return ccUsers;
    }

    public void setCcUsers(List<LvApprovalCc> ccUsers)
    {
        this.ccUsers = ccUsers;
    }
}
