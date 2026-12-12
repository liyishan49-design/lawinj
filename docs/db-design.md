# 律衡(lvheng) · 数据库设计（RuoYi 移植版）

> 库：`lvheng`；字符集 utf8mb4；引擎 InnoDB；作者：主开发 agent；日期：2026-11-18。
> 本文件是 DB 与后端 Agent 的建表依据；表结构以最终 SQL 脚本（tools/sql/*.sql）为准。

## 一、设计原则
- 系统表全部沿用 RuoYi 自带（RuoYi-Vue 3.8.x sql 脚本），不改造。
- 业务表统一前缀 `lv_`；所有业务表带 `create_by/create_time/update_by/update_time/remark`（RuoYi 标准审计字段，由 BaseEntity 处理）。
- 用户数据隔离：业务表全部含 `user_id`（归属用户），管理员可跨用户查看（RuoYi 数据权限）。
- 法条类表只读（由导入脚本写入），查询走 FULLTEXT 索引 + Redis 缓存。

## 二、系统表（RuoYi 自带，不列全）
sys_user / sys_role / sys_menu / sys_dept / sys_post / sys_dict_type / sys_dict_data / sys_config / sys_job / sys_job_log / sys_logininfor / sys_oper_log / sys_user_role / sys_role_menu / sys_user_post / sys_role_dept / sys_user_online

## 三、业务表

### 3.1 lv_contract 合同主档
| 字段 | 类型 | 说明 |
|---|---|---|
| id | bigint PK | |
| user_id | bigint | 归属用户（索引） |
| title | varchar(255) | 合同标题 |
| contract_type | varchar(20) | general/sale/lease/service/labor/loan |
| stance | varchar(10) | neutral/partyA/partyB |
| content | longtext | 合同全文 |
| version | int | 版本号（版本对比/修订用） |
| parent_id | bigint | 上一版本 id（NULL=首版） |
| status | varchar(10) | draft/final |
| create_by/create_time/update_by/update_time/remark | | 审计字段 |

索引：idx_user_type(user_id, contract_type)、idx_user_time(user_id, create_time)

### 3.2 lv_review_result 审查结果
| id | bigint PK | |
| contract_id | bigint | 关联合同（索引） |
| score | int | 评分 |
| level | varchar(10) | high/mid/low |
| total_clauses | int | 条款数 |
| hit_count | int | 命中数 |
| high/mid/low_count | int | 分档命中数 |
| missing_count | int | 缺失条款数 |
| type/stance | | 冗余快照 |
| detail | json | 完整审查结果（findings/missing/语义/谈判清单/数字校验等） |
| create_by/create_time/remark | | |

### 3.3 lv_review_rule 本所规则（替代 localStorage）
| id | bigint PK | |
| user_id | bigint | 归属（0=全所共享，>0=个人） |
| keyword | varchar(100) | 触发关键词 |
| level | varchar(10) | high/mid/low |
| name | varchar(100) | 规则名 |
| advice | varchar(500) | 提示语 |
| enabled | tinyint | 启停 |
| create_by/create_time/update_by/update_time | | |

### 3.4 lv_template 文书模板
| id | bigint PK | |
| name | varchar(100) | 模板名 |
| category | varchar(20) | 合同/起诉状/答辩状/律师函等 12 类 |
| content | longtext | 模板正文（含变量占位） |
| vars | varchar(500) | 变量清单 JSON |
| builtin | tinyint | 内置(1)/用户(0) |
| user_id | bigint | 归属 |
| create_by/create_time/update_by/update_time | | |

### 3.5 lv_document 文书草稿
| id | bigint PK | |
| user_id | bigint | |
| template_id | bigint | 来源模板 |
| title | varchar(255) | |
| content | longtext | 生成/编辑后的文书 |
| status | varchar(10) | draft/final |
| create_by/create_time/update_by/update_time | | |

### 3.6 lv_case 案件台账
| id | bigint PK | |
| user_id | bigint（索引） | |
| name | varchar(255) | 案件名 |
| case_type | varchar(20) | sale/service/loan/lease/construction/labor/tort/guarantee/general |
| party | varchar(255) | 当事人 |
| court | varchar(255) | 法院 |
| status | varchar(10) | draft/pending/trial/appeal/enforce/closed |
| note | text | 备注 |
| create_by/create_time/update_by/update_time | | |

### 3.7 lv_deadline 案件期限
| id | bigint PK | |
| case_id | bigint（索引） | 关联案件 |
| label | varchar(50) | 上诉期/举证期限/开庭/质保等 |
| deadline_type | varchar(20) | appeal/evidence/hearing/warranty/other |
| date | date | 到期日 |
| done | tinyint | 完成状态 |
| reminder_days | int | 提前提醒天数（默认3） |
| create_by/create_time/update_by/update_time | | |

索引：idx_date(date)、idx_case_date(case_id, date)

### 3.8 lv_case_analysis 案例分析记录
| id | bigint PK | |
| user_id | bigint | |
| title | varchar(255) | |
| case_type | varchar(20) | 案由 |
| input_text | longtext | 案情原文 |
| result | json | 分析结果快照（要素/焦点/证据/时效/诉讼费/策略） |
| create_by/create_time | | |

### 3.9 lv_caselaw_query 类案检索记录
| id | bigint PK | |
| user_id | bigint | |
| case_type | varchar(20) | |
| keywords | varchar(500) | 检索式 |
| facets | json | 要素/焦点快照 |
| result | json | 检索计划与链接快照 |
| create_by/create_time | | |

### 3.10 lv_law 法律主表（法条库）
| id | bigint PK | |
| name | varchar(255) | 法律全名（中华人民共和国民法典） |
| short_name | varchar(50) | 简称（民法典） |
| law_type | varchar(20) | 法律/行政法规/司法解释/地方性法规 |
| status | varchar(10) | in_force/retired/replaced |
| retired_law | varchar(255) | 替代旧法（可空） |
| replace_by | varchar(255) | 被何法替代（可空） |
| effective_date | date | 施行日期 |
| article_count | int | 条数 |
| source | varchar(50) | 导入来源 |
| create_by/create_time | | |
索引：idx_name(name)、idx_short(short_name)

### 3.11 lv_law_article 法条
| id | bigint PK | |
| law_id | bigint（索引） | 所属法律 |
| no | varchar(20) | 条号（如 470、第18条） |
| content | text | 条文全文 |
| FULLTEXT | 索引 | content 全文索引（ngram 解析器） |
索引：idx_law_no(law_id, no)、FULLTEXT ft_content(content)

### 3.12 lv_law_mapping 新旧法映射
| id | bigint PK | |
| old_law | varchar(255) | 旧法名 |
| old_no | varchar(20) | 旧条号 |
| new_law | varchar(255) | 新法名 |
| new_no | varchar(20) | 新条号（可空=整体废止） |
| note | varchar(500) | 说明 |
| create_by/create_time | | |

### 3.13 lv_history 历史记录
| id | bigint PK | |
| user_id | bigint（索引） | |
| module | varchar(20) | review/case/caselaw/draft/check |
| title | varchar(255) | 标题 |
| summary | varchar(500) | 摘要 |
| content | longtext | 正文/还原用数据 |
| input | json | 输入快照（还原用） |
| create_by/create_time | | |

### 3.14 lv_ai_call AI 调用日志（限额/审计）
| id | bigint PK | |
| user_id | bigint（索引） | |
| module | varchar(20) | ai-review/qa/translate/... |
| input_chars | int | 输入字符数 |
| prompt_tokens | int | 输入 token |
| output_tokens | int | 输出 token |
| cost | decimal(10,4) | 费用（元，可空=未上报） |
| status | varchar(10) | ok/fail |
| latency_ms | int | 耗时 |
| create_time | datetime | |
索引：idx_user_time(user_id, create_time)

### 3.15 lv_audit_log 审计日志
| id | bigint PK | |
| user_id | bigint | |
| action | varchar(50) | login/export/review/delete 等 |
| target | varchar(255) | 对象描述 |
| result | varchar(10) | ok/fail/denied |
| ip | varchar(50) | |
| create_time | datetime | |
索引：idx_time(create_time)

### 3.16 lv_batch_job 批量审查任务
| id | bigint PK | |
| user_id | bigint | |
| title | varchar(255) | |
| total/done/fail | int | 进度 |
| status | varchar(10) | running/done/failed |
| result | json | 各文件结果摘要 |
| create_by/create_time/update_time | | |

### 3.17 lv_version_compare 版本对比记录
| id | bigint PK | |
| user_id | bigint | |
| contract_id | bigint | 关联合同 |
| old_content/new_content | longtext | 两版原文 |
| diff | json | diff 结果快照 |
| score_old/score_new | int | 两版评分 |
| create_by/create_time | | |

## 四、并发设计要点（100–200 人）
1. 连接池：Druid max-active 40、初始 10；MySQL max_connections=200。
2. 法条查询：lv_law_article 全表只读 + FULLTEXT(ngram)；热点条文 Redis 缓存（key: law:art:<id>，TTL 1h）；列表分页。
3. 菜单/字典/配置：RuoYi 自带 Redis 缓存。
4. 写操作：台账/历史/审查结果走事务（单表/少表，InnoDB 默认隔离级别足够）。
5. AI 接口：lv_ai_call 异步落库 + @RateLimiter 限流（默认 30 次/天/人，可配置）。
6. 静态资源：Vite 打包 + Nginx gzip/缓存（部署期）。
7. 定时任务（期限提醒/备份）：RuoYi Quartz，单实例调度。

## 五、数据导入（法条库）
- 来源：现律衡 `D:\律衡-法务工作台\data\flk_full.db`（1504 部 / 56,278 条）+ `assets/js/data/laws.js`（内嵌 10MB）。
- 工具：`tools/import_law.py`（读 SQLite → 批量 INSERT 到 lv_law/lv_law_article，批量 1000 条/事务，进度打印）。
- 导入校验：条数与 flk_full.db 一致（1504/56278），抽样核对条号与正文。
