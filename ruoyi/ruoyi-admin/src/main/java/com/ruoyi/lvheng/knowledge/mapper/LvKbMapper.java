package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 实务口径库 Mapper（lv_kb_doc / lv_kb_evolution / lv_kb_bookmark / lv_kb_source / lv_kb_task_log）。
 *
 * @author lvheng
 */
public interface LvKbMapper
{
    String DOC_COLS = """
            d.id, d.ext_id AS extId, d.category, d.doc_category AS docCategory,
            d.source_channel AS sourceChannel, d.source_channel_label AS sourceChannelLabel,
            d.year, d.validity_status AS validityStatus, d.validity_note AS validityNote,
            d.validity_badge AS validityBadge, d.authority_level AS authorityLevel,
            d.authority_badge AS authorityBadge, d.core_article AS coreArticle,
            d.doc_number AS docNumber, d.short_title AS shortTitle, d.department,
            d.publish_date AS publishDate, d.publish_raw AS publishRaw, d.question, d.gist,
            d.rationale, d.practice_connection AS practiceConnection, d.action_steps AS actionSteps,
            CAST(d.cited_laws AS CHAR) AS citedLaws, d.argument_text AS argumentText,
            CAST(d.keywords AS CHAR) AS keywords, d.source_url AS sourceUrl,
            d.fetched_at AS fetchedAt, d.update_time AS updatedAt
            """;

    @Select("""
            <script>
            SELECT\s""" + DOC_COLS + """
              FROM lv_kb_doc d
             WHERE 1 = 1
            <if test="tokens != null and tokens.size() > 0">
            <foreach collection="tokens" item="t">
               AND (d.short_title LIKE CONCAT('%', #{t}, '%')
                    OR d.gist LIKE CONCAT('%', #{t}, '%')
                    OR d.rationale LIKE CONCAT('%', #{t}, '%')
                    OR d.question LIKE CONCAT('%', #{t}, '%')
                    OR d.argument_text LIKE CONCAT('%', #{t}, '%')
                    OR d.keywords LIKE CONCAT('%', #{t}, '%')
                    OR d.core_article LIKE CONCAT('%', #{t}, '%')
                    OR d.doc_number LIKE CONCAT('%', #{t}, '%')
                    OR d.practice_connection LIKE CONCAT('%', #{t}, '%'))
            </foreach>
            </if>
            <if test="category != null and category != ''"> AND d.category = #{category} </if>
            <if test="docCategory != null and docCategory != ''"> AND d.doc_category = #{docCategory} </if>
            <if test="validity != null and validity != ''"> AND d.validity_status = #{validity} </if>
            <if test="authority != null and authority != ''"> AND d.authority_level = #{authority} </if>
            <if test="sourceChannel != null and sourceChannel != ''"> AND d.source_channel = #{sourceChannel} </if>
            <if test="year != null"> AND d.year = #{year} </if>
             ORDER BY d.year DESC, d.id ASC
            </script>""")
    List<Map<String, Object>> search(@Param("tokens") List<String> tokens, @Param("category") String category,
            @Param("docCategory") String docCategory, @Param("validity") String validity,
            @Param("authority") String authority, @Param("sourceChannel") String sourceChannel,
            @Param("year") Integer year);

    /**
     * 宽松召回（阶段 3）：把长词切成二元片段后按 OR 命中。
     *
     * 场景：用户在正文里选中「违法解除劳动」，整词在口径库里没有同名表述，
     * 严格 AND 检索会得到 0 条。这里用 OR 放宽，再由 Java 侧按相关度排序，
     * 保证「选了一段话却什么都搜不到」不再发生。
     */
    @Select("""
            <script>
            SELECT\s""" + DOC_COLS + """
              FROM lv_kb_doc d
             WHERE 1 = 1
            <if test="tokens != null and tokens.size() > 0">
               AND (<foreach collection="tokens" item="t" separator=" OR ">
                    d.short_title LIKE CONCAT('%', #{t}, '%')
                    OR d.gist LIKE CONCAT('%', #{t}, '%')
                    OR d.rationale LIKE CONCAT('%', #{t}, '%')
                    OR d.question LIKE CONCAT('%', #{t}, '%')
                    OR d.argument_text LIKE CONCAT('%', #{t}, '%')
                    OR d.keywords LIKE CONCAT('%', #{t}, '%')
                    OR d.core_article LIKE CONCAT('%', #{t}, '%')
                    OR d.doc_number LIKE CONCAT('%', #{t}, '%')
                    OR d.practice_connection LIKE CONCAT('%', #{t}, '%')
               </foreach>)
            </if>
            <if test="category != null and category != ''"> AND d.category = #{category} </if>
            <if test="docCategory != null and docCategory != ''"> AND d.doc_category = #{docCategory} </if>
            <if test="validity != null and validity != ''"> AND d.validity_status = #{validity} </if>
            <if test="authority != null and authority != ''"> AND d.authority_level = #{authority} </if>
            <if test="sourceChannel != null and sourceChannel != ''"> AND d.source_channel = #{sourceChannel} </if>
            <if test="year != null"> AND d.year = #{year} </if>
             ORDER BY d.year DESC, d.id ASC
            </script>""")
    List<Map<String, Object>> searchAny(@Param("tokens") List<String> tokens, @Param("category") String category,
            @Param("docCategory") String docCategory, @Param("validity") String validity,
            @Param("authority") String authority, @Param("sourceChannel") String sourceChannel,
            @Param("year") Integer year);

    @Select("SELECT " + DOC_COLS + " FROM lv_kb_doc d WHERE d.id = #{id}")
    Map<String, Object> selectById(@Param("id") Long id);

    @Select("SELECT " + DOC_COLS + " FROM lv_kb_doc d WHERE d.ext_id = #{extId} LIMIT 1")
    Map<String, Object> selectByExtId(@Param("extId") String extId);

    /** 分面计数：分类/年份/效力/性质/信源 */
    @Select("SELECT d.category AS k, COUNT(*) AS c FROM lv_kb_doc d GROUP BY d.category ORDER BY c DESC")
    List<Map<String, Object>> facetCategory();

    @Select("SELECT d.year AS k, COUNT(*) AS c FROM lv_kb_doc d GROUP BY d.year ORDER BY d.year DESC")
    List<Map<String, Object>> facetYear();

    @Select("SELECT d.validity_status AS k, COUNT(*) AS c FROM lv_kb_doc d GROUP BY d.validity_status")
    List<Map<String, Object>> facetValidity();

    @Select("SELECT d.authority_level AS k, COUNT(*) AS c FROM lv_kb_doc d GROUP BY d.authority_level")
    List<Map<String, Object>> facetAuthority();

    @Select("SELECT d.source_channel AS k, d.source_channel_label AS label, COUNT(*) AS c "
            + "FROM lv_kb_doc d GROUP BY d.source_channel, d.source_channel_label ORDER BY c DESC")
    List<Map<String, Object>> facetSource();

    @Select("SELECT d.doc_category AS k, COUNT(*) AS c FROM lv_kb_doc d GROUP BY d.doc_category")
    List<Map<String, Object>> facetDocCategory();

    @Select("SELECT COUNT(*) FROM lv_kb_doc")
    int countAll();

    // ------------------------------------------------------------ 口径演进

    @Select("""
            <script>
            SELECT e.id, e.dispute_topic AS disputeTopic, e.old_rule AS oldRule, e.new_rule AS newRule,
                   e.doc_ref AS docRef, e.effective_date AS effectiveDate, e.legal_basis AS legalBasis,
                   e.transition_guidance AS transitionGuidance
              FROM lv_kb_evolution e
             WHERE 1 = 1
            <if test="tokens != null and tokens.size() > 0">
            <foreach collection="tokens" item="t">
               AND (e.dispute_topic LIKE CONCAT('%', #{t}, '%') OR e.old_rule LIKE CONCAT('%', #{t}, '%')
                    OR e.new_rule LIKE CONCAT('%', #{t}, '%') OR e.transition_guidance LIKE CONCAT('%', #{t}, '%')
                    OR e.doc_ref LIKE CONCAT('%', #{t}, '%') OR e.legal_basis LIKE CONCAT('%', #{t}, '%'))
            </foreach>
            </if>
             ORDER BY e.effective_date DESC, e.id ASC
            </script>""")
    List<Map<String, Object>> searchEvolution(@Param("tokens") List<String> tokens);

    // ------------------------------------------------------------ 书签

    @Select("""
            <script>
            SELECT b.id, b.doc_id AS docId, b.case_id AS caseId, b.create_time AS createTime,
                   d.short_title AS shortTitle, d.category, d.year, d.validity_status AS validityStatus,
                   d.core_article AS coreArticle
              FROM lv_kb_bookmark b JOIN lv_kb_doc d ON d.id = b.doc_id
             WHERE b.user_id = #{userId}
            <if test="caseId != null"> AND b.case_id = #{caseId} </if>
             ORDER BY b.create_time DESC
            </script>""")
    List<Map<String, Object>> selectBookmarks(@Param("userId") Long userId, @Param("caseId") Long caseId);

    @Select("SELECT doc_id FROM lv_kb_bookmark WHERE user_id = #{userId} AND doc_id = #{docId}")
    Long selectBookmarkId(@Param("userId") Long userId, @Param("docId") Long docId);

    @Insert("""
            INSERT INTO lv_kb_bookmark (user_id, doc_id, case_id, create_time)
            VALUES (#{userId}, #{docId}, #{caseId}, NOW())
            ON DUPLICATE KEY UPDATE case_id = VALUES(case_id)
            """)
    int insertBookmark(@Param("userId") Long userId, @Param("docId") Long docId, @Param("caseId") Long caseId);

    @Delete("DELETE FROM lv_kb_bookmark WHERE user_id = #{userId} AND doc_id = #{docId}")
    int deleteBookmark(@Param("userId") Long userId, @Param("docId") Long docId);

    // ------------------------------------------------------------ 信源与轮询

    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError "
            + "FROM lv_kb_source ORDER BY enabled DESC, id ASC")
    List<Map<String, Object>> selectSources();

    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError "
            + "FROM lv_kb_source WHERE enabled = 1 ORDER BY id ASC")
    List<Map<String, Object>> selectEnabledSources();

    @Update("UPDATE lv_kb_source SET last_run_at = NOW(), last_status = #{status}, last_error = #{error}, "
            + "update_time = NOW() WHERE id = #{id}")
    int updateSourceRun(@Param("id") Long id, @Param("status") String status, @Param("error") String error);

    @Insert("""
            INSERT INTO lv_kb_task_log (source_id, started_at, finished_at, fetched, inserted, updated, skipped, result, message)
            VALUES (#{sourceId}, #{startedAt}, NOW(), #{fetched}, #{inserted}, #{updated}, #{skipped}, #{result}, #{message})
            """)
    int insertTaskLog(Map<String, Object> log);

    @Select("SELECT l.id, l.source_id AS sourceId, s.label AS sourceLabel, l.started_at AS startedAt, "
            + "l.finished_at AS finishedAt, l.fetched, l.inserted, l.updated, l.skipped, l.result, l.message "
            + "FROM lv_kb_task_log l LEFT JOIN lv_kb_source s ON s.id = l.source_id "
            + "ORDER BY l.id DESC LIMIT 50")
    List<Map<String, Object>> selectTaskLogs();
}
