package com.ruoyi.lvheng.calc.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvBatchJob;

/**
 * 批量任务 Mapper（items 数组以 JSON 形式存放于 result 列，进度由 total/done/fail 计算）
 *
 * @author lvheng
 */
public interface LvBatchJobMapper
{
    @Select("""
            SELECT j.id,j.user_id AS userId,j.title,j.total,j.done,j.fail,j.status,j.result,
                   j.create_by AS createBy,j.create_time AS createTime,j.update_time AS updateTime,j.remark
            FROM lv_batch_job j
            WHERE j.id = #{id} AND j.user_id = #{userId}
            """)
    LvBatchJob selectBatchJobById(@Param("id") Long id, @Param("userId") Long userId);

    @Insert("""
            INSERT INTO lv_batch_job
                (user_id,title,total,done,fail,status,result,create_by,create_time,update_time,remark)
            VALUES
                (#{userId},#{title},#{total},#{done},#{fail},#{status},#{result},#{createBy},#{createTime},
                 #{updateTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertBatchJob(LvBatchJob job);

    @Update("<script>" + """
            UPDATE lv_batch_job
            <set>
                <if test="done != null">done = #{done},</if>
                <if test="fail != null">fail = #{fail},</if>
                <if test="status != null">status = #{status},</if>
                <if test="result != null">result = #{result},</if>
                update_time = #{updateTime}
            </set>
            WHERE id = #{id} AND user_id = #{userId}
            </script>""")
    int updateBatchJob(LvBatchJob job);

    @Select("""
            SELECT j.id,j.user_id AS userId,j.title,j.total,j.done,j.fail,j.status,
                   j.create_by AS createBy,j.create_time AS createTime,j.update_time AS updateTime,j.remark
            FROM lv_batch_job j
            WHERE j.user_id = #{userId}
            ORDER BY j.id DESC
            LIMIT #{limit}
            """)
    java.util.List<LvBatchJob> selectBatchJobsByUser(@Param("userId") Long userId, @Param("limit") int limit);

    @Delete("DELETE FROM lv_batch_job WHERE id = #{id} AND user_id = #{userId}")
    int deleteBatchJob(@Param("id") Long id, @Param("userId") Long userId);
}
