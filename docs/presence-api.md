# 成员状态（/lv/presence）接口与规则

> 建立于 2026-11-19。后端：`com.ruoyi.lvheng.controller.LvPresenceController` + `service.LvPresenceService`。
> 数据表：`lv_presence`（每用户一行，`user_id` 唯一）。前端页面：`/lv/member/presence`（成员状态）。

## 一、七种状态

| state | 默认叫法 | 含义 |
|---|---|---|
| office | 在所 | 在所里，正在办公 |
| court | 开庭 | 在法院开庭/立案/阅卷 |
| field | 外勤 | 外出办事（客户处、工商、公证等） |
| trip | 出差 | 外地出差（整天/多天） |
| remote | 远程 | 在家或异地远程办公 |
| leave | 请假 | 已批准休假 |
| offline | 不在线 | 没有心跳，系统推断为离开 |

另有展示用的派生值 `away`（暂离）：**别人隐藏了状态时看到的占位值**，不落库。

## 二、状态是怎么定出来的（优先级从高到低）

1. **审批联动**（11/28 接入）：已批准的请假 → `leave`；已批准的出差 → `trip`。
2. **今日开庭日程**（待日程表接入）：开庭时间前后 2 小时 → `court`。
3. **人工状态**：本人在页面点选，默认有效期 12 小时，过期自动失效。
4. **心跳**：`POST /ping` 在 15 分钟内出现过 → `office`。
5. 否则 → `offline`。

## 三、隐私边界（重要）

- `lv_presence` **只存** `state / source / note(≤40字) / until / is_public / last_ping` 与审计字段。
- **绝不存**坐标、IP、设备指纹、日程标题、客户名、案件名。
- `is_public=0` 时：同事在 `GET /board` 里只看到 `state=away`、`stateLabel=暂离`、`note=null`；**本人与管理员**看到真值。
- 管理员只能看到聚合数量（`GET /summary` 的 count），聚合本身不指向具体人。
- 改状态、改叫法都写 `lv_audit_log`（action `presence.set` / `presence.clear` / `presence.labels`）。

## 四、接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/lv/presence/ping` | 心跳；没有记录则建一行（office/auto），有则只刷 `last_ping` |
| GET | `/lv/presence/me` | 本人状态 |
| PUT | `/lv/presence/me` | 设置人工状态 `{state, note, until, isPublic}`；`until` 缺省 = 12 小时后 |
| DELETE | `/lv/presence/me` | 清除人工状态，回到自动推断 |
| GET | `/lv/presence/board` | 全所看板：`userId/userName/deptName/state/stateLabel/source/noteView/until/isPublic/lastPing/self` |
| GET | `/lv/presence/summary` | 各状态数量（管理员/普通成员一致，只给数量） |
| GET | `/lv/presence/labels` | 当前叫法（存 `sys_config` 的 `lv.presence.labels`，JSON） |
| PUT | `/lv/presence/labels` | 仅管理员；改显示名不影响状态值 |

## 五、实测记录（2026-11-19 18:42）

- `lawyer01` ping → `state=office, label=在所, source=auto`。
- `lawyer02` 设 `{state:"court", note:"上午开庭"}` → `source=manual`，`until` 次日 06:42。
- `admin` 设 `{state:"field", isPublic:0}` → 本人看到「外勤」；`lawyer01` 看 board → 该行显示 `away/暂离`，备注为空。
- `summary` → `total=3`：office 1 / court 1 / field 1。
