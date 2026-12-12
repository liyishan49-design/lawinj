-- 代理审批（2026-11-19）
-- 场景：律师出差/开庭期间，把「待我审批」临时托付给同事，到期自动失效。
CREATE TABLE IF NOT EXISTS lv_approval_delegate (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      BIGINT       NOT NULL COMMENT '委托人（原审批人）',
  delegate_id  BIGINT       NOT NULL COMMENT '代理人（代为审批的人）',
  type_scope   VARCHAR(500) DEFAULT NULL COMMENT '适用范围：空=全部类型；否则逗号分隔的审批类型 code',
  start_date   DATE         NOT NULL COMMENT '生效日',
  end_date     DATE         NOT NULL COMMENT '失效日（含当天）',
  reason       VARCHAR(200) DEFAULT NULL COMMENT '委托原因',
  enabled      TINYINT      DEFAULT 1 COMMENT '1 生效 0 停用',
  create_by    VARCHAR(64)  DEFAULT NULL,
  create_time  DATETIME     DEFAULT NULL,
  update_by    VARCHAR(64)  DEFAULT NULL,
  update_time  DATETIME     DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_delegate_to (delegate_id, enabled, start_date, end_date),
  KEY idx_delegate_from (user_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批委托（代理审批）';

-- 节点上记录「实际处理人」，便于在详情里显示「张律师（由李律师代理）」
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lv_approval_node' AND COLUMN_NAME = 'acted_by');
SET @s := IF(@col = 0, 'ALTER TABLE lv_approval_node ADD COLUMN acted_by BIGINT DEFAULT NULL COMMENT ''实际处理人（代理审批时与 approver_id 不同）''', 'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;
