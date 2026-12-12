# 合同工具 7 页（谈判清单 / 数字校验 / 模板比对 / 条款库 / 版本对比 / 批量审查 / 写入台账）

> 落地日期：2026-11-18 · 前端：`D:\律衡\ruoyi-ui`（Vue 2.7 + element-ui / RuoYi-Vue2）
> 引擎：`public/lvheng/js/*.js` 原样复用（**未改动一行**），页面只做「取结果 → 塞 HTML → 绑事件」。
> 菜单 SQL 补丁：`D:\律衡\tools\sql\lv_menus_patch2.sql`（**未执行**，由部署时执行）。

## 1. 交付文件

| 文件 | 行数 | 作用 |
| --- | --- | --- |
| `src/lvheng/contract-store.js` | 242 | 共享「当前合同」（Vue.observable + localStorage + 事件总线） |
| `src/lvheng/contract-tools.js` | 646 | 引擎适配层：调引擎全局函数、拼 HTML、绑事件 |
| `src/lvheng/contract-page.js` | 129 | 7 个页面共用的 mixin（合同状态、运行引擎、写 `#lvToolOut`） |
| `src/lvheng/contract-tools.scss` | 281 | 合同条、工具页统计行、批量/台账表格等共用样式 |
| `src/api/lvheng/compare.js` | 33 | `saveCompare` / `listCompare` |
| `src/views/lvheng/contract/components/ContractBar.vue` | 209 | 每页顶部「当前合同」条 |
| `src/views/lvheng/contract/Triage.vue` | 101 | 谈判清单 |
| `src/views/lvheng/contract/Numbers.vue` | 95 | 数字校验 |
| `src/views/lvheng/contract/Template.vue` | 108 | 模板比对 |
| `src/views/lvheng/contract/Clauses.vue` | 152 | 条款库 |
| `src/views/lvheng/contract/Compare.vue` | 301 | 版本对比 |
| `src/views/lvheng/contract/Batch.vue` | 329 | 批量审查 |
| `src/views/lvheng/contract/Milestones.vue` | 298 | 写入台账 |
| `src/views/lvheng/contract/Review.vue` | 改动 2 处 | 保存成功后把合同写进 contractStore |
| `tools/sql/lv_menus_patch2.sql` | 91 | 菜单 3011–3017 component 指向新页 |

## 2. contractStore 设计（`src/lvheng/contract-store.js`）

「合同审查」算完把正文放进来，其余 7 页直接取，不再各自粘贴。

```js
contractState = Vue.observable({ text, title, type, stance, id, updatedAt })
contractBus   = new Vue()          // setContract 后 $emit('change')，页面 mixin 监听后清空旧结果
```

对外方法：

| 方法 | 说明 |
| --- | --- |
| `setContract(patch, opts)` | 写状态 + 写 `localStorage.lv_current_contract`；`opts.silent=true` 时不广播（版本对比填充左栏用） |
| `clearContract()` | 只清 `text/title/id`，**保留**所选类型与立场（下次粘贴不用重选） |
| `currentContract()` / `hasContract()` / `snapshotContract()` | 读取 |
| `reloadFromStorage()` | 从 localStorage 重新读一遍，有变化返回 true（多标签页同步用） |
| `appendToContract(body)` | 条款库「追加到合同末尾」 |
| `loadLatestFromServer()` | 前端没有正文时的兜底：`GET /lv/contract/list`（pageSize=8）逐份 `GET /lv/contract/{id}`，取第一份有 content 的合同 |

类型与立场：8 类合同 → 引擎 6 键（`construction→service`、`guarantee→general`，其余同名）；立场 `partyA/partyB/neutral`。
`normalize()` 会收敛脏数据：`text` 缺失时回落 `content`、`type` 缺失回落 `contractType`、stance 非法回落 `partyA`。

## 3. 每页：路由 / 引擎函数 / 后端接口 / 实测数字

所有页面结果区容器固定为 `#lvToolOut`（`class="lv-engine lv-tool-out"`），与合同审查的 `#reviewResult` / `#reviewTabs` 不冲突。
「空态」与「运行中」都用 Vue 管理，结果区始终是空 div，由 `contract-tools.js` 写 innerHTML。

### 3.1 谈判清单 `/lv/contract/triage`（`sys_menu` 3011）

- 引擎：`runReview(text, type, stance)` → `triageOf` / `BUCKET_META` → 复刻 `triageTab()` 的三档结构（`.cp-filter` + `.cp-sec[data-bucket]` + `.cp-tri`）
- 事件：`bindTriage(out)`（chips 按 `data-bucket` 切档）+ `bindLawChips` + `bindCopyButtons`；`[data-act=full]` → `router.push('/lv/contract/review')`
- 后端：`POST /lv/contract`（首次落库）+ `POST /lv/contract/{id}/review`（合同审查页负责）；本页只读，法条走 `LV_prefetchArticles` → `GET /lv/law/check`
- 实测（示例租赁合同 584 字 / 9 条条款 / 立场甲方）：评分 **49**，命中 **13** 条 → **必须改 4 / 争取改 8 / 可接受 1**；3 个分档区，点「必须改」后另两档 `hidden=true`（切档生效）

### 3.2 数字校验 `/lv/contract/numbers`（3012）

- 引擎：`auditNumbers(text)`（九类：大小写金额、单价×数量、付款比例、日期顺序、押金/租金、期限与日期格式…）→ 复刻 `numbersTab()` 的 `.cp-num`
- 事件：`bindLawChips` + `bindCopyButtons`
- 后端：无
- 实测：示例租赁合同 → **0 处**，显示「金额、比例、日期没有发现明显的前后矛盾。仍建议人工核对付款节点与验收节点是否对得上。」
- 实测（专门写的矛盾合同）：**4 处** — `high 大写金额与小写金额不一致`（5000 元 / 捌仟）、`high 单价 × 数量与总价对不上`（3000×10≠40000）、`mid 付款比例合计为 130%，超过 100%`、`mid 期限结束日早于开始日`

### 3.3 模板比对 `/lv/contract/template`（3013）

- 引擎：`scaffoldFor(type)`（用 `SCAFFOLD` 常量）+ `diffClauses(骨架, 合同条款)` → 复刻 `templateIntro()` + `renderTemplate()`
- 事件：`bindLawChips` + `bindCopyButtons`
- 后端：无
- 实测（示例租赁合同）：骨架 **11 条** → **一致 8 / 缺失 3 / 合同自拟 1**；`.cp-tmpl` 12 块，标签 `changed 8 / miss 3 / extra 1`

### 3.4 条款库 `/lv/contract/clauses`（3014）

- 引擎：`CLAUSE_LIBRARY` / `CLAUSE_KEYS`（9 类）+ `clauseVariants(key, side)` → 复刻 `renderVariants()`；**不依赖合同正文**
- 事件：`bindVariantActions(out, { list, onAppend, onCopy })`：`追加到合同末尾` → `contractStore.appendToContract()`，`复制` → `copyText()`（`@/lvheng/utils`，非 https 下回落 `execCommand`）
- 后端：无
- 实测：默认「争议解决 / 任意口径」→ **3 条**（诉讼·甲方所在地 / 仲裁·乙方所在地 / 通用），切「偏甲方口径」→ **2 条**；点「追加到合同末尾」后合同 **584 → 708 字**，提示「已追加到当前合同末尾，到「合同审查」点开始审查即可」

### 3.5 版本对比 `/lv/contract/compare`（3015）

- 引擎：`diffClauses(原稿条款, 回稿条款)` + 两次 `runReview` → 复刻 `runCompare()`（`.verdict` 评分条 + `.cp-diff-list`）
- 后端：`POST /lv/compare` 留档（`contractId / oldContent / newContent / scoreOld / scoreNew / diff{stats,items} / remark`）；`GET /lv/compare/list`
- 输入：左栏原稿（默认用当前合同，`setContract(..., {silent:true})` 回写）、右栏回稿（`readDocumentFile` 导入 .docx/.txt 或「生成演示回稿」；演示回稿把 5%→8%、80%→120%、万分之五→千分之五、删质保期、追加解释权+乙方管辖）
- 实测：原稿 **49** → 回稿 **44**（`-5分`），改动 **2 处**（changed 1 + added 1，same 8）；留档成功（`lv_version_compare` 记录 `contractId=8`、`stats{same:8,changed:1,added:1,removed:0}`）

### 3.6 批量审查 `/lv/contract/batch`（3016）

- 引擎：逐份 `readDocumentFile`（本地解析，**不上传**）→ `runReview` → 复刻 `batchTableHtml()`；导出用 `wordTable` + `downloadWordReport` + `dateStamp`
- 后端：本页**不落库**（`POST /lv/batch` 保留给后续做服务端批处理）；「载入到合同审查」写 contractStore 后 `router.push('/lv/contract/review')`
- 实测（两份 txt）：`batch-a.txt` 条款 8 / **68 分** / 高危 1 / 中危 3 / 提示 1 / 缺失 10；`batch-b.txt` 条款 7 / **77 分** / 高危 1 / 中危 2 / 提示 1 / 缺失 6；统计 chip：待审 2 份 / 已出结果 2 份 / 最低分 68；导出 `批量审查汇总_2026-11-18.doc`（HTML 683 字符，8 列表格，页脚「按当前规则库扫描，结论需律师复核」）；点行「载入审查」→ 跳 `/lv/contract/review`，store 里 `{title:'batch-a', 299 字, type:'lease'}`

### 3.7 写入台账 `/lv/contract/milestones`（3017）

- 引擎：`extractMilestones(text)`（kind：交付/验收/付款/质保/期限）→ 复刻 `milestonesHtml()`；节点名规则 `MIL_KIND[kind] + ' · ' + name`
- 后端：`POST /lv/case`（案件名默认「合同节点 · YYYY-MM-DD」，用户填了用用户的；`caseType` 取合同类型、`status` 可选 draft/pending/trial、`note` 记来源）→ `POST /lv/case/{id}/deadline` 逐条写（`label`、`date`、`deadlineType`、`remark=原文 200 字`）
- 实测：`batch-a.txt` → **3 个节点**（期限·合同期限 2025-01-01、付款 2025-12-31、期限·合同期限届满 2025-12-31），进页自动勾选 3 个有日期的；**空勾选守卫**：全不勾点写入 → warning「一条都没勾：请先勾选要写入台账的节点。空台账不写——没有节点的记录以后没人会看。」；勾选后写入 → 案件 **#6「合同节点 · 2026-11-18」** + **3 条期限**，页面提示「已写入案件 #6，共 3 条期限」，并出现「去案件台账看看」→ `/lv/case/list`

## 4. 页面统一结构

```
.lv-page
  .lv-page-head → .lv-page-title 中文名 <em>英文名</em> + .lv-page-sub 一句话说明这页做什么
  .lv-tool-statrow → 统计 chip（合同字数 / 条款数 / 命中数 / 分档数…）
  <contract-bar />            ← 当前合同条：名称、字数、条款、类型、立场 + 从合同审查带入 / 粘贴 / 清空
  .lv-panel
    .lv-panel-head → h3 + .count（未生成 / N 条命中）+ .lv-panel-tools（运行按钮）
    .lv-tool-empty（无结果时 el-empty，带入合同后文案与按钮切换成「开始…」）
    .lv-tool-busy（运行中）
    #lvToolOut.lv-engine.lv-tool-out（引擎渲染结果，Vue 不管理其子节点）
```

## 5. 菜单 SQL 补丁（`tools/sql/lv_menus_patch2.sql`，未执行）

7 条幂等 `UPDATE sys_menu SET component='lvheng/contract/XXX' WHERE menu_id=30xx`（3011→Triage、3012→Numbers、3013→Template、3014→Clauses、3015→Compare、3016→Batch、3017→Milestones），末尾附 7 条 `INSERT IGNORE` 兜底（parent_id=3000、path triage…milestones、menu_type='C'、visible='0'），并给出回滚语句（改回 `lvheng/contract/Placeholder`、visible='1'）。

> 注意：`src/store/modules/permission.js` 的开发态 `loadView` 用 ``require([`@/views/${view}`])``，所以 component 字符串必须与文件名严格一致（无 `.vue` 后缀）。执行 SQL 后需要重新登录，菜单才会重新拉取。

## 6. 验证记录（本机 dev server，8081）

- 编译：`tools/frontend.log` 多次 `DONE Compiled successfully`（最后一次 20:58:38），无 ESLint/语法错误
- 运行时：7 页逐页打开并点过主按钮，`window.onerror` 抓包为空；样式核对 —— `.cd-sum-score b` 颜色 `rgb(163,35,31)`（印章红 `--lv-seal #a3231f`）、`.cp-chip-btn` 圆角 20px、`.cp-tri` 左边框 2px，说明 `theme.scss` + `engine.css` + `contract-tools.scss` 三层样式都生效
- 临时验证手段已清除：`src/router/index.js` 里曾加的 7 条本地直连路由（`LVHENG-VERIFY` 注释块）**已删除**并重新编译成功；菜单未执行 SQL，因此现在走菜单进入这些地址仍会落到 `Placeholder` 占位页 —— 这正是预期状态
- 测试数据已清理：`lv_contract` #8、`lv_review_result` #6、`lv_version_compare` #2、`lv_case` #6 及其 3 条 `lv_deadline` 全部删除；浏览器 `localStorage.lv_current_contract` 已清空

## 7. 已知限制 / 遗留

1. **批量审查不落库**：只在前端算分并导出 Word；若要多端留档，需要接 `POST /lv/batch`（后端已具备 items/files 与 GET /lv/batch/{id}）。
2. **版本对比留档无删除接口**：`LvCompareController` 只有 POST/GET，误存只能改库；建议补 `DELETE /lv/compare/{id}`。
3. **台账写入无事务**：案件先建、期限逐条写，中途失败会留下「案件有、期限不全」的数据（页面会列出失败节点）。若要严格一致，建议后端提供「一案多期限」一次性保存接口。
4. **合同正文超长**：引擎有 `MAX_INPUT_CHARS = 200000`，页面未额外限制；批量审查一次建议不超过 20 份，避免主线程长时间占用。
5. **条款库「追加」只写本地状态**：追加后要回「合同审查」重新算分才会落库（刻意如此，避免误改已归档合同）。
