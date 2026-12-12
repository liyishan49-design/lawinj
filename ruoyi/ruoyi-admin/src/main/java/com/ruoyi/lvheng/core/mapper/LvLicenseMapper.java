package com.ruoyi.lvheng.core.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.lvheng.core.domain.LvLicense;

/**
 * 软件授权 Mapper（单行表，id = 1）
 *
 * 注意：这里拼 SQL 一律用普通字符串常量连接，不要用 Java 文本块，
 * 文本块会裁掉行尾空格导致 SELECTid 之类的语法错误。
 *
 * @author lvheng
 */
public interface LvLicenseMapper
{
    @Select("SELECT id, customer, machine, seats, edition, features, issued, expire, "
            + "raw_text AS rawText, sig, create_time AS createTime, update_time AS updateTime "
            + "FROM lv_license WHERE id = 1")
    LvLicense selectOne();

    @Insert("INSERT INTO lv_license (id, customer, machine, seats, edition, features, issued, expire, "
            + "raw_text, sig, create_time, update_time) "
            + "VALUES (1, #{customer}, #{machine}, #{seats}, #{edition}, #{features}, #{issued}, #{expire}, "
            + "#{rawText}, #{sig}, #{createTime}, #{updateTime}) "
            + "ON DUPLICATE KEY UPDATE customer = VALUES(customer), machine = VALUES(machine), "
            + "seats = VALUES(seats), edition = VALUES(edition), features = VALUES(features), "
            + "issued = VALUES(issued), expire = VALUES(expire), raw_text = VALUES(raw_text), "
            + "sig = VALUES(sig), update_time = VALUES(update_time)")
    int upsert(LvLicense row);

    @Delete("DELETE FROM lv_license WHERE id = 1")
    int deleteOne();

    /** 已用席位：未删除且启用的账号数 */
    @Select("SELECT COUNT(*) FROM sys_user WHERE del_flag = '0' AND status = '0'")
    int countActiveUsers();

    /** 该账号当前是否占着一个席位（未删除且启用） */
    @Select("SELECT COUNT(*) FROM sys_user WHERE user_id = #{userId} AND del_flag = '0' AND status = '0'")
    int countActiveUser(@Param("userId") Long userId);

    /**
     * 启用账号里的名次（1 起，按 user_id 升序）。
     * 比它更早（user_id 更小）的启用账号都算在内，包含它自己。
     */
    @Select("SELECT COUNT(*) FROM sys_user WHERE del_flag = '0' AND status = '0' AND user_id <= #{userId}")
    int rankOfActiveUser(@Param("userId") Long userId);
}
