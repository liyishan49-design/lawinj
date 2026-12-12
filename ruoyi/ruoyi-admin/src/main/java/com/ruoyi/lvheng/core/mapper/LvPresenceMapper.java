package com.ruoyi.lvheng.core.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.core.domain.LvPresence;

/**
 * 成员在岗状态 Mapper
 *
 * @author lvheng
 */
public interface LvPresenceMapper
{
    @Select("""
            SELECT p.id,p.user_id AS userId,p.state,p.source,p.note,p.until,p.is_public AS isPublic,
                   p.last_ping AS lastPing,p.create_by AS createBy,p.create_time AS createTime,
                   p.update_by AS updateBy,p.update_time AS updateTime,
                   u.nick_name AS userName,u.dept_id AS deptId,d.dept_name AS deptName
            FROM lv_presence p
            LEFT JOIN sys_user u ON u.user_id = p.user_id
            LEFT JOIN sys_dept d ON d.dept_id = u.dept_id
            WHERE p.user_id = #{userId}
            """)
    LvPresence selectByUser(@Param("userId") Long userId);

    /** 看板：所有启用账号（left join 状态，没有记录的按未上报处理） */
    @Select("""
            SELECT p.id,p.user_id AS userId,p.state,p.source,p.note,p.until,p.is_public AS isPublic,
                   p.last_ping AS lastPing,p.update_time AS updateTime,
                   u.nick_name AS userName,u.dept_id AS deptId,d.dept_name AS deptName
            FROM sys_user u
            LEFT JOIN lv_presence p ON p.user_id = u.user_id
            LEFT JOIN sys_dept d ON d.dept_id = u.dept_id
            WHERE u.status = '0' AND u.del_flag = '0'
            ORDER BY d.order_num, u.user_id
            """)
    List<LvPresence> selectBoard();

    @Insert("""
            INSERT INTO lv_presence (user_id,state,source,note,until,is_public,last_ping,create_by,create_time,update_by,update_time)
            VALUES (#{userId},#{state},#{source},#{note},#{until},#{isPublic},#{lastPing},#{createBy},#{createTime},#{updateBy},#{updateTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(LvPresence row);

    @Update("""
            <script>
            UPDATE lv_presence
            <set>
                <if test="state != null">state = #{state},</if>
                <if test="source != null">source = #{source},</if>
                <if test="note != null">note = #{note},</if>
                until = #{until},
                <if test="isPublic != null">is_public = #{isPublic},</if>
                <if test="lastPing != null">last_ping = #{lastPing},</if>
                <if test="updateBy != null">update_by = #{updateBy},</if>
                update_time = #{updateTime}
            </set>
            WHERE user_id = #{userId}
            </script>
            """)
    int update(LvPresence row);

    @Delete("DELETE FROM lv_presence WHERE user_id = #{userId}")
    int deleteByUser(@Param("userId") Long userId);
}
