-- =============================================================================
-- LawDesk 统一工作台 · V1__01 案件主表扩展（module-case 核心）
--   目标：让 lv_case 成为全平台唯一案件主表，字段同时满足
--   ①律衡案件台账既有语义 ②律诚 cases 表迁移 ③精算/文书自动带入所需上下文
-- 幂等：可重复执行（information_schema 判断 + PREPARE/EXECUTE）
-- 用法：mysql --default-character-set=utf8mb4 -u lvheng -p lvheng < V1__01_case_core.sql
-- 依据：mysql 8.0.40 / utf8mb4_0900_ai_ci / InnoDB
-- =============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. lv_case 增补列
--    case_no       案号：律诚 cases.case_no 有，律衡无 → 全平台统一于此
--    case_type_code 归一化案由代码：labor/injury/commercial/criminal/enforce/general
--                   （lv_case.case_type 是自由文本+旧短码，不可用于程序分支）
--    amount        标的额：用户明确要求"案件上下文携带标的额"
--    facts         案件基础事实：精算/文书/合同审查自动带入的正文
--    stage         办案阶段：intake/hearing/enforce/closed（律诚 stage 语义）
--    hearing_date  开庭日期：律诚 next_hearing_date
--    source/legacy_id 来源系统与源库主键：迁移溯源 + 防止重复导入
-- ---------------------------------------------------------------------------
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_no');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_no` VARCHAR(100) NULL COMMENT ''案号，如（2026）鄂0102民初66号'' AFTER `name`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_type_code');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_type_code` VARCHAR(40) NOT NULL DEFAULT ''general'' COMMENT ''归一化案由代码：labor/injury/commercial/criminal/enforce/general'' AFTER `case_type_custom`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'amount');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `amount` DECIMAL(16,2) NULL COMMENT ''标的额（元），案件上下文的金额来源'' AFTER `case_type_code`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'facts');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `facts` TEXT NULL COMMENT ''案件基础事实，自动带入精算/文书/合同审查'' AFTER `amount`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'stage');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `stage` VARCHAR(32) NULL COMMENT ''办案阶段：intake/hearing/enforce/closed'' AFTER `status`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'hearing_date');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `hearing_date` DATE NULL COMMENT ''开庭日期'' AFTER `stage`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'filing_date');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `filing_date` DATE NULL COMMENT ''立案日期'' AFTER `hearing_date`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'source');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `source` VARCHAR(16) NOT NULL DEFAULT ''lvheng'' COMMENT ''来源：lvheng/lvcheng/import'' AFTER `org_id`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'legacy_id');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `legacy_id` VARCHAR(64) NULL COMMENT ''源系统主键（律诚 cases.id），迁移溯源用'' AFTER `source`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'archived');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `archived` TINYINT NOT NULL DEFAULT 0 COMMENT ''归档标记，列表默认过滤'' AFTER `legacy_id`', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 索引：案件中心的高频检索维度（案号 / 状态 / 阶段 / 案由代码 / 来源溯源）
SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'idx_case_no');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD INDEX `idx_case_no` (`case_no`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'idx_case_status_stage');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD INDEX `idx_case_status_stage` (`status`,`stage`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'idx_case_typecode');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD INDEX `idx_case_typecode` (`case_type_code`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'uk_case_legacy');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD UNIQUE KEY `uk_case_legacy` (`source`,`legacy_id`)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- ---------------------------------------------------------------------------
-- 2. lv_case_labor —— 律诚 cases 的劳动/工伤专用档案（1:1 扩展表）
--    只放回迁后仍属"劳动口径"的字段；案号/阶段/期限/开庭日期已上提到 lv_case
--    与 lv_deadline，当事人上提到 lv_case_party，不再重复存储。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_case_labor` (
  `id`                    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `case_id`               BIGINT       NOT NULL COMMENT 'lv_case.id',
  `region`                VARCHAR(64)  NULL COMMENT '统筹地区（社平工资/最低工资取值）',
  `worker_name`           VARCHAR(100) NULL COMMENT '劳动者姓名',
  `worker_id_no`          VARCHAR(64)  NULL COMMENT '劳动者身份证号（落库前须脱敏或加密）',
  `worker_phone`          VARCHAR(40)  NULL COMMENT '劳动者电话',
  `worker_address`        VARCHAR(255) NULL COMMENT '劳动者住址',
  `employer_name`         VARCHAR(200) NULL COMMENT '用人单位名称',
  `employer_credit_code`  VARCHAR(64)  NULL COMMENT '统一社会信用代码',
  `employer_legal_rep`    VARCHAR(100) NULL COMMENT '法定代表人',
  `employer_phone`        VARCHAR(40)  NULL COMMENT '单位电话',
  `employer_address`      VARCHAR(255) NULL COMMENT '单位地址',
  `position`              VARCHAR(100) NULL COMMENT '岗位',
  `entry_date`            DATE         NULL COMMENT '入职日期',
  `leave_date`            DATE         NULL COMMENT '离职日期',
  `wage_monthly`          DECIMAL(14,2) NULL COMMENT '月工资',
  `social_avg_wage`       DECIMAL(14,2) NULL COMMENT '社平工资（可覆盖地区默认值）',
  `injury_date`           DATE         NULL COMMENT '工伤发生日期',
  `disability_level`      VARCHAR(20)  NULL COMMENT '伤残等级',
  `medical_fee`           DECIMAL(14,2) NULL COMMENT '医疗费',
  `hospital_days`         INT          NULL COMMENT '住院天数',
  `nursing_days`          INT          NULL COMMENT '护理天数',
  `stop_work_months`      DECIMAL(8,2) NULL COMMENT '停工留薪月数',
  `transport_fee`         DECIMAL(14,2) NULL COMMENT '交通费',
  `terminated`            VARCHAR(20)  NULL COMMENT '是否已解除劳动关系',
  `insurance_paid`        VARCHAR(20)  NULL COMMENT '是否缴纳工伤保险',
  `termination_type`      VARCHAR(40)  NULL COMMENT '解除类型',
  `illegal_termination`   VARCHAR(20)  NULL COMMENT '是否违法解除',
  `overtime_weekday`      DECIMAL(10,2) NULL COMMENT '平日加班小时',
  `overtime_weekend`      DECIMAL(10,2) NULL COMMENT '休息日加班小时',
  `overtime_holiday`      DECIMAL(10,2) NULL COMMENT '法定节假日加班小时',
  `annual_leave_days`     DECIMAL(10,2) NULL COMMENT '未休年假天数',
  `unsigned_months`       INT          NULL COMMENT '未签书面合同月数',
  `arrears_wage`          DECIMAL(14,2) NULL COMMENT '拖欠工资金额',
  `arbitration_commission` DECIMAL(14,2) NULL COMMENT '仲裁请求合计',
  `specials`              JSON         NULL COMMENT '律诚 specials 原样保留',
  `case_subtype`          VARCHAR(200) NULL COMMENT '律诚细分案由',
  `lawyer`                VARCHAR(100) NULL COMMENT '律诚记录的承办律师姓名',
  `notes`                 TEXT         NULL COMMENT '律诚 notes',
  `summary`               TEXT         NULL COMMENT '律诚 summary',
  `create_time`           DATETIME     NULL,
  `update_time`           DATETIME     NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_labor_case` (`case_id`),
  KEY `idx_labor_region` (`region`),
  CONSTRAINT `fk_labor_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-劳动/工伤案件专用档案（原律诚 cases）';

-- ---------------------------------------------------------------------------
-- 3. lv_calc_result —— 精算产出（module-calc）
--    联动流①的落点：精算结果必须回挂 case_id 并留下可复算的输入快照
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_calc_result` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `case_id`      BIGINT       NOT NULL COMMENT 'lv_case.id',
  `module`       VARCHAR(32)  NOT NULL COMMENT '计算模块：injury/labor/...',
  `input_json`   JSON         NULL COMMENT '计算输入快照（可复算）',
  `result_json`  JSON         NULL COMMENT '计算结果明细',
  `total_amount` DECIMAL(16,2) NULL COMMENT '请求合计金额',
  `title`        VARCHAR(255) NULL COMMENT '结果标题，如"工伤待遇精算表"',
  `doc_id`       BIGINT       NULL COMMENT '回挂 lv_document.id（导出为文书时）',
  `engine`       VARCHAR(32)  NOT NULL DEFAULT 'java' COMMENT 'java（阶段1重写）/ python（旧侧车）',
  `create_by`    VARCHAR(64)  NULL,
  `create_time`  DATETIME     NULL,
  PRIMARY KEY (`id`),
  KEY `idx_calc_case` (`case_id`,`module`,`create_time`),
  CONSTRAINT `fk_calc_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-精算结果（原律诚 calc.py 产出）';

-- ---------------------------------------------------------------------------
-- 4. lv_case_link —— 通用"产出物→案件"关系表（兜底）
--    给没有独立业务表、或跨模块临时产物（AI 摘要、导出件、快照）一个统一挂载点，
--    同时作为三条联动流的审计面。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_case_link` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `case_id`     BIGINT      NOT NULL COMMENT 'lv_case.id',
  `module`      VARCHAR(32) NOT NULL COMMENT 'case/calc/knowledge/document/approval',
  `ref_type`    VARCHAR(64) NOT NULL COMMENT '业务对象类型，如 evidence_bundle',
  `ref_id`      VARCHAR(64) NULL COMMENT '业务对象主键',
  `title`       VARCHAR(255) NULL,
  `create_by`   VARCHAR(64) NULL,
  `create_time` DATETIME    NULL,
  PRIMARY KEY (`id`),
  KEY `idx_link_case` (`case_id`,`module`),
  KEY `idx_link_ref` (`ref_type`,`ref_id`),
  CONSTRAINT `fk_link_case` FOREIGN KEY (`case_id`) REFERENCES `lv_case` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-案件与各模块产出物关联';

-- ---------------------------------------------------------------------------
-- 5. 存量归一化：为已有 lv_case 行补 case_type_code（旧案由短码 → 归一代码）
-- ---------------------------------------------------------------------------
UPDATE `lv_case` SET `case_type_code` = 'labor'
 WHERE `case_type_code` = 'general'
   AND (`case_type` IN ('sale','loan') OR `case_type` LIKE '%劳动%' OR `case_type` LIKE '%工伤%' OR `case_type` LIKE '%仲裁%');

UPDATE `lv_case` SET `case_type_code` = 'commercial'
 WHERE `case_type_code` = 'general'
   AND (`case_type` LIKE '%合同%' OR `case_type` LIKE '%公司%' OR `case_type` LIKE '%买卖%' OR `case_type` LIKE '%借贷%');

UPDATE `lv_case` SET `case_type_code` = 'criminal'
 WHERE `case_type_code` = 'general' AND (`case_category` = '刑事' OR `case_type` LIKE '%刑%');

-- 已有案由分大类但未给 code 的，至少落到 civil
UPDATE `lv_case` SET `case_type_code` = 'civil'
 WHERE `case_type_code` = 'general' AND `case_category` = '民事';
