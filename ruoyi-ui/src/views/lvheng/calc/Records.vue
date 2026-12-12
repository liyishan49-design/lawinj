<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        精算记录
        <span class="lv-page__sub">历史试算结果 · 可转文书 / 回挂案件</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-select v-model="query.module" size="mini" style="width: 118px" placeholder="全部模块" clearable @change="load">
        <el-option label="工伤待遇" value="injury" />
        <el-option label="劳动争议" value="labor" />
      </el-select>
      <el-checkbox v-model="onlyCurrent" @change="load">仅当前案件</el-checkbox>
      <span class="lv-toolbar__grow" />
      <span class="lv-muted">共 {{ rows.length }} 条</span>
      <el-button size="mini" icon="el-icon-refresh" @click="load">刷新</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="mini"
      class="lv-dense-table lv-dense"
      height="100%"
      empty-text="还没有精算记录。到「精算」页试算后点「保存结果」"
    >
      <el-table-column prop="title" label="标题" min-width="260" show-overflow-tooltip>
        <template slot-scope="s"><span class="lv-strong">{{ s.row.title }}</span></template>
      </el-table-column>
      <el-table-column prop="module" label="模块" width="92" align="center">
        <template slot-scope="s">
          <el-tag size="mini" :type="s.row.module === 'injury' ? 'danger' : 'primary'">
            {{ s.row.module === 'injury' ? '工伤' : '劳动' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="totalAmount" label="合计（元）" width="132" align="right">
        <template slot-scope="s"><b>{{ money(s.row.totalAmount) }}</b></template>
      </el-table-column>
      <el-table-column prop="caseId" label="案件" width="88" align="center">
        <template slot-scope="s">#{{ s.row.caseId }}</template>
      </el-table-column>
      <el-table-column prop="engine" label="引擎" width="108">
        <template slot-scope="s"><span class="lv-muted">{{ s.row.engine }}</span></template>
      </el-table-column>
      <el-table-column prop="createTime" label="时间" width="146">
        <template slot-scope="s"><span class="lv-muted">{{ s.row.createTime }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center">
        <template slot-scope="s">
          <el-button type="text" @click="openDetail(s.row)">明细</el-button>
          <el-button type="text" @click="toDoc(s.row)">转文书</el-button>
          <el-button type="text" class="is-danger" @click="removeOne(s.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer :title="detail ? detail.title : '精算明细'" :visible.sync="drawer" direction="rtl" size="640px" append-to-body>
      <div v-loading="detailLoading" class="lv-calc-detail">
        <template v-if="result">
          <div class="lv-calc-total">
            <label>合计</label>
            <b>{{ money(result.total) }}</b>
            <em>{{ result.total_upper }}</em>
          </div>
          <div class="lv-calc-meta">
            <span>基数 {{ money(result.meta && result.meta.base_wage) }}</span>
            <span>封顶 {{ money(result.meta && result.meta.cap) }}</span>
            <span>托底 {{ money(result.meta && result.meta.floor) }}</span>
            <span>基金 {{ money(result.fund_total) }}</span>
            <span>单位 {{ money(result.employer_total) }}</span>
          </div>
          <el-table :data="result.items || []" size="mini" class="lv-dense-table" border>
            <el-table-column prop="label" label="项目" min-width="150" show-overflow-tooltip />
            <el-table-column prop="base" label="基数" width="96" align="right">
              <template slot-scope="s">{{ s.row.base ? money(s.row.base) : '—' }}</template>
            </el-table-column>
            <el-table-column prop="ratio" label="倍数" width="66" align="right">
              <template slot-scope="s">{{ s.row.ratio || '—' }}</template>
            </el-table-column>
            <el-table-column prop="amount" label="金额" width="110" align="right">
              <template slot-scope="s"><b>{{ money(s.row.amount) }}</b></template>
            </el-table-column>
            <el-table-column prop="basis" label="依据" min-width="200" show-overflow-tooltip />
          </el-table>
          <div v-if="result.warnings && result.warnings.length" class="lv-calc-warn">
            <div v-for="(w, i) in result.warnings" :key="i"><i class="el-icon-warning" /> {{ w }}</div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { listCalc, getCalc, delCalc, calcToDocument } from '@/api/lvheng/calc'

export default {
  name: 'LvCalcRecords',
  data() {
    return {
      loading: false,
      detailLoading: false,
      rows: [],
      onlyCurrent: true,
      query: { module: '' },
      drawer: false,
      detail: null,
      result: null
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    }
  },
  watch: {
    'caseStore.caseId'() {
      this.load()
    }
  },
  async mounted() {
    await this.caseStore.ensure()
    this.load()
  },
  methods: {
    money(v) {
      const n = Number(v)
      if (isNaN(n)) return '—'
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    load() {
      this.loading = true
      const params = {}
      if (this.onlyCurrent && this.caseStore.caseId) params.caseId = this.caseStore.caseId
      if (this.query.module) params.module = this.query.module
      listCalc(params)
        .then((res) => {
          this.rows = (res && res.rows) || []
        })
        .finally(() => {
          this.loading = false
        })
    },
    openDetail(row) {
      this.detail = row
      this.result = null
      this.drawer = true
      this.detailLoading = true
      getCalc(row.id)
        .then((res) => {
          const d = (res && res.data) || {}
          this.result = d.result || d
        })
        .catch(() => {})
        .finally(() => {
          this.detailLoading = false
        })
    },
    toDoc(row) {
      calcToDocument(row.id)
        .then((res) => {
          const d = (res && res.data) || {}
          this.$message.success('已生成计算清单文书（#' + (d.docId || '—') + '）')
        })
        .catch(() => {})
    },
    removeOne(row) {
      this.$confirm('删除精算记录「' + row.title + '」？', '确认', { type: 'warning' })
        .then(() => delCalc(row.id))
        .then(() => {
          this.$message.success('已删除')
          this.load()
        })
        .catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.is-danger {
  color: #c0392b;
}

.lv-calc-detail {
  padding: 10px 16px 24px;
}

.lv-calc-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 11.5px;
  color: #6b7480;
  padding: 6px 0 10px;
}

.lv-calc-warn {
  margin-top: 12px;
  padding: 8px 10px;
  background: #fdf6ec;
  border-radius: 3px;
  font-size: 11.5px;
  line-height: 1.8;
  color: #a06020;
}
</style>
