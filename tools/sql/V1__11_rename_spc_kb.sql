-- =============================================================================
-- V1__11_rename_spc_kb.sql
-- 全站更名：实务口径库 → 最高法实务答复库
--   3200 一级菜单  实务口径库 → 最高法实务答复库
--   3201 子菜单    口径检索   → 答复检索
--   3203 子菜单    口径收藏   → 答复收藏
-- 幂等：只按 menu_id 更新，重复执行结果一致。
-- =============================================================================

UPDATE sys_menu SET menu_name = '最高法实务答复库' WHERE menu_id = 3200 AND menu_name <> '最高法实务答复库';
UPDATE sys_menu SET menu_name = '答复检索'         WHERE menu_id = 3201 AND menu_name <> '答复检索';
UPDATE sys_menu SET menu_name = '答复收藏'         WHERE menu_id = 3203 AND menu_name <> '答复收藏';

-- 页面标题（若被写进字典/配置，一并纠正）
UPDATE sys_config SET config_value = '最高法实务答复库'
 WHERE config_key = 'lv.kb.title' AND config_value <> '最高法实务答复库';
