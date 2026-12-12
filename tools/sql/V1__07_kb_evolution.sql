-- ===========================================================================
-- LawDesk 统一工作台 · V1__07 口径库补列与演进对照表（由 lawdesk-migration/scripts/import_kb.py 自动生成，勿手改）
--   源：D:\最高法实务答复与口径库\最高法实务答复与口径库.html（第 1975 行起）
--   安全：源文件前 1974 行（过期 Firebase token + 明文 Google apiKey）整段丢弃；
--         生成前对提取结果做过 AIza/firebase/googleapis/apiKey 扫描，结果为空。
-- ===========================================================================

SET NAMES utf8mb4;

SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'lv_kb_doc' AND column_name = 'publish_raw');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_kb_doc` ADD COLUMN `publish_raw` VARCHAR(64) NULL COMMENT ''原始发布日期文本（含括注）'' AFTER `publish_date`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'lv_kb_doc' AND column_name = 'validity_badge');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_kb_doc` ADD COLUMN `validity_badge` VARCHAR(32) NULL COMMENT ''时效徽标文案'' AFTER `validity_status`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns
           WHERE table_schema = DATABASE() AND table_name = 'lv_kb_doc' AND column_name = 'authority_badge');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_kb_doc` ADD COLUMN `authority_badge` VARCHAR(64) NULL COMMENT ''效力徽标文案'' AFTER `authority_level`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 口径演进对照（原 EVOLUTION_ROWS，字段与主表不同，单独建表）
CREATE TABLE IF NOT EXISTS `lv_kb_evolution` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `ext_id`          VARCHAR(64)  NOT NULL COMMENT '源 id，如 evo-labor-01',
  `dispute_topic`   VARCHAR(500) NOT NULL COMMENT '争议主题',
  `old_rule`        TEXT         NULL     COMMENT '旧口径',
  `new_rule`        TEXT         NULL     COMMENT '新口径',
  `doc_ref`         VARCHAR(255) NULL     COMMENT '依据文号',
  `effective_date`  VARCHAR(64)  NULL     COMMENT '生效日期文本（原文）',
  `legal_basis`     TEXT         NULL     COMMENT '法律依据',
  `transition_guidance` TEXT     NULL     COMMENT '衔接指引',
  `category`        VARCHAR(32)  NULL     COMMENT '业务分类（迁移时按主题词推断）',
  `status`          VARCHAR(16)  NOT NULL DEFAULT 'active',
  `hash`            CHAR(64)     NULL     COMMENT '内容指纹',
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_evo_ext` (`ext_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='口径演进对照（新旧规则）';

-- 校验：SHOW COLUMNS FROM lv_kb_doc;   -- 人工确认 publish_raw / validity_badge / authority_badge 三列存在
-- 校验：SHOW TABLES LIKE "lv_kb_evolution";
