import { defineStore } from 'pinia'
import { listCase } from '@/api/lvheng/case'

/**
 * 全局当前案件上下文（Pinia）
 * 目标：任何模块（精算 / 文书 / 口径库 / 证据链）都从同一个 case_id 出发，
 *       切换一级菜单不丢上下文；刷新后从 localStorage 恢复。
 * 持久化键：lawdesk.currentCase.v1
 */
const CACHE_KEY = 'lawdesk.currentCase.v1'

function readCache() {
  try {
    const raw = window.localStorage.getItem(CACHE_KEY)
    return raw ? JSON.parse(raw) : {}
  } catch (e) {
    return {}
  }
}

const cached = readCache()

export const useCurrentCaseStore = defineStore({
  id: 'currentCase',

  state: () => ({
    // 当前案件
    caseId: cached.caseId || null,
    caseName: cached.caseName || '',
    caseNo: cached.caseNo || '',
    caseType: cached.caseType || '',
    party: cached.party || '',
    amount: cached.amount === 0 || cached.amount ? cached.amount : null,
    // 可选案件列表（供顶部切换器）
    options: [],
    loading: false,
    loadedAt: 0
  }),

  getters: {
    hasCase: (state) => !!state.caseId,
    /** 「某某案（（2026）赣0102民初66号）」 */
    label: (state) => {
      if (!state.caseName) return '未选择案件'
      return state.caseNo ? state.caseName + '（' + state.caseNo + '）' : state.caseName
    },
    /**
     * 呼出口径抽屉时的检索种子词
     * 案由代码（labor_arbitration / gongshang …）直接丢进全文检索命中率为 0，
     * 这里映射成人可读的案由关键词；映射不到才退回案件名。
     */
    kbSeed: (state) => {
      const t = String(state.caseType || '').toLowerCase()
      if (/injury|gongshang/.test(t)) return '工伤'
      if (/labor|laodong/.test(t)) return '劳动'
      if (/criminal|xingshi/.test(t)) return '刑事'
      if (/enforce|zhixing/.test(t)) return '执行'
      if (/sale|loan|lease|service|construction|guarantee|tort|commercial|contract/.test(t)) return '合同'
      return state.caseName || ''
    },
    /** 标的额展示（千分位两位小数） */
    amountText: (state) => {
      if (state.amount === null || state.amount === undefined || state.amount === '') return '—'
      const num = Number(state.amount)
      if (isNaN(num)) return String(state.amount)
      return num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    }
  },

  actions: {
    persist() {
      const payload = {
        caseId: this.caseId,
        caseName: this.caseName,
        caseNo: this.caseNo,
        caseType: this.caseType,
        party: this.party,
        amount: this.amount
      }
      try {
        window.localStorage.setItem(CACHE_KEY, JSON.stringify(payload))
      } catch (e) {
        /* 隐私模式下忽略 */
      }
    },

    /** 拉取可选案件（分页 200 条足够本地台账） */
    async loadOptions(force) {
      const now = Date.now()
      if (!force && this.options.length && now - this.loadedAt < 60000) return this.options
      this.loading = true
      try {
        const res = await listCase({ pageNum: 1, pageSize: 200 })
        const rows = ((res && (res.rows || res.data)) || []).map((item) => ({
          id: item.id,
          name: item.name,
          caseNo: item.caseNo || '',
          caseType: item.caseType || item.caseTypeCode || '',
          party: item.party || '',
          amount: item.amount === undefined ? null : item.amount
        }))
        this.options = rows
        this.loadedAt = Date.now()
        // 缓存里有 id 但缺案号/标的额时，用最新台账补齐
        if (this.caseId) {
          const hit = rows.filter((r) => String(r.id) === String(this.caseId))[0]
          if (hit) {
            this.caseNo = hit.caseNo
            this.caseType = hit.caseType
            this.party = hit.party
            this.amount = hit.amount
            this.persist()
          }
        }
        return rows
      } finally {
        this.loading = false
      }
    },

    /** 设定当前案件：接受案件对象或 id */
    setCase(row) {
      if (!row) {
        this.clear()
        return
      }
      if (typeof row !== 'object') {
        const hit = this.options.filter((r) => String(r.id) === String(row))[0]
        if (hit) {
          this.setCase(hit)
          return
        }
        this.caseId = row
        this.persist()
        return
      }
      this.caseId = row.id === undefined ? row.caseId : row.id
      this.caseName = row.name || row.caseName || ''
      this.caseNo = row.caseNo || ''
      this.caseType = row.caseType || row.caseTypeCode || ''
      this.party = row.party || ''
      this.amount = row.amount === undefined ? null : row.amount
      this.persist()
    },

    clear() {
      this.caseId = null
      this.caseName = ''
      this.caseNo = ''
      this.caseType = ''
      this.party = ''
      this.amount = null
      this.persist()
    },

    /** 页面进入前的守卫：没有案件且台账有数据时自动选中第一件 */
    async ensure() {
      if (!this.options.length) await this.loadOptions()
      if (!this.caseId && this.options.length) this.setCase(this.options[0])
      return this.caseId
    }
  }
})
