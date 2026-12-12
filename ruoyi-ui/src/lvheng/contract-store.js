/**
 * 律衡 · 合同工具页共享状态
 *
 * 「合同审查」与合同分组下的七个工具页共用同一份「当前合同」：
 *   { text, type, stance, title, id }
 *   text    合同正文（纯文本，引擎只认这个）
 *   type    8 类前端合同类型（general/sale/lease/service/labor/loan/construction/guarantee）
 *   stance  partyA / partyB / neutral
 *   title   合同名称（可空，展示时回落「未命名合同」）
 *   id      后端 lv_contract.id（从后端带入或审查保存成功后写入，版本对比留档要用）
 *
 * 状态放在 Vue.observable 上，各页面直接读同一个对象，切页不丢；
 * 同时镜像到 localStorage.lv_current_contract，刷新/新标签页也能恢复。
 * 只存正文，不存审查结果——结果由各页面点「开始」时自己算。
 */
import Vue from 'vue'
import { getContract, listContract } from '@/api/lvheng/contract'

/** localStorage 键：任务书约定的 lv_current_contract */
export const STORE_KEY = 'lv_current_contract'

/** 8 类合同类型 → 引擎 6 键（与 Review.vue 完全一致，construction→service、guarantee→general） */
export const CONTRACT_TYPES = [
  { value: 'general', label: '通用 / 未分类', engine: 'general', note: '' },
  { value: 'sale', label: '买卖合同', engine: 'sale', note: '' },
  { value: 'lease', label: '租赁合同', engine: 'lease', note: '' },
  { value: 'service', label: '服务 / 承揽合同', engine: 'service', note: '' },
  { value: 'labor', label: '劳动 / 劳务合同', engine: 'labor', note: '' },
  { value: 'loan', label: '借款合同', engine: 'loan', note: '' },
  {
    value: 'construction',
    label: '建设工程合同',
    engine: 'service',
    note: '规则库暂无建设工程专属规则，按「服务 / 承揽」口径审查（验收、工期、质量与付款节点同样适用）。'
  },
  {
    value: 'guarantee',
    label: '保证 / 担保合同',
    engine: 'general',
    note: '规则库暂无保证合同专属规则，按「通用」口径审查，保证方式、期间与追偿条款建议人工复核。'
  }
]

export const STANCES = [
  { value: 'partyA', label: '站在甲方' },
  { value: 'partyB', label: '站在乙方' },
  { value: 'neutral', label: '中立审查' }
]

const STANCE_VALUES = STANCES.map(s => s.value)

export function typeMeta(value) {
  for (let i = 0; i < CONTRACT_TYPES.length; i++) {
    if (CONTRACT_TYPES[i].value === value) return CONTRACT_TYPES[i]
  }
  return null
}

export function typeLabel(value) {
  const meta = typeMeta(value)
  return meta ? meta.label : CONTRACT_TYPES[0].label
}

export function typeNote(value) {
  const meta = typeMeta(value)
  return meta ? meta.note : ''
}

/** 前端 8 类 → 引擎 6 键，引擎函数只接受 6 键 */
export function engineTypeOf(value) {
  const meta = typeMeta(value)
  return meta ? meta.engine : 'general'
}

export function stanceLabel(value) {
  for (let i = 0; i < STANCES.length; i++) {
    if (STANCES[i].value === value) return STANCES[i].label
  }
  return STANCES[0].label
}

/** 脏数据一律收敛成合法值，避免旧草稿/后端字段名差异把页面搞崩 */
function normalize(raw) {
  const src = raw && typeof raw === 'object' ? raw : {}
  let text = typeof src.text === 'string' ? src.text : ''
  if (!text && typeof src.content === 'string') text = src.content

  let type = typeMeta(src.type) ? src.type : null
  if (!type && typeMeta(src.contractType)) type = src.contractType

  return {
    text: text,
    type: type || CONTRACT_TYPES[0].value,
    stance: STANCE_VALUES.indexOf(src.stance) >= 0 ? src.stance : 'partyA',
    title: typeof src.title === 'string' ? src.title : '',
    id: src.id || null,
    updatedAt: typeof src.updatedAt === 'string' ? src.updatedAt : '',
    storageError: false
  }
}

function readStorage() {
  try {
    const raw = window.localStorage.getItem(STORE_KEY)
    if (!raw) return null
    const obj = JSON.parse(raw)
    return obj && typeof obj === 'object' ? obj : null
  } catch (e) {
    return null
  }
}

/** 全局共享的当前合同（响应式） */
export const contractState = Vue.observable(normalize(readStorage()))

/**
 * 变更广播：页面监听 'change' 复位自己的结果区。
 * 页面内部因为「同步左栏正文到 store」这类写入会带 { silent: true }，避免自己把自己清掉。
 */
export const contractBus = new Vue()

export function currentContract() {
  return contractState
}

export function hasContract() {
  return !!(contractState.text && contractState.text.trim())
}

/** 只取业务字段，别把 storageError 之类的 UI 标记写进缓存 */
export function snapshotContract() {
  return {
    text: contractState.text,
    type: contractState.type,
    stance: contractState.stance,
    title: contractState.title,
    id: contractState.id,
    updatedAt: contractState.updatedAt
  }
}

function persist() {
  try {
    window.localStorage.setItem(STORE_KEY, JSON.stringify(snapshotContract()))
    contractState.storageError = false
  } catch (e) {
    // 正文特别长时 localStorage 可能超限：状态还在内存里，只是刷新后不保留
    contractState.storageError = true
    // eslint-disable-next-line no-console
    console.warn('[lv-contract] 当前合同写入本地缓存失败（可能是正文过长）', e)
  }
}

function apply(next, persistToStorage) {
  contractState.text = next.text
  contractState.type = next.type
  contractState.stance = next.stance
  contractState.title = next.title
  contractState.id = next.id
  contractState.updatedAt = next.updatedAt
  if (persistToStorage) persist()
}

/**
 * 写入当前合同（部分字段即可）
 * setContract({ text, title }) / setContract({ type: 'lease' })
 * opts.silent = true 时不广播 change（页面自己在同步数据时用）
 */
export function setContract(patch, opts) {
  const merged = normalize(Object.assign({}, snapshotContract(), patch || {}))
  merged.updatedAt = new Date().toISOString()
  apply(merged, true)
  if (!opts || !opts.silent) contractBus.$emit('change', snapshotContract())
  return contractState
}

/** 清空当前合同（保留类型与立场，下次粘贴同类型合同不用重选） */
export function clearContract() {
  setContract({ text: '', title: '', id: null })
}

/** 从 localStorage 重新读一次（另一个标签页刚写入时用），有变化返回 true */
export function reloadFromStorage() {
  const stored = readStorage()
  if (!stored) return false
  const next = normalize(stored)
  const changed = next.text !== contractState.text || next.type !== contractState.type ||
    next.stance !== contractState.stance || next.title !== contractState.title || next.id !== contractState.id
  if (!changed) return false
  apply(next, false)
  return true
}

/**
 * 把条款库的表述追加到合同末尾
 * 返回 true 表示已写入
 */
export function appendToContract(body) {
  const add = String(body || '').trim()
  if (!add) return false
  const cur = String(contractState.text || '').replace(/\s+$/, '')
  setContract({ text: cur ? cur + '\n\n' + add + '\n' : add + '\n' })
  return true
}

/**
 * 本地缓存里没有正文时，退一步去后端取最近一份有正文的合同。
 * 只读，不新建；返回写入后的 state，取不到返回 null。
 */
export async function loadLatestFromServer() {
  let rows = []
  try {
    const res = await listContract({ pageNum: 1, pageSize: 8 })
    rows = (res && res.rows) || []
    if (!rows.length && res && res.data && res.data.rows) rows = res.data.rows
  } catch (e) {
    // eslint-disable-next-line no-console
    console.warn('[lv-contract] 读取合同列表失败', e)
    return null
  }
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i] || {}
    let detail = null
    try {
      const res = await getContract(row.id)
      detail = (res && res.data) || res || null
    } catch (e) {
      detail = null
    }
    const text = (detail && detail.content) || row.content || ''
    if (!String(text).trim()) continue
    setContract({
      text: text,
      type: (detail && detail.contractType) || row.contractType,
      stance: (detail && detail.stance) || row.stance,
      title: (detail && detail.title) || row.title || '',
      id: (detail && detail.id) || row.id
    })
    return contractState
  }
  return null
}
