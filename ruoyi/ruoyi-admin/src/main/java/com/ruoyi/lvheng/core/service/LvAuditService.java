package com.ruoyi.lvheng.core.service;

import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.lvheng.core.domain.LvAuditLog;
import com.ruoyi.lvheng.core.mapper.LvAuditLogMapper;

/**
 * 全局审计服务：合同/案件/文书等业务操作统一写审计日志（lv_audit_log）。
 * result 只有 varchar(10)，约定 ok/fail/denied；明细合并进 target（varchar(255)）。
 * 审计失败只记日志、不阻断业务。
 *
 * @author lvheng
 */
@Service
public class LvAuditService
{
    @Autowired
    private LvAuditLogMapper auditLogMapper;

    public void audit(Long userId, String action, String target, String detail)
    {
        audit(userId, action, target, detail, "ok");
    }

    public void audit(Long userId, String action, String target, String detail, String result)
    {
        try
        {
            LvAuditLog row = new LvAuditLog();
            row.setUserId(userId);
            row.setAction(abbr(action, 50));
            String merged = (detail == null || detail.isEmpty()) ? target : target + " | " + detail;
            row.setTarget(abbr(merged, 255));
            row.setResult(abbr(result, 10));
            row.setIp(abbr(IpUtils.getIpAddr(), 64));
            row.setCreateTime(new Date());
            auditLogMapper.insertAuditLog(row);
        }
        catch (Exception e)
        {
            // 审计失败不阻断业务
        }
    }

    private static String abbr(String s, int max)
    {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
