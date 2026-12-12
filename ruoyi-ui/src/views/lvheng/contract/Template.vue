<template>
  <div class="lv-page lv-template-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">模板比对 <em>SCAFFOLD COMPARE</em></h2>
        <p class="lv-page-sub">拿该合同类型的标准条款骨架逐条对照：该有而没有的、被改写得面目全非的、合同自己加的，都会列出来。</p>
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
          {{ engineRunning ? '正在比对…' : '开始比对' }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">骨架条款</div>
        <div class="lv-stat-value">{{ stats.total }}</div>
        <div class="lv-stat-foot">{{ contractTypeLabel }} · 标准骨架</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">一致</div>
        <div class="lv-stat-value is-pass">{{ stats.same + stats.changed }}</div>
        <div class="lv-stat-foot">骨架里有、合同里也在</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">缺失</div>
        <div class="lv-stat-value is-high">{{ stats.removed }}</div>
        <div class="lv-stat-foot">骨架该有、合同里没有</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">自拟</div>
        <div class="lv-stat-value is-seal">{{ stats.added }}</div>
        <div class="lv-stat-foot">合同自己加进来的条款</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>与标准骨架的差异</h3>
          <span class="count">{{ hasResult ? stats.total + ' 条骨架' : '未比对' }}</span>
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

      <div class="lv-toolbar lv-toolbar--inset">
        <span class="lv-toolbar-meta">{{ contractTypeLabel }} · 骨架 {{ stats.total }} 条 · 缺失 {{ stats.removed }} 条 · 自拟 {{ stats.added }} 条</span>
        <span class="spacer" />
      </div>

      <div v-if="engineRunning" class="lv-panel-body">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在按该合同类型的标准条款骨架逐条对照…</p>
      </div>

      <div v-else-if="!hasResult" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">架</div>
          <div class="lv-empty-title">{{ hasContractText ? '合同已带入，还没有比对' : '还没有可以比对的合同' }}</div>
          <p class="lv-empty-desc">
            {{ hasContractText
              ? '点「开始比对」，用标准条款骨架逐条对照：该有而没有的、被改写的、自己加的都会列出来。'
              : '先到「合同审查」粘贴或导入一份合同，或用上方「粘贴」写入正文，再来比对骨架。' }}
          </p>
          <div class="lv-empty-actions">
            <el-button v-if="hasContractText" size="small" type="primary" @click="run">开始比对</el-button>
            <el-button size="small" @click="goReview">前往合同审查</el-button>
          </div>
        </div>
      </div>

      <div v-show="hasResult && !engineRunning" class="lv-panel-body">
        <div ref="out" id="lvToolOut" class="lv-engine lv-tool-out" />
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">只做结构核对，不判断某条商业条款是否划算——那是「合同审查」风险明细的事。</span>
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
  buildTemplateCompare,
  padPanel,
  summaryHtml,
  templateHtml,
  templateIntro,
  templateStats
} from '@/lvheng/contract-tools'

export default {
  name: 'LvContractTemplate',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      hasResult: false,
      stats: { total: 0, same: 0, changed: 0, removed: 0, added: 0 }
    }
  },
  methods: {
    resetResult() {
      this.hasResult = false
      this.stats = { total: 0, same: 0, changed: 0, removed: 0, added: 0 }
      const out = this.$refs.out
      if (out) out.innerHTML = ''
    },
    async run() {
      const result = await this.runToolEngine({ prefetch: true })
      if (!result) return
      let compared
      try {
        compared = buildTemplateCompare(result)
      } catch (e) {
        this.$message.error((e && e.message) || '模板比对失败')
        return
      }
      this.stats = templateStats(compared)
      const html = summaryHtml(result, '模板比对') +
        padPanel(templateIntro(result) + templateHtml(compared))
      const out = await this.renderOut(html)
      if (!out) return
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
