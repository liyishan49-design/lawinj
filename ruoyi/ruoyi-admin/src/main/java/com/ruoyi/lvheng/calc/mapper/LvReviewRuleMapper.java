package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvReviewRule;

/**
 * 本所审查规则 Mapper（user_id = 0 表示全所共享，> 0 表示个人规则）
 *
 * @author lvheng
 */
public interface LvReviewRuleMapper
{
    /** 本人规则 + 全所共享规则（个人规则排前） */
    @Select("<script>" + """
            SELECT r.id,r.user_id AS userId,r.keyword,r.level,r.name,r.advice,r.enabled,
                   r.create_by AS createBy,r.create_time AS createTime,r.update_by AS updateBy,
                   r.update_time AS updateTime,r.remark
            FROM lv_review_rule r
            WHERE (r.user_id = #{userId} OR r.user_id = 0)
              AND r.del_flag = '0'
              <if test="level != null and level != ''"> AND r.level = #{level} </if>
              <if test="keyword != null and keyword != ''"> AND (r.keyword LIKE CONCAT('%',#{keyword},'%') OR r.name LIKE CONCAT('%',#{keyword},'%')) </if>
              <if test="enabled != null"> AND r.enabled = #{enabled} </if>
            ORDER BY (r.user_id = 0) ASC, r.id ASC
            </script>""")
    List<LvReviewRule> selectRuleList(@Param("userId") Long userId, @Param("level") String level,
            @Param("keyword") String keyword, @Param("enabled") Integer enabled);

    @Select("""
            SELECT r.id,r.user_id AS userId,r.keyword,r.level,r.name,r.advice,r.enabled,
                   r.create_by AS createBy,r.create_time AS createTime,r.update_by AS updateBy,
                   r.update_time AS updateTime,r.remark
            FROM lv_review_rule r WHERE r.id = #{id} AND r.del_flag = '0'
            """)
    LvReviewRule selectRuleById(@Param("id") Long id);

    /** 导出：本人规则 + 全所共享规则 */
    @Select("""
            SELECT r.id,r.user_id AS userId,r.keyword,r.level,r.name,r.advice,r.enabled,
                   r.create_by AS createBy,r.create_time AS createTime,r.update_by AS updateBy,
                   r.update_time AS updateTime,r.remark
            FROM lv_review_rule r
            WHERE (r.user_id = #{userId} OR r.user_id = 0)
              AND r.del_flag = '0'
            ORDER BY (r.user_id = 0) ASC, r.id ASC
            """)
    List<LvReviewRule> selectRulesForExport(@Param("userId") Long userId);

    /** 删除某人的全部个人规则（不动全所共享 user_id=0） */
    @Update("UPDATE lv_review_rule SET del_flag = '1' WHERE user_id = #{userId} AND user_id > 0 AND del_flag = '0'")
    int deleteRulesByUser(@Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_review_rule
                (user_id,keyword,level,name,advice,enabled,create_by,create_time,update_by,update_time,remark)
            VALUES
                (#{userId},#{keyword},#{level},#{name},#{advice},#{enabled},#{createBy},#{createTime},
                 #{updateBy},#{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertRule(LvReviewRule rule);

    /** 归属校验在 Controller 完成（个人规则 / 管理员维护共享规则） */
    @Update("<script>" + """
            UPDATE lv_review_rule
            <set>
                <if test="keyword != null">keyword = #{keyword},</if>
                <if test="level != null">level = #{level},</if>
                <if test="name != null">name = #{name},</if>
                <if test="advice != null">advice = #{advice},</if>
                <if test="enabled != null">enabled = #{enabled},</if>
                <if test="remark != null">remark = #{remark},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE id = #{id}
            </script>""")
    int updateRule(LvReviewRule rule);

    @Update("UPDATE lv_review_rule SET del_flag = '1' WHERE id = #{id} AND del_flag = '0'")
    int deleteRule(@Param("id") Long id);
}
