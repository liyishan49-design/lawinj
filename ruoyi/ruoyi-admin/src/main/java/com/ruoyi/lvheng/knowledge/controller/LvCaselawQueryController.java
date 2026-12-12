package com.ruoyi.lvheng.knowledge.controller;

import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.knowledge.domain.LvCaselawQuery;
import com.ruoyi.lvheng.knowledge.mapper.LvCaselawQueryMapper;

/**
 * 类案检索计划接口
 * POST /lv/caselaw-query        保存检索计划（facets/result 为 JSON 快照）
 * GET  /lv/caselaw-query/list   检索历史（分页，caseType/keywords 筛选）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/caselaw-query")
public class LvCaselawQueryController extends BaseController
{
    @Autowired
    private LvCaselawQueryMapper queryMapper;

    /** 保存类案检索计划 */
    @PostMapping
    public AjaxResult save(@RequestBody LvCaselawQuery query)
    {
        if (query.getKeywords() == null || query.getKeywords().trim().isEmpty())
        {
            return AjaxResult.error("检索关键词不能为空");
        }
        query.setUserId(getUserId());
        query.setCreateBy(getUsername());
        query.setCreateTime(new Date());
        queryMapper.insertQuery(query);
        return AjaxResult.success("保存成功", query);
    }

    /** 检索历史（分页） */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String caseType,
            @RequestParam(required = false) String keywords)
    {
        startPage();
        List<LvCaselawQuery> list = queryMapper.selectQueryList(getUserId(), caseType, keywords);
        return getDataTable(list);
    }
}
