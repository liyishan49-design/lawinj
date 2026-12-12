-- 部门负责人 + 财务角色（幂等）
UPDATE sys_dept SET leader = '张律师' WHERE dept_id = 2102;
UPDATE sys_dept SET leader = '李律师' WHERE dept_id = 2103;
UPDATE sys_dept SET leader = '所主任' WHERE dept_id = 2100;
UPDATE sys_dept SET leader = '律衡管理员' WHERE dept_id = 2101;
DELETE FROM sys_role WHERE role_id = 2104;
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, remark)
VALUES (2104, '财务复核', 'finance', 5, '4', 1, 1, '0', '0', 'admin', NOW(), '金额超过阈值的财务复核节点');
DELETE FROM sys_user_role WHERE user_id = 2103 AND role_id = 2104;
INSERT INTO sys_user_role (user_id, role_id) VALUES (2103, 2104);
DELETE FROM sys_role_menu WHERE role_id = 2104;
INSERT INTO sys_role_menu (role_id, menu_id) VALUES (2104, 3200), (2104, 3210);
