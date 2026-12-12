/* ============================================================================
   律衡 LawDesk · 菜单初始化脚本
   ----------------------------------------------------------------------------
   用途：把「合同 / 案件 / 法条 / 系统外工具」四个一级目录及其二级菜单
         写入 sys_menu，供 RuoYi 动态路由加载。
   特性：可重复执行（先按 menu_id 区间清理再插入，不会产生重复菜单）
   ----------------------------------------------------------------------------
   执行方式（二选一，注意本脚本不会自动执行，需人工确认后运行）：

     REM 1. 用 root 账号直接执行
     D:\律衡\mysql\bin\mysql.exe -uroot -p"${LVHENG_DB_ROOT_PASSWORD}" --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus.sql

     REM 2. 在 MySQL 客户端里 SOURCE 本文件
     SOURCE D:/律衡/tools/sql/lv_menus.sql;

   ----------------------------------------------------------------------------
   menu_id 区间约定：3000 - 3199 全部归律衡使用，其它脚本请勿占用该区间。
   回滚：DELETE FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;

   component 取值必须与 src/views 下的真实文件一致（不带 .vue 后缀）：
     lvheng/contract/Review.vue       -> lvheng/contract/Review
     lvheng/contract/Placeholder.vue  -> lvheng/contract/Placeholder
     lvheng/law/Search.vue            -> lvheng/law/Search
     lvheng/law/Check.vue             -> lvheng/law/Check
   ============================================================================ */

SET NAMES utf8mb4;

/* 幂等：先清理 3000-3199 区间（含历史遗留子菜单） */
DELETE FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;

/* ---------------------------------------------------------------------------
   一级目录（menu_type = M，component 为空 -> 前端渲染 Layout）
   order_num 取 0-3，使律衡四个目录排在「系统管理」之前
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3000, '合同',     0, 0, 'lv/contract', NULL, '', '',     1, 0, 'M', '0', '0', '', 'form',      'admin', SYSDATE(), '', NULL, '律衡 · 合同审查与条款工具'),
  (3100, '案件',     0, 1, 'lv/case',     NULL, '', '',     1, 0, 'M', '1', '1', '', 'clipboard', 'admin', SYSDATE(), '', NULL, '目录已停用，案件台账改为一级菜单'),
  (3120, '法条',     0, 2, 'lv/law',      NULL, '', '',     1, 0, 'M', '0', '0', '', 'education', 'admin', SYSDATE(), '', NULL, '律衡 · 法条检索与核对'),
  (3140, '系统外工具', 0, 3, 'lv/tools',    NULL, '', '',     1, 0, 'M', '0', '0', '', 'tool',      'admin', SYSDATE(), '', NULL, '律衡 · 案例 / 文书 / 期限等辅助工具');

/* ---------------------------------------------------------------------------
   二级菜单 · 合同（3000）
   - 合同审查为真实页面，其余 7 项复用 Placeholder 占位页
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3010, '合同审查',   3000, 1, 'review',     'lvheng/contract/Review',      '', '', 1, 0, 'C', '0', '0', '', 'documentation', 'admin', SYSDATE(), '', NULL, '粘贴合同全文，规则引擎输出风险条款与修改建议'),
  (3011, '谈判清单',   3000, 2, 'triage',     'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '按立场梳理争点与让步区间'),
  (3012, '数字校验',   3000, 3, 'numbers',    'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '金额 / 期限 / 比例一致性校验'),
  (3013, '模板比对',   3000, 4, 'template',   'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '与标准模板逐条比对差异'),
  (3014, '条款库',     3000, 5, 'clauses',    'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '常用条款与替代写法'),
  (3015, '版本对比',   3000, 6, 'compare',    'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '两版合同差异对比'),
  (3016, '批量审查',   3000, 7, 'batch',      'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '批量导入合同并生成审查报告'),
  (3017, '写入台账',   3000, 8, 'milestones', 'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#',             'admin', SYSDATE(), '', NULL, '审查结论与关键节点写入合同台账');

/* ---------------------------------------------------------------------------
   二级菜单 · 案件（3100）
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3101, '案件台账', 0, 0, 'lv/case/list', 'lvheng/case/List', '', 'LvCaseList', 1, 0, 'C', '0', '0', '', 'list', 'admin', SYSDATE(), '', NULL, '一级菜单，紧挨首页。路由仍是 /lv/case/list');

/* ---------------------------------------------------------------------------
   二级菜单 · 法条（3120）
   - 法条检索 / 法条核对 均为真实页面
   - path 用 search-page / check-page，避免与目录 path 里的 law 片段语义冲突
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3121, '法条检索', 3120, 1, 'search-page', 'lvheng/law/Search', '', '', 1, 0, 'C', '0', '0', '', 'search', 'admin', SYSDATE(), '', NULL, '全库条文关键词检索 / 按法律查阅全文'),
  (3122, '法条核对', 3120, 2, 'check-page',  'lvheng/law/Check',  '', '', 1, 0, 'C', '0', '0', '', 'skill',  'admin', SYSDATE(), '', NULL, '校验法律条号是否收录并返回原文');

/* ---------------------------------------------------------------------------
   二级菜单 · 系统外工具（3140）
   - 本轮均为占位页，首页「案例与类案」「文书撰写」卡片指向此处
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3141, '案例与类案', 3140, 1, 'caselaw',  'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#', 'admin', SYSDATE(), '', NULL, '裁判文书检索与类案推送'),
  (3142, '文书撰写',   3140, 2, 'draft',    'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#', 'admin', SYSDATE(), '', NULL, '起诉状 / 答辩状 / 律师函模板化生成'),
  (3143, '期限计算',   3140, 3, 'deadline', 'lvheng/contract/Placeholder', '', '', 1, 0, 'C', '0', '0', '', '#', 'admin', SYSDATE(), '', NULL, '诉讼时效 / 上诉期 / 举证期限计算');

/* 校验：应输出 18 行（4 个目录 + 14 个菜单） */
SELECT COUNT(*) AS lv_menu_rows FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;
