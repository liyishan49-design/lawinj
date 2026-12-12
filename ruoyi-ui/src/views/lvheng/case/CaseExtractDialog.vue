<template>
  <el-dialog
    :title="mode === 'create' ? 'AI 识别建档' : 'AI 提取回填台账'"
    :visible="visible"
    width="1080px"
    top="4vh"
    append-to-body
    :close-on-click-modal="false"
    custom-class="lv-extract-dialog"
    @close="close"
  >
    <!-- 第一步：选择材料（新建模式） -->
    <div v-if="step === 'pick'" class="lv-extract-pick">
      <el-upload
        drag
        multiple
        action="#"
        :auto-upload="false"
        :show-file-list="false"
        :on-change="onPick"
        accept=".pdf,.docx,.doc,.txt,.jpg,.jpeg,.png,.bmp,.webp,.tif,.tiff"
      >
        <i class="el-icon-upload" />
        <div class="el-upload__text">把起诉状、合同、传票、举证通知书等材料拖到这里，或<em>点击选择</em></div>
        <div class="el-upload__tip">支持 PDF / Word / TXT / 图片，可一次拖入多份；PDF 与图片自动走本地 OCR 侧车识别。</div>
      </el-upload>

      <div v-if="picked.length" class="lv-pick-list">
        <div class="lv-pick-head">
          <span>已选 {{ picked.length }} 份材料</span>
          <el-button type="text" size="small" @click="picked = []">清空</el-button>
        </div>
        <div v-for="(f, i) in picked" :key="i" class="lv-pick-row">
          <i class="el-icon-document" />
          <span class="lv-pick-name">{{ f.name }}</span>
          <span class="lv-pick-size">{{ humanSize(f.size) }}</span>
          <i class="el-icon-close" @click="picked.splice(i, 1)" />
        </div>
      </div>

      <div class="lv-pick-engine">
        <span>识别引擎：</span>
        <el-tag size="mini" :type="settings.aiEnabled ? 'warning' : 'info'">
          {{ settings.aiEnabled ? 'AI 大模型（' + (settings.aiModel || '未命名') + '）优先，失败自动降级本地引擎' : '本地离线规则引擎' }}
        </el-tag>
        <el-button type="text" size="small" @click="cfgOpen = !cfgOpen">{{ cfgOpen ? '收起接口配置' : '配置大模型接口' }}</el-button>
        <span class="lv-pick-hint">本地引擎零配置、断网可用；配置 OpenAI 兼容接口后优先用大模型深抽。</span>
      </div>

      <div v-if="cfgOpen" class="lv-cfg">
        <el-form :inline="true" size="mini" label-width="92px">
          <el-form-item label="启用大模型">
            <el-switch v-model="settings.aiEnabled" />
          </el-form-item>
          <el-form-item label="接口地址">
            <el-input v-model="settings.aiBaseUrl" placeholder="https://api.deepseek.com/v1" style="width: 300px" />
          </el-form-item>
          <el-form-item label="模型">
            <el-input v-model="settings.aiModel" placeholder="deepseek-chat / qwen2.5:14b" style="width: 200px" />
          </el-form-item>
          <el-form-item label="API Key">
            <el-input v-model="apiKey" type="password" show-password :placeholder="settings.apiKeyConfigured ? '已配置，留空不修改' : '未配置'" style="width: 240px" />
          </el-form-item>
          <el-form-item label="超时（秒）">
            <el-input-number v-model="settings.aiTimeout" :min="10" :max="180" :step="5" controls-position="right" />
          </el-form-item>
          <el-form-item>
            <el-button size="mini" type="primary" :loading="savingCfg" @click="saveCfg">保存配置</el-button>
          </el-form-item>
        </el-form>
        <div class="lv-cfg-tip">密钥只存在本地数据库、仅服务端读取；未配置或调用失败时自动静默降级到本地规则引擎。</div>
      </div>

      <div class="lv-pick-foot">
        <el-button size="small" @click="close">取 消</el-button>
        <el-button size="small" type="primary" :loading="extracting" :disabled="!picked.length" @click="runExtract">开始识别</el-button>
      </div>
    </div>

    <!-- 第二步：核对 -->
    <div v-else-if="step === 'review'" class="lv-extract-review">
      <div class="lv-ex-left">
        <div class="lv-ex-badge">
          <el-tag size="mini" :type="result.engine === 'llm' ? 'warning' : 'info'">{{ engineLabel }}</el-tag>
          <span class="lv-ex-conf">置信度 {{ result.confidence || 0 }}%</span>
        </div>
        <p class="lv-ex-note">{{ result.engineNote }}</p>

        <div class="lv-ex-block">
          <div class="lv-ex-block-title">材料解析</div>
          <div v-for="(s, i) in result.sources || []" :key="i" class="lv-ex-src">
            <i class="el-icon-document" /> {{ s.name }}
            <span class="lv-ex-src-meta">{{ s.chars }} 字{{ s.ocr ? ' · OCR' : '' }}</span>
            <div v-if="s.note" class="lv-ex-src-note">{{ s.note }}</div>
          </div>
        </div>

        <div class="lv-ex-block">
          <div class="lv-ex-block-title">原文关键片段</div>
          <div v-for="(v, k) in result.snippets || {}" :key="k" class="lv-ex-snip">
            <span class="lv-ex-snip-k">{{ k }}</span>
            <span class="lv-ex-snip-v">{{ v }}</span>
          </div>
          <div v-if="!result.snippets || !Object.keys(result.snippets).length" class="lv-ex-empty">未定位到可展示的原文片段</div>
        </div>
      </div>

      <div class="lv-ex-right">
        <div class="lv-ex-block-title">{{ mode === 'fill' ? '与当前台账对比（勾选后回填）' : '识别结果（可直接修改后建档）' }}</div>

        <el-form v-if="mode === 'create'" :model="form" label-width="92px" size="small" class="lv-ex-form">
          <el-form-item label="案件名称"><el-input v-model="form.caseName" placeholder="AI 拟定，可修改" /></el-form-item>
          <el-form-item label="案件类型">
            <el-select v-model="form.caseTypeCode" style="width: 100%">
              <el-option v-for="t in typeOptions" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="案号"><el-input v-model="form.caseNo" placeholder="如 （2026）赣0102民初66号" /></el-form-item>
          <el-form-item label="原告/申请人"><el-input v-model="form.plaintiff" /></el-form-item>
          <el-form-item label="被告/被申请人"><el-input v-model="form.defendant" /></el-form-item>
          <el-form-item label="第三人"><el-input v-model="form.thirdParty" placeholder="没有可留空" /></el-form-item>
          <el-form-item label="案由"><el-input v-model="form.causeOfAction" /></el-form-item>
          <el-form-item label="标的额（元）"><el-input v-model="form.claimAmount" placeholder="数字，如 156000" /></el-form-item>
          <el-form-item label="受理法院"><el-input v-model="form.court" /></el-form-item>
          <el-form-item label="案件进度">
            <el-select v-model="form.stage" style="width: 100%">
              <el-option v-for="s in stageOptions" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="办案律师">
            <el-select v-model="form.lawyerId" clearable filterable style="width: 100%">
              <el-option v-for="u in lawyers" :key="u.userId" :label="u.nickName || u.userName" :value="u.userId" />
            </el-select>
          </el-form-item>
          <el-form-item label="案情摘要"><el-input v-model="form.summary" type="textarea" :rows="3" /></el-form-item>
        </el-form>

        <el-table v-else :data="diffRows" size="mini" class="lv-dense-table lv-diff-table" border>
          <el-table-column width="44">
            <template slot-scope="s">
              <el-checkbox v-model="s.row.checked" :disabled="!s.row.changed" />
            </template>
          </el-table-column>
          <el-table-column prop="label" label="字段" width="102" />
          <el-table-column label="当前台账" min-width="150">
            <template slot-scope="s"><span class="lv-diff-old">{{ s.row.currentText || '—' }}</span></template>
          </el-table-column>
          <el-table-column label="AI 新提取" min-width="170">
            <template slot-scope="s"><span :class="s.row.changed ? 'lv-diff-new' : 'lv-diff-same'">{{ s.row.nextText || '—' }}</span></template>
          </el-table-column>
        </el-table>

        <div class="lv-ex-block-title lv-ex-dates-title">
          <span>识别到的关键期限（勾选后写入案卷时间轴）</span>
          <span class="lv-ex-dates-count">{{ checkedDates.length }} / {{ keyDates.length }}</span>
        </div>
        <el-table :data="keyDates" size="mini" class="lv-dense-table" border max-height="220">
          <el-table-column width="44">
            <template slot-scope="s"><el-checkbox v-model="s.row.selected" /></template>
          </el-table-column>
          <el-table-column prop="date" label="日期" width="110" />
          <el-table-column prop="label" label="事项" width="130" />
          <el-table-column prop="kind" label="类型" width="96" />
        </el-table>
        <div v-if="!keyDates.length" class="lv-ex-empty">未识别到明确日期，可建档后在案卷时间轴手工补充。</div>
      </div>
    </div>

    <span slot="footer">
      <template v-if="step === 'review'">
        <el-button size="small" @click="back">上一步</el-button>
        <el-button size="small" type="primary" :loading="applying" @click="confirmApply">
          {{ mode === 'create' ? '确认写入案件台账' : '确认回填当前案件' }}
        </el-button>
      </template>
      <el-button v-else size="small" @click="close">关 闭</el-button>
    </span>
  </el-dialog>
</template>

<script>
import { extractCaseMaterials, extractCaseFiles, applyCaseExtract, getExtractSettings, saveExtractSettings } from '@/api/lvheng/extract'
import { listLawyers } from '@/api/lvheng/case'

const TYPE_OPTIONS = [
  { value: 'labor_arbitration', label: '劳动仲裁' },
  { value: 'gongshang', label: '工伤赔偿' },
  { value: 'civil', label: '民事诉讼' },
  { value: 'commercial', label: '商事纠纷' },
  { value: 'criminal', label: '刑事辩护' },
  { value: 'enforcement', label: '执行案件' }
]
const STAGE_OPTIONS = [
  { value: 'intake', label: '收案/接洽' },
  { value: 'filing', label: '立案' },
  { value: 'hearing', label: '开庭' },
  { value: 'appeal', label: '上诉/二审' },
  { value: 'enforce', label: '执行' }
]

const FILL_FIELDS = [
  { key: 'caseName', label: '案件名称' },
  { key: 'caseNo', label: '案号' },
  { key: 'court', label: '受理法院' },
  { key: 'causeOfAction', label: '案由' },
  { key: 'claimAmount', label: '标的额' },
  { key: 'stage', label: '案件进度' },
  { key: 'caseTypeCode', label: '案件类型' },
  { key: 'defendant', label: '被告/被申请人' },
  { key: 'summary', label: '案情摘要' }
]

export default {
  name: 'CaseExtractDialog',
  props: {
    visible: { type: Boolean, default: false },
    mode: { type: String, default: 'create' },
    caseId: { type: [Number, String], default: null },
    current: { type: Object, default: () => ({}) },
    fileIds: { type: Array, default: () => [] }
  },
  data() {
    return {
      step: 'pick',
      picked: [],
      extracting: false,
      applying: false,
      savingCfg: false,
      cfgOpen: false,
      apiKey: '',
      settings: { aiEnabled: false, aiBaseUrl: '', aiModel: '', aiTimeout: 45, apiKeyConfigured: false },
      result: {},
      form: {},
      keyDates: [],
      diffRows: [],
      lawyers: [],
      typeOptions: TYPE_OPTIONS,
      stageOptions: STAGE_OPTIONS
    }
  },
  computed: {
    engineLabel() {
      const r = this.result || {}
      return r.engine === 'llm' ? 'AI 大模型引擎' : '本地离线规则引擎'
    },
    checkedDates() {
      return (this.keyDates || []).filter(d => d.selected)
    }
  },
  watch: {
    visible(v) {
      if (v) {
        this.reset()
        this.loadSettings()
        this.loadLawyers()
        if (this.mode === 'fill') {
          this.step = 'review'
          this.runExtractFiles()
        }
      }
    }
  },
  methods: {
    reset() {
      this.step = 'pick'
      this.picked = []
      this.result = {}
      this.form = {}
      this.keyDates = []
      this.diffRows = []
      this.apiKey = ''
      this.cfgOpen = false
    },
    close() {
      this.$emit('update:visible', false)
      this.$emit('close')
    },
    back() {
      if (this.mode === 'fill') {
        this.close()
        return
      }
      this.step = 'pick'
    },
    onPick(file, fileList) {
      const raw = file.raw || file
      if (!raw) return
      if (raw.size > 40 * 1024 * 1024) {
        this.$message.error('文件过大（上限 40MB）：' + raw.name)
        return
      }
      if (!this.picked.some(f => f.name === raw.name && f.size === raw.size)) {
        this.picked.push(raw)
      }
      void fileList
    },
    humanSize(n) {
      const v = Number(n) || 0
      if (v < 1024) return v + ' B'
      if (v < 1024 * 1024) return (v / 1024).toFixed(1) + ' KB'
      return (v / 1024 / 1024).toFixed(1) + ' MB'
    },
    loadLawyers() {
      if (this.lawyers.length) return
      listLawyers().then(res => {
        const d = (res && (res.data || res.rows)) || []
        this.lawyers = d.map(u => ({ userId: u.userId || u.id, nickName: u.nickName || u.name || u.userName }))
      }).catch(() => {})
    },
    loadSettings() {
      getExtractSettings().then(res => {
        const d = (res && (res.data || res)) || {}
        this.settings = Object.assign({ aiEnabled: false, aiBaseUrl: '', aiModel: '', aiTimeout: 45, apiKeyConfigured: false }, d)
      }).catch(() => {})
    },
    saveCfg() {
      this.savingCfg = true
      const payload = {
        aiEnabled: this.settings.aiEnabled,
        aiBaseUrl: this.settings.aiBaseUrl,
        aiModel: this.settings.aiModel,
        aiTimeout: this.settings.aiTimeout
      }
      if (this.apiKey) payload.aiApiKey = this.apiKey
      saveExtractSettings(payload).then(res => {
        this.$message.success('配置已保存')
        this.apiKey = ''
        const d = (res && (res.data || res)) || {}
        this.settings = Object.assign(this.settings, d)
      }).catch(() => {
        this.$message.error('配置保存失败')
      }).finally(() => {
        this.savingCfg = false
      })
    },
    runExtract() {
      if (!this.picked.length) return
      const fd = new FormData()
      this.picked.forEach(f => fd.append('files', f))
      if (this.settings.aiEnabled) {
        fd.append('ai', JSON.stringify({ aiEnabled: true, aiBaseUrl: this.settings.aiBaseUrl, aiModel: this.settings.aiModel }))
      }
      this.extracting = true
      extractCaseMaterials(fd).then(res => {
        this.handleResult((res && res.data) || {})
      }).catch(err => {
        this.$message.error('识别失败：' + ((err && err.message) || '请检查后端与 OCR 侧车'))
      }).finally(() => {
        this.extracting = false
      })
    },
    runExtractFiles() {
      this.extracting = true
      extractCaseFiles({ fileIds: this.fileIds, caseId: this.caseId }).then(res => {
        this.handleResult((res && res.data) || {}, true)
      }).catch(err => {
        this.$message.error('识别失败：' + ((err && err.message) || '请检查后端与 OCR 侧车'))
      }).finally(() => {
        this.extracting = false
      })
    },
    handleResult(data, fillMode) {
      if (!data || data.ok === false) {
        this.$message.error((data && data.message) || '未识别到有效内容')
        return
      }
      this.result = data
      const f = data.fields || {}
      this.keyDates = (data.keyDates || []).map(d => Object.assign({ selected: true }, d))
      if (fillMode || this.mode === 'fill') {
        this.diffRows = FILL_FIELDS.map(item => {
          const cur = this.pickCurrent(item.key)
          const next = f[item.key] == null ? '' : String(f[item.key])
          const changed = next !== '' && String(cur) !== next
          return {
            key: item.key,
            label: item.label,
            current: cur,
            currentText: this.displayValue(item.key, cur),
            next,
            nextText: this.displayValue(item.key, next),
            changed,
            checked: changed
          }
        })
      } else {
        this.form = {
          caseName: f.caseName || '',
          caseTypeCode: f.caseTypeCode || f.caseType || 'civil',
          caseNo: f.caseNo || '',
          plaintiff: f.plaintiff || '',
          defendant: f.defendant || '',
          thirdParty: f.thirdParty || '',
          causeOfAction: f.causeOfAction || '',
          claimAmount: f.claimAmount || '',
          court: f.court || '',
          stage: f.stage || 'intake',
          lawyerId: null,
          summary: f.summary || ''
        }
      }
      this.step = 'review'
    },
    pickCurrent(key) {
      const c = this.current || {}
      if (key === 'caseTypeCode') return c.caseTypeCode || c.caseType || ''
      if (key === 'summary') return c.summary || c.note || ''
      return c[key] == null ? '' : c[key]
    },
    displayValue(key, v) {
      if (v === null || v === undefined || v === '') return ''
      if (key === 'caseTypeCode') {
        const t = TYPE_OPTIONS.find(o => o.value === v)
        return t ? t.label : String(v)
      }
      if (key === 'stage') {
        const s = STAGE_OPTIONS.find(o => o.value === v)
        return s ? s.label : String(v)
      }
      return String(v)
    },
    confirmApply() {
      const dates = this.keyDates.filter(d => d.selected)
      if (this.mode === 'fill') {
        const fields = {}
        this.diffRows.filter(r => r.checked && r.changed).forEach(r => {
          fields[r.key] = r.next
        })
        if (!Object.keys(fields).length && !dates.length) {
          this.$message.warning('没有勾选需要回填的内容')
          return
        }
        this.applying = true
        applyCaseExtract({ caseId: this.caseId, fields, keyDates: dates, mode: 'fill' }).then(res => {
          this.$message.success((res && res.msg) || '已回填当前案件')
          this.$emit('applied', (res && res.data) || {})
          this.close()
        }).catch(err => {
          this.$message.error('回填失败：' + ((err && err.message) || ''))
        }).finally(() => {
          this.applying = false
        })
        return
      }

      if (!this.form.caseName) {
        this.$message.warning('请填写案件名称')
        return
      }
      this.applying = true
      applyCaseExtract({
        fields: Object.assign({}, this.form, { caseType: this.form.caseTypeCode }),
        keyDates: dates,
        token: this.result.token,
        lawyerId: this.form.lawyerId,
        mode: 'create'
      }).then(res => {
        const d = (res && res.data) || {}
        this.$message.success('已写入案件台账' + (d.caseId ? '（案件 #' + d.caseId + '）' : ''))
        this.$emit('applied', d)
        this.close()
      }).catch(err => {
        this.$message.error('写入失败：' + ((err && err.message) || ''))
      }).finally(() => {
        this.applying = false
      })
    }
  }
}
</script>

<style scoped>
.lv-extract-pick { padding: 4px 2px; }
.lv-pick-list { margin-top: 12px; border: 1px solid var(--lv-line); border-radius: var(--lv-r-sm); overflow: hidden; }
.lv-pick-head { display: flex; align-items: center; justify-content: space-between; padding: 6px 10px; background: var(--lv-surface-2); font-size: 12px; color: var(--lv-ink-2); }
.lv-pick-row { display: flex; align-items: center; gap: 8px; padding: 6px 10px; border-top: 1px solid var(--lv-line-2); font-size: 12.5px; color: var(--lv-ink); }
.lv-pick-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.lv-pick-size { color: var(--lv-ink-4); font-variant-numeric: tabular-nums; }
.lv-pick-row .el-icon-close { cursor: pointer; color: var(--lv-ink-4); }
.lv-pick-row .el-icon-close:hover { color: var(--lv-seal); }
.lv-pick-engine { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 12px; font-size: 12.5px; color: var(--lv-ink-2); }
.lv-pick-hint { color: var(--lv-ink-4); font-size: 12px; }
.lv-cfg { margin-top: 10px; padding: 10px 12px 4px; border: 1px dashed var(--lv-line-2); border-radius: var(--lv-r-sm); background: var(--lv-surface-2); }
.lv-cfg-tip { font-size: 11.5px; color: var(--lv-ink-4); padding: 0 0 8px 2px; }
.lv-pick-foot { display: flex; justify-content: flex-end; gap: 8px; margin-top: 14px; }

.lv-extract-review { display: grid; grid-template-columns: minmax(0, 0.86fr) minmax(0, 1.14fr); gap: 16px; }
.lv-ex-left { min-width: 0; border-right: 1px solid var(--lv-line-2); padding-right: 14px; }
.lv-ex-badge { display: flex; align-items: center; gap: 10px; }
.lv-ex-conf { font-size: 12px; color: var(--lv-ink-3); }
.lv-ex-note { margin: 6px 0 12px; font-size: 12px; color: var(--lv-ink-3); line-height: 1.7; }
.lv-ex-block { margin-bottom: 14px; }
.lv-ex-block-title { font-size: 12px; font-weight: 600; color: var(--lv-ink-2); letter-spacing: .04em; margin-bottom: 8px; }
.lv-ex-src { font-size: 12.5px; color: var(--lv-ink); padding: 3px 0; }
.lv-ex-src-meta { color: var(--lv-ink-4); margin-left: 6px; font-size: 11.5px; }
.lv-ex-src-note { color: var(--lv-seal); font-size: 11.5px; margin-top: 2px; }
.lv-ex-snip { display: grid; grid-template-columns: 64px minmax(0, 1fr); gap: 8px; padding: 5px 0; border-top: 1px dashed var(--lv-line-2); font-size: 12px; }
.lv-ex-snip-k { color: var(--lv-ink-3); }
.lv-ex-snip-v { color: var(--lv-ink-2); line-height: 1.7; }
.lv-ex-empty { font-size: 12px; color: var(--lv-ink-4); padding: 6px 0; }
.lv-ex-right { min-width: 0; }
.lv-ex-form { margin-top: 2px; }
.lv-ex-dates-title { display: flex; align-items: center; justify-content: space-between; margin-top: 12px; }
.lv-ex-dates-count { font-weight: 400; color: var(--lv-ink-4); font-size: 11.5px; }
.lv-diff-table { margin-top: 4px; }
.lv-diff-old { color: var(--lv-ink-3); }
.lv-diff-new { color: var(--lv-seal); font-weight: 600; }
.lv-diff-same { color: var(--lv-ink-4); }
</style>
