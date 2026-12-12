-- 成员在岗状态（每人一行；只存状态与心跳，不存坐标/IP/设备信息）
CREATE TABLE IF NOT EXISTS lv_presence (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id     BIGINT       NOT NULL COMMENT '用户ID（与 sys_user 对应，一个账号一行）',
  state       VARCHAR(16)  NOT NULL DEFAULT 'offline' COMMENT 'office在所|court开庭|field外勤|trip出差|remote远程|leave请假|offline不在线',
  source      VARCHAR(16)  NOT NULL DEFAULT 'auto' COMMENT 'manual手动|auto心跳|approval审批联动',
  note        VARCHAR(40)           DEFAULT NULL COMMENT '一句话说明（≤40字，可为空）',
  until       DATETIME              DEFAULT NULL COMMENT '手动状态的有效期（空表示直到手动改回）',
  is_public   TINYINT      NOT NULL DEFAULT 1 COMMENT '1同事可见真实状态；0同事只看到“暂离”',
  last_ping   DATETIME              DEFAULT NULL COMMENT '最后一次心跳时间',
  create_by   VARCHAR(64)           DEFAULT '',
  create_time DATETIME              DEFAULT NULL,
  update_by   VARCHAR(64)           DEFAULT '',
  update_time DATETIME              DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lv_presence_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成员在岗状态';
