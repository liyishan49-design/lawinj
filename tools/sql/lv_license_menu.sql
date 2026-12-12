/* ============================================================================
   菜单补丁 · 软件授权（License）：「系统管理 › 授权信息」

   用法（幂等，可重复执行；需人工确认后运行，-p 后换成真实密码）：
     mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_license_menu.sql

   背景：
     - 前端页面：ruoyi-ui/src/views/system/license/index.vue（授权状态 / 机器码 /
       导入 .lic / 移除授权），组件路径必须写 system/license/index。
     - 后端接口前缀 /lv/license（LvLicenseController）。
     - 挂在「系统管理」（parent_id = 1）下，路由最终为 /system/license。
     - admin 为超级管理员，getRouters 会返回全部菜单，无需写 sys_role_menu。

   变更内容：
     - sys_menu 新增 1 行（不硬编码自增 id，按 component 判重，可重复执行）：
         授权信息  parent 1  order 9  path 'license'  component 'system/license/index'
         type 'C'  perms 'system:license:view'  icon 'lock'  visible '0'  status '0'
     - 若同一组件已存在（component = 'system/license/index'）则跳过，不会重复插入。
   ========================================================================== */

INSERT INTO sys_menu
  (menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
SELECT
  '授权信息', 1, 9, 'license', 'system/license/index', '', '',
  1, 0, 'C', '0', '0', 'system:license:view', 'lock', 'admin',
  SYSDATE(), '', NULL, '软件授权与机器码'
FROM DUAL
WHERE NOT EXISTS (
        SELECT 1 FROM sys_menu WHERE component = 'system/license/index'
      )
  AND EXISTS (
        SELECT 1 FROM sys_menu WHERE menu_id = 1
      );

/* ---------------------------------------------------------------------------
   自检（可选，执行后人工核对）
   --------------------------------------------------------------------------- */
-- 应返回 1 行：授权信息 / parent_id 1 / component system/license/index
-- SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type,
--        perms, icon, visible, status
--   FROM sys_menu WHERE component = 'system/license/index';

-- 应返回 0 行（重复执行本文件不会产生重复菜单）
-- SELECT component, COUNT(*) FROM sys_menu
--   WHERE component = 'system/license/index' GROUP BY component HAVING COUNT(*) > 1;
