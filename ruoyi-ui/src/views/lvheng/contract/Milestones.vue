<template>
  <div class="lv-page lv-milestones-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">写入台账 <em>MILESTONES → LEDGER</em></h2>
        <p class="lv-page-sub">把合同里的交付、验收、付款、质保、到期节点挑出来，填上日期就能一键写进案件台账。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" :disabled="!rows.length" @click="selectDated">
          <i class="el-icon-check" /> 勾选所有有日期的
        </el-button>
        <el-button
          size="small"
          type="primary"
          :disabled="running"
          @click="run"
        >
          {{ running ? '正在提取…' : (hasResult ? '重新提取节点' : '从合同提取节点') }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">识别节点</div>
        <div class="lv-stat-value">{{ rows.length }}</div>
        <div class="lv-stat-foot">交付 / 验收 / 付款 / 质保 / 到期</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已勾选</div>
        <div class="lv-stat-value is-seal">{{ selected.length }}</div>
        <div class="lv-stat-foot">勾选后必须填日期才写入</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已有日期</div>
        <div class="lv-stat-value is-pass">{{ rowsWithDate }}</div>
        <div class="lv-stat-foot">其余 {{ rows.length - rowsWithDate }} 个待补日期</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已写入</div>
        <div class="lv-stat-value is-high">{{ written.count }}</div>
        <div class="lv-stat-foot">{{ written.caseId ? '案件 #' + written.caseId : '尚未写入台账' }}</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>合同节点</h3>
          <span class="count">{{ hasResult ? rows.length + ' 个节点' : '未提取' }}</span>
        </div>
      </div>

      <div v-if="running" class="lv-panel-body">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在通读合同，找交付 / 验收 / 付款 / 质保 / 到期这些带日期的节点…</p>
      </div>

      <div v-else-if="!hasResult" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">期</div>
          <div class="lv-empty-title">{{ hasContractText ? '合同已带入，还没有提取节点' : '还没有可以提取节点的合同' }}</div>
          <p class="lv-empty-desc">
            {{ hasContractText
              ? '点「从合同提取节点」，把交付 / 验收 / 付款 / 质保 / 到期这些带日期的节点挑出来，填上日期就能写进案件台账。'
              : '先到「合同审查」粘贴或导入一份合同，或用上方「粘贴」写入正文，再回来提取节点。' }}
          </p>
          <div class="lv-empty-actions">
            <el-button v-if="hasContractText" size="small" type="primary" @click="run">从合同提取节点</el-button>
            <el-button size="small" @click="goReview">前往合同审查</el-button>
          </div>
        </div>
      </div>

      <template v-else>
        <div v-if="!rows.length" class="lv-panel-body">
          <div class="lv-empty">
            <div class="lv-empty-mark">空</div>
            <div class="lv-empty-title">这份合同里没找到明确的日期节点</div>
            <p class="lv-empty-desc">
              节点可能写成了「另行约定」或只给了天数。可以先到「合同审查」补全条款再回来试，或直接重新提取一次。
            </p>
            <div class="lv-empty-actions">
              <el-button size="small" type="primary" @click="run">重新提取</el-button>
              <el-button size="small" @click="goReview">前往合同审查</el-button>
            </div>
          </div>
        </div>

        <template v-else>
          <div class="lv-panel-body">
            <el-table
              ref="milTable"
              :data="rows"
              border
              row-key="index"
              class="lv-mil-table"
              @selection-change="onSelect"
            >
              <el-table-column type="selection" width="42" />
              <el-table-column prop="label" label="节点" min-width="180" show-overflow-tooltip />
              <el-table-column label="日期（必填）" width="176">
                <template slot-scope="scope">
                  <el-date-picker
                    v-model="scope.row.date"
                    type="date"
                    size="small"
                    value-format="yyyy-MM-dd"
                    placeholder="选择日期"
                    style="width: 148px"
                  />
                </template>
              </el-table-column>
              <el-table-column label="原文" min-width="300" show-overflow-tooltip>
                <template slot-scope="scope">
                  <span class="lv-mil-raw">{{ scope.row.raw || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="提示" width="104" align="center">
                <template slot-scope="scope">
                  <span v-if="!scope.row.date" class="lv-pill lv-pill--high">缺日期</span>
                  <span v-else class="lv-pill lv-pill--pass">可写入</span>
                </template>
              </el-table-column>
            </el-table>

            <div class="lv-mil-form">
              <span class="lv-mil-label">案件名</span>
              <el-input
                v-model="caseName"
                class="lv-mil-name"
                size="small"
                :placeholder="defaultCaseName"
                clearable
              />
              <span class="lv-mil-label">状态</span>
              <el-select v-model="caseStatus" size="small" style="width: 128px">
                <el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
              <el-button
                type="primary"
                size="small"
                :loading="writing"
                @click="writeLedger"
              >
                写入台账（{{ selected.length }} 个节点）
              </el-button>
            </div>
          </div>

          <div class="lv-panel-foot">
            <span class="lv-foot-hint">
              勾选后必须填日期，否则不写——空日期的台账记录等于没有记录。
              <button v-if="written.caseId" class="lv-link-btn" @click="goCases">已写入案件 #{{ written.caseId }}，去案件台账看看</button>
            </span>
          </div>
        </template>
      </template>
    </div>
  </div>
</template>


<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import { milestoneDeadlineLabel, milestoneRows } from '@/lvheng/contract-tools'
import { contractState } from '@/lvheng/contract-store'
import { addCase, addDeadline } from '@/api/lvheng/case'

const CASE_STATUSES = [
  { value: 'draft', label: '备办' },
  { value: 'pending', label: '待立案' },
  { value: 'trial', label: '审理中' }
]

function today() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return d.getFullYear() + '-' + m + '-' + day
}

export default {
  name: 'LvContractMilestones',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      rows: [],
      selected: [],
      hasResult: false,
      caseName: '',
      caseStatus: 'draft',
      statuses: CASE_STATUSES,
      writing: false,
      written: { caseId: null, count: 0 }
    }
  },
  computed: {
    rowsWithDate() {
      return this.rows.filter(r => !!r.date).length
    },
    defaultCaseName() {
      return '合同节点 · ' + today()
    }
  },
  methods: {
    resetResult() {
      this.rows = []
      this.selected = []
      this.hasResult = false
      this.written = { caseId: null, count: 0 }
    },
    async run() {
      // 规则引擎与节点提取都是同步计算，先点亮忙标记再让出一帧，骨架屏才画得出来
      if (this.hasContractText && !this.running) {
        this.running = true
        await new Promise(resolve => setTimeout(resolve, 0))
        this.running = false
      }
      const result = await this.runToolEngine({ prefetch: false })
      if (!result) return
      const text = result.text || contractState.text || ''
      const rows = milestoneRows(text)
      if (rows === null) {
        this.$message.error('节点提取模块未加载，请刷新页面后重试')
        return
      }
      this.rows = rows
      this.hasResult = true
      this.written = { caseId: null, count: 0 }
      this.$nextTick(() => {
        this.selectDated(true)
      })
      if (!rows.length) {
        this.$message.info('没找到明确的日期节点')
      } else {
        this.$message.success('识别到 ' + rows.length + ' 个节点，其中 ' + this.rowsWithDate + ' 个自带日期')
      }
    },
    /** 默认勾上自带日期的节点；silent=true 时不提示 */
    selectDated(silent) {
      const table = this.$refs.milTable
      if (!table) return
      table.clearSelection()
      this.rows.forEach(row => {
        if (row.date) table.toggleRowSelection(row, true)
      })
      if (!silent) {
        this.$message.info('已勾选 ' + this.rows.filter(r => !!r.date).length + ' 个自日期节点')
      }
    },
    onSelect(rows) {
      this.selected = rows || []
    },
    async writeLedger() {
      if (!this.selected.length) {
        this.$message({
          message: '一条都没勾：请先勾选要写入台账的节点。空台账不写——没有节点的记录以后没人会看。',
          type: 'warning',
          duration: 6000,
          showClose: true
        })
        return
      }
      const noDate = this.selected.filter(r => !r.date)
      if (noDate.length) {
        this.$message({
          message: '有 ' + noDate.length + ' 个勾选的节点没填日期（' +
            noDate.map(r => r.label).join('、') + '）：勾了的行必须有具体日期才能写入。',
          type: 'warning',
          duration: 7000,
          showClose: true
        })
        return
      }
      this.writing = true
      try {
        const name = (this.caseName || '').trim() || this.defaultCaseName
        const created = await addCase({
          name: name,
          caseType: contractState.type || 'general',
          status: this.caseStatus,
          note: '由「写入台账」从合同《' + (contractState.title || '未命名合同') + '》提取，共 ' + this.selected.length + ' 个节点'
        })
        const data = (created && created.data) || {}
        const caseId = data.id || (data.case && data.case.id)
        if (!caseId) throw new Error('后端未返回案件 ID')

        let ok = 0
        const failed = []
        for (let i = 0; i < this.selected.length; i++) {
          const row = this.selected[i]
          try {
            await addDeadline(caseId, {
              label: milestoneDeadlineLabel(row),
              date: row.date,
              deadlineType: row.kind || 'term',
              remark: (row.raw || '').slice(0, 200)
            })
            ok++
          } catch (e) {
            failed.push(row.label)
          }
        }
        this.written = { caseId: caseId, count: ok }
        if (failed.length) {
          this.$message({
            message: '案件 #' + caseId + ' 已建，但 ' + failed.length + ' 个节点写入失败：' + failed.join('、'),
            type: 'warning',
            duration: 7000,
            showClose: true
          })
        } else {
          this.$message.success('已写入案件 #' + caseId + '：' + ok + ' 个期限')
        }
      } catch (e) {
        this.$message.error('写入台账失败：' + ((e && e.message) || '接口异常'))
      } finally {
        this.writing = false
      }
    },
    goCases() {
      this.$router.push('/lv/case/list')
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

.lv-mil-table {
  margin-bottom: 4px;
}

.lv-mil-label {
  font-size: 12px;
  color: var(--lv-ink-4);
  margin-right: 4px;
}

/* 简图版：案件名输入宽度与表格下间距（.lv-mil-form 的 flex 骨架仍由 contract-tools.scss 提供） */
.lv-mil-name {
  width: 220px;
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
