/* ============================================================================
   律衡 · 菜单补丁 5 · 导航归位（去掉「系统外工具」这一层）
   ----------------------------------------------------------------------------
   问题：3140「系统外工具」是个临时容器，名字难懂；文书撰写挂在它下面。

   调整：
     1. 3142 文书撰写 升为一级（parent 0，path lv/draft，component 不变）
     2. 3140 系统外工具 整组隐藏（visible=1，数据保留）
     3. 3143 期限计算（还是占位页）一并隐藏，等真做完再放出来
     4. 一级菜单顺序：合同 1 / 案件研判 2 / 案件 3 / 法条 4 / 文书撰写 5 / 历史记录 6

   幂等：重复执行结果一致。
   回滚：
     UPDATE sys_menu SET parent_id=3140, path='draft', order_num=2 WHERE menu_id=3142;
     UPDATE sys_menu SET visible='0' WHERE menu_id IN (3140,3143);
============================================================================ */

UPDATE sys_menu SET parent_id=0, path='lv/draft', menu_name='文书撰写', order_num=5, visible='0' WHERE menu_id=3142;
UPDATE sys_menu SET visible='1' WHERE menu_id IN (3140, 3143);

UPDATE sys_menu SET order_num=1 WHERE menu_id=3000;
UPDATE sys_menu SET order_num=2 WHERE menu_id=3150;
UPDATE sys_menu SET order_num=3 WHERE menu_id=3100;
UPDATE sys_menu SET order_num=4 WHERE menu_id=3120;
UPDATE sys_menu SET order_num=6 WHERE menu_id=3102;

SELECT menu_id, menu_name, path, parent_id, order_num, visible FROM sys_menu
 WHERE menu_id IN (3000,3100,3102,3120,3140,3142,3143,3150) ORDER BY order_num, menu_id;
