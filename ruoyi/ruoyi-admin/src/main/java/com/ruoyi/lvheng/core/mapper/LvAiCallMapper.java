package com.ruoyi.lvheng.core.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.lvheng.core.domain.LvAiCall;

/**
 * AI 调用用量 Mapper（本轮仅记录与统计，不做真实模型转发）
 *
 * @author lvheng
 */
public interface LvAiCallMapper
{
    @Insert("""
            INSERT INTO lv_ai_call
                (user_id,module,input_chars,prompt_tokens,output_tokens,cost,status,latency_ms,create_time)
            VALUES
                (#{userId},#{module},#{inputChars},#{promptTokens},#{outputTokens},#{cost},#{status},#{latencyMs},#{createTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertAiCall(LvAiCall call);

    /** 用量汇总：userId 为空时统计全所 */
    @Select("""
            SELECT COUNT(*) AS calls,
                   COALESCE(SUM(prompt_tokens),0) AS tokensIn,
                   COALESCE(SUM(output_tokens),0) AS tokensOut,
                   COALESCE(SUM(cost),0) AS cost,
                   COALESCE(SUM(CASE WHEN status = 'fail' THEN 1 ELSE 0 END),0) AS fails
            FROM lv_ai_call
            WHERE create_time >= #{start} AND create_time < #{end}
              AND (#{userId,jdbcType=BIGINT} IS NULL OR user_id = #{userId,jdbcType=BIGINT})
            """)
    Map<String, Object> selectUsageSummary(@Param("userId") Long userId, @Param("start") Date start,
            @Param("end") Date end);

    /** 全所用量 + 每人明细（按调用次数倒序） */
    @Select("""
            SELECT a.user_id AS userId, u.user_name AS userName, COUNT(*) AS calls,
                   COALESCE(SUM(a.prompt_tokens),0) AS tokensIn,
                   COALESCE(SUM(a.output_tokens),0) AS tokensOut,
                   COALESCE(SUM(a.cost),0) AS cost
            FROM lv_ai_call a
            LEFT JOIN sys_user u ON u.user_id = a.user_id
            WHERE a.create_time >= #{start} AND a.create_time < #{end}
            GROUP BY a.user_id, u.user_name
            ORDER BY COUNT(*) DESC
            """)
    List<Map<String, Object>> selectUsageByUser(@Param("start") Date start, @Param("end") Date end);
}
