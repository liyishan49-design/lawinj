package com.ruoyi.lvheng.cases.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import com.ruoyi.lvheng.cases.mapper.LvTimelineMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 案卷时间轴接口（案件中心）
 *
 * GET    /lv/timeline/list      事件列表（按日期升序，可筛类型/关键词）
 * POST   /lv/timeline           新增事件（可挂证据 evidenceId）
 * PUT    /lv/timeline           修改事件
 * DELETE /lv/timeline/{ids}     删除（可批量）
 * POST   /lv/timeline/{id}/verify 标记事件已核实
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/timeline")
public class LvTimelineController extends BaseController
{
    @Autowired
    private LvTimelineMapper timelineMapper;

    @Autowired
    private LvAuditService auditService;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam Long caseId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keyword)
    {
        startPage();
        List<Map<String, Object>> rows = timelineMapper.selectByCase(caseId, kind, keyword);
        return getDataTable(rows);
    }

    @PostMapping
    public AjaxResult add(@RequestBody Map<String, Object> body)
    {
        if (body.get("caseId") == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        String title = body.get("title") == null ? "" : String.valueOf(body.get("title")).trim();
        if (title.isEmpty())
        {
            return AjaxResult.error("事件标题不能为空");
        }
        body.put("createBy", getUsername());
        timelineMapper.insertTimeline(body);
        auditService.audit(getUserId(), "timeline.create", "timeline:" + body.get("id"), title);
        return AjaxResult.success("新增成功", body);
    }

    @PutMapping
    public AjaxResult edit(@RequestBody Map<String, Object> body)
    {
        Object id = body.get("id");
        if (id == null)
        {
            return AjaxResult.error("缺少事件 id");
        }
        Map<String, Object> old = timelineMapper.selectById(Long.valueOf(String.valueOf(id)));
        if (old == null)
        {
            return AjaxResult.error("事件不存在");
        }
        timelineMapper.updateTimeline(body);
        auditService.audit(getUserId(), "timeline.edit", "timeline:" + id, String.valueOf(body.get("title")));
        return AjaxResult.success("修改成功", timelineMapper.selectById(Long.valueOf(String.valueOf(id))));
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        if (ids == null || ids.length == 0)
        {
            return AjaxResult.error("请选择要删除的事件");
        }
        List<Long> list = new ArrayList<>();
        for (Long id : ids)
        {
            list.add(id);
        }
        int rows = timelineMapper.deleteTimeline(list);
        auditService.audit(getUserId(), "timeline.delete", "timeline:" + list, "删除 " + rows + " 条");
        return AjaxResult.success("已删除 " + rows + " 条");
    }

    @PostMapping("/{id}/verify")
    public AjaxResult verify(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body)
    {
        Map<String, Object> old = timelineMapper.selectById(id);
        if (old == null)
        {
            return AjaxResult.error("事件不存在");
        }
        int target;
        if (body != null && body.get("verified") != null)
        {
            target = "1".equals(String.valueOf(body.get("verified"))) ? 1 : 0;
        }
        else
        {
            target = "1".equals(String.valueOf(old.get("verified"))) ? 0 : 1;
        }
        timelineMapper.updateVerified(id, target);
        auditService.audit(getUserId(), "timeline.verify", "timeline:" + id, target == 1 ? "核实" : "取消核实");
        return AjaxResult.success(target == 1 ? "已标记核实" : "已取消核实", Map.of("id", id, "verified", target));
    }
}
