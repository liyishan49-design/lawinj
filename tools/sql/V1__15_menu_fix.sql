-- =====================================================================
-- V1__15_menu_fix.sql
-- 修正菜单归属（幂等，可重复执行）
--   1) 案件中心的「案件目录」恢复为原名「案件台账」
--   2) 「法条」「审批中心」从「文书与台账」下移出，恢复为一级菜单
-- 说明：仅调整 sys_menu 的 parent_id / order_num / menu_name，
--       不改动任何页面组件与数据表。
-- =====================================================================

UPDATE sys_menu SET menu_name = '案件台账'
 WHERE menu_id = 3500;

UPDATE sys_menu SET parent_id = 0, order_num = 4
 WHERE menu_id = 3120;

UPDATE sys_menu SET parent_id = 0, order_num = 5
 WHERE menu_id = 3300;
