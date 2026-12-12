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
 * 文书 Mapper（lv_document + lv_template）。
 *
 * @author lvheng
 */
public interface LvDocGenMapper
{
    String DOC_COLS = """
            d.id, d.case_id AS caseId, d.template_id AS templateId, d.title, d.status,
            d.create_by AS createBy, d.create_time AS createTime, d.update_time AS updateTime,
            LENGTH(d.content) AS contentLength
            """;

    @Select("""
            <script>
            SELECT\s""" + DOC_COLS + """
              FROM lv_document d
             WHERE d.del_flag = '0'
            <if test="caseId != null"> AND d.case_id = #{caseId} </if>
            <if test="keyword != null and keyword != ''">
               AND (d.title LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY d.update_time DESC, d.id DESC
            </script>""")
    List<Map<String, Object>> selectDocs(@Param("caseId") Long caseId, @Param("keyword") String keyword);

    @Select("SELECT " + DOC_COLS + ", CAST(d.content AS CHAR) AS content FROM lv_document d WHERE d.id = #{id}")
    Map<String, Object> selectDocById(@Param("id") Long id);

    @Insert("""
            INSERT INTO lv_document
              (case_id, template_id, title, content, status, create_by, create_time, update_time, del_flag, org_id)
            VALUES
              (#{caseId}, #{templateId}, #{title}, #{content}, #{status}, #{createBy}, NOW(), NOW(), '0', 0)
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertDoc(Map<String, Object> doc);

    @Update("""
            <script>
            UPDATE lv_document SET update_time = NOW()
            <if test="title != null"> , title = #{title} </if>
            <if test="content != null"> , content = #{content} </if>
            <if test="status != null"> , status = #{status} </if>
            <if test="updateBy != null"> , update_by = #{updateBy} </if>
             WHERE id = #{id}
            </script>""")
    int updateDoc(Map<String, Object> doc);

    @Delete("""
            <script>
            UPDATE lv_document SET del_flag = '2' WHERE id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>""")
    int deleteDocs(@Param("ids") List<Long> ids);

    @Select("""
            <script>
            SELECT t.id, t.name, t.category, t.builtin, t.user_id AS userId, LENGTH(t.content) AS contentLength
              FROM lv_template t
             WHERE (t.builtin = '1' OR t.user_id = #{userId})
            <if test="category != null and category != ''"> AND t.category = #{category} </if>
             ORDER BY t.builtin DESC, t.id ASC
            </script>""")
    List<Map<String, Object>> selectTemplates(@Param("userId") Long userId, @Param("category") String category);

    @Select("SELECT id, name, category, builtin, user_id AS userId, CAST(content AS CHAR) AS content, "
            + "CAST(vars AS CHAR) AS vars FROM lv_template WHERE id = #{id}")
    Map<String, Object> selectTemplateById(@Param("id") Long id);
}
