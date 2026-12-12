package com.ruoyi.framework.config;

import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * 口令为空时强制关掉 Druid 监控台。
 * application-druid.yml 允许 LVHENG_DRUID_PASSWORD 缺省，这样未注入环境变量也能启动；
 * 但监控台绝不能带着空口令打开。本处理器在自动配置之前写入最高优先级，覆盖 enabled=true。
 */
public class LvDruidConsoleGuard implements EnvironmentPostProcessor
{
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application)
    {
        String password = environment.getProperty("LVHENG_DRUID_PASSWORD");
        if (password != null && !password.isBlank())
        {
            return;
        }
        Map<String, Object> forced = new HashMap<>();
        forced.put("spring.datasource.druid.statViewServlet.enabled", "false");
        environment.getPropertySources().addFirst(new MapPropertySource("lvhengDruidConsoleGuard", forced));
    }
}
