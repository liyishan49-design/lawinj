package com.ruoyi.lvheng.cases.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.cases.mapper.LvLaborMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;
import com.ruoyi.lvheng.core.service.LvRulesService;

/**
 * 劳动/工伤案件档案接口（案件中心 → 精算/文书的数据源）
 *
 * GET  /lv/labor/{caseId}  读取某案档案（不存在时返回按案件基础信息预填的骨架）
 * POST /lv/labor           保存（按 case_id upsert，同时把基础信息回写 lv_case）
 * GET  /lv/labor/regions   地区规则选项
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/labor")
public class LvLaborController extends BaseController
{
    @Autowired
    private LvLaborMapper laborMapper;

    @Autowired
    private LvRulesService rulesService;

    @Autowired
    private LvAuditService auditService;

    @GetMapping("/regions")
    public AjaxResult regions()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("regions", rulesService.regionOptions());
        data.put("defaultRegion", rulesService.defaultRegion());
        data.put("version", rulesService.version());
        return AjaxResult.success(data);
    }

    @GetMapping("/{caseId}")
    public AjaxResult get(@PathVariable Long caseId)
    {
        Map<String, Object> labor = laborMapper.selectByCase(caseId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseId", caseId);
        data.put("region", rulesService.defaultRegion());
        data.put("exists", labor != null);
        if (labor == null)
        {
            // 骨架：让前端表单直接可填，不必先建空记录
            data.put("workerName", null);
            data.put("wageMonthly", null);
        }
        else
        {
            data.putAll(labor);
        }
        data.put("regionMeta", rulesService.region((String) data.get("region")));
        return AjaxResult.success(data);
    }

    @PostMapping
    public AjaxResult save(@RequestBody Map<String, Object> body)
    {
        Object caseIdObj = body.get("caseId");
        if (caseIdObj == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        Long caseId = Long.valueOf(String.valueOf(caseIdObj));
        normalizeFlags(body);
        body.put("caseId", caseId);
        boolean exists = laborMapper.selectIdByCase(caseId) != null;
        if (exists)
        {
            laborMapper.updateLabor(body);
        }
        else
        {
            if (body.get("region") == null || String.valueOf(body.get("region")).isBlank())
            {
                body.put("region", rulesService.defaultRegion());
            }
            laborMapper.insertLabor(body);
        }
        auditService.audit(getUserId(), exists ? "labor.update" : "labor.create", "case:" + caseId, "劳动档案保存");
        Map<String, Object> saved = laborMapper.selectByCase(caseId);
        return AjaxResult.success(exists ? "已更新劳动档案" : "已建立劳动档案", saved);
    }

    /** 把前端传来的 true/false、是/否 统一成库里约定的 '1'/'0' */
    private void normalizeFlags(Map<String, Object> body)
    {
        String[] flags = { "terminated", "insurancePaid", "illegalTermination" };
        for (String key : flags)
        {
            Object v = body.get(key);
            if (v == null)
            {
                continue;
            }
            if (v instanceof Boolean)
            {
                body.put(key, ((Boolean) v) ? "1" : "0");
                continue;
            }
            String s = String.valueOf(v).trim().toLowerCase();
            if ("true".equals(s) || "1".equals(s) || "是".equals(s) || "yes".equals(s))
            {
                body.put(key, "1");
            }
            else if ("false".equals(s) || "0".equals(s) || "否".equals(s) || "no".equals(s))
            {
                body.put(key, "0");
            }
        }
    }
}
