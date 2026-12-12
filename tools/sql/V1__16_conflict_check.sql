-- =====================================================================
-- V1__16_conflict_check.sql
-- 模块一：利益冲突检索（检索记录表 + 菜单）
-- 幂等：可重复执行
-- =====================================================================

CREATE TABLE IF NOT EXISTS lv_conflict_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  our_parties VARCHAR(500) NOT NULL COMMENT '我方当事人',
  opp_parties VARCHAR(500) NOT NULL COMMENT '对方当事人',
  third_parties VARCHAR(500) DEFAULT '' COMMENT '第三人/关联方',
  risk_level VARCHAR(20) NOT NULL COMMENT 'HIGH/MEDIUM/CLEAR',
  hit_count INT NOT NULL DEFAULT 0,
  detail_json LONGTEXT COMMENT '命中案件明细JSON',
  operator VARCHAR(64) DEFAULT 'admin',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_conflict_time (create_time),
  KEY idx_conflict_risk (risk_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='利益冲突检索记录';

SET @case_parent_id = (SELECT menu_id FROM sys_menu WHERE menu_name = '案件中心' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES (3600, '利益冲突检索', IFNULL(@case_parent_id, 3101), 5, 'conflict-check', 'lvheng/conflict/Index', '', 1, 0, 'C', '0', '0', 'lv:conflict:list', 'peoples', 'admin', NOW(), '利益冲突交叉核查与核查单导出')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), path = VALUES(path),
  component = VALUES(component), visible = '0', status = '0', perms = VALUES(perms), remark = VALUES(remark);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 3600 FROM sys_role r;
