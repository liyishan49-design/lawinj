package com.ruoyi.lvheng.core.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.framework.web.service.LoginAdmission;
import com.ruoyi.lvheng.core.service.LvLicenseService;

/**
 * 登录准入：试用 / 授权席位超出的账号不发 token。admin 在 {@link LvLicenseService} 里放行。
 *
 * @author lvheng
 */
@Component
public class LvLoginAdmission implements LoginAdmission
{
    @Autowired
    private LvLicenseService licenseService;

    @Override
    public void assertAdmitted(LoginUser loginUser)
    {
        if (loginUser == null)
        {
            return;
        }
        String userName = loginUser.getUser() == null ? null : loginUser.getUser().getUserName();
        licenseService.assertLoginAllowed(loginUser.getUserId(), userName);
    }
}
