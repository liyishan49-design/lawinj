package com.ruoyi.lvheng.calc.domain;

import java.io.Serializable;
import java.util.Date;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 批量审查任务 lv_batch_job
 */
public class LvBatchJob implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private String title;
    private Integer total;
    private Integer done;
    private Integer fail;
    private String status;
    private String result;
    private String createBy;
    private Date createTime;
    private Date updateTime;
    private String remark;
    /** 非表字段（关联/计算用，仅序列化） */
    private Integer progress;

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

    public String getTitle()
    {
        return title;
    }

    public void setTitle(String title)
    {
        this.title = title;
    }

    public Integer getTotal()
    {
        return total;
    }

    public void setTotal(Integer total)
    {
        this.total = total;
    }

    public Integer getDone()
    {
        return done;
    }

    public void setDone(Integer done)
    {
        this.done = done;
    }

    public Integer getFail()
    {
        return fail;
    }

    public void setFail(Integer fail)
    {
        this.fail = fail;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public String getResult()
    {
        return result;
    }

    public void setResult(Object result)
    {
        this.result = LvJson.toJson(result);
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

    public Integer getProgress()
    {
        return progress;
    }

    public void setProgress(Integer progress)
    {
        this.progress = progress;
    }
}
