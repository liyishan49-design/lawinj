package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvDelegate;

/**
 * 审批委托 Mapper
 *
 * 注意：这里的 SQL 一律用普通字符串拼接（不要用 Java 文本块拼 SELECT 列），
 * 文本块会裁掉行尾空格生成 SELECTid 之类的语法错误。
 *
 * @author lvheng
 */
public interface LvDelegateMapper
{
    String COLS = " d.id,d.user_id AS userId,d.delegate_id AS delegateId,d.type_scope AS typeScope,"
            + "d.start_date AS startDate,d.end_date AS endDate,d.reason,d.enabled,d.status,d.accepted_time AS acceptedTime,"
            + "d.create_by AS createBy,d.create_time AS createTime,d.update_by AS updateBy,d.update_time AS updateTime,"
            + "u.nick_name AS userName,v.nick_name AS delegateName ";

    String FROM = " FROM lv_approval_delegate d"
            + " LEFT JOIN sys_user u ON u.user_id = d.user_id"
            + " LEFT JOIN sys_user v ON v.user_id = d.delegate_id ";

    /** 我委托出去的（含已过期，前端标灰） */
    @Select("SELECT " + COLS + FROM + "WHERE d.del_flag = '0' AND d.user_id = #{userId} ORDER BY d.end_date DESC, d.id DESC")
    List<LvDelegate> selectByUser(@Param("userId") Long userId);

    /** 别人委托给我的（含待接受、已拒绝，前端分状态显示） */
    @Select("SELECT " + COLS + FROM
            + "WHERE d.del_flag = '0' AND d.delegate_id = #{userId} AND d.enabled = 1 ORDER BY d.id DESC")
    List<LvDelegate> selectActiveForDelegate(@Param("userId") Long userId);

    @Select("SELECT " + COLS + FROM + "WHERE d.del_flag = '0' AND d.id = #{id}")
    LvDelegate selectById(@Param("id") Long id);

    @Insert("INSERT INTO lv_approval_delegate"
            + " (user_id,delegate_id,type_scope,start_date,end_date,reason,enabled,status,create_by,create_time)"
            + " VALUES (#{userId},#{delegateId},#{typeScope},#{startDate},#{endDate},#{reason},#{enabled},'pending',"
            + "#{createBy},NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertDelegate(LvDelegate row);

    @Update("UPDATE lv_approval_delegate SET delegate_id = #{delegateId}, type_scope = #{typeScope},"
            + " start_date = #{startDate}, end_date = #{endDate}, reason = #{reason}, enabled = #{enabled},"
            + " status = 'pending', accepted_time = NULL,"
            + " update_by = #{updateBy}, update_time = NOW()"
            + " WHERE id = #{id} AND user_id = #{userId}")
    int updateDelegate(LvDelegate row);

    /** 被委托人接受或拒绝 */
    @Update("UPDATE lv_approval_delegate SET status = #{status},"
            + " accepted_time = CASE WHEN #{status} = 'accepted' THEN NOW() ELSE NULL END,"
            + " update_by = #{updateBy}, update_time = NOW()"
            + " WHERE id = #{id} AND delegate_id = #{userId} AND status = 'pending'")
    int updateStatus(@Param("id") Long id, @Param("userId") Long userId,
            @Param("status") String status, @Param("updateBy") String updateBy);

    /** 被拒绝、委托人还没看过的条数（侧栏红点） */
    @Select("SELECT COUNT(1) FROM lv_approval_delegate"
            + " WHERE user_id = #{userId} AND status = 'rejected' AND owner_read = 0")
    int countRejectedUnread(@Param("userId") Long userId);

    /** 委托出去但对方还没接受的条数 */
    @Select("SELECT COUNT(1) FROM lv_approval_delegate"
            + " WHERE del_flag = '0' AND user_id = #{userId} AND status = 'pending' AND enabled = 1")
    int countPendingOut(@Param("userId") Long userId);

    /** 委托人看过结果，清红点 */
    @Update("UPDATE lv_approval_delegate SET owner_read = 1"
            + " WHERE user_id = #{userId} AND status = 'rejected' AND owner_read = 0")
    int markOwnerRead(@Param("userId") Long userId);

    /** 只允许委托人或所主任删除 */
    @Update("UPDATE lv_approval_delegate SET del_flag='1' WHERE id = #{id} AND (user_id = #{userId} OR #{admin} = 1) AND del_flag='0'")
    int deleteDelegate(@Param("id") Long id, @Param("userId") Long userId, @Param("admin") int admin);

    /**
     * 判断 actorId 是否被 approverId 有效委托（可代其审批）：
     * 有效期覆盖今天、enabled=1，且范围为空或包含该审批类型。
     */
    @Select("SELECT COUNT(1) FROM lv_approval_delegate"
            + " WHERE del_flag = '0' AND user_id = #{approverId} AND delegate_id = #{actorId} AND enabled = 1"
            + " AND status = 'accepted'"
            + " AND CURDATE() BETWEEN start_date AND end_date"
            + " AND (type_scope IS NULL OR type_scope = '' OR FIND_IN_SET(#{typeCode}, type_scope) > 0)")
    int countDelegation(@Param("approverId") Long approverId, @Param("actorId") Long actorId,
            @Param("typeCode") String typeCode);

    /** 我代理的人的 id 列表（有效期内，用于「待我审批」合并查询） */
    @Select("SELECT DISTINCT d.user_id FROM lv_approval_delegate d"
            + " WHERE d.del_flag = '0' AND d.delegate_id = #{userId} AND d.enabled = 1 AND d.status = 'accepted'"
            + " AND CURDATE() BETWEEN d.start_date AND d.end_date")
    List<Long> selectPrincipalIds(@Param("userId") Long userId);

    /** 我作为代理人，能否查看这张单（节点审批人被有效委托给我） */
    @Select("SELECT COUNT(1) FROM lv_approval_node n"
            + " JOIN lv_approval a ON a.id = n.approval_id"
            + " JOIN lv_approval_delegate dl ON dl.user_id = n.approver_id"
            + " WHERE n.del_flag = '0' AND a.del_flag = '0' AND dl.del_flag = '0'"
            + " AND n.approval_id = #{approvalId} AND dl.delegate_id = #{userId} AND dl.enabled = 1"
            + " AND dl.status = 'accepted'"
            + " AND CURDATE() BETWEEN dl.start_date AND dl.end_date"
            + " AND (dl.type_scope IS NULL OR dl.type_scope = '' OR FIND_IN_SET(a.type_code, dl.type_scope) > 0)")
    int countDelegatedAccess(@Param("approvalId") Long approvalId, @Param("userId") Long userId);

    /** 可作为代理人的同事（在岗、未删除） */
    @Select("SELECT u.user_id AS userId, u.nick_name AS nickName, d.dept_name AS deptName"
            + " FROM sys_user u LEFT JOIN sys_dept d ON d.dept_id = u.dept_id"
            + " WHERE u.status = '0' AND u.del_flag = '0'"
            + " ORDER BY d.order_num, u.user_id")
    List<java.util.Map<String, Object>> selectCandidates();
}
