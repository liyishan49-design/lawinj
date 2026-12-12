-- 给律衡四个角色授权菜单（幂等：先删后插）
-- 2100 所主任 / 2101 律师 / 2102 律师助理 / 2103 只读
SET NAMES utf8mb4;

DELETE rm FROM sys_role_menu rm WHERE rm.role_id IN (2100,2101,2102,2103);

-- ① 所主任：全部律衡业务菜单（3000-3199，不含隐藏别名 3103 以外的差异）
INSERT INTO sys_role_menu(role_id, menu_id)
SELECT 2100, menu_id FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;

-- ② 律师 / ③ 助理 / ④ 只读：业务菜单（不含「系统外工具」3140 及其子项、不含隐藏别名 3103）
INSERT INTO sys_role_menu(role_id, menu_id)
SELECT 2101, menu_id FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199 AND menu_id NOT IN (3140,3141,3103);
INSERT INTO sys_role_menu(role_id, menu_id)
SELECT 2102, menu_id FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199 AND menu_id NOT IN (3140,3141,3103);
INSERT INTO sys_role_menu(role_id, menu_id)
SELECT 2103, menu_id FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199 AND menu_id NOT IN (3140,3141,3103);

SELECT role_id, COUNT(*) AS menus FROM sys_role_menu WHERE role_id IN (2100,2101,2102,2103) GROUP BY role_id;
