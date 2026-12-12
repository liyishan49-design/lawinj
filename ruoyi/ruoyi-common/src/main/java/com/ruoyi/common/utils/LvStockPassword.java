package com.ruoyi.common.utils;

/**
 * 若依上游初始口令的 BCrypt 哈希。只比较哈希，不保存明文。
 * 打包安装不经过 deploy 脚本时，登录后仍要拦住这个口令。
 */
public final class LvStockPassword
{
    public static final String HASH = "$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2";

    private LvStockPassword()
    {
    }

    public static boolean isStock(String encodedPassword)
    {
        return encodedPassword != null && HASH.equals(encodedPassword);
    }
}
