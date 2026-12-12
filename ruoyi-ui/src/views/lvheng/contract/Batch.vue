<template>
  <div class="lv-page lv-batch-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">批量审查 <em>BATCH REVIEW</em></h2>
        <p class="lv-page-sub">一次拖进多份合同，逐份跑规则库，评分与高危、缺失一表看完；文件只在本地解析，不上传服务器。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" :disabled="running" @click="openHistory">
          <i class="el-icon-time" /> 历史任务
        </el-button>
        <el-button size="small" :disabled="!records.length" @click="exportReport">
          <i class="el-icon-download" /> 导出汇总 Word
        </el-button>
        <el-button size="small" :disabled="running || (!pending.length && !records.length)" @click="clearAll">
          <i class="el-icon-delete" /> 清空
        </el-button>
        <el-button
          size="small"
          type="primary"
          :disabled="running || !pending.length"
          @click="runBatch"
        >
          {{ running ? '正在审查…' : '开始批量审查' }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">待审文件</div>
        <div class="lv-stat-value is-seal">{{ pending.length }}</div>
        <div class="lv-stat-foot">拖进或点选 .docx / .txt</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已出结果</div>
        <div class="lv-stat-value">{{ records.length }}</div>
        <div class="lv-stat-foot">点行可载入「合同审查」细看</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">最低分</div>
        <div class="lv-stat-value is-high">{{ lowestScore === null ? '—' : lowestScore }}</div>
        <div class="lv-stat-foot">分数越低越该优先处理</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本轮进度</div>
        <div class="lv-stat-value">{{ records.length ? doneCount + ' / ' + records.length : '—' }}</div>
        <div class="lv-stat-foot">{{ running ? '正在逐份审查中' : '空闲可继续添加文件' }}</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>选择文件</h3>
          <span class="count">{{ pending.length }} 份待审</span>
        </div>
      </div>

      <div class="lv-panel-body">
        <el-upload
          ref="batchUpload"
          class="lv-batch-drop"
          drag
          multiple
          action="#"
          :auto-upload="false"
          :show-file-list="false"
          :on-change="onFileChange"
          accept=".docx,.txt,.md,.doc"
        >
          <i class="el-icon-upload" />
          <div class="el-upload__text">把合同拖到这里，或<em>点击选择</em>（可多选，.docx / .txt）</div>
          <div slot="tip" class="el-upload__tip">
            文件在本机解析成纯文本后送进规则引擎，原始文件不出浏览器。
          </div>
        </el-upload>

        <div v-if="pending.length" class="lv-batch-pending">
          <el-tag
            v-for="item in pending"
            :key="item.uid"
            size="small"
            :closable="!running"
            @close="removePending(item.uid)"
          >
            {{ item.name }}
          </el-tag>
        </div>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">支持 .docx / .txt / .md；同名同大小的文件只收一份，标签上的 × 可移除。</span>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>审查结果</h3>
          <span class="count">
            {{ running ? '进度 ' + doneCount + ' / ' + records.length : records.length + ' 份' }}
          </span>
        </div>
      </div>

      <div v-if="running && !records.length" class="lv-panel-body">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在登记任务并逐份解析…{{ doneCount }} / {{ records.length }}</p>
      </div>

      <div v-else-if="!records.length" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">批</div>
          <div class="lv-empty-title">还没有审查结果</div>
          <p class="lv-empty-desc">
            一次拖进多份合同（.docx / .txt），逐份跑规则库：评分、高危、中危、提示、缺失条款一表看完。
          </p>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" @click="pickFiles">选择合同文件</el-button>
            <el-button size="small" @click="openHistory">看历史任务</el-button>
          </div>
        </div>
      </div>

      <div v-else class="lv-panel-body">
        <el-table
          :data="records"
          border
          highlight-current-row
          class="lv-batch-table"
          @row-click="onRowClick"
        >
          <el-table-column prop="name" label="文件" min-width="200" show-overflow-tooltip />
          <el-table-column prop="clauses" label="条款" width="70" align="right" class-name="lv-num" />
          <el-table-column label="评分" width="88" align="right">
            <template slot-scope="scope">
              <span v-if="scope.row.error" class="lv-pill lv-pill--muted">—</span>
              <span v-else class="lv-pill" :class="'lv-pill--' + scorePill(scope.row.score)">
                <span class="lv-num">{{ scope.row.score }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="高危" width="76" align="right">
            <template slot-scope="scope">
              <span v-if="scope.row.error">—</span>
              <span v-else-if="scope.row.high" class="lv-pill lv-pill--high lv-num">{{ scope.row.high }}</span>
              <span v-else class="lv-num">0</span>
            </template>
          </el-table-column>
          <el-table-column prop="mid" label="中危" width="70" align="right" class-name="lv-num" />
          <el-table-column prop="low" label="提示" width="70" align="right" class-name="lv-num" />
          <el-table-column prop="missing" label="缺失" width="70" align="right" class-name="lv-num" />
          <el-table-column prop="top" label="主要问题" min-width="260" show-overflow-tooltip />
          <el-table-column label="操作" width="96" align="center">
            <template slot-scope="scope">
              <button class="lv-link-btn" @click.stop="loadToReview(scope.row)">
                {{ scope.row.error ? '重试' : '载入审查' }}
              </button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">点任意一行 = 把这份合同写进「当前合同」，并跳到「合同审查」细看。</span>
      </div>
    </div>
  </div>
</template>


<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import { batchWordReport, engineReady, runEngine } from '@/lvheng/contract-tools'
import { contractState, setContract } from '@/lvheng/contract-store'
import { submitBatch, updateBatch, listBatch } from '@/api/lvheng/batch'

export default {
  name: 'LvContractBatch',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      pending: [],
      records: [],
      running: false,
      doneCount: 0,
      jobId: 0
    }
  },
  computed: {
    lowestScore() {
      const scores = this.records.filter(x => !x.error).map(x => x.score)
      return scores.length ? Math.min.apply(null, scores) : null
    }
  },
  methods: {
    resetResult() {
      /* 批量结果与当前合同无关，换合同不清空 */
    },
    scoreTone(score) {
      if (score >= 85) return 'good'
      if (score >= 70) return 'warn'
      return 'bad'
    },
    /** 评分 → 状态胶囊（绿=通过、橙=待处理、红=高危） */
    scorePill(score) {
      const tone = this.scoreTone(score)
      if (tone === 'good') return 'pass'
      if (tone === 'warn') return 'mid'
      return 'high'
    },
    /** 空状态里的「选择合同文件」：转交给 el-upload 的原生 input */
    pickFiles() {
      const upload = this.$refs.batchUpload
      const input = upload && upload.$el ? upload.$el.querySelector('input[type=file]') : null
      if (input) input.click()
    },
    onFileChange(file, fileList) {
      if (!file || !file.raw) return
      // el-upload 自己也在攒 fileList，这里只认新增的那一份
      const exists = this.pending.some(x => x.name === file.name && x.size === file.size)
      if (exists) return
      this.pending.push({
        uid: file.uid,
        name: file.name,
        size: file.raw.size || 0,
        raw: file.raw
      })
    },
    removePending(uid) {
      this.pending = this.pending.filter(x => x.uid !== uid)
    },
    clearAll() {
      this.pending = []
      this.records = []
      this.doneCount = 0
    },
    async runBatch() {
      if (!this.pending.length) {
        this.$message.warning('先选几份合同文件')
        return
      }
      if (!engineReady()) {
        this.$message.error('规则引擎未加载，请刷新页面后重试')
        return
      }
      const readDocumentFile = typeof window.readDocumentFile === 'function' ? window.readDocumentFile : null
      if (!readDocumentFile) {
        this.$message.error('导入模块未加载，请刷新页面后重试')
        return
      }
      this.running = true
      this.jobId = 0
      // 先在服务器登记一条任务，进度与结果留档（合同原文不上传）
      try {
        const job = await submitBatch({
          title: '批量审查 ' + this.pending.length + ' 份',
          items: this.pending.map(x => ({ name: x.name, size: x.size }))
        })
        const created = job && (job.data || job)
        this.jobId = (created && created.id) || 0
      } catch (e) {
        this.jobId = 0
      }
      this.records = this.pending.map(x => ({
        name: x.name,
        size: x.size,
        clauses: '—',
        score: 0,
        high: 0,
        mid: 0,
        low: 0,
        missing: 0,
        top: '排队中…',
        text: '',
        r: null,
        error: '',
        loading: true
      }))
      this.doneCount = 0
      const queue = this.pending.slice()
      for (let i = 0; i < queue.length; i++) {
        const item = queue[i]
        const row = this.records[i]
        try {
          const parsed = await readDocumentFile(item.raw)
          const text = (parsed && parsed.text ? parsed.text : '').trim()
          if (!text) throw new Error('没解析出文字（可能是扫描件或空文档）')
          const r = runEngine(text, this.contractEngineType, contractState.stance)
          row.text = text
          row.r = r
          row.clauses = r.clauses.length
          row.score = r.score
          row.high = r.counts.high
          row.mid = r.counts.mid
          row.low = r.counts.low
          row.missing = r.counts.missing
          row.top = (r.findings || []).slice(0, 3).map(f => f.name).join('；') || '未发现明显问题'
          row.loading = false
        } catch (e) {
          row.error = (e && e.message) || String(e)
          row.top = row.error
          row.loading = false
        }
        this.doneCount = i + 1
        // 逐份回写进度（await 保证顺序，避免旧请求后到把状态改回 running）
        await this.pushProgress(false)
        // 让出主线程，进度条和行数据能刷出来
        await new Promise(resolve => setTimeout(resolve, 0))
      }
      await this.pushProgress(true)
      this.running = false
      const bad = this.records.filter(x => x.error).length
      if (bad) {
        this.$message.warning('批量审查完成，' + bad + ' 份读取失败，见表格「主要问题」列')
      } else {
        this.$message.success('批量审查完成，共 ' + this.records.length + ' 份')
      }
    },
    summaryRows() {
      return this.records.map(x => (x.error
        ? { name: x.name, error: x.error }
        : { name: x.name, score: x.score, high: x.high, mid: x.mid, low: x.low, missing: x.missing, clauses: x.clauses, top: x.top }))
    },
    async pushProgress(final) {
      if (!this.jobId) return
      const fail = this.records.filter(x => x.error).length
      const done = this.records.filter(x => !x.loading && !x.error).length
      try {
        await updateBatch(this.jobId, {
          done,
          fail,
          status: final ? 'done' : 'running',
          result: final ? this.summaryRows() : undefined
        })
      } catch (e) { /* 留档失败不影响本地结果 */ }
    },
    async openHistory() {
      try {
        const res = await listBatch(10)
        const rows = (res && (res.data || res)) || []
        if (!rows.length) {
          this.$message.info('还没有批量审查记录')
          return
        }
        const lines = rows.map(r => {
          const when = (r.createTime || '').slice(5, 16)
          const state = r.status === 'done' ? '完成' : (r.status === 'running' ? '进行中' : '待处理')
          return `${when}  ${r.title || '批量审查'}  ${r.total || 0} 份 · ${state} · ${r.progress || 0}%（#${r.id}）`
        })
        this.$alert(lines.join('<br>'), '我最近的批量任务', { dangerouslyUseHTMLString: true, confirmButtonText: '知道了' })
      } catch (e) {
        this.$message.error('读取历史任务失败')
      }
    },
    exportReport() {
      if (!this.records.length) return
      const payload = this.records
        .filter(x => !x.loading)
        .map(x => (x.error ? { name: x.name, error: x.error } : { name: x.name, r: x.r }))
      if (!payload.length) {
        this.$message.warning('还没有可导出的结果')
        return
      }
      try {
        batchWordReport(payload)
        this.$message.success('汇总文件已生成，检查浏览器下载')
      } catch (e) {
        this.$message.error('导出失败：' + ((e && e.message) || String(e)))
      }
    },
    onRowClick(row) {
      if (!row || row.loading) return
      if (row.error || !row.text) {
        this.$message.warning('这份文件没读取成功，无法载入：' + (row.error || '无正文'))
        return
      }
      this.loadToReview(row)
    },
    loadToReview(row) {
      if (!row || !row.text) {
        this.onRowClick(row)
        return
      }
      setContract({
        text: row.text,
        title: row.name.replace(/\.(docx|txt|md|doc)$/i, '').slice(0, 60)
      })
      this.$message.success('已载入「当前合同」：' + row.name)
      this.$router.push('/lv/contract/review')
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

.lv-batch-pending {
  margin-top: 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  .el-tag {
    max-width: 320px;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

.lv-batch-table {
  tr {
    cursor: pointer;
  }

  /* 评分 / 高危用状态胶囊承载含义，颜色全部走 theme.scss 令牌 */
  .lv-pill .lv-num {
    font-size: 12px;
    font-weight: 600;
  }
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
