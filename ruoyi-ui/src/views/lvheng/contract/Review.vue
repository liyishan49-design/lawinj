<template>
  <div class="lv-page lv-review-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">合同审查 <em>CONTRACT REVIEW</em></h2>
        <p class="lv-page-sub">粘贴合同全文、选好合同类型与己方立场，规则引擎逐条扫描风险条款并给出法条依据与改法。</p>
      </div>
      <div class="lv-head-actions">
        <button type="button" id="btnCustomRules" class="lv-tool-btn" title="设置本所审查规则（关键词提示，存服务器、跟账号走）">
          本所规则<i id="customRulesCount" class="lv-tool-badge hidden"></i>
        </button>
        <el-button size="small" @click="triggerImport">
          <i class="el-icon-upload2" /> 导入 Word / PDF
        </el-button>
        <el-button
          size="small"
          type="primary"
          :loading="reviewing"
          @click="startReview"
        >
          {{ reviewing ? '审查中…' : '开始审查' }}
        </el-button>
        <el-button class="lv-ask-kb" size="small" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
      </div>
    </div>

    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">已输入</div>
        <div class="lv-stat-value">{{ textLength | num }}</div>
        <div class="lv-stat-foot">识别条款 {{ clauseCount }} 条</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">风险命中</div>
        <div class="lv-stat-value is-high">{{ resultMeta.findings || 0 }}</div>
        <div class="lv-stat-foot">缺失条款 {{ resultMeta.missing || 0 }} 项</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">审查得分</div>
        <div class="lv-stat-value is-seal">{{ resultMeta.score || 0 }}</div>
        <div class="lv-stat-foot">{{ hasReviewed ? (resultMeta.level || '已完成') : '尚未开始审查' }}</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">规则库</div>
        <div class="lv-stat-value">{{ engineInfo.total }}</div>
        <div class="lv-stat-foot">通用 {{ engineInfo.base }} · 按类型 {{ engineInfo.type }} · 敏感 {{ engineInfo.sensitive }}</div>
      </div>
    </div>

    <div class="lv-grid lv-split">
      <!-- 左：输入区 -->
      <div class="lv-panel lv-input-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>合同要素</h3>
            <span class="count">{{ textLength | num }} 字 · {{ clauseCount }} 条</span>
          </div>
          <div class="lv-panel-tools">
            <el-button size="small" @click="fillSample">
              <i class="el-icon-document-add" /> 粘贴示例合同
            </el-button>
          </div>
        </div>

        <div class="lv-panel-body">
          <el-form :model="form" label-position="top" size="medium">
            <el-form-item label="合同名称">
              <el-input
                v-model="form.title"
                maxlength="80"
                placeholder="留空则自动命名为「未命名合同 + 时间」"
                clearable
              />
            </el-form-item>

            <el-row :gutter="12">
              <el-col :span="13">
                <el-form-item label="合同类型">
                  <el-select v-model="form.type" placeholder="请选择合同类型" style="width: 100%">
                    <el-option
                      v-for="item in contractTypes"
                      :key="item.value"
                      :label="item.label"
                      :value="item.value"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="11">
                <el-form-item label="审查立场">
                  <el-select v-model="form.stance" placeholder="请选择立场" style="width: 100%">
                    <el-option label="甲方（委托方）" value="partyA" />
                    <el-option label="乙方（相对方）" value="partyB" />
                    <el-option label="中立（第三方审阅）" value="neutral" />
                  </el-select>
                </el-form-item>
              </el-col>
            </el-row>

            <div v-if="typeNote" class="lv-type-note">
              <i class="el-icon-info" /> {{ typeNote }}
            </div>

            <el-form-item label="合同文本" data-lv-editable>
              <div class="lv-editor-askbar">
                <span class="lv-editor-askbar__hint">选中条款可查最高法答复，或把答复一键插回光标处</span>
                <el-button size="mini" type="text" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
              </div>
              <el-input
                ref="docInput"
                v-model="form.text"
                type="textarea"
                :rows="16"
                resize="vertical"
                class="lv-doc-input"
                placeholder="在此粘贴合同全文（支持「第一条」「1.1」等条款编号），建议粘贴完整正文与签署页条款。"
              />
              <div class="lv-doc-meta">
                <span>已输入 <b>{{ textLength | num }}</b> 字 · 识别条款 <b>{{ clauseCount }}</b> 条</span>
                <span class="lv-doc-actions">
                  <button class="lv-link-btn lv-clear" @click="clearText">
                    <i class="el-icon-delete" /> 清空
                  </button>
                </span>
              </div>
              <input
                ref="fileInput"
                type="file"
                accept=".docx,.doc,.pdf,.txt,.md"
                class="lv-file-input"
                @change="onImportFile"
              >
            </el-form-item>
          </el-form>
        </div>

        <div class="lv-panel-foot">
          <span class="lv-foot-hint">导入的 Word / PDF 只在浏览器本地解析，不上传服务器；正文改动会自动存成本机草稿。</span>
        </div>
      </div>

      <!-- 右：结果区（旧引擎直接写 #reviewResult 的 innerHTML，Vue 不接管其子节点） -->
      <div class="lv-panel lv-result-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>审查结果</h3>
            <span class="count">{{ resultStateText }}</span>
          </div>
          <div class="lv-panel-tools">
            <el-button size="small" :disabled="!hasReviewed" @click="exportWord">
              <i class="el-icon-document" /> 导出 Word 报告
            </el-button>
            <el-button size="small" :disabled="!hasReviewed" @click="saveAsTemplate">存为本所模板</el-button>
            <el-button size="small" type="primary" :disabled="!hasReviewed" @click="openSeal">
              <i class="el-icon-postcard" /> 发起用印
            </el-button>
          </div>
        </div>

        <div class="lv-panel-body lv-result-body">
          <div v-if="reviewing" class="lv-reviewing">
            <lv-skeleton type="table" :rows="6" :cols="5" />
            <p class="lv-tool-hint">正在逐条扫描合同条款，并向后端预取命中的法条原文…</p>
          </div>

          <div v-if="!hasReviewed && !reviewing" id="reviewTip" class="lv-state">
            <div class="lv-empty">
              <div class="lv-empty-mark">审</div>
              <div class="lv-empty-title">审查结果将显示在这里</div>
              <p class="lv-empty-desc">
                粘贴合同并选择要素后点「开始审查」。命中风险、缺失条款、语义天平、全文标注、
                修改清单、条款留痕与 AI 深审共 7 个视图会在这里展开。
              </p>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" @click="fillSample">粘贴示例合同</el-button>
                <el-button size="small" @click="triggerImport">导入 Word / PDF</el-button>
              </div>
            </div>
            <div class="lv-plan">
              <div class="lv-plan-title">这一版会跑完的三层检查</div>
              <ul class="lv-plan-list">
                <li>规则层：47 条规则逐条扫描（违约金上限、管辖、单方解除、押金退还、验收期…）</li>
                <li>语义层：权利义务天平、数字一致性、指向不明与空白引用</li>
                <li>条款层：15 项必备条款核对 + 缺失条款补写建议</li>
              </ul>
            </div>
          </div>

          <!-- 旧引擎直接写 #reviewResult 的 innerHTML：这里必须是空 div，不加任何 Vue 节点 -->
          <div ref="resultHost" id="reviewResult" class="lv-engine lv-result-host" />
        </div>

        <div class="lv-panel-foot">
          <span class="lv-foot-hint">审查结果可导出 Word 报告、存为本所模板，或直接发起用印；结论仍建议由承办律师复核后使用。</span>
        </div>
      </div>
    </div>

    <!-- 发起用印（合同审查 → 审批 → 用印台账闭环） -->
    <el-dialog
      title="发起用印申请"
      :visible.sync="sealDialogVisible"
      width="520px"
      append-to-body
    >
      <el-form :model="sealForm" label-width="90px" size="small">
        <el-form-item label="印章类型" required>
          <el-select v-model="sealForm.sealType" style="width: 100%">
            <el-option v-for="t in ['公章', '合同章', '律师函章', '公函章', '财务章']" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="文件名称" required>
          <el-input v-model="sealForm.docName" placeholder="待用印文件名称" />
        </el-form-item>
        <el-form-item label="份数" required>
          <el-input-number v-model="sealForm.copies" :min="1" :max="999" />
        </el-form-item>
        <el-form-item label="用印日期">
          <el-date-picker v-model="sealForm.useDate" type="date" value-format="yyyy-MM-dd" placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-form-item label="关联案件">
          <el-input v-model="sealForm.caseId" placeholder="选填：关联案件名称或案号" />
        </el-form-item>
        <el-form-item label="用印用途" required>
          <el-input v-model="sealForm.reason" type="textarea" :rows="3" placeholder="说明用印事由" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="sealDialogVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="sealSubmitting" @click="submitSeal">提交申请</el-button>
      </div>
    </el-dialog>
  </div>
</template>


<script>
import { addContract, saveContractReview, delContract } from '@/api/lvheng/contract'
import { applyApproval } from '@/api/lvheng/approval'
import LvSkeleton from '@/components/LvSkeleton'
import { setContract } from '@/lvheng/contract-store'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { insertIntoTextarea, trackSelection, untrackSelection } from '@/lvheng/workbench/nativeInsert'
import { openKbWithContext } from '@/lvheng/workbench/kb-open'
import editableMixin from '@/lvheng/workbench/editable'

const DRAFT_KEY = 'lvheng.ruoyi.review.draft'

/** 合同类型：value 是本页选项值，engine 传给旧规则引擎的类型键，note 为口径说明 */
const CONTRACT_TYPES = [
  { value: 'general', label: '通用 / 未分类', engine: 'general', note: '' },
  { value: 'sale', label: '买卖合同', engine: 'sale', note: '' },
  { value: 'lease', label: '租赁合同', engine: 'lease', note: '' },
  { value: 'service', label: '服务 / 承揽合同', engine: 'service', note: '' },
  { value: 'labor', label: '劳动 / 劳务合同', engine: 'labor', note: '' },
  { value: 'loan', label: '借款合同', engine: 'loan', note: '' },
  { value: 'construction', label: '建设工程合同', engine: 'service', note: '规则库暂无建设工程专属规则，按「服务 / 承揽」口径审查（验收、工期、质量与付款节点同样适用）。' },
  { value: 'guarantee', label: '保证 / 担保合同', engine: 'general', note: '规则库暂无保证合同专属规则，按「通用」口径审查，保证方式、期间与追偿条款建议人工复核。' }
]

const SAMPLE_CONTRACT = `房屋租赁合同

出租方（甲方）：张三，身份证号 110101199001011234，联系电话 13800001111
承租方（乙方）：李四，身份证号 310101199202022345，联系电话 13900002222

第一条 租赁物
甲方将其所有的位于某市某区某路 1 号 101 室房屋出租给乙方使用，建筑面积 89 平方米。

第二条 租赁期限
租赁期自 2026 年 1 月 1 日起至 2027 年 12 月 31 日止，共计 24 个月。租赁期满，甲方有权随时收回房屋，无需另行通知。

第三条 租金与支付
月租金为人民币 6,000 元，乙方应于每月 5 日前支付当月租金。逾期支付的，每逾期一日按月租金的 5% 支付违约金。
甲方有权根据市场情况随时单方调整租金，乙方不得异议。

第四条 押金
乙方应于签约时支付押金人民币 12,000 元。租赁期满后，押金不予退还，作为甲方房屋折旧补偿。

第五条 房屋维修
租赁期间房屋及附属设施的一切维修费用，包括主体结构、水电管线与电梯，均由乙方承担。

第六条 合同解除
甲方可随时单方解除本合同，无需提前通知，亦无需承担任何赔偿责任。
乙方提前解除合同的，应提前 30 日书面通知甲方，并支付相当于六个月租金的违约金。

第七条 争议解决
因本合同发生争议的，双方协商解决；协商不成的，提交乙方所在地人民法院诉讼解决，适用乙方所在地法律。

第八条 其他
本合同一式两份，甲乙双方各执一份，自双方签字之日起生效。本合同最终解释权归甲方所有。`

export default {
  mixins: [editableMixin],
  name: 'LvContractReview',
  components: { LvSkeleton },
  filters: {
    num(value) {
      if (value === null || value === undefined || value === '') return '0'
      return String(value).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    }
  },
  data() {
    return {
      contractTypes: CONTRACT_TYPES,
      form: {
        title: '',
        type: 'lease',
        stance: 'partyA',
        text: ''
      },
      reviewing: false,
      hasReviewed: false,
      resultMeta: { score: 0, level: '', findings: 0, missing: 0, clauses: 0 },
      savedContractId: null,
      prefetchStat: null,
      sealDialogVisible: false,
      sealSubmitting: false,
      sealForm: { sealType: '合同章', docName: '', copies: 1, useDate: '', caseId: '', reason: '' }
    }
  },
  computed: {
    textLength() {
      return typeof window.countChars === 'function' ? window.countChars(this.form.text || '') : (this.form.text || '').length
    },
    clauseCount() {
      if (typeof window.splitClauses !== 'function' || !this.form.text) return 0
      try {
        return window.splitClauses(this.form.text).length
      } catch (e) {
        return 0
      }
    },
    currentType() {
      return CONTRACT_TYPES.find(t => t.value === this.form.type) || CONTRACT_TYPES[0]
    },
    engineType() {
      return this.currentType.engine
    },
    typeNote() {
      return this.currentType.note
    },
    engineInfo() {
      const info = (typeof window !== 'undefined' && window.LV_ENGINE_INFO) || {}
      const base = info.baseRules || 21
      const type = info.typeRules || 18
      const sensitive = info.sensitiveRules || 8
      return {
        base,
        type,
        sensitive,
        total: info.rules || (base + type + sensitive),
        version: info.version || ''
      }
    },
    resultStateText() {
      if (!this.hasReviewed) return '未开始'
      const m = this.resultMeta
      return `${m.score} 分 · ${m.findings} 处风险 · ${m.missing} 项缺失`
    }
  },
  watch: {
    // 草稿防丢失：合同正文变化时 debounce 写 localStorage，断网/刷新/误关都不丢
    'form.text'(val) {
      clearTimeout(this._draftTimer)
      this._draftTimer = setTimeout(() => {
        try {
          if (val && val.trim()) {
            localStorage.setItem(DRAFT_KEY, JSON.stringify({
              text: val,
              title: this.form.title,
              type: this.form.type,
              stance: this.form.stance,
              at: Date.now()
            }))
          }
        } catch (e) { /* 忽略配额/隐私模式异常 */ }
      }, 400)
    }
  },
  mounted() {
    // 恢复本地草稿（上次未归档就被关闭/刷新的内容）
    try {
      const raw = localStorage.getItem(DRAFT_KEY)
      if (raw) {
        const d = JSON.parse(raw)
        if (d && typeof d.text === 'string' && d.text.trim() && !this.form.text) {
          this.form.text = d.text
          this.form.title = d.title || ''
          if (d.type) this.form.type = d.type
          if (d.stance) this.form.stance = d.stance
          this.$message.info('已恢复上次未归档的草稿（点「清空」可彻底清除）')
        }
      }
    } catch (e) { /* 忽略 */ }
    // 引擎的「本所规则」入口需要单独初始化（本页没有走 initReview 全量绑定）
    this.$nextTick(() => {
      if (typeof window.initCustomRules === 'function') {
        window.initCustomRules();
      }
      this.bindNativeInsert();
    });
  },
  beforeDestroy() {
    if (this._wb) this._wb.registerInsertHandler(null);
    untrackSelection();
  },
  methods: {
    askKb() {
      openKbWithContext('合同审查')
    },
    /** 右侧口径抽屉的落点：合同文本 textarea 的原生光标 */
    bindNativeInsert() {
      const wb = useWorkbenchStore()
      this._wb = wb
      wb.registerInsertHandler((text) => {
        const input = this.$refs.docInput
        const el = input && (input.$refs ? input.$refs.textarea : input.textarea)
        return insertIntoTextarea(el, text)
      })
      // 选区即检索：合同正文里选中一段话，浮条带词开右侧口径抽屉
      const input = this.$refs.docInput
      const el = input && (input.$refs ? input.$refs.textarea : input.textarea)
      if (el) trackSelection(el)
    },
    fillSample() {
      this.form.text = SAMPLE_CONTRACT
      this.form.type = 'lease'
      this.form.stance = 'partyA'
      if (!this.form.title) this.form.title = '示例：房屋租赁合同（风险条款版）'
      this.$message.success('已填入示例合同（含单方解除、5% 违约金、押金不退等明显风险）')
    },
    clearText() {
      const hadSaved = !!this.savedContractId
      const savedId = this.savedContractId
      this.form.text = ''
      this.form.title = ''
      this.hasReviewed = false
      this.savedContractId = null
      this.resultMeta = { score: 0, level: '', findings: 0, missing: 0, clauses: 0 }
      const host = this.$refs.resultHost
      if (host) host.innerHTML = ''
      // 清除本地草稿
      try { localStorage.removeItem(DRAFT_KEY) } catch (e) { /* 忽略 */ }
      // 彻底清除：连已归档到服务器的这份合同一起软删除（阅后即焚）
      if (hadSaved && savedId) {
        delContract(savedId).then(() => {
          this.$message.success(`已彻底清除：本机文本、审查结果与已归档合同 #${savedId} 均已删除`)
        }).catch(() => {
          this.$message.success('已清空本机文本与结果；已归档合同删除失败（可在历史记录里手动删除）')
        })
      } else {
        this.$message.success('已清空：导入文件仅在浏览器本地解析、未上传服务器，本机临时文本已清除')
      }
    },
    triggerImport() {
      const el = this.$refs.fileInput
      if (el) el.click()
    },
    async onImportFile(event) {
      const file = event.target.files && event.target.files[0]
      if (!file) return
      if (typeof window.readDocumentFile !== 'function') {
        this.$message.error('导入模块未加载，请刷新页面')
        return
      }
      const loading = this.$loading({ lock: true, text: `正在解析 ${file.name}…` })
      try {
        const res = await window.readDocumentFile(file)
        this.form.text = res.text || ''
        if (!this.form.title) this.form.title = file.name.replace(/\.[^.]+$/, '')
        this.hasReviewed = false
        const host = this.$refs.resultHost
        if (host) host.innerHTML = ''
        this.$message.success(`已导入 ${file.name}：${res.chars} 字，识别 ${res.clauses} 条条款`)
        if (res.warnings && res.warnings.length) {
          this.$message({ message: res.warnings.join('；'), type: 'warning', duration: 6000, showClose: true })
        }
      } catch (e) {
        this.$message.error('导入失败：' + (e.message || e))
      } finally {
        loading.close()
        event.target.value = ''
      }
    },
    /** findings 里的法条引用去重，交给 core.js 的 LV_prefetchArticles 并发预取原文 */
    collectLawPairs(result) {
      const seen = {}
      const pairs = []
      const push = b => {
        if (!b || !b.law || b.no == null) return
        const key = String(b.law).replace(/[《》〈〉\s]/g, '') + '|' + b.no
        if (seen[key]) return
        seen[key] = 1
        pairs.push({ law: b.law, no: b.no })
      }
      ;(result.findings || []).forEach(f => (f.basis || []).forEach(push))
      ;(result.missing || []).forEach(m => (m.basis || []).forEach(push))
      return pairs
    },
    async startReview() {
      const text = (this.form.text || '').trim()
      if (this.textLength < 60) {
        this.$message.warning('合同正文太短（不足 60 字），请粘贴完整合同后再审查')
        return
      }
      if (typeof window.runReview !== 'function' || typeof window.renderReview !== 'function') {
        this.$message.error('规则引擎未加载：请确认 public/lvheng/js 下的脚本已随页面加载，然后刷新页面')
        return
      }

      this.reviewing = true
      try {
        // 1) 纯前端规则引擎跑三层检查
        const result = window.runReview(text, this.engineType, this.form.stance)

        // 2) 结果里引用的法条原文，向后端并发预取（限并发 6），写进 window.LV_ART_CACHE
        const pairs = this.collectLawPairs(result)
        if (pairs.length && typeof window.LV_prefetchArticles === 'function') {
          try {
            this.prefetchStat = await window.LV_prefetchArticles(pairs)
          } catch (e) {
            this.prefetchStat = null
          }
        }

        // 3) 交给旧引擎渲染（它直接写 #reviewResult，Vue 不接管该节点的子节点）
        this.hasReviewed = true
        await this.$nextTick()
        window.renderReview(result)

        this.resultMeta = {
          score: result.score,
          level: result.level,
          findings: (result.findings || []).length,
          missing: (result.counts && result.counts.missing) || (result.missing || []).length,
          clauses: (result.clauses || []).length
        }

        // 4) 落库：先建合同，再存审查结果；失败只提示，不影响已经渲染出来的结果
        await this.persistResult(result, text)

        // 5) 工作留痕：历史记录页要能看到这次审查（引擎的 saveReviewHistory 是文件内私有函数，
        //    这里页面直接调 runReview 绕过了它，所以补一条）
        this.writeHistory(result, text)
      } catch (e) {
        // eslint-disable-next-line no-console
        console.error('[lv-review] 审查失败', e)
        this.$message.error('审查失败：' + (e.message || e))
      } finally {
        this.reviewing = false
      }
    },
    writeHistory(result, text) {
      if (!window.HistoryStore || typeof window.HistoryStore.add !== 'function') return
      const counts = result.counts || {}
      const typeLabel = {
        general: '通用合同', sale: '买卖/采购', lease: '租赁',
        service: '服务/承揽', labor: '劳动/劳务', loan: '借款'
      }[this.form.type] || '合同'
      const stanceLabel = { neutral: '中立', partyA: '甲方立场', partyB: '乙方立场' }[this.form.stance] || '中立'
      const firstLine = (text.split('\n').find(l => l.trim()) || '未命名合同').trim().slice(0, 40)
      try {
        window.HistoryStore.add({
          module: 'review',
          title: firstLine,
          summary: typeLabel + ' · ' + stanceLabel + ' · 评分 ' + result.score + ' · 高危 ' + (counts.high || 0) + ' · 中危 ' + (counts.mid || 0) + ' · 缺失 ' + (counts.missing || 0),
          content: text.slice(0, 4000),
          input: { text: text.slice(0, 20000), type: this.form.type, stance: this.form.stance }
        })
      } catch (e) {
        // 留痕失败不影响主流程
      }
    },
    async persistResult(result, text) {
      const now = new Date()
      const pad = n => String(n).padStart(2, '0')
      const stamp = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}`
      const title = (this.form.title || '').trim() || `未命名合同 ${stamp}`

      // result 里的 clause.ctx 是循环引用，序列化前必须剥掉；函数在 JSON 中会被自动忽略
      let snapshot
      try {
        snapshot = JSON.parse(JSON.stringify(result, (k, v) => (k === 'ctx' ? undefined : v)))
      } catch (e) {
        snapshot = null
      }

      try {
        const created = await addContract({
          title: title,
          contractType: this.form.type,
          stance: this.form.stance,
          content: text,
          status: 'draft'
        })
        const id = created && created.data && created.data.id
        if (!id) throw new Error('后端未返回合同 id')
        this.savedContractId = id

        const counts = result.counts || {}
        await saveContractReview(id, {
          score: result.score,
          level: result.level,
          totalClauses: (result.clauses || []).length,
          hitCount: (result.findings || []).length,
          highCount: counts.high || 0,
          midCount: counts.mid || 0,
          lowCount: counts.low || 0,
          missingCount: counts.missing || 0,
          contractType: this.form.type,
          stance: this.form.stance,
          result: snapshot
        })
        this.$message.success(`审查结果已保存（合同 #${id}）`)
        // 同步到「当前合同」：谈判清单/数字校验/模板比对等工具页直接取用，不必再粘一次
        setContract({
          id: id,
          title: title,
          text: text,
          type: this.form.type,
          stance: this.form.stance
        })
      } catch (e) {
        // eslint-disable-next-line no-console
        console.warn('[lv-review] 保存失败', e)
        this.$message({
          message: '审查已完成，但结果未能保存到后端：' + ((e && e.message) || '接口异常'),
          type: 'warning',
          duration: 6000,
          showClose: true
        })
      }
    },
    exportWord() {
      if (typeof window.exportReviewReport !== 'function') {
        this.$message.error('导出模块未加载，请刷新页面')
        return
      }
      try {
        window.exportReviewReport()
      } catch (e) {
        this.$message.error('导出失败：' + (e.message || e))
      }
    },
    saveAsTemplate() {
      this.$message({
        message: '「存为本所模板」下一阶段接入：自定义规则（lvheng.customRules.v1）与合同模板库',
        type: 'info'
      })
    },
    openSeal() {
      this.sealForm = {
        sealType: '合同章',
        docName: this.form.title || '合同审查文档',
        copies: 1,
        useDate: '',
        caseId: '',
        reason: ''
      }
      this.sealDialogVisible = true
    },
    async submitSeal() {
      if (!this.sealForm.docName || !this.sealForm.docName.trim()) {
        this.$message.error('请填写文件名称')
        return
      }
      if (!this.sealForm.reason || !this.sealForm.reason.trim()) {
        this.$message.error('请填写用印用途')
        return
      }
      this.sealSubmitting = true
      try {
        await applyApproval({
          typeCode: 'seal_use',
          title: '用印申请：' + (this.sealForm.docName || '合同审查文档'),
          formData: {
            sealType: this.sealForm.sealType,
            docName: this.sealForm.docName,
            copies: this.sealForm.copies,
            useDate: this.sealForm.useDate,
            caseId: this.sealForm.caseId,
            reason: this.sealForm.reason
          }
        })
        this.sealDialogVisible = false
        this.$message.success('用印申请已提交，等待审批（审批通过后自动登记用印台账）')
      } catch (e) {
        this.$message.error('提交失败：' + ((e && e.message) || '接口异常'))
      } finally {
        this.sealSubmitting = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
/* 本所规则入口沿用旧引擎的 id（#btnCustomRules / #customRulesCount），只做外观令牌化 */
.lv-tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 30px;
  padding: 0 12px;
  margin-right: 4px;
  border: 1px solid var(--lv-line);
  border-radius: 6px;
  background: var(--lv-surface-2);
  color: var(--lv-ink-2);
  font-size: 12.5px;
  cursor: pointer;
  transition: border-color var(--lv-dur-1) var(--lv-ease), color var(--lv-dur-1) var(--lv-ease);
}
.lv-tool-btn:hover {
  border-color: var(--lv-seal-line);
  color: var(--lv-seal);
}
.lv-tool-badge {
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: 9px;
  background: var(--lv-seal);
  /* 印章红底上的角标文字固定浅色：深色模式下也保持对比度 */
  color: #fff;
  font-size: 11px;
  line-height: 17px;
  font-style: normal;
  text-align: center;
}
.lv-tool-badge.hidden { display: none; }

/* 简图版页头右侧操作区 / 面板底注（全局未定义，各页自补） */
.lv-head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta, 12px);
  line-height: 1.7;
  color: var(--lv-ink-4);
}
.lv-review-page {
  .lv-grid {
    display: flex;
    gap: 16px;
    align-items: flex-start;
  }

  .lv-input-panel {
    width: 520px;
    flex: none;
  }

  .lv-result-panel {
    flex: 1;
    min-width: 0;
  }

  .lv-type-note {
    margin: -4px 0 12px;
    padding: 7px 10px;
    border-radius: var(--lv-r-sm);
    background: var(--lv-blue-soft);
    color: var(--lv-blue);
    font-size: 11.5px;
    line-height: 1.7;
  }

  .lv-doc-input {
    ::v-deep .el-textarea__inner {
      min-height: 340px !important;
      font-size: 13.5px;
      line-height: 1.95;
      padding: 12px 14px;
      border-radius: 10px;
      color: var(--lv-ink-2);
      font-family: var(--lv-sans);

      &:focus {
        border-color: var(--lv-seal);
        box-shadow: 0 0 0 2px var(--lv-seal-line);
      }
    }
  }

  .lv-doc-meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-top: 8px;
    font-size: 11.5px;
    color: var(--lv-ink-4);

    b {
      color: var(--lv-ink-2);
      font-variant-numeric: tabular-nums;
    }
  }

  .lv-doc-actions {
    display: flex;
    align-items: center;
    gap: 2px;
  }

  .lv-clear {
    font-size: 11.5px;
  }

  .lv-file-input {
    display: none;
  }

  .lv-result-body {
    min-height: 460px;
    display: flex;
    flex-direction: column;
    padding-top: 10px;
  }

  .lv-state {
    padding: 12px 8px 8px;
  }

  .lv-plan {
    margin: 18px auto 0;
    max-width: 560px;
    padding: 14px 16px;
    border: 1px dashed var(--lv-line-2);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface-2);
  }

  .lv-plan-title {
    font-size: 11.5px;
    letter-spacing: .08em;
    color: var(--lv-ink-4);
    margin-bottom: 8px;
  }

  .lv-plan-list {
    margin: 0;
    padding-left: 18px;

    li {
      font-size: 12px;
      line-height: 1.95;
      color: var(--lv-ink-3);
    }
  }

  .lv-reviewing {
    padding: 4px 0 10px;
  }

  .lv-reviewing .lv-tool-hint {
    margin: 10px 0 0;
    text-align: center;
  }

  /* 旧引擎渲染区：内部样式全部来自 public/lvheng/css/engine.css（选择器带 .lv-engine 前缀） */
  .lv-result-host {
    width: 100%;
  }
}

@media (max-width: 1180px) {
  .lv-review-page {
    .lv-grid {
      flex-direction: column;
    }

    .lv-input-panel {
      width: 100%;
    }
  }
}
</style>
