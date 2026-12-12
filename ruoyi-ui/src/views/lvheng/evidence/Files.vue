<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        案卷文件
        <span class="lv-page__sub">原件归档 · 页级文本 · OCR 状态（Python 侧车解析）</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-input v-model="keyword" size="mini" style="width: 220px" placeholder="文件名关键词" clearable prefix-icon="el-icon-search" @keyup.enter.native="load" @clear="load" />
      <el-select v-model="uploadKind" size="mini" style="width: 118px" placeholder="归档类别">
        <el-option v-for="k in kinds" :key="k" :label="k" :value="k" />
      </el-select>
      <el-upload
        action="#"
        :http-request="doUpload"
        :show-file-list="false"
        :disabled="!caseStore.hasCase"
        multiple
      >
        <el-button size="mini" type="primary" icon="el-icon-upload2" :disabled="!caseStore.hasCase" :loading="uploading">上传归档</el-button>
      </el-upload>
      <span class="lv-toolbar__grow" />
      <span class="lv-muted">共 {{ rows.length }} 个文件 · 已解析 {{ parsedCount }} 个</span>
      <el-button size="mini" class="lv-ai-btn" icon="el-icon-magic-stick" :disabled="!caseStore.hasCase || !rows.length" @click="openAiFill">AI 提取回填台账</el-button>
      <el-button size="mini" icon="el-icon-refresh" @click="load">刷新</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="mini"
      class="lv-dense-table lv-dense"
      height="100%"
      empty-text="还没有归档文件。上传判决书、认定书、鉴定意见、银行流水等原件"
    >
      <el-table-column prop="name" label="文件名" min-width="300" show-overflow-tooltip>
        <template slot-scope="s">
          <span class="lv-strong">{{ s.row.name }}</span>
          <span class="lv-muted" style="margin-left: 6px">{{ (s.row.ext || '').replace('.', '').toUpperCase() }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="kind" label="类别" width="96">
        <template slot-scope="s">{{ s.row.kind || '未分类' }}</template>
      </el-table-column>
      <el-table-column prop="pagesCount" label="页数" width="60" align="center">
        <template slot-scope="s">{{ s.row.pagesCount || '—' }}</template>
      </el-table-column>
      <el-table-column prop="ocrStatus" label="解析" width="86" align="center">
        <template slot-scope="s">
          <el-tag size="mini" :type="ocrTag(s.row.ocrStatus)">{{ ocrLabel(s.row.ocrStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="size" label="大小" width="84" align="right">
        <template slot-scope="s">{{ humanSize(s.row.size) }}</template>
      </el-table-column>
      <el-table-column prop="note" label="备注" min-width="160" show-overflow-tooltip />
      <el-table-column prop="createTime" label="归档时间" width="146">
        <template slot-scope="s"><span class="lv-muted">{{ s.row.createTime }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="172" align="center">
        <template slot-scope="s">
          <el-button type="text" :loading="s.row._ocr" :disabled="!ocrReady" @click="parseOcr(s.row)">解析</el-button>
          <el-button type="text" @click="openPages(s.row)">页文本</el-button>
          <el-button type="text" class="is-danger" @click="removeOne(s.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer :title="current ? current.name + ' · 页级文本' : '页级文本'" :visible.sync="drawer" direction="rtl" size="620px" append-to-body>
      <div v-loading="pageLoading" class="lv-pages">
        <div v-if="pages.length === 0" class="lv-muted" style="padding: 16px">
          暂无页级数据。点该行「解析」调用 Python 侧车（PyMuPDF + RapidOCR）拆页并识别文字。
        </div>
        <div v-for="p in pages" :key="p.id" class="lv-pages__item">
          <div class="lv-pages__head">
            <b>第 {{ p.pageNo }} 页</b>
            <span class="lv-muted">{{ p.ocr ? '已 OCR' : '原文' }} · {{ p.width || '?' }}×{{ p.height || '?' }}</span>
          </div>
          <pre class="lv-pages__text">{{ p.text || '（本页无文本层）' }}</pre>
        </div>
      </div>
    </el-drawer>
    <case-extract-dialog
      :visible.sync="aiVisible"
      mode="fill"
      :case-id="caseStore.caseId"
      :current="currentCase"
      :file-ids="aiFileIds"
      @applied="onAiApplied"
    />
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { listCaseFiles, uploadCaseFile, delCaseFile, caseFilePages, ocrCaseFile, caseFileOcrStatus } from '@/api/lvheng/evidence'
import CaseExtractDialog from '@/views/lvheng/case/CaseExtractDialog'

const OCR_LABEL = { none: '未解析', pending: '排队中', done: '已解析', failed: '失败' }
const OCR_TAG = { none: 'info', pending: 'warning', done: 'success', failed: 'danger' }

export default {
  components: { CaseExtractDialog },
  name: 'LvEvidenceFiles',
  data() {
    return {
      loading: false,
      uploading: false,
      aiVisible: false,
      aiFileIds: [],
      currentCase: {},
      // 后端若还没部署带 /lv/file/{id}/ocr 的版本，按钮置灰，避免点了 404
      ocrReady: true,
      pageLoading: false,
      rows: [],
      keyword: '',
      uploadKind: '书证',
      kinds: ['书证', '物证', '视听资料', '电子数据', '鉴定意见', '银行流水', '裁判文书', '其他'],
      drawer: false,
      current: null,
      pages: []
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    },
    parsedCount() {
      return this.rows.filter((r) => r.ocrStatus === 'done').length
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
    this.checkOcrStatus()
  },
  methods: {
    ocrLabel(s) {
      return OCR_LABEL[s] || s || '未解析'
    },
    ocrTag(s) {
      return OCR_TAG[s] || 'info'
    },
    humanSize(v) {
      const n = Number(v)
      if (!n) return '—'
      if (n < 1024) return n + ' B'
      if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
      return (n / 1024 / 1024).toFixed(1) + ' MB'
    },
    openAiFill() {
      this.aiFileIds = this.rows.map(r => r.id).filter(Boolean)
      if (!this.aiFileIds.length) {
        this.$message.warning('当前案件还没有案卷文件')
        return
      }
      this.currentCase = {
        caseName: this.caseStore.caseName,
        caseNo: this.caseStore.caseNo,
        caseType: this.caseStore.caseType,
        caseTypeCode: this.caseStore.caseType,
        court: this.caseStore.court || '',
        amount: this.caseStore.amount
      }
      this.aiVisible = true
    },
    onAiApplied() {
      this.$emit('changed')
      this.$message.success('已回填到案件台账，可在案件台账中查看最新内容')
    },
    load() {
      if (!this.caseStore.caseId) {
        this.rows = []
        return
      }
      this.loading = true
      const params = { caseId: this.caseStore.caseId }
      if (this.keyword) params.keyword = this.keyword
      listCaseFiles(params)
        .then((res) => {
          this.rows = (res && res.rows) || []
        })
        .finally(() => {
          this.loading = false
        })
    },
    doUpload(option) {
      if (!this.caseStore.caseId) return
      const fd = new FormData()
      fd.append('file', option.file)
      fd.append('caseId', this.caseStore.caseId)
      fd.append('kind', this.uploadKind || '书证')
      fd.append('note', '')
      this.uploading = true
      uploadCaseFile(fd)
        .then((res) => {
          const d = (res && res.data) || {}
          this.$message.success('已归档：' + (d.name || option.file.name))
          this.load()
        })
        .catch(() => {})
        .finally(() => {
          this.uploading = false
        })
    },
    // 调 Python 侧车解析（RapidOCR + PyMuPDF）：PDF 先取文字层，不足的页再 OCR
    parseOcr(row) {
      this.$set(row, '_ocr', true)
      ocrCaseFile(row.id)
        .then((res) => {
          const d = (res && res.data) || {}
          this.$message.success(
            '解析完成：' + (d.pagesCount || 0) + ' 页（OCR ' + (d.ocrPages || 0) + ' 页）'
          )
          this.load()
          this.openPages(row)
        })
        .catch((e) => {
          const msg = (e && e.message) || '解析失败，请确认 OCR 侧车已启动（启动律衡.cmd 会一并拉起）'
          this.$alert(msg, 'OCR 未完成', { type: 'warning' })
        })
        .finally(() => this.$set(row, '_ocr', false))
    },
    checkOcrStatus() {
      caseFileOcrStatus()
        .then((res) => {
          const d = (res && res.data) || {}
          this.ocrReady = d.available !== false
        })
        .catch(() => {
          this.ocrReady = false
        })
    },
    openPages(row) {
      this.current = row
      this.drawer = true
      this.pageLoading = true
      this.pages = []
      caseFilePages(row.id)
        .then((res) => {
          const d = (res && res.data) || {}
          this.pages = d.pages || []
        })
        .catch(() => {})
        .finally(() => {
          this.pageLoading = false
        })
    },
    removeOne(row) {
      this.$confirm('删除归档记录「' + row.name + '」？（仅移除记录，磁盘原件保留）', '确认', { type: 'warning' })
        .then(() => delCaseFile(row.id))
        .then(() => {
          this.$message.success('已删除记录')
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

.lv-pages {
  padding: 8px 14px 24px;

  &__item {
    border-bottom: 1px solid #eef1f4;
    padding: 8px 0;
  }

  &__head {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    color: #5b6572;
    margin-bottom: 4px;
  }

  &__text {
    margin: 0;
    font-size: 12.5px;
    line-height: 1.8;
    white-space: pre-wrap;
    color: #39424e;
    max-height: 46vh;
    overflow: auto;
  }
}
</style>
