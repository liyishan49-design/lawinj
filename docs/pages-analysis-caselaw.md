# 案例分析 / 类案检索 两个页面 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-18。
> 负责人：fe-analytics。范围：仅前端页面 + 菜单 SQL 补丁 + 本文件；未动后端、未跑 build、未重启 dev server。
> 引擎脚本 `public/lvheng/js/*`、`public/index.html`、`vue.config.js` 一行未改。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/lvheng/case-study.js` | 534 | 引擎适配层（包装 `case.js` / `caselaw.js` 的全局函数、示例文案、法条预取、落库数据整形、路由兜底） |
| `ruoyi-ui/src/api/lvheng/analytics.js` | 88 | 分析 / 检索接口封装（`addCaseAnalysis` / `listCaseAnalyses` / `getCaseAnalysis` / `delCaseAnalysis` / `addCaselawQuery` / `listCaselawQueries`） |
| `ruoyi-ui/src/views/lvheng/case/Analysis.vue` | 646 | 案例分析页（`name: LvCaseAnalysis`） |
| `ruoyi-ui/src/views/lvheng/case/Caselaw.vue` | 607 | 类案检索页（`name: LvCaseLaw`） |
| `tools/sql/lv_menus_patch3.sql` | 94 | 菜单补丁（**未执行**，待人工运行）；隐含 3141「案例与类案」隐藏 |
| `docs/pages-analysis-caselaw.md` | — | 本文件 |

`src/lvheng/case-study.js` 导出的能力：

```
engineFn(name) / caseEngineReady() / caselawEngineReady() / engineVersion()
CASE_TYPE_OPTIONS / ROLE_OPTIONS / MAX_INPUT_CHARS / CASE_SAMPLE / CASELAW_SAMPLE
roleLabel() / caseTypeLabel() / charCount() / confidenceOf() / levelText()
collectLawPairs(result, {broad}) / prefetchArticles(pairs)
runAnalysis(text, typeSel, role) / summaryOf(result) / stripResultForSave(result) / defaultTitle(result)
readSearchQuery() / readFacets() / readPresets() / countLawChips() / countPresets()
caselawSavePayload(text, typeSel) / saveCaseText() / readCaseText() / clearCaseText()
caselawPath(router) / bindEngineModalClose()
```

## 二、路由

两页都是**后端菜单驱动的动态路由**（`src/router/index.js` 里没有静态路由），所以必须先把补丁灌进 `sys_menu`：

| 菜单 id | 名称 | path | component | 最终 URL |
| --- | --- | --- | --- | --- |
| 3150 | 案件研判（目录 M） | `lv/case-study` | — | — |
| 3151 | 案例分析 | `analysis` | `lvheng/case/Analysis` | `/lv/case-study/analysis` |
| 3152 | 类案检索 | `caselaw` | `lvheng/case/Caselaw` | `/lv/case-study/caselaw` |

补丁顺带把原先挂在「系统外工具」下的 3141「案例与类案」（还是占位页）`visible` 置 `'1'` 隐藏，注释里给了 `DELETE` 备选。

**补丁已由 lead 于 2026-11-18 21:19:52 执行入库**（3150/3151/3152 三行 + 3141 隐藏），刷新页面后侧栏「案件研判 / 案例分析 / 类案检索」正常出现，两页 URL 实测可直达。

页面间跳转不写死路径：`caselawPath(router)` 依次 `router.resolve('/lv/case/caselaw')`、`router.resolve('/lv/case-study/caselaw')`，用 `isMissRoute()` 判断是否落到兜底路由（本项目的兜底规则是 `{path:'*', redirect:'/404'}`，resolve 后 matched 末项是 `/404` 而不是 `*`），取第一个真实存在的。将来菜单 path 调整不用改页面。

## 三、引擎接入方式

### 案例分析：直接调函数

`case.js` 里 `analyzeCase` / `renderCase` / `detectCaseType` 都是**顶层 function 声明**，是 `window` 上的属性，可以直接取；`CASE_TYPES`、`SAMPLE_CASE` 是顶层 `const`，**不在 window 上**，所以在 `case-study.js` 里按引擎原文复制了一份（案由 label、9 类示例文案）。

流程与 `Review.vue` 一致：

```
runAnalysis(text, typeSel, role)        → window.analyzeCase(...) 纯计算，不碰 DOM
collectLawPairs(result)                 → 要预取的法条 [{law, no}]（去重）
await prefetchArticles(pairs)           → window.LV_prefetchArticles → 写 window.LV_ART_CACHE
hasResult = true; await this.$nextTick()
window.renderCase(result)               → 写进 Vue 不管的 <div id="caseResult">
```

`renderCase` 只硬依赖 `#caseResult` 一个 id（`#caseTip` 有 null 守卫），所以宿主 `<div ref="resultHost" id="caseResult" class="lv-engine lv-result-host hidden">` 放在 `.lv-panel-body` 里，Vue 不接管子节点；`class` 必须带 `lv-engine`（`engine.css` 所有选择器都带 `.lv-engine` 前缀），初始加 `hidden`。

`renderCase` 自己会渲染：评分 verdict、案情要素、时间线+时效、要件表（有表述/未提及）、争议焦点（附 basis 法条 chip）、举证清单（可勾选 + 生成证据目录弹窗）、攻防与诉讼费、延伸法条。Vue 侧只补了它没有的「把握度」摘要条（`confidenceOf`：命中识别正则 0/1/≥2 条 → 低/中/高；手动指定案由时显示「手动指定」）。

### 类案检索：旧 id 容器 + `initCaseLaw()`

`caselaw.js` 是 IIFE，只导出 `window.initCaseLaw`，`buildPlan` / `renderResult` / `LAST_PLAN` 全在闭包里，**没法包装导出**，所以走容器方案：

- 页面里放引擎认的旧 id：`<textarea id="clsText">`（原生 textarea，Vue `v-model` 绑着，双向都通）、`<div id="clsResult">`（渲染宿主）。
- 案由 `<select id="clsType">` 必须是**原生 select**：引擎读 `$('#clsType').value`，而 `el-select` 没有 `inheritAttrs: false`、id 落在根 div 上，取不到值。所以页面用 `el-select` 给用户看，另有一个 `.lv-engine-triggers`（`position:absolute` + `clip:1px`）里的隐藏原生 `<select id="clsType" v-model="form.type">` 承载值。
- 隐藏 `<button id="btnClsRun">` / `<button id="btnClsClear">`：引擎按 id 绑事件，页面点「生成检索式」时 `document.getElementById('btnClsRun').click()` 交给引擎跑 `runSearch()`；点「清空」时先 `.click()` 让引擎清掉 `LAST_PLAN` 和宿主，再清 Vue 状态。
- `initCaseLaw()` 每次调用都会**重复 addEventListener**，所以页面用 `this._engineBound` 保证只调一次。
- 引擎 `runSearch` 自己会 `HistoryStore.add()` 写一条 `/lv/history`（module = `caselaw`），这是既有行为，没有改。

因为 `buildPlan` 私有不导出，页面在触发引擎前先跑一遍 `analyzeCase` 拿到 `probe`，用 `collectLawPairs(probe, {broad: true})` 预取法条——`caselaw.js` 的 `pickRelated()` 里有一句 `if (typeof getArticle === 'function' && !getArticle(law, no)) return;`，**没预取到原文的条文会被整条丢掉**，「相关法条」会明显偏少。预取后同一条案情能出 4~8 条。

## 四、接口与落库

`src/api/lvheng/analytics.js`（`request` 拦截器成功时返回 `{code, msg, data}`）：

```
addCaseAnalysis(data)      POST   /lv/case-analysis
listCaseAnalyses(query)    GET    /lv/case-analysis/list?caseType=&title=
getCaseAnalysis(id)        GET    /lv/case-analysis/{id}
delCaseAnalysis(id)        DELETE /lv/case-analysis/{id}
addCaselawQuery(data)      POST   /lv/caselaw-query
listCaselawQueries(query)  GET    /lv/caselaw-query/list?caseType=&keywords=
```

「保存分析」提交（字段对齐 `lv_case_analysis` 实际表结构）：

| 字段 | 值 |
| --- | --- |
| `title` | 弹窗里可改，默认 `买卖合同纠纷 · 2026-11-18 21:15` |
| `case_type` | 引擎识别出的 `result.type`（如 `sale`） |
| `input_text` | 案情原文 |
| `result` | `stripResultForSave(result)` 后的 JSON：裁掉 `RegExp` 与重复正文，保留 score/level/amount/fee/limit/elements/missList/focuses(含 basis)/focusMiss/evidence/strategies/related/dates/counts |
| `remark` | 弹窗里手填 |

「保存检索」提交（对齐 `lv_caselaw_query`）：`case_type` = 识别案由；`keywords` = 当前检索式（≤480 字，后端必填校验）；`facets` = `{type, typeId, facets:[{key,text,on}], amount, focuses, chars}`；`result` = `{engine, query, presets:[{key,title,note}], relatedCount, typeName, typeId, amount, focuses, chars}`。

## 五、实测数字（ego-browser，admin 登录，dev 8081）

测试时临时往 `sys_menu` 插了 3150/3151/3152（remark「测试临时行」），**测完已全部删除**，补丁文件本身没有执行。

### 案例分析：载入示例（买卖合同货款纠纷，337 字）→ 开始分析

| 指标 | 结果 |
| --- | --- |
| 识别案由 | 买卖合同纠纷（`sale`），把握度「高（命中 3 项特征）」 |
| 评分 | 70 / 100 ·「基本成立，待补证」 |
| 要件命中 | 4 / 4（待补强 0） |
| 争议焦点 | 2 项（每项带裁判口径 + 法条依据） |
| 时间线 | 4 个关键节点，时效提示「可能已过时效」 |
| 涉诉金额 | 500,000 元 |
| 诉讼费估算 | 8,800 元（一审受理费，按财产案件） |
| 渲染结果 | `#caseResult` 内 5 个 `.panel`、8 个法条 chip、举证清单 5 行 |
| 法条预取 | `LV_ART_CACHE` 11 条（民法典 577/584/585/621 等），点 chip 能弹出「第五百七十七条 · 民法典」并带真实原文与时效状态 |
| 证据目录弹窗 | 5 行表格（合同/交付凭证/验收记录/付款凭证/对账单），底部「复制目录 / 打印 · PDF / 导出 Word」 |
| 手动改案由/视角 | 选「民间借贷 / 借款合同纠纷」+「被告」→ 把握度「手动指定」、评分 40、要件命中 2 / 4、待补强 2、事实栏显示「被告 / 被申请人视角」 |
| 保存分析 | toast「分析已保存（记录 #2）」；库中 `lv_case_analysis` 行：`user_id=1`、`case_type=sale`、`input_text` 337 字、`JSON_LENGTH(result,'$.elements')=4`、`$.score=70` |
| 清空 | 输入框 0 字、`#caseResult` 内容清空并重新 `hidden`、回到空态、「保存分析」置灰 |
| JS 报错 | `window.onerror` / `unhandledrejection` 全程 0 条 |

### 类案检索：两种入口

**(1) 从案例分析「带入类案检索」**（337 字原文）→ 落到 `/lv/case-study/caselaw?from=analysis` 并自动生成：

| 指标 | 结果 |
| --- | --- |
| 案情带入 | textarea 337 字（localStorage `lv_case_analysis_text` 传文本） |
| 识别案由 | 买卖合同纠纷 |
| 要素 / 焦点 | 要素 5 项、争议焦点 2 项 |
| 检索式 | `买卖合同 质量 利息` |
| 要素 chips | 5 个（案由 + 2 焦点 = is-on，2 个事实类 = off） |
| 三套预设 | 精确式 `买卖合同 质量 利息` / 宽松式 `买卖合同` / 争点式 `质量 利息` |
| 相关法条 | 8 个 chip（`.cls-arts` 里 4 条 + 裁判口径依据 4 条），点开有原文 |
| 比对要点 | 5 条 `.cls-evi` |
| 交互 | 点宽松式 → 检索式变 `买卖合同`；勾第 2 个焦点 → `买卖合同 质量`；`is-on` 计数 2 |
| 跳官方库 | 裁判文书网 `https://wenshu.court.gov.cn/website/wenshu/.../index.html?s8=02&sorttype=1&conditions=searchWord+QWJS+买卖合同%20质量%20利息`（官方 `searchWord` 参数，未编造）；人民法院案例库 `https://rmfyalk.court.gov.cn/` |
| 导出 Word | 触发下载 `类案检索报告_2026-11-18.doc`，8,557 字节（引擎 `downloadWordReport` 的 HTML-in-doc 格式） |
| 保存检索 | toast「检索记录已保存（记录 #2）」；`lv_caselaw_query` 行：`case_type=sale`、`keywords=买卖合同 质量 利息`、`facets.focuses` 2 条、`result.presets` 3 条 |
| 清空 | 输入框 0 字、宿主清空并 `hidden`、回到空态、「生成检索式」置灰（`canRun` 为 false） |

**(2) 页内「载入示例」**（设备采购逾期交付，206 字）→ 生成检索式：

| 指标 | 结果 |
| --- | --- |
| 识别案由 | 买卖合同纠纷 |
| 要素 / 焦点 | 要素 6 项、争议焦点 2 项 |
| 检索式 | `买卖合同 违约金 质量` |
| 相关法条 | 4 条（与 hero 里「4 条相关法条」一致） |
| 三套预设 / 比对要点 | 3 套 / 5 条 |
| 涉诉金额 | 860,000 元 |

### 菜单补丁入库后回归（2026-11-18 21:20）

lead 执行补丁后重跑了一遍完整链路，全部通过：刷新 `/index` → 侧栏出现「案件研判 / 案例分析 / 类案检索」→ 直达 `/lv/case-study/analysis` → 载入示例 → 开始分析（案由买卖合同纠纷、评分 70、要件 4/4、法条 chip 8、举证 5 行）→ 保存分析（记录 #3）→ 带入类案检索 → `/lv/case-study/caselaw?from=analysis` 自动生成（检索式 `买卖合同 质量 利息`、要素 5、焦点 2、相关法条 4、预设 3、比对要点 5）→ 保存检索（记录 #3）→ 导出 Word（8.5 KB）。`window.__errs` 全程为空。回归产生的 `lv_case_analysis` / `lv_caselaw_query` / `lv_history`（module `caselaw`）已按 id 与时间删除。

## 六、测试中发现并修掉的问题

1. **引擎弹窗关不掉**：`public/index.html` 里的静态 `#modal` 有 `.modal-x` 和 `.modal-mask[data-close]`，但 `core.js` 只定义了 `closeModal()`、**没有任何调用点**，`[data-close]` 也没人绑事件。于是「证据目录」「法条原文」弹窗打开后点 ✕、点遮罩都关不掉，用户会被卡死（实测确认：点 ✕ 后 `#modal` 仍是 `modal`、没有 `hidden`）。因为不能改引擎文件，在 `case-study.js` 里补了 `bindEngineModalClose()`：在 `#modal` 上做委托，点 `[data-close]` 或按 Esc 调 `window.closeModal()`，用 `dataset.closeBound` 保证只绑一次。两页 `mounted()` 都调。实测：点 ✕ 关闭 ✅，按 Esc 关闭 ✅。**建议后续把这 3 行并回 `core.js`**，其它用到 `#modal` 的页面也一起受益。
2. **「带入类案检索」跳 404**：`caselawPath()` 第一版只判断 matched 末项是 `*` 或 name 是 `404`，但本项目兜底规则是 `{path:'*', redirect:'/404'}`，`router.resolve('/lv/case/caselaw')` 返回的 matched 末项是 `/404`，于是被当成真实路由、push 到了 404 页（实测一次 `/404?from=analysis`）。改成 `isMissRoute()`：`*` / `/*` / `/404` / name `404` / `fullPath` 以 `/404` 开头都算没命中。
3. **「相关法条」数字对不上**：`countLawChips()` 第一版数的是宿主里所有 `.law-chip`（含裁判口径里的依据 chip，8 个），而 hero 写的「N 条相关法条」是 `plan.related.length`（4 条），页面上两个数字互相矛盾。改成优先数 `.cls-arts .law-chip`（「四、相关法条」那一栏），现在是 4 对 4。

## 七、遗留问题

1. **菜单已入库，无需再跑补丁**：lead 已在 2026-11-18 21:19:52 执行 `tools/sql/lv_menus_patch3.sql`（3150 案件研判 + 3151/3152，3141 置 `visible='1'`）。重新登录或刷新页面让 `/getRouters` 重新拉一次菜单即可看到；`sys_menu` 有内存缓存，改菜单后需要「系统管理 → 菜单管理」刷新或重启后端。首页那张「案例与类案（规划中）」卡片仍指向旧占位页 `lvheng/contract/Placeholder`，需要 lead 决定是否改成跳新页。
2. **类案检索的 `#clsType` 是隐藏原生 select**：`el-select` 不转发 `id`（`select.vue` 没有 `inheritAttrs: false`），引擎 `$('#clsType').value` 取不到。现在用隐藏原生 select 兜住，UI 与引擎值靠 `v-model` 同步；将来若要改 `caselaw.js`，把 `$('#clsType')` 换成读 `data-type` 之类的属性更干净。
3. **`buildPlan` 未导出**：类案页只能用「填旧 id + 触发引擎」的方式，引擎内部 `LAST_PLAN` 私有，页面拿不到 plan 对象本身，所以统计数字是解析 DOM 得到的（`readSearchQuery` / `readFacets` / `countLawChips` …）。如果以后再改 `caselaw.js`，建议顺手 `global.LV_caseLawBuildPlan = buildPlan`。
4. **导出 Word 是 HTML-in-doc**：`downloadWordReport()` 输出 `<html xmlns:o=...>` 的 .doc，Word 能打开、排版基本正确，但不是真正 OOXML；若要求 docx 需要换实现。
5. **清空后按钮置灰没有文案提示**：输入框为空时「生成检索式 / 开始分析」是 disabled 的，用户看不到原因（只有字数行的小字说明）。可以后续补一句 tooltip。
6. **类案检索会写一条历史**：引擎 `runSearch()` 里的 `HistoryStore.add()` 每次生成都会写 `/lv/history`（module = `caselaw`），页面上没有提示。测试产生的 4 条（id 13/15/16/17）已删除，`lv_case_analysis` / `lv_caselaw_query` 的测试行也已删除，临时菜单 3150–3152 已删除，`lv_history` 现只剩 lead 测试的 1 条 `review`。
