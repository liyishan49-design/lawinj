/* ============================================================================
   律衡 LawDesk · 菜单补丁 3 · 案件研判（案例分析 + 类案检索）
   ----------------------------------------------------------------------------
   背景：
     「案例分析」和「类案检索」两个页面已经写好了（真实页面，不再是占位页）：

       src/views/lvheng/case/Analysis.vue   案例分析（引擎 case.js）
       src/views/lvheng/case/Caselaw.vue    类案检索（引擎 caselaw.js）

     但它们此前在菜单表里没有对应行，路由由后端菜单动态注册（getRouters →
     filterAsyncRouter → loadView），没有菜单就访问不到。本补丁新建一组菜单：

       3150 案件研判  一级目录  path=lv/case-study   menu_type='M'
       3151 案例分析  子菜单    path=analysis        component=lvheng/case/Analysis
       3152 类案检索  子菜单    path=caselaw         component=lvheng/case/Caselaw

     URL 因此是 /lv/case-study/analysis 与 /lv/case-study/caselaw。

     同时把 3141「案例与类案」（「系统外工具」3140 下的旧占位页
     lvheng/contract/Placeholder）隐藏，避免侧栏同时出现「案例与类案」和
     新的「案件研判」两组入口让人分不清。
     隐藏用 visible='1'（只隐藏、不删数据，随时可改回 '0' 恢复）；
     若确认永不再用，可改成注释里的 DELETE 语句彻底移除。

   幂等性：
     - 先 DELETE 3150-3159 区间再 INSERT，可反复执行（不会重复插入）；
     - 3141 用 UPDATE，重复执行结果一致；
     - menu_id 区间约定 3000-3199 归律衡使用，3150-3159 预留给案件研判。

   执行方式（本文件不会自动执行，需人工确认后运行）：
     D:\律衡\mysql\bin\mysql.exe -uroot -p"${LVHENG_DB_ROOT_PASSWORD}" --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus_patch3.sql

   回滚：
     DELETE FROM sys_menu WHERE menu_id BETWEEN 3150 AND 3159;
     UPDATE sys_menu SET visible='0' WHERE menu_id = 3141;

   注意：
     - sys_role_menu 不用动：admin 是超管（userId=1），getRouters 直接返回全部菜单；
       若以后要给普通角色分配这两个页面，再按 role_id 手工插 sys_role_menu。
     - order_num=2 与现有「系统监控」「法条」并列，侧栏顺序由 menu_id 兜底；
       如需把「案件研判」排到最后，把 3150 的 order_num 改成 4。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 幂等清理：删掉本区间旧行（含可能存在的历史手工插入）
   --------------------------------------------------------------------------- */
DELETE FROM sys_menu WHERE menu_id BETWEEN 3150 AND 3159;

/* ---------------------------------------------------------------------------
   2. 新建「案件研判」一级目录 + 两个页面
      字段取值与相邻菜单保持一致：is_frame=1、is_cache=0、status='0'、
      visible='0'（显示）、create_by='admin'
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  /* 3150 一级目录：案件研判（menu_type='M'，component 留空，路由前缀 lv/case-study） */
  (3150, '案件研判', 0, 2, 'lv/case-study', NULL, '', '', 1, 0, 'M', '0', '0', '', 'search',
   'admin', SYSDATE(), '', NULL, '案件研判：案例分析 + 类案检索'),

  /* 3151 案例分析：案情输入 → 案由识别 / 要件拆解 / 争议焦点 / 举证清单 / 诉讼费 */
  (3151, '案例分析', 3150, 1, 'analysis', 'lvheng/case/Analysis', '', '', 1, 0, 'C', '0', '0',
   'lv:analysis:list', 'documentation', 'admin', SYSDATE(), '', NULL,
   '案情要素拆解、请求权要件与举证清单'),

  /* 3152 类案检索：要素拆解 → 三套检索式 → 跳裁判文书网 / 人民法院案例库 */
  (3152, '类案检索', 3150, 2, 'caselaw', 'lvheng/case/Caselaw', '', '', 1, 0, 'C', '0', '0',
   'lv:caselaw:list', 'search', 'admin', SYSDATE(), '', NULL,
   '生成检索式并跳官方库，不抓取裁判文书');

/* ---------------------------------------------------------------------------
   3. 隐藏旧的 3141「案例与类案」（系统外工具下的占位页）
      选 visible='1' 而不是 DELETE：占位页还挂着 lvheng/contract/Placeholder，
      保留行便于回滚与对照；确认不要了再执行下面那条 DELETE。
   --------------------------------------------------------------------------- */
UPDATE sys_menu SET visible = '1', update_by = 'admin', update_time = SYSDATE()
 WHERE menu_id = 3141;

-- 彻底删除旧入口（二选一，默认不执行）：
-- DELETE FROM sys_menu WHERE menu_id = 3141;

/* ---------------------------------------------------------------------------
   4. 自检（可选，执行后手动跑一下确认结果）
   --------------------------------------------------------------------------- */
-- SELECT menu_id, menu_name, parent_id, path, component, menu_type, visible, perms
--   FROM sys_menu WHERE menu_id BETWEEN 3141 AND 3152 ORDER BY menu_id;
-- 期望：3150 案件研判(M, lv/case-study, visible=0)
--       3151 案例分析(C, lvheng/case/Analysis, visible=0, lv:analysis:list)
--       3152 类案检索(C, lvheng/case/Caselaw, visible=0, lv:caselaw:list)
--       3141 案例与类案 visible=1（隐藏）
