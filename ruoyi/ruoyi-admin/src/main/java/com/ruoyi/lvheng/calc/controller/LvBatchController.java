package com.ruoyi.lvheng.calc.controller;

import java.util.Date;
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
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.calc.domain.LvBatchJob;
import com.ruoyi.lvheng.calc.mapper.LvBatchJobMapper;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 批量审查任务接口
 * POST   /lv/batch       提交批量任务（items/files 数组以 JSON 快照存 result 列，状态 pending）
 * GET    /lv/batch/{id}  查询进度（total/done/fail + progress + 结果快照）
 * DELETE /lv/batch/{id}  删除（取消）任务
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/batch")
public class LvBatchController extends BaseController
{
    @Autowired
    private LvBatchJobMapper batchJobMapper;

    /** 提交批量任务 */
    @PostMapping
    public AjaxResult submit(@RequestBody Map<String, Object> body)
    {
        Object items = body.get("items");
        if (items == null)
        {
            items = body.get("files");
        }
        if (items == null)
        {
            return AjaxResult.error("批量任务内容不能为空");
        }
        int total = 0;
        if (items instanceof List)
        {
            total = ((List<?>) items).size();
        }
        LvBatchJob job = new LvBatchJob();
        job.setUserId(getUserId());
        String title = LvJson.str(body.get("title"));
        job.setTitle(title != null ? title : "批量审查");
        job.setTotal(total);
        job.setDone(0);
        job.setFail(0);
        job.setStatus("pending");
        job.setResult(LvJson.toJson(items));
        job.setCreateBy(getUsername());
        job.setCreateTime(new Date());
        job.setUpdateTime(new Date());
        batchJobMapper.insertBatchJob(job);
        job.setProgress(0);
        return AjaxResult.success("任务已提交", job);
    }

    /** 更新进度 / 写回结果（前端逐份处理时回调） */
    @PutMapping("/{id}")
    public AjaxResult update(@PathVariable Long id, @RequestBody Map<String, Object> body)
    {
        LvBatchJob job = batchJobMapper.selectBatchJobById(id, getUserId());
        if (job == null)
        {
            return AjaxResult.error("任务不存在或无权限");
        }
        Integer done = LvJson.integer(body.get("done"));
        Integer fail = LvJson.integer(body.get("fail"));
        String status = LvJson.str(body.get("status"));
        Object result = body.get("result");
        if (done != null) job.setDone(done);
        if (fail != null) job.setFail(fail);
        // 已结束的任务不接受「倒回进行中」的迟到请求
        if (status != null)
        {
            boolean finished = "done".equals(job.getStatus()) || "fail".equals(job.getStatus());
            if (!(finished && "running".equals(status)))
            {
                job.setStatus(status);
            }
        }
        if (result != null) job.setResult(LvJson.toJson(result));
        job.setUpdateTime(new Date());
        batchJobMapper.updateBatchJob(job);
        job.setProgress(calcProgress(job));
        return AjaxResult.success("已更新", job);
    }

    /** 我最近的批量任务（用于历史留档） */
    @GetMapping("/list")
    public AjaxResult list(Integer limit)
    {
        int n = (limit == null || limit <= 0 || limit > 50) ? 10 : limit;
        List<LvBatchJob> jobs = batchJobMapper.selectBatchJobsByUser(getUserId(), n);
        for (LvBatchJob job : jobs)
        {
            job.setProgress(calcProgress(job));
            job.setResult(null);
        }
        return AjaxResult.success(jobs);
    }

    /** 查询进度 */
    @GetMapping("/{id}")
    public AjaxResult progress(@PathVariable Long id)
    {
        LvBatchJob job = batchJobMapper.selectBatchJobById(id, getUserId());
        if (job == null)
        {
            return AjaxResult.error("任务不存在或无权限");
        }
        job.setProgress(calcProgress(job));
        return AjaxResult.success(job);
    }

    /** 删除（取消）任务 */
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        batchJobMapper.deleteBatchJob(id, getUserId());
        return AjaxResult.success("已删除");
    }

    /** 进度百分比：total 为 0 时返回 0，已完成（done+fail）比例四舍五入 */
    private int calcProgress(LvBatchJob job)
    {
        int total = job.getTotal() == null ? 0 : job.getTotal();
        if (total <= 0)
        {
            return 0;
        }
        int done = job.getDone() == null ? 0 : job.getDone();
        int fail = job.getFail() == null ? 0 : job.getFail();
        int percent = (int) Math.round((done + fail) * 100.0 / total);
        return Math.min(percent, 100);
    }
}
