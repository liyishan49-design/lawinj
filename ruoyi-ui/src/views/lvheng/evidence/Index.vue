<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        证据链
        <span class="lv-page__sub">清单 · 证明目的 · 质证准备 · 缺口诊断</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-select v-model="query.side" size="mini" style="width: 92px" placeholder="全部" clearable @change="load" >
        <el-option label="全部" value="" />
        <el-option label="我方" value="our" />
        <el-option label="对方" value="theirs" />
      </el-select>
      <el-select v-model="query.verified" size="mini" style="width: 100px" placeholder="核实状态" clearable @change="load">
        <el-option label="已核实" :value="1" />
        <el-option label="未核实" :value="0" />
      </el-select>
      <el-input v-model="query.keyword" size="mini" style="width: 200px" placeholder="名称 / 证明目的 / 种类" clearable prefix-icon="el-icon-search" @keyup.enter.native="load" @clear="load" />
      <el-button size="mini" icon="el-icon-plus" :disabled="!caseStore.hasCase" @click="openEdit()">新增证据</el-button>
      <span class="lv-toolbar__grow" />
      <el-button size="mini" icon="el-icon-first-aid-kit" @click="diagnose">缺口诊断</el-button>
      <el-button size="mini" icon="el-icon-document" :disabled="!rows.length" @click="makeCatalog">生成证据目录</el-button>
      <el-button size="mini" type="danger" plain :disabled="!selection.length" @click="removeBatch">删除</el-button>
    </div>

    <div class="lv-split">
      <div class="lv-split__main">
        <el-table
          ref="table"
          v-loading="loading"
          :data="rows"
          size="mini"
          class="lv-dense-table lv-dense"
          height="100%"
          row-key="id"
          :row-class-name="rowClass"
          empty-text="本案还没有证据。点「新增证据」开始建清单，或到案卷文件里导入扫描件"
          @selection-change="onSelect"
        >
          <el-table-column type="selection" width="36" />
          <el-table-column prop="seq" label="#" width="42" align="center" />
          <el-table-column prop="name" label="证据名称" min-width="220" show-overflow-tooltip>
            <template slot-scope="s">
              <span class="lv-strong">{{ s.row.name }}</span>
              <i v-if="s.row.docId" class="el-icon-paperclip lv-clip" :title="s.row.docName || '已关联案卷文件'" />
            </template>
          </el-table-column>
          <el-table-column prop="kind" label="种类" width="76">
            <template slot-scope="s">{{ s.row.kind || '书证' }}</template>
          </el-table-column>
          <el-table-column prop="side" label="举证方" width="68" align="center">
            <template slot-scope="s">
              <el-tag size="mini" :type="s.row.side === 'theirs' ? 'info' : 'success'">
                {{ s.row.side === 'theirs' ? '对方' : '我方' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="pages" label="页码" width="62" align="center">
            <template slot-scope="s">{{ s.row.pages || (s.row.docPages ? '1-' + s.row.docPages : '—') }}</template>
          </el-table-column>
          <el-table-column prop="original" label="原件" width="62" align="center">
            <template slot-scope="s">{{ s.row.original || '复印件' }}</template>
          </el-table-column>
          <el-table-column prop="purpose" label="证明目的" min-width="220" show-overflow-tooltip>
            <template slot-scope="s">
              <span v-if="s.row.purpose">{{ s.row.purpose }}</span>
              <span v-else class="lv-todo">待补</span>
            </template>
          </el-table-column>
          <el-table-column prop="crossExam" label="质证意见" min-width="160" show-overflow-tooltip>
            <template slot-scope="s">
              <span v-if="s.row.crossExam">{{ s.row.crossExam }}</span>
              <span v-else class="lv-todo">未准备</span>
            </template>
          </el-table-column>
          <el-table-column prop="verified" label="核实" width="56" align="center">
            <template slot-scope="s">
              <el-switch :value="s.row.verified === 1 || s.row.verified === '1'" @change="toggleVerify(s.row)" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="132" align="center">
            <template slot-scope="s">
              <el-button type="text" @click="openEdit(s.row)">编辑</el-button>
              <el-button type="text" :disabled="s.$index === 0" @click="moveUp(s.$index)">上移</el-button>
              <el-button type="text" class="is-danger" @click="removeOne(s.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="lv-split__aside" v-if="gap">
        <div class="lv-insight">
          <div class="lv-insight__head">
            <span>证据链健康度</span>
            <b :class="scoreClass">{{ gap.score }}</b>
          </div>
          <div class="lv-insight__sum">{{ gap.summary }}</div>
          <div class="lv-insight__kv">
            <span>证据 {{ gap.evidenceCount }} 条</span>
            <span>要件命中 {{ gap.matchedCount }}/{{ gap.requiredCount }}</span>
            <span>已核实 {{ gap.verified || 0 }}</span>
            <span>时间轴 {{ gap.timelineEvents || 0 }} 事件</span>
          </div>

          <div class="lv-insight__sec" v-if="gap.missing && gap.missing.length">
            <label>缺件（{{ gap.missing.length }}）</label>
            <div v-for="m in gap.missing" :key="m.key" class="lv-insight__item">
              <i class="el-icon-warning" :class="m.severity === 'high' ? 'is-high' : 'is-mid'" />
              <div>
                <div class="lv-insight__t">{{ m.label }}<em v-if="m.severity === 'high'">关键</em></div>
                <div class="lv-insight__d">{{ m.suggestion }}</div>
              </div>
            </div>
          </div>

          <div class="lv-insight__sec" v-if="gap.issues && gap.issues.length">
            <label>待完善（{{ gap.issues.length }}）</label>
            <div v-for="(it, i) in gap.issues.slice(0, 12)" :key="i" class="lv-insight__item">
              <i class="el-icon-info is-mid" />
              <div>
                <div class="lv-insight__t">{{ it.name }} · {{ it.message }}</div>
                <div class="lv-insight__d">{{ it.suggestion }}</div>
              </div>
            </div>
          </div>

          <div v-if="!gap.missing.length && !gap.issues.length" class="lv-insight__ok">
            <i class="el-icon-success" /> 清单要件齐备，可导出证据目录
          </div>
        </div>
      </div>
    </div>

    <el-dialog title="证据目录（可编辑 · 可插答复）" :visible.sync="catalogOpen" width="760px" append-to-body custom-class="lv-catalog-dialog">
      <div class="lv-editor-askbar">
        <span class="lv-editor-askbar__hint">
          {{ catalogDocId ? '已自动存档为文书 #' + catalogDocId : '未存档' }} · 可直接编辑或从右侧插答复
        </span>
        <el-button size="mini" type="text" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
      </div>
      <el-input
        v-model="catalogText"
        type="textarea"
        :rows="18"
        data-lv-editable
        class="lv-catalog-edit"
        placeholder="证据目录正文"
      />
      <div slot="footer">
        <el-button size="small" @click="catalogOpen = false">关 闭</el-button>
        <el-button size="small" type="primary" icon="el-icon-document-copy" @click="copyCatalog">复制目录</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="form.id ? '编辑证据' : '新增证据'" :visible.sync="dialog" width="640px" append-to-body>
      <el-form ref="form" :model="form" label-width="88px" size="mini" class="lv-form-grid is-dialog">
        <el-form-item label="证据名称" required class="is-span2">
          <el-input v-model="form.name" placeholder="如：工伤认定决定书" />
        </el-form-item>
        <el-form-item label="种类">
          <el-select v-model="form.kind" filterable allow-create default-first-option style="width: 100%">
            <el-option v-for="k in kinds" :key="k" :label="k" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="举证方">
          <el-select v-model="form.side" style="width: 100%">
            <el-option label="我方" value="our" />
            <el-option label="对方" value="theirs" />
          </el-select>
        </el-form-item>
        <el-form-item label="页码 / 原件">
          <div class="lv-inline">
            <el-input v-model="form.pages" placeholder="如 1-3" style="width: 90px" />
            <el-select v-model="form.original" style="width: 96px">
              <el-option label="原件" value="原件" />
              <el-option label="复印件" value="复印件" />
              <el-option label="电子件" value="电子件" />
            </el-select>
          </div>
        </el-form-item>
        <el-form-item label="关联文件">
          <el-select v-model="form.docId" clearable filterable placeholder="可选：案卷文件" style="width: 100%">
            <el-option v-for="f in files" :key="f.id" :label="f.name" :value="f.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="证明目的" class="is-span2">
          <el-input v-model="form.purpose" type="textarea" :rows="2" placeholder="证明劳动关系存续 / 证明工资标准 6000 元" />
        </el-form-item>
        <el-form-item label="质证意见" class="is-span2">
          <el-input v-model="form.crossExam" type="textarea" :rows="2" placeholder="预判对方质证并写应对" />
        </el-form-item>
        <el-form-item label="瑕疵说明" class="is-span2">
          <el-input v-model="form.deficiency" type="textarea" :rows="2" placeholder="如为复印件、无原件核对、来源存疑" />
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
  listEvidence,
  addEvidence,
  updateEvidence,
  delEvidence,
  reorderEvidence,
  verifyEvidence,
  evidenceGaps,
  listCaseFiles
} from '@/api/lvheng/evidence'
import { generateEvidenceCatalog } from '@/api/lvheng/docgen'
import { copyText } from '@/lvheng/utils'
import { openKbWithContext } from '@/lvheng/workbench/kb-open'
import editableMixin from '@/lvheng/workbench/editable'

function emptyForm() {
  return {
    id: null,
    name: '',
    kind: '书证',
    side: 'our',
    pages: '',
    original: '复印件',
    purpose: '',
    crossExam: '',
    deficiency: '',
    docId: null
  }
}

export default {
  mixins: [editableMixin],
  name: 'LvEvidenceIndex',
  data() {
    return {
      catalogOpen: false,
      catalogText: '',
      catalogDocId: null,
      loading: false,
      saving: false,
      rows: [],
      files: [],
      kinds: ['书证', '物证', '视听资料', '电子数据', '证人证言', '鉴定意见', '勘验笔录', '当事人陈述'],
      query: { side: '', verified: '', keyword: '' },
      gap: null,
      selection: [],
      dialog: false,
      form: emptyForm()
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    },
    scoreClass() {
      if (!this.gap) return ''
      return this.gap.score >= 80 ? 'is-good' : this.gap.score >= 60 ? 'is-mid' : 'is-bad'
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
    askKb() {
      openKbWithContext('证据目录')
    },
    copyCatalog() {
      copyText(this.catalogText || '').then((ok) => {
        if (ok) this.$message.success('已复制证据目录')
      })
    },
    rowClass({ row }) {
      const ok = row.verified === 1 || row.verified === '1'
      return ok ? '' : 'is-unverified'
    },
    load() {
      if (!this.caseStore.caseId) {
        this.rows = []
        this.gap = null
        return
      }
      this.loading = true
      const params = { caseId: this.caseStore.caseId }
      if (this.query.side) params.side = this.query.side
      if (this.query.verified !== '' && this.query.verified !== null) params.verified = this.query.verified
      if (this.query.keyword) params.keyword = this.query.keyword
      listEvidence(params)
        .then((res) => {
          this.rows = (res && res.rows) || []
        })
        .finally(() => {
          this.loading = false
        })
      listCaseFiles({ caseId: this.caseStore.caseId })
        .then((res) => {
          this.files = (res && res.rows) || []
        })
        .catch(() => {})
      this.loadGaps()
    },
    loadGaps() {
      evidenceGaps(this.caseStore.caseId)
        .then((res) => {
          this.gap = (res && res.data) || null
        })
        .catch(() => {
          this.gap = null
        })
    },
    diagnose() {
      if (!this.caseStore.caseId) return
      this.loadGaps()
      this.$message.success('已重新诊断证据缺口')
    },
    onSelect(rows) {
      this.selection = rows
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
      if (!this.form.name) {
        this.$message.warning('请填写证据名称')
        return
      }
      this.saving = true
      const payload = Object.assign({}, this.form, { caseId: this.caseStore.caseId })
      const req = payload.id ? updateEvidence(payload) : addEvidence(payload)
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
      verifyEvidence(row.id, next).then(() => {
        row.verified = next
        this.loadGaps()
      })
    },
    moveUp(index) {
      if (index <= 0) return
      const list = this.rows.slice()
      const tmp = list[index - 1]
      list[index - 1] = list[index]
      list[index] = tmp
      const ids = list.map((r) => r.id)
      reorderEvidence({ caseId: this.caseStore.caseId, ids: ids }).then(() => {
        this.rows = list.map((r, i) => Object.assign({}, r, { seq: i + 1 }))
        this.$message.success('顺序已保存')
      })
    },
    removeOne(row) {
      this.$confirm('删除证据「' + row.name + '」？', '确认', { type: 'warning' })
        .then(() => delEvidence(row.id))
        .then(() => {
          this.$message.success('已删除')
          this.load()
        })
        .catch(() => {})
    },
    removeBatch() {
      const ids = this.selection.map((r) => r.id)
      this.$confirm('删除选中的 ' + ids.length + ' 条证据？', '确认', { type: 'warning' })
        .then(() => delEvidence(ids.join(',')))
        .then(() => {
          this.$message.success('已删除')
          this.load()
        })
        .catch(() => {})
    },
    makeCatalog() {
      generateEvidenceCatalog({ caseId: this.caseStore.caseId, side: this.query.side || 'our' })
        .then((res) => {
          const doc = (res && res.data) || {}
          this.catalogDocId = doc.id || null
          this.catalogText = doc.content || doc.text || ''
          this.catalogOpen = true
        })
        .catch(() => {})
    },
    escape(text) {
      return String(text).replace(/[&<>]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;' }[c]))
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-clip {
  margin-left: 4px;
  color: #9aa3af;
  font-size: 12px;
}

.lv-todo {
  color: #c0392b;
  font-size: 11.5px;
}

.is-danger {
  color: #c0392b;
}

.lv-inline {
  display: flex;
  gap: 6px;
}
</style>
