-- 律衡初始化数据：部门、角色、演示账号
-- 幂等：先删后插（只清理本脚本负责的 id 段 2100-2199）
SET NAMES utf8mb4;

-- ============ 部门（律所） ============
DELETE FROM sys_dept WHERE dept_id BETWEEN 2100 AND 2199;
INSERT INTO sys_dept (dept_id, parent_id, ancestors, dept_name, order_num, leader, phone, email, status, del_flag, create_by, create_time) VALUES
 (2100, 0,   '0',       '律衡律师事务所', 1, '主任', '01000000000', 'office@lvheng.local', '0', '0', 'admin', NOW()),
 (2101, 2100,'0,2100',  '合伙人',         1, '',     '',             '',                   '0', '0', 'admin', NOW()),
 (2102, 2100,'0,2100',  '诉讼部',         2, '',     '',             '',                   '0', '0', 'admin', NOW()),
 (2103, 2100,'0,2100',  '非诉部',         3, '',     '',             '',                   '0', '0', 'admin', NOW()),
 (2104, 2100,'0,2100',  '行政部',         4, '',     '',             '',                   '0', '0', 'admin', NOW());

-- ============ 角色 ============
DELETE FROM sys_role WHERE role_id BETWEEN 2100 AND 2199;
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, remark) VALUES
 (2100, '律所管理员', 'firmAdmin', 1, '1', 1, 1, '0', '0', 'admin', NOW(), '可管理本所用户与全部业务数据'),
 (2101, '律师',       'lawyer',    2, '4', 1, 1, '0', '0', 'admin', NOW(), '只能用本人数据；合同/案件/文书'),
 (2102, '律师助理',   'assistant', 3, '4', 1, 1, '0', '0', 'admin', NOW(), '协助起草，权限较律师受限'),
 (2103, '只读',       'viewer',    4, '4', 1, 1, '0', '0', 'admin', NOW(), '只能查看，不能新增修改');

-- ============ 演示账号（复用 admin 的 BCrypt 哈希，即上游初始口令） ============
DELETE FROM sys_user_role WHERE user_id BETWEEN 2100 AND 2199;
DELETE FROM sys_user WHERE user_id BETWEEN 2100 AND 2199;
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
SELECT 2100, 2102, 'lawyer01', '张律师', '00', 'lawyer01@lvheng.local', '13800000001', '0', '', u.password, '0', '0', '', NULL, NOW(), 'admin', NOW(), '演示账号·律师'
FROM sys_user u WHERE u.user_id = 1;
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
SELECT 2101, 2103, 'lawyer02', '李律师', '00', 'lawyer02@lvheng.local', '13800000002', '1', '', u.password, '0', '0', '', NULL, NOW(), 'admin', NOW(), '演示账号·律师'
FROM sys_user u WHERE u.user_id = 1;
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
SELECT 2102, 2102, 'assist01', '王助理', '00', 'assist01@lvheng.local', '13800000003', '1', '', u.password, '0', '0', '', NULL, NOW(), 'admin', NOW(), '演示账号·助理'
FROM sys_user u WHERE u.user_id = 1;
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
SELECT 2103, 2100, 'firmadmin', '所主任', '00', 'firmadmin@lvheng.local', '13800000004', '0', '', u.password, '0', '0', '', NULL, NOW(), 'admin', NOW(), '演示账号·律所管理员'
FROM sys_user u WHERE u.user_id = 1;

INSERT INTO sys_user_role (user_id, role_id) VALUES
 (2100, 2101),
 (2101, 2101),
 (2102, 2102),
 (2103, 2100);

-- admin 也挂律所管理员角色，方便演示
INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES (1, 2100);
