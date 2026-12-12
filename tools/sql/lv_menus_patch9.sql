/* ============================================================================
   菜单补丁 9：新增「审批中心」目录（3300）与六个二级页面（3301-3306）

   用法（幂等，可重复执行；本文件不会自动执行，需人工确认后运行，-p 后换成真实密码）：
     mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_menus_patch9.sql

   背景：
     - 审批中心六个页面已实现（ruoyi-ui/src/views/lvheng/approval/ 下
       My.vue / Biz.vue / Hr.vue / Fin.vue / Config.vue / Settings.vue），
       接口前缀 /lv/approval（LvApprovalController），需要侧栏入口。
     - 侧栏第一层新增「审批中心」（menu_id 3300），其下挂六个二级页面，
       最终路由：/lv/approval/My、/lv/approval/Biz、/lv/approval/Hr、
                 /lv/approval/Fin、/lv/approval/Config、/lv/approval/Settings

   变更内容：
     - sys_menu 新增 7 行：
         3300 审批中心     parent 0    order 3  path lv/approval  type M  icon checkbox
         3301 我的审批     parent 3300 order 1  path My       type C  perms lv:approval:my
         3302 业务审批     parent 3300 order 2  path Biz      type C  perms lv:approval:biz
         3303 行政人事     parent 3300 order 3  path Hr       type C  perms lv:approval:hr
         3304 财务审批     parent 3300 order 4  path Fin      type C  perms lv:approval:fin
         3305 审批配置     parent 3300 order 5  path Config   type C  perms lv:approval:config
         3306 审批设置     parent 3300 order 6  path Settings type C  perms lv:approval:settings
       二级页面 component 形如 'lvheng/approval/My'，visible='0'（显示）、status='0'（正常）。
     - 一级目录排序重排（让「审批中心」紧跟「案件研判」之后）：
         3000 合同      order 1（不变）
         3150 案件研判  order 2（不变）
         3300 审批中心  order 3（新增）
         3100 案件      order 4
         3120 法条      order 5
         3200 成员      order 6
         3142 文书撰写  order 7
         3102 历史记录  order 8
     - sys_role_menu 新增 26 行：
         2100 律所管理员：3300 + 3301-3306（7 行）
         2101 律师      ：3300 + 3301-3304（5 行）
         2102 律师助理  ：3300 + 3301-3304（5 行）
         2103 只读      ：3300 + 3301（2 行）
         2104 财务      ：3300 + 3301-3306（7 行）
       admin 为超管（userId=1），getRouters 返回全部菜单，无需授权。

   与任务书的偏差（重要，需知会）：
     1. 任务书要求 3300 的 order_num = 4，并顺延案件=5、成员=6、文书=7、历史=8；
        但现有「法条」3120 已占用 order 4（见 lv_menus_order.sql），若 3300 也取 4，
        同级 order 相同时 RuoYi 按 menu_id 升序，3120 < 3300 会让「法条」排在
        「案件研判」与「审批中心」之间，一级目录顺序会和任务书的语义不符。
        故此处取 3300 = 3（仍紧跟「案件研判」之后），并把 3100/3120/3200/3142/3102
        依次改为 4/5/6/7/8，保证同级 order_num 唯一、顺序稳定。
     2. icon 用 'checkbox'（ruoyi-ui/src/assets/icons/svg/checkbox.svg 存在）；
        若产品希望改为其它图标，只改 3300 的 icon 字段即可，不影响路由。
     3. 二级 visible 使用 '0'（RuoYi 语义为「显示」），与 patch8 的写法一致；
        任务书写的 visible=0 按此理解，不是「隐藏」。

   幂等性：
     先 DELETE sys_role_menu 中 3300-3399 的授权，再 DELETE sys_menu 的 3300-3399，
     最后重新 INSERT（顺序：先删子表授权，再删菜单，避免悬挂授权行）。
     sys_role_menu 是 (role_id, menu_id) 联合主键，重复执行不会主键冲突。
     3300-3399 已被本补丁保留为「审批中心」段，执行前请确认没有其它自定义菜单占用
     （本补丁的 DELETE 会清掉该段内的所有行）。

   回滚：
     DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3300 AND 3399;
     DELETE FROM sys_menu     WHERE menu_id BETWEEN 3300 AND 3399;
     -- 一级顺序如需还原为 lv_menus_order.sql 的版本，重跑该文件即可。

   执行后：
     - 前端菜单由 /getRouters 动态下发，需退出重登（或刷新页面）才看到新菜单；
     - 若角色暂未授权，页面路由会被权限守卫拦下，属预期行为。
   ============================================================================ */

SET NAMES utf8mb4;

/* ---------------------------------------------------------------------------
   1. 幂等清理：先删授权（子表），再删菜单（父表）
   --------------------------------------------------------------------------- */
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3300 AND 3399;

DELETE FROM sys_menu WHERE menu_id BETWEEN 3300 AND 3399;

/* ---------------------------------------------------------------------------
   2. 一级目录「审批中心」：parent_id = 0，menu_type = 'M'，无 component / perms
      字段取值与相邻一级目录（3000 合同、3150 案件研判、3200 成员）保持一致：
      is_frame=1、is_cache=0、create_by='admin'
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3300, '审批中心', 0, 3, 'lv/approval', NULL, '', '', 1, 0,
   'M', '0', '0', '', 'checkbox', 'admin', SYSDATE(), '', NULL,
   '审批中心');

/* ---------------------------------------------------------------------------
   3. 二级页面 3301-3306：挂在 3300 下
      路由 = /lv/approval + path（My/Biz/Hr/Fin/Config/Settings）
      component 为视图相对路径（不带 .vue），由 RuoYi 动态 import
   --------------------------------------------------------------------------- */
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon, create_by,
   create_time, update_by, update_time, remark)
VALUES
  (3301, '我的审批', 3300, 1, 'My', 'lvheng/approval/My', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:my', 'list', 'admin', SYSDATE(), '', NULL,
   '待我审批 / 我发起的 / 抄送我的 / 我处理过的'),
  (3302, '业务审批', 3300, 2, 'Biz', 'lvheng/approval/Biz', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:biz', 'suitcase', 'admin', SYSDATE(), '', NULL,
   '立案立项 / 利冲复核 / 用印 / 公函 / 委托合同 / 结案 / 超期说明'),
  (3303, '行政人事', 3300, 3, 'Hr', 'lvheng/approval/Hr', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:hr', 'people', 'admin', SYSDATE(), '', NULL,
   '请假 / 外出 / 出差 / 加班值班 / 人员异动 / 印章借出'),
  (3304, '财务审批', 3300, 4, 'Fin', 'lvheng/approval/Fin', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:fin', 'money', 'admin', SYSDATE(), '', NULL,
   '报销 / 采购 / 开票 / 收款认领 / 付款申请'),
  (3305, '审批配置', 3300, 5, 'Config', 'lvheng/approval/Config', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:config', 'dict', 'admin', SYSDATE(), '', NULL,
   '审批类型 / 表单字段 / 流程节点（只读）'),
  (3306, '审批设置', 3300, 6, 'Settings', 'lvheng/approval/Settings', '', '', 1, 0,
   'C', '0', '0', 'lv:approval:settings', 'edit', 'admin', SYSDATE(), '', NULL,
   '审批身份 / 列表偏好 / 规则与权限说明');

/* ---------------------------------------------------------------------------
   4. 一级目录排序：把「审批中心」排在「案件研判」之后，其余依次顺延
      注意 3120「法条」原占 order 4，这里改为 5，避免与 3100/3300 重号。
      （若产品要求严格按任务书的 3300=4，请改为 4 并从 3100=5 起重新排，
        同时接受「法条」因 menu_id 较小而排在「审批中心」之前的结果。）
   --------------------------------------------------------------------------- */
UPDATE sys_menu SET order_num = 1 WHERE menu_id = 3000;
UPDATE sys_menu SET order_num = 2 WHERE menu_id = 3150;
UPDATE sys_menu SET order_num = 3 WHERE menu_id = 3300;
UPDATE sys_menu SET order_num = 4 WHERE menu_id = 3100;
UPDATE sys_menu SET order_num = 5 WHERE menu_id = 3120;
UPDATE sys_menu SET order_num = 6 WHERE menu_id = 3200;
UPDATE sys_menu SET order_num = 7 WHERE menu_id = 3142;
UPDATE sys_menu SET order_num = 8 WHERE menu_id = 3102;

/* ---------------------------------------------------------------------------
   5. 角色授权（共 26 行）
      2100 律所管理员：3300 + 3301-3306
      2101 律师      ：3300 + 3301-3304
      2102 律师助理  ：3300 + 3301-3304
      2103 只读      ：3300 + 3301
      2104 财务      ：3300 + 3301-3306
   --------------------------------------------------------------------------- */
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
  -- 2100 律所管理员
  (2100, 3300),
  (2100, 3301),
  (2100, 3302),
  (2100, 3303),
  (2100, 3304),
  (2100, 3305),
  (2100, 3306),
  -- 2101 律师
  (2101, 3300),
  (2101, 3301),
  (2101, 3302),
  (2101, 3303),
  (2101, 3304),
  -- 2102 律师助理
  (2102, 3300),
  (2102, 3301),
  (2102, 3302),
  (2102, 3303),
  (2102, 3304),
  -- 2103 只读
  (2103, 3300),
  (2103, 3301),
  -- 2104 财务
  (2104, 3300),
  (2104, 3301),
  (2104, 3302),
  (2104, 3303),
  (2104, 3304),
  (2104, 3305),
  (2104, 3306);

/* ---------------------------------------------------------------------------
   6. 自检（可选，执行后人工核对）
   --------------------------------------------------------------------------- */
-- 应返回 7 行：3300-3306
-- SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon
--   FROM sys_menu WHERE menu_id BETWEEN 3300 AND 3399 ORDER BY menu_id;

-- 应返回 26 行
-- SELECT role_id, COUNT(*) FROM sys_role_menu WHERE menu_id BETWEEN 3300 AND 3399 GROUP BY role_id;

-- 一级目录顺序应为：合同1 案件研判2 审批中心3 案件4 法条5 成员6 文书撰写7 历史记录8
-- SELECT menu_id, menu_name, order_num FROM sys_menu WHERE parent_id = 0 ORDER BY order_num;
