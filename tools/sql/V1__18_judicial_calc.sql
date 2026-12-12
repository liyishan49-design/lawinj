-- =====================================================================
-- V1__18_judicial_calc.sql
-- 模块三：诉讼费用与利息工具箱（LPR 利率表 + 菜单）
-- 说明：LPR 数据仅内置官方公布值（截至 2025-05-20），后续调整由页面维护。
-- 幂等：可重复执行
-- =====================================================================

CREATE TABLE IF NOT EXISTS lv_lpr_rate (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  term VARCHAR(16) NOT NULL DEFAULT '1Y' COMMENT '期限：1Y/5Y',
  effective_date DATE NOT NULL COMMENT '生效日',
  rate DECIMAL(7,4) NOT NULL COMMENT '年利率（%）',
  note VARCHAR(200) DEFAULT '',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_lpr (term, effective_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='贷款市场报价利率（LPR）';

INSERT IGNORE INTO lv_lpr_rate (term, effective_date, rate, note) VALUES
('1Y', '2019-08-20', 4.2500, '首次公布'),
('1Y', '2019-09-20', 4.2000, ''),
('1Y', '2019-11-20', 4.1500, ''),
('1Y', '2020-02-20', 4.0500, ''),
('1Y', '2020-04-20', 3.8500, ''),
('1Y', '2022-01-20', 3.7000, ''),
('1Y', '2022-08-22', 3.6500, ''),
('1Y', '2023-06-20', 3.5500, ''),
('1Y', '2023-08-21', 3.4500, ''),
('1Y', '2024-07-22', 3.3500, ''),
('1Y', '2024-10-21', 3.1000, ''),
('1Y', '2025-05-20', 3.0000, '截至本版本最新公布值'),
('5Y', '2019-08-20', 4.8500, '首次公布'),
('5Y', '2020-04-20', 4.6500, ''),
('5Y', '2022-01-20', 4.6000, ''),
('5Y', '2022-05-20', 4.4500, ''),
('5Y', '2022-08-22', 4.3000, ''),
('5Y', '2023-06-20', 4.2000, ''),
('5Y', '2024-02-20', 3.9500, ''),
('5Y', '2024-07-22', 3.8500, ''),
('5Y', '2024-10-21', 3.6000, ''),
('5Y', '2025-05-20', 3.5000, '截至本版本最新公布值');

SET @review_parent_id = (SELECT menu_id FROM sys_menu WHERE menu_name = '审查与精算' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES (3602, '诉讼费用工具箱', IFNULL(@review_parent_id, 3000), 10, 'judicial-toolbox', 'lvheng/calc/Toolbox', '', 1, 0, 'C', '0', '0', 'lv:judicial:calc', 'money', 'admin', NOW(), '诉讼费/保全费/执行费、LPR 分段利息、法定期限推算')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), path = VALUES(path),
  component = VALUES(component), visible = '0', status = '0', perms = VALUES(perms), remark = VALUES(remark);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 3602 FROM sys_role r;
