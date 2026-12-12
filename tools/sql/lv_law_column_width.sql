-- 法条库种子（tools/sql/lv_law_data.sql）里简称最长 81、备注最长 799。
-- 原表 short_name varchar(50)、remark varchar(500) 在 MySQL 严格模式下导入会失败。
-- 幂等：重复执行只改列宽，不删数据。
ALTER TABLE lv_law
  MODIFY COLUMN short_name varchar(120) DEFAULT '' COMMENT '简称',
  MODIFY COLUMN remark varchar(1000) DEFAULT NULL COMMENT '备注（含来源链接）';
