<template>
  <div class="lv-page lv-clause">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">标准条款库</div>
        <div class="lv-page__sub">内置 24 条常用示范条款；可套用到具体合同并导出带原生 Word 批注与修订痕迹的审查版</div>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-plus" @click="openEdit(null)">新增条款</el-button>
        <el-button size="small" icon="el-icon-magic-stick" :disabled="!selection.length" @click="openApply">套用并导出批注版</el-button>
      </div>
    </div>

    <div class="lv-clause__layout">
      <div class="lv-clause__cats">
        <div
          v-for="c in categories"
          :key="c.name"
          class="lv-clause__cat"
          :class="{ 'is-active': query.category === c.name }"
          @click="pickCategory(c.name)"
        >
          <span class="lv-clause__cat-name">{{ c.name }}</span>
          <span class="lv-clause__cat-count">{{ c.count }}</span>
        </div>
        <div class="lv-clause__cat" :class="{ 'is-active': !query.category }" @click="pickCategory('')">
          <span class="lv-clause__cat-name">全部条款</span>
          <span class="lv-clause__cat-count">{{ total }}</span>
        </div>
      </div>

      <div class="lv-clause__main">
        <div class="lv-clause__bar">
          <el-input v-model="query.keyword" size="mini" placeholder="搜索标题/正文/标签" clearable style="width:220px" @keyup.enter.native="load" />
          <el-select v-model="query.riskLevel" size="mini" clearable placeholder="风险" style="width:110px" @change="load">
            <el-option label="低" value="低" />
            <el-option label="中" value="中" />
            <el-option label="高" value="高" />
          </el-select>
          <el-select v-model="query.favourable" size="mini" clearable placeholder="倾向" style="width:110px" @change="load">
            <el-option label="甲方" value="甲方" />
            <el-option label="乙方" value="乙方" />
            <el-option label="中立" value="中立" />
          </el-select>
          <el-button size="mini" icon="el-icon-search" @click="load">检索</el-button>
          <span class="lv-clause__hint">已选 {{ selection.length }} 条</span>
        </div>

        <el-table
          ref="table"
          :data="list"
          size="mini"
          class="lv-dense-table"
          border
          height="calc(100% - 40px)"
          @selection-change="onSelect"
          @row-click="openDetail"
        >
          <el-table-column type="selection" width="42" />
          <el-table-column prop="title" label="条款标题" min-width="180" show-overflow-tooltip />
          <el-table-column prop="category" label="分类" width="110" />
          <el-table-column label="风险" width="72" align="center">
            <template slot-scope="s">
              <el-tag :type="riskTag(s.row.riskLevel)" size="mini" effect="plain">{{ s.row.riskLevel }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="favourable" label="倾向" width="72" align="center" />
          <el-table-column prop="content" label="条款正文" min-width="360" show-overflow-tooltip />
          <el-table-column prop="tags" label="标签" width="140" show-overflow-tooltip />
          <el-table-column label="操作" width="110" fixed="right">
            <template slot-scope="s">
              <el-button type="text" size="mini" @click.stop="openEdit(s.row)">编辑</el-button>
              <el-button type="text" size="mini" @click.stop="remove(s.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 编辑条款 -->
    <el-dialog :visible.sync="editOpen" title="标准条款" width="720px" append-to-body class="lv-clause-dialog">
      <el-form label-width="80px" size="small">
        <el-form-item label="标题"><el-input v-model="form.title" placeholder="如：逾期付款违约金" /></el-form-item>
        <div class="lv-form-grid lv-form-grid--3">
          <el-form-item label="分类">
            <el-select v-model="form.category" style="width:100%" filterable allow-create>
              <el-option v-for="c in categories" :key="c.name" :label="c.name" :value="c.name" />
            </el-select>
          </el-form-item>
          <el-form-item label="风险">
            <el-select v-model="form.riskLevel" style="width:100%">
              <el-option label="低" value="低" />
              <el-option label="中" value="中" />
              <el-option label="高" value="高" />
            </el-select>
          </el-form-item>
          <el-form-item label="倾向">
            <el-select v-model="form.favourable" style="width:100%">
              <el-option label="甲方" value="甲方" />
              <el-option label="乙方" value="乙方" />
              <el-option label="中立" value="中立" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="正文">
          <el-input v-model="form.content" type="textarea" :rows="10" data-lv-editable />
        </el-form-item>
        <div class="lv-form-grid lv-form-grid--2">
          <el-form-item label="标签"><el-input v-model="form.tags" placeholder="逗号分隔" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="form.note" placeholder="适用场景说明" /></el-form-item>
        </div>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="editOpen = false">取消</el-button>
        <el-button size="small" @click="askKbForm">查最高法实务答复</el-button>
        <el-button type="primary" size="small" @click="saveForm">保存</el-button>
      </div>
    </el-dialog>

    <!-- 套用导出 -->
    <el-dialog :visible.sync="applyOpen" title="套用条款并导出 Word 批注修订版" width="820px" append-to-body class="lv-clause-dialog">
      <div class="lv-clause__apply">
        <div class="lv-clause__apply-head">
          <span>将已选 <b>{{ selection.length }}</b> 条条款作为审查意见，导出为带原生批注与修订痕迹的 .docx</span>
        </div>
        <el-form label-width="80px" size="small">
          <el-form-item label="文书标题">
            <el-input v-model="applyForm.title" placeholder="合同条款审查意见（批注修订版）" />
          </el-form-item>
          <el-form-item label="合同正文">
            <el-input
              v-model="applyForm.contractText"
              type="textarea"
              :rows="12"
              data-lv-editable
              placeholder="粘贴合同全文：命中条款的行会插入批注锚点，并在其后生成修订建议"
            />
          </el-form-item>
        </el-form>
        <div class="lv-clause__apply-actions">
          <el-button size="small" @click="askKbApply">查最高法实务答复</el-button>
          <el-button type="primary" size="small" :loading="exporting" @click="doExport">生成并下载 .docx</el-button>
        </div>
      </div>
    </el-dialog>

    <!-- 详情 -->
    <el-dialog :visible.sync="detailOpen" :title="detail.title || '条款详情'" width="720px" append-to-body class="lv-clause-dialog">
      <div class="lv-clause__detail-meta">
        <el-tag size="mini" effect="plain">{{ detail.category }}</el-tag>
        <el-tag size="mini" :type="riskTag(detail.riskLevel)" effect="plain">风险 {{ detail.riskLevel }}</el-tag>
        <el-tag size="mini" effect="plain">倾向 {{ detail.favourable }}</el-tag>
        <span v-if="detail.tags" class="lv-clause__detail-tags">{{ detail.tags }}</span>
      </div>
      <div class="lv-clause__detail-body">{{ detail.content }}</div>
      <div v-if="detail.note" class="lv-clause__detail-note">{{ detail.note }}</div>
      <div slot="footer">
        <el-button size="small" @click="detailOpen = false">关闭</el-button>
        <el-button size="small" @click="openEdit(detail)">编辑</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { clauseList, clauseCategories, saveClause, delClause, exportAnnotatedDocx } from '@/api/lvheng/clause'
import { saveBlob } from '@/lvheng/workbench/download'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import editable from '@/lvheng/workbench/editable'

const EMPTY = { id: null, title: '', category: '合同主体', content: '', tags: '', riskLevel: '中', favourable: '中立', note: '' }

export default {
  name: 'LvClauseLibrary',
  mixins: [editable],
  data() {
    return {
      list: [],
      total: 0,
      categories: [],
      query: { category: '', keyword: '', riskLevel: '', favourable: '' },
      selection: [],
      editOpen: false,
      form: Object.assign({}, EMPTY),
      applyOpen: false,
      applyForm: { title: '', contractText: '' },
      exporting: false,
      detailOpen: false,
      detail: {}
    }
  },
  mounted() {
    this.load()
    this.loadCategories()
  },
  methods: {
    riskTag(r) {
      return r === '高' ? 'danger' : r === '低' ? 'success' : 'warning'
    },
    load() {
      clauseList(this.query).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
      })
    },
    loadCategories() {
      clauseCategories().then(res => {
        const d = res.data || {}
        this.categories = d.categories || []
        this.total = d.total || 0
      })
    },
    pickCategory(name) {
      this.query.category = name || ''
      this.load()
    },
    onSelect(rows) {
      this.selection = rows || []
    },
    openDetail(row) {
      this.detail = row
      this.detailOpen = true
    },
    openEdit(row) {
      this.form = row ? Object.assign({}, EMPTY, row) : Object.assign({}, EMPTY)
      this.editOpen = true
    },
    saveForm() {
      if (!this.form.title || !this.form.content) {
        this.$message.warning('请填写标题与正文')
        return
      }
      saveClause(this.form).then(() => {
        this.$message.success('已保存')
        this.editOpen = false
        this.load()
        this.loadCategories()
      })
    },
    remove(row) {
      this.$confirm('删除该条款？（内置条款不可删除）', '提示', { type: 'warning' })
        .then(() => delClause(row.id))
        .then(res => {
          this.$message.success(res.msg || '已删除')
          this.load()
          this.loadCategories()
        })
        .catch(() => {})
    },
    openApply() {
      this.applyForm.title = this.applyForm.title || '合同条款审查意见（批注修订版）'
      this.applyOpen = true
    },
    doExport() {
      this.exporting = true
      exportAnnotatedDocx({
        title: this.applyForm.title,
        contractText: this.applyForm.contractText,
        ids: this.selection.map(r => r.id)
      })
        .then(blob => {
          if (saveBlob(blob, (this.applyForm.title || '条款审查意见') + '.docx', this)) {
            this.$message.success('已生成 Word 批注修订版')
            this.applyOpen = false
          }
        })
        .catch(err => this.$message.error(err && err.msg ? err.msg : '导出失败'))
        .finally(() => {
          this.exporting = false
        })
    },
    askKbForm() {
      useWorkbenchStore().openKb({ keyword: this.form.title || this.form.category, origin: '标准条款：' + (this.form.title || '') })
    },
    askKbApply() {
      useWorkbenchStore().openKb({ keyword: this.applyForm.contractText ? this.applyForm.contractText.slice(0, 12) : (this.selection[0] || {}).title, origin: '合同条款导出' })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-clause {
  display: flex;
  flex-direction: column;
  min-height: 0;

  &__layout {
    display: flex;
    gap: 14px;
    flex: 1;
    min-height: 0;
  }
  &__cats {
    width: 168px;
    flex: 0 0 auto;
    border-right: 1px solid var(--lv-line);
    padding-right: 8px;
    overflow-y: auto;
  }
  &__cat {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 30px;
    padding: 0 10px;
    border-radius: var(--lv-r-sm);
    font-size: 12.5px;
    color: var(--lv-ink-2);
    cursor: pointer;
    &:hover {
      background: var(--lv-surface-2);
    }
    &.is-active {
      background: rgba(166, 58, 43, 0.08);
      color: var(--lv-seal);
      font-weight: 600;
    }
  }
  &__cat-count {
    font-size: 11px;
    color: var(--lv-ink-4);
  }
  &__main {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    min-height: 520px;
  }
  &__bar {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    padding-bottom: 8px;
  }
  &__hint {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }
  &__detail-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    padding-bottom: 8px;
  }
  &__detail-tags {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }
  &__detail-body {
    font-family: var(--lv-serif);
    font-size: 13.5px;
    line-height: 1.95;
    color: var(--lv-ink);
    white-space: pre-wrap;
    padding: 8px 12px;
    background: var(--lv-surface-2);
    border-radius: var(--lv-r-sm);
    max-height: 420px;
    overflow-y: auto;
  }
  &__detail-note {
    padding-top: 8px;
    font-size: 12px;
    color: var(--lv-ink-4);
  }
  &__apply-head {
    padding-bottom: 8px;
    font-size: 12.5px;
    color: var(--lv-ink-3);
    b {
      color: var(--lv-seal);
    }
  }
  &__apply-actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }
}
</style>
