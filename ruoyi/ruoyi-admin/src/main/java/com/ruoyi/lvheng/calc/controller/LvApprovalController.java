package com.ruoyi.lvheng.calc.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.domain.LvApproval;
import com.ruoyi.lvheng.calc.domain.LvDelegate;
import com.ruoyi.lvheng.calc.mapper.LvApprovalMapper;
import com.ruoyi.lvheng.calc.service.LvApprovalService;

/**
 * 审批中心：类型、发起、我的列表、详情、审批动作、抄送已读、统计。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/approval")
public class LvApprovalController extends BaseController
{
    @Autowired
    private LvApprovalMapper approvalMapper;

    @Autowired
    private LvApprovalService approvalService;

    /** 审批类型（按业务/人事/财务分组） */
    @GetMapping("/types")
    public AjaxResult types()
    {
        return AjaxResult.success(approvalService.typeGroups());
    }

    /** 类型详情（表单 schema + 流程 schema） */
    @GetMapping("/types/{code}")
    public AjaxResult typeDetail(@PathVariable("code") String code)
    {
        return AjaxResult.success(approvalService.typeDetail(code));
    }

    /** 发起审批 */
    @PostMapping("/apply")
    public AjaxResult apply(@RequestBody Map<String, Object> body)
    {
        String typeCode = str(body.get("typeCode"));
        String title = str(body.get("title"));
        Object formData = body.get("formData");
        String bizModule = str(body.get("bizModule"));
        Long bizId = longOf(body.get("bizId"));
        Integer urgent = intOf(body.get("urgent"));
        List<Long> ccUserIds = idsOf(body.get("ccUserIds"));
        return AjaxResult.success(approvalService.start(getUserId(), getUsername(), typeCode, title, formData,
                bizModule, bizId, urgent, ccUserIds));
    }

    /** 我的审批列表：box = todo 待我审批 / mine 我发起 / cc 抄送我 / done 我已处理 */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(value = "box", defaultValue = "mine") String box,
            @RequestParam(value = "typeCode", required = false) String typeCode,
            @RequestParam(value = "status", required = false) String status)
    {
        int boxCode = boxCode(box);
        startPage();
        List<LvApproval> list = approvalMapper.selectApprovalList(getUserId(), boxCode, typeCode, status);
        if (boxCode == 1 && list != null)
        {
            for (LvApproval row : list)
            {
                row.setCanAct(1);
            }
        }
        return getDataTable(list);
    }

    /** 我的审批统计 */
    @GetMapping("/stats")
    public AjaxResult stats()
    {
        return AjaxResult.success(approvalService.stats(getUserId()));
    }

    /** 审批单详情（节点 + 抄送 + 表单 schema + canAct） */
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return AjaxResult.success(approvalService.detail(id, getUserId()));
    }

    /** 通过 */
    @PostMapping("/{id}/approve")
    public AjaxResult approve(@PathVariable("id") Long id, @RequestBody(required = false) Map<String, Object> body)
    {
        Long nodeId = longOf(value(body, "nodeId"));
        String opinion = str(value(body, "opinion"));
        return AjaxResult.success(approvalService.approve(id, nodeId, getUserId(), actorName(), opinion));
    }

    /** 驳回 */
    @PostMapping("/{id}/reject")
    public AjaxResult reject(@PathVariable("id") Long id, @RequestBody(required = false) Map<String, Object> body)
    {
        Long nodeId = longOf(value(body, "nodeId"));
        String opinion = str(value(body, "opinion"));
        return AjaxResult.success(approvalService.reject(id, nodeId, getUserId(), actorName(), opinion));
    }

    /** 转审 */
    @PostMapping("/{id}/transfer")
    public AjaxResult transfer(@PathVariable("id") Long id, @RequestBody(required = false) Map<String, Object> body)
    {
        Long nodeId = longOf(value(body, "nodeId"));
        Long toUserId = longOf(value(body, "toUserId"));
        String opinion = str(value(body, "opinion"));
        return AjaxResult.success(
                approvalService.transfer(id, nodeId, getUserId(), actorName(), toUserId, opinion));
    }

    /** 撤回（仅发起人、且无人处理） */
    @PostMapping("/{id}/cancel")
    public AjaxResult cancel(@PathVariable("id") Long id)
    {
        return AjaxResult.success(approvalService.cancel(id, getUserId(), actorName()));
    }

    /** 抄送已读：id 为抄送行 id，也兼容审批单 id */
    @PostMapping("/cc/{id}/read")
    public AjaxResult ccRead(@PathVariable("id") Long id)
    {
        return AjaxResult.success(approvalService.markRead(id, getUserId(), getUsername()));
    }

    // ------------------------------------------------------------------ 参数小工具

    private static int boxCode(String box)
    {
        if (box == null)
        {
            return 2;
        }
        switch (box.trim().toLowerCase())
        {
            case "todo":
                return 1;
            case "cc":
                return 3;
            case "done":
                return 4;
            case "mine":
                return 2;
            default:
                try
                {
                    return Integer.parseInt(box.trim());
                }
                catch (NumberFormatException e)
                {
                    return 2;
                }
        }
    }

    private static Object value(Map<String, Object> body, String key)
    {
        return body == null ? null : body.get(key);
    }

    private static String str(Object v)
    {
        if (v == null)
        {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static Long longOf(Object v)
    {
        String s = str(v);
        if (s == null)
        {
            return null;
        }
        try
        {
            return Long.valueOf(s);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static Integer intOf(Object v)
    {
        String s = str(v);
        if (s == null)
        {
            return null;
        }
        try
        {
            return Integer.valueOf(s);
        }
        catch (NumberFormatException e)
        {
            return "true".equalsIgnoreCase(s) ? 1 : 0;
        }
    }

    private static List<Long> idsOf(Object v)
    {
        List<Long> out = new ArrayList<>();
        if (v == null)
        {
            return out;
        }
        if (v instanceof List)
        {
            for (Object o : (List<?>) v)
            {
                Long id = longOf(o);
                if (id != null && !out.contains(id))
                {
                    out.add(id);
                }
            }
            return out;
        }
        for (String part : String.valueOf(v).split(","))
        {
            Long id = longOf(part);
            if (id != null && !out.contains(id))
            {
                out.add(id);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 代理审批

    /** 我的委托（委派出去 + 别人委托给我的） */
    @GetMapping("/delegate/list")
    public AjaxResult delegateList()
    {
        return AjaxResult.success(approvalService.delegateOverview(getUserId()));
    }


    /** 可选代理人列表 */
    @GetMapping("/delegate/users")
    public AjaxResult delegateUsers()
    {
        return AjaxResult.success(approvalService.delegateCandidates(getUserId()));
    }

    /** 新增或修改委托 */
    @PostMapping("/delegate")
    public AjaxResult saveDelegate(@RequestBody LvDelegate row)
    {
        LoginUser loginUser = getLoginUser();
        return AjaxResult.success("已保存", approvalService.saveDelegate(row, getUserId(),
                loginUser.getUser().getNickName()));
    }

    /** 删除委托 */
    @GetMapping("/delegate/alerts")
    public AjaxResult delegateAlerts()
    {
        return AjaxResult.success(approvalService.delegateAlerts(getUserId()));
    }

    @PostMapping("/delegate/read")
    public AjaxResult readDelegateAlerts()
    {
        return AjaxResult.success("已读", approvalService.readDelegateAlerts(getUserId()));
    }

    @PostMapping("/delegate/{id}/accept")
    public AjaxResult acceptDelegate(@PathVariable Long id)
    {
        approvalService.acceptDelegate(id, getUserId(), actorName());
        return AjaxResult.success("已接受，从现在起你可以代为审批");
    }

    @PostMapping("/delegate/{id}/reject")
    public AjaxResult rejectDelegate(@PathVariable Long id)
    {
        approvalService.rejectDelegate(id, getUserId(), actorName());
        return AjaxResult.success("已拒绝该委托");
    }

    @DeleteMapping("/delegate/{id}")
    public AjaxResult removeDelegate(@PathVariable Long id)
    {
        approvalService.removeDelegate(id, getUserId(), getLoginUser().getUser().getNickName());
        return AjaxResult.success("已删除");
    }


    /** 操作人显示名：优先昵称（中文姓名），没有才退回登录名 */
    private String actorName()
    {
        SysUser u = getLoginUser().getUser();
        return u != null && u.getNickName() != null && !u.getNickName().isEmpty()
                ? u.getNickName() : getUsername();
    }
}
