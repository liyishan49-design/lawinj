package com.ruoyi.lvheng.core.domain;

import java.io.Serializable;
import java.util.Date;

/**
 * 成员在岗状态 lv_presence（一人一行；不含坐标/IP/设备信息）
 *
 * @author lvheng
 */
public class LvPresence implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private String state;
    private String source;
    private String note;
    private Date until;
    private Integer isPublic;
    private Date lastPing;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;

    /** 非表字段：看板展示用 */
    private String userName;
    private Long deptId;
    private String deptName;
    private String stateLabel;
    private String noteView;
    private Boolean self;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Date getUntil() { return until; }
    public void setUntil(Date until) { this.until = until; }
    public Integer getIsPublic() { return isPublic; }
    public void setIsPublic(Integer isPublic) { this.isPublic = isPublic; }
    public Date getLastPing() { return lastPing; }
    public void setLastPing(Date lastPing) { this.lastPing = lastPing; }
    public String getCreateBy() { return createBy; }
    public void setCreateBy(String createBy) { this.createBy = createBy; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public String getUpdateBy() { return updateBy; }
    public void setUpdateBy(String updateBy) { this.updateBy = updateBy; }
    public Date getUpdateTime() { return updateTime; }
    public void setUpdateTime(Date updateTime) { this.updateTime = updateTime; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public Long getDeptId() { return deptId; }
    public void setDeptId(Long deptId) { this.deptId = deptId; }
    public String getDeptName() { return deptName; }
    public void setDeptName(String deptName) { this.deptName = deptName; }
    public String getStateLabel() { return stateLabel; }
    public void setStateLabel(String stateLabel) { this.stateLabel = stateLabel; }
    public String getNoteView() { return noteView; }
    public void setNoteView(String noteView) { this.noteView = noteView; }
    public Boolean getSelf() { return self; }
    public void setSelf(Boolean self) { this.self = self; }
}
