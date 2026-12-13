package com.ruoyi.lvheng.core.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 把律衡写操作护栏挂到 /lv/** 上。
 * 只读角色（viewer）不能改业务数据；其余账号不受限。
 */
@Configuration
public class LvWebConfig implements WebMvcConfigurer
{
    @Autowired
    private LvWriteGuardInterceptor lvWriteGuardInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry)
    {
        registry.addInterceptor(lvWriteGuardInterceptor).addPathPatterns("/lv/**");
    }
}
