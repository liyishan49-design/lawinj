package com.ruoyi.lvheng.calc.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.lvheng.calc.domain.LvApproval;
import com.ruoyi.lvheng.calc.domain.LvApprovalCc;
import com.ruoyi.lvheng.calc.domain.LvApprovalNode;
import com.ruoyi.lvheng.calc.domain.LvApprovalType;
import com.ruoyi.lvheng.core.domain.LvAuditLog;
import com.ruoyi.lvheng.cases.domain.LvCase;
import com.ruoyi.lvheng.calc.mapper.LvApprovalCcMapper;
import com.ruoyi.lvheng.calc.mapper.LvApprovalMapper;
import com.ruoyi.lvheng.calc.mapper.LvApprovalNodeMapper;
import com.ruoyi.lvheng.calc.mapper.LvApprovalTypeMapper;
import com.ruoyi.lvheng.core.mapper.LvAuditLogMapper;
import com.ruoyi.lvheng.cases.mapper.LvCaseMapper;
import com.ruoyi.lvheng.calc.mapper.LvDelegateMapper;
import com.ruoyi.lvheng.calc.domain.LvDelegate;
import com.ruoyi.lvheng.core.util.LvJson;
import com.ruoyi.lvheng.calc.domain.LvSealUse;
import com.ruoyi.lvheng.calc.mapper.LvSealUseMapper;
import com.ruoyi.lvheng.core.service.LvPresenceService;

/**
 * 审批中心 —— 最小可用流程引擎。
 *
 * 支持：发起(start) / 通过(approve) / 驳回(reject) / 转审(transfer) / 撤回(cancel)，
 * 以及办结副作用(afterApprove：立案建案件、用印审计、请假出差联动在岗状态)。
 *
 * 流程模型：类型(flow_schema)定义有序节点；发起时按条件生成当前节点的审批行(lv_approval_node)，
 * 每行一个审批人；any（或签）任一人处理即过，all（会签）需同节点全部处理才过。
 * 审批人解析：user 指定人 / role 角色 / deptLeader 部门负责人（沿部门树向上）/ superior 上级部门负责人，
 * 解析不到时兜底到律所管理员(firmAdmin)角色，避免流程死锁。
 *
 * @author lvheng
 */
@Service
public class LvApprovalService
{
    private static final Logger log = LoggerFactory.getLogger(LvApprovalService.class);

    /** 条件表达式：field op value，如 amount>5000 */
    private static final Pattern CONDITION = Pattern
            .compile("^\\s*([A-Za-z0-9_]+)\\s*(>=|<=|==|!=|>|<)\\s*(.+?)\\s*$");

    private static final int DEFAULT_DEADLINE_HOURS = 48;

    private static final int MAX_DEPT_WALK = 6;

    private static final Map<String, String> GROUP_NAMES = new LinkedHashMap<>();

    static
    {
        GROUP_NAMES.put("biz", "业务审批");
        GROUP_NAMES.put("hr", "行政人事");
        GROUP_NAMES.put("fin", "财务审批");
    }

    @Autowired
    private LvApprovalMapper approvalMapper;

    @Autowired
    private LvApprovalTypeMapper typeMapper;

    @Autowired
    private LvApprovalNodeMapper nodeMapper;

    @Autowired
    private LvApprovalCcMapper ccMapper;

    @Autowired
    private LvAuditLogMapper auditLogMapper;

    @Autowired
    private LvCaseMapper caseMapper;

    @Autowired
    private LvDelegateMapper delegateMapper;

    @Autowired
    private LvPresenceService presenceService;

    @Autowired
    private com.ruoyi.lvheng.calc.mapper.LvSealUseMapper sealUseMapper;

    // ------------------------------------------------------------------ 类型

    /** 按 group 分组的启用类型列表 */
    public Map<String, Object> typeGroups()
    {
        List<LvApprovalType> types = typeMapper.selectTypeList(null, 1);
        Map<String, List<LvApprovalType>> grouped = new LinkedHashMap<>();
        for (String code : GROUP_NAMES.keySet())
        {
            grouped.put(code, new ArrayList<>());
        }
        for (LvApprovalType t : types)
        {
            String g = t.getGroupCode() == null ? "biz" : t.getGroupCode();
            grouped.computeIfAbsent(g, k -> new ArrayList<>()).add(t);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (Map.Entry<String, List<LvApprovalType>> e : grouped.entrySet())
        {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("groupCode", e.getKey());
            g.put("groupName", GROUP_NAMES.getOrDefault(e.getKey(), e.getKey()));
            g.put("count", e.getValue().size());
            g.put("types", e.getValue());
            groups.add(g);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", types.size());
        out.put("groups", groups);
        return out;
    }

    /** 类型详情：附带解析后的 formSchema / flowSchema */
    public Map<String, Object> typeDetail(String code)
    {
        LvApprovalType type = typeMapper.selectTypeByCode(code);
        if (type == null)
        {
            throw new ServiceException("审批类型不存在：" + code);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", type);
        out.put("groupName", GROUP_NAMES.getOrDefault(type.getGroupCode(), type.getGroupCode()));
        out.put("formSchema", LvJson.parse(type.getFormSchema()));
        out.put("flowSchema", LvJson.parse(type.getFlowSchema()));
        return out;
    }

    // ------------------------------------------------------------------ 发起

    /**
     * 发起审批：生成单据 + 第一节点审批行 + 抄送，写审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> start(Long userId, String username, String typeCode, String title,
            Object formData, String bizModule, Long bizId, Integer urgent, List<Long> ccUserIds)
    {
        if (typeCode == null || typeCode.trim().isEmpty())
        {
            throw new ServiceException("审批类型不能为空");
        }
        LvApprovalType type = typeMapper.selectTypeByCode(typeCode.trim());
        if (type == null || (type.getEnabled() != null && type.getEnabled() == 0))
        {
            throw new ServiceException("审批类型不存在或已停用：" + typeCode);
        }
        String formJson = LvJson.toJson(formData);
        Map<String, Object> form = LvJson.toMap(formJson);
        Date now = new Date();
        String realTitle = (title == null || title.trim().isEmpty())
                ? username + " 的" + type.getName() + "申请"
                : title.trim();

        LvApproval approval = new LvApproval();
        approval.setTypeCode(type.getCode());
        approval.setTitle(realTitle);
        approval.setApplicantId(userId);
        approval.setApplicantDeptId(approvalMapper.selectUserDept(userId));
        approval.setBizModule(bizModule);
        approval.setBizId(bizId);
        approval.setFormData(formJson);
        approval.setStatus("running");
        approval.setUrgent(urgent == null ? 0 : urgent);
        approval.setSummary(buildSummary(type, form));
        approval.setCreateBy(username);
        approval.setCreateTime(now);
        approval.setUpdateBy(username);
        approval.setUpdateTime(now);

        List<Map<String, Object>> flowNodes = flowNodes(type);
        if (flowNodes.isEmpty())
        {
            throw new ServiceException("审批类型未配置流程节点：" + typeCode);
        }
        Integer firstSeq = null;
        for (Map<String, Object> node : flowNodes)
        {
            if (matchCondition(LvJson.str(node.get("condition")), form))
            {
                firstSeq = seqOf(node, 0);
                break;
            }
        }
        if (firstSeq == null || firstSeq <= 0)
        {
            throw new ServiceException("流程节点条件均不满足，无法发起");
        }
        approval.setCurrentNode(firstSeq);
        approvalMapper.insertApproval(approval);

        int created = 0;
        for (Map<String, Object> node : flowNodes)
        {
            if (seqOf(node, 0) == firstSeq)
            {
                created = createNodeRows(approval, node, userId, username);
                break;
            }
        }
        if (created == 0)
        {
            throw new ServiceException("未找到可用审批人（请检查部门负责人或角色配置）");
        }

        if (ccUserIds != null)
        {
            for (Long ccUserId : ccUserIds)
            {
                if (ccUserId == null || ccUserId.equals(userId))
                {
                    continue;
                }
                LvApprovalCc cc = new LvApprovalCc();
                cc.setApprovalId(approval.getId());
                cc.setUserId(ccUserId);
                cc.setCreateBy(username);
                cc.setCreateTime(now);
                cc.setUpdateBy(username);
                cc.setUpdateTime(now);
                ccMapper.insertCc(cc);
            }
        }
        audit(userId, "approval.start", "approval:" + approval.getId(), type.getName() + " / " + realTitle);
        return detail(approval.getId(), userId);
    }

    // ------------------------------------------------------------------ 审批动作

    /** 通过：或签直接进入下一节点，会签等同节点全部处理完才进入下一节点 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> approve(Long approvalId, Long nodeId, Long userId, String username, String opinion)
    {
        LvApproval approval = requireRunning(approvalId);
        LvApprovalNode node = requireMyPendingNode(approval, nodeId, userId);
        Date now = new Date();
        String finalOpinion = opinionWithDelegate(username, userId, node.getApproverId(), opinion);
        applyNodeAction(node, "approved", finalOpinion, userId, username, now);
        audit(userId, "approval.approve", "approval:" + approvalId, "seq=" + node.getSeq() + " " + safe(opinion));

        String mode = node.getMode() == null ? "any" : node.getMode();
        if ("all".equalsIgnoreCase(mode))
        {
            int pending = nodeMapper.countPendingAtSeq(approvalId, node.getSeq());
            if (pending > 0)
            {
                // 会签未齐，停在当前节点
                return detail(approvalId, userId);
            }
        }
        else
        {
            nodeMapper.skipPendingAtSeq(approvalId, node.getSeq(), username, now);
        }
        advance(approval, userId, username);
        return detail(approvalId, userId);
    }

    /** 驳回：单据回到发起人，流程结束 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reject(Long approvalId, Long nodeId, Long userId, String username, String opinion)
    {
        LvApproval approval = requireRunning(approvalId);
        LvApprovalNode node = requireMyPendingNode(approval, nodeId, userId);
        Date now = new Date();
        String finalOpinion = opinionWithDelegate(username, userId, node.getApproverId(), opinion);
        applyNodeAction(node, "rejected", finalOpinion, userId, username, now);
        nodeMapper.skipPendingAtSeq(approvalId, node.getSeq(), username, now);
        String summary = abbreviate(username + " 驳回：" + safe(opinion), 255);
        approvalMapper.updateStatus(approvalId, "rejected", now, summary, username, now);
        audit(userId, "approval.reject", "approval:" + approvalId, "seq=" + node.getSeq() + " " + safe(opinion));
        return detail(approvalId, userId);
    }

    /** 转审：把自己的待办行置为 transferred，并为被转交人生成本节点新待办行 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> transfer(Long approvalId, Long nodeId, Long userId, String username,
            Long toUserId, String opinion)
    {
        LvApproval approval = requireRunning(approvalId);
        if (toUserId == null)
        {
            throw new ServiceException("请选择转审对象");
        }
        if (toUserId.equals(userId))
        {
            throw new ServiceException("不能转审给自己");
        }
        if (approvalMapper.countActiveUser(toUserId) == 0)
        {
            throw new ServiceException("转审对象不存在或已停用");
        }
        LvApprovalNode node = requireMyPendingNode(approval, nodeId, userId);
        Date now = new Date();
        applyNodeAction(node, "transferred",
                opinionWithDelegate(username, userId, node.getApproverId(), opinion), userId, username, now);

        LvApprovalNode next = new LvApprovalNode();
        next.setApprovalId(approvalId);
        next.setSeq(node.getSeq());
        next.setNodeName(node.getNodeName());
        next.setApproverType("user");
        next.setApproverValue(String.valueOf(toUserId));
        next.setMode(node.getMode());
        next.setAction("pending");
        next.setApproverId(toUserId);
        next.setDeadline(node.getDeadline());
        next.setCreateBy(username);
        next.setCreateTime(now);
        next.setUpdateBy(username);
        next.setUpdateTime(now);
        nodeMapper.insertNode(next);

        audit(userId, "approval.transfer", "approval:" + approvalId, "seq=" + node.getSeq() + " -> " + toUserId);
        return detail(approvalId, userId);
    }

    /** 撤回：仅发起人，且流程尚无人处理时可撤 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> cancel(Long approvalId, Long userId, String username)
    {
        LvApproval approval = requireRunning(approvalId);
        if (!approval.getApplicantId().equals(userId))
        {
            throw new ServiceException("只有发起人可以撤回该审批", 403);
        }
        if (nodeMapper.countActed(approvalId) > 0)
        {
            throw new ServiceException("流程已有人处理，不能撤回");
        }
        Date now = new Date();
        nodeMapper.skipPendingAtSeq(approvalId, approval.getCurrentNode(), username, now);
        approvalMapper.updateStatus(approvalId, "canceled", now, "发起人撤回", username, now);
        audit(userId, "approval.cancel", "approval:" + approvalId, "withdraw");
        return detail(approvalId, userId);
    }

    // ------------------------------------------------------------------ 查询

    /** 详情：单据 + 节点 + 抄送 + 表单 schema + 流程 schema + canAct */
    public Map<String, Object> detail(Long approvalId, Long userId)
    {
        LvApproval approval = approvalMapper.selectApprovalById(approvalId);
        if (approval == null)
        {
            throw new ServiceException("审批单不存在");
        }
        if (!isAdmin(userId) && approvalMapper.countAccess(approvalId, userId) == 0
                && delegateMapper.countDelegatedAccess(approvalId, userId) == 0)
        {
            throw new ServiceException("无权查看该审批单", 403);
        }
        List<LvApprovalNode> nodes = nodeMapper.selectByApproval(approvalId);
        List<LvApprovalCc> ccs = ccMapper.selectByApproval(approvalId);
        approval.setNodes(nodes);
        approval.setCcUsers(ccs);
        int canAct = 0;
        if ("running".equals(approval.getStatus()))
        {
            for (LvApprovalNode n : nodes)
            {
                if ("pending".equals(n.getAction()) && n.getSeq() != null
                        && n.getSeq().equals(approval.getCurrentNode()) && canActNode(n, approval, userId))
                {
                    canAct = 1;
                    break;
                }
            }
        }
        for (LvApprovalNode n : nodes)
        {
            if (n.getActedBy() != null)
            {
                n.setActedByName(nickOf(n.getActedBy()));
                n.setDelegated(n.getApproverId() != null && !n.getActedBy().equals(n.getApproverId()) ? 1 : 0);
            }
        }
        approval.setCanAct(canAct);

        LvApprovalType type = typeMapper.selectTypeByCode(approval.getTypeCode());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("approval", approval);
        out.put("canAct", canAct);
        out.put("formSchema", type == null ? null : LvJson.parse(type.getFormSchema()));
        out.put("flowSchema", type == null ? null : LvJson.parse(type.getFlowSchema()));
        out.put("groupName",
                type == null ? null : GROUP_NAMES.getOrDefault(type.getGroupCode(), type.getGroupCode()));
        return out;
    }

    /** 我的统计 */
    public Map<String, Object> stats(Long userId)
    {
        Map<String, Object> raw = approvalMapper.selectMyStats(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("todo", num(raw, "todo"));
        out.put("mineRunning", num(raw, "mineRunning"));
        out.put("monthApproved", num(raw, "monthApproved"));
        out.put("monthRejected", num(raw, "monthRejected"));
        out.put("ccUnread", num(raw, "ccUnread"));
        return out;
    }

    /** 抄送已读：id 可以是抄送行 id，也可以是审批单 id */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> markRead(Long ccIdOrApprovalId, Long userId, String username)
    {
        Date now = new Date();
        LvApprovalCc cc = ccMapper.selectByIdAndUser(ccIdOrApprovalId, userId);
        if (cc == null)
        {
            cc = ccMapper.selectByApprovalAndUser(ccIdOrApprovalId, userId);
        }
        if (cc == null)
        {
            throw new ServiceException("抄送记录不存在", 403);
        }
        if (cc.getReadAt() == null)
        {
            ccMapper.markReadById(cc.getId(), userId, now, username, now);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", cc.getId());
        out.put("approvalId", cc.getApprovalId());
        out.put("readAt", cc.getReadAt() == null ? now : cc.getReadAt());
        return out;
    }

    // ------------------------------------------------------------------ 引擎内部

    /** 通过后推进：找下一个满足条件的节点，无人可批则跳过，全部走完则办结 */
    private void advance(LvApproval approval, Long userId, String username)
    {
        LvApprovalType type = typeMapper.selectTypeByCode(approval.getTypeCode());
        if (type == null)
        {
            throw new ServiceException("审批类型已被删除，无法流转：" + approval.getTypeCode());
        }
        List<Map<String, Object>> nodes = flowNodes(type);
        Map<String, Object> form = LvJson.toMap(approval.getFormData());
        int current = approval.getCurrentNode() == null ? 0 : approval.getCurrentNode();
        Date now = new Date();

        boolean moved = false;
        for (Map<String, Object> node : nodes)
        {
            int seq = seqOf(node, 0);
            if (seq <= current)
            {
                continue;
            }
            String condition = LvJson.str(node.get("condition"));
            if (!matchCondition(condition, form))
            {
                audit(userId, "approval.nodeSkip", "approval:" + approval.getId(),
                        "seq=" + seq + " 条件不满足：" + condition);
                continue;
            }
            int created = createNodeRows(approval, node, userId, username);
            if (created == 0)
            {
                audit(userId, "approval.nodeSkip", "approval:" + approval.getId(), "seq=" + seq + " 无可用审批人");
                continue;
            }
            approvalMapper.updateCurrentNode(approval.getId(), seq, username, now);
            approval.setCurrentNode(seq);
            moved = true;
            break;
        }
        if (!moved)
        {
            finishApproved(approval, username);
        }
    }

    private void finishApproved(LvApproval approval, String username)
    {
        Date now = new Date();
        approvalMapper.updateStatus(approval.getId(), "approved", now, null, username, now);
        audit(approval.getApplicantId(), "approval.approved", "approval:" + approval.getId(), "all nodes passed");
        try
        {
            afterApprove(approval);
        }
        catch (Exception e)
        {
            log.warn("审批办结副作用执行失败 approvalId={} type={}", approval.getId(), approval.getTypeCode(), e);
            audit(approval.getApplicantId(), "approval.afterFail", "approval:" + approval.getId(), e.getMessage(),
                    "fail");
        }
    }

    /** 办结副作用：立案自动建案件 / 用印写审计 / 请假出差联动在岗状态 */
    private void afterApprove(LvApproval approval)
    {
        String typeCode = approval.getTypeCode();
        Map<String, Object> form = LvJson.toMap(approval.getFormData());
        Date now = new Date();
        if ("case_intake".equals(typeCode))
        {
            LvCase lvCase = new LvCase();
            lvCase.setUserId(approval.getApplicantId());
            lvCase.setName(approval.getTitle());
            lvCase.setCaseType(normalizeCaseType(LvJson.str(form.get("caseType"))));
            lvCase.setParty(LvJson.str(form.get("party")));
            lvCase.setCourt(LvJson.str(form.get("court")));
            lvCase.setStatus("active");
            lvCase.setNote(buildCaseNote(approval, form));
            lvCase.setCreateBy("approval");
            lvCase.setCreateTime(now);
            caseMapper.insertCase(lvCase);
            // 回填审批单：这个立案审批对应哪件案件（前端据此显示「查看案件」）
            approval.setBizModule("case");
            approval.setBizId(lvCase.getId());
            approvalMapper.updateBiz(approval.getId(), "case", lvCase.getId());
            audit(approval.getApplicantId(), "case.create", "case:" + lvCase.getId(),
                    "审批 #" + approval.getId() + " 自动立案：" + approval.getTitle());
        }
        else if ("seal_use".equals(typeCode))
        {
            com.ruoyi.lvheng.calc.domain.LvSealUse seal = new com.ruoyi.lvheng.calc.domain.LvSealUse();
            seal.setApprovalId(approval.getId());
            seal.setSealType(defaultIfEmpty(LvJson.str(form.get("sealType")), "未标注"));
            seal.setDocName(defaultIfEmpty(LvJson.str(form.get("docName")), approval.getTitle()));
            Integer copies = LvJson.integer(form.get("copies"));
            seal.setCopies(copies == null || copies < 1 ? 1 : copies);
            seal.setUseDate(LvJson.str(form.get("useDate")));
            seal.setCaseRef(LvJson.str(form.get("caseId")));
            seal.setReason(LvJson.str(form.get("reason")));
            seal.setApplicantId(approval.getApplicantId());
            seal.setApplicant(approvalMapper.selectNickName(approval.getApplicantId()));
            seal.setDeptName(approvalMapper.selectDeptNameByUser(approval.getApplicantId()));
            seal.setStatus("used");
            seal.setCreateBy("approval");
            seal.setCreateTime(now);
            try
            {
                sealUseMapper.insertSealUse(seal);
                audit(approval.getApplicantId(), "seal.use", "seal:" + seal.getId(),
                        "用印已批准并登记：" + seal.getSealType() + " / " + seal.getDocName());
            }
            catch (Exception e)
            {
                log.warn("写用印台账失败 approvalId={}", approval.getId(), e);
                audit(approval.getApplicantId(), "seal.useFail", "approval:" + approval.getId(),
                        e.getMessage(), "fail");
            }
        }

        if ("leave".equals(typeCode) || "trip".equals(typeCode))
        {
            String state = "leave".equals(typeCode) ? LvPresenceService.LEAVE : LvPresenceService.TRIP;
            int hours = 24;
            BigDecimal days = parseNumber(form.get("days"));
            if (days != null && days.compareTo(BigDecimal.ZERO) > 0)
            {
                hours = days.multiply(BigDecimal.valueOf(24)).intValue();
            }
            if (hours < 1 || hours > 24 * 365)
            {
                hours = 24;
            }
            String nickName = approvalMapper.selectNickName(approval.getApplicantId());
            try
            {
                presenceService.setSystemState(approval.getApplicantId(),
                        nickName == null ? "approval" : nickName, state, approval.getTitle(), hours);
                audit(approval.getApplicantId(), "presence.approval", "presence:" + approval.getApplicantId(),
                        state + " " + hours + "h");
            }
            catch (Exception e)
            {
                log.warn("审批联动在岗状态失败 approvalId={}", approval.getId(), e);
                audit(approval.getApplicantId(), "presence.approvalFail", "presence:" + approval.getApplicantId(),
                        e.getMessage(), "fail");
            }
        }
    }

    /** 立案表单里的「案件类型」是律所口径（诉讼/非诉/仲裁/法律顾问），lv_case 存的是引擎口径 */
    private static final java.util.Set<String> ENGINE_CASE_TYPES = new java.util.HashSet<>(java.util.Arrays.asList(
            "sale", "service", "loan", "lease", "construction", "labor", "tort", "guarantee", "general"));

    private static String normalizeCaseType(String raw)
    {
        if (raw == null || raw.trim().isEmpty())
        {
            return "general";
        }
        String v = raw.trim();
        if (ENGINE_CASE_TYPES.contains(v))
        {
            return v;
        }
        if (v.contains("劳动"))
        {
            return "labor";
        }
        if (v.contains("建设") || v.contains("工程"))
        {
            return "construction";
        }
        if (v.contains("买卖") || v.contains("货款"))
        {
            return "sale";
        }
        if (v.contains("租赁") || v.contains("房屋"))
        {
            return "lease";
        }
        if (v.contains("借款") || v.contains("借贷"))
        {
            return "loan";
        }
        if (v.contains("侵权") || v.contains("损害"))
        {
            return "tort";
        }
        return "general";
    }

    /** 案件备注：把立案表单里 lv_case 没有列的信息记下来，避免丢 */
    private static String buildCaseNote(LvApproval approval, Map<String, Object> form)
    {
        StringBuilder sb = new StringBuilder("由立案审批 #").append(approval.getId()).append(" 自动创建");
        appendNote(sb, "客户", LvJson.str(form.get("client")));
        appendNote(sb, "案件类型", LvJson.str(form.get("caseType")));
        appendNote(sb, "承办律师", LvJson.str(form.get("lawyer")));
        appendNote(sb, "收费方式", LvJson.str(form.get("feeType")));
        Object amount = form.get("amount");
        if (amount != null && !String.valueOf(amount).trim().isEmpty())
        {
            appendNote(sb, "预估标的额", String.valueOf(amount));
        }
        appendNote(sb, "利冲检索", LvJson.str(form.get("conflict")));
        appendNote(sb, "备注", LvJson.str(form.get("remark")));
        return sb.toString();
    }

    private static void appendNote(StringBuilder sb, String label, String value)
    {
        if (value == null || value.trim().isEmpty())
        {
            return;
        }
        sb.append("；").append(label).append("：").append(value.trim());
    }

    private static String defaultIfEmpty(String value, String fallback)
    {
        return (value == null || value.trim().isEmpty()) ? fallback : value.trim();
    }

    /** 为某个流程节点生成审批行，返回生成条数（0 = 无可用审批人） */
    private int createNodeRows(LvApproval approval, Map<String, Object> node, Long operatorId, String username)
    {
        List<Long> approvers = resolveApprovers(node, approval);
        if (approvers.isEmpty())
        {
            return 0;
        }
        Date now = new Date();
        int hours = hoursOf(node);
        String mode = LvJson.str(node.get("mode"));
        String nodeName = LvJson.str(node.get("name"));
        for (Long approverId : approvers)
        {
            LvApprovalNode row = new LvApprovalNode();
            row.setApprovalId(approval.getId());
            row.setSeq(seqOf(node, 1));
            row.setNodeName(nodeName == null || nodeName.isEmpty() ? "审批" : nodeName);
            row.setApproverType(LvJson.str(node.get("approverType")));
            row.setApproverValue(LvJson.str(node.get("approverValue")));
            row.setMode(mode == null || mode.isEmpty() ? "any" : mode);
            row.setAction("pending");
            row.setApproverId(approverId);
            row.setDeadline(new Date(now.getTime() + hours * 3_600_000L));
            row.setCreateBy(username);
            row.setCreateTime(now);
            row.setUpdateBy(username);
            row.setUpdateTime(now);
            nodeMapper.insertNode(row);
        }
        return approvers.size();
    }

    /** 解析节点审批人：user / role / deptLeader / superior，解析不到兜底律所管理员 */
    private List<Long> resolveApprovers(Map<String, Object> node, LvApproval approval)
    {
        String type = LvJson.str(node.get("approverType"));
        String value = LvJson.str(node.get("approverValue"));
        Set<Long> ids = new LinkedHashSet<>();
        if (type == null || type.isEmpty())
        {
            type = "deptLeader";
        }
        switch (type)
        {
            case "user":
            {
                Long uid = parseLong(value);
                if (uid == null && value != null && !value.trim().isEmpty())
                {
                    uid = approvalMapper.selectUserByName(value.trim());
                }
                if (uid != null && approvalMapper.countActiveUser(uid) > 0)
                {
                    ids.add(uid);
                }
                break;
            }
            case "role":
            {
                List<Long> users = approvalMapper.selectUsersByRole(value);
                if (users != null)
                {
                    ids.addAll(users);
                }
                break;
            }
            case "superior":
            {
                Long deptId = approval.getApplicantDeptId();
                Long parent = deptId == null ? null : approvalMapper.selectDeptParent(deptId);
                ids.addAll(resolveDeptLeaderChain(parent));
                break;
            }
            case "deptLeader":
            default:
                ids.addAll(resolveDeptLeaderChain(approval.getApplicantDeptId()));
                break;
        }
        if (ids.isEmpty())
        {
            List<Long> fallback = approvalMapper.selectUsersByRole("firmAdmin");
            if (fallback == null || fallback.isEmpty())
            {
                fallback = approvalMapper.selectUsersByRole("admin");
            }
            if (fallback != null)
            {
                ids.addAll(fallback);
            }
            if (!ids.isEmpty())
            {
                audit(approval.getApplicantId(), "approval.fallback", "approval:" + approval.getId(),
                        "节点[" + LvJson.str(node.get("name")) + "] 审批人解析失败(" + type + ":" + safe(value)
                                + ")，兜底律所管理员");
            }
        }
        return new ArrayList<>(ids);
    }

    /** 沿部门树向上找负责人姓名并映射到账号 */
    private List<Long> resolveDeptLeaderChain(Long deptId)
    {
        List<Long> out = new ArrayList<>();
        Long cursor = deptId;
        for (int i = 0; cursor != null && cursor > 0 && i < MAX_DEPT_WALK; i++)
        {
            String leader = approvalMapper.selectDeptLeader(cursor);
            if (leader != null && !leader.trim().isEmpty())
            {
                Long uid = approvalMapper.selectUserByName(leader.trim());
                if (uid != null)
                {
                    out.add(uid);
                    return out;
                }
            }
            Long parent = approvalMapper.selectDeptParent(cursor);
            if (parent == null || parent == 0L || parent.equals(cursor))
            {
                break;
            }
            cursor = parent;
        }
        return out;
    }

    /** 读审批单并校验仍在流转中 */
    private LvApproval requireRunning(Long approvalId)
    {
        LvApproval approval = approvalMapper.selectApprovalById(approvalId);
        if (approval == null)
        {
            throw new ServiceException("审批单不存在");
        }
        if (!"running".equals(approval.getStatus()))
        {
            throw new ServiceException("审批单当前状态为 " + approval.getStatus() + "，不能操作");
        }
        return approval;
    }

    /** 校验当前用户在该单当前节点上的待办行（nodeId 可为空，取本人在该单的第一条待办） */

    /** 我能否处理这个节点：本人审批人，或被人有效委托代理 */
    private boolean canActNode(LvApprovalNode node, LvApproval approval, Long userId)
    {
        if (node.getApproverId() == null)
        {
            return false;
        }
        if (node.getApproverId().equals(userId))
        {
            return true;
        }
        return approval != null && delegateMapper.countDelegation(node.getApproverId(), userId,
                approval.getTypeCode()) > 0;
    }

    /** 代理审批时在意见里留痕，便于事后追溯「谁代谁签的」 */
    private String opinionWithDelegate(String username, Long actorId, Long approverId, String opinion)
    {
        String base = trimOpinion(opinion);
        if (actorId != null && approverId != null && !actorId.equals(approverId))
        {
            String tag = "〔" + safe(username) + " 代 " + safe(nickOf(approverId)) + " 审批〕";
            return base == null || base.isEmpty() ? tag : tag + " " + base;
        }
        return base;
    }

    private String nickOf(Long userId)
    {
        try
        {
            String n = approvalMapper.selectNickName(userId);
            return n == null ? ("#" + userId) : n;
        }
        catch (Exception e)
        {
            return "#" + userId;
        }
    }

    private LvApprovalNode requireMyPendingNode(LvApproval approval, Long nodeId, Long userId)
    {
        LvApprovalNode node;
        if (nodeId != null)
        {
            node = nodeMapper.selectById(nodeId);
            if (node == null || !node.getApprovalId().equals(approval.getId()))
            {
                throw new ServiceException("审批节点不存在", 403);
            }
        }
        else
        {
            node = nodeMapper.selectPendingForActor(approval.getId(), userId);
            if (node == null)
            {
                throw new ServiceException("你不是当前节点的审批人，或该节点已处理", 403);
            }
        }
        if (!"pending".equals(node.getAction()))
        {
            throw new ServiceException("该节点已处理，不能重复操作", 403);
        }
        if (!canActNode(node, approval, userId))
        {
            throw new ServiceException("你不是该节点的审批人", 403);
        }
        if (node.getSeq() == null || !node.getSeq().equals(approval.getCurrentNode()))
        {
            throw new ServiceException("该节点不是当前审批节点", 403);
        }
        return node;
    }

    /** 乐观锁：条件更新节点（仅 pending 可转出），影响行数为 0 说明被并发提交抢占 */
    private void applyNodeAction(LvApprovalNode node, String action, String opinion,
            Long actorId, String username, Date now)
    {
        int updated = nodeMapper.updateAction(node.getId(), action, opinion, now, actorId, username, now);
        if (updated == 0)
        {
            throw new ServiceException("该节点已被他人处理（并发提交），请刷新后重试", 409);
        }
    }

    // ------------------------------------------------------------------ 小工具

    private void audit(Long userId, String action, String target, String detail)
    {
        audit(userId, action, target, detail, "ok");
    }

    /**
     * 写审计：lv_audit_log.result 只有 varchar(10)，约定 ok/fail/denied，
     * 明细合并进 target（varchar(255)），保证任何长度的意见都不会写失败。
     */
    private void audit(Long userId, String action, String target, String detail, String result)
    {
        try
        {
            LvAuditLog row = new LvAuditLog();
            row.setUserId(userId);
            row.setAction(abbreviate(action, 50));
            String merged = (detail == null || detail.isEmpty()) ? target : target + " | " + detail;
            row.setTarget(abbreviate(merged, 255));
            row.setResult(abbreviate(result, 10));
            row.setIp(abbreviate(IpUtils.getIpAddr(), 64));
            row.setCreateTime(new Date());
            auditLogMapper.insertAuditLog(row);
        }
        catch (Exception e)
        {
            log.warn("写审计日志失败 action={} target={}", action, target, e);
        }
    }

    /** 流程节点列表，按 seq 升序 */
    private List<Map<String, Object>> flowNodes(LvApprovalType type)
    {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> flow = LvJson.toMap(type.getFlowSchema());
        Object nodes = flow.get("nodes");
        if (nodes instanceof List)
        {
            for (Object o : (List<?>) nodes)
            {
                if (o instanceof Map)
                {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> node = (Map<String, Object>) o;
                    out.add(node);
                }
            }
        }
        out.sort(Comparator.comparingInt(n -> seqOf(n, Integer.MAX_VALUE)));
        return out;
    }

    /** 条件求值：amount>5000 / status==X；无法解析的条件按满足处理 */
    private boolean matchCondition(String condition, Map<String, Object> form)
    {
        if (condition == null || condition.trim().isEmpty())
        {
            return true;
        }
        Matcher m = CONDITION.matcher(condition);
        if (!m.matches())
        {
            log.warn("无法解析的流程条件，按满足处理：{}", condition);
            return true;
        }
        String field = m.group(1);
        String op = m.group(2);
        String rawRight = m.group(3);
        Object leftRaw = form.get(field);

        BigDecimal leftNum = parseNumber(leftRaw);
        BigDecimal rightNum = parseNumber(rawRight);
        if (leftNum != null && rightNum != null)
        {
            int cmp = leftNum.compareTo(rightNum);
            switch (op)
            {
                case ">":
                    return cmp > 0;
                case ">=":
                    return cmp >= 0;
                case "<":
                    return cmp < 0;
                case "<=":
                    return cmp <= 0;
                case "==":
                    return cmp == 0;
                case "!=":
                    return cmp != 0;
                default:
                    return true;
            }
        }
        String leftStr = LvJson.str(leftRaw);
        String rightStr = rawRight == null ? "" : rawRight.trim();
        if (rightStr.length() > 1
                && ((rightStr.startsWith("\"") && rightStr.endsWith("\""))
                        || (rightStr.startsWith("'") && rightStr.endsWith("'"))))
        {
            rightStr = rightStr.substring(1, rightStr.length() - 1);
        }
        if ("==".equals(op))
        {
            return leftStr != null && leftStr.equals(rightStr);
        }
        if ("!=".equals(op))
        {
            return leftStr == null || !leftStr.equals(rightStr);
        }
        return true;
    }

    /** 列表一句话摘要：按表单 schema 取前几个字段 */
    private String buildSummary(LvApprovalType type, Map<String, Object> form)
    {
        StringBuilder sb = new StringBuilder();
        Object fields = LvJson.parse(type.getFormSchema());
        List<?> list = fields instanceof List ? (List<?>) fields : new ArrayList<>();
        for (Object o : list)
        {
            if (!(o instanceof Map))
            {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> field = (Map<String, Object>) o;
            String key = LvJson.str(field.get("key"));
            String label = LvJson.str(field.get("label"));
            String value = LvJson.str(form.get(key));
            if (value == null || value.isEmpty())
            {
                continue;
            }
            if (sb.length() > 0)
            {
                sb.append(" / ");
            }
            sb.append(label == null ? key : label).append("：").append(value);
            if (sb.length() >= 120)
            {
                break;
            }
        }
        return abbreviate(sb.length() == 0 ? type.getName() : sb.toString(), 255);
    }

    private boolean isAdmin(Long userId)
    {
        List<String> roles = approvalMapper.selectRoleKeys(userId);
        return roles != null && (roles.contains("admin") || roles.contains("firmAdmin"));
    }

    private static int seqOf(Map<String, Object> node, int fallback)
    {
        if (node == null)
        {
            return fallback;
        }
        BigDecimal n = parseNumber(node.get("seq"));
        return n == null ? fallback : n.intValue();
    }

    private static int hoursOf(Map<String, Object> node)
    {
        BigDecimal n = node == null ? null : parseNumber(node.get("deadlineHours"));
        int hours = n == null ? DEFAULT_DEADLINE_HOURS : n.intValue();
        return hours <= 0 ? DEFAULT_DEADLINE_HOURS : hours;
    }

    private static Long parseLong(String value)
    {
        if (value == null || value.trim().isEmpty())
        {
            return null;
        }
        try
        {
            return Long.valueOf(value.trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static BigDecimal parseNumber(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof BigDecimal)
        {
            return (BigDecimal) value;
        }
        if (value instanceof Number)
        {
            return new BigDecimal(String.valueOf(value));
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty())
        {
            return null;
        }
        try
        {
            return new BigDecimal(s);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static String num(Map<String, Object> raw, String key)
    {
        if (raw == null)
        {
            return "0";
        }
        Object v = raw.get(key);
        return v == null ? "0" : String.valueOf(v);
    }

    private static String trimOpinion(String opinion)
    {
        return opinion == null ? null : abbreviate(opinion.trim(), 500);
    }

    private static String safe(String s)
    {
        return s == null ? "" : s;
    }

    private static String abbreviate(String s, int max)
    {
        if (s == null)
        {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ------------------------------------------------------------------ 代理审批

    /** 代理人候选（去掉自己） */
    public List<Map<String, Object>> delegateCandidates(Long userId)
    {
        List<Map<String, Object>> all = delegateMapper.selectCandidates();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : all)
        {
            Object id = row.get("userId");
            if (id != null && userId != null && userId.equals(((Number) id).longValue()))
            {
                continue;
            }
            out.add(row);
        }
        return out;
    }


    /** 我的委托：委派出去 + 别人委托给我的 */
    public Map<String, Object> delegateOverview(Long userId)
    {
        List<LvDelegate> out = delegateMapper.selectByUser(userId);
        List<LvDelegate> in = delegateMapper.selectActiveForDelegate(userId);
        for (LvDelegate d : out)
        {
            d.setEnabled(isDelegateActive(d) ? 1 : 0);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("out", out);
        map.put("in", in);
        return map;
    }

    private boolean isDelegateActive(LvDelegate d)
    {
        if (d == null || d.getEnabled() == null || d.getEnabled() != 1)
        {
            return false;
        }
        if (!"accepted".equals(d.getStatus()))
        {
            return false;
        }
        if (d.getStartDate() == null || d.getEndDate() == null)
        {
            return false;
        }
        Date today = new Date();
        return !today.before(startOfDay(d.getStartDate())) && !today.after(endOfDay(d.getEndDate()));
    }

    private Date startOfDay(Date d)
    {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(d);
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private Date endOfDay(Date d)
    {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(d);
        c.set(java.util.Calendar.HOUR_OF_DAY, 23);
        c.set(java.util.Calendar.MINUTE, 59);
        c.set(java.util.Calendar.SECOND, 59);
        c.set(java.util.Calendar.MILLISECOND, 999);
        return c.getTime();
    }

    /** 保存委托（新增或修改）：只允许改自己的委托 */
    @Transactional(rollbackFor = Exception.class)
    public LvDelegate saveDelegate(LvDelegate row, Long userId, String username)
    {
        if (row == null || row.getDelegateId() == null)
        {
            throw new ServiceException("请选择代理人");
        }
        if (row.getDelegateId().equals(userId))
        {
            throw new ServiceException("不能把审批委托给自己");
        }
        if (approvalMapper.countActiveUser(row.getDelegateId()) == 0)
        {
            throw new ServiceException("代理人不存在或已停用");
        }
        if (row.getStartDate() == null || row.getEndDate() == null)
        {
            throw new ServiceException("请选择委托开始和结束日期");
        }
        if (row.getEndDate().before(row.getStartDate()))
        {
            throw new ServiceException("结束日期不能早于开始日期");
        }
        long days = (row.getEndDate().getTime() - row.getStartDate().getTime()) / (24L * 3600L * 1000L) + 1;
        if (days > 90)
        {
            throw new ServiceException("一次委托不要超过 90 天，长期委托请走权限调整");
        }
        if (row.getReason() != null && row.getReason().length() > 200)
        {
            row.setReason(row.getReason().substring(0, 200));
        }
        if (row.getTypeScope() != null)
        {
            row.setTypeScope(row.getTypeScope().replace(" ", "").trim());
        }
        row.setUserId(userId);
        row.setEnabled(row.getEnabled() == null ? 1 : row.getEnabled());
        row.setCreateBy(username);
        row.setUpdateBy(username);
        if (row.getId() == null)
        {
            delegateMapper.insertDelegate(row);
            audit(userId, "approval.delegate.add", "delegate:" + row.getId(),
                    "to=" + row.getDelegateId() + " " + days + "天");
        }
        else
        {
            int n = delegateMapper.updateDelegate(row);
            if (n == 0)
            {
                throw new ServiceException("只能修改自己的委托", 403);
            }
            audit(userId, "approval.delegate.edit", "delegate:" + row.getId(),
                    "to=" + row.getDelegateId() + " " + days + "天");
        }
        return delegateMapper.selectById(row.getId());
    }

    /** 删除委托：本人或所主任 */
    @Transactional(rollbackFor = Exception.class)
    /** 侧栏红点：被拒绝未读条数 + 待对方接受条数 */
    public Map<String, Object> delegateAlerts(Long userId)
    {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("rejected", delegateMapper.countRejectedUnread(userId));
        map.put("pendingOut", delegateMapper.countPendingOut(userId));
        return map;
    }

    /** 委托人点开看过，清红点 */
    public int readDelegateAlerts(Long userId)
    {
        return delegateMapper.markOwnerRead(userId);
    }

    /** 被委托人接受委托 */
    public void acceptDelegate(Long id, Long userId, String username)
    {
        decideDelegate(id, userId, "accepted", username);
    }

    /** 被委托人拒绝委托 */
    public void rejectDelegate(Long id, Long userId, String username)
    {
        decideDelegate(id, userId, "rejected", username);
    }

    private void decideDelegate(Long id, Long userId, String status, String username)
    {
        if (id == null)
        {
            throw new ServiceException("缺少委托 id");
        }
        int n = delegateMapper.updateStatus(id, userId, status, safe(username));
        if (n == 0)
        {
            throw new ServiceException("只有被委托人可以接受或拒绝，且只能处理待确认的委托", 403);
        }
        audit(userId, "approval.delegate." + status, "delegate:" + id, "by " + safe(username));
    }

    public void removeDelegate(Long id, Long userId, String username)
    {
        if (id == null)
        {
            throw new ServiceException("缺少委托 id");
        }
        int admin = isAdmin(userId) ? 1 : 0;
        int n = delegateMapper.deleteDelegate(id, userId, admin);
        if (n == 0)
        {
            throw new ServiceException("只能删除自己的委托", 403);
        }
        audit(userId, "approval.delegate.remove", "delegate:" + id, "by " + safe(username));
    }

}
