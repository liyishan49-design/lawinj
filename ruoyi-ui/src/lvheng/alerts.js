import Vue from 'vue'
import { getToken } from '@/utils/auth'

/**
 * 律衡 · 全局提醒（侧栏徽标统一入口）
 *
 * 三件事：
 *   1. rejected    —— 别人拒绝了我的审批委托（委托人要立刻看到）
 *   2. pendingOut  —— 我委托出去、对方还没接受
 *   3. approvalTodo—— 待我审批的单子（含代理审批进来的）
 *
 * 这里不用 @/utils/request（它要走 RuoYi 的拦截器、未登录会跳登录页），
 * 直接用 fetch 带 Bearer，失败就静默——提醒挂了不能影响主流程。
 */
const BASE = (process.env.VUE_APP_BASE_API || '')
const API = BASE + '/lv/approval/delegate'
const APPROVAL_API = BASE + '/lv/approval'

const state = Vue.observable({
  rejected: 0,
  pendingOut: 0,
  approvalTodo: 0,
  loaded: false
})

let timer = null

function call (url, method) {
  const token = getToken()
  if (!token) return Promise.resolve(null)
  return fetch(url, {
    method: method || 'GET',
    headers: { 'Authorization': 'Bearer ' + token }
  })
    .then(r => r.json())
    // 有的接口是 AjaxResult（payload 在 data 里），有的是 TableDataInfo（rows/total 在顶层）
    .then(res => {
      if (!res || res.code !== 200) return null
      return res.data !== undefined ? res.data : res
    })
    .catch(() => null)
}

function loadDelegateAlerts () {
  return call(API + '/alerts').then(d => {
    if (d && typeof d === 'object') {
      state.rejected = d.rejected || 0
      state.pendingOut = d.pendingOut || 0
    }
    return d
  })
}

function loadApprovalTodo () {
  // box=1 是「待我审批」；只看 total，不拉明细，省流量
  return call(APPROVAL_API + '/list?box=1&pageNum=1&pageSize=1').then(d => {
    if (d && typeof d.total === 'number') {
      state.approvalTodo = d.total
    } else if (d && typeof d.rows !== 'undefined' && d.total === undefined) {
      state.approvalTodo = 0
    }
    return d
  })
}

export function refreshAlerts () {
  return Promise.all([loadDelegateAlerts(), loadApprovalTodo()]).then(() => {
    state.loaded = true
    return state
  })
}

export function readAlerts () {
  state.rejected = 0
  return call(API + '/read', 'POST').then(() => refreshAlerts())
}

/** 登录后调用一次：先拉一遍，再每 90 秒拉一遍 */
export function startAlertsPolling () {
  refreshAlerts()
  if (timer) clearInterval(timer)
  timer = setInterval(refreshAlerts, 90000)
}

export function stopAlertsPolling () {
  if (timer) clearInterval(timer)
  timer = null
  state.rejected = 0
  state.pendingOut = 0
  state.approvalTodo = 0
  state.loaded = false
}

/** 侧栏某个菜单该显示什么徽标：返回 { count, tone } 或 null */
export function badgeOf (title, path) {
  const t = (title || '') + ' ' + (path || '')
  if (t.indexOf('代理审批') >= 0 || t.indexOf('delegate') >= 0) {
    if (state.rejected > 0) return { count: state.rejected, tone: 'danger', hint: '有 ' + state.rejected + ' 条委托被拒绝' }
    if (state.pendingOut > 0) return { count: state.pendingOut, tone: 'warn', hint: '有 ' + state.pendingOut + ' 条委托等对方接受' }
    return null
  }
  if (t.indexOf('我的审批') >= 0 || t.indexOf('approval/my') >= 0) {
    if (state.approvalTodo > 0) return { count: state.approvalTodo, tone: 'danger', hint: '有 ' + state.approvalTodo + ' 条待我审批' }
    return null
  }
  if (t.indexOf('审批中心') >= 0) {
    if (state.approvalTodo > 0) return { count: state.approvalTodo, tone: 'danger', hint: '有 ' + state.approvalTodo + ' 条待我审批' }
    return null
  }
  return null
}

export const LvAlerts = state

// 调试用：控制台可看 window.__lvAlerts
if (typeof window !== 'undefined') {
  window.__lvAlerts = state
}
