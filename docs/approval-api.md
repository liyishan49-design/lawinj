# 审批中心后端（lv_approval）

> 落地时间：2026-11-19（D6）。代码：`ruoyi-admin/src/main/java/com/ruoyi/lvheng/{domain,mapper,service,controller}` 下 `LvApproval*`。
> 前端页面见 `docs/pages-approval.md`（另一份文档）。

## 1. 数据模型（4 张表，`tools/sql/lv_approval.sql`）

| 表 | 作用 | 关键字段 |
|---|---|---|
| `lv_approval_type` | 审批类型 + 表单结构 + 流程定义 | `code, name, group_code(biz/hr/fin), form_schema(JSON), flow_schema(JSON), builtin, enabled` |
| `lv_approval` | 一张审批单 | `type_code, title, applicant_id, applicant_dept_id, biz_module, biz_id, form_data(JSON), status(draft/running/approved/rejected/canceled), current_node, urgent, finish_time, summary` |
| `lv_approval_node` | 每个节点每个人一行 | `approval_id, seq, node_name, approver_type(user/role/deptLeader/firmAdmin), approver_value, approver_id, action(pending/approved/rejected/transferred/skipped), opinion, acted_at, deadline` |
| `lv_approval_cc` | 抄送 | `approval_id, user_id, read_at` |

内置 18 个类型：业务 7（立案立项、利冲复核、用印申请、公函介绍信、委托合同、结案归档、案件超期说明）、行政人事 6（请假、外出报备、出差、加班值班、入转调离、印章借出）、财务 5（报销、采购、开票、收款认领、付款）。`flow_schema` 形如：

```json
{"version":1,"nodes":[
  {"seq":1,"name":"部门负责人","approverType":"deptLeader","approverValue":null,"mode":"any","deadlineHours":24},
  {"seq":2,"name":"所主任","approverType":"role","approverValue":"firmAdmin","mode":"any","deadlineHours":48}
]}
```

条件节点（金额）：`{"seq":3,...,"condition":{"field":"amount","op":"gt","value":5000}}` —— 只有满足条件才生成该节点。

## 2. 流程引擎行为（`LvApprovalService`）

- 发起：按 `flow_schema.nodes` 顺序，为每个节点展开审批人（`user` 直取；`role` 取角色下全部在职用户；`deptLeader` 取 `sys_dept.leader` 匹配 `nick_name`；`firmAdmin` 取所主任角色）；解析不到时**兜底 firmAdmin 并写审计 `approval.fallback`**。
- 通过：当前节点 `mode=any` 时一人通过即推进；`mode=all` 需全部处理完。推进到下一节点，末端则 `status=approved` + `finish_time`。
- 驳回：整单 `status=rejected`，回到发起人，其余节点置 skipped。
- 转审：原行置 `transferred`，为被转交人新建 pending 行（不改变 seq）。
- 撤回：仅发起人且首节点未处理，`status=canceled`。
- 联动：请假/出差审批通过 → 调 `LvPresenceService.setSystemState(...)` 改成员状态（`source=approval`）；立案通过 → 后续接自动建案件；用印通过 → 后续接用印记录。
- 权限：非当前节点审批人操作 → `{"code":403,"msg":"你不是当前节点的审批人，或该节点已处理"}`（HTTP 仍 200，沿用若依 `ServiceException` 约定）。

## 3. 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/lv/approval/types` | 18 个类型 + 三个分组 |
| GET | `/lv/approval/types/{code}` | 单类型详情 |
| POST | `/lv/approval/apply` | `{typeCode,title,formData,urgent}` → 审批单 |
| GET | `/lv/approval/list?box=todo|mine|cc|done` | 四个盒子；带 `keyword/typeCode` |
| GET | `/lv/approval/stats` | `{todo,mineRunning,monthApproved,monthRejected,ccUnread}` |
| GET | `/lv/approval/{id}` | 详情 + 节点 + 抄送 + schema + `canAct` |
| POST | `/lv/approval/{id}/approve` / `reject` / `transfer` / `cancel` | 动作 |
| POST | `/lv/approval/cc/{id}/read` | 抄送已读 |

## 4. 实测记录（2026-11-19）

| 项 | 结果 |
|---|---|
| 类型数 | 18（biz 7 / hr 6 / fin 5） |
| 发起请假 | id=10，running，current_node=1 |
| 部门负责人解析 | `approver_type=deptLeader` → `approver_id=2100`（张律师，诉讼部负责人），**不再兜底** |
| 审批推进 | 通过 seq1 → cur=2；再通过 → approved + finish_time |
| 越权 | 非审批人/非发起人 → body `code:403` |
| 金额条件 | 3000 元不生成财务节点；8000 元生成「财务复核」 |
| 转审/抄送/撤回/驳回 | 全部按预期 |
| 审计 | `approval.start/approve/approved/transfer/cancel/reject/nodeSkip/fallback` 均落 `lv_audit_log` |

## 5. 已知偏差与下一期

1. ~~`sys_dept.leader` 为空导致兜底~~ → **已修**：`tools/sql/lv_org_finance.sql` 补齐 2100 所主任 / 2101 律衡管理员 / 2102 张律师 / 2103 李律师。
2. ~~`finance` 角色不存在~~ → **已修**：新增角色 `2104 财务复核 / finance`，赋给 firmadmin，并授权审批菜单。
3. `mode=all`（会签）逻辑已实现但 18 个内置类型全是 `any`，无数据可实测。
4. 「加签」未做（现有 approve/reject/transfer/cancel）。
5. 审批类型维护接口只到 mapper 层，未暴露增删改控制器；**可视化流程设计器属下一期**。

## 6. 用印台账（2026-11-19 追加）

用印审批通过后由 `LvApprovalService.afterApprove()` 自动写一条 `lv_seal_use` 流水（不让手工新增，避免与审批记录对不上）。

- 表 `lv_seal_use`：`approval_id, seal_type, doc_name, copies, use_date, case_ref, reason, applicant_id, applicant, dept_name, status(used/void)`。
- 接口：`GET /lv/seal/list?sealType=&keyword=&pageNum=&pageSize=`、`GET /lv/seal/stats`（累计 + 分印章计数）、`GET /lv/seal/{id}`、`PUT /lv/seal/{id}/void`（只改状态、保留流水）、`DELETE /lv/seal/{id}`（仅管理员）。
- 前端：审批中心二级「用印台账」`/lv/approval/seal`（统计卡 6 个 + 表格 + 作废）。
- 实测：发起「用印申请」（合同章 / 委托代理合同（张三诉李四） / 4 份 / 关联张三诉李四货款纠纷）→ 部门负责人通过 → 所主任通过 → `lv_seal_use` 自动生成 1 行（审批 #14），`/lv/seal/list` total=1、`keyword=张三` 命中 1、`/lv/seal/stats` = `{total:1, byType:[{合同章,1}]}`，页面渲染正常、`__errs` 空。
- 踩坑：MyBatis 注解里用 Java 文本块（`"""`）拼接 `SELECT ` + 列常量会**裁掉行尾空格**，生成 `SELECTid` 语法错误 → 列清单必须用普通字符串拼接（已在 `LvSealUseMapper` 注释里写明）。


---

## 七、代理审批（delegate）

出差、开庭、休假期间把「待我审批」临时交给同事；到期自动失效，审批轨迹里记「谁代谁审批」。

### 表结构

`lv_approval_delegate`：`id, user_id, delegate_id, type_scope, start_date, end_date, reason, enabled, create_by, create_time, update_by, update_time`。
`lv_approval_node.acted_by`：实际处理人（代理时与 approver_id 不同）。

### 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/lv/approval/delegate/list` | 返回 `{out:[我委托出去的], in:[别人委托给我的]}` |
| GET | `/lv/approval/delegate/users` | 可委托的同事（在岗） |
| POST | `/lv/approval/delegate` | 新增/编辑，`{id, delegateId, typeScope, startDate, endDate, reason}` |
| DELETE | `/lv/approval/delegate/{id}` | 删除（只能删自己的，管理员可删全部） |

### 行为

- 待办列表 box=1 命中「本人是审批人」或「有效委托覆盖该类型」；已办 box=4 命中 `approver_id` 或 `acted_by`。
- 代理人处理时意见前缀 `〔李律师 代 张律师 审批〕`，节点 `acted_by` 记代理人，页面显示「代理」标记。
- 校验：不能委托自己、代理人须在岗、起止必填、结束不早于开始、单次 ≤90 天、原因 ≤200 字。

### 实测

lawyer01 委托 lawyer02（`leave,seal_use`，2026-11-19~21）→ 李律师待办里出现张律师的请假单并可处理；节点留痕「审批人 张律师 / 实际处理 李律师 / 代理 1」。

### 踩坑

- `LvDelegate` 的日期字段必须 `@JsonFormat(pattern="yyyy-MM-dd")` + `@DateTimeFormat`，否则报 `Cannot deserialize value of type java.util.Date from String "2026-11-19"`。
- `listApprovalTypes()` 返回 `{total, groups:[{types:[]}]}`，取类型名要先展开 groups，否则页面直接显示 `leave`、`seal_use` 代码。
- 代理审批最初做在「审批设置」页内嵌面板，构建后表格/数据不刷新（同页实例复用导致渲染不更新），改为独立页 `/lv/approval/delegate`（菜单 3308）后正常。

### 7.4 被委托人接受 / 拒绝（2026-11-19 晚补）

委托**不会**在保存时立刻生效：新委托状态是 `pending`（待接受），对方点了「接受」才变成 `accepted` 并开始代审；点「拒绝」则为 `rejected`，本人继续自己审。

| 动作 | 接口 | 说明 |
|---|---|---|
| 接受 | `POST /lv/approval/delegate/{id}/accept` | 只有被委托人可操作，只能处理 `pending` |
| 拒绝 | `POST /lv/approval/delegate/{id}/reject` | 同上；拒绝后该条不再生效 |

- 表结构：`lv_approval_delegate` 增 `status varchar(16) default 'pending'`、`accepted_time datetime`（幂等 SQL 用 `information_schema` + `PREPARE` 加列）。
- 生效判定（三处必须同时加条件，少一处就会出现「没接受也能审」）：
  - `LvApprovalMapper.selectApprovalList` 的 box=1 待办子查询：`dl.enabled = 1 AND dl.status = 'accepted'`；
  - `LvDelegateMapper.countDelegation`（能否代审）：同上；
  - `LvDelegateMapper.countDelegatedAccess`（能否查看该单）：同上；
  - `LvDelegateMapper.selectPrincipalIds`（合并待办）：同上。
- 编辑已有的委托会把状态重置为 `pending`（换了代理人或改日期，必须重新接受）。
- 实测：未接受时被委托人 `box=1` 看不到、`approve` 返 `code:403 你不是该节点的审批人`；接受后待办出现、`detail.canAct=1`、可正常代审并留痕「〔李律师 代 张律师 审批〕」；重复接受返 `code:403 只有被委托人可以接受或拒绝，且只能处理待确认的委托`。

### 7.5 委托人侧红点（2026-11-19 晚补）

对方拒绝委托后，委托人要能马上看到，不必自己翻列表。

| 接口 | 说明 |
|---|---|
| `GET /lv/approval/delegate/alerts` | 返回 `{rejected, pendingOut}`：被拒绝且未读的条数、已委托但对方还没接受的条数 |
| `POST /lv/approval/delegate/read` | 委托人看过结果 → 把 `owner_read` 置 1，红点消失 |

- 表：`lv_approval_delegate.owner_read tinyint default 0`（幂等加列）；新委托默认未读，被拒绝时保持未读。
- 前端：`src/lvheng/alerts.js`（`Vue.observable` 状态 + 90 秒轮询）→ 侧栏「代理审批」菜单项右上角红点（`title` 提示「有 N 条委托被拒绝」）；点进代理审批页顶部显示红条「有 N 条委托被对方拒绝了，这些审批仍由你自己处理」，点「知道了」清红点。
- **坑**：这里不能用 `@/utils/request`——它带 RuoYi 拦截器，未登录时会跳登录页，且本次实测在拿不到 token 的时机返回 401 被吞成 0；改成 `fetch` + 显式 `Authorization: Bearer getToken()`，失败静默，红点只是提醒，不能影响主流程。

## 八、立案通过后回填案件 id（2026-11-19 晚）

**做了什么**：`case_intake` 审批通过 → 自动建 `lv_case` → 把新案件回写审批单的 `biz_module='case'`、`biz_id=<案件id>`，详情弹窗头部出现「关联 查看案件 #id」链接，点一下跳到案件台账。

**改动**
- `LvApprovalMapper.updateBiz(id, bizModule, bizId)`：`UPDATE lv_approval SET biz_module=?, biz_id=?, update_time=NOW() WHERE id=?`。
- `LvApprovalService.afterApprove` 的 `case_intake` 分支：`insertCase` 之后回写 biz；`note` 由 `buildCaseNote()` 拼成「由立案审批 #N 自动创建；客户：…；案件类型：…；承办律师：…；收费方式：…；预估标的额：…；利冲检索：…；备注：…」；补 `setCourt(form.court)`。
- `normalizeCaseType()`：表单里的「诉讼/非诉/仲裁/法律顾问」不是引擎案由口径，按关键词映射到 `sale/service/loan/lease/construction/labor/tort/guarantee/general`，识别不出就 `general`（原始值仍写进 note，不丢信息）。
- 前端 `ApprovalDetail.vue`：`bizLink` 计算属性（`biz_module==='case'` → 「查看案件 #id」跳 `/lv/case/list`；`typeCode==='seal_use' && approved` → 「查看用印台账」跳 `/lv/approval/seal`）。

**实测**：立案 #20（王五诉赵六房屋租赁）两级通过 → `lv_approval(20). biz_module=case, biz_id=205`；`lv_case(205)` 的 `party=王五诉赵六`、`case_type=general`（表单填「诉讼」→ 引擎口径 general）、note 七段齐全；浏览器点「关联 查看案件 #205」→ 跳到 `/lv/case/list`，台账首行就是该案。

**坑**：`POST /lv/approval/apply` 读的是 body 里的 **`formData`**，不是 `form`——传 `form` 会静默存成 `form_data=NULL`，立案时所有字段都是空、案件只剩标题。
