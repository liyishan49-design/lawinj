-- =============================================================================
-- LawDesk 统一工作台 · V1__04 实务口径库（原"最高法实务答复与口径库"）
--   原状：单文件静态 HTML，28 条硬编码 INITIAL_REPLIES，无后端、无表、
--         "30秒巡检守护"只是 setInterval 刷新文案，无任何网络请求。
--   本脚本把它变成真正的数据层：
--     lv_kb_doc       口径条目（字段与原 JSON 一一对应，便于原样导入）
--     lv_kb_source    信源配置（真轮询的开关、周期、解析器、健康状态）
--     lv_kb_task_log  轮询任务日志（抓取/解析/入库计数，失败原因）
--     lv_kb_bookmark  我的案卷（每个用户的书签，可挂 case_id）
-- 幂等：CREATE TABLE IF NOT EXISTS
-- =============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 口径条目
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_kb_doc` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `ext_id`             VARCHAR(64)  NOT NULL COMMENT '原数据 id，如 spc-labor-01',
  `category`           VARCHAR(32)  NULL COMMENT '劳动/民商事/刑事/执行…',
  `doc_category`       VARCHAR(32)  NULL COMMENT 'interpretation/reply/fada/case',
  `source_channel`     VARCHAR(32)  NULL COMMENT 'spc_official/spc_mohrss/spc_spp/spc_ipc/spc_pccz/npc_flk',
  `source_channel_label` VARCHAR(100) NULL COMMENT '信源中文名',
  `year`               INT          NULL,
  `validity_status`    VARCHAR(16)  NOT NULL DEFAULT 'valid' COMMENT 'valid/abolished',
  `validity_note`      VARCHAR(500) NULL,
  `authority_level`    VARCHAR(16)  NULL COMMENT 'binding/guidance/refer',
  `core_article`       VARCHAR(255) NULL COMMENT '核心条文',
  `doc_number`         VARCHAR(120) NULL COMMENT '文号',
  `short_title`        VARCHAR(255) NULL,
  `department`         VARCHAR(120) NULL,
  `publish_date`       DATE         NULL,
  `question`           TEXT         NULL COMMENT '问题',
  `gist`               TEXT         NULL COMMENT '要旨',
  `rationale`          TEXT         NULL COMMENT '法理',
  `practice_connection` TEXT        NULL COMMENT '实务关联',
  `action_steps`       TEXT         NULL COMMENT '实务操作',
  `cited_laws`         JSON         NULL COMMENT '引用法条数组',
  `argument_text`      TEXT         NULL COMMENT '说理段落（联动流②一键引用的正文）',
  `keywords`           JSON         NULL COMMENT '关键词数组',
  `source_url`         VARCHAR(500) NULL COMMENT '来源链接（抓取入库时填）',
  `hash`               CHAR(64)     NULL COMMENT '正文 sha256，去重用',
  `status`             VARCHAR(16)  NOT NULL DEFAULT 'active' COMMENT 'active/hidden/deleted',
  `fetched_at`         DATETIME     NULL COMMENT '抓取时间',
  `create_time`        DATETIME     NULL,
  `update_time`        DATETIME     NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kb_ext` (`ext_id`),
  KEY `idx_kb_cat_year` (`category`,`year`),
  KEY `idx_kb_channel_status` (`source_channel`,`status`),
  KEY `idx_kb_hash` (`hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-实务口径条目';

-- ---------------------------------------------------------------------------
-- 2. 信源配置（"多源自动轮询"的真正开关）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_kb_source` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `code`         VARCHAR(32)  NOT NULL COMMENT 'spc_official/spc_mohrss/spc_spp/spc_ipc/spc_pccz/npc_flk…',
  `label`        VARCHAR(100) NOT NULL COMMENT '信源中文名',
  `url`          VARCHAR(500) NULL COMMENT '入口地址',
  `kind`         VARCHAR(16)  NOT NULL DEFAULT 'html' COMMENT 'html/json/rss/manual',
  `parser`       VARCHAR(64)  NULL COMMENT '解析器标识，Java 端按此路由',
  `enabled`      TINYINT      NOT NULL DEFAULT 1,
  `interval_sec` INT          NOT NULL DEFAULT 86400 COMMENT '轮询周期（秒），默认每日',
  `last_run_at`  DATETIME     NULL,
  `last_status`  VARCHAR(16)  NULL COMMENT 'ok/fail/skip',
  `last_error`   VARCHAR(1000) NULL,
  `create_time`  DATETIME     NULL,
  `update_time`  DATETIME     NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kb_source_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-口径库信源配置';

-- ---------------------------------------------------------------------------
-- 3. 轮询日志
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_kb_task_log` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `source_id`   BIGINT      NULL COMMENT 'lv_kb_source.id',
  `started_at`  DATETIME    NULL,
  `finished_at` DATETIME    NULL,
  `fetched`     INT         NOT NULL DEFAULT 0 COMMENT '抓取条目数',
  `inserted`    INT         NOT NULL DEFAULT 0,
  `updated`     INT         NOT NULL DEFAULT 0,
  `skipped`     INT         NOT NULL DEFAULT 0,
  `result`      VARCHAR(16) NOT NULL DEFAULT 'ok' COMMENT 'ok/fail/partial',
  `message`     VARCHAR(1000) NULL,
  PRIMARY KEY (`id`),
  KEY `idx_kbtl_source_time` (`source_id`,`started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-口径库轮询日志';

-- ---------------------------------------------------------------------------
-- 4. 我的案卷（书签）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_kb_bookmark` (
  `id`          BIGINT   NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT   NOT NULL,
  `doc_id`      BIGINT   NOT NULL COMMENT 'lv_kb_doc.id',
  `case_id`     BIGINT   NULL COMMENT '可挂到具体案件',
  `create_time` DATETIME NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kb_bm` (`user_id`,`doc_id`),
  KEY `idx_kb_bm_case` (`case_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-口径书签';

-- ---------------------------------------------------------------------------
-- 5. 信源初值：口径原文里宣称的"10 大信源"，落成可被轮询的真实配置行
-- ---------------------------------------------------------------------------
INSERT INTO `lv_kb_source` (`code`,`label`,`url`,`kind`,`parser`,`enabled`,`interval_sec`,`create_time`)
VALUES
  ('spc_official','最高人民法院','https://www.court.gov.cn/','html','spc_official',1,86400,NOW()),
  ('spc_mohrss','人力资源和社会保障部','https://www.mohrss.gov.cn/','html','mohrss',1,86400,NOW()),
  ('spc_spp','最高人民检察院','https://www.spp.gov.cn/','html','spp',1,86400,NOW()),
  ('spc_ipc','中国裁判文书公开相关口径','https://www.court.gov.cn/zixun.html','html','generic',0,86400,NOW()),
  ('spc_pccz','政策解读与答记者问','https://www.court.gov.cn/','html','generic',0,86400,NOW()),
  ('npc_flk','国家法律法规数据库','https://flk.npc.gov.cn/','json','npc_flk',1,604800,NOW())
ON DUPLICATE KEY UPDATE `label` = VALUES(`label`);

-- ---------------------------------------------------------------------------
-- 6. 检索加速：中文全文索引（MySQL 8 内置 ngram 解析器）
--    若本机 MySQL 未编译 ngram，本语句会报 ERROR 1126，可整条跳过 —
--    应用层已提供 LIKE/关键词表回退路径（见 MIGRATION_PLAN 第 6.4 节）。
-- ---------------------------------------------------------------------------
SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_kb_doc' AND INDEX_NAME = 'ft_kb_text');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_kb_doc` ADD FULLTEXT INDEX `ft_kb_text` (`question`,`gist`,`rationale`,`argument_text`) WITH PARSER ngram', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
