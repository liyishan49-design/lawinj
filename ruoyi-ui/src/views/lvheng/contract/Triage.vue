<template>
  <div class="lv-page lv-triage-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">谈判清单 <em>NEGOTIATION TRIAGE</em></h2>
        <p class="lv-page-sub">把审查命中的问题拆成必须改 / 争取改 / 可接受三档，每条附让步策略与改法。</p>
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
          {{ engineRunning ? '正在分档…' : '生成谈判清单' }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">命中条目</div>
        <div class="lv-stat-value">{{ stats.total }}</div>
        <div class="lv-stat-foot">{{ hasResult ? '已按三档归档' : '尚未生成' }}</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">必须改</div>
        <div class="lv-stat-value is-high">{{ stats.must }}</div>
        <div class="lv-stat-foot">不改会出事的底线条款</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">争取改</div>
        <div class="lv-stat-value is-seal">{{ stats.nego }}</div>
        <div class="lv-stat-foot">可拿来交换的让步空间</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">可接受</div>
        <div class="lv-stat-value is-pass">{{ stats.accept }}</div>
        <div class="lv-stat-foot">商业上可接受的表述</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>三档清单</h3>
          <span class="count">{{ hasResult ? stats.total + ' 条命中' : '未生成' }}</span>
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
        <p class="lv-tool-hint">正在按规则库逐条分档：先扫风险条款，再按「必须改 / 争取改 / 可接受」归档…</p>
      </div>

      <div v-else-if="!hasResult" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">析</div>
          <div class="lv-empty-title">{{ hasContractText ? '合同已带入，还没有分档' : '还没有可以分档的合同' }}</div>
          <p class="lv-empty-desc">
            {{ hasContractText
              ? '点「生成谈判清单」，把命中的问题拆成必须改 / 争取改 / 可接受三档，每条附让步策略与改法。'
              : '先到「合同审查」粘贴或导入一份合同，或用上方「粘贴」写入正文，再来分档。' }}
          </p>
          <div class="lv-empty-actions">
            <el-button v-if="hasContractText" size="small" type="primary" @click="run">生成谈判清单</el-button>
            <el-button size="small" @click="goReview">前往合同审查</el-button>
          </div>
        </div>
      </div>

      <div v-show="hasResult && !engineRunning" class="lv-panel-body">
        <div ref="out" id="lvToolOut" class="lv-engine lv-tool-out" />
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">分档只回答哪条不改会出事、哪条可以交换；具体让多少仍由经办律师结合商业目标判断。</span>
      </div>
    </div>
  </div>
</template>


<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import {
  bindEngineBody,
  bindTriage,
  padPanel,
  summaryHtml,
  triageHtml,
  triageStats
} from '@/lvheng/contract-tools'

export default {
  name: 'LvContractTriage',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      hasResult: false,
      stats: { total: 0, must: 0, nego: 0, accept: 0 }
    }
  },
  methods: {
    resetResult() {
      this.hasResult = false
      this.stats = { total: 0, must: 0, nego: 0, accept: 0 }
      const out = this.$refs.out
      if (out) out.innerHTML = ''
    },
    async run() {
      // 谈判清单要展示法律依据原文，命中后顺带预取（core.js 有缓存，重复点很快）
      const result = await this.runToolEngine({ prefetch: true })
      if (!result) return
      this.stats = triageStats(result)
      const html = summaryHtml(result, '谈判清单') + padPanel(triageHtml(result))
      const out = await this.renderOut(html)
      if (!out) return
      bindTriage(out)
      bindEngineBody(out, this.$router)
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
