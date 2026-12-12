# 审批中心（六页）· 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-19。
> 负责人：fe-approval。范围：**仅前端**（6 个视图 + 3 个共用组件 + 1 个工具模块 + 1 个 api 封装）+ 菜单 SQL 补丁 + 文档。
> 未动后端、未跑 `npm run build`、未重启 8080/8081、未执行 git。

---

## 一、文件清单

| 文件（相对 `D:\律衡`） | 字节 | 行 | 说明 |
| --- | --- | --- | --- |
| `ruoyi-ui/src/api/lvheng/approval.js` | 4520 | 153 | 10 个接口封装，前缀 `/lv/approval`，`import request from '@/utils/request'` |
| `ruoyi-ui/src/views/lvheng/approval/components/status.js` | 10679 | 348 | 状态/动作常量、图标映射、宽松 JSON 解析、表单与节点工具、本机偏好读写 |
| `ruoyi-ui/src/views/lvheng/approval/components/ApprovalTable.vue` | 9666 | 363 | 审批单列表（纯展示 + 事件上抛 + 内置分页），四页复用 |
| `ruoyi-ui/src/views/lvheng/approval/components/ApprovalDetail.vue` | 19920 | 731 | 详情弹窗：概要 / 表单 / 节点时间线 / 抄送 + 通过·驳回·转审·撤回 |
| `ruoyi-ui/src/views/lvheng/approval/components/ApplyDialog.vue` | 16040 | 549 | 发起审批弹窗：按 `formSchema` 动态渲染表单、加急、抄送 |
| `ruoyi-ui/src/views/lvheng/approval/GroupPage.vue` | 11545 | 437 | 业务/人事/财务三页共用主体（统计 + 可发起事项 + 审批单列表） |
| `ruoyi-ui/src/views/lvheng/approval/My.vue` | 10311 | 376 | 我的审批：待我审批 / 我发起的 / 抄送我的 / 我处理过的 |
| `ruoyi-ui/src/views/lvheng/approval/Biz.vue` | 827 | 27 | 业务审批（`groupCode="biz"`，薄壳） |
| `ruoyi-ui/src/views/lvheng/approval/Hr.vue` | 789 | 27 | 行政人事（`groupCode="hr"`，薄壳） |
| `ruoyi-ui/src/views/lvheng/approval/Fin.vue` | 811 | 27 | 财务审批（`groupCode="fin"`，薄壳） |
| `ruoyi-ui/src/views/lvheng/approval/Config.vue` | 13335 | 469 | 审批配置（只读）：类型 / 表单字段 / 流程节点 |
| `ruoyi-ui/src/views/lvheng/approval/Settings.vue` | 12346 | 371 | 审批设置：身份 / 列表偏好 / 规则与权限说明 |
| `tools/sql/lv_menus_patch9.sql` | 10416 | 190 | 菜单补丁（**未执行**，幂等，可重复运行） |
| `docs/pages-approval.md` | 本文件 | — | 路由 / 接口 / 语义 / 偏差 / 自检 |

辅助文件（自检用，可删）：`ruoyi-ui/tools-check-approval.cjs`。

**禁改文件零改动**（mtime 仍为 2026-11-18，未触碰）：
`ruoyi-ui/public/index.html`、`public/lvheng/js/*`、`src/router/index.js`、`src/permission.js`、`vue.config.js`、`src/lvheng/**`。

---

## 二、路由 / 菜单

一级目录 `menu_id = 3300`「审批中心」：`menu_type='M'`、`parent_id=0`、`path='lv/approval'`、`order_num=3`、`icon='checkbox'`、`visible='0'`、`status='0'`、无 `component`/`perms`。

| menu_id | 名称 | path | component | perms | order |
| --- | --- | --- | --- | --- | --- |
| 3300 | 审批中心 | `lv/approval` | —（目录） | — | 3 |
| 3301 | 我的审批 | `My` | `lvheng/approval/My` | `lv:approval:my` | 1 |
| 3302 | 业务审批 | `Biz` | `lvheng/approval/Biz` | `lv:approval:biz` | 2 |
| 3303 | 行政人事 | `Hr` | `lvheng/approval/Hr` | `lv:approval:hr` | 3 |
| 3304 | 财务审批 | `Fin` | `lvheng/approval/Fin` | `lv:approval:fin` | 4 |
| 3305 | 审批配置 | `Config` | `lvheng/approval/Config` | `lv:approval:config` | 5 |
| 3306 | 审批设置 | `Settings` | `lvheng/approval/Settings` | `lv:approval:settings` | 6 |

最终地址：`/lv/approval/My`、`/lv/approval/Biz`、`/lv/approval/Hr`、`/lv/approval/Fin`、`/lv/approval/Config`、`/lv/approval/Settings`。

角色授权（`sys_role_menu` 共 26 行）：

| role_id | 角色 | 授权菜单 |
| --- | --- | --- |
| 2100 | 律所管理员 firmAdmin | 3300 + 3301-3306（7） |
| 2101 | 律师 lawyer | 3300 + 3301-3304（5） |
| 2102 | 律师助理 assistant | 3300 + 3301-3304（5） |
| 2103 | 只读 readonly | 3300 + 3301（2） |
| 2104 | 财务 finance | 3300 + 3301-3306（7） |

`admin`（userId=1）为超管，`/getRouters` 返回全部菜单，无需授权。

### 执行命令（需人工确认后执行，本补丁未运行）

```bat
mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_menus_patch9.sql
```

执行后自检：

```sql
SELECT menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon
  FROM sys_menu WHERE menu_id BETWEEN 3300 AND 3399 ORDER BY menu_id;   -- 7 行
SELECT role_id, COUNT(*) FROM sys_role_menu
 WHERE menu_id BETWEEN 3300 AND 3399 GROUP BY role_id;                  -- 2100:7 2101:5 2102:5 2103:2 2104:7
SELECT menu_id, menu_name, order_num FROM sys_menu WHERE parent_id = 0 ORDER BY order_num;
```

菜单由 `/getRouters` 动态下发，**执行后需退出重登（或刷新页面）**才看到新入口。

---

## 三、页面结构

统一外壳：`<div class="lv-page lv-…">` + `.lv-page-head`（`<h2>中文 <span class="lv-en">EN</span></h2>` + `<p>` 一句话）+ `.lv-panel` 卡片 + `.lv-panel-foot` 分页；主色 `#a3231f`（`--lv-seal`）；所有样式块均为 `<style lang="scss" scoped>`。

### My.vue 我的审批
1. 统计条（`GET /stats` 五个数）：待我审批 / 我发起的进行中 / 本月通过 / 本月驳回 / 抄送未读。
2. 视角切换 `el-radio-group`：待我审批 `todo`、我发起的 `mine`、抄送我的 `cc`、我处理过的 `done`；切换即重置页码。
3. 筛选：类型、状态（后端参数）+ 关键词（**仅前端过滤当前页**，见偏差 5）。
4. `ApprovalTable`：动作按钮随视角变化 —— todo = 详情/通过/驳回/转审，mine = 详情/撤回，cc = 详情/标记已读，done = 详情。
5. `ApprovalDetail` 弹窗承载实际审批动作；`ApplyDialog` 发起任意分组审批。

### Biz.vue / Hr.vue / Fin.vue
1. 统计条：待我审批、本月通过、本月驳回、可发起事项数。
2. **可发起事项**：该分组类型的卡片网格（图标 + 名称 + 审批级数 + 备注，停用类型置灰），点击直接带类型打开 `ApplyDialog`。
3. **审批单列表**：视角 `todo/mine/cc/done` + 类型 + 状态 + 关键词 + 刷新 + 发起审批；表格列 = 事项（加急标）/ 类型 / 发起人+部门 / 提交时间 / 当前节点（第 N 级 + 「待我处理」）/ 状态 / 操作。
4. 待处理行有浅红底（`--lv-seal-soft`）与左侧「待我处理」徽标。

三个页面都是 `GroupPage` 的薄壳，只传 `group-code` / `page-title` / `en-name` / `intro`。

### Config.vue 审批配置（只读）
统计（类型数 / 已启用 / 内置 / 节点合计）+ 分组切换 + 关键词 + 表格（展开行 = 表单字段表 + 流程节点链），节点链显示 seq、名称、或签/会签、审批人（部门负责人 / 角色 / 指定人）、时限、条件。

### Settings.vue 审批设置
1. 我的审批身份（vuex：姓名 / 账号 / 用户 ID / 部门 / 角色标签）。
2. 列表与提醒偏好：每页条数、默认视角、打开抄送单即已读 → `localStorage['lv-approval-prefs']`，`My.vue` 与 `GroupPage.vue` 读取生效。
3. 审批流程规则（8 条只读说明，口径见第四节）。
4. 菜单权限与可见范围（角色 → 页面矩阵）+ 五个快捷入口。

### 共用组件
- **ApprovalTable**：`rows/loading/total/pageNum/pageSize/actions/showType/showApplicant/footHint`；事件 `detail|approve|reject|transfer|cancel|read|page-change|size-change`；`actions` 决定渲染哪些按钮，`cancel` 额外校验 `applicantId === 当前用户`。
- **ApprovalDetail**：`visible.sync` + `approvalId`，`GET /{id}` 后渲染；通过/驳回用 `$prompt`（驳回必填），转审子弹窗（`GET /lv/presence/board` 选人，失败退化为手填用户 ID），撤回用 `$confirm`；成功后 `emit('changed')` 并自刷新。
- **ApplyDialog**：`visible.sync` + `groupCode` + `defaultTypeCode`；类型下拉按分组分组（`el-option-group`），选中后按 `formSchema` 动态渲染 9 种字段；必填项自动生成 `rules`；`urgent` 开关；抄送多选（失败退化手填 ID）；提交 `POST /apply` 后 `emit('applied', data)`。
- **status.js**：`APPROVAL_STATUS`/`NODE_ACTION`/`GROUP_NAMES`/`FIELD_TYPES`/`STATUS_OPTIONS`/`BOX_OPTIONS`，`statusMeta/actionMeta/iconOf/tagStyle/hexToRgba/parseJson/formFields/flowNodes/nodeCount/flattenTypes/typesOfGroup/formatTime/formatAmount/fieldText/formValuesOf/currentUserId/readPrefs/writePrefs`。

---

## 四、接口（按后端真实实现校正）

前缀 `/lv/approval`，`LvApprovalController` 提供；`request.js` 已解包 axios 并**自动对 `code!=200` 弹错并 reject**，页面 catch 里不再重复弹错。

| 方法 | 路径 | 入参 | 返回 `data` | 用途 |
| --- | --- | --- | --- | --- |
| GET | `/types` | — | `{ total, groups:[{groupCode, groupName, count, types:[…]}] }` | 类型 + 分组（各页类型下拉、卡片、配置页） |
| GET | `/types/{code}` | — | `{ type, groupName, formSchema, flowSchema }`（schema 已解析） | 发起弹窗取已解析 schema |
| GET | `/list` | `box, typeCode, status, pageNum, pageSize` | `TableDataInfo{rows,total}` | 四个列表 |
| GET | `/stats` | — | `{ todo, mineRunning, monthApproved, monthRejected, ccUnread }` | 统计条 |
| GET | `/{id}` | — | `{ approval:{…,nodes,ccUsers}, canAct, formSchema, flowSchema, groupName }` | 详情 |
| POST | `/apply` | `{ typeCode, title, formData, urgent, ccUserIds }` | 新单 `{ id, … }` | 发起 |
| POST | `/{id}/approve` | `{ opinion?, nodeId? }` | `AjaxResult` | 通过 |
| POST | `/{id}/reject` | `{ opinion, reason, nodeId? }` | `AjaxResult` | 驳回（后端读 `opinion`，前端两个键都发） |
| POST | `/{id}/transfer` | `{ toUserId, opinion, reason, nodeId? }` | `AjaxResult` | 转审 |
| POST | `/{id}/cancel` | — | `AjaxResult` | 撤回 |
| POST | `/cc/{id}/read` | — | `AjaxResult` | 抄送已读 |

`/list` 行字段：`id, typeCode, title, applicantId, applicantDeptId, bizModule, bizId, formData, status, currentNode(整数序号), urgent, finishTime, summary, createBy, createTime, typeName, groupCode, applicantName, deptName`。排序：`box=todo` 为 `urgent DESC, create_time ASC`，其余 `create_time DESC`；`box=todo` 时后端把 `canAct` 全置 1。

`nodeId` 可省略：后端 `requireMyPendingNode` 在 `nodeId==null` 时用 `selectPendingByApprover` 自动定位我的待处理节点；失败文案「你不是当前节点的审批人，或该节点已处理」（`code=403`）。

选人复用 `GET /lv/presence/board`（`LvPresence` 行，含 `userId/userName/deptName`），调用方均有失败兜底。

---

## 五、状态与节点语义

| 单据状态 | 叫法 | 色值 |
| --- | --- | --- |
| `draft` | 草稿 | `#1e40af` |
| `running` | 审批中 | `#e6a23c` |
| `approved` | 已通过 | `#67c23a` |
| `rejected` | 已驳回 | `#f56c6c` |
| `canceled` | 已撤回 | `#909399` |

| 节点动作 | 叫法 | 色值 |
| --- | --- | --- |
| `pending` | 待处理 | `#e6a23c` |
| `approved` | 已通过 | `#67c23a` |
| `rejected` | 已驳回 | `#f56c6c` |
| `transferred` | 已转审 | `#1e40af` |
| `skipped` | 已跳过 | `#909399` |

标签统一「同色字 + 同色浅底 + 同色描边」（`rgba(color, 0.08 / 0.28)`）。

流转规则（页面内已在 Settings 页如实列出）：按 `seq` 逐级推进；`mode='any'` 或签、`mode='all'` 会签（需本节点全部待处理人处理完）；条件节点（如 `amount>5000`）不满足则跳过并写审计 `approval.nodeSkip`；撤回仅发起人且尚无人处理；转审把当前节点改派给他人。

字段类型映射（`formSchema` 实际出现 9 种）：`text|textarea|select|date|number|amount|user|case|dept`。

---

## 六、与任务书/接口文档的偏差（重要）

1. **类型没有 icon 字段**：`/types` 返回的 type 无 `icon`（表 `lv_approval_type` 也没有该列），前端在 `status.js` 本地按 `code` 映射图标（18 个内置类型逐一映射，未知回落到分组图标）。
2. **列表不支持关键词**：`/list` 只有 `box/typeCode/status`，**没有 `keyword`**。页面保留搜索框，但只过滤当前已加载的一页，并在界面用 `el-alert` 明确提示「共 N 条、仅过滤当前页」，翻页后需重新搜索。要真全局搜索需后端加参数。
3. **没有 `currentNodeName`**：列表只给 `currentNode`（整数序号），前端显示「第 N 级」，节点名称只在详情页的 `nodes` 里。
4. **没有 `unread` 字段**：抄送未读数取 `/stats.ccUnread`；「标记已读」依据行内 `readAt`（无则显示按钮），点击后 `POST /cc/{id}/read`。
5. **驳回/转审参数名**：接口文档写 `reason`，后端实际读 `opinion`；前端两者都发，避免后续任一实现改动导致失败。
6. **`/types` 返回结构与文档不同**：真实是 `{total, groups:[{groupCode,groupName,count,types}]}`，文档写 `{types, groups:[{code,name}]}`；`status.js` 的 `flattenTypes` 两种都兼容。
7. **`/{id}` 的 nodes/ccUsers 在 `approval` 内部**，不在顶层；`ApprovalDetail` 同时兼容两种位置。
8. **菜单排序调整**：任务书要求 3300 `order_num=4` 并把案件→5、成员→6、文书→7、历史→8；但现有「法条」3120 已占 4（见 `lv_menus_order.sql`），若 3300 也取 4，同级同序号按 `menu_id` 升序会让「法条」插到「案件研判」与「审批中心」之间，与「紧跟案件研判」的语义冲突。故 3300=3，3100/3120/3200/3142/3102 依次为 4/5/6/7/8（`lv_menus_patch9.sql` 内已注明）。
9. **配置页只读**：后端只有 `GET /types`、`GET /types/{code}`，没有类型/流程的增删改接口，因此 Config.vue 不提供编辑能力，页面与文档均如实说明。
10. **设置页偏好只存浏览器**：后端无「用户审批偏好」接口，`pageSize / defaultBox / autoReadCc` 存在 `localStorage['lv-approval-prefs']`，只影响前端展示，不改流转规则。
11. **`user/case/dept` 字段无法选人/选案件**：没有对应用户/案件/部门候选接口（`/system/user/list` 有 `@PreAuthorize` 限制，不宜用），这三种字段退化为文本输入，字段下方给出提示；如需真选择器，需后端补轻量候选接口。
12. **选人复用成员看板**：`/lv/presence/board` 是「在岗看板」数据，未在岗/隐藏成员的可见性受该接口口径约束；失败时退化手填用户 ID。

---

## 七、自检方式与结果

因环境未安装 eslint（`node_modules` 内无 `eslint` 包），改用等价的多层静态检查脚本 `ruoyi-ui/tools-check-approval.cjs`：

```bat
cd /d D:\律衡\ruoyi-ui
node tools-check-approval.cjs
```

每个文件依次检查：UTF-8 无 BOM、无 CRLF、末尾换行 → `@vue/compiler-sfc.parse()`（0 error）→ `vue-template-compiler`（2.6.12，与运行时同版本）编译模板（0 error、0 tip）→ `new Function(render/staticRenderFns)` 语法 → `acorn` 解析 `<script>`（ES2020 module）→ `sass.renderSync` 编译 `<style lang="scss" scoped>`；另校验 `.vue` 必须具备 `<template>`、`<script>`、带 `scoped` + `lang="scss"` 的样式块。

实测输出（12 个文件，fail=0）：

```
OK   views/lvheng/approval/components/status.js  10679 bytes, 348 lines
OK   api/lvheng/approval.js  4520 bytes, 153 lines
OK   views/lvheng/approval/components/ApprovalTable.vue  9666 bytes, 363 lines
OK   views/lvheng/approval/components/ApprovalDetail.vue  19920 bytes, 731 lines
OK   views/lvheng/approval/components/ApplyDialog.vue  16040 bytes, 549 lines
OK   views/lvheng/approval/GroupPage.vue  11545 bytes, 437 lines
OK   views/lvheng/approval/My.vue  10311 bytes, 376 lines
OK   views/lvheng/approval/Biz.vue  827 bytes, 27 lines
OK   views/lvheng/approval/Hr.vue  789 bytes, 27 lines
OK   views/lvheng/approval/Fin.vue  811 bytes, 27 lines
OK   views/lvheng/approval/Config.vue  13335 bytes, 469 lines
OK   views/lvheng/approval/Settings.vue  12346 bytes, 371 lines

files=12 fail=0
```

检查器本身踩过的两个坑（已修正，记录备查）：acorn 7.4.1 不接受 `ecmaVersion:'latest'`（会静默卡死，须写 `2020`）；`vue-template-compiler` 产出的 `with(this){return …}` 不能按顶层脚本解析（`return` 不在函数内），须用 `new Function` 校验。

**未做**：浏览器/接口联调、`npm run build`、lint（环境无 eslint）。

---

## 八、后续建议（后端）

1. `/list` 增加 `keyword`（title / applicantName / id 模糊）与返回 `currentNodeName`、`unread`。
2. 补类型与流程的维护接口（`PUT /types/{code}`、流程节点增删），配置页即可从只读升级为可编辑。
3. 补轻量候选接口：`/lv/approval/approvers`、`/lv/case/options`、`/system/dept/options`，把 `user/case/dept` 字段从文本输入升级为选择器。
4. 抄送已读建议改为批量接口（`POST /cc/read` 带 id 列表），避免逐条请求。
5. 若要做「代理审批 / 委托」，需要后端在节点匹配时支持 delegate 表；当前转审是唯一可用的改派手段。

## 七、追加页：用印台账（2026-11-19）

- 路由 `/lv/approval/seal`（menu_id 3307，component `lvheng/approval/Seal`，perms `lv:seal:list`）。
- 数据只来自「用印申请」审批通过后的自动登记，页面不能新增；可按印章类型/关键词（文件、申请人、案件）筛选，可翻页 10/20/50。
- 顶部 6 个统计卡：累计用印 + 五种印章各自数量（来自 `/lv/seal/stats`）。
- 「作废」仅 `admin` / `firmAdmin` 可见，只把 `status` 改为 `void`，保留流水。
- 已有记录必须能「从审批单一路点回来」：表格最后一列显示「审批 #id」。
- 实测：合同章 / 委托代理合同（张三诉李四）/ 4 份，审批通过后自动出现，`__errs` 空。
