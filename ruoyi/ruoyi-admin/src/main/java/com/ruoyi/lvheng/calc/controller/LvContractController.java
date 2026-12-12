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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.domain.LvContract;
import com.ruoyi.lvheng.calc.domain.LvReviewResult;
import com.ruoyi.lvheng.calc.mapper.LvContractMapper;
import com.ruoyi.lvheng.calc.mapper.LvReviewResultMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 合同审查接口
 * GET    /lv/contract/list            合同列表（分页，title/type/status 筛选）
 * GET    /lv/contract/{id}            合同详情（含最新审查结果）
 * POST   /lv/contract                 新建合同
 * PUT    /lv/contract                 更新合同（插入新版本，形成版本链）
 * DELETE /lv/contract/{id}            删除合同（级联审查结果）
 * GET    /lv/contract/{id}/versions   版本链
 * POST   /lv/contract/{id}/review     保存审查结果（detail=前端快照）
 * GET    /lv/review/result/{contractId} 最新审查结果
 * GET    /lv/review/history           本人审查历史（分页）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv")
public class LvContractController extends BaseController
{
    @Autowired
    private LvContractMapper contractMapper;

    @Autowired
    private LvReviewResultMapper reviewResultMapper;

    @Autowired
    private LvAuditService auditService;

    /** 合同列表 */
    @GetMapping("/contract/list")
    public TableDataInfo list(@RequestParam(required = false) String title,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) Long caseId)
    {
        startPage();
        Long deptId = getLoginUser().getUser().getDeptId();
        List<LvContract> list = contractMapper.selectContractList(getUserId(), deptId, scope, title, type, status, caseId);
        return getDataTable(list);
    }

    /** 合同详情（含最新审查结果） */
    @GetMapping("/contract/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        LvContract contract = contractMapper.selectContractByIdDept(id, getUserId(), getLoginUser().getUser().getDeptId());
        if (contract == null)
        {
            return AjaxResult.error("合同不存在或无权限");
        }
        contract.setReview(reviewResultMapper.selectLatestByContract(id, getUserId()));
        return AjaxResult.success(contract);
    }

    /** 新建合同 */
    @PostMapping("/contract")
    public AjaxResult add(@RequestBody LvContract contract)
    {
        if (contract.getTitle() == null || contract.getTitle().trim().isEmpty())
        {
            return AjaxResult.error("合同标题不能为空");
        }
        contract.setUserId(getUserId());
        contract.setVersion(1);
        contract.setParentId(null);
        if (contract.getStatus() == null || contract.getStatus().isEmpty())
        {
            contract.setStatus("draft");
        }
        contract.setCreateBy(getUsername());
        contract.setCreateTime(new Date());
        contractMapper.insertContract(contract);
        auditService.audit(getUserId(), "contract.create", "contract:" + contract.getId(), contract.getTitle());
        return AjaxResult.success("新建成功", contract);
    }

    /** 更新合同：插入新版本（version+1，parent_id=原 id），原版本保留 */
    @PutMapping("/contract")
    public AjaxResult edit(@RequestBody LvContract contract)
    {
        if (contract.getId() == null)
        {
            return AjaxResult.error("合同ID不能为空");
        }
        LvContract old = contractMapper.selectContractById(contract.getId(), getUserId());
        if (old == null)
        {
            return AjaxResult.error("合同不存在或无权限");
        }
        int maxVersion = old.getVersion() == null ? 1 : old.getVersion();
        List<LvContract> chain = contractMapper.selectVersionChain(findChainRoot(old.getId()),
                getUserId());
        for (LvContract v : chain)
        {
            if (v.getVersion() != null && v.getVersion() > maxVersion)
            {
                maxVersion = v.getVersion();
            }
        }
        LvContract next = new LvContract();
        next.setUserId(getUserId());
        next.setTitle(contract.getTitle() != null ? contract.getTitle() : old.getTitle());
        next.setContractType(contract.getContractType() != null ? contract.getContractType()
                : old.getContractType());
        next.setStance(contract.getStance() != null ? contract.getStance() : old.getStance());
        next.setContent(contract.getContent() != null ? contract.getContent() : old.getContent());
        next.setStatus(contract.getStatus() != null ? contract.getStatus() : old.getStatus());
        next.setRemark(contract.getRemark() != null ? contract.getRemark() : old.getRemark());
        next.setVersion(maxVersion + 1);
        next.setParentId(old.getId());
        next.setCreateBy(getUsername());
        next.setCreateTime(new Date());
        next.setUpdateBy(getUsername());
        next.setUpdateTime(new Date());
        contractMapper.insertContract(next);
        auditService.audit(getUserId(), "contract.edit", "contract:" + next.getId(), next.getTitle() + " (v" + next.getVersion() + ")");
        return AjaxResult.success("已保存为新版本", next);
    }

    /** 删除合同（级联删除审查结果） */
    @DeleteMapping("/contract/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        LvContract contract = contractMapper.selectContractById(id, getUserId());
        if (contract == null)
        {
            return AjaxResult.error("合同不存在或无权限");
        }
        reviewResultMapper.deleteByContractId(id);
        contractMapper.deleteContract(id, getUserId());
        auditService.audit(getUserId(), "contract.delete", "contract:" + id, contract.getTitle());
        return AjaxResult.success("删除成功");
    }

    /** 版本链（从链头到最新，含正文，供版本对比） */
    @GetMapping("/contract/{id}/versions")
    public AjaxResult versions(@PathVariable Long id)
    {
        LvContract contract = contractMapper.selectContractById(id, getUserId());
        if (contract == null)
        {
            return AjaxResult.error("合同不存在或无权限");
        }
        Long rootId = findChainRoot(id);
        return AjaxResult.success(contractMapper.selectVersionChain(rootId, getUserId()));
    }

    /** 保存审查结果：前端已算好评分与快照，后端只落库 */
    @PostMapping("/contract/{id}/review")
    public AjaxResult review(@PathVariable Long id, @RequestBody Map<String, Object> body)
    {
        LvContract contract = contractMapper.selectContractById(id, getUserId());
        if (contract == null)
        {
            return AjaxResult.error("合同不存在或无权限");
        }
        LvReviewResult result = new LvReviewResult();
        result.setContractId(id);
        Long caseId = LvJson.toLong(body.get("caseId"));
        result.setCaseId(caseId != null ? caseId : contract.getCaseId());
        result.setUserId(getUserId());
        result.setScore(LvJson.toInt(body.get("score")));
        result.setLevel(LvJson.str(body.get("level")));
        result.setTotalClauses(LvJson.toInt(body.get("totalClauses")));
        result.setHitCount(LvJson.toInt(body.get("hitCount")));
        result.setHighCount(LvJson.toInt(body.get("highCount")));
        result.setMidCount(LvJson.toInt(body.get("midCount")));
        result.setLowCount(LvJson.toInt(body.get("lowCount")));
        result.setMissingCount(LvJson.toInt(body.get("missingCount")));
        String contractType = LvJson.str(body.get("contractType"));
        result.setContractType(contractType != null ? contractType : contract.getContractType());
        String stance = LvJson.str(body.get("stance"));
        result.setStance(stance != null ? stance : contract.getStance());
        Object snapshot = body.get("result");
        result.setDetail(snapshot != null ? LvJson.toJson(snapshot) : LvJson.toJson(body));
        result.setCreateBy(getUsername());
        result.setCreateTime(new Date());
        reviewResultMapper.insertReviewResult(result);
        return AjaxResult.success("审查结果已保存", result);
    }

    /** 某合同最新审查结果 */
    @GetMapping("/review/result/{contractId}")
    public AjaxResult latestResult(@PathVariable Long contractId)
    {
        return AjaxResult.success(reviewResultMapper.selectLatestByContract(contractId, getUserId()));
    }

    /** 本人审查历史（分页） */
    @GetMapping("/review/history")
    public TableDataInfo history(@RequestParam(required = false) String level,
            @RequestParam(required = false) Long contractId)
    {
        startPage();
        List<LvReviewResult> list = reviewResultMapper.selectReviewHistory(getUserId(), level, contractId);
        return getDataTable(list);
    }

    /**
     * 沿 parent_id 向上爬取版本链链头（根），异常数据时以当前节点兜底
     */
    private Long findChainRoot(Long id)
    {
        Long current = id;
        for (int depth = 0; depth < 200; depth++)
        {
            LvContract info = contractMapper.selectVersionInfo(current, getUserId());
            if (info == null || info.getParentId() == null || info.getParentId() == 0L)
            {
                return current;
            }
            current = info.getParentId();
        }
        return current;
    }
}
