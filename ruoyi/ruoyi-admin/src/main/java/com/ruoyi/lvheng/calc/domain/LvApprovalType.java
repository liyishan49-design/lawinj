package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批类型 lv_approval_type
 * form_schema / flow_schema 存 JSON 字符串，详情接口另行解析成对象返回。
 */
public class LvApprovalType implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private String code;
    private String name;
    private String groupCode;
    private String formSchema;
    private String flowSchema;
    private Integer enabled;
    private Integer builtin;
    private String remark;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getCode()
    {
        return code;
    }

    public void setCode(String code)
    {
        this.code = code;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getGroupCode()
    {
        return groupCode;
    }

    public void setGroupCode(String groupCode)
    {
        this.groupCode = groupCode;
    }

    public String getFormSchema()
    {
        return formSchema;
    }

    public void setFormSchema(String formSchema)
    {
        this.formSchema = formSchema;
    }

    public String getFlowSchema()
    {
        return flowSchema;
    }

    public void setFlowSchema(String flowSchema)
    {
        this.flowSchema = flowSchema;
    }

    public Integer getEnabled()
    {
        return enabled;
    }

    public void setEnabled(Integer enabled)
    {
        this.enabled = enabled;
    }

    public Integer getBuiltin()
    {
        return builtin;
    }

    public void setBuiltin(Integer builtin)
    {
        this.builtin = builtin;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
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
}
