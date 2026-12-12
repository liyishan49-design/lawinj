package com.ruoyi.lvheng.cases.controller;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.constant.UserConstants;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysRole;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.lvheng.cases.domain.LvCase;
import com.ruoyi.lvheng.cases.domain.LvCaseParty;
import com.ruoyi.lvheng.cases.domain.LvDeadline;
import com.ruoyi.lvheng.cases.mapper.LvCaseMapper;
import com.ruoyi.lvheng.cases.mapper.LvCasePartyMapper;
import com.ruoyi.lvheng.cases.mapper.LvDeadlineMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 案件台账与期限接口
 * GET    /lv/case/list             案件列表（分页）
 * GET    /lv/case/lawyers          负责律师下拉（在职用户）
 * GET    /lv/case/{id}             案件详情（含期限、当事人）
 * POST   /lv/case                  新建案件（可带 deadlines[]、parties[]）
 * PUT    /lv/case                  更新案件（parties 全量替换）
 * DELETE /lv/case/{id}             删除案件（级联期限）
 * GET    /lv/case/upcoming?days=30 未来 N 天到期期限
 * GET    /lv/case/conflict?party=  利益冲突检索
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv")
public class LvCaseController extends BaseController
{
    @Autowired
    private LvCaseMapper caseMapper;

    @Autowired
    private LvCasePartyMapper partyMapper;

    @Autowired
    private LvDeadlineMapper deadlineMapper;

    @Autowired
    private LvAuditService auditService;

    /** 案件列表。超级管理员和「全部数据」角色不按承办人收窄。 */
    @GetMapping("/case/list")
    public TableDataInfo list(@RequestParam(required = false) String name,
            @RequestParam(required = false) String caseType,
            @RequestParam(required = false) String caseCategory,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long lawyerId)
    {
        startPage();
        List<LvCase> list = caseMapper.selectCaseList(scopeUserId(), name, caseType, caseCategory, status, clientId,
                lawyerId);
        return getDataTable(list);
    }

    /** 负责律师候选：在职用户，不要求系统用户管理权限 */
    @GetMapping("/case/lawyers")
    public AjaxResult lawyers()
    {
        return AjaxResult.success(caseMapper.selectActiveUsers());
    }

    /** 案件详情（含期限、当事人） */
    @GetMapping("/case/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        LvCase lvCase = caseMapper.selectCaseById(id, scopeUserId());
        if (lvCase == null)
        {
            return AjaxResult.error("案件不存在或无权限");
        }
        lvCase.setDeadlines(deadlineMapper.selectByCaseId(id));
        lvCase.setParties(partyMapper.selectByCaseId(id));
        return AjaxResult.success(lvCase);
    }

    /** 新建案件（连同期限、当事人一起落库） */
    @PostMapping("/case")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult add(@RequestBody LvCase lvCase)
    {
        String error = prepareCase(lvCase, true);
        if (error != null)
        {
            return AjaxResult.error(error);
        }
        lvCase.setUserId(getUserId());
        if (lvCase.getStatus() == null || lvCase.getStatus().isEmpty())
        {
            lvCase.setStatus("刑事".equals(lvCase.getCaseCategory()) ? "侦查" : "立案");
        }
        lvCase.setCreateBy(getUsername());
        lvCase.setCreateTime(new Date());
        caseMapper.insertCase(lvCase);
        persistParties(lvCase.getId(), lvCase.getParties());
        List<LvDeadline> deadlines = lvCase.getDeadlines();
        if (deadlines != null && !deadlines.isEmpty())
        {
            for (LvDeadline deadline : deadlines)
            {
                deadline.setId(null);
                deadline.setCaseId(lvCase.getId());
                if (deadline.getDone() == null)
                {
                    deadline.setDone(0);
                }
                deadline.setCreateBy(getUsername());
                deadline.setCreateTime(new Date());
                deadlineMapper.insertDeadline(deadline);
            }
        }
        lvCase.setParties(partyMapper.selectByCaseId(lvCase.getId()));
        auditService.audit(getUserId(), "case.create", "case:" + lvCase.getId(), lvCase.getName());
        return AjaxResult.success("新建成功", lvCase);
    }

    /** 更新案件。当事人按提交的数组整表替换；不改案件归属人。 */
    @PutMapping("/case")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult edit(@RequestBody LvCase lvCase)
    {
        if (lvCase.getId() == null)
        {
            return AjaxResult.error("案件ID不能为空");
        }
        Long scope = scopeUserId();
        LvCase old = caseMapper.selectCaseById(lvCase.getId(), scope);
        if (old == null)
        {
            return AjaxResult.error("案件不存在或无权限");
        }
        String error = prepareCase(lvCase, false);
        if (error != null)
        {
            return AjaxResult.error(error);
        }
        lvCase.setUserId(scope);
        lvCase.setUpdateBy(getUsername());
        lvCase.setUpdateTime(new Date());
        caseMapper.updateCase(lvCase);
        if (lvCase.getParties() != null)
        {
            persistParties(lvCase.getId(), lvCase.getParties());
        }
        auditService.audit(getUserId(), "case.edit", "case:" + lvCase.getId(), lvCase.getName());
        return AjaxResult.success("修改成功");
    }

    /** 删除案件（级联删除期限） */
    @DeleteMapping("/case/{id}")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult remove(@PathVariable Long id)
    {
        Long scope = scopeUserId();
        LvCase old = caseMapper.selectCaseById(id, scope);
        if (old == null)
        {
            return AjaxResult.error("案件不存在或无权限");
        }
        deadlineMapper.deleteByCaseId(id);
        partyMapper.deleteByCaseId(id);
        caseMapper.deleteCase(id, scope);
        auditService.audit(getUserId(), "case.delete", "case:" + id, old.getName());
        return AjaxResult.success("删除成功");
    }

    /** 未来 N 天内到期的期限（默认 30 天，按日期升序） */
    @GetMapping("/case/upcoming")
    public AjaxResult upcoming(@RequestParam(required = false) Integer days)
    {
        int span = days == null ? 30 : days;
        if (span < 1)
        {
            span = 1;
        }
        if (span > 365)
        {
            span = 365;
        }
        List<LvDeadline> list = deadlineMapper.selectUpcoming(scopeUserId(), span);
        return AjaxResult.success(list);
    }

    /** 利益冲突检索：可见范围内案件名或当事人命中 */
    @GetMapping("/case/conflict")
    public AjaxResult conflict(@RequestParam(required = false) String party)
    {
        if (party == null || party.trim().isEmpty())
        {
            return AjaxResult.error("当事人名称不能为空");
        }
        List<LvCase> list = caseMapper.selectConflictCases(scopeUserId(), party.trim());
        return AjaxResult.success(list);
    }

    /** 新增期限 */
    @PostMapping("/case/{id}/deadline")
    public AjaxResult addDeadline(@PathVariable Long id, @RequestBody LvDeadline deadline)
    {
        LvCase lvCase = caseMapper.selectCaseById(id, scopeUserId());
        if (lvCase == null)
        {
            return AjaxResult.error("案件不存在或无权限");
        }
        deadline.setId(null);
        deadline.setCaseId(id);
        if (deadline.getDone() == null)
        {
            deadline.setDone(0);
        }
        deadline.setCreateBy(getUsername());
        deadline.setCreateTime(new Date());
        deadlineMapper.insertDeadline(deadline);
        return AjaxResult.success("新增成功", deadline);
    }

    /** 修改期限（done/date/label 等，null 字段不更新） */
    @PutMapping("/deadline")
    public AjaxResult editDeadline(@RequestBody LvDeadline deadline)
    {
        if (deadline.getId() == null)
        {
            return AjaxResult.error("期限ID不能为空");
        }
        LvDeadline old = deadlineMapper.selectDeadlineById(deadline.getId());
        if (old == null)
        {
            return AjaxResult.error("期限不存在");
        }
        if (caseMapper.selectCaseById(old.getCaseId(), scopeUserId()) == null)
        {
            return AjaxResult.error("无权操作该期限");
        }
        deadline.setCaseId(null);
        deadline.setUpdateBy(getUsername());
        deadline.setUpdateTime(new Date());
        deadlineMapper.updateDeadline(deadline);
        return AjaxResult.success("修改成功");
    }

    /** 删除期限 */
    @DeleteMapping("/deadline/{id}")
    public AjaxResult removeDeadline(@PathVariable Long id)
    {
        LvDeadline old = deadlineMapper.selectDeadlineById(id);
        if (old == null)
        {
            return AjaxResult.error("期限不存在");
        }
        if (caseMapper.selectCaseById(old.getCaseId(), scopeUserId()) == null)
        {
            return AjaxResult.error("无权操作该期限");
        }
        deadlineMapper.deleteDeadline(id);
        return AjaxResult.success("删除成功");
    }

    /**
     * 列表可见范围。null 表示不按 user_id 过滤。
     * 超管（userId=1）以及数据范围为「全部」的角色（律所管理员）看全所案件。
     */
    private Long scopeUserId()
    {
        Long userId = getUserId();
        if (SecurityUtils.isAdmin(userId))
        {
            return null;
        }
        SysUser user = getLoginUser().getUser();
        if (user != null && user.getRoles() != null)
        {
            for (SysRole role : user.getRoles())
            {
                if (role != null && UserConstants.ROLE_NORMAL.equals(role.getStatus())
                        && Constants.Dept.DATA_SCOPE_ALL.equals(role.getDataScope()))
                {
                    return null;
                }
            }
        }
        return userId;
    }

    /** 校验并整理大类、手填类型、当事人。返回错误文案，通过则返回 null。 */
    private String prepareCase(LvCase lvCase, boolean creating)
    {
        if (lvCase.getName() == null || lvCase.getName().trim().isEmpty())
        {
            return "案件名称不能为空";
        }
        lvCase.setName(lvCase.getName().trim());
        String category = trimToNull(lvCase.getCaseCategory());
        if (category == null)
        {
            if (creating)
            {
                return "请选择民事或刑事";
            }
        }
        else if (!"民事".equals(category) && !"刑事".equals(category))
        {
            return "案件大类只能是民事或刑事";
        }
        lvCase.setCaseCategory(category);
        lvCase.setCaseSubtype(trimTo(lvCase.getCaseSubtype(), 200));
        lvCase.setCaseSubtypePath(trimTo(lvCase.getCaseSubtypePath(), 500));
        String custom = lvCase.getCaseTypeCustom() == null ? "" : lvCase.getCaseTypeCustom().trim();
        if (custom.length() > 200)
        {
            return "具体类型最多 200 个字";
        }
        lvCase.setCaseTypeCustom(custom.isEmpty() ? null : custom);
        if (creating && isBlank(lvCase.getCaseSubtype()) && isBlank(lvCase.getCaseTypeCustom()))
        {
            return "请选择细分类型，或填写具体类型";
        }
        if (isBlank(lvCase.getCaseType()))
        {
            String leaf = firstNonBlank(lvCase.getCaseSubtype(), lvCase.getCaseTypeCustom(), "general");
            lvCase.setCaseType(trimTo(leaf, 200));
        }
        else
        {
            lvCase.setCaseType(trimTo(lvCase.getCaseType(), 200));
        }
        lvCase.setCourt(trimTo(lvCase.getCourt(), 255));
        lvCase.setNote(lvCase.getNote() == null ? "" : lvCase.getNote().trim());
        return normalizeParties(lvCase);
    }

    /** 丢掉空行，等级超过 32 字直接拒绝（「普通」可以存）。同步当事人摘要到 party。 */
    private String normalizeParties(LvCase lvCase)
    {
        List<LvCaseParty> incoming = lvCase.getParties();
        if (incoming == null)
        {
            return null;
        }
        List<LvCaseParty> clean = new ArrayList<LvCaseParty>();
        StringBuilder names = new StringBuilder();
        int sort = 0;
        for (LvCaseParty party : incoming)
        {
            if (party == null || isBlank(party.getName()))
            {
                continue;
            }
            String level = party.getLevel() == null ? "" : party.getLevel().trim();
            if (level.length() > 32)
            {
                return "等级最多 32 个字";
            }
            party.setName(trimTo(party.getName(), 200));
            party.setRole(normalizeRole(party.getRole()));
            party.setPartyKind("单位".equals(trimToNull(party.getPartyKind())) ? "单位" : "个人");
            party.setPhone(emptyToNull(trimTo(party.getPhone(), 40)));
            party.setIdCode(emptyToNull(trimTo(party.getIdCode(), 40)));
            party.setNote(emptyToNull(trimTo(party.getNote(), 1000)));
            party.setLevel(level.isEmpty() ? null : level);
            party.setSortNo(sort++);
            clean.add(party);
            if (names.length() > 0)
            {
                names.append('、');
            }
            names.append(party.getName());
        }
        lvCase.setParties(clean);
        String summary = names.toString();
        if (summary.length() > 255)
        {
            summary = summary.substring(0, 255);
        }
        lvCase.setParty(summary);
        return null;
    }

    private void persistParties(Long caseId, List<LvCaseParty> parties)
    {
        partyMapper.deleteByCaseId(caseId);
        if (parties == null || parties.isEmpty())
        {
            return;
        }
        Date now = new Date();
        for (LvCaseParty party : parties)
        {
            party.setId(null);
            party.setCaseId(caseId);
            party.setCreateTime(now);
            partyMapper.insertParty(party);
        }
    }

    private static String normalizeRole(String role)
    {
        String value = trimToNull(role);
        if ("对方当事人".equals(value) || "第三人".equals(value) || "委托人".equals(value))
        {
            return value;
        }
        return "委托人";
    }

    private static boolean isBlank(String value)
    {
        return value == null || value.trim().isEmpty();
    }

    private static String trimToNull(String value)
    {
        if (value == null)
        {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String trimTo(String value, int max)
    {
        String trimmed = trimToNull(value);
        if (trimmed == null)
        {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static String emptyToNull(String value)
    {
        return isBlank(value) ? null : value;
    }

    private static String firstNonBlank(String... values)
    {
        if (values == null)
        {
            return null;
        }
        for (String value : values)
        {
            if (!isBlank(value))
            {
                return value.trim();
            }
        }
        return null;
    }
}
