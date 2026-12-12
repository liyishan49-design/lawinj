-- =============================================================================
-- LawDesk 统一工作台 · V1__03 业务表补 case_id（联动流的物理基础）
--   现状核对（live information_schema，2026-12-02）：
--     全库仅 lv_case_party.case_id、lv_deadline.case_id 两个真外键列；
--     lv_seal_use 只有 case_ref VARCHAR(100) 文本字段。
--     以下表格由本脚本补齐：lv_contract / lv_document / lv_review_result /
--     lv_case_analysis / lv_caselaw_query / lv_history / lv_approval /
--     lv_batch_job / lv_seal_use / lv_ai_call
--   索引名规则：idx_<table>_case
-- 幂等：可重复执行。
-- 说明：不建外键约束 — 业务表存在历史数据与软删除（del_flag='2'），
--       外键会阻断删除案件与批量清理；改由应用层校验 + 索引保证查询性能。
-- =============================================================================
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `lv_add_case_col`;
DELIMITER $$
CREATE PROCEDURE `lv_add_case_col`(IN t VARCHAR(64))
BEGIN
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS
       WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = t AND COLUMN_NAME = 'case_id') = 0 THEN
    SET @s = CONCAT('ALTER TABLE `', t, '` ADD COLUMN `case_id` BIGINT NULL COMMENT ''关联案件 lv_case.id（空=未挂案件）''');
    PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
  END IF;

  IF (SELECT COUNT(*) FROM information_schema.STATISTICS
       WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = t AND INDEX_NAME = CONCAT('idx_', t, '_case')) = 0 THEN
    SET @s = CONCAT('ALTER TABLE `', t, '` ADD INDEX `idx_', t, '_case` (`case_id`)');
    PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
  END IF;
END$$
DELIMITER ;

CALL lv_add_case_col('lv_contract');        -- 合同（联动流：案件→合同审查）
CALL lv_add_case_col('lv_document');        -- 文书（联动流①③的产出回挂）
CALL lv_add_case_col('lv_review_result');   -- 审查结果（冗余加速列，由 contract 反填）
CALL lv_add_case_col('lv_case_analysis');   -- 案例分析
CALL lv_add_case_col('lv_caselaw_query');   -- 类案检索留档
CALL lv_add_case_col('lv_history');         -- 历史记录（检索/生成足迹）
CALL lv_add_case_col('lv_approval');        -- 用印审批
CALL lv_add_case_col('lv_batch_job');       -- 批量审查任务
CALL lv_add_case_col('lv_seal_use');        -- 用印记录
CALL lv_add_case_col('lv_ai_call');         -- AI 调用（按案件归集成本）

DROP PROCEDURE IF EXISTS `lv_add_case_col`;

-- ---------------------------------------------------------------------------
-- lv_seal_use.case_ref（文本："案号" 或 "案件名称"）回填 case_id
-- ---------------------------------------------------------------------------
UPDATE `lv_seal_use` s
  JOIN `lv_case` c
    ON (c.`case_no` IS NOT NULL AND s.`case_ref` = c.`case_no`)
    OR (s.`case_ref` = c.`name`)
   SET s.`case_id` = c.`id`
 WHERE s.`case_id` IS NULL AND s.`case_ref` IS NOT NULL AND s.`case_ref` <> '';

-- ---------------------------------------------------------------------------
-- lv_review_result.case_id 从 lv_contract 反填
-- ---------------------------------------------------------------------------
UPDATE `lv_review_result` r
  JOIN `lv_contract` c ON c.`id` = r.`contract_id`
   SET r.`case_id` = c.`case_id`
 WHERE r.`case_id` IS NULL AND c.`case_id` IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 复合索引：按案件过滤 + 时间倒序（列表页默认查询形态）
-- ---------------------------------------------------------------------------
SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_document' AND INDEX_NAME = 'idx_document_case_time');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_document` ADD INDEX `idx_document_case_time` (`case_id`,`create_time`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_contract' AND INDEX_NAME = 'idx_contract_case_time');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_contract` ADD INDEX `idx_contract_case_time` (`case_id`,`create_time`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_history' AND INDEX_NAME = 'idx_history_case_time');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_history` ADD INDEX `idx_history_case_time` (`case_id`,`create_time`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
