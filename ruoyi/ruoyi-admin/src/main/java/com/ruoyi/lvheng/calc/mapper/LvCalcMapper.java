package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 精算结果 Mapper（lv_calc_result）。
 *
 * 精算过程本身不落库，只有用户点「保存」才写一条，便于复算留痕与回挂文书。
 *
 * @author lvheng
 */
public interface LvCalcMapper
{
    String COLS = """
            r.id, r.case_id AS caseId, r.module, CAST(r.input_json AS CHAR) AS inputJson,
            CAST(r.result_json AS CHAR) AS resultJson, r.total_amount AS totalAmount,
            r.title, r.doc_id AS docId, r.engine, r.create_by AS createBy, r.create_time AS createTime
            """;

    @Select("""
            <script>
            SELECT\s""" + COLS + """
              FROM lv_calc_result r
             WHERE 1 = 1
            <if test="caseId != null"> AND r.case_id = #{caseId} </if>
            <if test="module != null and module != ''"> AND r.module = #{module} </if>
             ORDER BY r.create_time DESC, r.id DESC
            </script>""")
    List<Map<String, Object>> selectList(@Param("caseId") Long caseId, @Param("module") String module);

    @Select("SELECT " + COLS + " FROM lv_calc_result r WHERE r.id = #{id}")
    Map<String, Object> selectById(@Param("id") Long id);

    @Insert("""
            INSERT INTO lv_calc_result
              (case_id, module, input_json, result_json, total_amount, title, doc_id, engine, create_by, create_time)
            VALUES
              (#{caseId}, #{module}, #{inputJson}, #{resultJson}, #{totalAmount}, #{title}, #{docId},
               #{engine}, #{createBy}, NOW())
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertCalc(Map<String, Object> calc);

    @Delete("""
            <script>
            DELETE FROM lv_calc_result WHERE id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>""")
    int deleteCalc(@Param("ids") List<Long> ids);

    @Update("UPDATE lv_calc_result SET doc_id = #{docId} WHERE id = #{id}")
    int updateDocId(@Param("id") Long id, @Param("docId") Long docId);

    @Select("SELECT COUNT(*) FROM lv_calc_result WHERE case_id = #{caseId}")
    int countByCase(@Param("caseId") Long caseId);
}
