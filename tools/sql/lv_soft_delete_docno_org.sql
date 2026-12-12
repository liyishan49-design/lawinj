SET NAMES utf8mb4;
USE lvheng;

-- ===== 1. 软删除 del_flag（文档型业务表） =====
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_contract' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_contract` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_case' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_case` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_case_analysis' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_case_analysis` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_caselaw_query' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_caselaw_query` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_document' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_document` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_history' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_history` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_template' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_template` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_review_result' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_review_result` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_review_rule' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_review_rule` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_version_compare' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_version_compare` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_deadline' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_deadline` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_seal_use' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_seal_use` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_approval' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_approval` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_approval_node' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_approval_node` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_approval_cc' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_approval_cc` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_approval_delegate' AND column_name='del_flag');
SET @s := IF(@c=0, 'ALTER TABLE `lv_approval_delegate` ADD COLUMN `del_flag` char(1) NOT NULL DEFAULT ''0'' COMMENT ''删除标志（0=存在 1=删除）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ===== 2. 法条文号 doc_no =====
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_law' AND column_name='doc_no');
SET @s := IF(@c=0, 'ALTER TABLE `lv_law` ADD COLUMN `doc_no` varchar(64) DEFAULT '''' COMMENT ''发文文号'' AFTER name', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ===== 3. org_id 组织预留 =====
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_contract' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_contract` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_case' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_case` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_document' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_document` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_history' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_history` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_template' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_template` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_client' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_client` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_review_rule' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_review_rule` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='lvheng' AND table_name='lv_approval' AND column_name='org_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_approval` ADD COLUMN `org_id` bigint NOT NULL DEFAULT 0 COMMENT ''组织ID（预留，0=默认组织）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;
