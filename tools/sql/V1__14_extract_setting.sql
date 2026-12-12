-- =====================================================================
-- V1__14_extract_setting.sql
-- 「AI 智能提取案件材料」配置表：引擎 B（OpenAI 兼容大模型）参数，
-- 以及引擎选择的持久化。幂等：可重复执行。
-- =====================================================================

CREATE TABLE IF NOT EXISTS lv_extract_setting (
  k           VARCHAR(64)  NOT NULL COMMENT '配置键',
  v           VARCHAR(1024) NULL COMMENT '配置值',
  note        VARCHAR(200) NULL COMMENT '说明',
  update_time DATETIME     NULL COMMENT '更新时间',
  PRIMARY KEY (k)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='案件材料智能提取配置';

INSERT IGNORE INTO lv_extract_setting (k, v, note, update_time) VALUES
  ('ai_enabled', '', '是否启用大模型引擎（1/0，空=未配置则仅本地引擎）', NOW()),
  ('ai_base_url', '', 'OpenAI 兼容接口，如 https://api.deepseek.com/v1 或 http://127.0.0.1:11434/v1', NOW()),
  ('ai_api_key',  '', '接口密钥（仅服务端读取，不回显明文）', NOW()),
  ('ai_model',    '', '模型名，如 deepseek-chat / qwen2.5:14b', NOW()),
  ('ai_timeout',  '45', '大模型调用超时（秒）', NOW());

-- 当事人补充字段：抽取结果里的统一社会信用代码 / 证件号摘要
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema = DATABASE() AND table_name = 'lv_case' AND column_name = 'filing_date'
);
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE lv_case ADD COLUMN filing_date DATE NULL COMMENT ''立案日期'' AFTER hearing_date',
  'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
