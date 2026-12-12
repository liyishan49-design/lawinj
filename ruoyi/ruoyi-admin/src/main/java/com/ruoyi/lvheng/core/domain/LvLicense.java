package com.ruoyi.lvheng.core.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 软件授权 lv_license（单行表，id 固定为 1）
 *
 * 一行记录代表「当前这台服务器已导入的授权文件」；
 * 没有记录时走试用逻辑（30 天 / 3 席位）。
 *
 * @author lvheng
 */
public class LvLicense implements Serializable
{
    private static final long serialVersionUID = 1L;

    /** 主键，固定 1 */
    private Long id;

    /** 客户名称（律所名） */
    private String customer;

    /** 机器码，* 表示不绑机器（站点授权） */
    private String machine;

    /** 授权席位（启用账号上限） */
    private Integer seats;

    /** 版本：trial/basic/enterprise */
    private String edition;

    /** 功能点，逗号分隔（contract,approval,client...） */
    private String features;

    /** 签发日期 yyyy-MM-dd */
    private String issued;

    /** 到期日期 yyyy-MM-dd */
    private String expire;

    /** 导入的 .lic 文件全文（JSON 原文，用于审计/排障） */
    private String rawText;

    /** HMAC-SHA256 签名（小写十六进制） */
    private String sig;

    private Date createTime;

    private Date updateTime;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getCustomer()
    {
        return customer;
    }

    public void setCustomer(String customer)
    {
        this.customer = customer;
    }

    public String getMachine()
    {
        return machine;
    }

    public void setMachine(String machine)
    {
        this.machine = machine;
    }

    public Integer getSeats()
    {
        return seats;
    }

    public void setSeats(Integer seats)
    {
        this.seats = seats;
    }

    public String getEdition()
    {
        return edition;
    }

    public void setEdition(String edition)
    {
        this.edition = edition;
    }

    public String getFeatures()
    {
        return features;
    }

    public void setFeatures(String features)
    {
        this.features = features;
    }

    public String getIssued()
    {
        return issued;
    }

    public void setIssued(String issued)
    {
        this.issued = issued;
    }

    public String getExpire()
    {
        return expire;
    }

    public void setExpire(String expire)
    {
        this.expire = expire;
    }

    public String getRawText()
    {
        return rawText;
    }

    public void setRawText(String rawText)
    {
        this.rawText = rawText;
    }

    public String getSig()
    {
        return sig;
    }

    public void setSig(String sig)
    {
        this.sig = sig;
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

    @Override
    public String toString()
    {
        return "LvLicense{" + "id=" + id + ", customer='" + customer + '\'' + ", machine='" + machine + '\''
                + ", seats=" + seats + ", edition='" + edition + '\'' + ", expire='" + expire + '\''
                + ", updateTime=" + updateTime + '}';
    }
}
