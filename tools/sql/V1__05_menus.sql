-- =============================================================================
-- LawDesk 统一工作台 · V1__05 一级导航重构（严格 4 项）
--   目标：一级菜单固定且仅 4 项
--     ① 案件中心（原律诚）        3101
--     ② 审查与精算（原律衡）      3000
--     ③ 实务口径库（原最高法）    3200
--     ④ 文书与台账（原律衡）      3142
--   手法：复用旧的 4 个一级菜单 ID（改名/改路径），把原有子菜单重新挂到新一级下，
--         这样 sys_role_menu 里既有的授权不丢；只有新增行需要补授权（脚本末尾统一补）。
--   既有 ID 核对（live sys_menu，2026-12-02，max(menu_id)=3402）：
--     0 级：3101 案件台账 / 3000 合同 / 3152 类案检索 / 3140 系统外工具(隐藏)
--           3300 审批中心 / 3400 客户管理 / 3120 法条 / 3102 历史记录 /
--           3103 历史记录别名(隐藏) / 3142 文书撰写 / 1 系统管理 / 2 系统监控 / 3 系统工具
-- 幂等：可重复执行（INSERT ... ON DUPLICATE KEY UPDATE / INSERT IGNORE）
-- =============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 四个一级菜单：改名 + 改路径（ID 不变）
-- ---------------------------------------------------------------------------
UPDATE `sys_menu` SET `menu_name`='案件中心',     `path`='case',      `component`=NULL, `menu_type`='M', `order_num`=0, `visible`='0', `status`='0', `icon`='documentation', `remark`='一级：案件与证据中心（原律诚）' WHERE `menu_id`=3101;
UPDATE `sys_menu` SET `menu_name`='审查与精算',   `path`='review',    `component`=NULL, `menu_type`='M', `order_num`=1, `visible`='0', `status`='0', `icon`='form',          `remark`='一级：合同审查与法规精算（原律衡）' WHERE `menu_id`=3000;
UPDATE `sys_menu` SET `menu_name`='文书与台账',   `path`='doc',       `component`=NULL, `menu_type`='M', `order_num`=3, `visible`='0', `status`='0', `icon`='clipboard',     `remark`='一级：文书生成/法条核对/审批用印（原律衡）' WHERE `menu_id`=3142;

INSERT INTO `sys_menu`
  (`menu_id`,`menu_name`,`parent_id`,`order_num`,`path`,`component`,`query`,`route_name`,`is_frame`,`is_cache`,`menu_type`,`visible`,`status`,`perms`,`icon`,`create_by`,`create_time`,`remark`)
VALUES
  (3200,'实务口径库',0,2,'knowledge',NULL,NULL,'',1,0,'M','0','0',NULL,'search','admin',NOW(),'一级：最高法实务口径库（原最高法）')
ON DUPLICATE KEY UPDATE `menu_name`=VALUES(`menu_name`),`parent_id`=VALUES(`parent_id`),`order_num`=VALUES(`order_num`),
  `path`=VALUES(`path`),`component`=VALUES(`component`),`menu_type`=VALUES(`menu_type`),`visible`=VALUES(`visible`),
  `status`=VALUES(`status`),`icon`=VALUES(`icon`),`remark`=VALUES(`remark`);

-- ---------------------------------------------------------------------------
-- 2. 案件中心子菜单
-- ---------------------------------------------------------------------------
INSERT INTO `sys_menu`
  (`menu_id`,`menu_name`,`parent_id`,`order_num`,`path`,`component`,`route_name`,`is_frame`,`is_cache`,`menu_type`,`visible`,`status`,`perms`,`icon`,`create_by`,`create_time`,`remark`)
VALUES
  (3500,'案件目录',  3101,1,'list',    'lvheng/case/List',            '',1,0,'C','0','0','lv:case:list','list','admin',NOW(),'高密度列表：案件目录（原律衡案件台账）'),
  (3501,'证据链',    3101,2,'evidence','lvheng/evidence/Index',       '',1,0,'C','0','0','lv:evidence:list','tree','admin',NOW(),'证据清单+证据链（原律诚 evidence）'),
  (3502,'案卷时间轴',3101,3,'timeline','lvheng/evidence/Timeline',    '',1,0,'C','0','0','lv:evidence:list','time','admin',NOW(),'案卷时间轴（原律诚 timeline）'),
  (3503,'案卷文件',  3101,4,'files',   'lvheng/evidence/Files',       '',1,0,'C','0','0','lv:evidence:list','upload','admin',NOW(),'案卷文件与 OCR（原律诚 documents/doc_pages）')
ON DUPLICATE KEY UPDATE `menu_name`=VALUES(`menu_name`),`parent_id`=VALUES(`parent_id`),`order_num`=VALUES(`order_num`),
  `path`=VALUES(`path`),`component`=VALUES(`component`),`menu_type`=VALUES(`menu_type`),`status`=VALUES(`status`);

-- 客户管理、历史记录 从一级下沉到案件中心
UPDATE `sys_menu` SET `parent_id`=3101, `path`='client',  `order_num`=5 WHERE `menu_id`=3400;
UPDATE `sys_menu` SET `parent_id`=3101, `path`='history', `order_num`=6 WHERE `menu_id`=3102 AND `menu_id`<>3103;

-- ---------------------------------------------------------------------------
-- 3. 审查与精算子菜单：合同模块（原 3000 子项）改挂新路径
-- ---------------------------------------------------------------------------
UPDATE `sys_menu` SET `path`='contract',  `order_num`=1 WHERE `menu_id`=3010;
UPDATE `sys_menu` SET `path`='triage',    `order_num`=2 WHERE `menu_id`=3011;
UPDATE `sys_menu` SET `path`='numbers',   `order_num`=3 WHERE `menu_id`=3012;
UPDATE `sys_menu` SET `path`='template',  `order_num`=4 WHERE `menu_id`=3013;
UPDATE `sys_menu` SET `path`='compare',   `order_num`=6 WHERE `menu_id`=3015;
UPDATE `sys_menu` SET `path`='batch',     `order_num`=7 WHERE `menu_id`=3016;
UPDATE `sys_menu` SET `path`='milestones',`order_num`=8 WHERE `menu_id`=3017;

INSERT INTO `sys_menu`
  (`menu_id`,`menu_name`,`parent_id`,`order_num`,`path`,`component`,`route_name`,`is_frame`,`is_cache`,`menu_type`,`visible`,`status`,`perms`,`icon`,`create_by`,`create_time`,`remark`)
VALUES
  (3504,'法规精算与诊断',3000,5,'calc',       'lvheng/calc/Index',  '',1,0,'C','0','0','lv:calc:run','calculator','admin',NOW(),'法规精算与诊断（原律诚 calc.py，劳动/工伤）'),
  (3505,'精算记录',      3000,9,'calc-record','lvheng/calc/Records','',1,0,'C','0','0','lv:calc:list','list','admin',NOW(),'按案件归集的精算结果')
ON DUPLICATE KEY UPDATE `menu_name`=VALUES(`menu_name`),`parent_id`=VALUES(`parent_id`),`order_num`=VALUES(`order_num`),
  `path`=VALUES(`path`),`component`=VALUES(`component`),`menu_type`=VALUES(`menu_type`),`status`=VALUES(`status`);

-- ---------------------------------------------------------------------------
-- 4. 实务口径库子菜单
-- ---------------------------------------------------------------------------
INSERT INTO `sys_menu`
  (`menu_id`,`menu_name`,`parent_id`,`order_num`,`path`,`component`,`route_name`,`is_frame`,`is_cache`,`menu_type`,`visible`,`status`,`perms`,`icon`,`create_by`,`create_time`,`remark`)
VALUES
  (3201,'口径检索',3200,1,'search',   'lvheng/knowledge/Index','',1,0,'C','0','0','lv:kb:list','search','admin',NOW(),'关键词检索+筛选（高密度列表，原静态页主界面）'),
  (3202,'轮询任务',3200,2,'poll',     'lvheng/knowledge/Poll', '',1,0,'C','0','0','lv:kb:poll','job','admin',NOW(),'多源自动轮询监控（真任务，原页为假倒计时）'),
  (3203,'我的案卷',3200,3,'bookmarks','lvheng/knowledge/Bookmarks','',1,0,'C','0','0','lv:kb:bookmark','star','admin',NOW(),'口径书签，可挂 case_id')
ON DUPLICATE KEY UPDATE `menu_name`=VALUES(`menu_name`),`parent_id`=VALUES(`parent_id`),`order_num`=VALUES(`order_num`),
  `path`=VALUES(`path`),`component`=VALUES(`component`),`menu_type`=VALUES(`menu_type`),`status`=VALUES(`status`);

-- ---------------------------------------------------------------------------
-- 5. 文书与台账子菜单
-- ---------------------------------------------------------------------------
INSERT INTO `sys_menu`
  (`menu_id`,`menu_name`,`parent_id`,`order_num`,`path`,`component`,`route_name`,`is_frame`,`is_cache`,`menu_type`,`visible`,`status`,`perms`,`icon`,`create_by`,`create_time`,`remark`)
VALUES
  (3143,'文书生成',3142,1,'draft','lvheng/draft/Write','',1,0,'C','0','0','lv:draft:list','edit','admin',NOW(),'文书撰写（原 3142 本体下沉为子项）')
ON DUPLICATE KEY UPDATE `menu_name`=VALUES(`menu_name`),`parent_id`=VALUES(`parent_id`),`order_num`=VALUES(`order_num`),
  `path`=VALUES(`path`),`component`=VALUES(`component`),`menu_type`=VALUES(`menu_type`),`status`=VALUES(`status`);

-- 法条（含法条检索/核对）、类案检索、审批中心 全部下沉到"文书与台账"
UPDATE `sys_menu` SET `parent_id`=3142, `path`='law',      `order_num`=2 WHERE `menu_id`=3120;
UPDATE `sys_menu` SET `parent_id`=3142, `path`='approval', `order_num`=3 WHERE `menu_id`=3300;

UPDATE `sys_menu` SET `parent_id`=3120, `path`='caselaw',  `order_num`=3 WHERE `menu_id`=3152;

-- 系统外工具保持隐藏；历史记录别名保持隐藏
UPDATE `sys_menu` SET `visible`='1', `status`='0' WHERE `menu_id` IN (3140,3103);

-- 系统管理/监控/工具 排到 4 个业务菜单之后
UPDATE `sys_menu` SET `order_num`=9  WHERE `menu_id`=1;
UPDATE `sys_menu` SET `order_num`=10 WHERE `menu_id`=2;
UPDATE `sys_menu` SET `order_num`=11 WHERE `menu_id`=3;

-- ---------------------------------------------------------------------------
-- 6. 新增菜单行补授权：给所有既有角色授予（避免上线后角色看不到新菜单）
--    既有角色：1 超级管理员 / 2 普通角色 / 2100 律所管理员 / 2101 律师 /
--              2102 律师助理 / 2103 只读 / 2104 财务复核 / 2105 人事
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `sys_role_menu` (`role_id`,`menu_id`)
SELECT r.`role_id`, m.`menu_id`
  FROM `sys_role` r
  JOIN `sys_menu` m ON m.`menu_id` IN (3200,3201,3202,3203,3500,3501,3502,3503,3504,3505,3143);

-- ---------------------------------------------------------------------------
-- 7. 校验：一级菜单应当恰好 4 条可见
--    SELECT menu_id,menu_name,path,order_num FROM sys_menu
--     WHERE parent_id=0 AND menu_type='M' AND visible='0' AND status='0'
--     ORDER BY order_num;
-- ---------------------------------------------------------------------------
