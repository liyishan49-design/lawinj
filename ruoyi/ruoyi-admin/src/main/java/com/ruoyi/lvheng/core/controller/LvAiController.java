package com.ruoyi.lvheng.core.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.core.domain.LvAiCall;
import com.ruoyi.lvheng.core.mapper.LvAiCallMapper;
import com.ruoyi.lvheng.core.util.LvJson;
import com.ruoyi.lvheng.core.service.LvAiService;

/**
 * AI 网关接口（本阶段只做用量统计与调用记录写入，不做真实模型转发）
 * POST /lv/ai/log           记录一次调用（module/tokens/cost/latency/ok → lv_ai_call）
 * GET  /lv/ai/usage         本人今日/本周用量汇总
 * GET  /lv/ai/usage/admin   全所用量汇总 + 每人明细
 * PUT  /lv/ai/config        配置占位（校验参数，本期不保存密钥）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/ai")
public class LvAiController extends BaseController
{
    @Autowired
    private LvAiCallMapper aiCallMapper;

    @Autowired
    private com.ruoyi.lvheng.core.service.LvAiService aiService;

    /** 记录一次 AI 调用 */
    @PostMapping("/log")
    public AjaxResult log(@RequestBody Map<String, Object> body)
    {
        LvAiCall call = new LvAiCall();
        call.setUserId(getUserId());
        String module = LvJson.str(body.get("module"));
        call.setModule(module != null ? module : "unknown");
        call.setInputChars(LvJson.toInt(first(body, "inputChars", "input_chars")));
        call.setPromptTokens(LvJson.toInt(first(body, "promptTokens", "tokensIn", "tokens_in")));
        call.setOutputTokens(LvJson.toInt(first(body, "outputTokens", "tokensOut", "tokens_out")));
        BigDecimal cost = LvJson.toDecimal(body.get("cost"));
        call.setCost(cost != null ? cost : BigDecimal.ZERO);
        call.setLatencyMs(LvJson.toInt(first(body, "latencyMs", "latency")));
        Object ok = body.get("ok");
        String status = LvJson.str(body.get("status"));
        if (ok instanceof Boolean)
        {
            call.setStatus(((Boolean) ok) ? "success" : "fail");
        }
        else if (status != null)
        {
            call.setStatus(status);
        }
        else
        {
            call.setStatus("success");
        }
        call.setCreateTime(new Date());
        aiCallMapper.insertAiCall(call);
        return AjaxResult.success("调用记录已保存", call);
    }

    /** 本人用量：今日 + 本周 */
    @GetMapping("/usage")
    public AjaxResult usage()
    {
        LocalDate today = LocalDate.now();
        Date todayStart = startOfDay(today);
        Date tomorrowStart = startOfDay(today.plusDays(1));
        Date weekStart = startOfDay(today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)));
        Long userId = getUserId();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", normalize(aiCallMapper.selectUsageSummary(userId, todayStart, tomorrowStart)));
        data.put("week", normalize(aiCallMapper.selectUsageSummary(userId, weekStart, tomorrowStart)));
        return AjaxResult.success(data);
    }

    /** 全所用量汇总 + 每人明细（管理员视角，权限注解待补） */
    @GetMapping("/usage/admin")
    public AjaxResult usageAdmin()
    {
        LocalDate today = LocalDate.now();
        Date todayStart = startOfDay(today);
        Date tomorrowStart = startOfDay(today.plusDays(1));
        Date weekStart = startOfDay(today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", normalize(aiCallMapper.selectUsageSummary(null, todayStart, tomorrowStart)));
        data.put("week", normalize(aiCallMapper.selectUsageSummary(null, weekStart, tomorrowStart)));
        data.put("users", aiCallMapper.selectUsageByUser(weekStart, tomorrowStart));
        return AjaxResult.success(data);
    }

    /** 配置占位：仅校验参数，不落库、不回传密钥 */
    @PutMapping("/config")
    public AjaxResult config(@RequestBody Map<String, Object> body)
    {
        if (body == null || body.isEmpty())
        {
            return AjaxResult.error("配置参数不能为空");
        }
        String model = LvJson.str(body.get("model"));
        if (model == null)
        {
            return AjaxResult.error("缺少 model 参数");
        }
        Map<String, Object> echo = new LinkedHashMap<>();
        echo.put("model", model);
        echo.put("rateLimitPerDay", body.get("rateLimitPerDay"));
        echo.put("note", "AI 网关下一阶段接入：本期仅占位校验，密钥将存服务端配置，前端不回传明文");
        return AjaxResult.success("AI 网关下一阶段接入", echo);
    }

    /** 我的额度：今日已用 / 上限 / 是否已配置 Key */
    @GetMapping("/quota")
    public AjaxResult quota()
    {
        return AjaxResult.success(aiService.quota(getUserId()));
    }

    /**
     * 对话（服务端持有 Key，按人限次）
     * body: {module, system, prompt, messages?}
     */
    @PostMapping("/chat")
    public AjaxResult chat(@RequestBody Map<String, Object> body)
    {
        if (body == null)
        {
            return AjaxResult.error("请求体不能为空");
        }
        String module = LvJson.str(body.get("module"));
        String system = LvJson.str(body.get("system"));
        String prompt = LvJson.str(body.get("prompt"));
        if (prompt == null || prompt.isBlank())
        {
            Object msgs = body.get("messages");
            if (msgs != null)
            {
                prompt = LvJson.str(msgs);
            }
        }
        if (prompt == null || prompt.isBlank())
        {
            return AjaxResult.error("prompt 不能为空");
        }
        Map<String, Object> r = aiService.chat(getUserId(), module, system, prompt);
        return Boolean.TRUE.equals(r.get("ok")) ? AjaxResult.success(r) : AjaxResult.error(String.valueOf(r.get("msg"))).put("data", r);
    }

    /** 连通性自检：发一句最短的请求确认 Key 可用 */
    @PostMapping("/test")
    public AjaxResult test()
    {
        Map<String, Object> r = aiService.chat(getUserId(), "selftest", null, "只回答两个字：可以");
        return Boolean.TRUE.equals(r.get("ok")) ? AjaxResult.success(r) : AjaxResult.error(String.valueOf(r.get("msg"))).put("data", r);
    }

    /** 取 Map 中任意一个存在的键（兼容前后端驼峰/下划线差异） */
    private Object first(Map<String, Object> body, String... keys)
    {
        for (String key : keys)
        {
            if (body.containsKey(key))
            {
                return body.get(key);
            }
        }
        return null;
    }

    /** 汇总结果统一转成固定键（MyBatis 返回 Map 的键大小写依赖驱动） */
    private Map<String, Object> normalize(Map<String, Object> summary)
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("calls", number(summary, "calls"));
        data.put("tokensIn", number(summary, "tokensIn"));
        data.put("tokensOut", number(summary, "tokensOut"));
        data.put("cost", decimal(summary, "cost"));
        data.put("fails", number(summary, "fails"));
        return data;
    }

    private Object find(Map<String, Object> map, String key)
    {
        if (map == null)
        {
            return null;
        }
        for (Map.Entry<String, Object> entry : map.entrySet())
        {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key))
            {
                return entry.getValue();
            }
        }
        return null;
    }

    private long number(Map<String, Object> map, String key)
    {
        Long value = LvJson.toLong(find(map, key));
        return value == null ? 0L : value;
    }

    private BigDecimal decimal(Map<String, Object> map, String key)
    {
        BigDecimal value = LvJson.toDecimal(find(map, key));
        return value == null ? BigDecimal.ZERO : value;
    }

    private Date startOfDay(LocalDate day)
    {
        return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
