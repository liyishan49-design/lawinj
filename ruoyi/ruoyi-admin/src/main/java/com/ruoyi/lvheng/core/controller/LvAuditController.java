package com.ruoyi.lvheng.core.controller;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.core.domain.LvAuditLog;
import com.ruoyi.lvheng.core.mapper.LvAuditLogMapper;

/**
 * 操作审计日志接口（全所视角，权限注解 lv:audit:admin 待补）
 * GET /lv/audit/list    审计日志（分页，按时间倒序，user/module 筛选）
 * GET /lv/audit/export  导出审计日志
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/audit")
public class LvAuditController extends BaseController
{
    @Autowired
    private LvAuditLogMapper auditLogMapper;

    /** 审计日志（分页） */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String user,
            @RequestParam(required = false) String module)
    {
        startPage();
        List<LvAuditLog> list = auditLogMapper.selectAuditList(user, module);
        return getDataTable(list);
    }

    /** 导出审计日志（不分页） */
    @GetMapping("/export")
    public AjaxResult export(@RequestParam(required = false) String user,
            @RequestParam(required = false) String module)
    {
        List<LvAuditLog> list = auditLogMapper.selectAuditList(user, module);
        return AjaxResult.success(list);
    }
}
