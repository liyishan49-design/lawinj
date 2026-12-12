<template>
  <div class="lv-page lv-caselaw-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">类案检索 <em>CASE-LAW RETRIEVAL</em></h2>
        <p class="lv-page-sub">
          把案情拆成「案由 + 关键要素 + 争议焦点」，生成可直接粘贴到官方库的检索式，再一键跳转裁判文书网 / 人民法院案例库；本工具不抓取、不转存裁判文书。
        </p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-document-add" :disabled="!hasPlan" @click="openSave">保存检索</el-button>
        <el-button size="small" icon="el-icon-download" :disabled="!hasPlan" @click="exportReport">导出检索报告</el-button>
      </div>
    </div>

    <div class="lv-grid">
      <!-- 左：案情 / 关键词 -->
      <section class="lv-panel lv-input-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>案情或关键词</h3>
            <span class="count">{{ formChars }} 字</span>
          </div>
          <div class="lv-panel-tools">
            <span class="lv-toolbar-meta">引擎 {{ engineText }}</span>
            <el-button type="text" icon="el-icon-document-copy" @click="loadSample">载入示例</el-button>
            <el-button type="text" icon="el-icon-delete" @click="clearAll">清空</el-button>
          </div>
        </div>
        <div class="lv-panel-body">
          <div class="lv-field">
            <label class="lv-label">案由</label>
            <el-select v-model="form.type" size="small" class="lv-select">
              <el-option
                v-for="item in typeOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </div>

          <div class="lv-field">
            <label class="lv-label">
              案情描述
              <span class="lv-label-note">写清合同类型、履行节点、违约事实与争议金额</span>
            </label>
            <textarea
              id="clsText"
              v-model="form.text"
              class="lv-doc-textarea"
              spellcheck="false"
              placeholder="例：2025 年 3 月签订《设备采购合同》，总价 86 万元，约定 6 月 30 日前交付……对方逾期交付且设备参数不达标……"
              @input="onTextInput"
            />
          </div>

          <div class="lv-doc-meta">
            <span>上限 {{ maxCharsText }} 字</span>
            <span v-if="overLimit" class="is-warn">已超出上限，请精简后再生成</span>
            <span v-else>也可以从案件台账复制案情后粘贴到上面</span>
          </div>

          <el-button
            type="primary"
            class="lv-run-btn"
            icon="el-icon-magic-stick"
            :loading="generating"
            :disabled="!canRun"
            @click="generate"
          >生成检索式</el-button>

        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">
            红线：只做「要素拆解 → 检索式 → 跳官方库」，不抓取裁判文书、不编造案号与裁判要旨；裁判文书网与人民法院案例库均需登录后查看结果。
          </span>
        </div>
      </section>

      <!-- 右：检索方案 -->
      <section class="lv-panel lv-result-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3 class="lv-result-title">检索方案</h3>
            <span v-if="hasPlan && plan.summary" class="count">
              要素 {{ plan.facets.length }} 项 · 预设 {{ plan.presets.length }} 套 · 法条 {{ plan.lawChips }} 条
            </span>
          </div>
          <div class="lv-panel-tools">
            <span class="lv-toolbar-meta">{{ hasPlan && plan.summary ? '已生成三套检索式' : '待生成' }}</span>
            <span v-if="hasPlan && plan.summary" class="lv-mini-note">{{ plan.summary.typeLabel }} · {{ plan.summary.amountText }}</span>
          </div>
        </div>
        <div class="lv-panel-body lv-result-body">
          <div v-if="!hasPlan && !generating" class="lv-state">
            <div class="lv-empty">
              <span class="lv-empty-mark">检</span>
              <div class="lv-empty-title">左侧写入案情，点「生成检索式」</div>
              <div class="lv-empty-desc">识别案由、抽取要素与争议焦点，输出精确式 / 宽松式 / 争点式三套检索式，可直接跳官方库。</div>
              <div class="lv-empty-actions">
                <el-button size="small" icon="el-icon-document-copy" @click="loadSample">载入示例</el-button>
                <el-button size="small" type="primary" icon="el-icon-magic-stick" :disabled="!formChars" @click="generate">生成检索式</el-button>
              </div>
            </div>
            <ol class="lv-steps">
              <li>识别案由，抽取 6 类要素（合同类型、履行、金额、违约、质量、争议）与争议焦点；</li>
              <li>输出三套检索式：精确式 / 宽松式 / 争点式，可逐项勾选要素实时重算；</li>
              <li>给出该案由的裁判口径与比对要点，点按钮直接跳官方库检索。</li>
            </ol>
          </div>

          <div v-if="generating" class="lv-loading">
            <div class="lv-loading-line">
              <i class="el-icon-loading" />
              <span>{{ loadingText }}</span>
            </div>
            <lv-skeleton type="text" :rows="6" />
          </div>

          <div v-if="hasPlan && plan.summary" class="lv-section-title">
            结论摘要
            <span class="en">SUMMARY</span>
          </div>
          <div v-if="hasPlan && plan.summary" class="lv-summary">
            <span class="lv-pill lv-pill--seal">{{ plan.summary.typeLabel }}</span>
            <span class="lv-pill lv-pill--muted">要素 {{ plan.facets.length }} 项</span>
            <span class="lv-pill lv-pill--muted">争议焦点 {{ plan.summary.focuses }} 项</span>
            <span class="lv-pill lv-pill--muted">相关法条 {{ plan.lawChips }} 条</span>
            <span class="lv-pill lv-pill--muted">涉诉金额 {{ plan.summary.amountText }}</span>
            <span class="lv-pill lv-pill--muted">案情 {{ formChars }} 字</span>
          </div>

          <div v-if="hasPlan" class="lv-section-title">
            检索明细
            <span class="en">DETAIL</span>
          </div>

          <!-- 引擎渲染宿主：检索式 / 三套预设 / 裁判口径 / 法条 chip / 比对要点都由引擎写进来 -->
          <div ref="resultHost" id="clsResult" class="lv-engine lv-result-host hidden" />

        </div>
        <div class="lv-panel-foot">
          <span v-if="hasPlan" class="lv-foot-hint">
            检索式可直接粘贴到裁判文书网「全文检索」或人民法院案例库搜索框；本页只负责生成检索式并跳转官方库，不代抓数据、不转存文书。
          </span>
          <span v-else class="lv-foot-hint">生成后会给出三套检索式与裁判口径，全部在本机运算，不上传案情。</span>
        </div>
      </section>
    </div>

    <!-- 引擎要求的旧 id：caselaw.js 的 initCaseLaw() 按这些 id 绑定事件、按 .value 读案由 -->
    <div class="lv-engine-triggers" aria-hidden="true">
      <select id="clsType" v-model="form.type">
        <option v-for="item in typeOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
      </select>
      <button id="btnClsRun" type="button" tabindex="-1">生成检索式</button>
      <button id="btnClsClear" type="button" tabindex="-1">清空</button>
    </div>

    <!-- 保存检索 -->
    <el-dialog title="保存检索" :visible.sync="saveVisible" width="460px" append-to-body>
      <el-form label-position="top" size="small">
        <el-form-item label="检索关键词（必填，后端按此字段检索）">
          <el-input v-model="saveForm.keywords" maxlength="240" show-word-limit placeholder="例：设备采购合同 逾期交付 违约金 质量异议" />
        </el-form-item>
        <el-form-item label="备注（选填）">
          <el-input v-model="saveForm.remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="案件简称、检索目的等" />
        </el-form-item>
      </el-form>
      <div class="lv-save-meta" v-if="plan">
        将保存：{{ plan.summary ? plan.summary.typeLabel : '' }} · 要素 {{ plan.facets.length }} 项 · 预设 {{ plan.presets.length }} 套 · 检索式 {{ plan.query.length }} 字
      </div>
      <span slot="footer">
        <el-button size="small" @click="saveVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitSave">保存到服务端</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { addCaselawQuery } from '@/api/lvheng/analytics'
import {
  CASE_TYPE_OPTIONS,
  CASELAW_SAMPLE,
  MAX_INPUT_CHARS,
  caseEngineReady,
  caselawEngineReady,
  engineVersion,
  charCount,
  collectLawPairs,
  prefetchArticles,
  runAnalysis,
  summaryOf,
  readCaseText,
  caselawSavePayload,
  readSearchQuery,
  readFacets,
  readPresets,
  countLawChips,
  bindEngineModalClose
} from '@/lvheng/case-study'
import LvSkeleton from '@/components/LvSkeleton'

function errorText(err) {
  if (!err) return '未知错误'
  return err.message || String(err)
}

export default {
  name: 'LvCaseLaw',
  components: { LvSkeleton },
  data() {
    return {
      typeOptions: CASE_TYPE_OPTIONS,
      maxChars: MAX_INPUT_CHARS,
      form: { text: '', type: 'auto' },
      generating: false,
      hasPlan: false,
      plan: null,
      engineText: '检测中',
      loadingText: '正在拆解要素…',
      saveVisible: false,
      saving: false,
      saveForm: { keywords: '', remark: '' }
    }
  },
  computed: {
    formChars() {
      return charCount(this.form.text)
    },
    maxCharsText() {
      return this.maxChars.toLocaleString('zh-CN')
    },
    overLimit() {
      return this.formChars > this.maxChars
    },
    canRun() {
      return this.formChars > 0 && !this.overLimit && !this.generating
    }
  },
  mounted() {
    bindEngineModalClose()
    this.engineText = caselawEngineReady() ? (engineVersion() || '规则引擎') : '未加载'
    this.$nextTick(() => {
      this.bindEngine()
      this.importFromAnalysis()
    })
  },
  methods: {
    /**
     * 接管引擎：caselaw.js 是 IIFE，只导出 window.initCaseLaw()，它按旧 id
     * （#clsText / #clsType / #btnClsRun ...）绑定事件；页面照旧渲染这些节点，
     * 但真正的「生成检索式」按钮在左侧卡片里，由本页先预取法条原文、再点隐藏的
     * #btnClsRun 触发引擎自己的 runSearch()，避免重复绑定导致跑两遍。
     */
    bindEngine() {
      if (this._engineBound) return
      if (typeof window.initCaseLaw !== 'function') {
        this.$message.error('类案检索引擎未加载（caselaw.js），请刷新页面后重试')
        return
      }
      try {
        window.initCaseLaw()
        this._engineBound = true
      } catch (e) {
        this.$message.error('引擎初始化失败：' + errorText(e))
      }
    },
    onTextInput() {
      if (this.hasPlan && this.plan && this.formChars !== (this.plan.summary ? this.plan.summary.chars : this.formChars)) {
        this.stale = true
      }
    },
    loadSample() {
      this.form.text = CASELAW_SAMPLE
      this.form.type = 'auto'
      this.$message.success('已载入示例案情（设备采购逾期交付），可直接点「生成检索式」')
    },
    clearAll() {
      const clearBtn = document.getElementById('btnClsClear')
      if (clearBtn) clearBtn.click()
      this.form.text = ''
      this.form.type = 'auto'
      this.hasPlan = false
      this.plan = null
    },
    importFromAnalysis() {
      const text = readCaseText()
      if (!text) return
      if (String(this.form.text || '').trim()) return
      this.form.text = text
      const from = this.$route && this.$route.query ? this.$route.query.from : ''
      this.$nextTick(() => {
        if (from === 'analysis') {
          this.$message.success('已带入案情，正在生成检索式')
          this.generate()
        } else {
          this.$message.info('已带入案情，点「生成检索式」即可')
        }
      })
    },
    async generate() {
      if (!this.canRun) return
      const text = String(this.form.text || '').trim()
      if (!text) {
        this.$message.warning('请先粘贴案情或输入关键词')
        return
      }
      if (!caseEngineReady() || typeof window.initCaseLaw !== 'function') {
        this.$message.error('引擎未加载，请刷新页面后重试')
        return
      }
      const trigger = document.getElementById('btnClsRun')
      if (!trigger) {
        this.$message.error('引擎触发节点缺失（#btnClsRun），请刷新页面')
        return
      }

      this.generating = true
      try {
        // 1) 预取法条原文：caselaw 的相关法条会过滤掉「本地取不到原文」的条文，
        //    不预取的话「相关法条」会明显偏少（pickRelated 里的 getArticle 判断）
        const probe = runAnalysis(text, this.form.type, 'neutral')
        if (probe) {
          const pairs = collectLawPairs(probe, { broad: true })
          this.loadingText = pairs.length ? '正在预取 ' + pairs.length + ' 条法条原文…' : '正在拆解要素…'
          await prefetchArticles(pairs)
        }

        // 2) 交给引擎：runSearch → buildPlan → renderResult（检索式/预设/口径/法条/比对要点）
        this.loadingText = '正在生成检索式…'
        trigger.click()

        // 3) 读回引擎渲染出来的结果，供页头统计与保存检索用
        this.capturePlan()
        if (!this.hasPlan) {
          this.$message.warning('案情太短，没能拆出检索要素，建议补充合同类型、履行与争议事实')
        } else {
          this.$message.success('已生成 ' + this.plan.presets.length + ' 套检索式 · 相关法条 ' + this.plan.lawChips + ' 条')
        }
      } catch (e) {
        this.$message.error('生成失败：' + errorText(e))
      } finally {
        this.generating = false
      }
    },
    capturePlan() {
      const host = document.getElementById('clsResult')
      const query = readSearchQuery()
      if (!host || !query) {
        this.hasPlan = false
        this.plan = null
        return
      }
      const probe = runAnalysis(this.form.text, this.form.type, 'neutral')
      this.plan = {
        query: query,
        presets: readPresets(),
        facets: readFacets(),
        lawChips: countLawChips(),
        summary: probe ? summaryOf(probe) : null
      }
      // 引擎的 renderResult 会 remove('hidden')，这里兜一层，保证宿主可见
      host.classList.remove('hidden')
      this.hasPlan = true
    },
    exportReport() {
      const btn = document.getElementById('btnClsExport')
      if (btn) {
        btn.click()
      } else {
        this.$message.warning('还没生成检索式，先点「生成检索式」')
      }
    },
    openSave() {
      if (!this.hasPlan || !this.plan) return
      this.saveForm.keywords = this.plan.query ? this.plan.query.slice(0, 240) : ''
      this.saveForm.remark = ''
      this.saveVisible = true
    },
    async submitSave() {
      const keywords = String(this.saveForm.keywords || '').trim()
      if (!keywords) {
        this.$message.warning('检索关键词不能为空')
        return
      }
      if (!this.hasPlan) {
        this.$message.warning('还没有检索结果可保存')
        return
      }
      this.saving = true
      try {
        const payload = caselawSavePayload(this.form.text, this.form.type)
        payload.keywords = keywords.slice(0, 480)
        payload.remark = String(this.saveForm.remark || '')
        const res = await addCaselawQuery(payload)
        const id = res && res.data ? res.data.id : null
        this.saveVisible = false
        this.$message.success('检索记录已保存' + (id ? '（记录 #' + id + '）' : ''))
      } catch (e) {
        this.$message.error('保存失败：' + errorText(e))
      } finally {
        this.saving = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-caselaw-page {
  /* theme.scss 里 .lv-toolbar-meta 只定义在 .lv-toolbar 后代，panel 头里补一份 */
  .lv-toolbar-meta {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  /* .lv-foot-hint 目前只在 approval/My.vue 局部定义，这里补一份 */
  .lv-foot-hint {
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  .lv-grid {
    display: flex;
    gap: 16px;
    align-items: flex-start;
  }

  .lv-input-panel {
    flex: 0 0 520px;
    width: 520px;
  }

  .lv-result-panel {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-field {
    margin-bottom: 14px;

    & + .lv-field {
      margin-top: 0;
    }
  }

  .lv-label {
    display: block;
    font-size: 12px;
    color: var(--lv-ink-3);
    margin-bottom: 6px;
    letter-spacing: 0.02em;
  }

  .lv-label-note {
    color: var(--lv-ink-4);
    font-size: 11px;
    margin-left: 6px;
  }

  .lv-select {
    width: 100%;
  }

  .lv-doc-textarea {
    width: 100%;
    box-sizing: border-box;
    min-height: 320px;
    resize: vertical;
    padding: 12px 14px;
    font-family: var(--lv-sans);
    font-size: 13.5px;
    line-height: 1.95;
    color: var(--lv-ink);
    background: var(--lv-surface);
    border: 1px solid var(--lv-line);
    border-radius: 10px;
    outline: none;
    transition: border-color 0.16s ease, box-shadow 0.16s ease;

    &:focus {
      border-color: var(--lv-seal);
      box-shadow: 0 0 0 3px var(--lv-seal-line);
    }

    &::placeholder {
      color: var(--lv-ink-4);
    }
  }

  .lv-doc-meta {
    display: flex;
    justify-content: space-between;
    gap: 10px;
    flex-wrap: wrap;
    margin: 8px 0 14px;
    font-size: 11.5px;
    color: var(--lv-ink-4);

    .is-warn {
      color: var(--lv-high);
      font-weight: 600;
    }
  }

  .lv-run-btn {
    width: 100%;
    letter-spacing: 0.08em;
  }

  .lv-result-body {
    min-height: 460px;
  }

  .lv-state {
    padding: 24px 0 8px;
  }

  .lv-steps {
    margin: 6px 0 0;
    padding-left: 18px;
    font-size: 12px;
    line-height: 2;
    color: var(--lv-ink-3);
  }

  .lv-loading {
    padding: 4px 0 8px;
  }

  .lv-loading-line {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 12px;
    font-size: 12.5px;
    color: var(--lv-ink-3);
  }

  .lv-summary {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin: 0 0 14px;
    padding-bottom: 12px;
    border-bottom: 1px dashed var(--lv-line-2);
  }

  .lv-result-host {
    width: 100%;
  }

  .lv-summary + .lv-section-title {
    margin-top: 16px;
  }

  .lv-mini-note {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-save-meta {
    margin-top: 4px;
    padding: 8px 10px;
    font-size: 11.5px;
    line-height: 1.7;
    color: var(--lv-ink-3);
    background: var(--lv-surface-2);
    border-radius: 8px;
  }

  /* 引擎旧 id 的隐藏宿主：#clsType 必须是原生 select（引擎按 .value 读），
     #btnClsRun / #btnClsClear 由本页 .click() 触发引擎自己的事件处理 */
  .lv-engine-triggers {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip: rect(0 0 0 0);
    white-space: nowrap;
  }

  ::v-deep .el-textarea__inner {
    font-family: var(--lv-sans);
  }

  @media (max-width: 1100px) {
    .lv-grid {
      flex-direction: column;
    }

    .lv-input-panel {
      width: 100%;
      flex: 1 1 auto;
    }
  }
}
</style>
