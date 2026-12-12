/**
 * 律衡 · 合同工具页 mixin
 *
 * 七个页面共同的部分：
 *   · 当前合同（contractState）的只读计算属性
 *   · 「跑一次引擎 → 预取法条 → 拿 result」的统一入口 runToolEngine()
 *   · 引擎未加载 / 正文过短 / 没带入合同 的提示
 *   · 合同被「当前合同」条换掉时，自动清空上一份结果
 *
 * 页面只需要：自己的 data（结果、统计）+ run() + resetResult()。
 */
import { charCount, clauseCount, engineReady, runEngine, prefetchLawArticles } from './contract-tools'
import {
  contractState,
  contractBus,
  engineTypeOf,
  hasContract,
  stanceLabel,
  typeLabel,
  typeNote
} from './contract-store'

export default {
  data() {
    return {
      engineRunning: false,
      engineError: '',
      lawStat: null
    }
  },
  computed: {
    contract() {
      return contractState
    },
    hasContractText() {
      return hasContract()
    },
    contractChars() {
      return charCount(contractState.text)
    },
    contractClauses() {
      return clauseCount(contractState.text)
    },
    contractTypeLabel() {
      return typeLabel(contractState.type)
    },
    contractEngineType() {
      return engineTypeOf(contractState.type)
    },
    contractStanceLabel() {
      return stanceLabel(contractState.stance)
    },
    contractNote() {
      return typeNote(contractState.type)
    },
    engineLoaded() {
      return engineReady()
    }
  },
  created() {
    this.handleContractChange = () => {
      this.resetResult()
    }
    contractBus.$on('change', this.handleContractChange)
  },
  beforeDestroy() {
    contractBus.$off('change', this.handleContractChange)
  },
  methods: {
    /** 页面覆盖：换合同 / 清空后把自己那份结果收起来 */
    resetResult() {
      const out = this.$refs.out
      if (out) out.innerHTML = ''
    },
    /** 没有正文时统一提示去哪拿 */
    warnNoContract() {
      this.$message.warning('先到「合同审查」粘贴或导入一份合同，再用这个工具')
    },
    /**
     * 统一入口：校验 → runReview → （可选）预取法条原文
     * @param {Object} options { prefetch: Boolean } 默认不预取
     * @returns {Promise<Object|null>} 引擎结果，失败返回 null
     */
    async runToolEngine(options) {
      const opts = options || {}
      const text = String(contractState.text || '').trim()
      if (!text) {
        this.warnNoContract()
        return null
      }
      if (charCount(text) < 40) {
        this.$message.warning('合同正文太短（不足 40 字），先到「合同审查」补全正文再分析')
        return null
      }
      if (!engineReady()) {
        this.$message.error('规则引擎未加载，请刷新页面后重试')
        return null
      }

      this.engineRunning = true
      this.engineError = ''
      try {
        const result = runEngine(text, engineTypeOf(contractState.type), contractState.stance)
        if (opts.prefetch) {
          this.lawStat = await prefetchLawArticles(result)
        }
        return result
      } catch (e) {
        this.engineError = (e && e.message) || String(e)
        this.$message.error('分析失败：' + this.engineError)
        return null
      } finally {
        this.engineRunning = false
      }
    },
    /** 低层：把 HTML 写进引擎容器并挂好通用交互 */
    renderOut(html) {
      return this.$nextTick().then(() => {
        const out = this.$refs.out
        if (!out) return null
        out.innerHTML = html
        return out
      })
    },
    goReview() {
      this.$router.push('/lv/contract/review')
    }
  }
}
