package com.ruoyi.lvheng.core.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.lvheng.core.domain.LvAuditLog;

/**
 * 操作审计日志 Mapper（按时间倒序，支持操作人/模块筛选）
 *
 * @author lvheng
 */
public interface LvAuditLogMapper
{
    @Select("<script>" + """
            SELECT a.id,a.user_id AS userId,a.action,a.target,a.result,a.ip,a.create_time AS createTime,
                   u.user_name AS userName
            FROM lv_audit_log a
            LEFT JOIN sys_user u ON u.user_id = a.user_id
            <where>
                <if test="user != null and user != ''">
                    AND (u.user_name LIKE CONCAT('%',#{user},'%') OR CAST(a.user_id AS CHAR) LIKE CONCAT('%',#{user},'%'))
                </if>
                <if test="module != null and module != ''">
                    AND (a.action LIKE CONCAT('%',#{module},'%') OR a.target LIKE CONCAT('%',#{module},'%'))
                </if>
            </where>
            ORDER BY a.create_time DESC, a.id DESC
            </script>""")
    List<LvAuditLog> selectAuditList(@Param("user") String user, @Param("module") String module);

    @Insert("""
            INSERT INTO lv_audit_log (user_id,action,target,result,ip,create_time)
            VALUES (#{userId},#{action},#{target},#{result},#{ip},#{createTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertAuditLog(LvAuditLog log);
}
