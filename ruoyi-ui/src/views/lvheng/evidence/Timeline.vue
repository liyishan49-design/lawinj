<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        案卷时间轴
        <span class="lv-page__sub">事实脉络 · 每个节点尽量挂上支撑证据</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-select v-model="query.kind" size="mini" style="width: 118px" placeholder="全部类型" clearable @change="load">
        <el-option v-for="(v, k) in KIND_LABEL" :key="k" :label="v" :value="k" />
      </el-select>
      <el-input v-model="query.keyword" size="mini" style="width: 220px" placeholder="标题 / 详情关键词" clearable prefix-icon="el-icon-search" @keyup.enter.native="load" @clear="load" />
      <el-button size="mini" icon="el-icon-plus" :disabled="!caseStore.hasCase" @click="openEdit()">新增事件</el-button>
      <span class="lv-toolbar__grow" />
      <span class="lv-muted">共 {{ rows.length }} 个节点 · 未关联证据 {{ orphanCount }} 个</span>
      <el-button size="mini" icon="el-icon-refresh" @click="load">刷新</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="mini"
      class="lv-dense-table lv-dense"
      height="100%"
      :row-class-name="rowClass"
      empty-text="还没有时间轴事件。按「入职 → 受伤 → 认定 → 鉴定 → 解除 → 仲裁」补全事实脉络"
    >
      <el-table-column prop="eventDate" label="日期" width="104">
        <template slot-scope="s">
          <span :class="{ 'lv-todo': !s.row.eventDate }">{{ s.row.eventDate || '待定' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="kind" label="类型" width="96" align="center">
        <template slot-scope="s">
          <el-tag size="mini" :type="kindTag(s.row.kind)">{{ KIND_LABEL[s.row.kind] || s.row.kind || '其他' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="事件" min-width="240" show-overflow-tooltip>
        <template slot-scope="s"><span class="lv-strong">{{ s.row.title }}</span></template>
      </el-table-column>
      <el-table-column prop="detail" label="详情" min-width="300" show-overflow-tooltip />
      <el-table-column prop="amount" label="金额" width="110" align="right">
        <template slot-scope="s">{{ s.row.amount ? money(s.row.amount) : '—' }}</template>
      </el-table-column>
      <el-table-column prop="evidenceName" label="支撑证据" width="180" show-overflow-tooltip>
        <template slot-scope="s">
          <span v-if="s.row.evidenceName">{{ s.row.evidenceName }}</span>
          <span v-else class="lv-todo">未关联</span>
        </template>
      </el-table-column>
      <el-table-column prop="verified" label="核实" width="56" align="center">
        <template slot-scope="s">
          <el-switch :value="s.row.verified === 1 || s.row.verified === '1'" @change="toggleVerify(s.row)" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="96" align="center">
        <template slot-scope="s">
          <el-button type="text" @click="openEdit(s.row)">编辑</el-button>
          <el-button type="text" class="is-danger" @click="removeOne(s.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog :title="form.id ? '编辑事件' : '新增事件'" :visible.sync="dialog" width="600px" append-to-body>
      <el-form ref="form" :model="form" label-width="88px" size="mini" class="lv-form-grid is-dialog">
        <el-form-item label="日期" :required="!!form.title">
          <el-date-picker v-model="form.eventDate" type="date" value-format="yyyy-MM-dd" placeholder="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.kind" filterable allow-create default-first-option style="width: 100%">
            <el-option v-for="(v, k) in KIND_LABEL" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="事件" required class="is-span2">
          <el-input v-model="form.title" placeholder="如：签订劳动合同 / 工伤认定决定作出" />
        </el-form-item>
        <el-form-item label="金额">
          <el-input v-model="form.amount" placeholder="可空，用于金额脉络" />
        </el-form-item>
        <el-form-item label="支撑证据">
          <el-select v-model="form.evidenceId" clearable filterable placeholder="可选" style="width: 100%">
            <el-option v-for="e in evidences" :key="e.id" :label="e.name" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="详情" class="is-span2">
          <el-input v-model="form.detail" type="textarea" :rows="3" placeholder="事实经过、数额、对方主张等" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="mini" @click="dialog = false">取消</el-button>
        <el-button size="mini" type="primary" :loading="saving" @click="submit">保存</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import {
  listTimeline,
  addTimeline,
  updateTimeline,
  delTimeline,
  verifyTimeline,
  listEvidence
} from '@/api/lvheng/evidence'

const KIND_LABEL = {
  entry: '入职',
  contract: '合同',
  wage: '工资',
  injury: '受伤',
  medical: '医疗',
  identify: '工伤认定',
  appraisal: '伤残鉴定',
  leave: '解除终止',
  arbitration: '仲裁',
  litigation: '诉讼',
  payment: '付款',
  other: '其他'
}

const KIND_TAG = {
  injury: 'danger',
  identify: 'warning',
  appraisal: 'warning',
  arbitration: 'primary',
  litigation: 'danger',
  leave: 'info',
  wage: 'success',
  payment: 'success'
}

function emptyForm() {
  return { id: null, eventDate: '', kind: 'other', title: '', detail: '', amount: '', evidenceId: null }
}

export default {
  name: 'LvEvidenceTimeline',
  data() {
    return {
      KIND_LABEL: KIND_LABEL,
      loading: false,
      saving: false,
      rows: [],
      evidences: [],
      query: { kind: '', keyword: '' },
      dialog: false,
      form: emptyForm()
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    },
    orphanCount() {
      return this.rows.filter((r) => !r.evidenceId).length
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
    kindTag(kind) {
      return KIND_TAG[kind] || ''
    },
    money(v) {
      const n = Number(v)
      if (isNaN(n)) return v
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    rowClass({ row }) {
      return !row.evidenceId ? 'is-unverified' : ''
    },
    load() {
      if (!this.caseStore.caseId) {
        this.rows = []
        return
      }
      this.loading = true
      const params = { caseId: this.caseStore.caseId }
      if (this.query.kind) params.kind = this.query.kind
      if (this.query.keyword) params.keyword = this.query.keyword
      listTimeline(params)
        .then((res) => {
          this.rows = (res && res.rows) || []
        })
        .finally(() => {
          this.loading = false
        })
      listEvidence({ caseId: this.caseStore.caseId })
        .then((res) => {
          this.evidences = (res && res.rows) || []
        })
        .catch(() => {})
    },
    openEdit(row) {
      if (!this.caseStore.hasCase) {
        this.$message.warning('请先在顶部选择当前案件')
        return
      }
      this.form = row ? Object.assign(emptyForm(), row) : emptyForm()
      this.dialog = true
    },
    submit() {
      if (!this.form.title) {
        this.$message.warning('请填写事件标题')
        return
      }
      this.saving = true
      const payload = Object.assign({}, this.form, { caseId: this.caseStore.caseId })
      const req = payload.id ? updateTimeline(payload) : addTimeline(payload)
      req
        .then(() => {
          this.$message.success('已保存')
          this.dialog = false
          this.load()
        })
        .catch(() => {})
        .finally(() => {
          this.saving = false
        })
    },
    toggleVerify(row) {
      const next = row.verified === 1 || row.verified === '1' ? 0 : 1
      verifyTimeline(row.id, next).then(() => {
        row.verified = next
      })
    },
    removeOne(row) {
      this.$confirm('删除事件「' + row.title + '」？', '确认', { type: 'warning' })
        .then(() => delTimeline(row.id))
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
</style>
