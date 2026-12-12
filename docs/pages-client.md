# 客户档案页 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-19。
> 范围：仅前端 3 个文件（API 模块 + 列表页 + 本文档）。未改后端 Java、未建表、未动路由/权限/构建配置，未执行 `npm run build`、未重启任何服务。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/api/lvheng/client.js` | 97 | 客户接口封装：`listClient / getClient / clientOptions / clientStats / addClient / updateClient / deleteClient / clientCases` |
| `ruoyi-ui/src/views/lvheng/client/List.vue` | 1391 | 客户档案列表页（`name: 'LvClientList'`）：统计条 + 筛选 + 表格 + 详情抽屉 + 新建/编辑弹窗 |
| `docs/pages-client.md` | 本文件 | 路由 / 接口 / 字段口径 / 交互 / 限制 |

线索来自同目录既有实现：`src/api/lvheng/case.js`（注释风格与函数命名）、`src/views/lvheng/case/List.vue`（页头、筛选、表格、分页、抽屉的写法与配色）。

> 说明：页头用到的 `.lv-en-sub`、`.lv-desc` 在 `src/lvheng/theme.scss` 里其实**没有**定义（任务描述称"已全局存在"与实际不符）。为遵守"只改这 3 个文件"，这两个类写在 `List.vue` 的 `<style lang="scss" scoped>` 内，没有改动全局样式文件。

## 二、路由 / 菜单

- 页面路由：**`/lv/client/list`**，菜单组件路径 `lvheng/client/List`（菜单记录由项目负责人预先建好，本次未碰 `src/router/index.js`、`src/permission.js`）。
- 入口菜单由 `/getRouters` 动态下发，登录后即可见；如需换图标/排序，改 `sys_menu`，与本页无关。
- 组件 `name: 'LvClientList'`，供 keep-alive / 调试时定位。

## 三、用到的接口

| 方法 | 路径 | 用途 | 返回 |
| --- | --- | --- | --- |
| GET | `/lv/client/list` | 分页列表，参数 `pageNum,pageSize,keyword,clientType,level,status,ownerId` | `{ code, rows, total }` |
| GET | `/lv/client/stats` | 顶部四个统计卡 | `{ data: { total, byType:[{clientType,total}], byLevel:[{level,total}] } }` |
| GET | `/lv/client/options` | 客户下拉（本页未直接使用，留给立案/建案件页） | `{ data: [{ id,name,shortName,clientType }] }` |
| GET | `/lv/client/{id}` | 详情抽屉（客户全字段 + 关联案件） | `{ data: { client, cases } }` |
| POST | `/lv/client` | 新建客户 | `{ code, msg, data }`，重名 `code=400` |
| PUT | `/lv/client/{id}` | 编辑客户（全量覆盖表单字段） | `{ code, msg }` |
| DELETE | `/lv/client/{id}` | 软删除（`del_flag='2'`） | `{ code, msg }` |
| GET | `/lv/client/{id}/cases` | 仅刷新关联案件（本页用详情接口自带的 `cases`，此方法备用） | `{ data: [...] }` |

## 四、字段口径

### 4.1 客户类型 `clientType`

| 值 | 文案 |
| --- | --- |
| `company` | 企业 |
| `individual` | 个人 |
| `gov` | 政府 |
| `other` | 其他 |

### 4.2 客户等级 `level`

| 值 | 文案 | 徽标配色 |
| --- | --- | --- |
| `A` | A 类 | 印章红 `#a3231f` |
| `B` | B 类 | 橙 `#b54708` |
| `C` | C 类 | 灰 `#475467` |

### 4.3 客户状态 `status`

| 值 | 文案 | 标签类型 |
| --- | --- | --- |
| `0` | 合作中 | `success` |
| `1` | 已结束 | `info` |

> 后端返回字符串 `'0'/'1'`，页面用 `String(value)` 比较，兼容数字。后端列表固定按 `level ASC, id DESC` 排序（A 类靠前、新建靠前）。

## 五、交互说明

1. **统计条**：4 个数字卡（客户总数 / 企业 / 个人 / A 类），数据只来自 `/stats`，**不随筛选条件变化**（全局口径）；统计失败时数字归零并 toast 提示。
2. **筛选**：关键词支持名称/简称/联系人/电话（由后端 LIKE 实现），回车即搜；类型/等级/状态下拉 `change` 即查；「重置」清空条件回到第 1 页。工具栏右侧显示「共 N 位客户」。
3. **列表**：客户名称为可点击主标题，下面是简称与最多 3 个标签（`+N` 折叠）；类型为中文 chip，等级为彩色徽标；联系人列含电话小字；关联案件为 0 时灰色「—」，`>0` 时点击打开详情抽屉查看关联案件；操作列「查看/编辑/删除」。
4. **详情抽屉**：右侧 640px 抽屉，标题行含类型/等级/状态徽标，字段区展示档案全字段（地址、备注占满整行），下方「关联案件」小表格（案件名+立案时间、当事人、类型、状态），为空显示「还没有关联案件」，并固定一行提示「立案/建案件时选了这个客户，案件就会出现在这里。」；页脚可「编辑客户」。
5. **新建/编辑**：`el-dialog` + `el-form`。名称必填 ≤200 字；电话（`^[0-9+\-()（）\s]{6,20}$`）与邮箱（`^[^\s@]+@[^\s@]+\.[A-Za-z]{2,}$`）非必填、有值才校验；信用代码可空 ≤32；备注 textarea ≤1000 带计数。承办律师默认当前登录用户（昵称）。保存成功后回到列表并刷新统计；编辑时若抽屉开着同一客户，抽屉内容同步刷新。
6. **删除**：`$confirm`「删除后该客户的关联案件不会被删除，只是不再显示客户名。确定删除「X」？」→ `DELETE`，成功后刷新列表与统计；当前页最后一条删除后自动回退一页。
7. **分页**：`el-pagination`，10/20/50，布局与 case 页一致。
8. **窄屏（≤900px）**：统计卡两列、工具栏纵向换行、搜索框 100% 宽、表格横向滚动（el-table 原生滚动，操作列固定在右）；抽屉与弹窗改为满宽/94% 宽。

## 六、已知限制

- **承办律师只是文本字段**：输入框自由填写姓名，同时提交 `ownerName` 与（编辑时保留的）`ownerId`；改名字不会联动 `ownerId`，按承办人筛选（`ownerId`）时以原 `ownerId` 为准。新建时 `ownerId` 为空，由后端落当前用户。
- **标签是逗号分隔的文本**，无字典与自动补全，展示时按 `, ， 、 ;` 切分，最多显示 3 个；`tags` 原串在编辑弹窗里保留。
- **统计卡与筛选解耦**：筛选后卡片数字仍是全所口径，避免统计接口加参数（后端当前也不支持）。
- **关联案件不支持在本页新建**：点击数字只打开抽屉查看；建案件请到「案件台账」并选择该客户（本页不做跨模块跳转，避免携带 query 参数污染案件页筛选）。
- **客户全所可见**：后端列表未做数据权限隔离，页面也未提供「只看我的」，仅保留 `ownerId` 参数能力。
- 无导出、无批量操作、无软删除恢复入口。

## 七、自检

用项目自带 Node（`D:\律衡\node18\node.exe`，v18.20.4）在系统临时目录跑两个自检脚本（脚本放 TEMP，不写入项目目录）：

1. **SFC 结构自检**（`%TEMP%\dsh-client-sfc-check.js`）：
   - `vue-template-compiler.parseComponent` 拆出 template / script / style 三块；
   - `vue-template-compiler.compile` 编译模板，断言指令闭合、`v-for` 带 key、模板里的事件方法都存在于 `methods`、`prop=` 绑定的 data 字段存在；
   - `@babel/parser` 以 `sourceType: module` 解析 `<script>`；
   - `sass.renderSync` 编译两块 `<style lang="scss">`（一块 scoped，一块给 el-drawer 的全局小样式）；
   - 校验 `src/api/lvheng/client.js` 的 8 个导出齐全。
   - 结果：**11 项全部 PASS，0 失败**（scoped 样式编译出 9808 字符 CSS，drawer 样式 555 字符）。
2. **运行时逻辑自检**（`%TEMP%\dsh-client-logic-check.js`）：把 `<script>` 用 Babel 转成 CJS，mock 掉 6 个接口与组件 `this`（`$store` / `$message` / `$confirm`），真实执行 `data` / `computed` / `methods`，共 40 项断言：字典与徽标 class、统计卡取值 `[5,3,2,1]`、列表参数去空条件、关键词 trim、`rowToForm` 保留 `ownerId` 且 `status` 归一为字符串、提交体 17 个字段去首尾空格、详情 17 个字段（地址/备注占满整行）、新建走 POST、编辑走 PUT（带 id）、删除走 DELETE。
   - 结果：**40 项全部 PASS，0 失败**。

未运行 `npm run build` / `vue-cli-service build`、未重启前后端服务（按任务要求）；项目 `node_modules` 里没有 `eslint` / `eslint-plugin-vue`，故未跑 lint。
