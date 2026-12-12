# 律衡(lvheng) 后端 API 契约（RuoYi 移植版）

> 给 BE / FE / QA Agent 的接口契约；主 agent 维护。
> 统一前缀：业务接口 `/lv/*`；认证走 RuoYi JWT（`Authorization: Bearer <token>`，登录后前端 axios 自动带）。
> 返回格式：RuoYi 标准 `AjaxResult {code,msg,data}`（code=200 成功，401 未登录，500 错误）；分页 `TableDataInfo {total,rows,code,msg}`（需 pageNum/pageSize 参数，PageHelper）。
> 数据隔离：所有查询带 `user_id`（后端从当前登录用户取，不信任前端传入）；列表支持 `dataScope` 由 RuoYi 框架处理。

## 一、认证与系统（RuoYi 自带，不改）
- `POST /login`、`POST /logout`、`GET /getInfo`、`GET /getRouters`
- `/system/user|role|menu|dept|post|dict|config|notice` 全套 CRUD（RuoYi 原生）
- `/monitor/online|operlog|logininfor`、`/tool/gen` 等原生保留

## 二、合同
### lv_contract
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /lv/contract/list | 分页列表（title/type 模糊筛选） |
| GET | /lv/contract/{id} | 详情（含最新审查结果） |
| POST | /lv/contract | 新建（content+type+stance+title） |
| PUT | /lv/contract | 更新（新版本 version+1、parent_id=旧id） |
| DELETE | /lv/contract/{id} | 删除（级联审查结果） |
| POST | /lv/contract/{id}/review | 触发审查（body 存 lv_review_result，detail=完整快照） |
| GET | /lv/contract/{id}/versions | 版本列表（版本对比用） |

### lv_review_result
| GET | /lv/review/result/{contractId} | 最新审查结果 |
| GET | /lv/review/history | 本人审查历史列表（分页） |

### lv_review_rule（本所规则）
| GET | /lv/review/rule/list | 本人+全所规则 |
| POST | /lv/review/rule | 新增 |
| PUT | /lv/review/rule | 更新（含 enabled） |
| DELETE | /lv/review/rule/{id} | 删除 |
| POST | /lv/review/rule/import | 批量导入（JSON 数组） |
| GET | /lv/review/rule/export | 导出 |

## 三、文书
### lv_template
| GET | /lv/template/list | 模板列表（category 筛选，builtin+本人） |
| GET | /lv/template/{id} | 详情 |
| POST | /lv/template | 新建（用户模板） |
| PUT | /lv/template | 更新 |
| DELETE | /lv/template/{id} | 删除 |
### lv_document
| GET | /lv/document/list | 分页（title 筛选） |
| GET | /lv/document/{id} | 详情 |
| POST | /lv/document | 新建（template_id 可空） |
| PUT | /lv/document | 更新 |
| DELETE | /lv/document/{id} | 删除 |

## 四、案件台账
### lv_case + lv_deadline
| GET | /lv/case/list | 分页（name/caseType/status 筛选） |
| GET | /lv/case/{id} | 详情（含 deadlines） |
| POST | /lv/case | 新建（可带 deadlines[] 数组） |
| PUT | /lv/case | 更新 |
| DELETE | /lv/case/{id} | 删除（级联 deadlines） |
| POST | /lv/case/{id}/deadline | 加期限 |
| PUT | /lv/deadline | 改期限（done/date/label） |
| DELETE | /lv/deadline/{id} | 删期限 |
| GET | /lv/case/upcoming | 未来 N 天到期（默认 30） |
| GET | /lv/case/conflict | 利益冲突：按当事人名查重（同名案件提示） |

## 五、案例/类案
| GET | /lv/case-analysis/list | 分析历史（分页） |
| POST | /lv/case-analysis | 保存分析结果（result json） |
| GET | /lv/case-analysis/{id} | 详情 |
| DELETE | /lv/case-analysis/{id} | 删除 |
| POST | /lv/caselaw-query | 保存类案检索计划 |
| GET | /lv/caselaw-query/list | 检索历史（分页） |

## 六、法条库（只读 + 同步）
| GET | /lv/law/list | 法律列表（name/short_name/status 筛选，分页） |
| GET | /lv/law/{id} | 详情（含条数） |
| GET | /lv/law/{id}/articles | 条列表（分页，可 no 筛选） |
| GET | /lv/law/article/{id} | 单条 |
| GET | /lv/law/search | 全文检索（MATCH AGAINST ngram；q 参数；分页；**Redis 缓存**） |
| GET | /lv/law/check | 法条核对：{law, no} → 存在性+引文比对（返回条文/未收录/已废止提示） |
| GET | /lv/law/mapping | 新旧法映射（old_law/old_no → new_law/new_no） |
| POST | /lv/law/sync | 从 SQLite（flk_full.db/laws.js）增量导入（管理员；导入日志 lv_audit_log） |

## 七、AI 网关（上收 Key + 限额 + 审计）
| POST | /lv/ai/chat | 统一代理：{module, prompt, context} → 转发外部模型（DeepSeek/huoshan）；**每次调用写 lv_ai_call（user_id/module/tokens/cost/latency）**；**@RateLimiter 30 次/天/人**（超限 429） |
| GET | /lv/ai/usage | 本人用量（今日/本周：次数/token/费用） |
| GET | /lv/ai/usage/admin | 管理员：全所用量汇总 + 每人明细 |
| PUT | /lv/ai/config | 管理员：模型/Key/限额配置（Key 只存服务端配置，不回传明文） |
| POST | /lv/ai/test | 测试连通（管理员） |
> Key 存储：RuoYi `sys_config` 加密存（或 application.yml 环境变量注入），前端永不接触。

## 八、批量审查
| POST | /lv/batch | 提交批量任务（files[] base64 或文本数组）→ 建 lv_batch_job |
| GET | /lv/batch/{id} | 进度轮询（total/done/fail + 已完成结果摘要） |
| DELETE | /lv/batch/{id} | 取消/删除 |

## 九、版本对比
| POST | /lv/compare | 提交 {contractId, newContent} → 存 lv_version_compare（diff 快照由前端 diff.js 算好后提交，或后端仅存原文） |
| GET | /lv/compare/list | 对比历史（分页） |

## 十、历史记录
| GET | /lv/history/list | 分页（module 筛选） |
| GET | /lv/history/{id} | 详情（含 input 快照供还原） |
| POST | /lv/history | 保存 |
| DELETE | /lv/history/{id} | 删除 |
| DELETE | /lv/history/clear?module= | 清空某模块/全部 |
| POST | /lv/history/import | 导入备份（JSON） |
| GET | /lv/history/export | 导出备份 |

## 十一、审计/监控
| GET | /lv/audit/list | 审计日志（分页，管理员） |
| GET | /lv/audit/export | 导出 |

## 前端页面清单（Vue2 + Element UI，保留律衡样式）
1. 登录页（RuoYi 原生改造：律衡品牌色/文案）
2. 主框架（RuoYi Layout：左侧导航深色 + 印章红强调）
3. 合同分组 8 页：合同审查 / 谈判清单 / 数字校验 / 模板比对 / 条款库 / 版本对比 / 批量审查 / 写入台账（含 AI 深审 + 脱敏开关 + 本所规则）
4. 案例分析（9 类案由分析 + 证据目录 + 诉讼费）
5. 类案检索（要素拆解 + 检索式 + 跳官方库）
6. 文书撰写（12 类模板 + 变量填充 + 导出 Word/txt）
7. 法条检索与核对（全文检索 + 核对 + 新旧法对照）
8. 案件台账（期限看板 + 到期提醒）
9. 历史记录（各模块内入口弹窗，本版改服务端）
10. 系统页（用户/角色/菜单/字典——RuoYi 原生 + 律衡菜单数据）
> JS 引擎（47 条规则/diff/脱敏等约 2 万行）原样保留为前端模块，从 `D:\律衡-法务工作台\assets\js\` 移植到 `ruoyi-ui/src/lvheng/`，通过 ES module 或直接 script 引入。

## 数据库连接（RuoYi）
见 config/db.ini.example（lvheng/<业务账号密码，见 config\db.ini>，3306，utf8mb4）。
