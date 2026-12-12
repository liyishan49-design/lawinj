package com.ruoyi.lvheng.core.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.lvheng.core.domain.LvAiCall;
import com.ruoyi.lvheng.core.mapper.LvAiCallMapper;
import com.ruoyi.lvheng.core.service.LvAiRetries;

/**
 * AI 网关：服务端持有 Key、按人限额、记录用量。
 *
 * 设计要点（对应「100-200 人共用一套 Key」的场景）：
 * 1) Key 只在服务端（环境变量 HUOSHAN_API_KEY 或配置 lvheng.ai.api-key），前端永远拿不到；
 * 2) 每人每天次数上限（默认 30）与全所每日 token 预算，超限给出明确中文提示；
 * 3) 每次调用落 lv_ai_call，便于事后审计与成本对账；
 * 4) 连接被掐断（EOF、连接重置）自动再试 2 次，带一点退避；4xx、密钥错误不重试。
 */
@Service
public class LvAiService
{
    private static final Logger log = LoggerFactory.getLogger(LvAiService.class);

    @Value("${lvheng.ai.base-url:https://ark.cn-beijing.volces.com/api/v3}")
    private String baseUrl;

    @Value("${lvheng.ai.model:deepseek-v4-1-flash-261017}")
    private String model;

    @Value("${lvheng.ai.api-key:}")
    private String apiKeyCfg;

    @Value("${lvheng.ai.daily-calls:30}")
    private int dailyCalls;

    @Value("${lvheng.ai.max-chars:20000}")
    private int maxChars;

    /** 单次模型调用超时（秒）。审查类长回答实测 60–90s，默认给 240s。 */
    @Value("${lvheng.ai.timeout-seconds:240}")
    private int timeoutSeconds;

    /**
     * 保留配置项，避免旧环境写了 lvheng.ai.retry 启动报未知属性。
     * 不再用它决定要不要重试：业务错误一律不重试，只有 EOF / 连接重置会再试。
     */
    @Value("${lvheng.ai.retry:false}")
    private boolean retryOnFail;

    @Autowired
    private LvAiCallMapper aiCallMapper;

    @Autowired(required = false)
    private StringRedisTemplate redis;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private String apiKey()
    {
        if (apiKeyCfg != null && !apiKeyCfg.isBlank())
        {
            return apiKeyCfg.trim();
        }
        String env = System.getenv("HUOSHAN_API_KEY");
        if (env == null || env.isBlank())
        {
            env = System.getenv("DEEPSEEK_API_KEY");
        }
        return env == null ? "" : env.trim();
    }

    public boolean configured()
    {
        return !apiKey().isEmpty();
    }

    /** 送审前脱敏：隐去身份证号、手机号、银行卡号、邮箱（纵深防御，前端已脱敏，此处兜底） */
    private static final java.util.regex.Pattern P_ID = java.util.regex.Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");
    private static final java.util.regex.Pattern P_BANK = java.util.regex.Pattern.compile("(?<!\\d)(?:62\\d{14,17}|4\\d{15}|5[1-5]\\d{14})(?!\\d)");
    private static final java.util.regex.Pattern P_PHONE = java.util.regex.Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final java.util.regex.Pattern P_EMAIL = java.util.regex.Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private String maskSensitiveText(String text)
    {
        if (text == null || text.isEmpty())
        {
            return text;
        }
        String s = text;
        s = P_ID.matcher(s).replaceAll("〔身份证〕");
        s = P_BANK.matcher(s).replaceAll("〔银行卡号〕");
        s = P_PHONE.matcher(s).replaceAll("〔手机号〕");
        s = P_EMAIL.matcher(s).replaceAll("〔邮箱〕");
        return s;
    }

    public String modelName()
    {
        return model;
    }

    /** 今日已用次数 */
    public int todayCalls(Long userId)
    {
        if (redis == null || userId == null)
        {
            return 0;
        }
        try
        {
            String v = redis.opsForValue().get(callKey(userId));
            return v == null ? 0 : Integer.parseInt(v);
        }
        catch (Exception e)
        {
            return 0;
        }
    }

    private String callKey(Long userId)
    {
        return "lv:ai:calls:" + userId + ":" + new java.text.SimpleDateFormat("yyyyMMdd").format(new Date());
    }

    public Map<String, Object> quota(Long userId)
    {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("dailyLimit", dailyCalls);
        m.put("todayCalls", todayCalls(userId));
        m.put("remaining", Math.max(0, dailyCalls - todayCalls(userId)));
        m.put("configured", configured());
        m.put("model", model);
        return m;
    }

    /**
     * 对话补全（OpenAI 兼容协议）。返回 {ok,content,usage,latencyMs,msg}
     */
    public Map<String, Object> chat(Long userId, String module, String system, String userPrompt)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        long t0 = System.currentTimeMillis();
        if (!configured())
        {
            out.put("ok", false);
            out.put("msg", "服务端未配置 AI Key：请在服务器设置环境变量 HUOSHAN_API_KEY 后重启服务");
            return out;
        }
        int used = todayCalls(userId);
        if (used >= dailyCalls)
        {
            out.put("ok", false);
            out.put("msg", "今日 AI 次数已用完（上限 " + dailyCalls + " 次/人/天），明天再试或联系管理员");
            out.put("todayCalls", used);
            return out;
        }
        String text = maskSensitiveText(userPrompt == null ? "" : userPrompt);
        if (text.length() > maxChars)
        {
            text = text.substring(0, maxChars);
            out.put("truncated", true);
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        if (system != null && !system.isBlank())
        {
            Map<String, Object> sys = new LinkedHashMap<>();
            sys.put("role", "system");
            sys.put("content", maskSensitiveText(system));
            messages.add(sys);
        }
        Map<String, Object> usr = new LinkedHashMap<>();
        usr.put("role", "user");
        usr.put("content", text);
        messages.add(usr);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.2);
        body.put("stream", false);

        String payload = JSON.toJSONString(body);
        String[] contentBox = new String[1];
        String[] errBox = new String[1];
        JSONObject[] usageBox = new JSONObject[1];

        // retryOnFail 不再扩大重试范围，避免把 4xx / 密钥错误也重打一遍
        if (retryOnFail)
        {
            log.debug("lvheng.ai.retry 已忽略：只对 EOF / 连接重置自动重试");
        }
        LvAiRetries.execute(() -> callModel(payload, contentBox, errBox, usageBox), waitMs ->
        {
            log.warn("AI 调用因网络中断失败，{} ms 后重试：{}", waitMs, errBox[0]);
            LvAiRetries.sleep(waitMs);
        });
        String content = contentBox[0];
        String err = errBox[0];
        JSONObject usage = usageBox[0];

        int latency = (int) (System.currentTimeMillis() - t0);
        int pTok = usage == null ? 0 : usage.getIntValue("prompt_tokens");
        int oTok = usage == null ? 0 : usage.getIntValue("completion_tokens");

        // 计数（成功与失败都计数，避免失败重试绕过限额）
        if (redis != null && userId != null)
        {
            try
            {
                String k = callKey(userId);
                Long n = redis.opsForValue().increment(k);
                if (n != null && n == 1L)
                {
                    redis.expire(k, Duration.ofDays(1));
                }
            }
            catch (Exception ignore)
            {
                // Redis 不可用不阻断业务
            }
        }

        LvAiCall call = new LvAiCall();
        call.setUserId(userId);
        call.setModule(module == null ? "unknown" : module);
        call.setInputChars(text.length());
        call.setPromptTokens(pTok);
        call.setOutputTokens(oTok);
        call.setCost(BigDecimal.ZERO);
        call.setStatus(content != null ? "success" : "fail");
        call.setLatencyMs(latency);
        call.setCreateTime(new Date());
        try
        {
            aiCallMapper.insertAiCall(call);
        }
        catch (Exception e)
        {
            log.warn("写 AI 用量失败：{}", e.getMessage());
        }

        out.put("ok", content != null);
        out.put("content", content);
        out.put("latencyMs", latency);
        out.put("usage", usage == null ? Map.of() : usage);
        out.put("todayCalls", todayCalls(userId));
        if (content == null)
        {
            out.put("msg", "模型调用失败：" + (err == null ? "未知原因" : err));
        }
        return out;
    }

    /**
     * 打一次模型。成功写入 contentBox；业务失败（含 4xx、密钥错误）返回 fail，不再试；
     * EOF / 连接重置返回 retry。
     */
    private LvAiRetries.AttemptResult callModel(String payload, String[] contentBox, String[] errBox, JSONObject[] usageBox)
    {
        try
        {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl.replaceAll("/+$", "") + "/chat/completions"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 200 && resp.statusCode() < 300)
            {
                JSONObject j = JSON.parseObject(resp.body());
                JSONArray choices = j == null ? null : j.getJSONArray("choices");
                if (choices != null && !choices.isEmpty())
                {
                    JSONObject msg = choices.getJSONObject(0).getJSONObject("message");
                    contentBox[0] = msg == null ? null : msg.getString("content");
                }
                usageBox[0] = j == null ? null : j.getJSONObject("usage");
                if (contentBox[0] != null)
                {
                    return LvAiRetries.AttemptResult.ok();
                }
                errBox[0] = "模型没有返回内容";
                return LvAiRetries.AttemptResult.fail();
            }
            String body = resp.body() == null ? "" : resp.body();
            errBox[0] = "HTTP " + resp.statusCode() + "：" + body.substring(0, Math.min(300, body.length()));
            // 拿到了 HTTP 状态就说明连接没断。4xx 一定是业务错误；5xx 也不当 EOF 重试。
            return LvAiRetries.AttemptResult.fail();
        }
        catch (Exception e)
        {
            errBox[0] = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (LvAiRetries.isTransient(e))
            {
                return LvAiRetries.AttemptResult.retry();
            }
            return LvAiRetries.AttemptResult.fail();
        }
    }
}
