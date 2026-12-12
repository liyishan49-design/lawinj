package com.ruoyi.lvheng.core.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import com.ruoyi.lvheng.core.config.LvLicenseGuardInterceptor;
import com.ruoyi.lvheng.core.config.LvWriteGuardInterceptor;

/**
 * 把律衡写操作护栏挂到 /lv/** 上。
 */
@Configuration
public class LvWebConfig implements WebMvcConfigurer
{
    @Autowired
    private LvWriteGuardInterceptor lvWriteGuardInterceptor;

    @Autowired
    private LvLicenseGuardInterceptor lvLicenseGuardInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry)
    {
        registry.addInterceptor(lvWriteGuardInterceptor).addPathPatterns("/lv/**");
        // 授权护栏：只读模式拦截写操作；/system/user 上做席位校验
        registry.addInterceptor(lvLicenseGuardInterceptor).addPathPatterns("/lv/**", "/system/user", "/system/user/**");
    }
}
