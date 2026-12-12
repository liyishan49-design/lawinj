/* ============================================================================
   律衡 LawDesk · 菜单补丁 4 · 文书撰写页
   ----------------------------------------------------------------------------
   背景：
     「系统外工具」（3140，path=lv/tools）下已有 3 个二级菜单，其中

       3142 文书撰写  parent=3140  order=2  path=draft
                      component=lvheng/contract/Placeholder（占位页）

     前端现在已有真实页面 ruoyi-ui/src/views/lvheng/draft/Write.vue，
     本补丁只把 3142 的 component 换成真实页面，让它挂在原有路由上：

       http://localhost:8081/lv/tools/draft

   ★ 用哪一版：用【方案 A】。方案 A 是 UPDATE 3142，改动 1 行、幂等、无重复路由；
     方案 B（INSERT 新菜单 3160）仅作为「3142 被误删 / 需要独立菜单」的备选，
     已整体注释掉，需要时再手动启用，两版只能二选一。

   执行方式（本脚本不会自动执行，需人工确认后运行）：
     D:\律衡\mysql\bin\mysql.exe -uroot -p"${LVHENG_DB_ROOT_PASSWORD}" --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus_patch4.sql

   执行后：sql 里嵌了 sys_menu 自检；前端需要**重新登录或硬刷新**一次
   （RuoYi 的动态路由是登录后调 /getRouters 生成的，改库不会热更新），
   然后侧栏「系统外工具 › 文书撰写」即可打开真实页面。

   回滚（恢复为占位页，并把可能插入的 3160 删掉）：
     UPDATE sys_menu SET component='lvheng/contract/Placeholder', perms='' WHERE menu_id=3142;
     DELETE FROM sys_menu WHERE menu_id=3160;

   menu_id 区间约定：3000 - 3199 归律衡使用；文书撰写固定 3142，3160-3169 为保留号段。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   【方案 A · 推荐，启用这一版】把 3142 指向真实页面
     - component : 占位页 -> lvheng/draft/Write
     - perms     : 补上 lv:draft:list（与历史/合同页权限口径一致；admin 有 *:*:* 不受影响）
     - visible   : '0' = 显示（该行原本就是 0，这里写死保证幂等）
     - path/parent/order 一概不动，路由仍是 /lv/tools/draft
   --------------------------------------------------------------------------- */
UPDATE sys_menu
   SET component   = 'lvheng/draft/Write',
       perms       = 'lv:draft:list',
       visible     = '0',
       remark      = '文书撰写：9 类文书模板，生成/编辑/复制/导出并自动入库历史'
 WHERE menu_id = 3142;

/* 兜底：万一 3142 被误删，补一行回来（已存在则忽略） */
INSERT IGNORE INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3142, '文书撰写', 3140, 2, 'draft', 'lvheng/draft/Write', '', '', 1, 0, 'C', '0', '0',
   'lv:draft:list', 'edit', 'admin', SYSDATE(), '', NULL,
   '文书撰写：9 类文书模板，生成/编辑/复制/导出并自动入库历史');

/* ---------------------------------------------------------------------------
   【方案 B · 备选，已注释，别和方案 A 同时用】
   用途：想给文书撰写一个独立菜单行（3160）而不是复用 3142 时用。
   注意两点，否则会出现「两条同 path=draft 的路由」：
     1. 先清掉 3160-3169 号段的历史残留，保证没有重复路由；
     2. 必须把 3142 隐藏（visible='1'），否则 3142 与 3160 都挂在 3140 下、
        都用 path='draft'，路由会打架。
   若要用 B：注释掉上面方案 A 的 UPDATE，再放开下面 4 条语句。

   -- 1) 清号段，确认没有重复路由
   DELETE FROM sys_menu WHERE menu_id BETWEEN 3160 AND 3169;

   -- 2) 让旧的 3142 让位（隐藏 + 仍指占位页）
   UPDATE sys_menu SET visible = '1' WHERE menu_id = 3142;

   -- 3) 新建 3160 文书撰写（parent=3140 系统外工具，path=draft，menu_type=C，order=2）
   INSERT IGNORE INTO sys_menu
     (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
      is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
      create_time, update_by, update_time, remark)
   VALUES
     (3160, '文书撰写', 3140, 2, 'draft', 'lvheng/draft/Write', '', '', 1, 0, 'C', '0', '0',
      'lv:draft:list', 'edit', 'admin', SYSDATE(), '', NULL,
      '文书撰写：9 类文书模板，生成/编辑/复制/导出并自动入库历史');
   --------------------------------------------------------------------------- */

/* ---------------------------------------------------------------------------
   自检（执行后看输出）
     1) 3142 是否已指向真实页面；
     2) parent=3140 下 path='draft' 的行是否只有 1 条（防重复路由）。
   --------------------------------------------------------------------------- */
SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type, visible, perms
  FROM sys_menu
 WHERE menu_id IN (3140, 3141, 3142, 3143) OR menu_id BETWEEN 3160 AND 3169
 ORDER BY menu_id;

SELECT COUNT(*) AS draft_route_rows
  FROM sys_menu
 WHERE parent_id = 3140 AND path = 'draft';
