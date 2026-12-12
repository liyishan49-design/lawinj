-- =============================================================================
-- V1__12_kb_self_heal.sql
-- 信源「失效自动恢复」需要的健康状态字段
--   fail_count    连续失败次数（成功即清零）
--   health        HEALTHY / DEGRADED（波动重试中）/ FAILED（待恢复）
--   next_retry_at 下次自动探活时间（指数退避 5m → 15m → 1h → 6h）
--   last_ok_at    最近一次成功抓取时间
-- 幂等：column 不存在才加。
-- =============================================================================

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'lv_kb_source' AND column_name = 'fail_count') = 0,
  'ALTER TABLE lv_kb_source ADD COLUMN fail_count INT NOT NULL DEFAULT 0 COMMENT ''连续失败次数''',
  'DO 0'));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'lv_kb_source' AND column_name = 'health') = 0,
  'ALTER TABLE lv_kb_source ADD COLUMN health VARCHAR(16) NOT NULL DEFAULT ''HEALTHY'' COMMENT ''HEALTHY/DEGRADED/FAILED''',
  'DO 0'));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'lv_kb_source' AND column_name = 'next_retry_at') = 0,
  'ALTER TABLE lv_kb_source ADD COLUMN next_retry_at DATETIME NULL COMMENT ''下次自动探活时间''',
  'DO 0'));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'lv_kb_source' AND column_name = 'last_ok_at') = 0,
  'ALTER TABLE lv_kb_source ADD COLUMN last_ok_at DATETIME NULL COMMENT ''最近成功抓取时间''',
  'DO 0'));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'lv_kb_source' AND index_name = 'idx_kb_source_heal') = 0,
  'ALTER TABLE lv_kb_source ADD INDEX idx_kb_source_heal (enabled, health, next_retry_at)',
  'DO 0'));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

-- 已有数据基线：上次成功的信源视为健康；其余保持 HEALTHY，等下一轮抓取判定
UPDATE lv_kb_source
   SET health = 'HEALTHY'
 WHERE health IS NULL OR health NOT IN ('HEALTHY', 'DEGRADED', 'FAILED');

UPDATE lv_kb_source
   SET last_ok_at = last_run_at
 WHERE last_ok_at IS NULL AND last_status = 'ok' AND last_run_at IS NOT NULL;
