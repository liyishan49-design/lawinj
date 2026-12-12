# 期限计算页 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-19。
> 负责人：fe-deadline。范围：仅前端页面 + 菜单 SQL 补丁 + 文档，未动后端、未跑 build、未重启 dev server。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/views/lvheng/case/Deadline.vue` | 674 | 期限计算页（`name: LvDeadline`），替换原占位实现 |
| `tools/sql/lv_menus_patch7.sql` | 79 | 菜单补丁（**未执行**，待人工运行；幂等） |
| `docs/pages-deadline.md` | 本文件 | 路由 / 规则 / 字段 / 边界说明 |
| `tools/check-vue.py` | 172 | SFC 自检脚本（模板闭合、`<script>` 语法、模板编译），本次交付附带 |
| `tools/check-deadline-logic.py` | 85 | 计算逻辑运行时验证（抽出 `<script>` 在 node 里跑真实 `calc()`），本次交付附带 |

未修改任何禁改文件：`public/lvheng/js/*`、`public/index.html`、`src/router/index.js`、`src/permission.js`、`vue.config.js`、`src/lvheng/theme.scss`、`src/api/lvheng/case.js` 全部保持原样（详见第六节的时间戳证据）。

## 二、路由 / 菜单

- 菜单补丁把 `menu_id = 3143`「期限计算」从已隐藏的 `3140`「系统外工具」组挪到 `3150`「案件研判」下（`order_num = 3`，排在「案例分析」「类案检索」之后）。
- 菜单字段：`path='deadline'`、`component='lvheng/case/Deadline'`、`perms='lv:deadline:calc'`、`menu_type='C'`、`visible='0'`、`status='0'`、`icon='date'`。
- 最终地址：**`/lv/case-study/deadline`**（父级 `3150` 的 path 为 `lv/case-study`）。
- 菜单由 `/getRouters` 动态下发，**执行 SQL 后需退出重登（或刷新页面）**才会出现新入口；`admin` 为超管，无需改 `sys_role_menu`；普通角色要用该页需手工往 `sys_role_menu` 插 `(role_id, 3143)`。
- 幂等实现：`DELETE FROM sys_menu WHERE menu_id = 3143;` 之后再 `INSERT`，重复执行不会主键冲突、也不会出现重复菜单；同时把 `3140` 继续置 `visible='1'`（隐藏）。

## 三、计算规则

### 3.1 期间类型（`TYPES` 常量）

| 类型 | 天数 | 是否可自定义 | 依据文案 |
| --- | --- | --- | --- |
| 上诉期（判决） | 15 | 否 | 判决书送达之日起十五日内 |
| 上诉期（裁定） | 10 | 否 | 裁定书送达之日起十日内 |
| 答辩期 | 15 | 否 | 收到起诉状副本之日起十五日内 |
| 管辖权异议 | 15 | 否 | 提交答辩状期间提出 |
| 举证期限 | 15（默认） | **是** | 法院指定或当事人协商，默认十五日 |
| 申请执行 2 年 | 730 | 否 | 按自然日折算 730 日（2 年） |
| 自定义天数 | 15（默认） | **是** | 按约定或法院指定 |

> 「举证期限」「自定义天数」选中后出现 `el-input-number`（1–3650 天），其余类型天数固定。

### 3.2 起算与到期

1. **起算日** `form.start`：`el-date-picker type="date" value-format="yyyy-MM-dd"`，默认今天。
2. **次日起算** `form.nextDay`：默认勾选。`effective = 起算日 + 1 日`；不勾选时 `effective = 起算日`。
3. **原到期日**：`rawDue = effective + (N - 1) 日`，N 为期间天数；即期间共 N 个自然日，首尾都计入。
4. **自然日**：不区分工作日，不跳过任何节假日（除下面的周末顺延）。
5. **剩余天数**：`due - 今天`（整天差）。负数 = 已过期；0 = 今天到期；其余为剩余天数。

### 3.3 周末顺延（民诉法第 82 条口径）

```
始 rawDue；while (rawDue 是周六或周日) rawDue += 1 日；
shifted = 顺延后天数 > 0
```

- 只按**周六 / 周日**顺延，顺延到之后的第一个周一（连续周末最多顺延 2 天）。
- 顺延发生时结果区显式提示「**已从 X 顺延至 Y**」（含原到期日是周几、顺延了几天），计算过程第 4 步显示「已顺延」。
- 未顺延时第 4 步显示「无需顺延」。

### 3.4 计算示例

| 起算日 | 期间 | 次日起算 | 计入区间 | 原到期日 | 到期日 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-11-19（周四） | 15 日 | 是 | 11-20 ~ 12-04 | 2026-12-04（周五） | 2026-12-04 | 无需顺延 |
| 2026-11-20（周五） | 15 日 | 是 | 11-21 ~ 12-05 | 2026-12-05（周六） | 2026-12-07（周一） | 顺延 2 天 |
| 2026-11-20（周五） | 15 日 | 否 | 11-20 ~ 12-04 | 2026-12-04（周五） | 2026-12-04 | 当日起算 |

### 3.5 提示文案（页面固定展示）

> **法定节假日（春节、国庆等）请以法院公告为准，本工具只按周末顺延**

页面另有一行说明：「期间开始的当日不计入，自次日起算；最后一日为周六、周日的，顺延至之后的第一个工作日（民诉法第 82 条口径）。」

## 四、结果区与交互

- **大字到期日**：`lv-result-hero` 显示 `到期日 + 周几 + 剩余天数`；配色按剩余天数分级：
  - `< 0` 已过期 → 红（`--lv-high` / `--lv-high-bg`）
  - `0 ~ 7` 天 → 橙（`--lv-mid` / `--lv-mid-bg`）
  - `> 7` 天 → 常规墨色
- **计算过程**（4 步）：起算日 → 加上 N 日（含计入区间）→ 原到期日 → 顺延后到期日。
- **明细表**：剩余天数、期间总计（共 N 天，自然日）、计算依据。
- **快捷按钮**：`今天 / 明天 / 一周后` 直接改起算日（`setStart(0|1|7)`）并立即重算。
- **复制结果**：`navigator.clipboard.writeText` 复制「期限 + 到期日(周几) + 剩余 + 顺延说明 + 规则说明」，`catch` 到失败时提示「复制失败，请手动选择文本」；浏览器不支持 Clipboard API 时给提示不报错。

## 五、写入案件台账

- **案件下拉**：进入页面调 `listCase({ pageNum: 1, pageSize: 100 })`（`GET /lv/case/list`），取 `res.rows`，显示 `name`、`value` 用 `id`；加载失败提示「案件列表加载失败，可稍后刷新重试」。
- **期限名称**：默认取类型名（如「上诉期（判决）」），可在「期限名称」输入框改写（≤40 字），写入时优先用改写后的值。
- **提交**：走 `src/api/lvheng/case.js` 已有的 `addDeadline(caseId, data)`，即 **`POST /lv/case/{id}/deadline`**（不是 `POST /lv/deadline`；后者在该项目里是 `PUT /lv/deadline` 修改单条期限）。
- **body 字段**（对齐 `LvDeadline` 实体）：
  ```json
  { "label": "上诉期（判决）", "date": "2026-12-04 00:00:00",
    "deadlineType": "appealJudge", "done": 0, "reminderDays": 3 }
  ```
  `date` 特意带 `00:00:00`：后端 `spring.jackson.date-format: yyyy-MM-dd HH:mm:ss`，纯 `yyyy-MM-dd` 反序列化会 400（已用 Jackson 2.21.7 实测确认），存库为当日零点，台账页 `slice(0,10)` 展示不受影响。
- 成功后 `this.$message.success('已写入台账')` 并清空所选案件；失败提示「写入失败，请检查案件是否存在」。
- 未算出结果或未选案件时按钮禁用，避免误写。

## 六、自检

脚本 `tools/check-vue.py`（用项目自带 Python 3.12.7 + node18）：

```
D:\律衡\runtime\python\python.exe tools\check-vue.py
```

结果：

```
=== D:\律衡\ruoyi-ui\src\views\lvheng\case\Deadline.vue ===
  utf8-no-bom : PASS
  blocks      : PASS (template/script/style balanced=True)
  script js   : PASS -> JS_PARSE_OK      # 剔除 import/export 行后 new Function() 可解析
  template    : PASS -> TEMPLATE_OK      # vue-template-compiler 编译无错误
  RESULT      : OK
```

计算逻辑另做了运行时验证（`tools/check-deadline-logic.py` 抽出 `<script>` 注入 node，调用真实的 `calc()`）：

```
appealJudge  2026-11-19 next=True  -> raw=2026-12-04 due=2026-12-04 shift=0 left=15 is-normal OK
appealJudge  2026-11-20 next=True  -> raw=2026-12-05 due=2026-12-07 shift=2 left=18 is-normal OK
appealJudge  2026-11-20 next=False -> raw=2026-12-04 due=2026-12-04 shift=0 left=15 is-normal OK
appealOrder  2026-11-19 next=True  -> raw=2026-11-29 due=2026-11-30 shift=1 left=11 is-normal
answer       2026-11-13 next=True  -> raw=2026-11-28 due=2026-11-30 shift=2 left=11 is-normal
evidence     2026-11-19 next=True days=7 -> raw=2026-11-26 due=2026-11-26 shift=0 left=7 is-soon
enforce      2026-11-19 next=False -> raw=2028-11-17 due=2028-11-17 shift=0 left=729 is-normal
custom       2026-11-01 next=True days=40 -> raw=2026-12-11 due=2026-12-11 shift=0 left=22 is-normal
RESULT: OK
```

`git status`/时间戳证据（禁改文件全部停留在 2026-11-18 及更早，本次会话未触碰）：
```
2026-11-18 21:02:45  ruoyi-ui/public/index.html
2026-11-18 20:58:37  ruoyi-ui/src/router/index.js
2026-11-18 20:31:40  ruoyi-ui/src/permission.js
2026-11-18 20:02:05  ruoyi-ui/vue.config.js
2026-11-18 20:29/21:02  ruoyi-ui/public/lvheng/js/*.js
```

> 注：`public/lvheng/js/review.js` 时间戳为 2026-11-19 18:08，属同一工作区其他并行任务（合同页）的改动，不是本页交付内容。

## 七、已知边界

1. **法定节假日不处理**：只按周六 / 周日顺延。春节、国庆等法定节假日及调休上班日**不做识别**，结果可能与法院实际口径差 1–7 天；页面已固定提示「法定节假日请以法院公告为准」。
   - 例：2024-09-20（周五）+ 15 日 → 原到期 2024-10-05（周六）→ 本工具顺延到 2024-10-07（周一），但 2024 国庆假期为 10-01~10-07，法院口径通常顺延到 10-08。
2. **申请执行 2 年按 730 日近似**：不处理闰年（实际 2 年可能为 730/731 天），也不处理「从法律文书规定履行期间的最后一日起算」等特殊起算点，需用户自行核对起算日。
3. **期间以「日」为单位**：未实现按月 / 按年计算（如再审 6 个月），需要时用「自定义天数」折算。
4. **起算日默认今天**：送达日通常早于今天，用户需手动改成实际送达日；页面不会猜测。
5. **顺延只顺延到周一**：若法院因节假日另行公告，需人工改期限。
6. **写入台账是单条新增**：不做去重/覆盖，重复点击会写入多条同名期限；写完下拉自动清空，但按钮仍可再点。
7. **案件下拉只取前 100 条**（`pageSize: 100`，按后端默认排序）：案件超过 100 件时更早的案件搜不到，需要时可改大 pageSize 或换远程搜索。
8. **期限存库时间为 00:00:00**（当日零点），台账页与看板按日期比较，不受影响。

## 八、留给人工的待办

1. 执行菜单补丁（需真实数据库密码，本页不代为执行）：
   ```
   mysql.exe -ulvheng -p<密码> lvheng < tools/sql/lv_menus_patch7.sql
   ```
   执行后核对自检 SELECT：`3143` 应为 `parent_id=3150 / path=deadline / component=lvheng/case/Deadline / visible=0 / order_num=3 / perms=lv:deadline:calc`。
2. 重新构建前端（`npm run build`）或等 dev server（8081）热更新后，刷新页面并**重新登录**，从侧栏「案件研判 → 期限计算」进入验证。
3. 若 `deadline` 路由未出现：确认登录用户能看到 `3150` 目录、且 `/getRouters` 返回中包含 3143。
