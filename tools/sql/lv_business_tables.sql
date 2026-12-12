-- =============================================
-- 律衡(lvheng) 业务表（17 张）· RuoYi 移植版
-- 依据：docs/db-design.md；创建：2026-11-18
-- 说明：全部业务表带 user_id 数据隔离 + RuoYi 审计字段
-- =============================================

-- 3.1 合同主档
drop table if exists lv_contract;
create table lv_contract (
  id            bigint(20)   not null auto_increment comment '主键',
  user_id       bigint(20)   not null default 0 comment '归属用户',
  title         varchar(255) not null comment '合同标题',
  contract_type varchar(20)  default 'general' comment '类型 general/sale/lease/service/labor/loan',
  stance        varchar(10)  default 'neutral' comment '立场 neutral/partyA/partyB',
  content       longtext     comment '合同全文',
  version       int(11)      default 1 comment '版本号',
  parent_id     bigint(20)   default null comment '上一版本id，NULL=首版',
  status        varchar(10)  default 'draft' comment 'draft/final',
  create_by     varchar(64)  default '' comment '创建者',
  create_time   datetime     comment '创建时间',
  update_by     varchar(64)  default '' comment '更新者',
  update_time   datetime     comment '更新时间',
  remark        varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_type (user_id, contract_type),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='合同主档';

-- 3.2 审查结果
drop table if exists lv_review_result;
create table lv_review_result (
  id            bigint(20)   not null auto_increment comment '主键',
  contract_id   bigint(20)   not null default 0 comment '关联合同',
  user_id       bigint(20)   not null default 0 comment '归属用户',
  score         int(11)      default 0 comment '评分',
  level         varchar(10)  default '' comment '风险等级 high/mid/low',
  total_clauses int(11)      default 0 comment '条款数',
  hit_count     int(11)      default 0 comment '命中数',
  high_count    int(11)      default 0 comment '高危',
  mid_count     int(11)      default 0 comment '中危',
  low_count     int(11)      default 0 comment '提示',
  missing_count int(11)      default 0 comment '缺失条款数',
  contract_type varchar(20)  default '' comment '类型快照',
  stance        varchar(10)  default '' comment '立场快照',
  detail        json         comment '完整审查结果快照',
  create_by     varchar(64)  default '' comment '创建者',
  create_time   datetime     comment '创建时间',
  remark        varchar(500) default null comment '备注',
  primary key (id),
  key idx_contract (contract_id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='合同审查结果';

-- 3.3 本所规则（替代 localStorage）
drop table if exists lv_review_rule;
create table lv_review_rule (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属 0=全所共享 >0=个人',
  keyword     varchar(100) not null comment '触发关键词',
  level       varchar(10)  default 'high' comment 'high/mid/low',
  name        varchar(100) default '' comment '规则名',
  advice      varchar(500) default '' comment '提示语',
  enabled     tinyint(1)   default 1 comment '启停',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  update_by   varchar(64)  default '' comment '更新者',
  update_time datetime     comment '更新时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user (user_id)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='本所审查规则';

-- 3.4 文书模板
drop table if exists lv_template;
create table lv_template (
  id          bigint(20)   not null auto_increment comment '主键',
  name        varchar(100) not null comment '模板名',
  category    varchar(20)  default '' comment '分类：合同/起诉状/答辩状/律师函等',
  content     longtext     comment '模板正文（含占位变量）',
  vars        varchar(500) default '' comment '变量清单 JSON',
  builtin     tinyint(1)   default 1 comment '内置1/用户0',
  user_id     bigint(20)   default 0 comment '归属（内置=0）',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  update_by   varchar(64)  default '' comment '更新者',
  update_time datetime     comment '更新时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_category (category)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='文书模板';

-- 3.5 文书草稿
drop table if exists lv_document;
create table lv_document (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  template_id bigint(20)   default null comment '来源模板',
  title       varchar(255) default '' comment '标题',
  content     longtext     comment '内容',
  status      varchar(10)  default 'draft' comment 'draft/final',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  update_by   varchar(64)  default '' comment '更新者',
  update_time datetime     comment '更新时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='文书草稿';

-- 3.6 案件台账
drop table if exists lv_case;
create table lv_case (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  name        varchar(255) not null comment '案件名',
  case_type   varchar(20)  default 'general' comment '案由 sale/service/loan/lease/construction/labor/tort/guarantee/general',
  party       varchar(255) default '' comment '当事人',
  court       varchar(255) default '' comment '法院',
  status      varchar(10)  default 'draft' comment 'draft/pending/trial/appeal/enforce/closed',
  note        text         comment '备注',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  update_by   varchar(64)  default '' comment '更新者',
  update_time datetime     comment '更新时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user (user_id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='案件台账';

-- 3.7 案件期限
drop table if exists lv_deadline;
create table lv_deadline (
  id            bigint(20)  not null auto_increment comment '主键',
  case_id       bigint(20)  not null default 0 comment '关联案件',
  label         varchar(50) default '' comment '期限名 上诉期/举证期限/开庭等',
  assignee      varchar(64) default null comment '期限责任人',
  deadline_type varchar(20) default 'other' comment 'appeal/evidence/hearing/warranty/other',
  date          date        default null comment '到期日',
  done          tinyint(1)  default 0 comment '完成状态',
  reminder_days int(11)     default 3 comment '提前提醒天数',
  create_by     varchar(64) default '' comment '创建者',
  create_time   datetime    comment '创建时间',
  update_by     varchar(64) default '' comment '更新者',
  update_time   datetime    comment '更新时间',
  remark        varchar(500) default null comment '备注',
  primary key (id),
  key idx_case (case_id),
  key idx_date (date),
  key idx_case_date (case_id, date)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='案件期限';

-- 3.8 案例分析记录
drop table if exists lv_case_analysis;
create table lv_case_analysis (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  title       varchar(255) default '' comment '标题',
  case_type   varchar(20)  default 'general' comment '案由',
  input_text  longtext     comment '案情原文',
  result      json         comment '分析结果快照',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='案例分析记录';

-- 3.9 类案检索记录
drop table if exists lv_caselaw_query;
create table lv_caselaw_query (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  case_type   varchar(20)  default '' comment '案由',
  keywords    varchar(500) default '' comment '检索式',
  facets      json         comment '要素/焦点快照',
  result      json         comment '检索计划与链接快照',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='类案检索记录';

-- 3.10 法律主表
drop table if exists lv_law;
create table lv_law (
  id             bigint(20)   not null auto_increment comment '主键',
  name           varchar(255) not null comment '法律全名',
  short_name     varchar(50)  default '' comment '简称',
  law_type       varchar(20)  default 'law' comment 'law/regulation/judicial/local',
  status         varchar(10)  default 'in_force' comment 'in_force/retired/replaced',
  retired_law    varchar(255) default '' comment '旧法名（本条替代了谁）',
  replace_by     varchar(255) default '' comment '被谁替代',
  effective_date date         default null comment '施行日期',
  article_count  int(11)      default 0 comment '条数',
  source         varchar(50)  default '' comment '导入来源',
  create_by      varchar(64)  default '' comment '创建者',
  create_time    datetime     comment '创建时间',
  remark         varchar(500) default null comment '备注',
  primary key (id),
  unique key uk_name (name),
  key idx_short (short_name),
  key idx_status (status)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='法律主表';

-- 3.11 法条
drop table if exists lv_law_article;
create table lv_law_article (
  id       bigint(20)  not null auto_increment comment '主键',
  law_id   bigint(20)  not null default 0 comment '所属法律',
  no       varchar(20) not null comment '条号',
  content  text        not null comment '条文全文',
  primary key (id),
  key idx_law_no (law_id, no),
  fulltext key ft_content (content) with parser ngram
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='法条';

-- 3.12 新旧法映射
drop table if exists lv_law_mapping;
create table lv_law_mapping (
  id          bigint(20)   not null auto_increment comment '主键',
  old_law     varchar(255) not null comment '旧法名',
  old_no      varchar(20)  default '' comment '旧条号',
  new_law     varchar(255) default '' comment '新法名',
  new_no      varchar(20)  default '' comment '新条号（空=整体废止）',
  note        varchar(500) default '' comment '说明',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_old (old_law, old_no)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='新旧法映射';

-- 3.13 历史记录
drop table if exists lv_history;
create table lv_history (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  module      varchar(20)  not null default '' comment 'review/case/caselaw/draft/check',
  title       varchar(255) default '' comment '标题',
  summary     varchar(500) default '' comment '摘要',
  content     longtext     comment '正文/还原数据',
  input       json         comment '输入快照（还原用）',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_module (user_id, module),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='历史记录';

-- 3.14 AI 调用日志
drop table if exists lv_ai_call;
create table lv_ai_call (
  id            bigint(20)    not null auto_increment comment '主键',
  user_id       bigint(20)    not null default 0 comment '归属用户',
  module        varchar(20)   default '' comment 'ai-review/qa/translate/...',
  input_chars   int(11)       default 0 comment '输入字符数',
  prompt_tokens int(11)       default 0 comment '输入token',
  output_tokens int(11)       default 0 comment '输出token',
  cost          decimal(10,4) default 0 comment '费用（元）',
  status        varchar(10)   default 'ok' comment 'ok/fail',
  latency_ms    int(11)       default 0 comment '耗时',
  create_time   datetime      comment '创建时间',
  primary key (id),
  key idx_user_time (user_id, create_time),
  key idx_time (create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='AI 调用日志';

-- 3.15 审计日志
drop table if exists lv_audit_log;
create table lv_audit_log (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  action      varchar(50)  default '' comment 'login/export/review/delete',
  target      varchar(255) default '' comment '对象描述',
  result      varchar(10)  default 'ok' comment 'ok/fail/denied',
  ip          varchar(50)  default '' comment '来源IP',
  create_time datetime     comment '创建时间',
  primary key (id),
  key idx_time (create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='审计日志';

-- 3.16 批量审查任务
drop table if exists lv_batch_job;
create table lv_batch_job (
  id          bigint(20)   not null auto_increment comment '主键',
  user_id     bigint(20)   not null default 0 comment '归属用户',
  title       varchar(255) default '' comment '任务名',
  total       int(11)      default 0 comment '总数',
  done        int(11)      default 0 comment '完成数',
  fail        int(11)      default 0 comment '失败数',
  status      varchar(10)  default 'running' comment 'running/done/failed',
  result      json         comment '各文件结果摘要',
  create_by   varchar(64)  default '' comment '创建者',
  create_time datetime     comment '创建时间',
  update_time datetime     comment '更新时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user (user_id)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='批量审查任务';

-- 3.17 版本对比记录
drop table if exists lv_version_compare;
create table lv_version_compare (
  id          bigint(20) not null auto_increment comment '主键',
  user_id     bigint(20) not null default 0 comment '归属用户',
  contract_id bigint(20) default null comment '关联合同',
  old_content longtext   comment '旧版原文',
  new_content longtext   comment '新版原文',
  diff        json       comment 'diff 快照',
  score_old   int(11)    default 0 comment '旧版评分',
  score_new   int(11)    default 0 comment '新版评分',
  create_by   varchar(64) default '' comment '创建者',
  create_time datetime   comment '创建时间',
  remark      varchar(500) default null comment '备注',
  primary key (id),
  key idx_user_time (user_id, create_time)
) engine=InnoDB auto_increment=1 default charset=utf8mb4 comment='版本对比记录';
