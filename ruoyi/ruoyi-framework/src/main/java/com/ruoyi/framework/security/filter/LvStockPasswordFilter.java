package com.ruoyi.framework.security.filter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import com.ruoyi.common.core.domain.model.LoginUser;

/**
 * 密码仍是若依初始哈希时，只放行改密和登录壳需要的接口。
 * 部署脚本没跑过的安装包也会走到这里。
 */
@Component
public class LvStockPasswordFilter extends OncePerRequestFilter
{
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser)
        {
            if (loginUser.isMustChangePassword() && !allowed(request))
            {
                response.setStatus(HttpServletResponse.SC_OK);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":403,\"msg\":\"初始密码未修改，请先修改密码后再使用系统\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean allowed(HttpServletRequest request)
    {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri.startsWith(context))
        {
            uri = uri.substring(context.length());
        }
        if (uri.startsWith("/prod-api"))
        {
            uri = uri.substring("/prod-api".length());
        }
        else if (uri.startsWith("/dev-api"))
        {
            uri = uri.substring("/dev-api".length());
        }
        if (uri.isEmpty())
        {
            uri = "/";
        }
        return "/getInfo".equals(uri)
                || "/getRouters".equals(uri)
                || "/logout".equals(uri)
                || "/login".equals(uri)
                || "/captchaImage".equals(uri)
                || "/health".equals(uri)
                || "/system/user/profile".equals(uri)
                || "/system/user/profile/updatePwd".equals(uri);
    }
}
