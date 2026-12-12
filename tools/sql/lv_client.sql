-- 客户管理（12 项增强第 1 项）
CREATE TABLE IF NOT EXISTS `lv_client` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '客户ID',
  `name` VARCHAR(200) NOT NULL COMMENT '客户名称',
  `short_name` VARCHAR(100) DEFAULT NULL COMMENT '简称',
  `client_type` VARCHAR(20) NOT NULL DEFAULT 'company' COMMENT 'company企业 individual个人 gov政府 other其他',
  `credit_code` VARCHAR(40) DEFAULT NULL COMMENT '统一社会信用代码/身份证号',
  `legal_person` VARCHAR(60) DEFAULT NULL COMMENT '法定代表人/联系人',
  `contact` VARCHAR(60) DEFAULT NULL COMMENT '主要联系人',
  `phone` VARCHAR(40) DEFAULT NULL COMMENT '联系电话',
  `email` VARCHAR(120) DEFAULT NULL COMMENT '邮箱',
  `address` VARCHAR(300) DEFAULT NULL COMMENT '地址',
  `level` VARCHAR(32) NOT NULL DEFAULT 'B' COMMENT '客户等级，如 A/B/C/普通',
  `source` VARCHAR(60) DEFAULT NULL COMMENT '来源：转介绍/老客户/网络/招投标/其他',
  `owner_id` BIGINT DEFAULT NULL COMMENT '承办律师 user_id',
  `owner_name` VARCHAR(60) DEFAULT NULL COMMENT '承办律师姓名',
  `dept_name` VARCHAR(60) DEFAULT NULL COMMENT '归属部门',
  `tags` VARCHAR(200) DEFAULT NULL COMMENT '标签，逗号分隔',
  `status` CHAR(1) NOT NULL DEFAULT '0' COMMENT '0合作中 1已结束',
  `note` VARCHAR(1000) DEFAULT NULL COMMENT '备注',
  `del_flag` CHAR(1) NOT NULL DEFAULT '0',
  `create_by` VARCHAR(64) DEFAULT NULL,
  `create_time` DATETIME DEFAULT NULL,
  `update_by` VARCHAR(64) DEFAULT NULL,
  `update_time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_client_name` (`name`),
  KEY `idx_client_owner` (`owner_id`),
  KEY `idx_client_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='律衡-客户档案';

-- 案件关联客户（幂等加列）
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='lvheng' AND TABLE_NAME='lv_case' AND COLUMN_NAME='client_id');
SET @s := IF(@c=0, 'ALTER TABLE `lv_case` ADD COLUMN `client_id` BIGINT DEFAULT NULL COMMENT ''关联客户ID'' AFTER `case_type`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 菜单行保留，但停用：客户已并入案件台账当事人。visible=1 且 status=1，侧栏和路由都不下发。
DELETE FROM sys_menu WHERE menu_id BETWEEN 3400 AND 3499;
INSERT INTO sys_menu(menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(3400,'客户管理',0,4,'lv/client',NULL,'','',1,0,'M','1','1','','peoples','admin',NOW(),'',NULL,'已并入案件台账，菜单停用'),
(3401,'客户档案',3400,1,'list','lvheng/client/List','','',1,0,'C','1','1','lv:client:list','user','admin',NOW(),'',NULL,'已并入案件台账，菜单停用');

-- 授权：所主任/律师/助理/财务 全部可见
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3400 AND 3499;
INSERT INTO sys_role_menu(role_id, menu_id) VALUES
(2100,3400),(2100,3401),(2101,3400),(2101,3401),(2102,3400),(2102,3401),(2104,3400),(2104,3401);
