/**
 * 审批中心 · 状态 / 动作常量与纯函数工具
 *
 * 只放常量与无副作用的小工具，不依赖 Element、不依赖 Vue 实例，
 * 供 My / Biz / Hr / Fin / Config / Settings 与三个共用组件复用。
 *
 * 后端真实返回（LvApprovalService.detail / typeGroups）与接口文档略有差异，
 * 这里统一做兼容解析，页面只认本文件导出的函数：
 *   - /lv/approval/types  -> data = { total, groups: [{ groupCode, groupName, count, types: [...] }] }
 *     每个 type：code,name,groupCode,formSchema(JSON 字符串),flowSchema(JSON 字符串),
 *                enabled,builtin,remark；**没有 icon 字段**（本地按 code/分组映射图标）
 *   - /lv/approval/{id}   -> data = { approval:{...nodes,ccUsers}, canAct, formSchema, flowSchema, groupName }
 */

/** 单据状态：走主题令牌。running 用中危橙，approved 只用通过翠绿，rejected 高危红，canceled 灰，draft 信息蓝 */
export const APPROVAL_STATUS = {
  draft: { label: '草稿', color: 'var(--lv-blue)' },
  running: { label: '审批中', color: 'var(--lv-mid)' },
  approved: { label: '已通过', color: 'var(--lv-pass)' },
  rejected: { label: '已驳回', color: 'var(--lv-high)' },
  canceled: { label: '已撤回', color: 'var(--lv-ink-3)' }
}

/** 节点动作：pending 待处理 / approved 已通过 / rejected 已驳回 / transferred 已转审 / skipped 跳过 */
export const NODE_ACTION = {
  pending: { label: '待处理', color: 'var(--lv-mid)' },
  approved: { label: '已通过', color: 'var(--lv-pass)' },
  rejected: { label: '已驳回', color: 'var(--lv-high)' },
  transferred: { label: '已转审', color: 'var(--lv-blue)' },
  skipped: { label: '已跳过', color: 'var(--lv-ink-4)' }
}

/** 状态下拉选项（页面筛选器共用） */
export const STATUS_OPTIONS = [
  { value: 'running', label: APPROVAL_STATUS.running.label },
  { value: 'approved', label: APPROVAL_STATUS.approved.label },
  { value: 'rejected', label: APPROVAL_STATUS.rejected.label },
  { value: 'canceled', label: APPROVAL_STATUS.canceled.label }
]

/** 列表 box 取值（后端 /lv/approval/list 的参数） */
export const BOX_OPTIONS = [
  { value: 'todo', label: '待我审批' },
  { value: 'mine', label: '我发起的' },
  { value: 'cc', label: '抄送我的' },
  { value: 'done', label: '我处理过的' }
]

/** 审批分组叫法（后端 group_code：biz / hr / fin） */
export const GROUP_NAMES = {
  biz: '业务审批',
  hr: '行政人事',
  fin: '财务审批'
}

/** 分组默认图标 */
const GROUP_ICONS = {
  biz: 'el-icon-suitcase',
  hr: 'el-icon-user',
  fin: 'el-icon-coin'
}

/** 内置类型按 code 映射图标（后端类型表没有 icon 列，只能在本地映射） */
const TYPE_ICONS = {
  case_intake: 'el-icon-folder-add',
  conflict_check: 'el-icon-warning-outline',
  seal_use: 'el-icon-postcard',
  letter_issue: 'el-icon-message',
  contract_sign: 'el-icon-document-checked',
  case_close: 'el-icon-folder-checked',
  case_overdue: 'el-icon-alarm-clock',
  leave: 'el-icon-date',
  outing: 'el-icon-position',
  trip: 'el-icon-location-outline',
  overtime: 'el-icon-time',
  hr_change: 'el-icon-refresh',
  seal_borrow: 'el-icon-postcard',
  expense: 'el-icon-wallet',
  purchase: 'el-icon-shopping-cart-full',
  invoice: 'el-icon-tickets',
  receipt: 'el-icon-money',
  payment: 'el-icon-bank-card'
}

/** 表单字段类型（后端 formSchema 实际出现过的：text/textarea/select/date/number/amount/user/case/dept） */
export const FIELD_TYPES = {
  text: '单行文本',
  textarea: '多行文本',
  select: '下拉选择',
  date: '日期',
  number: '数字',
  amount: '金额（元）',
  user: '人员',
  case: '案件',
  dept: '部门'
}

export function statusMeta (status) {
  return APPROVAL_STATUS[status] || { label: status || '未知', color: 'var(--lv-ink-3)' }
}

export function actionMeta (action) {
  return NODE_ACTION[action] || { label: action || '未知', color: 'var(--lv-ink-3)' }
}

export function iconOf (type) {
  if (!type) {
    return 'el-icon-document'
  }
  return TYPE_ICONS[type.code] || GROUP_ICONS[type.groupCode] || 'el-icon-document'
}

function pad2 (n) {
  return n < 10 ? '0' + n : '' + n
}

/** #rrggbb -> rgba(r, g, b, a)；令牌色与非法色值走 color-mix，不写死灰 */
export function hexToRgba (hex, alpha) {
  const raw = String(hex || '').replace('#', '')
  if (raw.indexOf('var(') === 0 || raw.length !== 6) {
    const pct = Math.round(Number(alpha) * 100)
    return 'color-mix(in srgb, ' + (hex || 'var(--lv-ink-3)') + ' ' + pct + '%, transparent)'
  }
  const r = parseInt(raw.slice(0, 2), 16)
  const g = parseInt(raw.slice(2, 4), 16)
  const b = parseInt(raw.slice(4, 6), 16)
  return 'rgba(' + r + ', ' + g + ', ' + b + ', ' + alpha + ')'
}

/** 浅底描边标签样式。色值是 var(--lv-*) 时用 color-mix，深浅色都跟着令牌走 */
export function tagStyle (color) {
  const c = color || 'var(--lv-ink-3)'
  if (String(c).indexOf('var(') === 0) {
    return {
      color: c,
      background: 'color-mix(in srgb, ' + c + ' 12%, transparent)',
      borderColor: 'color-mix(in srgb, ' + c + ' 32%, transparent)'
    }
  }
  return {
    color: c,
    background: hexToRgba(c, 0.08),
    borderColor: hexToRgba(c, 0.28)
  }
}

/**
 * 宽松 JSON 解析：后端部分字段是 JSON 字符串（formSchema / flowSchema / formData），
 * 个别接口（如 types/{code}）可能已经解析成对象，两种都要能吃。
 */
export function parseJson (raw, fallback) {
  if (raw === null || raw === undefined || raw === '') {
    return fallback
  }
  if (typeof raw === 'object') {
    return raw
  }
  try {
    const parsed = JSON.parse(String(raw))
    return parsed === null || parsed === undefined ? fallback : parsed
  } catch (e) {
    return fallback
  }
}

/** 类型定义里的表单字段数组 */
export function formFields (type) {
  const schema = parseJson(type && type.formSchema, [])
  return Array.isArray(schema) ? schema : []
}

/** 类型定义里的流程节点数组 */
export function flowNodes (type) {
  const flow = parseJson(type && type.flowSchema, null)
  if (flow && Array.isArray(flow.nodes)) {
    return flow.nodes
  }
  return []
}

/** 审批级数（流程节点数） */
export function nodeCount (type) {
  return flowNodes(type).length
}

/**
 * /lv/approval/types 的 data 摊平成类型数组。
 * 兼容真实结构 { total, groups:[{groupCode,groupName,count,types}] }
 * 与文档结构 { types:[...], groups:[{code,name}] }。
 */
export function flattenTypes (payload) {
  if (!payload) {
    return []
  }
  if (Array.isArray(payload.types)) {
    return payload.types
  }
  if (!Array.isArray(payload.groups)) {
    return []
  }
  const out = []
  payload.groups.forEach(function (group) {
    const list = Array.isArray(group.types) ? group.types : []
    list.forEach(function (type) {
      out.push(Object.assign({ groupName: group.groupName || group.name }, type))
    })
  })
  return out
}

/** 按分组过滤类型；groupCode 为空则返回全部 */
export function typesOfGroup (payload, groupCode) {
  const all = flattenTypes(payload)
  if (!groupCode) {
    return all
  }
  return all.filter(function (type) {
    return (type.groupCode || 'biz') === groupCode
  })
}

/** yyyy-MM-dd HH:mm；空值给「—」 */
export function formatTime (value) {
  if (!value) {
    return '—'
  }
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value.slice(0, 10)) && value.length <= 10) {
    return value.slice(0, 10)
  }
  let date
  if (value instanceof Date) {
    date = value
  } else {
    date = new Date(String(value).replace(/-/g, '/').replace('T', ' ').replace(/\.\d+$/, ''))
  }
  if (isNaN(date.getTime())) {
    return String(value).slice(0, 16)
  }
  const y = date.getFullYear()
  const m = pad2(date.getMonth() + 1)
  const d = pad2(date.getDate())
  const hh = pad2(date.getHours())
  const mm = pad2(date.getMinutes())
  if (hh === '00' && mm === '00') {
    return y + '-' + m + '-' + d
  }
  return y + '-' + m + '-' + d + ' ' + hh + ':' + mm
}

/** 金额千分位，保留最多两位小数 */
export function formatAmount (value) {
  const n = Number(value)
  if (isNaN(n)) {
    return String(value)
  }
  const fixed = Math.round(n * 100) / 100
  const parts = String(fixed).split('.')
  parts[0] = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return parts.join('.')
}

/** 表单字段值 -> 展示文本 */
export function fieldText (field, value) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  if (Array.isArray(value)) {
    return value.length ? value.join('、') : '—'
  }
  if (typeof value === 'boolean') {
    return value ? '是' : '否'
  }
  const type = field && field.type
  if (type === 'amount' && !isNaN(Number(value))) {
    return formatAmount(value) + ' 元'
  }
  if (type === 'number' && !isNaN(Number(value))) {
    return formatNumberText(value)
  }
  return String(value)
}

function formatNumberText (value) {
  const n = Number(value)
  if (isNaN(n)) {
    return String(value)
  }
  return Number.isInteger(n) ? String(n) : String(Math.round(n * 100) / 100)
}

/** 单据表单数据（approval.formData 是 JSON 字符串） */
export function formValuesOf (approval) {
  if (!approval) {
    return {}
  }
  const raw = parseJson(approval.formData, {})
  return raw && typeof raw === 'object' && !Array.isArray(raw) ? raw : {}
}

/** 当前登录人 userId（vuex 里是字符串） */
export function currentUserId (vm) {
  const id = vm && vm.$store ? vm.$store.getters.id : ''
  const n = Number(id)
  return isNaN(n) ? null : n
}

/* ------------------------------------------------------------------ *
 * 本机偏好（Settings 页写入，My / GroupPage 读取）
 * 后端没有「用户审批偏好」接口，因此只存在浏览器 localStorage；
 * 这类偏好只影响前端展示，不改变任何审批流转规则。
 * ------------------------------------------------------------------ */

export const PREFS_KEY = 'lv-approval-prefs'

export const DEFAULT_PREFS = {
  pageSize: 10,
  defaultBox: 'todo',
  autoReadCc: false,
  urgentFirst: true
}

/** 读取偏好，永远返回带默认值的完整对象 */
export function readPrefs () {
  const prefs = Object.assign({}, DEFAULT_PREFS)
  try {
    if (typeof window === 'undefined' || !window.localStorage) {
      return prefs
    }
    const raw = window.localStorage.getItem(PREFS_KEY)
    const parsed = parseJson(raw, null)
    if (parsed && typeof parsed === 'object') {
      Object.keys(DEFAULT_PREFS).forEach(function (key) {
        if (parsed[key] !== undefined && parsed[key] !== null) {
          prefs[key] = parsed[key]
        }
      })
    }
  } catch (e) {
    /* localStorage 不可用时静默走默认值 */
  }
  return prefs
}

/** 写入偏好（失败静默） */
export function writePrefs (prefs) {
  try {
    if (typeof window === 'undefined' || !window.localStorage) {
      return false
    }
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(Object.assign({}, DEFAULT_PREFS, prefs || {})))
    return true
  } catch (e) {
    return false
  }
}
