package com.ruoyi.lvheng.calc.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvApproval;

/**
 * 审批单 Mapper
 * 列表按「盒子」区分：box=1 待我审批 / 2 我发起的 / 3 抄送我的 / 4 我已处理。
 *
 * @author lvheng
 */
public interface LvApprovalMapper
{
    String BASE_COLUMNS = """
            a.id,a.type_code AS typeCode,a.title,a.applicant_id AS applicantId,
            a.applicant_dept_id AS applicantDeptId,a.biz_module AS bizModule,a.biz_id AS bizId,
            a.form_data AS formData,a.status,a.current_node AS currentNode,a.urgent,
            a.finish_time AS finishTime,a.summary,a.create_by AS createBy,a.create_time AS createTime,
            a.update_by AS updateBy,a.update_time AS updateTime,
            t.name AS typeName,t.group_code AS groupCode,u.nick_name AS applicantName,d.dept_name AS deptName
            """;

    @Select("<script>SELECT " + BASE_COLUMNS + """
            FROM lv_approval a
            LEFT JOIN lv_approval_type t ON t.code = a.type_code
            LEFT JOIN sys_user u ON u.user_id = a.applicant_id
            LEFT JOIN sys_dept d ON d.dept_id = a.applicant_dept_id
            <where>
                AND a.del_flag = '0'
                <choose>
                    <when test="box == 1">
                        AND a.status = 'running'
                        AND EXISTS (SELECT 1 FROM lv_approval_node n
                                    WHERE n.approval_id = a.id
                                      AND n.del_flag = '0'
                                      AND n.`action` = 'pending' AND n.seq = a.current_node
                                      AND (n.approver_id = #{userId}
                                           OR EXISTS (SELECT 1 FROM lv_approval_delegate dl
                                                      WHERE dl.user_id = n.approver_id AND dl.delegate_id = #{userId}
                                                        AND dl.del_flag = '0'
                                                        AND dl.enabled = 1 AND dl.status = 'accepted'
                                                        AND CURDATE() BETWEEN dl.start_date AND dl.end_date
                                                        AND (dl.type_scope IS NULL OR dl.type_scope = ''
                                                             OR FIND_IN_SET(a.type_code, dl.type_scope) > 0))))
                    </when>
                    <when test="box == 3">
                        AND EXISTS (SELECT 1 FROM lv_approval_cc c
                                    WHERE c.approval_id = a.id AND c.del_flag = '0' AND c.user_id = #{userId})
                    </when>
                    <when test="box == 4">
                        AND EXISTS (SELECT 1 FROM lv_approval_node n2
                                    WHERE n2.approval_id = a.id
                                      AND n2.del_flag = '0'
                                      AND (n2.approver_id = #{userId} OR n2.acted_by = #{userId})
                                      AND n2.`action` IN ('approved','rejected','transferred'))
                    </when>
                    <otherwise>
                        AND a.applicant_id = #{userId}
                    </otherwise>
                </choose>
                <if test="typeCode != null and typeCode != ''"> AND a.type_code = #{typeCode} </if>
                <if test="status != null and status != ''"> AND a.status = #{status} </if>
            </where>
            <choose>
                <when test="box == 1"> ORDER BY a.urgent DESC, a.create_time ASC, a.id ASC </when>
                <otherwise> ORDER BY a.create_time DESC, a.id DESC </otherwise>
            </choose>
            </script>""")
    List<LvApproval> selectApprovalList(@Param("userId") Long userId, @Param("box") int box,
            @Param("typeCode") String typeCode, @Param("status") String status);

    @Select("""
            SELECT a.id,a.type_code AS typeCode,a.title,a.applicant_id AS applicantId,
                   a.applicant_dept_id AS applicantDeptId,a.biz_module AS bizModule,a.biz_id AS bizId,
                   a.form_data AS formData,a.status,a.current_node AS currentNode,a.urgent,
                   a.finish_time AS finishTime,a.summary,a.create_by AS createBy,a.create_time AS createTime,
                   a.update_by AS updateBy,a.update_time AS updateTime,
                   t.name AS typeName,t.group_code AS groupCode,u.nick_name AS applicantName,d.dept_name AS deptName
            FROM lv_approval a
            LEFT JOIN lv_approval_type t ON t.code = a.type_code
            LEFT JOIN sys_user u ON u.user_id = a.applicant_id
            LEFT JOIN sys_dept d ON d.dept_id = a.applicant_dept_id
            WHERE a.id = #{id} AND a.del_flag = '0'
            """)
    LvApproval selectApprovalById(@Param("id") Long id);

    @Insert("""
            INSERT INTO lv_approval
                (type_code,title,applicant_id,applicant_dept_id,biz_module,biz_id,form_data,status,
                 current_node,urgent,finish_time,summary,create_by,create_time,update_by,update_time)
            VALUES
                (#{typeCode},#{title},#{applicantId},#{applicantDeptId},#{bizModule},#{bizId},#{formData},#{status},
                 #{currentNode},#{urgent},#{finishTime},#{summary},#{createBy},#{createTime},#{updateBy},#{updateTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertApproval(LvApproval approval);

    /** 办结后回填业务单据（如立案通过 → 案件 id） */
    @Update("UPDATE lv_approval SET biz_module = #{bizModule}, biz_id = #{bizId}, update_time = NOW() WHERE id = #{id}")
    int updateBiz(@Param("id") Long id, @Param("bizModule") String bizModule, @Param("bizId") Long bizId);

    @Update("""
            UPDATE lv_approval
            SET current_node = #{currentNode}, update_by = #{updateBy}, update_time = #{updateTime}
            WHERE id = #{id}
            """)
    int updateCurrentNode(@Param("id") Long id, @Param("currentNode") Integer currentNode,
            @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Update("""
            <script>
            UPDATE lv_approval
            SET status = #{status},
                finish_time = #{finishTime},
                update_by = #{updateBy}, update_time = #{updateTime}
                <if test="summary != null">, summary = #{summary} </if>
            WHERE id = #{id}
            </script>
            """)
    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("finishTime") Date finishTime,
            @Param("summary") String summary, @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    /** 可见/可操作判定：0 无权限，>0 有权限（发起人 / 该单任一节点审批人 / 抄送人） */
    @Select("""
            SELECT
              (SELECT COUNT(*) FROM lv_approval a WHERE a.id = #{id} AND a.applicant_id = #{userId} AND a.del_flag = '0')
            + (SELECT COUNT(*) FROM lv_approval_node n WHERE n.approval_id = #{id} AND n.approver_id = #{userId} AND n.del_flag = '0')
            + (SELECT COUNT(*) FROM lv_approval_cc c WHERE c.approval_id = #{id} AND c.user_id = #{userId} AND c.del_flag = '0')
            """)
    int countAccess(@Param("id") Long id, @Param("userId") Long userId);

    /** 我的审批统计（一次查询四个数 + 未读抄送） */
    @Select("""
            SELECT
              (SELECT COUNT(*) FROM lv_approval_node n JOIN lv_approval a1 ON a1.id = n.approval_id
                 WHERE n.approver_id = #{userId} AND n.`action` = 'pending'
                   AND n.del_flag = '0' AND a1.del_flag = '0'
                   AND a1.status = 'running' AND n.seq = a1.current_node) AS todo,
              (SELECT COUNT(*) FROM lv_approval a2
                 WHERE a2.applicant_id = #{userId} AND a2.status = 'running' AND a2.del_flag = '0') AS mineRunning,
              (SELECT COUNT(*) FROM lv_approval a3
                 WHERE a3.applicant_id = #{userId} AND a3.status = 'approved'
                   AND a3.del_flag = '0'
                   AND a3.finish_time >= DATE_FORMAT(CURDATE(),'%Y-%m-01')) AS monthApproved,
              (SELECT COUNT(*) FROM lv_approval a4
                 WHERE a4.applicant_id = #{userId} AND a4.status = 'rejected'
                   AND a4.del_flag = '0'
                   AND a4.finish_time >= DATE_FORMAT(CURDATE(),'%Y-%m-01')) AS monthRejected,
              (SELECT COUNT(*) FROM lv_approval_cc c
                 WHERE c.user_id = #{userId} AND c.del_flag = '0' AND c.read_at IS NULL) AS ccUnread
            """)
    Map<String, Object> selectMyStats(@Param("userId") Long userId);

    /** 用户所属部门 */
    @Select("SELECT dept_id FROM sys_user WHERE user_id = #{userId}")
    Long selectUserDept(@Param("userId") Long userId);

    @Select("SELECT nick_name FROM sys_user WHERE user_id = #{userId}")
    String selectNickName(@Param("userId") Long userId);

    /** 取用户所属部门名（用印台账等展示用） */
    @org.apache.ibatis.annotations.Select("SELECT d.dept_name FROM sys_user u LEFT JOIN sys_dept d ON d.dept_id = u.dept_id WHERE u.user_id = #{userId}")
    String selectDeptNameByUser(@Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*) FROM sys_user
            WHERE user_id = #{userId} AND status = '0' AND del_flag = '0'
            """)
    int countActiveUser(@Param("userId") Long userId);

    /** 部门负责人姓名（sys_dept.leader 存的是姓名，不是 ID） */
    @Select("SELECT leader FROM sys_dept WHERE dept_id = #{deptId}")
    String selectDeptLeader(@Param("deptId") Long deptId);

    @Select("SELECT parent_id FROM sys_dept WHERE dept_id = #{deptId}")
    Long selectDeptParent(@Param("deptId") Long deptId);

    /** 按姓名/账号找启用用户（部门负责人解析用） */
    @Select("""
            SELECT user_id FROM sys_user
            WHERE (user_name = #{name} OR nick_name = #{name}) AND status = '0' AND del_flag = '0'
            ORDER BY user_id LIMIT 1
            """)
    Long selectUserByName(@Param("name") String name);

    /** 按角色 key 找启用用户（role / finance 解析用） */
    @Select("""
            SELECT u.user_id FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.user_id
            JOIN sys_role r ON r.role_id = ur.role_id
            WHERE r.role_key = #{roleKey} AND u.status = '0' AND u.del_flag = '0'
            ORDER BY u.user_id
            """)
    List<Long> selectUsersByRole(@Param("roleKey") String roleKey);

    /** 用户角色 key 列表（管理员可见全所） */
    @Select("""
            SELECT r.role_key FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.role_id
            WHERE ur.user_id = #{userId}
            """)
    List<String> selectRoleKeys(@Param("userId") Long userId);
}
