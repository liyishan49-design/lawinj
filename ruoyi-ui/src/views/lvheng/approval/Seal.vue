<template>
  <div class="lv-page lv-approval-seal">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">用印台账 <em>SEAL LEDGER</em></h2>
        <p class="lv-page-sub">用印申请审批通过后自动登记一条流水，谁、什么时候、盖什么章、盖在什么文件上，都在这里可查。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-refresh" @click="refresh">刷新台账</el-button>
      </div>
    </div>

    <!-- 统计：只留四张关键指标，印章类型明细并入末张卡脚注 -->
    <div class="lv-stat-row">
      <div v-for="(item, idx) in statCards.slice(0, 4)" :key="item.key" class="lv-stat">
        <div class="lv-stat-label">{{ item.label }}</div>
        <div class="lv-stat-value" :class="{ 'is-seal': idx === 0 }">{{ item.value }}</div>
        <div class="lv-stat-foot">
          <span v-if="idx === 0">累计条数，含已作废流水</span>
          <span v-else-if="idx === 3">另：{{ statCards[4].label }} {{ statCards[4].value }} · {{ statCards[5].label }} {{ statCards[5].value }}</span>
          <span v-else>按印章类型统计</span>
        </div>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>用印流水</h3>
          <span class="count">共 {{ total }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <el-button size="small" type="primary" icon="el-icon-search" @click="reload">查询</el-button>
        </div>
      </div>

      <div class="lv-toolbar lv-toolbar--inset">
        <el-select v-model="query.sealType" size="small" clearable placeholder="全部印章" class="lv-filter-select" @change="reload">
          <el-option v-for="s in sealTypes" :key="s" :label="s" :value="s" />
        </el-select>
        <el-input
          v-model="query.keyword"
          size="small"
          clearable
          prefix-icon="el-icon-search"
          placeholder="文件 / 申请人 / 案件"
          class="lv-filter-keyword"
          @keyup.enter.native="reload"
          @clear="reload"
        />
        <span class="spacer" />
        <span class="lv-toolbar-meta">共 {{ total }} 条流水 · 印章与关键词只过滤当前页</span>
      </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading" type="table" :rows="8" :cols="6" />
        <el-table v-else :data="rows">
          <el-table-column prop="sealType" label="印章" width="110">
            <template slot-scope="{ row }">
              <span class="lv-pill lv-pill--seal">{{ row.sealType || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="docName" label="文件名称" min-width="240" show-overflow-tooltip />
          <el-table-column prop="copies" label="份数" width="80" align="right" class-name="lv-num" />
          <el-table-column prop="useDate" label="用印日期" width="130" class-name="lv-num" />
          <el-table-column prop="caseRef" label="关联案件" min-width="160" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.caseRef || '—' }}</template>
          </el-table-column>
          <el-table-column prop="applicant" label="申请人" width="120" />
          <el-table-column prop="deptName" label="部门" width="120">
            <template slot-scope="{ row }">{{ row.deptName || '—' }}</template>
          </el-table-column>
          <el-table-column prop="reason" label="用途" min-width="190" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.reason || '—' }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="100">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="row.status === 'used' ? 'lv-pill--pass' : 'lv-pill--muted'">
                {{ row.status === 'used' ? '已用印' : '已作废' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="110" class-name="lv-num">
            <template slot-scope="{ row }">
              <span v-if="row.approvalId">审批 #{{ row.approvalId }}</span>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center">
            <template slot-scope="{ row }">
              <el-button v-if="row.status === 'used' && canVoid" type="text" size="mini" class="lv-danger-text" @click="voidRow(row)">作废</el-button>
              <span v-else class="lv-muted">—</span>
            </template>
          </el-table-column>

          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">印</div>
              <div class="lv-empty-title">还没有用印流水</div>
              <div class="lv-empty-desc">台账只来自审批通过的用印申请：先发起一张用印审批，通过后这里会自动出现记录。</div>
              <div class="lv-empty-actions">
                <el-button v-if="hasFilters" size="small" @click="clearFilters">清空筛选</el-button>
                <el-button size="small" @click="refresh">刷新台账</el-button>
              </div>
            </div>
          </template>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          台账只来自审批通过的用印申请，不能手工新增；作废只改状态、保留历史流水；印章类型按所内口径：公章 / 合同章 / 律师函章 / 公函章 / 财务章。
        </span>
        <el-pagination
          background
          layout="total, sizes, prev, pager, next"
          :total="total"
          :page-size="query.pageSize"
          :current-page="query.pageNum"
          :page-sizes="[10, 20, 50]"
          @current-change="onPage"
          @size-change="onSize"
        />
      </div>
    </div>
  </div>
</template>

<script>
import LvSkeleton from '@/components/LvSkeleton'
import { listSeal, getSealStats, voidSeal } from '@/api/lvheng/seal'

const SEAL_TYPES = ['公章', '合同章', '律师函章', '公函章', '财务章']

export default {
  name: 'LvSeal',
  components: { LvSkeleton },
  data () {
    return {
      loading: false,
      rows: [],
      total: 0,
      sealTypes: SEAL_TYPES,
      query: { sealType: '', keyword: '', pageNum: 1, pageSize: 10 },
      stats: { total: 0, byType: [] }
    }
  },
  computed: {
    canVoid () {
      const roles = this.$store.getters.roles || []
      return roles.includes('admin') || roles.includes('firmAdmin')
    },
    statCards () {
      const typeMap = {}
      ;(this.stats.byType || []).forEach(t => { typeMap[t.sealType] = Number(t.total || 0) })
      return [
        { key: 'total', label: '累计用印', value: this.stats.total || 0 },
        ...SEAL_TYPES.map(s => ({ key: s, label: s, value: typeMap[s] || 0 }))
      ]
    },
    hasFilters () {
      return !!(this.query.sealType || this.query.keyword)
    },
    userName () {
      return (this.$store.state.user && this.$store.state.user.name) || ''
    }
  },
  created () {
    this.refresh()
  },
  methods: {
    refresh () {
      this.loadStats()
      this.load()
    },
    reload () {
      this.query.pageNum = 1
      this.load()
    },
    clearFilters () {
      this.query.sealType = ''
      this.query.keyword = ''
      this.reload()
    },
    onPage (p) {
      this.query.pageNum = p
      this.load()
    },
    onSize (s) {
      this.query.pageSize = s
      this.query.pageNum = 1
      this.load()
    },
    load () {
      this.loading = true
      listSeal(this.query).then(res => {
        this.rows = (res && res.rows) || []
        this.total = (res && res.total) || 0
      }).catch(() => {}).finally(() => { this.loading = false })
    },
    loadStats () {
      getSealStats().then(res => {
        this.stats = (res && res.data) || { total: 0, byType: [] }
      }).catch(() => {})
    },
    voidRow (row) {
      this.$confirm(`确认把「${row.docName}」这条用印记录标记为作废？记录会保留。`, '作废用印记录', {
        type: 'warning',
        confirmButtonText: '确认作废',
        cancelButtonText: '取消'
      }).then(() => {
        voidSeal(row.id).then(() => {
          this.$message.success('已作废（记录保留）')
          this.refresh()
        }).catch(() => {})
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
/* 空状态放进 Element 的 empty 插槽后，需要撑满整宽，避免被 .el-table__empty-text 的 50% 收窄 */
::v-deep .el-table__empty-text {
  width: 100%;
  line-height: 1.5;
}

.lv-filter-select {
  width: 130px;
}

.lv-filter-keyword {
  width: 220px;
}

.lv-danger-text {
  color: var(--lv-high);
}

.lv-muted {
  color: var(--lv-ink-4);
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
}
</style>
