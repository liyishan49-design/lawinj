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
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.cases.service.LvEvidenceService;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 证据链接口（案件中心）
 *
 * GET    /lv/evidence/list       证据列表（分页，按 seq 排序）
 * GET    /lv/evidence/gaps       证据缺口诊断
 * GET    /lv/evidence/catalog    规范证据目录（文本 + 结构化）
 * GET    /lv/evidence/{id}       证据详情
 * POST   /lv/evidence            新增证据
 * PUT    /lv/evidence            修改证据
 * DELETE /lv/evidence/{ids}      逻辑删除（可批量）
 * POST   /lv/evidence/reorder    按传入顺序重排 seq
 * POST   /lv/evidence/{id}/verify 标记/取消已核实
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/evidence")
public class LvEvidenceController extends BaseController
{
    @Autowired
    private LvEvidenceMapper evidenceMapper;

    @Autowired
    private LvEvidenceService evidenceService;

    @Autowired
    private LvAuditService auditService;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam Long caseId,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer verified)
    {
        startPage();
        List<Map<String, Object>> rows = evidenceMapper.selectEvidence(caseId, side, keyword, verified);
        return getDataTable(rows);
    }


    @GetMapping("/gaps")
    public AjaxResult gaps(@RequestParam Long caseId)
    {
        Map<String, Object> result = evidenceService.gaps(caseId);
        if (result.containsKey("error"))
        {
            return AjaxResult.error(String.valueOf(result.get("error")));
        }
        // 统计并入 gaps：前端一次拿到「评分 + 明细汇总」，少一次往返
        Map<String, Object> stats = evidenceService.stats(caseId);
        if (stats != null)
        {
            stats.forEach((k, v) -> result.putIfAbsent(k, v));
        }
        return AjaxResult.success(result);
    }

    @GetMapping("/catalog")
    public AjaxResult catalog(@RequestParam Long caseId, @RequestParam(required = false) String side)
    {
        Map<String, Object> result = evidenceService.catalog(caseId, side);
        if (result.containsKey("error"))
        {
            return AjaxResult.error(String.valueOf(result.get("error")));
        }
        return AjaxResult.success(result);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        Map<String, Object> row = evidenceMapper.selectEvidenceById(id);
        if (row == null)
        {
            return AjaxResult.error("证据不存在或已删除");
        }
        return AjaxResult.success(row);
    }

    @PostMapping
    public AjaxResult add(@RequestBody Map<String, Object> body)
    {
        Object caseId = body.get("caseId");
        if (caseId == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (name.isEmpty())
        {
            return AjaxResult.error("证据名称不能为空");
        }
        Long cid = Long.valueOf(String.valueOf(caseId));
        if (body.get("seq") == null)
        {
            Integer max = evidenceMapper.selectMaxSeq(cid);
            body.put("seq", (max == null ? 0 : max) + 1);
        }
        if (body.get("side") == null)
        {
            body.put("side", "our");
        }
        body.put("createBy", getUsername());
        evidenceMapper.insertEvidence(body);
        Object id = body.get("id");
        auditService.audit(getUserId(), "evidence.create", "evidence:" + id, name);
        return AjaxResult.success("新增成功", body);
    }

    @PutMapping
    public AjaxResult edit(@RequestBody Map<String, Object> body)
    {
        Object id = body.get("id");
        if (id == null)
        {
            return AjaxResult.error("缺少证据 id");
        }
        Map<String, Object> old = evidenceMapper.selectEvidenceById(Long.valueOf(String.valueOf(id)));
        if (old == null)
        {
            return AjaxResult.error("证据不存在或已删除");
        }
        evidenceMapper.updateEvidence(body);
        auditService.audit(getUserId(), "evidence.edit", "evidence:" + id, String.valueOf(body.get("name")));
        return AjaxResult.success("修改成功", evidenceMapper.selectEvidenceById(Long.valueOf(String.valueOf(id))));
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        if (ids == null || ids.length == 0)
        {
            return AjaxResult.error("请选择要删除的证据");
        }
        List<Long> list = new ArrayList<>();
        for (Long id : ids)
        {
            list.add(id);
        }
        int rows = evidenceMapper.deleteEvidence(list);
        auditService.audit(getUserId(), "evidence.delete", "evidence:" + list, "删除 " + rows + " 条");
        return AjaxResult.success("已删除 " + rows + " 条");
    }

    @PostMapping("/reorder")
    public AjaxResult reorder(@RequestBody Map<String, Object> body)
    {
        Object ids = body.get("ids");
        if (!(ids instanceof List))
        {
            return AjaxResult.error("缺少排序数组 ids");
        }
        int seq = 0;
        for (Object item : (List<?>) ids)
        {
            seq++;
            evidenceMapper.updateSeq(Long.valueOf(String.valueOf(item)), seq);
        }
        auditService.audit(getUserId(), "evidence.reorder", "case:" + body.get("caseId"), "重排 " + seq + " 条");
        return AjaxResult.success("已按新顺序保存");
    }

    @PostMapping("/{id}/verify")
    public AjaxResult verify(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body)
    {
        Map<String, Object> old = evidenceMapper.selectEvidenceById(id);
        if (old == null)
        {
            return AjaxResult.error("证据不存在或已删除");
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
        evidenceMapper.updateVerified(id, target);
        auditService.audit(getUserId(), "evidence.verify", "evidence:" + id, target == 1 ? "核实" : "取消核实");
        return AjaxResult.success(target == 1 ? "已标记核实" : "已取消核实", Map.of("id", id, "verified", target));
    }
}
