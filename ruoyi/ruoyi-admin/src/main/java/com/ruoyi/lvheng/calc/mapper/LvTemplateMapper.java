package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvTemplate;

/**
 * 文书模板 Mapper（builtin = 1 为内置模板，全所共用且不允许删改）
 *
 * @author lvheng
 */
public interface LvTemplateMapper
{
    /** 模板列表：内置模板 + 本人自建模板 */
    @Select("<script>" + """
            SELECT t.id,t.name,t.category,t.content,t.vars,t.builtin,t.user_id AS userId,
                   t.create_by AS createBy,t.create_time AS createTime,t.update_by AS updateBy,
                   t.update_time AS updateTime,t.remark
            FROM lv_template t
            WHERE (t.builtin = 1 OR t.user_id = #{userId}) AND t.del_flag = '0'
              <if test="category != null and category != ''"> AND t.category = #{category} </if>
              <if test="name != null and name != ''"> AND t.name LIKE CONCAT('%',#{name},'%') </if>
            ORDER BY t.builtin DESC, t.id ASC
            </script>""")
    List<LvTemplate> selectTemplateList(@Param("userId") Long userId, @Param("category") String category,
            @Param("name") String name);

    @Select("""
            SELECT t.id,t.name,t.category,t.content,t.vars,t.builtin,t.user_id AS userId,
                   t.create_by AS createBy,t.create_time AS createTime,t.update_by AS updateBy,
                   t.update_time AS updateTime,t.remark
            FROM lv_template t WHERE t.id = #{id} AND t.del_flag = '0'
            """)
    LvTemplate selectTemplateById(@Param("id") Long id);

    @Insert("""
            INSERT INTO lv_template
                (name,category,content,vars,builtin,user_id,create_by,create_time,update_by,update_time,remark)
            VALUES
                (#{name},#{category},#{content},#{vars},#{builtin},#{userId},#{createBy},#{createTime},
                 #{updateBy},#{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertTemplate(LvTemplate template);

    @Update("<script>" + """
            UPDATE lv_template
            <set>
                <if test="name != null">name = #{name},</if>
                <if test="category != null">category = #{category},</if>
                <if test="content != null">content = #{content},</if>
                <if test="vars != null">vars = #{vars},</if>
                <if test="remark != null">remark = #{remark},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE id = #{id}
            </script>""")
    int updateTemplate(LvTemplate template);

    @Update("UPDATE lv_template SET del_flag = '1' WHERE id = #{id} AND del_flag = '0'")
    int deleteTemplate(@Param("id") Long id);
}
