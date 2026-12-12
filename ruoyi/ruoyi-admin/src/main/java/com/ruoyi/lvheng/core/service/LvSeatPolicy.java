package com.ruoyi.lvheng.core.service;

import com.ruoyi.common.utils.StringUtils;

/**
 * 授权席位判定。纯规则，不访问数据库，方便单测。
 *
 * 席位按「未删除且启用」的账号计。排序用 user_id 升序：
 * 第 1 到第 seats 个可以登录，之后的账号登录被拒。
 * admin（userId = 1，或用户名 admin）永远放行，避免把超级管理员关在门外。
 *
 * @author lvheng
 */
public final class LvSeatPolicy
{
    private LvSeatPolicy()
    {
    }

    /** 超级管理员：内置 userId=1，或用户名 admin（大小写不敏感） */
    public static boolean isAdminAccount(Long userId, String userName)
    {
        if (userId != null && userId.longValue() == 1L)
        {
            return true;
        }
        return StringUtils.isNotEmpty(userName) && "admin".equalsIgnoreCase(userName.trim());
    }

    /**
     * 这个账号能不能登录。
     *
     * @param rank 在启用账号里的名次（1 起，按 user_id 升序）；不在启用集合里则为 0
     */
    public static boolean admitsLogin(Long userId, String userName, int rank, int seats)
    {
        if (isAdminAccount(userId, userName))
        {
            return true;
        }
        if (seats < 1)
        {
            return false;
        }
        return rank >= 1 && rank <= seats;
    }

    /**
     * 新增账号，或把一个尚未占席位的账号改成启用时，是否拒绝。
     * 已经启用的账号再保存、以及 admin 本人，都不算新占席位。
     */
    public static boolean deniesNewSeat(int used, int seats, boolean adminAccount, boolean alreadyOccupying)
    {
        if (adminAccount || alreadyOccupying)
        {
            return false;
        }
        return used >= seats;
    }

    /** 新增 / 启用被拒时的提示（与原先拦截器文案一致） */
    public static String seatFullMessage(int used, int seats)
    {
        return "授权席位已满（已用 " + used + " / 上限 " + seats + "），请先停用不用的账号或导入新授权。";
    }

    /** 登录被拒时的提示 */
    public static String loginDeniedMessage(int used, int seats)
    {
        return "授权席位已满（已用 " + used + " / 上限 " + seats
                + "）。当前账号不在可登录席位内，无法登录。请联系管理员停用不用的账号，或导入新的授权文件。";
    }

    /** 去掉 context path 之后的路径，并去掉尾部斜杠 */
    public static String normalizePath(String path)
    {
        if (path == null)
        {
            return "";
        }
        String p = path.trim();
        if (p.length() > 1 && p.endsWith("/"))
        {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    /** POST /system/user：新增用户，一定新占一个席位 */
    public static boolean isCreateUser(String method, String path)
    {
        return "POST".equalsIgnoreCase(method) && "/system/user".equals(normalizePath(path));
    }

    /**
     * 可能把账号改成启用的入口。
     * 启用开关走的是 PUT /system/user/changeStatus，不能只认 PUT /system/user。
     */
    public static boolean isEnableUserPath(String method, String path)
    {
        if (!"PUT".equalsIgnoreCase(method))
        {
            return false;
        }
        String p = normalizePath(path);
        return "/system/user".equals(p) || "/system/user/changeStatus".equals(p);
    }
}
