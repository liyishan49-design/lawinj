package com.ruoyi.lvheng.cases.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.cases.service.LvCaseExtractService;
import com.ruoyi.lvheng.cases.service.LvCaseExtractService.Material;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 案件材料智能提取（AI 识别建档 / AI 提取回填台账）。
 *
 * <p>全部接口挂在 /lv/** 下，受授权守护拦截器约束。</p>
 */
@RestController
@RequestMapping("/lv/case/extract")
public class LvCaseExtractController extends BaseController
{
    /** 单次最多解析的材料数 */
    private static final int MAX_FILES = 12;
    /** 单个文件大小上限（40MB） */
    private static final long MAX_BYTES = 40L * 1024 * 1024;

    @Autowired
    private LvCaseExtractService extractService;
    @Autowired
    private LvAuditService auditService;

    /**
     * 抽取案件字段。
     *
     * <p>两种用法：①multipart 上传新文件；②只传 fileIds（已归档案卷文件）。
     * ai 为可选 JSON 字符串，可临时覆盖大模型配置。</p>
     */
    @PostMapping("")
    public AjaxResult extract(@RequestParam(value = "files", required = false) MultipartFile[] files,
                              @RequestParam(value = "fileIds", required = false) String fileIds,
                              @RequestParam(value = "ai", required = false) String ai)
    {
        List<Material> materials = new ArrayList<>();
        if (files != null)
        {
            if (files.length > MAX_FILES)
            {
                return AjaxResult.error("一次最多 " + MAX_FILES + " 份材料");
            }
            for (MultipartFile f : files)
            {
                if (f == null || f.isEmpty())
                {
                    continue;
                }
                if (f.getSize() > MAX_BYTES)
                {
                    return AjaxResult.error("文件过大（上限 40MB）：" + f.getOriginalFilename());
                }
                try
                {
                    materials.add(new Material(f.getOriginalFilename(), f.getBytes()));
                }
                catch (Exception e)
                {
                    return AjaxResult.error("读取上传文件失败：" + e.getMessage());
                }
            }
        }

        List<Long> ids = new ArrayList<>();
        if (fileIds != null && !fileIds.trim().isEmpty())
        {
            for (String part : fileIds.split("[,，\\s]+"))
            {
                try
                {
                    if (!part.isEmpty())
                    {
                        ids.add(Long.valueOf(part));
                    }
                }
                catch (NumberFormatException ignore)
                {
                }
            }
        }

        Map<String, Object> body = null;
        if (ai != null && !ai.trim().isEmpty())
        {
            try
            {
                body = JSON.parseObject(ai);
            }
            catch (Exception ignore)
            {
            }
        }

        Map<String, Object> result = extractService.extract(materials, ids, body);
        if (!Boolean.TRUE.equals(result.get("ok")))
        {
            return AjaxResult.error(String.valueOf(result.get("message")));
        }

        // 上传的新材料先暂存，确认建档时再归档到案件
        if (!materials.isEmpty())
        {
            try
            {
                Map<String, Object> stash = extractService.stash(materials);
                result.put("token", stash.get("token"));
                result.put("stashCount", stash.get("count"));
                result.put("stashFiles", stash.get("files"));
            }
            catch (Exception e)
            {
                logger.warn("材料暂存失败：{}", e.getMessage());
            }
        }
        return AjaxResult.success(result);
    }

    /** 只针对已归档案卷文件抽取（案卷文件页「AI 提取回填台账」） */
    @PostMapping("/files")
    public AjaxResult extractFiles(@RequestBody Map<String, Object> body)
    {
        List<Long> ids = new ArrayList<>();
        Object raw = body == null ? null : body.get("fileIds");
        if (raw instanceof List)
        {
            for (Object o : (List<?>) raw)
            {
                try
                {
                    ids.add(Long.valueOf(String.valueOf(o)));
                }
                catch (NumberFormatException ignore)
                {
                }
            }
        }
        if (ids.isEmpty())
        {
            return AjaxResult.error("请先选择要识别的案卷文件");
        }
        Map<String, Object> body2 = new LinkedHashMap<>(body == null ? new LinkedHashMap<>() : body);
        body2.remove("fileIds");
        Map<String, Object> result = extractService.extract(new ArrayList<>(), ids, body2);
        if (!Boolean.TRUE.equals(result.get("ok")))
        {
            return AjaxResult.error(String.valueOf(result.get("message")));
        }
        return AjaxResult.success(result);
    }

    /** 确认写入：新建或回填案件台账，归档材料，写入时间轴 */
    @PostMapping("/apply")
    public AjaxResult apply(@RequestBody Map<String, Object> body)
    {
        if (body == null)
        {
            return AjaxResult.error("缺少提交内容");
        }
        try
        {
            Map<String, Object> out = extractService.apply(body, getUserId(), getUsername());
            Object caseId = out.get("caseId");
            auditService.audit(getUserId(), "case.extract", "case:" + caseId,
                    Boolean.TRUE.equals(out.get("created")) ? "AI 识别建档" : "AI 提取回填台账");
            return AjaxResult.success("已写入案件台账", out);
        }
        catch (Exception e)
        {
            logger.error("写入案件台账失败", e);
            return AjaxResult.error("写入失败：" + e.getMessage());
        }
    }

    /** 读取大模型抽取配置（apiKey 不回显） */
    @GetMapping("/settings")
    public AjaxResult settings()
    {
        return AjaxResult.success(extractService.settings());
    }

    /** 保存大模型抽取配置 */
    @PostMapping("/settings")
    public AjaxResult saveSettings(@RequestBody Map<String, Object> body)
    {
        Map<String, Object> out = extractService.saveSettings(body);
        auditService.audit(getUserId(), "case.extract.settings", "extract", "更新智能提取配置");
        return AjaxResult.success("设置已保存", out);
    }
}
