package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvDocument;

/**
 * 文书草稿 Mapper
 *
 * @author lvheng
 */
public interface LvDocumentMapper
{
    @Select("<script>" + """
            SELECT d.id,d.user_id AS userId,d.template_id AS templateId,d.title,d.content,d.status,
                   d.create_by AS createBy,d.create_time AS createTime,d.update_by AS updateBy,
                   d.update_time AS updateTime,d.remark
            FROM lv_document d
            WHERE d.user_id = #{userId} AND d.del_flag = '0'
              <if test="title != null and title != ''"> AND d.title LIKE CONCAT('%',#{title},'%') </if>
              <if test="status != null and status != ''"> AND d.status = #{status} </if>
            ORDER BY d.update_time DESC, d.id DESC
            </script>""")
    List<LvDocument> selectDocumentList(@Param("userId") Long userId, @Param("title") String title,
            @Param("status") String status);

    @Select("""
            SELECT d.id,d.user_id AS userId,d.template_id AS templateId,d.title,d.content,d.status,
                   d.create_by AS createBy,d.create_time AS createTime,d.update_by AS updateBy,
                   d.update_time AS updateTime,d.remark
            FROM lv_document d
            WHERE d.id = #{id} AND d.user_id = #{userId} AND d.del_flag = '0'
            """)
    LvDocument selectDocumentById(@Param("id") Long id, @Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_document
                (user_id,template_id,title,content,status,create_by,create_time,update_by,update_time,remark)
            VALUES
                (#{userId},#{templateId},#{title},#{content},#{status},#{createBy},#{createTime},
                 #{updateBy},#{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertDocument(LvDocument document);

    @Update("<script>" + """
            UPDATE lv_document
            <set>
                <if test="templateId != null">template_id = #{templateId},</if>
                <if test="title != null">title = #{title},</if>
                <if test="content != null">content = #{content},</if>
                <if test="status != null">status = #{status},</if>
                <if test="remark != null">remark = #{remark},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE id = #{id} AND user_id = #{userId}
            </script>""")
    int updateDocument(LvDocument document);

    @Update("UPDATE lv_document SET del_flag = '1' WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    int deleteDocument(@Param("id") Long id, @Param("userId") Long userId);
}
