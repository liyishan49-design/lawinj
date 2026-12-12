-- =====================================================================
-- V1__20_retainer_and_archive.sql
-- 模块五：常顾服务工时月报 + 结案电子卷宗四分册
-- 幂等：可重复执行
-- =====================================================================

CREATE TABLE IF NOT EXISTS lv_retainer_hour (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  client_id BIGINT DEFAULT NULL COMMENT '客户ID',
  client_name VARCHAR(200) DEFAULT '' COMMENT '客户名称（冗余便于报表）',
  case_id BIGINT DEFAULT NULL COMMENT '关联案件ID',
  work_date DATE NOT NULL COMMENT '工作日期',
  lawyer VARCHAR(64) DEFAULT '' COMMENT '承办律师',
  hours DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '工时',
  item VARCHAR(200) DEFAULT '' COMMENT '工作事项',
  note VARCHAR(500) DEFAULT '' COMMENT '备注',
  billable CHAR(1) DEFAULT '1' COMMENT '是否计费',
  create_by VARCHAR(64) DEFAULT '',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  del_flag CHAR(1) DEFAULT '0',
  KEY idx_retainer_client (client_id, work_date),
  KEY idx_retainer_case (case_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='常顾服务工时';

CREATE TABLE IF NOT EXISTS lv_archive_volume (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  case_id BIGINT NOT NULL COMMENT '案件ID',
  volume VARCHAR(20) NOT NULL COMMENT '分册：诉讼文书/证据材料/庭审笔录/裁判文书',
  doc_name VARCHAR(300) NOT NULL COMMENT '文件名称',
  doc_path VARCHAR(600) DEFAULT '' COMMENT '相对路径或存储路径',
  source VARCHAR(20) DEFAULT 'manual' COMMENT '来源：auto/manual',
  sort_no INT DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_vol_case (case_id, volume)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='结案电子卷宗分册清单';

SET @doc_parent_id2 = (SELECT menu_id FROM sys_menu WHERE menu_name = '文书与台账' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES (3604, '常顾月报与结案归档', IFNULL(@doc_parent_id2, 3142), 3, 'archive', 'lvheng/archive/ReportAndZip', '', 1, 0, 'C', '0', '0', 'lv:archive:list', 'zip', 'admin', NOW(), '常顾工时月报 Word 导出与结案卷宗四分册打包')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), path = VALUES(path),
  component = VALUES(component), visible = '0', status = '0', perms = VALUES(perms), remark = VALUES(remark);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 3604 FROM sys_role r;
