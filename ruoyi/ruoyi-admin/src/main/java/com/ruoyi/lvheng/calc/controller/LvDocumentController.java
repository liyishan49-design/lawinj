package com.ruoyi.lvheng.calc.controller;

import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.domain.LvDocument;
import com.ruoyi.lvheng.calc.domain.LvTemplate;
import com.ruoyi.lvheng.calc.mapper.LvDocumentMapper;
import com.ruoyi.lvheng.calc.mapper.LvTemplateMapper;

/**
 * 文书模板与文书草稿接口
 * GET    /lv/template/list      模板列表（builtin + 本人，category 筛选）
 * GET    /lv/template/{id}      模板详情
 * POST   /lv/template           新建用户模板
 * PUT    /lv/template           更新模板（内置模板禁止修改）
 * DELETE /lv/template/{id}      删除模板（内置模板禁止删除）
 * GET    /lv/document/list      文书列表（分页，title/status 筛选）
 * GET    /lv/document/{id}      文书详情
 * POST   /lv/document           新建文书
 * PUT    /lv/document           更新文书
 * DELETE /lv/document/{id}      删除文书
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv")
public class LvDocumentController extends BaseController
{
    @Autowired
    private LvTemplateMapper templateMapper;

    @Autowired
    private LvDocumentMapper documentMapper;

    /** 模板列表 */
    @GetMapping("/template/list")
    public TableDataInfo templateList(@RequestParam(required = false) String category,
            @RequestParam(required = false) String name)
    {
        startPage();
        List<LvTemplate> list = templateMapper.selectTemplateList(getUserId(), category, name);
        return getDataTable(list);
    }

    /** 模板详情（内置模板全所可读，用户模板仅本人可读） */
    @GetMapping("/template/{id}")
    public AjaxResult templateDetail(@PathVariable Long id)
    {
        LvTemplate template = templateMapper.selectTemplateById(id);
        if (template == null)
        {
            return AjaxResult.error("模板不存在");
        }
        if (template.getBuiltin() == null || template.getBuiltin() != 1)
        {
            if (template.getUserId() == null || !template.getUserId().equals(getUserId()))
            {
                return AjaxResult.error("模板不存在或无权限");
            }
        }
        return AjaxResult.success(template);
    }

    /** 新建用户模板 */
    @PostMapping("/template")
    public AjaxResult templateAdd(@RequestBody LvTemplate template)
    {
        if (template.getName() == null || template.getName().trim().isEmpty())
        {
            return AjaxResult.error("模板名称不能为空");
        }
        template.setBuiltin(0);
        template.setUserId(getUserId());
        template.setCreateBy(getUsername());
        template.setCreateTime(new Date());
        templateMapper.insertTemplate(template);
        return AjaxResult.success("新建成功", template);
    }

    /** 更新模板（内置模板与他人模板禁止修改） */
    @PutMapping("/template")
    public AjaxResult templateEdit(@RequestBody LvTemplate template)
    {
        if (template.getId() == null)
        {
            return AjaxResult.error("模板ID不能为空");
        }
        LvTemplate old = templateMapper.selectTemplateById(template.getId());
        AjaxResult denied = checkTemplateWritable(old);
        if (denied != null)
        {
            return denied;
        }
        template.setUpdateBy(getUsername());
        template.setUpdateTime(new Date());
        templateMapper.updateTemplate(template);
        return AjaxResult.success("修改成功");
    }

    /** 删除模板（内置模板禁止删除） */
    @DeleteMapping("/template/{id}")
    public AjaxResult templateRemove(@PathVariable Long id)
    {
        LvTemplate old = templateMapper.selectTemplateById(id);
        AjaxResult denied = checkTemplateWritable(old);
        if (denied != null)
        {
            return denied;
        }
        templateMapper.deleteTemplate(id);
        return AjaxResult.success("删除成功");
    }

    /** 文书列表 */
    @GetMapping("/document/list")
    public TableDataInfo documentList(@RequestParam(required = false) String title,
            @RequestParam(required = false) String status)
    {
        startPage();
        List<LvDocument> list = documentMapper.selectDocumentList(getUserId(), title, status);
        return getDataTable(list);
    }

    /** 文书详情 */
    @GetMapping("/document/{id}")
    public AjaxResult documentDetail(@PathVariable Long id)
    {
        LvDocument document = documentMapper.selectDocumentById(id, getUserId());
        if (document == null)
        {
            return AjaxResult.error("文书不存在或无权限");
        }
        return AjaxResult.success(document);
    }

    /** 新建文书（template_id 可空） */
    @PostMapping("/document")
    public AjaxResult documentAdd(@RequestBody LvDocument document)
    {
        if (document.getTitle() == null || document.getTitle().trim().isEmpty())
        {
            return AjaxResult.error("文书标题不能为空");
        }
        document.setUserId(getUserId());
        if (document.getStatus() == null || document.getStatus().isEmpty())
        {
            document.setStatus("draft");
        }
        document.setCreateBy(getUsername());
        document.setCreateTime(new Date());
        documentMapper.insertDocument(document);
        return AjaxResult.success("新建成功", document);
    }

    /** 更新文书 */
    @PutMapping("/document")
    public AjaxResult documentEdit(@RequestBody LvDocument document)
    {
        if (document.getId() == null)
        {
            return AjaxResult.error("文书ID不能为空");
        }
        LvDocument old = documentMapper.selectDocumentById(document.getId(), getUserId());
        if (old == null)
        {
            return AjaxResult.error("文书不存在或无权限");
        }
        document.setUserId(getUserId());
        document.setUpdateBy(getUsername());
        document.setUpdateTime(new Date());
        documentMapper.updateDocument(document);
        return AjaxResult.success("修改成功");
    }

    /** 删除文书 */
    @DeleteMapping("/document/{id}")
    public AjaxResult documentRemove(@PathVariable Long id)
    {
        documentMapper.deleteDocument(id, getUserId());
        return AjaxResult.success("删除成功");
    }

    /**
     * 模板写权限校验：不存在 / 内置模板 / 他人模板 一律拒绝
     */
    private AjaxResult checkTemplateWritable(LvTemplate template)
    {
        if (template == null)
        {
            return AjaxResult.error("模板不存在");
        }
        if (template.getBuiltin() != null && template.getBuiltin() == 1)
        {
            return AjaxResult.error("内置模板不允许修改或删除");
        }
        if (template.getUserId() == null || !template.getUserId().equals(getUserId()))
        {
            return AjaxResult.error("无权操作他人模板");
        }
        return null;
    }
}
