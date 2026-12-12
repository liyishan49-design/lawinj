package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 口径库「自动联网增量更新」的持久层：设置、信源、条目去重、法条写入、演进关联、任务日志。
 */
@Mapper
public interface LvKbSyncMapper
{
    // ---------------------------------------------------------------- 设置

    @Select("SELECT k, v FROM lv_kb_setting")
    List<Map<String, Object>> selectSettings();

    @Insert("INSERT INTO lv_kb_setting(k, v, update_time) VALUES(#{k}, #{v}, NOW()) "
            + "ON DUPLICATE KEY UPDATE v = VALUES(v), update_time = NOW()")
    int upsertSetting(@Param("k") String k, @Param("v") String v);

    // ---------------------------------------------------------------- 信源

    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError, "
            + "fail_count AS failCount, health, next_retry_at AS nextRetryAt, last_ok_at AS lastOkAt "
            + "FROM lv_kb_source ORDER BY id")
    List<Map<String, Object>> selectAllSources();

    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError, "
            + "fail_count AS failCount, health, next_retry_at AS nextRetryAt, last_ok_at AS lastOkAt "
            + "FROM lv_kb_source WHERE id = #{id}")
    Map<String, Object> selectSource(@Param("id") Long id);

    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError, "
            + "fail_count AS failCount, health, next_retry_at AS nextRetryAt, last_ok_at AS lastOkAt "
            + "FROM lv_kb_source WHERE enabled = 1 ORDER BY id")
    List<Map<String, Object>> selectEnabledSources();

    @Update("UPDATE lv_kb_source SET enabled = #{enabled}, update_time = NOW() WHERE id = #{id}")
    int updateSourceEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    @Update("UPDATE lv_kb_source SET last_run_at = NOW(), last_status = #{status}, "
            + "last_error = #{error}, update_time = NOW() WHERE id = #{id}")
    int updateSourceRun(@Param("id") Long id, @Param("status") String status, @Param("error") String error);

    /** 抓取结果 + 自愈状态一次写回（成功清空 fail_count 并记为 HEALTHY） */
    @Update("UPDATE lv_kb_source SET last_run_at = NOW(), last_status = #{status}, last_error = #{error}, "
            + "fail_count = #{failCount}, health = #{health}, next_retry_at = #{nextRetryAt}, "
            + "last_ok_at = IF(#{status} = 'ok', NOW(), last_ok_at), update_time = NOW() WHERE id = #{id}")
    int updateSourceRunFull(@Param("id") Long id, @Param("status") String status, @Param("error") String error,
            @Param("failCount") int failCount, @Param("health") String health,
            @Param("nextRetryAt") java.util.Date nextRetryAt);

    /** 到期需要自动探活的信源（DEGRADED / FAILED） */
    @Select("SELECT id, code, label, url, kind, parser, enabled, interval_sec AS intervalSec, "
            + "last_run_at AS lastRunAt, last_status AS lastStatus, last_error AS lastError, "
            + "fail_count AS failCount, health, next_retry_at AS nextRetryAt, last_ok_at AS lastOkAt "
            + "FROM lv_kb_source WHERE enabled = 1 AND health IN ('DEGRADED', 'FAILED') "
            + "AND (next_retry_at IS NULL OR next_retry_at <= NOW()) ORDER BY next_retry_at")
    java.util.List<Map<String, Object>> selectHealCandidates();

    // ---------------------------------------------------------------- 条目

    @Select("SELECT id FROM lv_kb_doc WHERE hash = #{hash} LIMIT 1")
    Long selectDocIdByHash(@Param("hash") String hash);

    @Select("SELECT id, hash FROM lv_kb_doc WHERE source_url = #{url} LIMIT 1")
    Map<String, Object> selectDocByUrl(@Param("url") String url);

    @Select("SELECT COUNT(*) FROM lv_kb_doc WHERE fetched_at >= DATE_SUB(NOW(), INTERVAL #{days} DAY)")
    int countRecentDocs(@Param("days") int days);

    @Insert("INSERT INTO lv_kb_doc(ext_id, category, doc_category, source_channel, source_channel_label, "
            + "year, validity_status, validity_badge, authority_level, authority_badge, core_article, "
            + "doc_number, short_title, department, publish_date, publish_raw, question, gist, rationale, "
            + "practice_connection, action_steps, cited_laws, argument_text, keywords, source_url, hash, "
            + "status, fetched_at, create_time, update_time) VALUES("
            + "#{extId}, #{category}, #{docCategory}, #{sourceChannel}, #{sourceChannelLabel}, "
            + "#{year}, #{validityStatus}, #{validityBadge}, #{authorityLevel}, #{authorityBadge}, #{coreArticle}, "
            + "#{docNumber}, #{shortTitle}, #{department}, #{publishDate}, #{publishRaw}, #{question}, #{gist}, "
            + "#{rationale}, #{practiceConnection}, #{actionSteps}, #{citedLaws}, #{argumentText}, #{keywords}, "
            + "#{sourceUrl}, #{hash}, 'active', NOW(), NOW(), NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertDoc(Map<String, Object> row);

    @Update("UPDATE lv_kb_doc SET category = #{category}, doc_category = #{docCategory}, "
            + "short_title = #{shortTitle}, doc_number = #{docNumber}, department = #{department}, "
            + "publish_date = #{publishDate}, question = #{question}, gist = #{gist}, rationale = #{rationale}, "
            + "argument_text = #{argumentText}, keywords = #{keywords}, hash = #{hash}, "
            + "authority_level = #{authorityLevel}, fetched_at = NOW(), update_time = NOW() WHERE id = #{id}")
    int updateDoc(Map<String, Object> row);

    // ---------------------------------------------------------------- 法条

    @Select("SELECT id FROM lv_law WHERE name = #{name} LIMIT 1")
    Long selectLawIdByName(@Param("name") String name);

    @Insert("INSERT INTO lv_law(name, doc_no, short_name, law_type, status, effective_date, article_count, "
            + "source, create_by, create_time, remark) VALUES(#{name}, #{docNo}, #{shortName}, #{lawType}, "
            + "'in_force', #{effectiveDate}, 0, #{source}, 'kb-sync', NOW(), #{remark}) "
            + "ON DUPLICATE KEY UPDATE doc_no = VALUES(doc_no), effective_date = VALUES(effective_date), "
            + "remark = VALUES(remark)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int upsertLaw(Map<String, Object> row);

    @Select("SELECT COUNT(*) FROM lv_law_article WHERE law_id = #{lawId} AND no = #{no}")
    int countArticle(@Param("lawId") Long lawId, @Param("no") String no);

    @Insert("INSERT INTO lv_law_article(law_id, no, content) VALUES(#{lawId}, #{no}, #{content})")
    int insertArticle(@Param("lawId") Long lawId, @Param("no") String no, @Param("content") String content);

    @Update("UPDATE lv_law SET article_count = (SELECT COUNT(*) FROM lv_law_article WHERE law_id = #{lawId}) "
            + "WHERE id = #{lawId}")
    int refreshArticleCount(@Param("lawId") Long lawId);

    // ---------------------------------------------------------------- 演进

    @Select("SELECT id FROM lv_kb_evolution WHERE ext_id = #{extId} LIMIT 1")
    Long selectEvolutionId(@Param("extId") String extId);

    @Insert("INSERT INTO lv_kb_evolution(ext_id, dispute_topic, old_rule, new_rule, doc_ref, effective_date, "
            + "legal_basis, transition_guidance, category, status, hash, create_time, update_time) VALUES("
            + "#{extId}, #{disputeTopic}, #{oldRule}, #{newRule}, #{docRef}, #{effectiveDate}, "
            + "#{legalBasis}, #{transitionGuidance}, #{category}, 'active', #{hash}, NOW(), NOW())")
    int insertEvolution(Map<String, Object> row);

    // ---------------------------------------------------------------- 日志

    @Insert("INSERT INTO lv_kb_task_log(source_id, started_at, finished_at, fetched, inserted, updated, skipped, "
            + "result, message) VALUES(#{sourceId}, #{startedAt}, NOW(), #{fetched}, #{inserted}, #{updated}, "
            + "#{skipped}, #{result}, #{message})")
    int insertTaskLog(Map<String, Object> row);

    @Select("SELECT l.id, l.source_id AS sourceId, s.label AS sourceLabel, l.started_at AS startedAt, "
            + "l.finished_at AS finishedAt, l.fetched, l.inserted, l.updated, l.skipped, l.result, l.message "
            + "FROM lv_kb_task_log l LEFT JOIN lv_kb_source s ON s.id = l.source_id "
            + "ORDER BY l.id DESC LIMIT #{limit}")
    List<Map<String, Object>> selectTaskLogs(@Param("limit") int limit);

    @Delete("DELETE FROM lv_kb_task_log WHERE started_at < DATE_SUB(NOW(), INTERVAL #{days} DAY)")
    int purgeTaskLogs(@Param("days") int days);
}
