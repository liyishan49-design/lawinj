package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.knowledge.domain.LvCaseAnalysis;

/**
 * 案件分析记录 Mapper
 *
 * @author lvheng
 */
public interface LvCaseAnalysisMapper
{
    @Select("<script>" + """
            SELECT a.id,a.user_id AS userId,a.title,a.case_type AS caseType,a.input_text AS inputText,
                   a.result,a.create_by AS createBy,a.create_time AS createTime,a.remark
            FROM lv_case_analysis a
            WHERE a.user_id = #{userId}
              AND a.del_flag = '0'
              <if test="caseType != null and caseType != ''"> AND a.case_type = #{caseType} </if>
              <if test="title != null and title != ''"> AND a.title LIKE CONCAT('%',#{title},'%') </if>
            ORDER BY a.create_time DESC, a.id DESC
            </script>""")
    List<LvCaseAnalysis> selectAnalysisList(@Param("userId") Long userId, @Param("caseType") String caseType,
            @Param("title") String title);

    @Select("""
            SELECT a.id,a.user_id AS userId,a.title,a.case_type AS caseType,a.input_text AS inputText,
                   a.result,a.create_by AS createBy,a.create_time AS createTime,a.remark
            FROM lv_case_analysis a
            WHERE a.id = #{id} AND a.user_id = #{userId} AND a.del_flag = '0'
            """)
    LvCaseAnalysis selectAnalysisById(@Param("id") Long id, @Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_case_analysis
                (user_id,title,case_type,input_text,result,create_by,create_time,remark)
            VALUES
                (#{userId},#{title},#{caseType},#{inputText},#{result},#{createBy},#{createTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertAnalysis(LvCaseAnalysis analysis);

    @Update("UPDATE lv_case_analysis SET del_flag = '1' WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    int deleteAnalysis(@Param("id") Long id, @Param("userId") Long userId);
}
