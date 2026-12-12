/* ============================================================================
   律衡 LawDesk · 菜单补丁 · 案件台账 / 历史记录
   ----------------------------------------------------------------------------
   背景：
     sys_menu 里的 3101「案件台账」原本指向占位页 lvheng/contract/Placeholder，
     3102「历史记录」尚未入库；本次把两个真实页面接上。

   本补丁做三件事：
     1) 3101 component -> lvheng/case/List（案件台账）
     2) 3102 若不存在则新建「历史记录」一级菜单 -> lvheng/history/List
     3) 3103 一个隐藏别名路由 lv/history/list，使 /lv/history 与 /lv/history/list
        两个地址都能打开历史记录页（RuoYi 对「一级菜单类路由」会包一层 Layout，
        地址即 path 本身；别名行 visible='1' 不出现在侧栏）

   幂等性：
     - 3101 用 UPDATE + INSERT IGNORE 兜底（已存在则只改 component）
     - 3102 / 3103 先按 menu_id 精确 DELETE 再 INSERT，可反复执行

   执行方式（本脚本不会自动执行，需人工确认后运行）：
     D:\\律衡\\mysql\\bin\\mysql.exe -uroot -p"${LVHENG_DB_ROOT_PASSWORD}" --default-character-set=utf8mb4 lvheng < D:\\律衡\\tools\\sql\\lv_menus_patch.sql

   回滚：
     UPDATE sys_menu SET component='lvheng/contract/Placeholder' WHERE menu_id=3101;
     DELETE FROM sys_menu WHERE menu_id IN (3102, 3103);

   menu_id 区间约定：3000 - 3199 归律衡使用。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 案件台账升为一级菜单，排在首页下面。
      path = lv/case/list，RuoYi 包 Layout 后地址仍是 /lv/case/list。
      原目录 3100 停用（不删行）。
   --------------------------------------------------------------------------- */
UPDATE sys_menu
SET parent_id = 0,
    order_num = 0,
    path = 'lv/case/list',
    component = 'lvheng/case/List',
    menu_type = 'C',
    visible = '0',
    status = '0',
    is_frame = 1,
    is_cache = 0,
    icon = 'list',
    route_name = 'LvCaseList'
WHERE menu_id = 3101;

UPDATE sys_menu
SET visible = '1', status = '1'
WHERE menu_id = 3100;

/* 兜底：万一 3101 被删掉，补一条完整菜单（已存在则忽略） */
INSERT IGNORE INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3101, '案件台账', 0, 0, 'lv/case/list', 'lvheng/case/List', '', 'LvCaseList', 1, 0, 'C', '0', '0', '', 'list',
   'admin', SYSDATE(), '', NULL, '一级菜单，紧挨首页。路由仍是 /lv/case/list');

/* ---------------------------------------------------------------------------
   2. 历史记录：3102 一级菜单（parent_id=0，path='lv/history'）
      RuoYi 会把「一级 + menu_type='C'」包成 Layout 下的单子路由，
      因此实际访问地址是 /lv/history，页面仍然带侧栏与顶栏。
   --------------------------------------------------------------------------- */
DELETE FROM sys_menu WHERE menu_id IN (3102, 3103);

INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3102, '历史记录', 0, 5, 'lv/history', 'lvheng/history/List', '', '', 1, 0, 'C', '0', '0', 'lv:history:list', 'time', 'admin', SYSDATE(), '', NULL, '合同审查 / 案例分析 / 类案检索 / 文书撰写 / 法条核对的全部工作留痕');

/* ---------------------------------------------------------------------------
   3. 隐藏别名路由：3103，path='lv/history/list' -> 同一个页面
      目的：兼容 /lv/history/list 这一地址（与 /lv/case/list 的层级写法对称）。
      visible='1' 表示隐藏，不出现在侧栏菜单里。
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3103, '历史记录（别名）', 0, 6, 'lv/history/list', 'lvheng/history/List', '', '', 1, 0, 'C', '1', '0', 'lv:history:list', 'time', 'admin', SYSDATE(), '', NULL, '隐藏路由：让 /lv/history/list 同样可达历史记录页');

/* ---------------------------------------------------------------------------
   4. 校验（执行后可直接看结果，可删除本段）
   --------------------------------------------------------------------------- */
SELECT menu_id, menu_name, parent_id, path, component, menu_type, visible, perms, order_num
FROM sys_menu
WHERE menu_id IN (3100, 3101, 3102, 3103)
ORDER BY menu_id;
