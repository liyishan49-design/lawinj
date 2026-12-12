package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.knowledge.domain.LvHistory;

/**
 * 工作记录 Mapper
 *
 * @author lvheng
 */
public interface LvHistoryMapper
{
    @Select("<script>" + """
            SELECT h.id,h.user_id AS userId,h.module,h.title,h.summary,h.content,h.input,
                   h.create_by AS createBy,h.create_time AS createTime,h.remark
            FROM lv_history h
            WHERE h.user_id = #{userId} AND h.del_flag = '0'
              <if test="module != null and module != ''"> AND h.module = #{module} </if>
              <if test="q != null and q != ''"> AND (h.title LIKE CONCAT('%',#{q},'%') OR h.summary LIKE CONCAT('%',#{q},'%') OR h.content LIKE CONCAT('%',#{q},'%')) </if>
            ORDER BY h.create_time DESC, h.id DESC
            </script>""")
    List<LvHistory> selectHistoryList(@Param("userId") Long userId, @Param("module") String module,
            @Param("q") String q);

    @Select("""
            SELECT h.id,h.user_id AS userId,h.module,h.title,h.summary,h.content,h.input,
                   h.create_by AS createBy,h.create_time AS createTime,h.remark
            FROM lv_history h
            WHERE h.id = #{id} AND h.user_id = #{userId} AND h.del_flag = '0'
            """)
    LvHistory selectHistoryById(@Param("id") Long id, @Param("userId") Long userId);

    /** 导出本人全部记录 */
    @Select("""
            SELECT h.id,h.user_id AS userId,h.module,h.title,h.summary,h.content,h.input,
                   h.create_by AS createBy,h.create_time AS createTime,h.remark
            FROM lv_history h
            WHERE h.user_id = #{userId} AND h.del_flag = '0'
            ORDER BY h.create_time DESC, h.id DESC
            """)
    List<LvHistory> selectHistoryForExport(@Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_history
                (user_id,module,title,summary,content,input,create_by,create_time,remark)
            VALUES
                (#{userId},#{module},#{title},#{summary},#{content},#{input},#{createBy},#{createTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertHistory(LvHistory history);

    @Update("UPDATE lv_history SET del_flag = '1' WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    int deleteHistory(@Param("id") Long id, @Param("userId") Long userId);

    /** 清空：module 为空则清空本人全部记录 */
    @Update("<script>" + """
            UPDATE lv_history SET del_flag = '1' WHERE user_id = #{userId} AND del_flag = '0'
              <if test="module != null and module != ''"> AND module = #{module} </if>
            </script>""")
    int deleteHistoryByModule(@Param("userId") Long userId, @Param("module") String module);
}
