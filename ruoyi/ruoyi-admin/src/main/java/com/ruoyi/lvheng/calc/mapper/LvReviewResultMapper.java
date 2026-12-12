package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvReviewResult;

/**
 * 合同审查结果 Mapper
 *
 * @author lvheng
 */
public interface LvReviewResultMapper
{
    /** 某合同最新一条审查结果 */
    @Select("""
            SELECT r.id,r.contract_id AS contractId,r.user_id AS userId,r.score,r.level,
                   r.total_clauses AS totalClauses,r.hit_count AS hitCount,r.high_count AS highCount,
                   r.mid_count AS midCount,r.low_count AS lowCount,r.missing_count AS missingCount,
                   r.contract_type AS contractType,r.stance,r.detail,r.create_by AS createBy,
                   r.create_time AS createTime,r.remark
            FROM lv_review_result r
            WHERE r.contract_id = #{contractId} AND r.user_id = #{userId} AND r.del_flag = '0'
            ORDER BY r.create_time DESC, r.id DESC
            LIMIT 1
            """)
    LvReviewResult selectLatestByContract(@Param("contractId") Long contractId, @Param("userId") Long userId);

    /** 本人审查历史（带合同标题），可按等级/合同筛选 */
    @Select("<script>" + """
            SELECT r.id,r.contract_id AS contractId,r.user_id AS userId,r.score,r.level,
                   r.total_clauses AS totalClauses,r.hit_count AS hitCount,r.high_count AS highCount,
                   r.mid_count AS midCount,r.low_count AS lowCount,r.missing_count AS missingCount,
                   r.contract_type AS contractType,r.stance,r.detail,r.create_by AS createBy,
                   r.create_time AS createTime,r.remark,c.title AS contractTitle
            FROM lv_review_result r
            LEFT JOIN lv_contract c ON c.id = r.contract_id
            WHERE r.user_id = #{userId}
              AND r.del_flag = '0'
              <if test="level != null and level != ''"> AND r.level = #{level} </if>
              <if test="contractId != null"> AND r.contract_id = #{contractId} </if>
            ORDER BY r.create_time DESC, r.id DESC
            </script>""")
    List<LvReviewResult> selectReviewHistory(@Param("userId") Long userId, @Param("level") String level,
            @Param("contractId") Long contractId);

    @Insert("""
            INSERT INTO lv_review_result
                (case_id,contract_id,user_id,score,level,total_clauses,hit_count,high_count,mid_count,low_count,
                 missing_count,contract_type,stance,detail,create_by,create_time,remark)
            VALUES
                (#{caseId},#{contractId},#{userId},#{score},#{level},#{totalClauses},#{hitCount},#{highCount},#{midCount},
                 #{lowCount},#{missingCount},#{contractType},#{stance},#{detail},#{createBy},#{createTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertReviewResult(LvReviewResult result);

    @Update("UPDATE lv_review_result SET del_flag = '1' WHERE contract_id = #{contractId} AND del_flag = '0'")
    int deleteByContractId(@Param("contractId") Long contractId);
}
