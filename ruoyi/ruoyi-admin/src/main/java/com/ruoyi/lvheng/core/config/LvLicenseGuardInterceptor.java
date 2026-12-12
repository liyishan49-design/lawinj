package com.ruoyi.lvheng.core.config;

import java.io.BufferedReader;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.filter.RepeatedlyRequestWrapper;
import com.ruoyi.lvheng.core.service.LvLicenseService;
import com.ruoyi.lvheng.core.service.LvSeatPolicy;
import com.ruoyi.lvheng.core.util.LvJson;
import com.ruoyi.lvheng.core.config.LvLoginAdmission;

/**
 * 软件授权护栏（注册到 /lv/** 与 /system/user/**）。
 *
 * 1. 只读模式：试用到期或授权过期后，只放行 GET/HEAD/OPTIONS，
 *    其余方法统一返回 HTTP 200 + {"code":403,"msg":"..."}；
 *    授权管理接口（导入/清除）必须放行，否则到期后无法自救。
 * 2. 席位校验：POST /system/user（新增用户），以及 PUT /system/user、
 *    PUT /system/user/changeStatus（把 status 改成 0，即启用）在会新占一个席位
 *    且已用席位 >= 上限时拦截。已经启用的账号再保存、admin 本人启用，不占新席位。
 *    登录是否放行不在这里（/login 不经过本拦截器），见 LvLoginAdmission。
 *
 * 请求体处理：项目自带 RepeatableFilter，application/json 请求会被包成
 * RepeatedlyRequestWrapper（可重复读）。安全过滤器可能再包一层，所以沿包装链
 * 找可重复读的那一层再读。读不到就按「不拦」处理（宁可少拦不要误拦）。
 *
 * @author lvheng
 */
@Component
public class LvLicenseGuardInterceptor implements HandlerInterceptor
{
    private static final String MSG_READONLY = "授权已到期，系统进入只读模式（数据仍可导出、查看）。请联系管理员导入新的授权文件。";

    private static final String PATH_LICENSE = "/lv/license";
    private static final String PATH_LICENSE_IMPORT = "/lv/license/import";

    @Autowired
    private LvLicenseService licenseService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception
    {
        String method = request.getMethod();
        String path = path(request);

        LvLicenseService.GuardState state = licenseService.guardState();

        // 1) 只读模式：只放行读请求 + 授权管理接口
        if (state.readonly)
        {
            if (HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method) || HttpMethod.OPTIONS.matches(method))
            {
                return true;
            }
            if (isLicenseAdminRequest(method, path))
            {
                return true;
            }
            // 导出类接口多为 POST（如 /system/user/export、/lv/case/export），只读模式下必须放行，
            // 否则与提示语「数据仍可导出、查看」矛盾
            if (isExportRequest(method, path))
            {
                return true;
            }
            return reject(response, MSG_READONLY);
        }

        // 2) 席位校验：新增用户 / 启用一个尚未占席位的用户。只读拦截保持在上面，不在这里放宽。
        if (deniesSeat(method, path, request, state))
        {
            return reject(response, LvSeatPolicy.seatFullMessage(state.used, state.seats));
        }
        return true;
    }

    /**
     * 这次写用户会不会新占一个席位并且已经满了。
     * 新增一律算新占；启用只在目标账号当前未启用时算新占。admin 启用自己不拦。
     */
    private boolean deniesSeat(String method, String path, HttpServletRequest request, LvLicenseService.GuardState state)
    {
        if (LvSeatPolicy.isCreateUser(method, path))
        {
            return LvSeatPolicy.deniesNewSeat(state.used, state.seats, false, false);
        }
        if (!LvSeatPolicy.isEnableUserPath(method, path))
        {
            return false;
        }
        Map<String, Object> body = readJson(request);
        if (body == null || !"0".equals(LvJson.str(body.get("status"))))
        {
            return false;
        }
        Long userId = LvJson.toLong(body.get("userId"));
        String userName = LvJson.str(body.get("userName"));
        boolean admin = LvSeatPolicy.isAdminAccount(userId, userName);
        boolean already = licenseService.occupiesSeat(userId);
        return LvSeatPolicy.deniesNewSeat(state.used, state.seats, admin, already);
    }

    /** 授权管理接口：POST /lv/license/import、DELETE /lv/license（到期后仍要能导入新授权） */
    private boolean isLicenseAdminRequest(String method, String path)
    {
        if (HttpMethod.POST.matches(method) && PATH_LICENSE_IMPORT.equals(path))
        {
            return true;
        }
        return HttpMethod.DELETE.matches(method) && PATH_LICENSE.equals(path);
    }

    /** 导出类请求：路径以 /export、/exportData、/download 结尾（只读模式下放行，数据可导出） */
    private boolean isExportRequest(String method, String path)
    {
        if (HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method) || HttpMethod.OPTIONS.matches(method))
        {
            return false;
        }
        return path.endsWith("/export") || path.endsWith("/exportData") || path.endsWith("/download");
    }

    /**
     * 读取 JSON 请求体。只有包装链上存在可重复读的请求时才读，避免把 @RequestBody 读空。
     * 读不到返回 null（调用方按「不拦」处理）。
     */
    private Map<String, Object> readJson(HttpServletRequest request)
    {
        String contentType = request.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("json"))
        {
            return null;
        }
        RepeatedlyRequestWrapper repeatable = findRepeatable(request);
        if (repeatable == null)
        {
            return null;
        }
        try
        {
            StringBuilder sb = new StringBuilder();
            BufferedReader reader = repeatable.getReader();
            char[] buf = new char[512];
            int n;
            while ((n = reader.read(buf)) != -1)
            {
                sb.append(buf, 0, n);
                if (sb.length() > 8192)
                {
                    break;
                }
            }
            return LvJson.toMap(sb.toString());
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** 沿 HttpServletRequestWrapper 链找到 RepeatedlyRequestWrapper */
    private RepeatedlyRequestWrapper findRepeatable(HttpServletRequest request)
    {
        ServletRequest cur = request;
        int guard = 0;
        while (cur != null && guard++ < 8)
        {
            if (cur instanceof RepeatedlyRequestWrapper)
            {
                return (RepeatedlyRequestWrapper) cur;
            }
            if (cur instanceof HttpServletRequestWrapper)
            {
                cur = ((HttpServletRequestWrapper) cur).getRequest();
                continue;
            }
            break;
        }
        return null;
    }

    /** 取请求路径（去掉 context path 与尾部斜杠） */
    private String path(HttpServletRequest request)
    {
        String p = request.getServletPath();
        if (p == null || p.isEmpty())
        {
            p = request.getRequestURI();
        }
        if (p == null)
        {
            return "";
        }
        if (p.length() > 1 && p.endsWith("/"))
        {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    /** 统一返回 HTTP 200 + {"code":403,"msg":...}（RuoYi 前端按 code 判断） */
    private boolean reject(HttpServletResponse response, String msg) throws Exception
    {
        AjaxResult body = AjaxResult.error(403, msg);
        response.setStatus(200);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(JSON.toJSONString(body));
        return false;
    }
}
