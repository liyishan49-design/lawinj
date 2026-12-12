package com.ruoyi.lvheng.core.controller;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.lvheng.core.service.LvAiService;

/**
 * 健康检查（反向代理、安装脚本、监控探活）。
 * GET /health 在 SecurityConfig 里 permitAll，不经过登录，也不经过授权拦截器。
 * 响应只有组件状态和版本号，不包含密钥、连接串、异常原文或任何业务数据。
 *
 * @author lvheng
 */
@RestController
public class LvHealthController
{
    @Autowired
    private DataSource dataSource;

    @Autowired(required = false)
    private StringRedisTemplate redis;

    @Autowired(required = false)
    private LvAiService aiService;

    @Value("${ruoyi.version:unknown}")
    private String version;

    @GetMapping("/health")
    public ResponseEntity<AjaxResult> health()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        boolean ok = true;

        try (Connection c = dataSource.getConnection())
        {
            boolean valid = c.isValid(2);
            data.put("db", valid ? "up" : "down");
            if (!valid)
            {
                ok = false;
            }
        }
        catch (Exception e)
        {
            data.put("db", "down");
            ok = false;
        }

        if (redis != null)
        {
            try
            {
                redis.opsForValue().get("lvheng:health");
                data.put("redis", "up");
            }
            catch (Exception e)
            {
                data.put("redis", "down");
                ok = false;
            }
        }
        else
        {
            data.put("redis", "unconfigured");
            ok = false;
        }

        // 只报配置态，不调用模型，也不回显 Key。
        data.put("ai", aiService != null && aiService.configured() ? "configured" : "not-configured");
        data.put("status", ok ? "up" : "down");
        data.put("version", version == null || version.isEmpty() ? "unknown" : version);
        data.put("ok", ok);

        AjaxResult body = ok
            ? AjaxResult.success(data)
            : new AjaxResult(503, "degraded", data);
        return ResponseEntity.status(ok ? 200 : 503).body(body);
    }
}
