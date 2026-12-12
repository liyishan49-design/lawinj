package com.ruoyi.lvheng.calc.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvApprovalCc;

/**
 * 审批抄送 Mapper
 *
 * @author lvheng
 */
public interface LvApprovalCcMapper
{
    @Select("""
            SELECT c.id,c.approval_id AS approvalId,c.user_id AS userId,c.read_at AS readAt,
                   c.create_by AS createBy,c.create_time AS createTime,c.update_by AS updateBy,
                   c.update_time AS updateTime,u.user_name AS userName,u.nick_name AS nickName
            FROM lv_approval_cc c
            LEFT JOIN sys_user u ON u.user_id = c.user_id
            WHERE c.approval_id = #{approvalId} AND c.del_flag = '0'
            ORDER BY c.id
            """)
    List<LvApprovalCc> selectByApproval(@Param("approvalId") Long approvalId);

    @Select("""
            SELECT c.id,c.approval_id AS approvalId,c.user_id AS userId,c.read_at AS readAt
            FROM lv_approval_cc c
            WHERE c.id = #{id} AND c.user_id = #{userId} AND c.del_flag = '0'
            """)
    LvApprovalCc selectByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    @Select("""
            SELECT c.id,c.approval_id AS approvalId,c.user_id AS userId,c.read_at AS readAt
            FROM lv_approval_cc c
            WHERE c.approval_id = #{approvalId} AND c.user_id = #{userId} AND c.del_flag = '0'
            """)
    LvApprovalCc selectByApprovalAndUser(@Param("approvalId") Long approvalId, @Param("userId") Long userId);

    @Insert("""
            INSERT IGNORE INTO lv_approval_cc
                (approval_id,user_id,read_at,create_by,create_time,update_by,update_time)
            VALUES
                (#{approvalId},#{userId},#{readAt},#{createBy},#{createTime},#{updateBy},#{updateTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertCc(LvApprovalCc cc);

    @Update("""
            UPDATE lv_approval_cc
            SET read_at = #{readAt}, update_by = #{updateBy}, update_time = #{updateTime}
            WHERE id = #{id} AND user_id = #{userId} AND read_at IS NULL
            """)
    int markReadById(@Param("id") Long id, @Param("userId") Long userId,
            @Param("readAt") Date readAt, @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Update("""
            UPDATE lv_approval_cc
            SET read_at = #{readAt}, update_by = #{updateBy}, update_time = #{updateTime}
            WHERE approval_id = #{approvalId} AND user_id = #{userId} AND read_at IS NULL
            """)
    int markReadByApproval(@Param("approvalId") Long approvalId, @Param("userId") Long userId,
            @Param("readAt") Date readAt, @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);
}
