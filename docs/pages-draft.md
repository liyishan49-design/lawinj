# 文书撰写页 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-18。
> 负责人：fe-draft。范围：仅前端页面 + 菜单 SQL 补丁，未动后端、未改 `public/lvheng/js/*`、未跑 build、未重启 dev server。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/views/lvheng/draft/Write.vue` | 373 | 文书撰写页（`name: LvDraftWrite`），Vue 只做外壳，引擎 DOM 原地渲染 |
| `tools/sql/lv_menus_patch4.sql` | 97 | 菜单补丁：方案 A（UPDATE 3142，推荐，已由 lead 执行）／方案 B（3160 插入版，注释备选） |
| `docs/pages-draft.md` | — | 本文档 |

未新增 `src/api/lvheng/draft.js`：页面没有任何自己的后端调用，历史入库由引擎垫片负责（见第五节）。

## 二、路由与菜单

- 菜单树：`3140 系统外工具`（`path = lv/tools`，一级）→ `3142 文书撰写`（`path = draft`，`component = lvheng/draft/Write`，`perms = lv:draft:list`，`visible = 0`，`order_num = 2`）。
- 页面地址：**`/lv/tools/draft`**（侧栏「系统外工具 / 文书撰写」指向同一路由）。
- 补丁 `tools/sql/lv_menus_patch4.sql` 走**方案 A**：`UPDATE sys_menu ... WHERE menu_id = 3142`，幂等，另带 `INSERT IGNORE` 兜底；方案 B（`DELETE 3160-3169` 后 `INSERT 3160`）整段注释，仅在 3142 被误删时启用。
- 改完库需 **F5 刷新**（`/getRouters` 在登录后拉取，不刷新侧栏不会出现新组件）。

## 三、引擎接入方式（关键）

引擎：`public/lvheng/js/draft.js`（39 KB / 742 行，由 `public/index.html` 以 classic script 加载，暴露 `window.initDraft/generateDoc/downloadDoc`，模板数据是模块内 `const DRAFT_TEMPLATES`）。

Vue 页面的职责只有「画外壳」，引擎需要的容器一律是**空 div / 静态结构**，由引擎写 `innerHTML`：

| 引擎必需 id | 页面里的角色 | Vue 的处理 |
| --- | --- | --- |
| `#tplList` | 左侧模板列表 | 空 `<div id="tplList" class="tpl-list">`，**永不 v-if / 不重渲染** |
| `#tplTitle` / `#tplHint` / `#tplBasis` | 右栏标题 / 提示 / 依据法条 chip | 静态空节点，引擎写 `textContent` / `innerHTML` |
| `#draftForm` | 两列动态表单 | 空 `<form>`（只挂 `@submit.prevent`），字段由引擎注入 |
| `#docPanel` | 预览面板 | 静态 `class="lv-panel doc-panel hidden"`，显隐完全交给引擎 |
| `#docPreview` / `#docStat` | 文书正文 / 字数统计 | 静态空节点（正文 `contenteditable`，可在预览区直接改字） |
| `#btnGenerate` `#btnFillDemo` `#btnResetForm` `#btnCopyDoc` `#btnDownloadDoc` `#btnDownloadTxt` | 六个操作按钮 | `el-button` 带同名 id，引擎 `addEventListener` 自己绑 |

初始化与防重：

```js
initEngine() {
  const root = this.$refs.draftRoot
  if (root.dataset.draftInited === '1') return          // 同一份 DOM 只 init 一次
  if (typeof window.initDraft !== 'function') { ... }   // 引擎没加载则提示
  window.initDraft()                                    // 引擎自己渲染列表/表单/绑按钮
  root.dataset.draftInited = '1'
  window.__lvDraftInited = true
}
```

- 用 **DOM 上的 dataset** 而不是全局变量做闸门：路由离开再进来会重建 DOM，需要重新 init；而同一份 DOM 重复 init 会让所有按钮**重复绑定监听**（引擎没有内部防重）。
- 页面整体带 `lv-engine` 类，直接复用 `public/lvheng/css/engine.css` 里的 `.draft-layout / .tpl-list / .form-grid / .field / .panel / .doc-preview / .law-chip`；`toast`、modal 宿主在 `#lvEngineDock`（`public/index.html` 里已有），页面不需要自建。
- 视觉外壳用 `src/lvheng/theme.scss` 的 `.lv-page / .lv-page-head / .lv-panel / .lv-hl` 与 el-button 朱印红主色。

## 四、模板清单（9 个，共 87 个字段）

| id | 名称 | 字段数 | 示例正文（去空白字数） |
| --- | --- | --- | --- |
| `complaint` | 民事起诉状 | 12 | 612 |
| `lawyer-letter` | 律师函 | 11 | 685 |
| `termination` | 合同解除通知书 | 9 | 653 |
| `dunning` | 催款函 | 8 | 378 |
| `labor-arb` | 劳动仲裁申请书 | 13 | 646 |
| `defense` | 民事答辩状 | 9 | 404 |
| `preservation` | 财产保全申请书 | 9 | 362 |
| `jurisdiction` | 管辖权异议申请书 | 8 | 342 |
| `poa` | 授权委托书 | 8 | 191 |

字段类型由引擎按 `type` 渲染：`text / date / textarea / select`，`wide: true` 的字段跨两列（表单是 2 列栅格，textarea 基本都跨列），`required` 在生成时校验。

## 五、页面功能点

1. **左栏模板列表**：引擎渲染 `.tpl-item`（名称 + 一句话 `desc`），选中项 `.is-active` 高亮（朱印红字 + 浅红底 + 左侧竖条）；点击即切换模板，右栏标题/提示/依据法条/表单全部重绘，预览面板自动收起。
2. **右栏表单**：模板标题、一句话提示、依据法条 chip（`lawChipHtml` 生成，可点开法条），2 列字段栅格，日期字段默认今天。
3. **按钮行**：生成文书（`el-button type="primary"`）、填入示例、清空表单。文案/行为全部由引擎决定，Vue 只给样式。
4. **预览面板**：默认 `hidden`，生成后显示。标题 `doc-title` 居中（20px、字距 0.28em），正文 15px / 行高 1.9 / `pre-wrap` 保留缩进 / 衬线字体，接近中文公文观感；右上角「首行缩进」开关 + 复制全文 / 导出 Word / 导出 txt，底部 `#docStat` 显示「N 字 · 模板名」。
5. **首行缩进开关**（Vue 增强，引擎没有）：`applyIndent()` 读 `#docPreview.innerText` → 首行当标题 → 正文按「已缩进行原样保留 / 条目行（一、／（一）／1.）或 ≥24 字的长段落补两个全角空格 / 其余短行（当事人、案号、此致、落款）顶格」重排；关掉开关则全文顶格。生成后无条件重排一次，避免引擎漏缩进的长段落「秃头」。
6. **从合同带入**（顶部工具条）：读 `localStorage.lv_current_contract`（合同审查页写入的 `{text,type,stance,title,...}`），按当前模板 id 查映射表把**合同标题**填进该模板的当事人字段，并用引擎 toast 提示「已从合同带入「标题」（正文 N 字）→ 字段名」。映射表：

   | 模板 | 字段 key | 标签 |
   | --- | --- | --- |
   | `complaint` | `plaintiff` | 原告名称 |
   | `lawyer-letter` | `client` | 委托人 |
   | `termination` | `sender` | 通知方 |
   | `dunning` | `creditor` | 债权人（发函方） |
   | `labor-arb` | `respondent` | 被申请人（单位） |
   | `defense` | `respondent` | 答辩人 |
   | `preservation` | `applicant` | 申请人（原告） |
   | `jurisdiction` | `applicant` | 异议人（被告） |
   | `poa` | `principal` | 委托人 |

   合同标题为空时退化为「正文第一个非空行（截 40 字）」；没有当前合同时给 `$message.warning` 引导去合同审查页。
7. **打开历史记录**：`$router.push('/lv/history/list')`，落到历史记录页的隐藏别名路由（模块标签「文书撰写」）。

## 六、历史入库链路（不需要页面再写一遍）

```
#btnGenerate click
  → draft.js generateDoc()                       // 校验必填 → tpl.build(v) → 渲染 #docPreview/#docStat
  → draft.js saveDraftHistory()                  // window.HistoryStore.add({ module:'draft', title, summary, searchText, engine, extra, input })
  → public/lvheng/js/lv-env-store.js 垫片        // POST /dev-api/lv/history（Authorization: Bearer localStorage.lv_token）
  → 后端 LvHistoryController → lv_history 表
  → 历史记录页 GET /lv/history/list?module=draft  // 标签「文书撰写」，可查看/删除/导出/清空
```

页面里**没有**重复调用 `addHistory`，避免生成一次文书出现两条记录。

## 七、实测（2026-11-18，dev 8081 / 后端 8080）

环境：`http://localhost:8081/lv/tools/draft`，admin/admin123 登录，Chrome（ego-browser，1264×805）。

| 模板 | 字段数 | 生成字数（去空白） | 行数 | 首行缩进行数 | `#docStat` 文案 |
| --- | --- | --- | --- | --- | --- |
| 民事起诉状 `complaint` | 12 | 612 | 34 | 12（含 5 条条目行） | `612 字 · 民事起诉状` |
| 律师函 `lawyer-letter` | 11 | 685 | 25 | 12（含 7 条条目行） | `685 字 · 律师函` |

- 首屏：9 个模板项、12 个字段、2 个法条 chip、预览面板 `hidden`、`#docStat` 为空、无横向溢出（`scrollWidth = clientWidth = 1264`）。
- 点「填入示例 → 生成文书」：预览面板显示，标题 `text-align: center` / 20px，正文 `font-size: 15px`、`line-height: 28.5px`（=1.9）、`white-space: pre-wrap`、字体 Songti SC/STSong/SimSun；`window.__errs`（error + unhandledrejection 监听）为空。
- 首行缩进开关：取消 → 全 0 行缩进、字数不变（612）、标题保留；再勾选 → 恢复 12 行缩进。
- 导出文件（点「导出 Word / 导出 txt」，落 `%TEMP%\ego-browser-downloads-*`）：

  | 模板 | Word 文件名 | 大小 | txt 文件名 | 大小 |
  | --- | --- | --- | --- | --- |
  | 民事起诉状 | `民事起诉状_2026-11-18.doc` | 3,028 B | `民事起诉状.txt` | 1,795 B |
  | 律师函 | `律师函_2026-11-18.doc` | 3,102 B | `律师函.txt` | — |

  `.doc` 是 core.js `downloadDoc()` 生成的 HTML-Word：`@page A4 / 页边距 2.54cm 3.17cm`、正文 `仿宋_GB2312 16pt / line-height 1.75`、标题 `黑体 22pt 居中 letter-spacing 4pt`，双击可用 Word/WPS 打开。
- 从合同带入：预置 `lv_current_contract`（标题「采购合同（HT-2026-031）」，正文 63 字）→ toast「已从合同带入「采购合同（HT-2026-031）」（正文 63 字）→ 原告名称（原内容已替换）」，`#f_plaintiff` 值正确；律师函模板下填入 `#f_client`。
- 历史入库：生成后 `GET /dev-api/lv/history/list?module=draft` 返回 200，记录标题形如「民事起诉状 · 杭州云栖科技有限公司」、摘要「民事起诉状 · 612 字」，历史记录页按「文书撰写」标签正确展示；**验证用的记录已全部删除**（`DELETE FROM lv_history WHERE module='draft'`，表内只剩其它同事的一条 `review` 记录）。
- 切换模板：点律师函后标题/提示/11 个字段/2 个 chip 更新，预览面板重新 `hidden`，无残留。
- 编译：`tools/frontend.log` 连续 `DONE Compiled successfully`（最近 21:15:33 / 21:15:47），无 `Failed to compile`。

## 八、遗留与注意事项

1. **复制按钮**：`#btnCopyDoc` 的链路已验证（引擎 handler 收到预览全文，兜底路径可弹出「已复制到剪贴板」）；但本机 ego-browser 里 `navigator.clipboard.writeText/readText` 的 Promise 一直挂起（`Browser.grantPermissions clipboard*` + `Page.bringToFront` 后仍超时），无头环境限制，桌面 Chrome 正常。
2. `#docPreview` 是可编辑的，用户手改后「导出 / 复制 / 字数」都读当前 DOM 文本；但生成下一次文书会整体覆盖。
3. 首行缩进是**显示层**重排（写回 `innerHTML`），导出 Word/txt 用的是 `#docPreview.innerText`，所以导出结果与预览一致；关掉开关后导出也是顶格。
4. 引擎 `initDraft()` 只能调一次/份 DOM，且 `#tplList` 等容器不能被 Vue 的 `v-if` 重建——后续改这个页面请保持「静态外壳 + 空容器」的写法。
5. 菜单补丁改库后必须刷新页面；若侧栏还指向占位页，先确认 3142 的 `component` 已更新，再 F5。
6. 未做：模板字段的前端单独校验（全靠引擎 required 提示）、文书正文的行内编辑工具栏、导出 PDF（引擎只有 Word/txt）。
