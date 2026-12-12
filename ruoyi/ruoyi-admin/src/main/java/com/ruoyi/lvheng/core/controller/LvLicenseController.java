package com.ruoyi.lvheng.core.controller;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.lvheng.core.domain.LvAuditLog;
import com.ruoyi.lvheng.core.mapper.LvAuditLogMapper;
import com.ruoyi.lvheng.core.service.LvLicenseService;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 软件授权
 *
 * GET    /lv/license          当前授权状态（任何登录用户可读，前端横幅用）
 * GET    /lv/license/machine  本机机器码 + 候选集合（用于向厂商申请授权）
 * POST   /lv/license/import   导入 .lic 文件（仅管理员）
 * DELETE /lv/license          清空授权，回到试用（仅管理员）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/license")
public class LvLicenseController extends BaseController
{
    @Autowired
    private LvLicenseService licenseService;

    @Autowired
    private LvAuditLogMapper auditLogMapper;

    /** 当前授权状态 */
    @GetMapping
    public AjaxResult status()
    {
        return AjaxResult.success(licenseService.status());
    }

    /** 本机机器码与候选集合 */
    @GetMapping("/machine")
    public AjaxResult machine()
    {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("machine", licenseService.machineCode());
        data.put("candidates", licenseService.candidates());
        return AjaxResult.success(data);
    }

    /** 导入授权文件内容（.lic 全文放在 text 字段） */
    @PostMapping("/import")
    public AjaxResult importLicense(@RequestBody Map<String, Object> body)
    {
        if (!isAdmin())
        {
            return AjaxResult.error(403, "只有管理员可以导入授权文件");
        }
        String text = LvJson.str(body == null ? null : body.get("text"));
        if (StringUtils.isEmpty(text))
        {
            return AjaxResult.error("授权文件内容为空");
        }
        LvLicenseService.GuardState before = licenseService.guardState();
        licenseService.importLicense(text);
        audit("license.import", "导入授权文件（导入前 " + (before.readonly ? "只读" : "可用") + "，已用席位 "
                + before.used + "）");
        return AjaxResult.success("授权导入成功", licenseService.status());
    }

    /** 清空授权，回到试用 */
    @DeleteMapping
    public AjaxResult remove()
    {
        if (!isAdmin())
        {
            return AjaxResult.error(403, "只有管理员可以清除授权");
        }
        licenseService.removeLicense();
        audit("license.remove", "清除授权，回到试用");
        return AjaxResult.success("已清除授权，回到试用", licenseService.status());
    }

    // ------------------------------------------------------------------

    /** 仅超级管理员（admin）可导入/清除授权 */
    private boolean isAdmin()
    {
        try
        {
            SysUser user = getLoginUser().getUser();
            return user != null && user.isAdmin();
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private void audit(String action, String detail)
    {
        try
        {
            LvAuditLog log = new LvAuditLog();
            log.setUserId(getUserId());
            log.setAction(action);
            log.setTarget("license");
            log.setResult(detail);
            log.setCreateTime(new Date());
            auditLogMapper.insertAuditLog(log);
        }
        catch (Exception ignored)
        {
        }
    }
}
