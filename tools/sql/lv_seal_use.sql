-- 用印台账（审批通过后自动落一条用印记录）
DROP TABLE IF EXISTS lv_seal_use;
CREATE TABLE lv_seal_use (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  approval_id   BIGINT       NULL     COMMENT '来源审批单',
  seal_type     VARCHAR(30)  NOT NULL DEFAULT '' COMMENT '印章类型',
  doc_name      VARCHAR(200) NOT NULL DEFAULT '' COMMENT '文件名称',
  copies        INT          NOT NULL DEFAULT 1  COMMENT '份数',
  use_date      VARCHAR(20)  NULL     COMMENT '用印日期',
  case_ref      VARCHAR(100) NULL     COMMENT '关联案件（名称或编号）',
  reason        VARCHAR(500) NULL     COMMENT '用印用途',
  applicant_id  BIGINT       NULL     COMMENT '申请人',
  applicant     VARCHAR(64)  NULL     COMMENT '申请人姓名',
  dept_name     VARCHAR(64)  NULL     COMMENT '部门',
  status        VARCHAR(20)  NOT NULL DEFAULT 'used' COMMENT 'used/void',
  create_by     VARCHAR(64)  DEFAULT '',
  create_time   DATETIME     NULL,
  update_by     VARCHAR(64)  DEFAULT '',
  update_time   DATETIME     NULL,
  PRIMARY KEY (id),
  KEY idx_seal_time (create_time),
  KEY idx_seal_applicant (applicant_id),
  KEY idx_seal_type (seal_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用印台账';

-- 审批中心二级菜单：3307 用印台账
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3300 AND 3399 AND menu_id = 3307;
DELETE FROM sys_menu WHERE menu_id = 3307;
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES (3307, '用印台账', 3300, 7, 'Seal', 'lvheng/approval/Seal', 1, 0, 'C', '0', '0', 'lv:seal:list', 'lock', 'admin', NOW(), '用印审批通过后自动记录的用印流水');
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 3307 FROM sys_role r WHERE r.role_id IN (2100, 2101, 2102, 2104)
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu m WHERE m.role_id = r.role_id AND m.menu_id = 3307);
