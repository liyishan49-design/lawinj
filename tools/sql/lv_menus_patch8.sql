/* ============================================================================
   菜单补丁 8：新增「成员」目录（3200）与「成员状态」页面（3210）

   用法（幂等，可重复执行；本文件不会自动执行，需人工确认后运行，-p 后换成真实密码）：
     mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_menus_patch8.sql

   背景：
     - 「成员状态」页（ruoyi-ui/src/views/lvheng/member/Presence.vue）已实现，
       接口前缀 /lv/presence，页面需要一条侧栏入口。
     - 侧栏第一层新增「成员」目录（menu_id 3200），其下挂「成员状态」
       （menu_id 3210，component = 'lvheng/member/Presence'，路由 /lv/member/presence）。

   变更内容：
     - sys_menu 新增 2 行：
         3200 成员      parent 0    order 4  path lv/member          type M  icon peoples
         3210 成员状态  parent 3200 order 1  path presence           type C  icon people
     - sys_role_menu 新增 8 行（2100 律所管理员 / 2101 律师 / 2102 律师助理 / 2103 只读
       各授权 3200 + 3210）。admin 为超管（userId=1），getRouters 返回全部菜单，无需授权。

    注意：
     - 3200 的 order_num = 4，与现有「法条」（3120，order 4）并列；RuoYi 同级 order_num
       相同时按 menu_id 升序，所以「成员」排「法条」之后、「文书撰写」（order 5）之前。
       如需严格唯一，改成 4.5 之类的整数请另议（order_num 为 int，可取 4 后手工调）。
     - 前端菜单是登录后由 /getRouters 动态下发的，执行完需退出重登（或刷新页面）才看到新菜单。
     - 3210 仅授予 4 个非超管角色；若还有自定义角色要用该页面，需另插 (role_id, 3210)。

   幂等性：
     先 DELETE sys_role_menu 中 3200/3210 的授权，再 DELETE sys_menu 的 3200/3210，
     最后重新 INSERT（注意顺序：先删子表授权，再删菜单，避免悬挂授权行）。
     sys_role_menu 是 (role_id, menu_id) 联合主键，重复执行不会主键冲突。

   回滚：
     DELETE FROM sys_role_menu WHERE menu_id IN (3200, 3210);
     DELETE FROM sys_menu WHERE menu_id IN (3200, 3210);
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 幂等清理：先删授权（子表），再删菜单（父表）
   --------------------------------------------------------------------------- */
DELETE FROM sys_role_menu WHERE menu_id IN (3200, 3210);

DELETE FROM sys_menu WHERE menu_id IN (3200, 3210);

/* ---------------------------------------------------------------------------
   2. 一级目录「成员」：parent_id = 0，menu_type = 'M'，无 component / perms
      字段取值与相邻一级目录（3000 合同、3150 案件研判）保持一致：
      is_frame=1、is_cache=0、create_by='admin'
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3200, '成员', 0, 4, 'lv/member', NULL, '', '', 1, 0,
   'M', '1', '1', '', 'peoples', 'admin', SYSDATE(), '', NULL,
   '已停用：成员入口不再单独挂侧栏');

/* ---------------------------------------------------------------------------
   3. 二级页面「成员状态」：挂 3200 下，指向 lvheng/member/Presence
      最终路由：/lv/member/presence
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3210, '成员状态', 3200, 1, 'presence', 'lvheng/member/Presence', '', '', 1, 0,
   'C', '1', '1', 'lv:presence:list', 'people', 'admin', SYSDATE(), '', NULL,
   '已停用：不再作为独立菜单');

/* ---------------------------------------------------------------------------
   4. 角色授权：2100 律所管理员 / 2101 律师 / 2102 律师助理 / 2103 只读，
      每个角色各授 3200 + 3210（共 8 行）
   --------------------------------------------------------------------------- */
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
  (2100, 3200),
  (2100, 3210),
  (2101, 3200),
  (2101, 3210),
  (2102, 3200),
  (2102, 3210),
  (2103, 3200),
  (2103, 3210);

/* ---------------------------------------------------------------------------
   5. 自检：执行后应看到 2 行菜单、8 行授权
   --------------------------------------------------------------------------- */
SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type,
       visible, status, perms, icon
  FROM sys_menu
 WHERE menu_id IN (3200, 3210)
 ORDER BY menu_id;

SELECT role_id, menu_id
  FROM sys_role_menu
 WHERE menu_id IN (3200, 3210)
 ORDER BY role_id, menu_id;
