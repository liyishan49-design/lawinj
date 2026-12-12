<template>
  <div class="lv-page lv-dir">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">证据目录与质证意见</div>
        <div class="lv-page__sub">
          按案卷证据自动生成规范目录；质证意见可联动最高法实务答复库，一键导出带质证意见表的 Word
        </div>
        <div v-if="caseStore.hasCase" class="lv-page__case">
          当前案件：{{ caseStore.label }}<span v-if="caseStore.caseNo"> {{ caseStore.caseNo }}</span>
        </div>
      </div>
      <div class="lv-head-actions">
        <el-radio-group v-model="side" size="mini" @change="load">
          <el-radio-button label="our">我方证据</el-radio-button>
          <el-radio-button label="theirs">对方证据</el-radio-button>
        </el-radio-group>
        <el-button size="small" icon="el-icon-download" :disabled="!caseId || !rows.length" @click="exportWord">导出质证意见表</el-button>
        <el-button size="small" icon="el-icon-refresh" @click="load">刷新</el-button>
      </div>
    </div>

    <el-empty v-if="!caseId" description="请先在顶栏选择当前案件" :image-size="90" />

    <template v-else>
      <div class="lv-dir__bar">
        <span>共 <b>{{ rows.length }}</b> 份证据</span>
        <span class="lv-dir__stat">已具备质证意见 <b>{{ examinedCount }}</b> 份</span>
        <span class="lv-dir__stat">案号 {{ caseInfo.caseNo || '未立案' }}</span>
        <span class="lv-dir__stat">受理法院 {{ caseInfo.court || '—' }}</span>
      </div>

      <el-table
        :data="rows"
        size="mini"
        class="lv-dense-table"
        border
        row-key="id"
        :expand-row-keys="expanded"
        @expand-change="onExpand"
      >
        <el-table-column type="expand">
          <template slot-scope="s">
            <div class="lv-dir__exam">
              <div class="lv-dir__exam-head">
                <span class="lv-dir__exam-title">质证意见</span>
                <span class="lv-dir__exam-hint">立场 + 理由 + 依据，导出时按证据逐条列出</span>
              </div>
              <el-table :data="s.row.exams || []" size="mini" class="lv-dense-table" border>
                <el-table-column prop="stance" label="立场" width="90" />
                <el-table-column prop="argument" label="质证理由" min-width="280" show-overflow-tooltip />
                <el-table-column prop="basis" label="依据" min-width="180" show-overflow-tooltip />
                <el-table-column prop="kbArticle" label="答复条号" width="140" show-overflow-tooltip />
                <el-table-column label="操作" width="90">
                  <template slot-scope="x">
                    <el-button type="text" size="mini" @click="editExam(s.row, x.row)">编辑</el-button>
                    <el-button type="text" size="mini" @click="removeExam(s.row, x.row)">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>

              <div class="lv-dir__form">
                <div class="lv-dir__form-row">
                  <el-select v-model="examForm.stance" size="mini" style="width:110px">
                    <el-option label="认可" value="认可" />
                    <el-option label="部分认可" value="部分认可" />
                    <el-option label="不认可" value="不认可" />
                  </el-select>
                  <el-input
                    v-model="examForm.keyword"
                    size="mini"
                    placeholder="检索答复库（回车搜索），如：未签书面劳动合同"
                    style="width:260px"
                    @keyup.enter.native="searchKb(s.row)"
                  />
                  <el-button size="mini" :loading="kbLoading" @click="searchKb(s.row)">检索答复</el-button>
                  <el-select
                    v-model="examForm.kbId"
                    size="mini"
                    filterable
                    clearable
                    placeholder="选择引用的答复口径"
                    style="flex:1;min-width:220px"
                    @change="pickKb"
                  >
                    <el-option
                      v-for="k in kbOptions"
                      :key="k.id"
                      :label="(k.shortTitle || k.coreArticle || '') + (k.docNumber ? ' · ' + k.docNumber : '')"
                      :value="k.id"
                    />
                  </el-select>
                </div>
                <el-input
                  v-model="examForm.argument"
                  type="textarea"
                  :rows="3"
                  data-lv-editable
                  placeholder="质证理由，例如：该证据为复印件且无原件核对，真实性不予认可……"
                />
                <el-input v-model="examForm.basis" size="mini" placeholder="法律依据（可填条文名称与条号）" style="margin-top:6px" />
                <div class="lv-dir__form-actions">
                  <el-button type="primary" size="mini" @click="saveExamFor(s.row)">保存质证意见</el-button>
                  <el-button size="mini" @click="askKb(s.row)">查最高法实务答复</el-button>
                </div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="no" label="编号" width="86" />
        <el-table-column prop="name" label="证据名称" min-width="240" show-overflow-tooltip />
        <el-table-column prop="kind" label="种类" width="100" />
        <el-table-column prop="pages" label="页数" width="70" align="right" />
        <el-table-column prop="original" label="原件" width="80" />
        <el-table-column prop="purpose" label="证明目的" min-width="260" show-overflow-tooltip />
        <el-table-column label="质证" width="80" align="center">
          <template slot-scope="s">
            <el-tag v-if="(s.row.exams || []).length" size="mini" type="success" effect="plain">{{ s.row.exams.length }} 条</el-tag>
            <span v-else class="lv-dir__none">待质证</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template slot-scope="s">
            <el-button type="text" size="mini" @click="toggleExpand(s.row)">质证</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { evidenceDirectory, saveExam, delExam, kbSuggest, exportDirectoryWord } from '@/api/lvheng/examination'
import { saveBlob } from '@/lvheng/workbench/download'
import { resolveKbKeyword } from '@/lvheng/workbench/kb-open'
import editable from '@/lvheng/workbench/editable'

export default {
  name: 'LvEvidenceDirectory',
  mixins: [editable],
  data() {
    return {
      side: 'our',
      caseInfo: {},
      rows: [],
      expanded: [],
      examForm: { id: null, evidenceId: null, stance: '不认可', kbId: null, kbTitle: '', kbNo: '', kbArticle: '', argument: '', basis: '' },
      kbOptions: [],
      kbLoading: false
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    },
    caseId() {
      return useCurrentCaseStore().caseId
    },
    examinedCount() {
      return this.rows.filter(r => (r.exams || []).length > 0).length
    }
  },
  watch: {
    caseId(v) {
      if (v) this.load()
      else {
        this.rows = []
        this.caseInfo = {}
      }
    }
  },
  mounted() {
    if (this.caseId) this.load()
  },
  methods: {
    load() {
      if (!this.caseId) return
      evidenceDirectory(this.caseId, this.side).then(res => {
        const d = res.data || {}
        this.caseInfo = d.case || {}
        this.rows = (d.items || []).map((it, i) => {
          return Object.assign({}, it, { no: it.no || (this.side === 'our' ? '证据' + (it.seq || i + 1) : '被' + (it.seq || i + 1)) })
        })
      })
    },
    onExpand(row, expanded) {
      this.expanded = expanded.map(r => r.id)
      if (expanded.indexOf(row) >= 0) {
        this.resetExam(row)
      }
    },
    toggleExpand(row) {
      const i = this.expanded.indexOf(row.id)
      if (i >= 0) this.expanded.splice(i, 1)
      else {
        this.expanded.push(row.id)
        this.resetExam(row)
      }
    },
    resetExam(row) {
      const first = (row.exams || [])[0]
      this.kbOptions = []
      this.examForm = {
        id: first ? first.id : null,
        evidenceId: row.id,
        stance: first ? first.stance : '不认可',
        kbId: first ? first.kbId : null,
        kbTitle: first ? first.kbTitle : '',
        kbNo: first ? first.kbNo : '',
        kbArticle: first ? first.kbArticle : '',
        argument: first ? first.argument : '',
        basis: first ? first.basis : ''
      }
    },
    editExam(row, exam) {
      if (this.expanded.indexOf(row.id) < 0) this.expanded.push(row.id)
      this.examForm = {
        id: exam.id,
        evidenceId: row.id,
        stance: exam.stance || '不认可',
        kbId: exam.kbId,
        kbTitle: exam.kbTitle,
        kbNo: exam.kbNo,
        kbArticle: exam.kbArticle,
        argument: exam.argument || '',
        basis: exam.basis || ''
      }
      if (exam.kbId) this.loadKbOptions(exam.kbTitle || exam.kbArticle || '')
    },
    searchKb(row) {
      const kw = this.examForm.keyword || row.name || ''
      this.loadKbOptions(kw)
    },
    loadKbOptions(kw) {
      if (!kw) {
        this.$message.warning('请输入检索词')
        return
      }
      this.kbLoading = true
      kbSuggest({ keyword: kw, category: 'labor' })
        .then(res => {
          this.kbOptions = (res.data || []).slice(0, 12)
          if (!this.kbOptions.length) this.$message.info('未检索到相关答复，可直接手写质证理由')
        })
        .finally(() => {
          this.kbLoading = false
        })
    },
    pickKb(id) {
      const k = this.kbOptions.find(x => x.id === id)
      if (!k) return
      this.examForm.kbTitle = k.shortTitle || ''
      this.examForm.kbNo = k.docNumber || ''
      this.examForm.kbArticle = k.coreArticle || ''
      const text = (k.argumentText || k.gist || '').trim()
      if (text) {
        const prefix = this.examForm.argument ? this.examForm.argument + '\n' : ''
        this.examForm.argument = prefix + text.slice(0, 600)
      }
      if (!this.examForm.basis) {
        this.examForm.basis = (k.coreArticle || '') + (k.docNumber ? '（' + k.docNumber + '）' : '')
      }
    },
    saveExamFor(row) {
      const f = this.examForm
      if (!f.argument || !f.argument.trim()) {
        this.$message.warning('请填写质证理由')
        return
      }
      saveExam({
        id: f.id,
        caseId: this.caseId,
        evidenceId: row.id,
        side: this.side,
        stance: f.stance,
        kbId: f.kbId,
        kbTitle: f.kbTitle,
        kbNo: f.kbNo,
        kbArticle: f.kbArticle,
        argument: f.argument,
        basis: f.basis
      }).then(() => {
        this.$message.success('质证意见已保存')
        this.load()
      })
    },
    removeExam(row, exam) {
      this.$confirm('删除该条质证意见？', '提示', { type: 'warning' })
        .then(() => delExam(exam.id))
        .then(() => {
          this.$message.success('已删除')
          this.load()
        })
        .catch(() => {})
    },
    askKb(row) {
      const wb = useWorkbenchStore()
      const kw = this.examForm.keyword || (this.examForm.argument || '').slice(0, 20) || resolveKbKeyword()
      wb.openKb({ keyword: kw, origin: '证据质证：' + (row.name || '') })
    },
    exportWord() {
      exportDirectoryWord(this.caseId, this.side).then(blob => {
        saveBlob(blob, '证据目录及质证意见表.docx', this)
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-dir {
  &__bar {
    display: flex;
    align-items: baseline;
    gap: 18px;
    padding: 6px 0 8px;
    font-size: 12.5px;
    color: var(--lv-ink-3);
    b {
      color: var(--lv-seal);
      font-size: 14px;
    }
  }
  &__none {
    color: var(--lv-ink-4);
    font-size: 11.5px;
  }
  &__exam {
    padding: 8px 14px 12px 44px;
    background: var(--lv-surface-2);
  }
  &__exam-head {
    display: flex;
    align-items: baseline;
    gap: 10px;
    padding-bottom: 6px;
  }
  &__exam-title {
    font-size: 12.5px;
    font-weight: 600;
    color: var(--lv-ink);
  }
  &__exam-hint {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }
  &__form {
    padding-top: 8px;
  }
  &__form-row {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    padding-bottom: 6px;
  }
  &__form-actions {
    display: flex;
    gap: 8px;
    padding-top: 6px;
  }
}
</style>
