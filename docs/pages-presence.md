# 成员状态页 · 交付记录

> 分支：本地工作区（未 git commit）。日期：2026-11-19。
> 负责人：fe-presence。范围：仅前端页面 + 菜单 SQL 补丁 + 文档，未动后端、未跑 build、未重启 dev server。

## 一、文件清单

| 文件 | 行数 | 说明 |
| --- | --- | --- |
| `ruoyi-ui/src/api/lvheng/presence.js` | 117 | 8 个接口封装，前缀 `/lv/presence`，`import request from '@/utils/request'` |
| `ruoyi-ui/src/views/lvheng/member/Presence.vue` | 800 | 成员状态页（`name: LvPresence`），Vue2 Options API + Element UI，`<style lang="scss" scoped>` |
| `tools/sql/lv_menus_patch8.sql` | 99 | 菜单补丁（**已执行**，幂等，可重复运行） |
| `docs/pages-presence.md` | 本文件 | 路由 / 接口 / 状态语义 / 颜色 / 隐私说明 |

未修改任何禁改文件：`public/lvheng/js/*`、`public/index.html`、`src/router/index.js`、`src/permission.js`、`vue.config.js`、`src/layout/*`、`src/assets/styles/*`、`src/lvheng/theme.scss` 全部保持原样。

## 二、路由 / 菜单

- 新增一级目录 `menu_id = 3200`「成员」（`menu_type='M'`、`path='lv/member'`、`order_num=4`、`icon='peoples'`）。
- 其下新增页面 `menu_id = 3210`「成员状态」（`path='presence'`、`component='lvheng/member/Presence'`、`perms='lv:presence:list'`、`menu_type='C'`、`visible='0'`、`status='0'`、`icon='people'`）。
- 最终地址：**`/lv/member/presence`**（父级 3200 的 path 为 `lv/member`）。
- 角色授权 8 行：`2100 firmAdmin`、`2101 lawyer`、`2102 assistant`、`2103 viewer` 各授 `3200 + 3210`；`admin` 为超管（userId=1），`/getRouters` 返回全部菜单，无需授权。
- **`order_num = 4` 与现有「法条」（3120，order 4）并列**：RuoYi 同级同序号按 `menu_id` 升序，所以侧栏顺序是「法条」→「成员」→「文书撰写」（order 5）。若要求序号唯一，需另调 `order_num`。
- 菜单由 `/getRouters` 动态下发，**执行 SQL 后需退出重登（或刷新页面）**才看到新入口。
- 幂等实现：先 `DELETE FROM sys_role_menu WHERE menu_id IN (3200,3210)`（子表），再 `DELETE FROM sys_menu WHERE menu_id IN (3200,3210)`，最后重新 `INSERT`；`sys_role_menu` 为 `(role_id, menu_id)` 联合主键，重复执行不会冲突。

执行结果（实测）：

```
menu_id  menu_name  parent_id  order_num  path       component                menu_type  perms
3200     成员       0          4          lv/member  NULL                     M
3210     成员状态   3200       1          presence   lvheng/member/Presence   C          lv:presence:list

SELECT COUNT(*) FROM sys_role_menu WHERE menu_id IN (3200,3210);  ->  8
```

补丁已在本机 `lvheng` 库执行两次（验证幂等），第二次退出码 0，菜单仍 2 行、授权仍 8 行、无重复。

## 三、页面结构

1. **页头** `lv-page-head`（全局类，本页只在 scoped 内调字号/对齐，不重定义）：标题「成员状态 TEAM PRESENCE」+ 一句话说明。
2. **我的状态卡**：大标签（色点 + 叫法，浅底同色描边）、来源（自动 / 手动 / 审批联动 / 隐藏）、最后心跳、有效期至、备注；右侧操作区 = 备注输入（≤40 字，`show-word-limit`）+ 「设为状态」下拉（6 项）+「清除人工状态」。
3. **状态概览**：7 张小卡（`summary.items` 的 `label` + `count`），点击按该状态筛选列表，再点一次取消筛选；面板右上角提示「每 60 秒自动刷新」。
4. **成员列表** `el-table`：成员（姓名 + 部门小字）/ 状态彩色标签 / 来源 / 备注（`noteView`，空则 `—`）/ 最后心跳 / 操作。`empty-text="还没有成员状态"`；筛选后为空显示同一文案。
5. **叫法设置弹窗**（仅 `admin` / `firmAdmin` 可见入口）：7 个输入框（office/court/field/trip/remote/leave/offline），每个 ≤8 字、非空校验，保存后 toast 并刷新。

## 四、接口

后端前缀 `/lv/presence`，`LvPresenceController` 提供，响应均为 RuoYi `{code, msg, data}`；前端 `request.js` 已解包 axios，视图中统一用 `res.data`。

| 方法 | 路径 | 入参 | 返回 `data` | 页面用途 |
| --- | --- | --- | --- | --- |
| POST | `/lv/presence/ping` | — | `{ userId, state, label, source, note, until, isPublic, lastPing, labels }` | 进入页面时 + 每 60 秒 |
| GET | `/lv/presence/me` | — | 同上（先 ping 再取视图） | 我的状态卡 |
| PUT | `/lv/presence/me` | `{ state, note, until, isPublic }` | 同上 | 设为状态 |
| DELETE | `/lv/presence/me` | — | 同上 | 清除人工状态 |
| GET | `/lv/presence/board` | — | `[{ userId, userName, deptId, deptName, state, stateLabel, source, note, noteView, until, isPublic, lastPing, self }]` | 成员列表 |
| GET | `/lv/presence/summary` | — | `{ total, items: [{ state, label, count }] }` | 状态概览 |
| GET | `/lv/presence/labels` | — | `{ office, court, field, trip, remote, leave, offline, away }` | 叫法设置弹窗 |
| PUT | `/lv/presence/labels` | 7 个叫法（不含 away） | 合并后的全量叫法 | 保存叫法 |

注意 `/me` 返回的是 **`label`**（不是 `stateLabel`），且带全量 `labels`；`board` 每行才是 `stateLabel`。

`PUT /me` 细节：`state` 必须属于 `office|court|field|trip|remote|leave|offline`（`away` 不合法）；`note` ≤40 字，**传空字符串 `''` 才会清空备注**（Mapper 用 `<if test="note != null">`，传 `null` 会保留旧备注）；`until` 为 `yyyy-MM-dd HH:mm:ss`，传空后端补 12 小时；`isPublic` 为 `0/1`。

## 五、状态语义与颜色

| state | 默认叫法 | 含义 | 色值 | 可否人工设置 |
| --- | --- | --- | --- | --- |
| `office` | 在所 | 在办公室 | `#2f7a4d` 深绿 | 是 |
| `court` | 开庭 | 在法院开庭 | `#2f5d8a` 藏蓝 | 是 |
| `field` | 外勤 | 外出调查 / 取证 | `#a86a1f` 赭黄 | 是 |
| `trip` | 出差 | 异地出差 | `#6b4fa0` 紫 | 是 |
| `remote` | 远程 | 远程办公 | `#2f7f7a` 青 | 是 |
| `leave` | 请假 | 休假 | `#6b7480` 灰蓝 | 是 |
| `offline` | 不在线 | 心跳超时（自动） | `#98a0aa` 浅灰 | 仅接口允许，页面不提供 |
| `away` | 暂离 | 他人视角的「已隐藏」 | `#98a0aa` 浅灰 | 否（后端 `validState` 排除） |

- 标签与色点统一用「同色系浅底 + 同色字 + 同色描边」（`rgba(color, 0.09 / 0.28)`），色点 8px 圆点；不用 Element 预设色，只用上表色板与 `--lv-*` 变量。
- `source`：`auto` 心跳/日程自动推断、`manual` 人工设置；看板层对他人隐藏的行会返回字符串 `"hidden"`，页面显示为「隐藏」。
- 心跳间隔 60 秒（`created` 先 ping 一次，`beforeDestroy` 里 `clearInterval`）；心跳失败不打断页面，只有首次加载失败才弹 `this.$message.error(e.message || '加载失败')`，避免 60 秒一次刷屏。

## 六、隐私：隐藏状态显示「暂离」

- `is_public = 0` 时，**他人**在 `/board` 看到的是 `state='away'`、`stateLabel='暂离'`、`noteView=null`、`source='hidden'`，即只知道「暂离」，看不到真实状态（开庭 / 请假等）与备注。
- **本人**在 `/me`、以及**超管**在看板中看到真值。脱敏在后端完成，前端只负责按 `stateLabel` / `noteView` 渲染，不做二次判断。
- 后端只存状态、备注、有效期、心跳时间，不存坐标、IP、设备信息（`lv_presence` 表字段：`id, user_id, state, source, note, until, is_public, last_ping, create_by, create_time, update_by, update_time`）。
- 页面不提供「公开开关」的输入控件：设置状态时沿用接口返回的现有 `isPublic`（缺省 1），避免误把隐私改成公开。

## 七、已知限制

1. **改叫法实际只有超管能成功**：后端 `PUT /labels` 的鉴权是 `isAdmin()`（仅 userId=1），`firmAdmin` 调用会返回 error「只有所主任可以改状态叫法」。按需求前端对 `admin` / `firmAdmin` 都显示入口，`firmAdmin` 点保存会看到后端错误提示。
2. **没有「管理员清除他人状态」接口**：`DELETE /me` 只能清本人。列表「操作」列按需求仅本人或管理员可见，管理员点他人行的「清除」按钮为禁用态，`title` 提示「后端只开放清除本人状态的接口」，点击给 warning 提示。
3. 若某人从未心跳过，`lastPing` 为空，最后心跳列显示 `—`。

## 八、自检记录

| 检查 | 方法 | 结果 |
| --- | --- | --- |
| 编码 | node 读字节 | 3 个文件均 UTF-8 无 BOM、纯 LF（`presence.js` 3114 B / 117 行，`Presence.vue` 21608 B / 800 行，`patch8.sql` 5155 B / 99 行） |
| 模板编译 | `vue-template-compiler@2.x` `compile()` + `compileToFunctions()` | errors 0、tips 0、warnings 0，`render` 为 function，`staticRenderFns` 2 个 |
| 脚本语法 | `vm.Script` 加载 `<script>`（剥 import） | OK |
| 方法逻辑 | 在 sandbox 里取 `data()/computed/methods` 实际调用 | `isAdmin`：admin ✓ / firmAdmin ✓ / lawyer ✗；`stateOptions` 6 项颜色与色板一致；`filteredRows` 3→1（筛选 away）；`labelOf('court')='开庭'`；`rgba('#2f7a4d',0.09)='rgba(47, 122, 77, 0.09)'`；`relativeTime` 刚刚 / 5 分钟前 / 3 小时前 / 空值与非法值 `—` |
| SQL | 对 `lvheng` 库执行两次 | 菜单 2 行、授权 8 行、无重复，第二次退出码 0 |
