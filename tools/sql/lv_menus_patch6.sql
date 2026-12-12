/* 菜单补丁 6：把律衡业务菜单排到若依系统菜单前面（避免「系统监控」插在合同与案件研判之间） */
UPDATE sys_menu SET order_num=1 WHERE menu_id=3000;  -- 合同
UPDATE sys_menu SET order_num=2 WHERE menu_id=3150;  -- 案件研判
UPDATE sys_menu SET order_num=3 WHERE menu_id=3100;  -- 案件
UPDATE sys_menu SET order_num=4 WHERE menu_id=3120;  -- 法条
UPDATE sys_menu SET order_num=5 WHERE menu_id=3142;  -- 文书撰写
UPDATE sys_menu SET order_num=6 WHERE menu_id=3102;  -- 历史记录
UPDATE sys_menu SET order_num=7 WHERE menu_id=1;     -- 系统管理
UPDATE sys_menu SET order_num=8 WHERE menu_id=2;     -- 系统监控
UPDATE sys_menu SET order_num=9 WHERE menu_id=3;     -- 系统工具
SELECT menu_id, menu_name, order_num, visible FROM sys_menu WHERE parent_id=0 AND menu_type IN ('M','C') ORDER BY order_num, menu_id;
