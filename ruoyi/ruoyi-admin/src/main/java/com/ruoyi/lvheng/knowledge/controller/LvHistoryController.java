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
import com.ruoyi.lvheng.knowledge.domain.LvHistory;
import com.ruoyi.lvheng.knowledge.mapper.LvHistoryMapper;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 工作记录（历史）接口
 * GET    /lv/history/list          记录列表（分页，module 筛选 + q 搜索）
 * GET    /lv/history/{id}          详情（含 input 快照，便于还原）
 * POST   /lv/history               保存记录
 * DELETE /lv/history/{id}          删除记录
 * DELETE /lv/history/clear?module= 清空某模块/全部
 * POST   /lv/history/import        批量导入（JSON 数组）
 * GET    /lv/history/export        导出本人记录
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/history")
public class LvHistoryController extends BaseController
{
    @Autowired
    private LvHistoryMapper historyMapper;

    /** 记录列表 */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String module,
            @RequestParam(required = false) String q)
    {
        startPage();
        List<LvHistory> list = historyMapper.selectHistoryList(getUserId(), module, q);
        return getDataTable(list);
    }

    /** 记录详情（附加解析后的 input 快照） */
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        LvHistory history = historyMapper.selectHistoryById(id, getUserId());
        if (history == null)
        {
            return AjaxResult.error("记录不存在或无权限");
        }
        AjaxResult success = AjaxResult.success(history);
        if (history.getInput() != null && !history.getInput().isEmpty())
        {
            success.put("inputSnapshot", LvJson.parse(history.getInput()));
        }
        return success;
    }

    /** 保存记录 */
    @PostMapping
    public AjaxResult add(@RequestBody LvHistory history)
    {
        if (history.getTitle() == null || history.getTitle().trim().isEmpty())
        {
            return AjaxResult.error("记录标题不能为空");
        }
        history.setUserId(getUserId());
        if (history.getModule() == null || history.getModule().isEmpty())
        {
            history.setModule("misc");
        }
        history.setCreateBy(getUsername());
        history.setCreateTime(new Date());
        historyMapper.insertHistory(history);
        return AjaxResult.success("保存成功", history);
    }

    /** 删除记录 */
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        historyMapper.deleteHistory(id, getUserId());
        return AjaxResult.success("删除成功");
    }

    /** 清空：传 module 清该模块，不传清空本人全部 */
    @DeleteMapping("/clear")
    public AjaxResult clear(@RequestParam(required = false) String module)
    {
        int rows = historyMapper.deleteHistoryByModule(getUserId(), module);
        return AjaxResult.success("已清空 " + rows + " 条记录");
    }

    /** 批量导入（JSON 数组） */
    @PostMapping("/import")
    public AjaxResult importHistory(@RequestBody List<LvHistory> list)
    {
        if (list == null || list.isEmpty())
        {
            return AjaxResult.error("导入数据为空");
        }
        int count = 0;
        for (LvHistory history : list)
        {
            if (history.getTitle() == null || history.getTitle().trim().isEmpty())
            {
                continue;
            }
            history.setId(null);
            history.setUserId(getUserId());
            if (history.getModule() == null || history.getModule().isEmpty())
            {
                history.setModule("misc");
            }
            history.setCreateBy(getUsername());
            if (history.getCreateTime() == null)
            {
                history.setCreateTime(new Date());
            }
            count += historyMapper.insertHistory(history);
        }
        return AjaxResult.success("成功导入 " + count + " 条记录");
    }

    /** 导出本人全部记录（JSON 数组，可直接回灌 /lv/history/import） */
    @GetMapping("/export")
    public AjaxResult export()
    {
        List<LvHistory> list = historyMapper.selectHistoryForExport(getUserId());
        return AjaxResult.success(list);
    }
}
