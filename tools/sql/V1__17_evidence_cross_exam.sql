-- =====================================================================
-- V1__17_evidence_cross_exam.sql
-- 模块二：证据目录与质证意见表（质证意见条目 + 菜单）
-- 幂等：可重复执行
-- =====================================================================

CREATE TABLE IF NOT EXISTS lv_evidence_exam (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  case_id BIGINT NOT NULL COMMENT '案件ID',
  evidence_id BIGINT DEFAULT NULL COMMENT '证据条目ID',
  side VARCHAR(10) NOT NULL DEFAULT 'our' COMMENT 'our/theirs',
  stance VARCHAR(16) DEFAULT '' COMMENT '质证立场：认可/部分认可/不认可',
  kb_id BIGINT DEFAULT NULL COMMENT '引用的答复库条目ID',
  kb_title VARCHAR(300) DEFAULT '' COMMENT '引用口径标题',
  kb_no VARCHAR(120) DEFAULT '' COMMENT '条号/文号',
  kb_article VARCHAR(200) DEFAULT '' COMMENT '引用条号',
  argument TEXT COMMENT '质证意见正文',
  basis VARCHAR(500) DEFAULT '' COMMENT '法律依据',
  sort_no INT DEFAULT 0,
  create_by VARCHAR(64) DEFAULT '',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT NULL,
  del_flag CHAR(1) DEFAULT '0',
  KEY idx_exam_case (case_id),
  KEY idx_exam_evidence (evidence_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='证据质证意见（可联动答复库）';

SET @doc_parent_id = (SELECT menu_id FROM sys_menu WHERE menu_name = '文书与台账' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES (3601, '证据目录与质证', IFNULL(@doc_parent_id, 3142), 2, 'evidence-dir', 'lvheng/evidence/Directory', '', 1, 0, 'C', '0', '0', 'lv:exam:list', 'documentation', 'admin', NOW(), '证据目录与质证意见表 Word 导出')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), path = VALUES(path),
  component = VALUES(component), visible = '0', status = '0', perms = VALUES(perms), remark = VALUES(remark);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 3601 FROM sys_role r;
