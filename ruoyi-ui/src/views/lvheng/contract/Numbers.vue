<template>
  <div class="lv-page lv-numbers-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">数字校验 <em>NUMBER &amp; DATE CHECK</em></h2>
        <p class="lv-page-sub">只核对「数」和「日期」：金额大小写、单价×数量、比例合计、日期先后与付款节点是否自相矛盾。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" @click="goReview">
          <i class="el-icon-document-checked" /> 前往合同审查
        </el-button>
        <el-button
          size="small"
          type="primary"
          :disabled="!hasContractText || engineRunning"
          @click="run"
        >
          {{ engineRunning ? '正在核对…' : '核对数字与日期' }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">问题总数</div>
        <div class="lv-stat-value is-seal">{{ stats.total }}</div>
        <div class="lv-stat-foot">{{ hasResult ? '已核对完成' : '尚未核对' }}</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">其中高危</div>
        <div class="lv-stat-value is-high">{{ stats.high }}</div>
        <div class="lv-stat-foot">金额、比例与日期硬冲突</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已识别条款</div>
        <div class="lv-stat-value">{{ contractClauses }}</div>
        <div class="lv-stat-foot">按「第X条 / 1.1」切分</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">合同类型</div>
        <div class="lv-stat-value">{{ contractTypeLabel }}</div>
        <div class="lv-stat-foot">{{ contractChars | num }} 字 · 当前合同</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>数字与日期一致性</h3>
          <span class="count">{{ hasResult ? stats.total + ' 处问题' : '未核对' }}</span>
        </div>
        <div class="lv-panel-tools">
          <button
            class="lv-link-btn"
            :disabled="!hasResult || engineRunning"
            @click="resetResult"
          >
            <i class="el-icon-refresh-left" /> 清空结果
          </button>
        </div>
      </div>

      <div v-if="engineRunning" class="lv-panel-body">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在比对金额大小写、单价×数量、比例合计与日期先后…</p>
      </div>

      <div v-else-if="!hasResult" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">核</div>
          <div class="lv-empty-title">{{ hasContractText ? '合同已带入，还没有核对' : '还没有可以核对的合同' }}</div>
          <p class="lv-empty-desc">
            {{ hasContractText
              ? '点「核对数字与日期」，检查金额大小写、单价×数量、比例合计、日期先后与付款节点是否自相矛盾。'
              : '先到「合同审查」粘贴或导入一份合同，或用上方「粘贴」写入正文，再来核对数字。' }}
          </p>
          <div class="lv-empty-actions">
            <el-button v-if="hasContractText" size="small" type="primary" @click="run">核对数字与日期</el-button>
            <el-button size="small" @click="goReview">前往合同审查</el-button>
          </div>
        </div>
      </div>

      <div v-show="hasResult && !engineRunning" class="lv-panel-body">
        <div ref="out" id="lvToolOut" class="lv-engine lv-tool-out" />
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">只做一致性核对，不判断条款是否划算；命中的矛盾点仍建议回原文逐条确认。</span>
      </div>
    </div>
  </div>
</template>


<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import {
  numberIssues,
  numbersHtml,
  numbersStats
} from '@/lvheng/contract-tools'

export default {
  name: 'LvContractNumbers',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      hasResult: false,
      stats: { total: 0, high: 0 }
    }
  },
  methods: {
    resetResult() {
      this.hasResult = false
      this.stats = { total: 0, high: 0 }
      const out = this.$refs.out
      if (out) out.innerHTML = ''
    },
    async run() {
      // 规则引擎是同步计算（会让出主线程一帧都不给），先点亮忙标记再让出一帧，骨架屏才画得出来
      if (this.hasContractText && !this.engineRunning) {
        this.engineRunning = true
        await new Promise(resolve => setTimeout(resolve, 0))
        this.engineRunning = false
      }
      // 数字校验只需要合同正文：先确认正文可用（走统一校验与提示），再看 auditNumbers
      const result = await this.runToolEngine({ prefetch: false })
      if (!result) return
      const issues = numberIssues(result.text)
      this.stats = numbersStats(issues)
      const out = await this.renderOut(numbersHtml(issues))
      if (!out) return
      this.hasResult = true
    }
  }
}
</script>

<style lang="scss">
@import '~@/lvheng/contract-tools.scss';

.lv-tool-loading {
  padding: 14px 20px 20px;
}

.lv-tool-loading .lv-tool-hint {
  margin: 10px 0 0;
  text-align: center;
}

/* 简图版：页头右侧操作区 / 面板底注 / 双栏容器（全局未定义，本页自补） */
.lv-page .lv-head-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}

.lv-page .lv-foot-hint {
  font-size: var(--lv-fs-meta, 12px);
  line-height: 1.7;
  color: var(--lv-ink-4);
}

.lv-page .lv-split {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.lv-page .lv-split > * {
  flex: 1 1 0;
  min-width: 0;
}

.lv-page .lv-split > .lv-panel {
  margin-top: 0;
}

@media (max-width: 1180px) {
  .lv-page .lv-split {
    flex-direction: column;
  }

  .lv-page .lv-split > .lv-panel {
    width: 100%;
  }
}

</style>
