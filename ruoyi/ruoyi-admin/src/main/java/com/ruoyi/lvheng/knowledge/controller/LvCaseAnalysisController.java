package com.ruoyi.lvheng.knowledge.controller;

import java.util.Date;
import java.util.List;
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
import com.ruoyi.lvheng.knowledge.domain.LvCaseAnalysis;
import com.ruoyi.lvheng.knowledge.mapper.LvCaseAnalysisMapper;

/**
 * 案件分析记录接口
 * GET    /lv/case-analysis/list   分析历史（分页，caseType/title 筛选）
 * POST   /lv/case-analysis        保存分析结果（result 为 JSON 快照）
 * GET    /lv/case-analysis/{id}   详情
 * DELETE /lv/case-analysis/{id}   删除
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/case-analysis")
public class LvCaseAnalysisController extends BaseController
{
    @Autowired
    private LvCaseAnalysisMapper analysisMapper;

    /** 分析历史（分页） */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String caseType,
            @RequestParam(required = false) String title)
    {
        startPage();
        List<LvCaseAnalysis> list = analysisMapper.selectAnalysisList(getUserId(), caseType, title);
        return getDataTable(list);
    }

    /** 保存分析结果 */
    @PostMapping
    public AjaxResult add(@RequestBody LvCaseAnalysis analysis)
    {
        if (analysis.getTitle() == null || analysis.getTitle().trim().isEmpty())
        {
            return AjaxResult.error("分析标题不能为空");
        }
        analysis.setUserId(getUserId());
        analysis.setCreateBy(getUsername());
        analysis.setCreateTime(new Date());
        analysisMapper.insertAnalysis(analysis);
        return AjaxResult.success("保存成功", analysis);
    }

    /** 分析详情 */
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        LvCaseAnalysis analysis = analysisMapper.selectAnalysisById(id, getUserId());
        if (analysis == null)
        {
            return AjaxResult.error("分析记录不存在或无权限");
        }
        return AjaxResult.success(analysis);
    }

    /** 删除分析记录 */
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        analysisMapper.deleteAnalysis(id, getUserId());
        return AjaxResult.success("删除成功");
    }
}
