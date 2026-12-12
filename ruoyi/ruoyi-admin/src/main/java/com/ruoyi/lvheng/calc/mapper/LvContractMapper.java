package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvContract;

/**
 * 合同主档 Mapper（版本链：更新 = 插入新版本，parent_id 指向旧版本）
 *
 * @author lvheng
 */
public interface LvContractMapper
{
    /**
     * 合同列表：只返回版本链链头（没有被其它版本作为 parent_id 引用的记录），避免同一合同多版本重复出现
     */
    @Select("<script>" + """
            SELECT c.id,c.user_id AS userId,c.title,c.contract_type AS contractType,c.stance,c.content,
                   c.version,c.parent_id AS parentId,c.status,c.create_by AS createBy,c.create_time AS createTime,
                   c.update_by AS updateBy,c.update_time AS updateTime,c.remark,c.case_id AS caseId
            FROM lv_contract c
            WHERE c.del_flag = '0'
              AND ( #{scope} = 'all'
                    OR c.user_id = #{userId}
                    OR c.user_id IN (SELECT u.user_id FROM sys_user u WHERE u.dept_id = #{deptId} AND u.del_flag = '0') )
              AND NOT EXISTS (SELECT 1 FROM lv_contract n WHERE n.parent_id = c.id AND n.user_id = c.user_id)
              <if test="title != null and title != ''"> AND c.title LIKE CONCAT('%',#{title},'%') </if>
              <if test="contractType != null and contractType != ''"> AND c.contract_type = #{contractType} </if>
              <if test="status != null and status != ''"> AND c.status = #{status} </if>
              <if test="caseId != null"> AND c.case_id = #{caseId} </if>
            ORDER BY c.create_time DESC, c.id DESC
            </script>""")
    List<LvContract> selectContractList(@Param("userId") Long userId, @Param("deptId") Long deptId, @Param("scope") String scope,
            @Param("title") String title,
            @Param("contractType") String contractType, @Param("status") String status,
            @Param("caseId") Long caseId);

    /** 按 id + 归属用户查合同（详情/权限校验用） */
    @Select("""
            SELECT c.id,c.user_id AS userId,c.title,c.contract_type AS contractType,c.stance,c.content,
                   c.version,c.parent_id AS parentId,c.status,c.create_by AS createBy,c.create_time AS createTime,
                   c.update_by AS updateBy,c.update_time AS updateTime,c.remark,c.case_id AS caseId
            FROM lv_contract c
            WHERE c.id = #{id} AND c.user_id = #{userId} AND c.del_flag = '0'
            """)
    LvContract selectContractById(@Param("id") Long id, @Param("userId") Long userId);

    /** 详情查看：本人或同部门可见（编辑/删除仍用 selectContractById 仅本人） */
    @Select("""
            SELECT c.id,c.user_id AS userId,c.title,c.contract_type AS contractType,c.stance,c.content,
                   c.version,c.parent_id AS parentId,c.status,c.create_by AS createBy,c.create_time AS createTime,
                   c.update_by AS updateBy,c.update_time AS updateTime,c.remark,c.case_id AS caseId
            FROM lv_contract c
            WHERE c.id = #{id} AND c.del_flag = '0'
              AND (c.user_id = #{userId} OR c.user_id IN (SELECT u.user_id FROM sys_user u WHERE u.dept_id = #{deptId} AND u.del_flag = '0'))
            """)
    LvContract selectContractByIdDept(@Param("id") Long id, @Param("userId") Long userId, @Param("deptId") Long deptId);

    /** 仅取版本链所需字段（爬链用，避免取大字段 content） */
    @Select("SELECT id,parent_id AS parentId,version FROM lv_contract WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    LvContract selectVersionInfo(@Param("id") Long id, @Param("userId") Long userId);

    /** 从链头向下取整条版本链（MySQL 8 递归 CTE） */
    @Select("<script>" + """
            WITH RECURSIVE v AS (
                SELECT id,parent_id,version FROM lv_contract WHERE id = #{rootId} AND user_id = #{userId} AND del_flag = '0'
                UNION ALL
                SELECT c.id,c.parent_id,c.version FROM lv_contract c JOIN v ON c.parent_id = v.id
                 WHERE c.user_id = #{userId} AND c.del_flag = '0'
            )
            SELECT c.id,c.user_id AS userId,c.title,c.contract_type AS contractType,c.stance,c.content,
                   c.version,c.parent_id AS parentId,c.status,c.create_by AS createBy,c.create_time AS createTime,
                   c.update_by AS updateBy,c.update_time AS updateTime,c.remark,c.case_id AS caseId
            FROM lv_contract c JOIN v ON v.id = c.id
            ORDER BY c.version ASC, c.id ASC
            </script>""")
    List<LvContract> selectVersionChain(@Param("rootId") Long rootId, @Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_contract
                (user_id,title,contract_type,stance,content,version,parent_id,status,case_id,
                 create_by,create_time,update_by,update_time,remark)
            VALUES
                (#{userId},#{title},#{contractType},#{stance},#{content},#{version},#{parentId},#{status},#{caseId},
                 #{createBy},#{createTime},#{updateBy},#{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertContract(LvContract contract);

    @Update("UPDATE lv_contract SET del_flag = '1' WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    int deleteContract(@Param("id") Long id, @Param("userId") Long userId);
}
