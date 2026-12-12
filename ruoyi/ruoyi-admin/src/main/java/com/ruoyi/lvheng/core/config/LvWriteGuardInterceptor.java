package com.ruoyi.lvheng.core.config;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysRole;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.framework.web.service.TokenService;

/**
 * 律衡业务接口的写操作护栏。
 *
 * 只读角色（role_key = viewer）不允许调用 /lv/** 的 POST/PUT/DELETE，
 * 统一返回 403，避免「前端藏了按钮、后端照样能写」的越权。
 * 其余角色放行。
 */
@Component
public class LvWriteGuardInterceptor implements HandlerInterceptor
{
    private static final String VIEWER = "viewer";

    @Autowired
    private TokenService tokenService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception
    {
        String method = request.getMethod();
        if (HttpMethod.GET.matches(method) || HttpMethod.OPTIONS.matches(method) || HttpMethod.HEAD.matches(method))
        {
            return true;
        }
        LoginUser loginUser = tokenService.getLoginUser(request);
        if (loginUser == null || loginUser.getUser() == null)
        {
            // 未登录：交给后续鉴权链处理
            return true;
        }
        boolean readOnly = false;
        List<SysRole> roles = loginUser.getUser().getRoles();
        if (roles != null)
        {
            for (SysRole role : roles)
            {
                if (role != null && role.getRoleKey() != null && VIEWER.equalsIgnoreCase(role.getRoleKey().trim()))
                {
                    readOnly = true;
                    break;
                }
            }
        }
        if (!readOnly)
        {
            return true;
        }
        AjaxResult body = AjaxResult.error(403, "只读账号不能修改数据（如有需要请联系所里管理员调整角色）");
        response.setStatus(200);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSON.toJSONString(body));
        return false;
    }
}
