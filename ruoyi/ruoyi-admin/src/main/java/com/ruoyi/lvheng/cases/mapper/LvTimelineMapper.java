package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 案卷时间轴 Mapper（对应 lv_timeline）。
 *
 * @author lvheng
 */
public interface LvTimelineMapper
{
    String COLS = """
            t.id, t.case_id AS caseId, t.event_date AS eventDate, t.kind, t.title, t.detail,
            t.amount, t.evidence_id AS evidenceId, t.verified,
            t.create_by AS createBy, t.create_time AS createTime,
            e.name AS evidenceName
            """;

    @Select("<script>" + """
            SELECT
            """ + COLS + """
            FROM lv_timeline t
            LEFT JOIN lv_evidence e ON e.id = t.evidence_id AND e.del_flag = '0'
            WHERE t.case_id = #{caseId}
            <if test="kind != null and kind != ''"> AND t.kind = #{kind} </if>
            <if test="keyword != null and keyword != ''">
              AND (t.title LIKE CONCAT('%', #{keyword}, '%') OR t.detail LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY t.event_date IS NULL, t.event_date ASC, t.id ASC
            </script>""")
    List<Map<String, Object>> selectByCase(@Param("caseId") Long caseId, @Param("kind") String kind,
            @Param("keyword") String keyword);

    @Select("SELECT " + COLS + " FROM lv_timeline t "
            + "LEFT JOIN lv_evidence e ON e.id = t.evidence_id AND e.del_flag = '0' "
            + "WHERE t.id = #{id}")
    Map<String, Object> selectById(@Param("id") Long id);

    @Select("""
            SELECT COUNT(*) FROM lv_timeline
             WHERE case_id = #{caseId} AND event_date = #{eventDate} AND kind = #{kind}
            """)
    Integer countSame(@Param("caseId") Long caseId, @Param("eventDate") String eventDate, @Param("kind") String kind);

    @Insert("""
            INSERT INTO lv_timeline
              (case_id, event_date, kind, title, detail, amount, evidence_id, verified, create_by, create_time)
            VALUES
              (#{caseId}, #{eventDate}, #{kind}, #{title}, #{detail}, #{amount}, #{evidenceId},
               COALESCE(#{verified}, 0), #{createBy}, NOW())
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertTimeline(Map<String, Object> timeline);

    @Update("""
            <script>
            UPDATE lv_timeline
            SET id = id
            <if test="eventDate != null"> , event_date = #{eventDate} </if>
            <if test="kind != null"> , kind = #{kind} </if>
            <if test="title != null"> , title = #{title} </if>
            <if test="detail != null"> , detail = #{detail} </if>
            <if test="amount != null"> , amount = #{amount} </if>
            <if test="evidenceId != null"> , evidence_id = #{evidenceId} </if>
            <if test="verified != null"> , verified = #{verified} </if>
            WHERE id = #{id}
            </script>""")
    int updateTimeline(Map<String, Object> timeline);

    @Update("""
            <script>
            DELETE FROM lv_timeline
             WHERE id IN <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>""")
    int deleteTimeline(@Param("ids") List<Long> ids);

    @Update("UPDATE lv_timeline SET verified = #{verified} WHERE id = #{id}")
    int updateVerified(@Param("id") Long id, @Param("verified") Integer verified);

    /** 缺口分析：没有关联证据的事件 */
    @Select("""
            SELECT id, event_date AS eventDate, title, kind FROM lv_timeline
             WHERE case_id = #{caseId} AND (evidence_id IS NULL OR evidence_id = 0)
             ORDER BY event_date ASC, id ASC
            """)
    List<Map<String, Object>> selectOrphanEvents(@Param("caseId") Long caseId);

    @Select("SELECT COUNT(*) FROM lv_timeline WHERE case_id = #{caseId}")
    int countByCase(@Param("caseId") Long caseId);
}
