/* ============================================================================
   律衡 LawDesk · 菜单补丁 2 · 合同工具 7 页
   ----------------------------------------------------------------------------
   背景：
     合同菜单（3000「合同」）下的 3011-3017 七个工具页原本都指向占位页
     lvheng/contract/Placeholder。前端现在已经有真实页面了：

       3011 谈判清单  path=triage      -> lvheng/contract/Triage
       3012 数字校验  path=numbers     -> lvheng/contract/Numbers
       3013 模板比对  path=template    -> lvheng/contract/Template
       3014 条款库    path=clauses     -> lvheng/contract/Clauses
       3015 版本对比  path=compare     -> lvheng/contract/Compare
       3016 批量审查  path=batch       -> lvheng/contract/Batch
       3017 写入台账  path=milestones  -> lvheng/contract/Milestones

   本补丁只做一件事：把 3011-3017 的 component 改成上面对应的真实页面路径，
   同时把这些菜单设为可见（visible='0'），否则侧栏看不到。
   path / parent_id / order_num 均不动，路由地址保持
   /lv/contract/{triage,numbers,template,clauses,compare,batch,milestones}。

   幂等性：
     - 全部是 UPDATE，按 menu_id 精确更新，可反复执行；
     - 若某行被误删，末尾的 INSERT IGNORE 兜底会补回来（已存在则忽略）。

   执行方式（本脚本不会自动执行，需人工确认后运行）：
     D:\律衡\mysql\bin\mysql.exe -uroot -p"${LVHENG_DB_ROOT_PASSWORD}" --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus_patch2.sql

   回滚（恢复为占位页 + 隐藏）：
     UPDATE sys_menu SET component='lvheng/contract/Placeholder', visible='1'
      WHERE menu_id BETWEEN 3011 AND 3017;

   menu_id 区间约定：3000 - 3199 归律衡使用。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 七个工具页 -> 真实页面
   --------------------------------------------------------------------------- */

/* 3011 谈判清单：审查结论按「必须改 / 争取改 / 可接受」三档排优先级 */
UPDATE sys_menu SET component = 'lvheng/contract/Triage',     visible = '0' WHERE menu_id = 3011;

/* 3012 数字校验：金额、比例、天数、日期前后矛盾自检 */
UPDATE sys_menu SET component = 'lvheng/contract/Numbers',    visible = '0' WHERE menu_id = 3012;

/* 3013 模板比对：对照本所标准骨架，看缺哪些条款 */
UPDATE sys_menu SET component = 'lvheng/contract/Template',   visible = '0' WHERE menu_id = 3013;

/* 3014 条款库：九类常用条款的甲方/乙方/通用三种表述 */
UPDATE sys_menu SET component = 'lvheng/contract/Clauses',    visible = '0' WHERE menu_id = 3014;

/* 3015 版本对比：原稿 vs 对方回稿，逐条差异 + 评分变化 */
UPDATE sys_menu SET component = 'lvheng/contract/Compare',    visible = '0' WHERE menu_id = 3015;

/* 3016 批量审查：多份合同一次扫完，出汇总表并可导出 Word */
UPDATE sys_menu SET component = 'lvheng/contract/Batch',      visible = '0' WHERE menu_id = 3016;

/* 3017 写入台账：合同节点 + 日期一键写进案件台账的期限 */
UPDATE sys_menu SET component = 'lvheng/contract/Milestones', visible = '0' WHERE menu_id = 3017;

/* ---------------------------------------------------------------------------
   2. 兜底：菜单行被误删时补回来（INSERT IGNORE，已存在则忽略）
      字段取值与 3011-3017 在库中的现有值一致：parent_id=3000、menu_type='C'、
      is_frame=1、is_cache=0、status='0'。
   --------------------------------------------------------------------------- */
INSERT IGNORE INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3011, '谈判清单', 3000, 2, 'triage',     'lvheng/contract/Triage',     '', '', 1, 0, 'C', '0', '0', '', 'education',
   'admin', SYSDATE(), '', NULL, '按谈判优先级排列的修改清单'),
  (3012, '数字校验', 3000, 3, 'numbers',    'lvheng/contract/Numbers',    '', '', 1, 0, 'C', '0', '0', '', 'number',
   'admin', SYSDATE(), '', NULL, '金额/比例/日期矛盾自检'),
  (3013, '模板比对', 3000, 4, 'template',   'lvheng/contract/Template',   '', '', 1, 0, 'C', '0', '0', '', 'tree',
   'admin', SYSDATE(), '', NULL, '与标准合同骨架逐条比对'),
  (3014, '条款库',   3000, 5, 'clauses',    'lvheng/contract/Clauses',    '', '', 1, 0, 'C', '0', '0', '', 'table',
   'admin', SYSDATE(), '', NULL, '常用条款备选表述'),
  (3015, '版本对比', 3000, 6, 'compare',    'lvheng/contract/Compare',    '', '', 1, 0, 'C', '0', '0', '', 'code',
   'admin', SYSDATE(), '', NULL, '原稿与回稿逐条比对并留档'),
  (3016, '批量审查', 3000, 7, 'batch',      'lvheng/contract/Batch',      '', '', 1, 0, 'C', '0', '0', '', 'upload',
   'admin', SYSDATE(), '', NULL, '多份合同一次扫描并导出汇总'),
  (3017, '写入台账', 3000, 8, 'milestones', 'lvheng/contract/Milestones', '', '', 1, 0, 'C', '0', '0', '', 'date',
   'admin', SYSDATE(), '', NULL, '提取合同节点写入案件台账');

/* ---------------------------------------------------------------------------
   3. 自检（可选）：确认七行都已指向真实页面
   --------------------------------------------------------------------------- */
-- SELECT menu_id, menu_name, path, component, visible
--   FROM sys_menu WHERE menu_id BETWEEN 3011 AND 3017 ORDER BY order_num;
