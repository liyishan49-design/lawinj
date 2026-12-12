-- 期限责任人。已有库执行本脚本；新建库若已跑含 assignee 列的 lv_business_tables.sql 可再跑，幂等。
-- 用法：mysql --default-character-set=utf8mb4 lvheng < tools/sql/lv_deadline_assignee.sql
SET NAMES utf8mb4;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_deadline' AND COLUMN_NAME = 'assignee');
SET @s := IF(@c = 0,
    'ALTER TABLE `lv_deadline` ADD COLUMN `assignee` VARCHAR(64) NULL COMMENT ''期限责任人'' AFTER `label`',
    'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
