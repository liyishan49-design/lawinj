package com.ruoyi.lvheng.calc.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvApprovalNode;

/**
 * 审批节点 Mapper
 *
 * @author lvheng
 */
public interface LvApprovalNodeMapper
{
    @Insert("""
            INSERT INTO lv_approval_node
                (approval_id,seq,node_name,approver_type,approver_value,mode,`action`,approver_id,opinion,
                 acted_at,deadline,create_by,create_time,update_by,update_time)
            VALUES
                (#{approvalId},#{seq},#{nodeName},#{approverType},#{approverValue},#{mode},#{action},#{approverId},
                 #{opinion},#{actedAt},#{deadline},#{createBy},#{createTime},#{updateBy},#{updateTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertNode(LvApprovalNode node);

    @Select("""
            SELECT n.id,n.approval_id AS approvalId,n.seq,n.node_name AS nodeName,
                   n.approver_type AS approverType,n.approver_value AS approverValue,n.mode,n.`action` AS action,
                   n.approver_id AS approverId,n.acted_by AS actedBy,n.opinion,n.acted_at AS actedAt,n.deadline,
                   n.create_by AS createBy,n.create_time AS createTime,n.update_by AS updateBy,
                   n.update_time AS updateTime,u.nick_name AS approverName
            FROM lv_approval_node n
            LEFT JOIN sys_user u ON u.user_id = n.approver_id
            WHERE n.approval_id = #{approvalId} AND n.del_flag = '0'
            ORDER BY n.seq, n.id
            """)
    List<LvApprovalNode> selectByApproval(@Param("approvalId") Long approvalId);

    @Select("""
            SELECT n.id,n.approval_id AS approvalId,n.seq,n.node_name AS nodeName,
                   n.approver_type AS approverType,n.approver_value AS approverValue,n.mode,n.`action` AS action,
                   n.approver_id AS approverId,n.acted_by AS actedBy,n.opinion,n.acted_at AS actedAt,n.deadline,
                   n.create_by AS createBy,n.create_time AS createTime,n.update_by AS updateBy,
                   n.update_time AS updateTime,u.nick_name AS approverName
            FROM lv_approval_node n
            LEFT JOIN sys_user u ON u.user_id = n.approver_id
            WHERE n.id = #{id} AND n.del_flag = '0'
            """)
    LvApprovalNode selectById(@Param("id") Long id);

    /** 当前用户在某审批单当前节点上的待办行 */
    @Select("""
            SELECT n.id,n.approval_id AS approvalId,n.seq,n.node_name AS nodeName,
                   n.approver_type AS approverType,n.approver_value AS approverValue,n.mode,n.`action` AS action,
                   n.approver_id AS approverId,n.acted_by AS actedBy,n.opinion,n.acted_at AS actedAt,n.deadline
            FROM lv_approval_node n
            WHERE n.approval_id = #{approvalId} AND n.approver_id = #{userId}
              AND n.del_flag = '0'
              AND n.`action` = 'pending'
            ORDER BY n.seq, n.id
            LIMIT 1
            """)
    LvApprovalNode selectPendingByApprover(@Param("approvalId") Long approvalId, @Param("userId") Long userId);

    /**
     * 当前用户可处理的待办行：自己是审批人优先，其次是被有效委托的代理人。
     * 代理范围为空表示全部类型。
     */
    @Select("""
            SELECT n.id,n.approval_id AS approvalId,n.seq,n.node_name AS nodeName,
                   n.approver_type AS approverType,n.approver_value AS approverValue,n.mode,n.`action` AS action,
                   n.approver_id AS approverId,n.acted_by AS actedBy,n.opinion,n.acted_at AS actedAt,n.deadline
            FROM lv_approval_node n
            LEFT JOIN lv_approval a ON a.id = n.approval_id
            WHERE n.approval_id = #{approvalId} AND n.`action` = 'pending'
              AND n.del_flag = '0' AND a.del_flag = '0'
              AND (n.approver_id = #{userId}
                   OR EXISTS (SELECT 1 FROM lv_approval_delegate dl
                              WHERE dl.user_id = n.approver_id AND dl.delegate_id = #{userId}
                                AND dl.del_flag = '0'
                                AND dl.enabled = 1
                                AND CURDATE() BETWEEN dl.start_date AND dl.end_date
                                AND (dl.type_scope IS NULL OR dl.type_scope = ''
                                     OR FIND_IN_SET(a.type_code, dl.type_scope) > 0)))
            ORDER BY (n.approver_id = #{userId}) DESC, n.seq, n.id
            LIMIT 1
            """)
    LvApprovalNode selectPendingForActor(@Param("approvalId") Long approvalId, @Param("userId") Long userId);

    @Update("""
            UPDATE lv_approval_node
            SET `action` = #{action}, opinion = #{opinion}, acted_at = #{actedAt}, acted_by = #{actedBy},
                update_by = #{updateBy}, update_time = #{updateTime}
            WHERE id = #{id} AND `action` = 'pending'
            """)
    int updateAction(@Param("id") Long id, @Param("action") String action, @Param("opinion") String opinion,
            @Param("actedAt") Date actedAt, @Param("actedBy") Long actedBy,
            @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Update("""
            UPDATE lv_approval_node
            SET `action` = 'skipped', update_by = #{updateBy}, update_time = #{updateTime}
            WHERE approval_id = #{approvalId} AND seq = #{seq} AND `action` = 'pending'
            """)
    int skipPendingAtSeq(@Param("approvalId") Long approvalId, @Param("seq") Integer seq,
            @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Select("""
            SELECT COUNT(*) FROM lv_approval_node
            WHERE approval_id = #{approvalId} AND seq = #{seq} AND del_flag = '0' AND `action` = 'pending'
            """)
    int countPendingAtSeq(@Param("approvalId") Long approvalId, @Param("seq") Integer seq);

    /** 该审批单是否已有任一行被处理（撤回判断：第一节点尚未处理） */
    @Select("""
            SELECT COUNT(*) FROM lv_approval_node
            WHERE approval_id = #{approvalId} AND del_flag = '0' AND `action` <> 'pending'
            """)
    int countActed(@Param("approvalId") Long approvalId);

    @Select("""
            SELECT COUNT(*) FROM lv_approval_node
            WHERE approval_id = #{approvalId} AND seq = #{seq} AND del_flag = '0'
            """)
    int countAtSeq(@Param("approvalId") Long approvalId, @Param("seq") Integer seq);

    @Select("""
            SELECT COUNT(*) FROM lv_approval_node
            WHERE approval_id = #{approvalId} AND seq = #{seq} AND del_flag = '0' AND `action` = 'pending' AND approver_id = #{userId}
            """)
    int countPendingForUserAtSeq(@Param("approvalId") Long approvalId, @Param("seq") Integer seq,
            @Param("userId") Long userId);
}
