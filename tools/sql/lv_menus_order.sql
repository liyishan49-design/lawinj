-- 侧栏一级顺序：合同1 / 案件研判2 / 案件3 / 法条4 / 成员5 / 文书撰写6 / 历史记录7（幂等）
UPDATE sys_menu SET order_num = 5 WHERE menu_id = 3200;
UPDATE sys_menu SET order_num = 6 WHERE menu_id = 3142;
UPDATE sys_menu SET order_num = 7 WHERE menu_id = 3102;
UPDATE sys_menu SET order_num = 4 WHERE menu_id = 3120;
UPDATE sys_menu SET order_num = 1 WHERE menu_id = 3000;
UPDATE sys_menu SET order_num = 2 WHERE menu_id = 3150;
UPDATE sys_menu SET order_num = 3 WHERE menu_id = 3100;
