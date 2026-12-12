-- 审批中心（新功能 B）四张表 + 18 个内置审批类型
-- 幂等：可重复执行；内置类型先删除再插入，保证 form_schema / flow_schema 与文件一致
-- 执行：mysql -ulvheng -p*** lvheng < lv_approval.sql

-- 1. 审批类型（模板：表单 schema + 流程 schema）
CREATE TABLE IF NOT EXISTS lv_approval_type (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code        VARCHAR(40)  NOT NULL COMMENT '类型编码（全局唯一）',
  name        VARCHAR(80)  NOT NULL COMMENT '类型名称',
  group_code  VARCHAR(30)  NOT NULL DEFAULT 'biz' COMMENT '分组：biz业务|hr行政人事|fin财务',
  form_schema LONGTEXT     COMMENT '表单字段 JSON 数组 [{key,label,type,required,options?}]',
  flow_schema LONGTEXT     COMMENT '流程 JSON {version,nodes:[{seq,name,approverType,approverValue,mode,condition?,deadlineHours}]}',
  enabled     TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  builtin     TINYINT      NOT NULL DEFAULT 0 COMMENT '1内置 0自定义',
  remark      VARCHAR(255)          DEFAULT NULL COMMENT '备注',
  create_by   VARCHAR(64)           DEFAULT '',
  create_time DATETIME              DEFAULT NULL,
  update_by   VARCHAR(64)           DEFAULT '',
  update_time DATETIME              DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lv_approval_type_code (code),
  KEY idx_lv_approval_type_group (group_code, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批类型';

-- 2. 审批单（主单）
CREATE TABLE IF NOT EXISTS lv_approval (
  id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  type_code         VARCHAR(40)  NOT NULL COMMENT '审批类型编码',
  title             VARCHAR(200) NOT NULL COMMENT '标题',
  applicant_id      BIGINT       NOT NULL COMMENT '发起人用户ID',
  applicant_dept_id BIGINT                DEFAULT NULL COMMENT '发起人部门ID（快照）',
  biz_module        VARCHAR(30)           DEFAULT NULL COMMENT '业务模块（case/document/...）',
  biz_id            BIGINT                DEFAULT NULL COMMENT '业务主键',
  form_data         LONGTEXT     COMMENT '表单数据 JSON',
  status            VARCHAR(20)  NOT NULL DEFAULT 'running' COMMENT 'draft/running/approved/rejected/canceled',
  current_node      INT          NOT NULL DEFAULT 1 COMMENT '当前节点 seq',
  urgent            TINYINT      NOT NULL DEFAULT 0 COMMENT '1加急',
  finish_time       DATETIME              DEFAULT NULL COMMENT '办结时间',
  summary           VARCHAR(255)          DEFAULT NULL COMMENT '一句话摘要（列表展示）',
  create_by         VARCHAR(64)           DEFAULT '',
  create_time       DATETIME              DEFAULT NULL,
  update_by         VARCHAR(64)           DEFAULT '',
  update_time       DATETIME              DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_lv_approval_applicant (applicant_id, status),
  KEY idx_lv_approval_status_node (status, current_node),
  KEY idx_lv_approval_type (type_code),
  KEY idx_lv_approval_biz (biz_module, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批单';

-- 3. 审批节点（一行 = 一个审批人在某节点上的待办/意见；会签一个节点多行）
CREATE TABLE IF NOT EXISTS lv_approval_node (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  approval_id   BIGINT       NOT NULL COMMENT '审批单ID',
  seq           INT          NOT NULL COMMENT '节点序号（从 1 开始）',
  node_name     VARCHAR(60)  NOT NULL COMMENT '节点名称',
  approver_type VARCHAR(20)  NOT NULL DEFAULT 'user' COMMENT 'user/role/deptLeader/superior',
  approver_value VARCHAR(100)         DEFAULT NULL COMMENT '角色 key / 指定人ID / 空',
  mode          VARCHAR(10)  NOT NULL DEFAULT 'any' COMMENT 'any或签|all会签',
  action        VARCHAR(20)  NOT NULL DEFAULT 'pending' COMMENT 'pending/approved/rejected/transferred/skipped',
  approver_id   BIGINT                DEFAULT NULL COMMENT '实际审批人用户ID',
  opinion       VARCHAR(500)          DEFAULT NULL COMMENT '审批意见',
  acted_at      DATETIME              DEFAULT NULL COMMENT '处理时间',
  deadline      DATETIME              DEFAULT NULL COMMENT 'SLA 截止时间',
  create_by     VARCHAR(64)           DEFAULT '',
  create_time   DATETIME              DEFAULT NULL,
  update_by     VARCHAR(64)           DEFAULT '',
  update_time   DATETIME              DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_lv_approval_node_ap (approval_id, seq),
  KEY idx_lv_approval_node_approver (approver_id, action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批节点';

-- 4. 抄送
CREATE TABLE IF NOT EXISTS lv_approval_cc (
  id          BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  approval_id BIGINT NOT NULL COMMENT '审批单ID',
  user_id     BIGINT NOT NULL COMMENT '抄送人用户ID',
  read_at     DATETIME      DEFAULT NULL COMMENT '已读时间',
  create_by   VARCHAR(64)   DEFAULT '',
  create_time DATETIME      DEFAULT NULL,
  update_by   VARCHAR(64)   DEFAULT '',
  update_time DATETIME      DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lv_approval_cc (approval_id, user_id),
  KEY idx_lv_approval_cc_user (user_id, read_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批抄送';

-- ============ 内置审批类型（18 个）============
-- 流程约定：
--   biz/hr 默认两级：部门负责人(deptLeader) -> 所主任(role firmAdmin)
--   leave/trip/outing 第一步 deptLeader（同上）
--   fin 三级：部门负责人 -> 所主任 -> 财务复核（仅 amount>5000 触发）
DELETE FROM lv_approval_type WHERE builtin = 1;

INSERT INTO lv_approval_type (code, name, group_code, form_schema, flow_schema, enabled, builtin, remark, create_by, create_time) VALUES
-- ---------- 业务 biz ----------
('case_intake', '立案立项', 'biz',
 '[{"key":"client","label":"客户名称","type":"text","required":true},{"key":"caseType","label":"案件类型","type":"select","required":true,"options":["诉讼","非诉","仲裁","法律顾问"]},{"key":"party","label":"当事人","type":"text","required":true},{"key":"lawyer","label":"承办律师","type":"user","required":true},{"key":"feeType","label":"收费方式","type":"select","required":true,"options":["固定收费","风险代理","计时收费","混合收费"]},{"key":"amount","label":"预估标的额","type":"amount","required":false},{"key":"conflict","label":"利益冲突检索结果","type":"textarea","required":false},{"key":"remark","label":"备注","type":"textarea","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '立案通过后自动建案件', 'system', NOW()),

('conflict_check', '利益冲突复核', 'biz',
 '[{"key":"caseName","label":"案件名称","type":"text","required":true},{"key":"hitParty","label":"命中当事人","type":"text","required":true},{"key":"hitCase","label":"命中案件","type":"text","required":false},{"key":"reason","label":"仍然承接的理由","type":"textarea","required":true},{"key":"measure","label":"隔离措施","type":"textarea","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '利冲命中后的复核单', 'system', NOW()),

('seal_use', '用印申请', 'biz',
 '[{"key":"sealType","label":"印章类型","type":"select","required":true,"options":["公章","合同章","律师函章","公函章","财务章"]},{"key":"docName","label":"文件名称","type":"text","required":true},{"key":"copies","label":"份数","type":"number","required":true},{"key":"useDate","label":"用印日期","type":"date","required":false},{"key":"caseId","label":"关联案件","type":"case","required":false},{"key":"reason","label":"用印用途","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '通过后写用印审计', 'system', NOW()),

('letter_issue', '公函与介绍信', 'biz',
 '[{"key":"letterNo","label":"所函编号","type":"text","required":false},{"key":"target","label":"致函单位","type":"text","required":true},{"key":"purpose","label":"用途","type":"textarea","required":true},{"key":"caseId","label":"关联案件","type":"case","required":false},{"key":"copies","label":"份数","type":"number","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '所函编号登记', 'system', NOW()),

('contract_sign', '委托合同审批', 'biz',
 '[{"key":"client","label":"委托人","type":"text","required":true},{"key":"caseId","label":"关联案件","type":"case","required":false},{"key":"feeType","label":"收费方式","type":"select","required":true,"options":["固定收费","风险代理","计时收费","混合收费"]},{"key":"amount","label":"合同金额","type":"amount","required":true},{"key":"terms","label":"收费条款摘要","type":"textarea","required":true},{"key":"file","label":"合同文本","type":"text","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '合同文本 + 收费条款', 'system', NOW()),

('case_close', '结案与归档', 'biz',
 '[{"key":"caseId","label":"关联案件","type":"case","required":true},{"key":"result","label":"结案结果","type":"select","required":true,"options":["胜诉","部分胜诉","和解","撤诉","驳回"]},{"key":"closeDate","label":"结案日期","type":"date","required":true},{"key":"materials","label":"材料清单","type":"textarea","required":true},{"key":"report","label":"结案报告","type":"textarea","required":true},{"key":"feeSettled","label":"费用是否结清","type":"select","required":true,"options":["是","否"]}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '结案报告 + 材料清单', 'system', NOW()),

('case_overdue', '案件超期说明', 'biz',
 '[{"key":"caseId","label":"关联案件","type":"case","required":true},{"key":"overdueDays","label":"超期天数","type":"number","required":true},{"key":"reason","label":"超期原因","type":"textarea","required":true},{"key":"plan","label":"补救计划","type":"textarea","required":true},{"key":"expectDate","label":"预计完成日期","type":"date","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '超期原因与补救计划', 'system', NOW()),

-- ---------- 行政人事 hr ----------
('leave', '请假', 'hr',
 '[{"key":"leaveType","label":"请假类型","type":"select","required":true,"options":["年假","事假","病假","调休"]},{"key":"startDate","label":"开始日期","type":"date","required":true},{"key":"endDate","label":"结束日期","type":"date","required":true},{"key":"days","label":"请假天数","type":"number","required":true},{"key":"reason","label":"事由","type":"textarea","required":true},{"key":"backup","label":"工作交接人","type":"user","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '通过后成员状态置为请假', 'system', NOW()),

('outing', '外出报备', 'hr',
 '[{"key":"outingDate","label":"外出日期","type":"date","required":true},{"key":"destination","label":"去向","type":"text","required":true},{"key":"reason","label":"事由","type":"textarea","required":true},{"key":"hours","label":"预计时长(小时)","type":"number","required":false},{"key":"backup","label":"工作交接人","type":"user","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '外勤去向', 'system', NOW()),

('trip', '出差', 'hr',
 '[{"key":"startDate","label":"出发日期","type":"date","required":true},{"key":"endDate","label":"返回日期","type":"date","required":true},{"key":"destination","label":"目的地","type":"text","required":true},{"key":"days","label":"出差天数","type":"number","required":true},{"key":"budget","label":"预算(元)","type":"amount","required":true},{"key":"loan","label":"是否需要借款","type":"select","required":true,"options":["是","否"]},{"key":"reason","label":"出差事由","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '通过后成员状态置为出差', 'system', NOW()),

('overtime', '加班值班', 'hr',
 '[{"key":"otDate","label":"加班日期","type":"date","required":true},{"key":"startTime","label":"开始时间","type":"text","required":true},{"key":"endTime","label":"结束时间","type":"text","required":true},{"key":"hours","label":"时长(小时)","type":"number","required":true},{"key":"otType","label":"类型","type":"select","required":true,"options":["加班","值班"]},{"key":"compensate","label":"补偿方式","type":"select","required":false,"options":["调休","加班费","不计"]},{"key":"reason","label":"事由","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '加班 / 值班登记', 'system', NOW()),

('hr_change', '入职转正调岗离职', 'hr',
 '[{"key":"changeType","label":"变更类型","type":"select","required":true,"options":["入职","转正","调岗","离职"]},{"key":"userName","label":"涉及人员","type":"user","required":true},{"key":"applyDate","label":"生效日期","type":"date","required":true},{"key":"position","label":"岗位/职务","type":"text","required":false},{"key":"deptId","label":"部门","type":"dept","required":false},{"key":"reason","label":"说明","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '人事异动', 'system', NOW()),

('seal_borrow', '印章借出登记', 'hr',
 '[{"key":"sealType","label":"印章类型","type":"select","required":true,"options":["公章","合同章","律师函章","公函章","财务章"]},{"key":"borrower","label":"借用人","type":"user","required":true},{"key":"borrowDate","label":"借出时间","type":"date","required":true},{"key":"returnDate","label":"预计归还时间","type":"date","required":true},{"key":"purpose","label":"用途","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}]}',
 1, 1, '实体章外借', 'system', NOW()),

-- ---------- 财务 fin（三步；金额>5000 触发第三步财务复核）----------
('expense', '费用报销', 'fin',
 '[{"key":"expenseType","label":"费用类型","type":"select","required":true,"options":["差旅费","办案支出","办公用品","招待费","其他"]},{"key":"amount","label":"报销金额","type":"amount","required":true},{"key":"caseId","label":"关联案件","type":"case","required":false},{"key":"expenseDate","label":"费用发生日期","type":"date","required":true},{"key":"invoiceCount","label":"票据张数","type":"number","required":true},{"key":"detail","label":"费用明细","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48},{"seq":3,"name":"财务复核","approverType":"role","approverValue":"finance","mode":"any","condition":"amount>5000","deadlineHours":24}]}',
 1, 1, '金额>5000 需财务复核', 'system', NOW()),

('purchase', '采购申请', 'fin',
 '[{"key":"item","label":"采购物品/服务","type":"text","required":true},{"key":"category","label":"类别","type":"select","required":true,"options":["办公用品","设备","软件订阅","服务"]},{"key":"amount","label":"预计金额","type":"amount","required":true},{"key":"supplier","label":"供应商","type":"text","required":false},{"key":"needDate","label":"需要日期","type":"date","required":false},{"key":"reason","label":"采购理由","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48},{"seq":3,"name":"财务复核","approverType":"role","approverValue":"finance","mode":"any","condition":"amount>5000","deadlineHours":24}]}',
 1, 1, '金额>5000 需财务复核', 'system', NOW()),

('invoice', '开票申请', 'fin',
 '[{"key":"client","label":"客户名称","type":"text","required":true},{"key":"contractNo","label":"合同编号","type":"text","required":false},{"key":"amount","label":"开票金额","type":"amount","required":true},{"key":"invoiceType","label":"发票类型","type":"select","required":true,"options":["增值税普通发票","增值税专用发票","收据"]},{"key":"taxRate","label":"税率","type":"select","required":false,"options":["1%","3%","6%","9%","13%"]},{"key":"reason","label":"开票事由","type":"textarea","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48},{"seq":3,"name":"财务复核","approverType":"role","approverValue":"finance","mode":"any","condition":"amount>5000","deadlineHours":24}]}',
 1, 1, '关联合同与收款', 'system', NOW()),

('receipt', '收款认领', 'fin',
 '[{"key":"payer","label":"付款方","type":"text","required":true},{"key":"amount","label":"到账金额","type":"amount","required":true},{"key":"receiptDate","label":"到账日期","type":"date","required":true},{"key":"bankAccount","label":"收款账户","type":"text","required":false},{"key":"caseId","label":"匹配案件","type":"case","required":false},{"key":"remark","label":"说明","type":"textarea","required":false}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48},{"seq":3,"name":"财务复核","approverType":"role","approverValue":"finance","mode":"any","condition":"amount>5000","deadlineHours":24}]}',
 1, 1, '到账与案件匹配', 'system', NOW()),

('payment', '付款申请', 'fin',
 '[{"key":"payee","label":"收款方","type":"text","required":true},{"key":"amount","label":"付款金额","type":"amount","required":true},{"key":"payDate","label":"计划付款日期","type":"date","required":true},{"key":"payType","label":"款项类型","type":"select","required":true,"options":["货款","服务费","工资","报销","其他"]},{"key":"bankInfo","label":"收款账户信息","type":"text","required":false},{"key":"reason","label":"付款事由","type":"textarea","required":true}]',
 '{"version":1,"nodes":[{"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},{"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48},{"seq":3,"name":"财务复核","approverType":"role","approverValue":"finance","mode":"any","condition":"amount>5000","deadlineHours":24}]}',
 1, 1, '对外付款', 'system', NOW())
ON DUPLICATE KEY UPDATE name = VALUES(name), group_code = VALUES(group_code);
