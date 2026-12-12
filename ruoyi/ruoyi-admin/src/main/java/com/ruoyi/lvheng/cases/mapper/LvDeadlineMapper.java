package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.cases.domain.LvDeadline;

/**
 * 案件期限 Mapper（归属校验通过 lv_case.user_id 完成）
 *
 * @author lvheng
 */
public interface LvDeadlineMapper
{
    @Select("""
            SELECT d.id,d.case_id AS caseId,d.label,d.assignee,d.deadline_type AS deadlineType,d.date,d.done,
                   d.reminder_days AS reminderDays,d.create_by AS createBy,d.create_time AS createTime,
                   d.update_by AS updateBy,d.update_time AS updateTime,d.remark,
                   c.name AS caseName,c.case_type AS caseType
            FROM lv_deadline d
            LEFT JOIN lv_case c ON c.id = d.case_id
            WHERE d.case_id = #{caseId} AND d.del_flag = '0'
            ORDER BY d.date ASC, d.id ASC
            """)
    List<LvDeadline> selectByCaseId(@Param("caseId") Long caseId);

    @Select("""
            SELECT d.id,d.case_id AS caseId,d.label,d.assignee,d.deadline_type AS deadlineType,d.date,d.done,
                   d.reminder_days AS reminderDays,d.create_by AS createBy,d.create_time AS createTime,
                   d.update_by AS updateBy,d.update_time AS updateTime,d.remark
            FROM lv_deadline d
            WHERE d.id = #{id} AND d.del_flag = '0'
            """)
    LvDeadline selectDeadlineById(@Param("id") Long id);

    /** 未来 N 天内到期的未完成期限（按日期升序，带案件名）。userId 为空则不按承办人收窄。 */
    @Select("<script>" + """
            SELECT d.id,d.case_id AS caseId,d.label,d.assignee,d.deadline_type AS deadlineType,d.date,d.done,
                   d.reminder_days AS reminderDays,d.create_by AS createBy,d.create_time AS createTime,
                   d.update_by AS updateBy,d.update_time AS updateTime,d.remark,
                   c.name AS caseName,c.case_type AS caseType
            FROM lv_deadline d
            JOIN lv_case c ON c.id = d.case_id
            WHERE c.del_flag = '0'
              <if test="userId != null"> AND c.user_id = #{userId} </if>
              AND d.del_flag = '0'
              AND d.done = 0
              AND d.date IS NOT NULL
              AND d.date >= CURDATE()
              AND d.date &lt;= DATE_ADD(CURDATE(), INTERVAL #{days} DAY)
            ORDER BY d.date ASC, d.id ASC
            </script>""")
    List<LvDeadline> selectUpcoming(@Param("userId") Long userId, @Param("days") Integer days);

    @Insert("""
            INSERT INTO lv_deadline
                (case_id,label,assignee,deadline_type,date,done,reminder_days,create_by,create_time,update_by,update_time,remark)
            VALUES
                (#{caseId},#{label},#{assignee},#{deadlineType},#{date},#{done},#{reminderDays},#{createBy},#{createTime},
                 #{updateBy},#{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertDeadline(LvDeadline deadline);

    @Update("<script>" + """
            UPDATE lv_deadline
            <set>
                <if test="label != null">label = #{label},</if>
                <if test="assignee != null">assignee = #{assignee},</if>
                <if test="deadlineType != null">deadline_type = #{deadlineType},</if>
                <if test="date != null">date = #{date},</if>
                <if test="done != null">done = #{done},</if>
                <if test="reminderDays != null">reminder_days = #{reminderDays},</if>
                <if test="remark != null">remark = #{remark},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE id = #{id}
            </script>""")
    int updateDeadline(LvDeadline deadline);

    @Update("UPDATE lv_deadline SET del_flag = '1' WHERE id = #{id} AND del_flag = '0'")
    int deleteDeadline(@Param("id") Long id);

    @Update("UPDATE lv_deadline SET del_flag = '1' WHERE case_id = #{caseId} AND del_flag = '0'")
    int deleteByCaseId(@Param("caseId") Long caseId);
}
