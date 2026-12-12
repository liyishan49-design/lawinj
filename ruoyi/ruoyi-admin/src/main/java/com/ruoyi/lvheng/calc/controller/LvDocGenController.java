package com.ruoyi.lvheng.calc.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.mapper.LvDocGenMapper;
import com.ruoyi.lvheng.calc.service.LvDocGenService;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 文书与台账 → 文书生成接口
 *
 * GET    /lv/docgen/templates          模板清单（内置 + 自建）
 * POST   /lv/docgen/generate           按模板 + 案件事实生成（默认保存草稿）
 * GET    /lv/docgen/list               文书列表（可按案件/标题过滤）
 * GET    /lv/docgen/{id}               文书详情（含正文，供编辑器打开）
 * POST   /lv/docgen/{id}/render        用最新案件事实重渲染占位符
 * GET    /lv/docgen/{id}/download      导出 .docx
 * POST   /lv/docgen/evidence-catalog   读取本案证据链，一键生成规范证据目录
 * DELETE /lv/docgen/{ids}              删除
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/docgen")
public class LvDocGenController extends BaseController
{
    @Autowired
    private LvDocGenService docGenService;

    @Autowired
    private LvDocGenMapper docGenMapper;

    @Autowired
    private LvAuditService auditService;

    @GetMapping("/templates")
    public AjaxResult templates(@RequestParam(required = false) String category)
    {
        List<Map<String, Object>> all = docGenService.templates(getUserId());
        if (category != null && !category.isBlank())
        {
            List<Map<String, Object>> filtered = new ArrayList<>();
            for (Map<String, Object> row : all)
            {
                if (category.equals(row.get("category")) || category.equals(row.get("caseType")))
                {
                    filtered.add(row);
                }
            }
            all = filtered;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", all);
        data.put("categories", LvDocGenService.categories());
        return AjaxResult.success(data);
    }

    @PostMapping("/generate")
    public AjaxResult generate(@RequestBody Map<String, Object> body)
    {
        Map<String, Object> result = docGenService.generate(body, getUserId(), getUsername());
        if (result.containsKey("error"))
        {
            return AjaxResult.error(String.valueOf(result.get("error")));
        }
        if (Boolean.TRUE.equals(result.get("saved")))
        {
            auditService.audit(getUserId(), "doc.generate", "doc:" + result.get("id"), String.valueOf(result.get("title")));
        }
        return AjaxResult.success("已生成文书", result);
    }

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) Long caseId, @RequestParam(required = false) String keyword)
    {
        startPage();
        List<Map<String, Object>> rows = docGenMapper.selectDocs(caseId, keyword);
        return getDataTable(rows);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        Map<String, Object> doc = docGenMapper.selectDocById(id);
        if (doc == null)
        {
            return AjaxResult.error("文书不存在或已删除");
        }
        return AjaxResult.success(doc);
    }

    @PostMapping("/{id}/render")
    public AjaxResult render(@PathVariable Long id,
            @RequestParam(required = false, defaultValue = "false") boolean force)
    {
        Map<String, Object> result = docGenService.render(id, force, getUserId(), getUsername());
        if (result.containsKey("error"))
        {
            return AjaxResult.error(String.valueOf(result.get("error")));
        }
        return AjaxResult.success("已用最新案件事实刷新", result);
    }

    @GetMapping("/{id}/download")
    public void download(@PathVariable Long id, HttpServletResponse response)
    {
        Map<String, Object> doc = docGenMapper.selectDocById(id);
        if (doc == null)
        {
            response.setStatus(404);
            return;
        }
        try
        {
            String title = String.valueOf(doc.get("title"));
            byte[] bytes = docGenService.toDocx(title, String.valueOf(doc.get("content")));
            String fileName = URLEncoder.encode(title.replaceAll("[\\\\/:*?\"<>|]", "_") + ".docx", StandardCharsets.UTF_8)
                    .replace("+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();
        }
        catch (Exception e)
        {
            response.setStatus(500);
        }
    }

    @PostMapping("/evidence-catalog")
    public AjaxResult evidenceCatalog(@RequestBody Map<String, Object> body)
    {
        Long caseId = body.get("caseId") == null ? null : Long.valueOf(String.valueOf(body.get("caseId")));
        if (caseId == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        String side = body.get("side") == null ? null : String.valueOf(body.get("side"));
        String title = body.get("title") == null ? null : String.valueOf(body.get("title"));
        Map<String, Object> result = docGenService.evidenceCatalog(caseId, side, title, getUserId(), getUsername());
        if (result.containsKey("error"))
        {
            return AjaxResult.error(String.valueOf(result.get("error")));
        }
        auditService.audit(getUserId(), "doc.evidenceCatalog", "case:" + caseId, String.valueOf(result.get("title")));
        return AjaxResult.success("已生成证据目录", result);
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        List<Long> list = new ArrayList<>();
        for (Long id : ids)
        {
            list.add(id);
        }
        int rows = docGenMapper.deleteDocs(list);
        auditService.audit(getUserId(), "doc.delete", "doc:" + list, "删除 " + rows + " 篇");
        return AjaxResult.success("已删除 " + rows + " 篇");
    }
}
