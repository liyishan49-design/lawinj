<template>
  <div class="lv-page lv-compare-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">版本对比 <em>VERSION DIFF</em></h2>
        <p class="lv-page-sub">左栏原稿、右栏对方回稿，逐条比出改动并各跑一次规则引擎，看评分与高危、缺失怎么变。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" @click="fillFromContract">
          <i class="el-icon-refresh" /> 用当前合同填充
        </el-button>
        <el-button size="small" @click="fillDemoCallback">
          <i class="el-icon-magic-stick" /> 生成演示回稿
        </el-button>
        <el-button
          size="small"
          type="primary"
          :disabled="running || importing"
          @click="run"
        >
          {{ running ? '正在对比…' : '开始对比' }}
        </el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">原稿得分</div>
        <div class="lv-stat-value">{{ scoreOld === null ? '—' : scoreOld }}</div>
        <div class="lv-stat-foot">{{ oldChars | num }} 字 · 原稿</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">回稿得分</div>
        <div class="lv-stat-value is-seal">{{ scoreNew === null ? '—' : scoreNew }}</div>
        <div class="lv-stat-foot">{{ newChars | num }} 字 · 对方回稿</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">改动处数</div>
        <div class="lv-stat-value is-high">{{ changedTotal }}</div>
        <div class="lv-stat-foot">改写 {{ diffStats.changed }} · 新增 {{ diffStats.added }} · 删除 {{ diffStats.removed }}</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">留档记录</div>
        <div class="lv-stat-value">{{ records.length }}</div>
        <div class="lv-stat-foot">{{ savedId ? '本次已留档 #' + savedId : '对比后自动留档' }}</div>
      </div>
    </div>

    <contract-bar />

    <div class="lv-tool-cols lv-split">
      <div class="lv-panel lv-tool-col">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>左栏 · 原稿</h3>
            <span class="count">{{ oldChars | num }} 字</span>
          </div>
        </div>
        <div class="lv-panel-body">
          <el-input
            v-model="oldText"
            type="textarea"
            :rows="16"
            resize="vertical"
            placeholder="原稿：一般就是当前合同；点上方「用当前合同填充」即可"
          />
        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">左栏放原稿；换「当前合同」时左栏会自动跟着换，右栏保留。</span>
        </div>
      </div>

      <div class="lv-panel lv-tool-col">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>右栏 · 对方回稿</h3>
            <span class="count">{{ newChars | num }} 字</span>
          </div>
          <div class="lv-panel-tools">
            <button class="lv-link-btn" :disabled="importing" @click="triggerImport">
              <i class="el-icon-upload2" /> {{ importing ? '解析中…' : '导入回稿' }}
            </button>
          </div>
        </div>
        <div class="lv-panel-body">
          <el-input
            v-model="newText"
            type="textarea"
            :rows="16"
            resize="vertical"
            placeholder="回稿：粘贴对方改过的版本，或点「导入回稿」读 .docx / .txt"
          />
        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">导入只在浏览器本地解析，不上传服务器；两栏都填好才能比出改动。</span>
        </div>
      </div>
    </div>

    <input
      ref="fileInput"
      class="lv-tool-file"
      type="file"
      accept=".docx,.txt,.md,.doc"
      @change="onImportFile"
    >

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>对比结果</h3>
          <span class="count">
            {{ hasResult ? '改写 ' + diffStats.changed + ' · 新增 ' + diffStats.added + ' · 删除 ' + diffStats.removed : '未对比' }}
          </span>
        </div>
        <div class="lv-panel-tools">
          <span v-if="savedId" class="lv-tool-hint">已留档 #{{ savedId }}</span>
          <span v-else-if="saving" class="lv-tool-hint">正在留档…</span>
        </div>
      </div>

      <div v-if="running && !hasResult" class="lv-panel-body">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在逐条比对两版合同，并各跑一次规则引擎重新评分…</p>
      </div>

      <div v-else-if="!hasResult" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">比</div>
          <div class="lv-empty-title">左右两栏都填好，才能比出改动</div>
          <p class="lv-empty-desc">
            左栏放原稿、右栏放对方回稿：逐条比出改了什么，并各跑一次规则引擎，评分是升还是降一眼能看见。
          </p>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" @click="fillFromContract">用当前合同填充左栏</el-button>
            <el-button size="small" @click="fillDemoCallback">生成演示回稿</el-button>
          </div>
        </div>
      </div>

      <div v-show="hasResult" class="lv-panel-body">
        <div ref="out" id="lvToolOut" class="lv-engine lv-tool-out" />
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">对比结果自动留档到后端，便于复盘谈判过程；评分口径与「合同审查」一致。</span>
      </div>
    </div>

    <div class="lv-panel lv-compare-archive">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>留档记录</h3>
          <span class="count">{{ records.length ? records.length + ' 条' : '暂无' }}</span>
        </div>
      </div>

      <div v-if="recordsLoading" class="lv-panel-body">
        <p class="lv-tool-hint">正在读取留档…</p>
      </div>

      <div v-else-if="!records.length" class="lv-panel-body">
        <div class="lv-empty">
          <div class="lv-empty-mark">档</div>
          <div class="lv-empty-title">还没有留档</div>
          <p class="lv-empty-desc">点「开始对比」后，评分和改动会记在这里，可以单条删除。</p>
        </div>
      </div>

      <div v-else class="lv-panel-body">
        <el-table :data="records" size="small" class="lv-compare-table">
          <el-table-column label="编号" prop="id" width="80" />
          <el-table-column label="说明" prop="remark" min-width="220" show-overflow-tooltip />
          <el-table-column label="原稿分" prop="scoreOld" width="90" />
          <el-table-column label="回稿分" prop="scoreNew" width="90" />
          <el-table-column label="留档时间" prop="createTime" width="200" />
          <el-table-column label="操作" width="88" align="center">
            <template slot-scope="scope">
              <el-button type="text" size="mini" class="lv-danger" @click="removeRecord(scope.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">留档只记评分与改动摘要，不保存合同全文；单条删除后不可恢复。</span>
      </div>
    </div>
  </div>
</template>


<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import { bindEngineBody, charCount, compareTexts, engineReady } from '@/lvheng/contract-tools'
import { contractState, setContract } from '@/lvheng/contract-store'
import { delCompare, listCompare, saveCompare } from '@/api/lvheng/compare'

/** 用左栏那份合同造一份「对方回稿」，演示对比用（与旧版同一套替换） */
function buildCallback(text) {
  return text
    .replace(/每逾期一日按合同总价款的\s*5%/, '每逾期一日按合同总价款的 8%')
    .replace(/累计不超过合同总价款的\s*80%/, '累计不超过合同总价款的 120%')
    .replace(/万分之五/g, '千分之五')
    .replace(/质保期[^。；\n]{0,80}[。；]/, '')
    .replace(/保密/g, '信息使用')
    .replace(/(第[一二三四五六七八九十]+条)/, '$1（对方修改）') +
    '\n第十条 其他：本合同条款的最终解释权归乙方所有；因履行本合同发生争议，由乙方所在地人民法院管辖。\n'
}

export default {
  name: 'LvContractCompare',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    return {
      oldText: '',
      newText: '',
      hasResult: false,
      running: false,
      importing: false,
      saving: false,
      savedId: null,
      scoreOld: null,
      scoreNew: null,
      changedTotal: 0,
      diffStats: { changed: 0, added: 0, removed: 0, same: 0 },
      records: [],
      recordsLoading: false
    }
  },
  computed: {
    oldChars() {
      return charCount(this.oldText)
    },
    newChars() {
      return charCount(this.newText)
    }
  },
  created() {
    this.oldText = contractState.text || ''
    this.loadRecords()
  },
  methods: {
    resetResult() {
      this.hasResult = false
      this.savedId = null
      this.scoreOld = null
      this.scoreNew = null
      this.changedTotal = 0
      this.diffStats = { changed: 0, added: 0, removed: 0, same: 0 }
      const out = this.$refs.out
      if (out) out.innerHTML = ''
      // 换了合同：左栏跟着换，右栏保留（回稿通常还要再比一次）
      this.oldText = contractState.text || ''
    },
    fillFromContract() {
      const text = contractState.text || ''
      if (!text.trim()) {
        this.warnNoContract()
        return
      }
      this.oldText = text
      this.$message.success('已用当前合同填充左栏')
    },
    fillDemoCallback() {
      const base = (this.oldText || contractState.text || '').trim()
      if (!base) {
        this.$message.warning('左栏还没有原稿：先「用当前合同填充」或粘贴一份')
        return
      }
      this.newText = buildCallback(base)
      this.$message.info('已生成一份带典型改动的「对方回稿」，可直接点「开始对比」演示')
    },
    triggerImport() {
      const el = this.$refs.fileInput
      if (el) el.click()
    },
    async onImportFile(event) {
      const file = event.target.files && event.target.files[0]
      event.target.value = ''
      if (!file) return
      const readDocumentFile = typeof window.readDocumentFile === 'function' ? window.readDocumentFile : null
      if (!readDocumentFile) {
        this.$message.error('导入模块未加载，请刷新页面')
        return
      }
      this.importing = true
      try {
        const res = await readDocumentFile(file)
        this.newText = res.text || ''
        this.$message.success(
          '已导入 ' + (res.name || file.name) + '：' +
          charCount(this.newText).toLocaleString('en-US') + ' 字'
        )
      } catch (e) {
        this.$message.error('解析失败：' + ((e && e.message) || String(e)))
      } finally {
        this.importing = false
      }
    },
    async run() {
      const oldText = String(this.oldText || '').trim()
      const newText = String(this.newText || '').trim()
      if (!oldText || !newText) {
        this.$message.warning('左右两栏都要有内容才能对比')
        return
      }
      if (!engineReady()) {
        this.$message.error('规则引擎未加载，请刷新页面后重试')
        return
      }
      this.running = true
      this.engineError = ''
      try {
        // 左栏就是当前合同：静默同步回去（silent 免得触发自己的 resetResult）
        setContract({ text: oldText }, { silent: true })
        const res = compareTexts(oldText, newText, this.contractEngineType, contractState.stance)
        this.scoreOld = res.scoreOld
        this.scoreNew = res.scoreNew
        this.diffStats = {
          changed: res.stats.changed || 0,
          added: res.stats.added || 0,
          removed: res.stats.removed || 0,
          same: res.stats.same || 0
        }
        this.changedTotal = this.diffStats.changed + this.diffStats.added + this.diffStats.removed
        const out = await this.renderOut(res.html)
        if (out) bindEngineBody(out, this.$router)
        this.hasResult = true
        this.persistRecord(oldText, newText, res)
      } catch (e) {
        this.engineError = (e && e.message) || String(e)
        this.$message.error('对比失败：' + this.engineError)
      } finally {
        this.running = false
      }
    },
    /** 留档：POST /lv/compare（失败不影响已出的对比结果） */
    async persistRecord(oldText, newText, res) {
      const changedItems = (res.diff.pairs || [])
        .filter(p => p.status !== 'same')
        .slice(0, 60)
        .map(p => ({
          status: p.status,
          sim: p.sim,
          title: (p.new && p.new.title) || (p.old && p.old.title) || ''
        }))
      this.saving = true
      try {
        const resp = await saveCompare({
          contractId: contractState.id || null,
          oldContent: oldText,
          newContent: newText,
          scoreOld: res.scoreOld,
          scoreNew: res.scoreNew,
          diff: { stats: res.stats, items: changedItems },
          remark: '原稿 ' + res.scoreOld + ' 分 → 回稿 ' + res.scoreNew + ' 分，改动 ' + this.changedTotal + ' 处'
        })
        const data = (resp && resp.data) || null
        const id = data && (typeof data === 'object' ? data.id : data)
        this.savedId = id || null
        this.$message.success('对比结果已留档' + (id ? '（# ' + id + '）' : ''))
        this.loadRecords()
      } catch (e) {
        this.$message({
          message: '对比已完成，但留档失败：' + ((e && e.message) || '接口异常'),
          type: 'warning',
          duration: 6000,
          showClose: true
        })
      } finally {
        this.saving = false
      }
    },
    loadRecords() {
      this.recordsLoading = true
      listCompare({ pageNum: 1, pageSize: 20 }).then((res) => {
        this.records = (res && res.rows) || []
      }).catch(() => {
        this.records = []
      }).finally(() => {
        this.recordsLoading = false
      })
    },
    removeRecord(row) {
      if (!row || !row.id) return
      const label = row.remark || ('#' + row.id)
      this.$confirm('确认删除这条留档记录「' + label + '」？删除后不能恢复。', '删除留档', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return delCompare(row.id)
      }).then(() => {
        this.$message.success('留档已删除')
        if (this.savedId === row.id) this.savedId = null
        this.loadRecords()
      }).catch(() => {
        // 取消，或接口失败（失败已由拦截器提示）
      })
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

.lv-compare-archive {
  margin-top: 16px;
}

.lv-compare-table {
  width: 100%;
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
