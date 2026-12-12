/* ============================================================================
   菜单补丁 7：把「期限计算」从隐藏的「系统外工具」组挪到「案件研判」组，并指向真实页面

   用法（幂等，可重复执行；本文件不会自动执行，需人工确认后运行，-p 后换成真实密码）：
     mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_menus_patch7.sql

   背景：
     - menu_id 3143「期限计算」原来是占位页（lvheng/contract/Placeholder），
       挂在 3140「系统外工具」组下，该组已整体隐藏（visible='1'）。
     - 现在期限计算页已实现（ruoyi-ui/src/views/lvheng/case/Deadline.vue），
       需要改成真实 component 并显示到侧栏「案件研判」下，排第 3 位。

   变更内容（仅 3143 一行）：
     parent_id = 3150（案件研判）
     menu_name = '期限计算'
     path      = 'deadline'（最终路由 /lv/case-study/deadline）
     component = 'lvheng/case/Deadline'
     perms     = 'lv:deadline:calc'
     menu_type = 'C'（菜单/页面）
     visible   = '0'（显示）、status = '0'（正常）、order_num = 3、icon = 'date'

   幂等性：
     先 DELETE menu_id=3143 再 INSERT，重复执行不会主键冲突、也不会产生重复菜单。
     3140「系统外工具」组保持隐藏（重复执行同样安全）。

   完整路径写法（在任意目录执行）：
     D:\律衡\mysql\bin\mysql.exe -ulvheng -p<密码> --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus_patch7.sql

   回滚（把 3143 还原成占位页并挂回 3140）：
     DELETE FROM sys_menu WHERE menu_id = 3143;
     INSERT INTO sys_menu
       (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
        is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
        create_time, update_by, update_time, remark)
     VALUES
       (3143, '期限计算', 3140, 3, 'deadline', 'lvheng/contract/Placeholder', '', '', 1, 0,
        'C', '1', '0', '', '#', 'admin', SYSDATE(), '', NULL, '诉讼时效 / 上诉期 / 举证期限计算');

   注意：
     - 不改 sys_role_menu：admin 为超管（userId=1），getRouters 返回全部菜单；
       普通角色要用这个页面，再手工往 sys_role_menu 插 (role_id, 3143)。
     - 前端菜单是登录后由 /getRouters 动态下发的，改完需退出重登（或刷新）才看到新菜单。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 幂等清理：先删掉 3143（无论它现在是占位页还是旧的真实页）
   --------------------------------------------------------------------------- */
DELETE FROM sys_menu WHERE menu_id = 3143;

/* ---------------------------------------------------------------------------
   2. 重新插入 3143：挂到 3150「案件研判」下，指向真实页面
      字段取值与相邻菜单保持一致：is_frame=1、is_cache=0、create_by='admin'
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3143, '期限计算', 3150, 3, 'deadline', 'lvheng/case/Deadline', '', '', 1, 0,
   'C', '0', '0', 'lv:deadline:calc', 'date', 'admin', SYSDATE(), '', NULL,
   '上诉期 / 答辩期 / 举证期限 / 申请执行期间计算，支持周末顺延与写入台账');

/* ---------------------------------------------------------------------------
   3. 3140「系统外工具」组继续保持隐藏（原占位页已挪走，该组只剩隐藏入口）
   --------------------------------------------------------------------------- */
UPDATE sys_menu SET visible = '1', update_by = 'admin', update_time = SYSDATE()
 WHERE menu_id = 3140;

/* ---------------------------------------------------------------------------
   4. 自检：执行后应看到 3143 = 期限计算 / 3150 / deadline / lvheng/case/Deadline /
      C / visible=0 / status=0 / order_num=3 / lv:deadline:calc / date
   --------------------------------------------------------------------------- */
SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type,
       visible, status, perms, icon
  FROM sys_menu
 WHERE menu_id IN (3140, 3150, 3143)
 ORDER BY menu_id;
