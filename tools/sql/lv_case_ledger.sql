-- 案件台账：民事/刑事、负责律师、当事人，并停用独立的客户/成员菜单
-- 幂等：可重复执行。不删除 lv_client / lv_presence 及原菜单行。
-- 用法：mysql --default-character-set=utf8mb4 lvheng < tools/sql/lv_case_ledger.sql
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 客户等级列加宽。原 CHAR(1) 只能存 A/B/C，「普通」会报 Data too long。
--    客户档案并进当事人后，这份等级仍要能原样留下。
-- ---------------------------------------------------------------------------
ALTER TABLE `lv_client`
  MODIFY COLUMN `level` VARCHAR(32) NOT NULL DEFAULT 'B' COMMENT '客户等级，如 A/B/C/普通';

-- ---------------------------------------------------------------------------
-- 2. 案件表加列（已存在则跳过）
-- ---------------------------------------------------------------------------
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_category');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_category` VARCHAR(10) NULL COMMENT ''案件大类：民事/刑事'' AFTER `case_type`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_subtype');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_subtype` VARCHAR(200) NULL COMMENT ''细分案由（级联最后一级）'' AFTER `case_category`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_subtype_path');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_subtype_path` VARCHAR(500) NULL COMMENT ''细分案由路径 JSON'' AFTER `case_subtype`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'case_type_custom');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `case_type_custom` VARCHAR(200) NULL COMMENT ''手填的更具体类型'' AFTER `case_subtype_path`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'lawyer_id');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `lawyer_id` BIGINT NULL COMMENT ''负责律师 sys_user.user_id'' AFTER `client_id`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND COLUMN_NAME = 'client_party_copied');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD COLUMN `client_party_copied` CHAR(1) NOT NULL DEFAULT ''0'' COMMENT ''关联客户是否已抄进当事人''', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

ALTER TABLE `lv_case`
  MODIFY COLUMN `case_type` VARCHAR(200) NULL DEFAULT 'general' COMMENT '案由。旧数据为 sale/loan 等短码，新数据可存细分名称';

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'idx_case_lawyer');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD INDEX `idx_case_lawyer` (`lawyer_id`)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_case' AND INDEX_NAME = 'idx_case_category');
SET @s := IF(@c = 0, 'ALTER TABLE `lv_case` ADD INDEX `idx_case_category` (`case_category`)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- ---------------------------------------------------------------------------
-- 3. 当事人（委托人 / 对方当事人 / 第三人）。等级用 VARCHAR，容纳「普通」。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `lv_case_party` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `case_id` BIGINT NOT NULL COMMENT '案件 ID',
  `role` VARCHAR(20) NOT NULL DEFAULT '委托人' COMMENT '委托人/对方当事人/第三人',
  `name` VARCHAR(200) NOT NULL COMMENT '姓名或单位名称',
  `party_kind` VARCHAR(10) NOT NULL DEFAULT '个人' COMMENT '个人/单位',
  `phone` VARCHAR(40) DEFAULT NULL COMMENT '电话',
  `id_code` VARCHAR(40) DEFAULT NULL COMMENT '身份证号或统一社会信用代码',
  `note` VARCHAR(1000) DEFAULT NULL COMMENT '备注',
  `level` VARCHAR(32) DEFAULT NULL COMMENT '客户等级，如 A/B/C/普通',
  `client_id` BIGINT DEFAULT NULL COMMENT '由哪条 lv_client 迁入，可空',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '表单顺序',
  `create_time` DATETIME DEFAULT NULL COMMENT '写入时间',
  PRIMARY KEY (`id`),
  KEY `idx_party_case` (`case_id`),
  KEY `idx_party_client` (`case_id`, `client_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='律衡-案件当事人';

-- 若表已按更窄的 level 建过，这里再拉一次宽
ALTER TABLE `lv_case_party`
  MODIFY COLUMN `level` VARCHAR(32) NULL COMMENT '客户等级，如 A/B/C/普通';

-- ---------------------------------------------------------------------------
-- 4. 把案件上关联的客户抄成「委托人」。
--    client_party_copied=1 之后不再重抄，避免重复执行把用户删掉的行又加回来。
-- ---------------------------------------------------------------------------
INSERT INTO `lv_case_party`
  (`case_id`, `role`, `name`, `party_kind`, `phone`, `id_code`, `note`, `level`, `client_id`, `sort_no`, `create_time`)
SELECT c.id,
       '委托人',
       cl.name,
       CASE WHEN cl.client_type = 'individual' THEN '个人' ELSE '单位' END,
       NULLIF(cl.phone, ''),
       NULLIF(cl.credit_code, ''),
       NULLIF(LEFT(CONCAT_WS('；',
         NULLIF(cl.note, ''),
         IF(cl.contact IS NOT NULL AND cl.contact <> '', CONCAT('联系人：', cl.contact), NULL),
         IF(cl.address IS NOT NULL AND cl.address <> '', CONCAT('地址：', cl.address), NULL)
       ), 1000), ''),
       NULLIF(cl.level, ''),
       cl.id,
       0,
       NOW()
FROM `lv_case` c
INNER JOIN `lv_client` cl ON cl.id = c.client_id
WHERE c.client_party_copied = '0'
  AND c.client_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM `lv_case_party` p WHERE p.case_id = c.id AND p.client_id = cl.id
  );

UPDATE `lv_case`
SET `client_party_copied` = '1'
WHERE `client_id` IS NOT NULL
  AND `client_party_copied` = '0';

-- ---------------------------------------------------------------------------
-- 5. 旧短码回填大类与细分，已有案件打开后仍能读成「民事·买卖合同纠纷」
-- ---------------------------------------------------------------------------
UPDATE `lv_case`
SET `case_category` = '民事',
    `case_subtype` = CASE `case_type`
        WHEN 'sale' THEN '买卖合同纠纷'
        WHEN 'lease' THEN '租赁合同纠纷'
        WHEN 'service' THEN '服务合同纠纷'
        WHEN 'labor' THEN '劳动争议'
        WHEN 'loan' THEN '借款合同纠纷'
        WHEN 'construction' THEN '建设工程合同纠纷'
        WHEN 'guarantee' THEN '保证合同纠纷'
        WHEN 'tort' THEN '侵权责任纠纷'
        WHEN 'general' THEN '普通民事'
        ELSE `case_subtype`
    END,
    `case_subtype_path` = CASE `case_type`
        WHEN 'sale' THEN '["合同纠纷","买卖合同纠纷"]'
        WHEN 'lease' THEN '["合同纠纷","租赁合同纠纷"]'
        WHEN 'service' THEN '["合同纠纷","服务合同纠纷"]'
        WHEN 'labor' THEN '["劳动争议、人事争议","劳动争议"]'
        WHEN 'loan' THEN '["合同纠纷","借款合同纠纷"]'
        WHEN 'construction' THEN '["合同纠纷","建设工程合同纠纷"]'
        WHEN 'guarantee' THEN '["合同纠纷","保证合同纠纷"]'
        WHEN 'tort' THEN '["侵权责任纠纷"]'
        WHEN 'general' THEN '["普通民事"]'
        ELSE `case_subtype_path`
    END
WHERE (`case_category` IS NULL OR `case_category` = '')
  AND `case_type` IN ('sale', 'lease', 'service', 'labor', 'loan', 'construction', 'guarantee', 'tort', 'general');

-- ---------------------------------------------------------------------------
-- 6. 停用独立的「客户」「成员」侧栏。行保留，表不删。
--    只动 3200/3210（成员）和 3400/3401（客户）。系统管理、用户、角色、席位授权不动。
--    status=1 后 /getRouters 不再下发，侧栏和路由都消失。
-- ---------------------------------------------------------------------------
UPDATE `sys_menu`
SET `visible` = '1',
    `status` = '1',
    `update_by` = 'migration',
    `update_time` = NOW()
WHERE `menu_id` IN (3200, 3210, 3400, 3401)
  AND (`visible` <> '1' OR `status` <> '1');

-- ---------------------------------------------------------------------------
-- 7. 案件台账升为一级菜单，排在首页下面（order_num=0，首页是前端固定路由）。
--    path 写成 lv/case/list：RuoYi 对「一级 + 菜单类型 C」包一层 Layout，
--    子路由地址仍是 /lv/case/list，首页卡片和旧链接不用改。
--    原来的「案件」目录 3100 底下只挂了这一页，升走后目录停用，行保留。
-- ---------------------------------------------------------------------------
UPDATE `sys_menu`
SET `parent_id` = 0,
    `order_num` = 0,
    `path` = 'lv/case/list',
    `component` = 'lvheng/case/List',
    `menu_type` = 'C',
    `visible` = '0',
    `status` = '0',
    `is_frame` = 1,
    `is_cache` = 0,
    `icon` = 'list',
    `route_name` = 'LvCaseList',
    `update_by` = 'migration',
    `update_time` = NOW()
WHERE `menu_id` = 3101;

UPDATE `sys_menu`
SET `visible` = '1',
    `status` = '1',
    `update_by` = 'migration',
    `update_time` = NOW()
WHERE `menu_id` = 3100
  AND (`visible` <> '1' OR `status` <> '1');
