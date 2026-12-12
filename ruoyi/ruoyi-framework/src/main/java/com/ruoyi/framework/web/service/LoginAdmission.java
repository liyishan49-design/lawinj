package com.ruoyi.framework.web.service;

import com.ruoyi.common.core.domain.model.LoginUser;

/**
 * 登录凭证已经核对通过、签发 token 之前的准入。
 * 框架不依赖具体业务模块；律衡在 ruoyi-admin 里提供实现（席位校验）。
 * 拒绝时抛出带中文提示的运行时异常，由登录流程记失败日志后原样返回给前端。
 *
 * @author lvheng
 */
public interface LoginAdmission
{
    /**
     * @param loginUser 已通过密码校验的登录用户
     */
    void assertAdmitted(LoginUser loginUser);
}
