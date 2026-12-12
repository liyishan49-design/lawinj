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
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.lvheng.calc.domain.LvReviewRule;
import com.ruoyi.lvheng.calc.mapper.LvReviewRuleMapper;

/**
 * 本所审查规则接口
 * GET    /lv/review/rule/list     本人规则 + 全所共享规则
 * POST   /lv/review/rule          新增规则
 * PUT    /lv/review/rule          更新规则（含 enabled 启停）
 * DELETE /lv/review/rule/{id}     删除规则
 * POST   /lv/review/rule/import   批量导入（JSON 数组）
 * GET    /lv/review/rule/export   导出规则
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/review/rule")
public class LvReviewRuleController extends BaseController
{
    @Autowired
    private LvReviewRuleMapper ruleMapper;

    /** 规则列表（分页）：本人规则 + 全所共享规则（user_id=0） */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String level,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer enabled)
    {
        startPage();
        List<LvReviewRule> list = ruleMapper.selectRuleList(getUserId(), level, keyword, enabled);
        return getDataTable(list);
    }

    /** 新增个人规则 */
    @PostMapping
    public AjaxResult add(@RequestBody LvReviewRule rule)
    {
        if (rule.getKeyword() == null || rule.getKeyword().trim().isEmpty())
        {
            return AjaxResult.error("规则关键词不能为空");
        }
        rule.setUserId(getUserId());
        if (rule.getEnabled() == null)
        {
            rule.setEnabled(1);
        }
        rule.setCreateBy(getUsername());
        rule.setCreateTime(new Date());
        ruleMapper.insertRule(rule);
        return AjaxResult.success("新增成功", rule);
    }

    /** 更新规则（个人规则本人维护，全所共享规则仅管理员维护） */
    @PutMapping
    public AjaxResult edit(@RequestBody LvReviewRule rule)
    {
        if (rule.getId() == null)
        {
            return AjaxResult.error("规则ID不能为空");
        }
        LvReviewRule old = ruleMapper.selectRuleById(rule.getId());
        if (old == null)
        {
            return AjaxResult.error("规则不存在");
        }
        AjaxResult denied = checkRuleWritable(old);
        if (denied != null)
        {
            return denied;
        }
        rule.setUpdateBy(getUsername());
        rule.setUpdateTime(new Date());
        ruleMapper.updateRule(rule);
        return AjaxResult.success("修改成功");
    }

    /** 删除规则 */
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        LvReviewRule old = ruleMapper.selectRuleById(id);
        if (old == null)
        {
            return AjaxResult.error("规则不存在");
        }
        AjaxResult denied = checkRuleWritable(old);
        if (denied != null)
        {
            return denied;
        }
        ruleMapper.deleteRule(id);
        return AjaxResult.success("删除成功");
    }

    /** 批量导入（JSON 数组，全部作为本人规则） */
    @PostMapping("/import")
    public AjaxResult importRules(@RequestBody List<LvReviewRule> rules)
    {
        if (rules == null || rules.isEmpty())
        {
            return AjaxResult.error("导入数据为空");
        }
        int count = 0;
        for (LvReviewRule rule : rules)
        {
            if (rule.getKeyword() == null || rule.getKeyword().trim().isEmpty())
            {
                continue;
            }
            rule.setId(null);
            rule.setUserId(getUserId());
            if (rule.getEnabled() == null)
            {
                rule.setEnabled(1);
            }
            rule.setCreateBy(getUsername());
            rule.setCreateTime(new Date());
            rule.setUpdateBy(null);
            rule.setUpdateTime(null);
            count += ruleMapper.insertRule(rule);
        }
        return AjaxResult.success("成功导入 " + count + " 条规则");
    }

    /** 导出（本人规则 + 全所共享规则） */
    @GetMapping("/export")
    public AjaxResult export()
    {
        List<LvReviewRule> list = ruleMapper.selectRulesForExport(getUserId());
        return AjaxResult.success(list);
    }

    /**
     * 全量同步：用前端提交的列表整体替换「本人的个人规则」（全所共享规则 user_id=0 不动）。
     * 前端每次增删改后调用一次，保证规则跟着账号走、换机器不丢。
     */
    @PostMapping("/sync")
    public AjaxResult sync(@RequestBody List<LvReviewRule> rules)
    {
        int deleted = ruleMapper.deleteRulesByUser(getUserId());
        int count = 0;
        if (rules != null)
        {
            for (LvReviewRule rule : rules)
            {
                if (rule.getKeyword() == null || rule.getKeyword().trim().isEmpty())
                {
                    continue;
                }
                rule.setId(null);
                rule.setUserId(getUserId());
                if (rule.getLevel() == null || rule.getLevel().isEmpty())
                {
                    rule.setLevel("mid");
                }
                rule.setEnabled(rule.getEnabled() == null || rule.getEnabled() != 0 ? 1 : 0);
                rule.setCreateBy(getUsername());
                rule.setCreateTime(new Date());
                rule.setUpdateBy(null);
                rule.setUpdateTime(null);
                count += ruleMapper.insertRule(rule);
            }
        }
        return AjaxResult.success("同步成功：写入 " + count + " 条，覆盖前 " + deleted + " 条");
    }

    /**
     * 规则写权限校验：全所共享规则（user_id=0）仅管理员可改；他人个人规则不可改
     */
    private AjaxResult checkRuleWritable(LvReviewRule rule)
    {
        if (rule.getUserId() != null && rule.getUserId() == 0L)
        {
            return SecurityUtils.isAdmin(getUserId()) ? null : AjaxResult.error("全所共享规则仅管理员可维护");
        }
        if (rule.getUserId() == null || !rule.getUserId().equals(getUserId()))
        {
            return AjaxResult.error("无权操作他人规则");
        }
        return null;
    }
}
