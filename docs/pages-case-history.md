# 案件台账 / 历史记录 两个页面 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-18。
> 负责人：fe-case。范围：仅前端页面 + 菜单 SQL 补丁，未动后端、未跑 build、未重启 dev server。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/api/lvheng/case.js` | 136 | 案件 / 期限 / 冲突检查 / 到期看板接口封装 |
| `ruoyi-ui/src/api/lvheng/history.js` | 96 | 历史记录列表 / 详情 / 增删 / 清空 / 导入导出 |
| `ruoyi-ui/src/views/lvheng/case/List.vue` | 1602 | 案件台账页（`name: LvCaseList`） |
| `ruoyi-ui/src/views/lvheng/history/List.vue` | 974 | 历史记录页（`name: LvHistoryList`） |
| `tools/sql/lv_menus_patch.sql` | 78 | 菜单补丁（**未执行**，待人工运行） |
| `docs/shots/case-list.png` | — | 案件台账页运行截图（含 1 个验证案件 + 2 条到期） |

未新增/未修改任何其它文件；`src/router/index.js` 曾临时加过两条 `dev-verify` 路由用于本地渲染验证，**已用 `git checkout --` 还原**（`git status` 中该文件干净）。

## 二、接口封装

`src/api/lvheng/case.js`

```
listCase(query)             GET  /lv/case/list
getCase(id)                 GET  /lv/case/{id}
addCase(data)               POST /lv/case
updateCase(data)            PUT  /lv/case
delCase(id)                 DELETE /lv/case/{id}
getUpcomingDeadlines(days)  GET  /lv/case/upcoming?days=（默认 30）
checkConflict(party)        GET  /lv/case/conflict?party=
addDeadline(caseId, data)   POST /lv/case/{id}/deadline
updateDeadline(data)        PUT  /lv/deadline
deleteDeadline(id)          DELETE /lv/deadline/{id}
```

`src/api/lvheng/history.js`

```
listHistory(query)   GET  /lv/history/list
getHistory(id)       GET  /lv/history/{id}
addHistory(data)     POST /lv/history
delHistory(id)       DELETE /lv/history/{id}
clearHistory(module) DELETE /lv/history/clear?module=（module 为空则不带参数）
importHistory(list)  POST /lv/history/import
exportHistory()      GET  /lv/history/export
```

## 三、页面功能点

### 案件台账 `views/lvheng/case/List.vue`（地址 `/lv/case/list`）

1. **未来 30 天到期看板**
   - 调 `GET /lv/case/upcoming?days=30`，按「N 天后」分组呈现（同一天的期限合为一组，组头显示「N 天后 + 条数」）。
   - 紧急度配色：已过期=红（`--lv-high`）、≤3 天=橙（`--lv-mid`）、≤7 天=黄、其余=常规色（`--lv-seal`）；卡片左侧竖条 + 天数徽标。
   - 点卡片 `openView(caseId)` 直接打开该案件的详情抽屉；顶部有「刷新」按钮与失败重试；无数据显示空态（`el-empty`，文案区分「暂无到期」与「加载失败」）。
   - 说明：后端 SQL 为 `d.date >= CURDATE() AND d.done = 0`，**不会返回已过期项**，前端红色分支只作防御。
2. **筛选区**：案件名（回车即查）、类型（8 类）、状态（6 态），查询 / 重置。
3. **列表 `el-table`**：案件名（红色可点，打开详情）、类型（chip）、当事人、法院、状态（tag）、最近期限（日期 + 名称 + 「N 天后」，按紧急度着色）、创建时间、操作（查看 / 编辑 / 删除，鼠标悬停行时才显示，保持表格紧凑）。
   - 分页：`el-pagination`，pageSize 10 / 20 / 50，total 来自 `res.total`。
   - 列表行的 `deadlines` 后端恒为 `null`，故按 id 并发（限 4）拉 `GET /lv/case/{id}` 求最近期限，结果缓存进 `deadlineMap`，失败写 null 防重复请求。
4. **新建案件对话框**（`el-dialog` 680px，复用同一表单做新建/编辑）
   - 字段：案件名（必填）、类型、当事人、法院、状态（默认「待办」）、备注（0/300）。
   - **期限可动态增删多行**：每行「名称 + 日期（`el-date-picker`，`value-format="yyyy-MM-dd"`）」，可添加/删除；新建时随案件一起 `POST /lv/case`（`deadlines:[{label,date}]`）。
5. **编辑**（同一 dialog，回填已有期限，支持「已完成」勾选）
   - 提交时做差量：新增行 → `POST /lv/case/{id}/deadline`；改动行（label/date/done）→ `PUT /lv/deadline`；移除行 → `DELETE /lv/deadline/{id}`；案件主体 → `PUT /lv/case`。
6. **查看抽屉**（`el-drawer` 540px）
   - 元信息（当事人 / 法院 / 创建时间 / 备注）+ 期限列表（日期、名称、倒计时天数、是否完成）+「编辑期限」跳编辑。
   - **利益冲突检查**按钮：调 `GET /lv/case/conflict?party=当事人名`，命中时提示「本所已有 N 个案件涉及该当事人」并列出案件（可点跳到该案详情），0 条给绿色「未发现利益冲突」。
7. 删除：`MessageBox` 二次确认（提示会连带删除全部期限）→ `DELETE /lv/case/{id}`。
8. 视觉：复用 `theme.scss` 变量与 `.lv-page / .lv-panel / .lv-stat-chip` 等通用类，印章红主色、卡片化、紧凑表格；日期统一 `slice(0,10)` 适配后端 `yyyy-MM-dd HH:mm:ss`。

### 历史记录 `views/lvheng/history/List.vue`（地址 `/lv/history`）

1. **左侧模块栏**：全部 / 合同审查（review）/ 案例分析（case）/ 类案检索（caselaw）/ 文书撰写（draft）/ 法条核对（statute）；未识别模块归入「其他」（`MODULE_FALLBACK`），不会丢数据。
2. **右侧**：搜索框（`q`，按标题/摘要检索）、刷新、按天分组列表（今天 / 昨天 / 更早，组头带日期与条数）；每条显示模块徽标、标题、摘要、时间（`HH:mm`）、操作「查看 / 删除」；分页 10/20/50。
3. **查看抽屉**：`GET /lv/history/{id}`，显示正文（`content`，保留换行）+ **`inputSnapshot` 格式化 JSON**（缩进 2 空格）+ 「复制内容」「复制 JSON」按钮 + 「删除记录」。
4. **导出备份**：`GET /lv/history/export`（兼容后端两种外壳：裸数组 或 `{data:[...]}`）→ `file-saver` 下载 `历史记录备份-YYYYMMDD.json`。
5. **导入备份**：隐藏 `input[type=file]`（accept `.json`）→ `JSON.parse` 校验必须是数组 → 二次确认（提示条数与「追加、不覆盖」）→ `POST /lv/history/import`。
6. **清空当前模块**：`DELETE /lv/history/clear?module=`；选「全部记录」时提示将清空所有模块；均二次确认。
7. 空态（区分「还没有任何工作记录」与「『某模块』暂无记录」）、加载态（骨架/loading）、错误态（失败提示 + 重试）齐全。

## 四、菜单 SQL 补丁 `tools/sql/lv_menus_patch.sql`（未执行）

执行命令：

```
D:\律衡\mysql\bin\mysql.exe -uroot -p"<见 config\db.ini 的 root_password>" --default-character-set=utf8mb4 lvheng < D:\律衡\tools\sql\lv_menus_patch.sql
```

内容要点（幂等）：

```sql
-- 1) 3101 案件台账：占位页 -> 真实页面
UPDATE sys_menu SET component='lvheng/case/List' WHERE menu_id=3101;
INSERT IGNORE INTO sys_menu (...3101 完整行...) ;          -- 兜底，已存在则忽略

-- 2) 3102 历史记录（一级菜单，path=lv/history，地址 /lv/history）
DELETE FROM sys_menu WHERE menu_id IN (3102, 3103);
INSERT INTO sys_menu VALUES (3102,'历史记录',0,5,'lv/history','lvheng/history/List','','',1,0,'C','0','0','lv:history:list','time',...);

-- 3) 3103 隐藏别名（visible='1'），让 /lv/history/list 同样可达
INSERT INTO sys_menu VALUES (3103,'历史记录（别名）',0,6,'lv/history/list','lvheng/history/List','','',1,0,'C','1','0','lv:history:list','time',...);

-- 4) 末尾 SELECT 校验 3100/3101/3102/3103
```

回滚：`UPDATE sys_menu SET component='lvheng/contract/Placeholder' WHERE menu_id=3101; DELETE FROM sys_menu WHERE menu_id IN (3102,3103);`

> 为什么多一条 3103：RuoYi 把「一级菜单 + menu_type='C'」包成 `Layout` 下的单子路由，地址就是 `lv/history`；任务里写的 `/lv/history/list` 需要单独一条隐藏路由才对得上（两条都能打开同一个页面，侧栏只显示一条）。
> 当前库内 3101 仍指 `lvheng/contract/Placeholder`（已用 `/getRouters` 核实），所以**执行 SQL 前 `/lv/case/list` 仍是占位页**。

## 五、实测结果（2026-11-18）

编译：

- `D:\律衡\tools\frontend.log` 尾部 `DONE Compiled successfully in 776ms 20:37:13`，无 `Failed to compile` / `ERROR in`（期间每次改动都编译通过）。

运行时（ego-browser，admin/admin123 登录，`/dev-verify/case` 临时路由渲染同一 SFC；验证完路由已还原）：

| 验证项 | 结果 |
| --- | --- |
| 登录后进入台账页 | 标题「案件台账 CASE LEDGER」、统计「在册案件 1 件 / 30 天内到期 2 项」正常 |
| 到期看板分组渲染 | 探针案件两条期限分别为「7 天后 · 开庭 · 2026-11-25」「13 天后 · 举证 · 2026-12-01」，分组与紧急度配色正确 |
| 表格渲染 | 表头 8 列齐全，行内显示类型 chip / 状态 tag / 最近期限「2026-11-25 开庭 7 天后」，分页 10 条/页 |
| **新建带 2 个期限的案件** | 表单填「前端验证-买卖合同纠纷 / 买卖合同 / 杭州甲乙贸易有限公司 / 杭州市西湖区人民法院」，期限「举证期限届满 2026-12-08」「开庭审理 2026-12-20」→ 提示「案件已创建（**#5**）」，库内 2 条期限，最近期限取 2026-12-08（20 天后） |
| 看板随之更新 | 新建后 3 项到期：「7 天后 / 13 天后 / 20 天后」+「在册案件 2 件 / 30 天内到期 3 项」 |
| 详情抽屉 | 显示 2 条期限与倒计时「20 天后 / 32 天后」 |
| 利益冲突检查 | 点「检查当事人」→「本所已有 1 个案件涉及该当事人」并列出命中的案件（同当事人即本案件） |
| 删除（UI） | 悬停行显示操作 → 删除 → 确认「删除案件…及其全部期限」→ 提示「案件已删除」，列表与看板即时更新 |
| 清理 | 验证案件 #5 与探针案件 #4 均删除；`GET /lv/case/list` total=0、`upcoming` **0 条**、`history` **0 条** |

历史记录页：

| 验证项 | 结果 |
| --- | --- |
| 列表渲染 | 「历史记录 WORK LOG」页，记录总数 1 条，按「今天 2026-11-18」分组，显示模块徽标「合同审查」、标题、摘要、时间 20:35 |
| 顶部按钮 | 「导出备份 / 导入备份 / 清空当前模块」均在 |
| 模块筛选 | 左栏 6 项，点「合同审查」后副标变为「合同审查」，空数据时显示「『合同审查』暂无记录」 |
| 导出备份 | 下载文件 `历史记录备份-20261118.json`，内容为**裸 JSON 数组**（1 条，字段含 content/summary/module/input 等），`input` 已做 JSON 缩进 |
| 查看抽屉 | 正文 `## 验证正文 / 第二行内容` + 输入快照格式化 JSON（`{"party": "杭州甲乙贸易有限公司", "amount": 120000}` 缩进显示）+ 复制按钮 |
| 单个删除 | 抽屉「删除记录」→ 确认「确认删除记录…」→ 提示「记录已删除」，列表回到空态 |
| 导入备份 | 上传上面导出的 JSON → 确认「即将导入… 中的 1 条记录（追加，不会覆盖现有记录）」→ 提示「成功导入 1 条记录」，列表出现 1 条 |
| 清空当前模块 | 确认「确认清空「合同审查」模块的全部记录」→ 提示「已清空 1 条记录」，总数回到 0 |
| 清理 | 验证用历史记录全部删除，`GET /lv/history/list` total=0 |

## 六、踩过的坑（后端行为，前端已适配）

1. 所有 GET 返回的日期是 `"2026-12-01 00:00:00"`（jackson 统一格式），`el-date-picker` 前必须 `slice(0,10)`；提交 `"2026-12-01"` 可正常入库。
2. `GET /lv/case/list` 的行 `deadlines` 恒为 `null`，没有「每案最近期限」接口 → 逐案补拉 + 并发限 4 + 缓存。
3. `GET /lv/case/upcoming` 的 SQL 排除已过期（`d.date >= CURDATE()`），看板不会出现红色项。
4. `GET /lv/history/export` 实际返回 `{code,msg,data:[...]}`（不是裸数组）→ 前端 `Array.isArray(res) ? res : res.data` 两种都吃。
5. `GET /lv/history/{id}` 的 `inputSnapshot` 是后端 `LvJson.parse` 后的对象/数组，可能为 null；前端做空值兜底。
6. `src/utils/request.js` 的 reject 值可能是字符串 `'error'`，所有 `catch` 都用 `(err && err.message) || '默认文案'` 取文案。

## 七、未做 / 待跟进

1. **SQL 补丁尚未执行**（按要求不自行执行）。执行前 `/lv/case/list` 仍是占位页；执行后即可直达，`/lv/history` 与 `/lv/history/list` 两条地址都可用。
2. 案件列表「最近期限」是逐案补拉（N+1），当前分页 10/20/50 尚可接受；若后续案件量大，建议后端在 list 里直接返回 `nearestDeadline`。
3. 期限的 `deadlineType`（期限类型）与 `reminderDays`（提醒天数）后端已支持，本次对话框只暴露了「名称 + 日期 + 已完成」，未做提醒天数设置。
4. 历史记录页未做「按模块统计柱状图」等增强；导入只支持本系统导出的 JSON 结构（不做旧版数据兼容）。
5. 未跑 `npm run build`、未重启 dev server、未改 `vue.config.js`、未动后端与 `D:\律衡-法务工作台`、未 git commit。
6. 视觉只在 3440×1305 与 1264×805 两个视口下点验过，未做移动端专项适配。
