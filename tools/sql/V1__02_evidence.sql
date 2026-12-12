-- =============================================================================
-- LawDesk 统一工作台 · V1__02 证据链与案卷（原律诚 evidence/timeline/documents 等）
--   设计要点：
--   ① 全部以 case_id 为聚合根，外键 CASCADE，删除案件即清空案卷；
--   ② 表名统一加 lv_ 前缀，避免与 RuoYi 系统表/三方表冲突；
--   ③ 律诚原名 evidence（单数）→ lv_evidence；documents → lv_evidence_doc；
--      doc_pages → lv_evidence_page；finance → lv_finance_tx；timeline → lv_timeline；
--      mask_map → lv_mask_map。列名保持与律诚 SQLite 一致，降低迁移与前端改动成本。
-- 幂等：CREATE TABLE IF NOT EXISTS + information_schema 判断
-- =============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 证据清单（联动流③的数据源：文书模块据此生成证据目录）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_evidence` (
  `id`                  BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`             BIGINT       NOT NULL COMMENT 'lv_case.id',
  `side`                VARCHAR(16)  NOT NULL DEFAULT 'our' COMMENT '举证方：our/opp/third',
  `seq`                 INT          NULL COMMENT '证据序号（目录排序，可空则按 id）',
  `name`                VARCHAR(255) NOT NULL COMMENT '证据名称',
  `kind`                VARCHAR(32)  NOT NULL DEFAULT '书证' COMMENT '证据种类',
  `purpose`             TEXT         NULL COMMENT '证明目的',
  `cross_exam`          TEXT         NULL COMMENT '质证意见',
  `cross_exam_real`     TEXT         NULL COMMENT '质证-真实性',
  `cross_exam_legal`    TEXT         NULL COMMENT '质证-合法性',
  `cross_exam_relevance` TEXT        NULL COMMENT '质证-关联性',
  `pages`               VARCHAR(40)  NULL COMMENT '页码',
  `original`            VARCHAR(32)  NULL COMMENT '原件/复印件',
  `deficiency`          TEXT         NULL COMMENT '证据瑕疵',
  `verified`            TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已核实',
  `doc_id`              BIGINT       NULL COMMENT 'lv_evidence_doc.id',
  `page_no`             INT          NULL COMMENT '关联页码',
  `bbox`                VARCHAR(255) NULL COMMENT '原文定位框',
  `create_by`           VARCHAR(64)  NULL,
  `create_time`         DATETIME     NULL,
  `update_time`         DATETIME     NULL,
  `del_flag`            CHAR(1)      NOT NULL DEFAULT '0',
  `org_id`              BIGINT       NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ev_case` (`case_id`,`side`,`seq`),
  KEY `idx_ev_doc` (`doc_id`),
  CONSTRAINT `fk_ev_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-证据清单（原律诚 evidence）';

-- ---------------------------------------------------------------------------
-- 2. 案卷文件（OCR 来源）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_evidence_doc` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`     BIGINT       NOT NULL COMMENT 'lv_case.id',
  `name`        VARCHAR(255) NOT NULL COMMENT '文件名',
  `stored_path` VARCHAR(500) NULL COMMENT '相对存储路径（不上云，纯本地）',
  `ext`         VARCHAR(16)  NULL,
  `size`        BIGINT       NULL COMMENT '字节',
  `kind`        VARCHAR(32)  NULL COMMENT '材料分类',
  `pages_count` INT          NULL,
  `ocr_status`  VARCHAR(16)  NOT NULL DEFAULT 'none' COMMENT 'none/pending/done/fail',
  `note`        VARCHAR(1000) NULL,
  `hash`        CHAR(64)     NULL COMMENT 'sha256，防重复导入',
  `create_by`   VARCHAR(64)  NULL,
  `create_time` DATETIME     NULL,
  `del_flag`    CHAR(1)      NOT NULL DEFAULT '0',
  `org_id`      BIGINT       NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_edoc_case` (`case_id`,`kind`),
  KEY `idx_edoc_hash` (`hash`),
  CONSTRAINT `fk_edoc_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-案卷文件（原律诚 documents）';

-- ---------------------------------------------------------------------------
-- 3. 文件分页 + OCR 文本（检索与原文定位）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_evidence_page` (
  `id`         BIGINT   NOT NULL AUTO_INCREMENT,
  `doc_id`     BIGINT   NOT NULL COMMENT 'lv_evidence_doc.id',
  `page_no`    INT      NOT NULL,
  `image_path` VARCHAR(500) NULL COMMENT '页面图片相对路径',
  `text`       LONGTEXT NULL COMMENT 'OCR 文本',
  `width`      INT      NULL,
  `height`     INT      NULL,
  `words`      JSON     NULL COMMENT '词框坐标',
  `ocr`        VARCHAR(16) NULL COMMENT 'OCR 引擎/状态',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_page_doc_no` (`doc_id`,`page_no`),
  CONSTRAINT `fk_page_doc` FOREIGN KEY (`doc_id`) REFERENCES `lv_evidence_doc` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-文档分页与OCR（原律诚 doc_pages）';

-- ---------------------------------------------------------------------------
-- 4. 案卷时间轴
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_timeline` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`     BIGINT       NOT NULL COMMENT 'lv_case.id',
  `event_date`  DATE         NULL,
  `kind`        VARCHAR(32)  NULL COMMENT '事件类型',
  `title`       VARCHAR(255) NULL,
  `detail`      TEXT         NULL,
  `amount`      DECIMAL(14,2) NULL,
  `evidence_id` BIGINT       NULL COMMENT 'lv_evidence.id',
  `verified`    TINYINT      NOT NULL DEFAULT 0,
  `create_by`   VARCHAR(64)  NULL,
  `create_time` DATETIME     NULL,
  PRIMARY KEY (`id`),
  KEY `idx_tl_case` (`case_id`,`event_date`),
  CONSTRAINT `fk_tl_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-案卷时间轴（原律诚 timeline）';

-- ---------------------------------------------------------------------------
-- 5. 银行流水（金额事实抽取，供精算引用）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_finance_tx` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`      BIGINT       NOT NULL COMMENT 'lv_case.id',
  `doc_id`       BIGINT       NULL COMMENT 'lv_evidence_doc.id',
  `tx_date`      DATE         NULL,
  `amount`       DECIMAL(14,2) NULL,
  `direction`    VARCHAR(8)   NULL COMMENT 'in/out',
  `counterparty` VARCHAR(255) NULL,
  `summary`      VARCHAR(500) NULL,
  `balance`      DECIMAL(14,2) NULL,
  `raw`          TEXT         NULL,
  `create_time`  DATETIME     NULL,
  PRIMARY KEY (`id`),
  KEY `idx_fin_case` (`case_id`,`tx_date`),
  CONSTRAINT `fk_fin_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-银行流水（原律诚 finance）';

-- ---------------------------------------------------------------------------
-- 6. 脱敏映射（敏感数据真值只在本表，导出/展示走占位符）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_mask_map` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`     BIGINT       NOT NULL COMMENT 'lv_case.id',
  `kind`        VARCHAR(32)  NOT NULL COMMENT 'mobile/id_no/bank/...',
  `placeholder` VARCHAR(64)  NOT NULL,
  `original`    VARCHAR(255) NOT NULL,
  `create_time` DATETIME     NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mask_case` (`case_id`,`kind`,`placeholder`),
  CONSTRAINT `fk_mask_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-脱敏映射表（原律诚 mask_map）';
