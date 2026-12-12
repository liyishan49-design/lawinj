package com.ruoyi.lvheng.knowledge.controller;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.domain.LvContract;
import com.ruoyi.lvheng.knowledge.domain.LvVersionCompare;
import com.ruoyi.lvheng.calc.mapper.LvContractMapper;
import com.ruoyi.lvheng.knowledge.mapper.LvVersionCompareMapper;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 版本对比记录接口
 * POST   /lv/compare       保存对比记录（old_content 缺省时取合同当前正文）
 * GET    /lv/compare/list  对比历史（分页，只含本人、未删除的记录）
 * DELETE /lv/compare/{id}  删除本人的一条留档（软删除，与历史记录同一口径）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/compare")
public class LvCompareController extends BaseController
{
    @Autowired
    private LvVersionCompareMapper compareMapper;

    @Autowired
    private LvContractMapper contractMapper;

    /** 保存对比记录（diff 快照由前端计算后提交，后端原样保存） */
    @PostMapping
    public AjaxResult save(@RequestBody Map<String, Object> body)
    {
        String newContent = LvJson.str(body.get("newContent"));
        if (newContent == null)
        {
            return AjaxResult.error("新版本内容不能为空");
        }
        Long contractId = LvJson.toLong(body.get("contractId"));
        String oldContent = LvJson.str(body.get("oldContent"));
        if (contractId != null && oldContent == null)
        {
            LvContract contract = contractMapper.selectContractById(contractId, getUserId());
            if (contract == null)
            {
                return AjaxResult.error("合同不存在或无权限");
            }
            oldContent = contract.getContent();
        }
        LvVersionCompare compare = new LvVersionCompare();
        compare.setUserId(getUserId());
        compare.setContractId(contractId);
        compare.setOldContent(oldContent);
        compare.setNewContent(newContent);
        Object diff = body.get("diff");
        compare.setDiff(diff != null ? LvJson.toJson(diff) : null);
        compare.setScoreOld(LvJson.toInt(body.get("scoreOld")));
        compare.setScoreNew(LvJson.toInt(body.get("scoreNew")));
        compare.setRemark(LvJson.str(body.get("remark")));
        compare.setCreateBy(getUsername());
        compare.setCreateTime(new Date());
        compareMapper.insertCompare(compare);
        return AjaxResult.success("保存成功", compare);
    }

    /** 对比历史（分页） */
    @GetMapping("/list")
    public TableDataInfo list()
    {
        startPage();
        List<LvVersionCompare> list = compareMapper.selectCompareList(getUserId());
        return getDataTable(list);
    }

    /**
     * 删除一条留档。只删当前登录用户自己的记录：
     * 列表查询已经按 user_id 过滤，这里再按 user_id 更新，避免猜到别人的 id 就能删。
     */
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        int rows = compareMapper.deleteCompare(id, getUserId());
        if (rows <= 0)
        {
            return AjaxResult.error("记录不存在或无权限");
        }
        return AjaxResult.success("删除成功");
    }
}
