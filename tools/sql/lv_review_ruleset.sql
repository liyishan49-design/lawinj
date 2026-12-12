/* ============================================================================
   律衡 LawDesk · Playbook 规则集（2026-11-23）
   把 lv_review_rule 从「一堆个人规则」升级为可命名、可导出/导入、可设默认的规则集。
   幂等：重复执行不重复建表/加列/插默认集。
   ============================================================================ */

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `lv_review_ruleset` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name` varchar(100) NOT NULL COMMENT '规则集名称',
  `description` varchar(500) DEFAULT '' COMMENT '说明',
  `user_id` bigint NOT NULL DEFAULT '0' COMMENT '归属 0=全所共享 >0=个人',
  `is_default` tinyint(1) NOT NULL DEFAULT '0' COMMENT '全所默认集（仅共享集，管理员维护）',
  `sort_no` int NOT NULL DEFAULT '0' COMMENT '排序',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `del_flag` char(1) NOT NULL DEFAULT '0' COMMENT '删除标志（0=存在 1=删除）',
  `org_id` bigint NOT NULL DEFAULT '0' COMMENT '组织ID（预留）',
  PRIMARY KEY (`id`),
  KEY `idx_ruleset_user` (`user_id`,`del_flag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本所审查规则集（playbook）';

CREATE TABLE IF NOT EXISTS `lv_review_ruleset_pref` (
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `ruleset_id` bigint NOT NULL COMMENT '默认规则集ID',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`user_id`),
  KEY `idx_pref_ruleset` (`ruleset_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户默认审查规则集';

SET @has_ruleset_id := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'lv_review_rule'
     AND COLUMN_NAME = 'ruleset_id'
);
SET @ddl := IF(@has_ruleset_id = 0,
  'ALTER TABLE lv_review_rule ADD COLUMN ruleset_id bigint NULL COMMENT ''所属规则集'' AFTER user_id, ADD KEY idx_rule_ruleset (ruleset_id)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

INSERT INTO `lv_review_ruleset` (`name`,`description`,`user_id`,`is_default`,`sort_no`,`create_by`,`create_time`)
SELECT '本所通用规则','全所共享的审查规则，管理员维护；可导出给同事或另存为个人规则集',0,1,0,'admin',SYSDATE()
 WHERE NOT EXISTS (
   SELECT 1 FROM lv_review_ruleset
    WHERE user_id = 0 AND name = '本所通用规则' AND del_flag = '0'
 );

UPDATE `lv_review_rule`
   SET ruleset_id = (
     SELECT id FROM lv_review_ruleset
      WHERE user_id = 0 AND name = '本所通用规则' AND del_flag = '0'
      ORDER BY id ASC LIMIT 1
   )
 WHERE ruleset_id IS NULL;
