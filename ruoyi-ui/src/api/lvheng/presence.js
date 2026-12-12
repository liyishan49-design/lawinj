import request from '@/utils/request'

/**
 * 律衡 · 成员在岗状态接口
 * 后端前缀 /lv/presence，由 LvPresenceController 提供。
 *
 * 表 lv_presence（DESC 实测）：id, user_id, state, source, note, until,
 *   is_public, last_ping, create_by, create_time, update_by, update_time
 * 只存状态/说明/心跳，不存坐标、IP、设备信息。
 *
 * 状态取值：office 在所 / court 开庭 / field 外勤 / trip 出差 /
 *           remote 远程 / leave 请假 / offline 不在线；away 暂离仅用于他人视角。
 * source：auto 心跳推断 / manual 人工设置（看板层还可能返回 hidden）。
 *
 * 请求层已解包 axios，以下函数 resolve 的都是 RuoYi 风格 { code, msg, data }。
 */

/**
 * 心跳：上报「我还在线」，同时返回本人状态
 * POST /lv/presence/ping
 * -> { data: { userId, state, label, source, note, until, isPublic, lastPing, labels } }
 */
export function pingPresence() {
  return request({
    url: '/lv/presence/ping',
    method: 'post'
  })
}

/**
 * 我的真实状态（带上一次心跳，等价于 ping 后取视图）
 * GET /lv/presence/me
 */
export function getMyPresence() {
  return request({
    url: '/lv/presence/me',
    method: 'get'
  })
}

/**
 * 设置人工状态
 * PUT /lv/presence/me
 * body: { state, note, until, isPublic }
 *   state    必填，office|court|field|trip|remote|leave|offline
 *   note     一句话说明，≤40 字，可空字符串（空字符串会清空备注）
 *   until    'yyyy-MM-dd HH:mm:ss'，为空后端默认 12 小时
 *   isPublic 1 同事可见真实状态 / 0 同事只看到「暂离」
 */
export function setMyPresence(data) {
  return request({
    url: '/lv/presence/me',
    method: 'put',
    data: data
  })
}

/**
 * 清除人工状态，回到心跳 + 日程自动推断
 * DELETE /lv/presence/me
 */
export function clearMyPresence() {
  return request({
    url: '/lv/presence/me',
    method: 'delete'
  })
}

/**
 * 成员看板（已脱敏）
 * GET /lv/presence/board
 * -> { data: [{ userId, userName, deptId, deptName, state, stateLabel,
 *               source, note, noteView, until, isPublic, lastPing, self }] }
 */
export function getPresenceBoard() {
  return request({
    url: '/lv/presence/board',
    method: 'get'
  })
}

/**
 * 状态聚合数量
 * GET /lv/presence/summary
 * -> { data: { total, items: [{ state, label, count }] } }
 */
export function getPresenceSummary() {
  return request({
    url: '/lv/presence/summary',
    method: 'get'
  })
}

/**
 * 状态显示叫法
 * GET /lv/presence/labels
 * -> { data: { office, court, field, trip, remote, leave, offline, away } }
 */
export function getPresenceLabels() {
  return request({
    url: '/lv/presence/labels',
    method: 'get'
  })
}

/**
 * 改状态显示叫法（仅所主任 / 超管可改，单个叫法 ≤8 字）
 * PUT /lv/presence/labels
 * body: { office, court, field, trip, remote, leave, offline }
 */
export function setPresenceLabels(data) {
  return request({
    url: '/lv/presence/labels',
    method: 'put',
    data: data
  })
}
