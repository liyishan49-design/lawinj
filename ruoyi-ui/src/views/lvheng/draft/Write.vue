<template>
  <div ref="draftRoot" class="lv-page lv-draft-page lv-engine">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          文书撰写
          <em>LEGAL DRAFTING</em>
        </h2>
        <p class="lv-page-sub">
          选模板 → 填要素 → 生成初稿。生成的文书可直接在预览区修改，一键复制或导出 Word / txt，并自动写入历史记录。
        </p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-stat-chip">模板 <b>{{ templateCount }}</b> 类</span>
        <span v-if="contractChars" class="lv-stat-chip" :title="contractTitle">
          当前合同 <b>{{ contractChars | num }}</b> 字
        </span>
        <el-button size="small" icon="el-icon-document-copy" @click="importFromContract">从合同带入</el-button>
        <el-button size="small" icon="el-icon-time" @click="openHistory">打开历史记录</el-button>
        <el-button class="lv-ask-kb" size="small" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
      </div>
    </div>

    <!-- 四张主指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">模板类型</div>
        <div class="lv-stat-value">{{ templateCount }}</div>
        <div class="lv-stat-foot">类 · 切换模板即换字段</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">当前合同</div>
        <div class="lv-stat-value">{{ contractChars || '—' }}</div>
        <div class="lv-stat-foot">字 · 「从合同带入」自动填当事人</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">首行缩进</div>
        <div class="lv-stat-value">{{ indentOn ? '开' : '关' }}</div>
        <div class="lv-stat-foot">预览纸面排版</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">生成状态</div>
        <div class="lv-stat-value" :class="{ 'is-seal': generating }">{{ generating ? '排版中' : '待生成' }}</div>
        <div class="lv-stat-foot">生成后自动写入历史记录</div>
      </div>
    </div>

    <div class="draft-layout">
      <!-- 左：模板列表（内容由引擎 initDraft 渲染，Vue 永不接管其子节点） -->
      <aside class="lv-panel tpl-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>文书模板</h3>
            <span class="count">{{ templateCount }} 类</span>
          </div>
        </div>
        <div class="lv-panel-body tpl-body">
          <div id="tplList" class="tpl-list"></div>
        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">9 类常用诉讼与非诉文书，切换模板时右侧字段自动更新。</span>
        </div>
      </aside>

      <!-- 右：模板说明 + 动态表单 + 预览 -->
      <section class="draft-main">
        <div class="lv-panel form-panel">
          <div class="lv-panel-head">
            <div class="lv-panel-title">
              <h3 id="tplTitle">文书要素</h3>
            </div>
            <div class="lv-panel-tools">
              <el-button id="btnFillDemo" size="mini" icon="el-icon-magic-stick">填入示例</el-button>
              <el-button id="btnResetForm" size="mini" icon="el-icon-refresh-left">清空表单</el-button>
            </div>
          </div>
          <div class="lv-panel-body">
            <p id="tplHint" class="hint"></p>
            <form id="draftForm" class="form-grid" autocomplete="off" @submit.prevent></form>
          </div>
          <div class="lv-panel-foot">
            <div id="tplBasis" class="foot-left basis-inline"></div>
            <el-button id="btnGenerate" type="primary" icon="el-icon-edit-outline" @click.native="onGenerateClick">生成文书</el-button>
          </div>
        </div>

        <!-- 预览面板：初始 hidden，显隐完全交给引擎 generateDoc() -->
        <div id="docPanel" class="lv-panel doc-panel hidden">
          <div class="lv-panel-head">
            <div class="lv-panel-title">
              <h3>文书预览</h3>
              <span class="count">可直接编辑</span>
            </div>
            <div class="lv-panel-tools">
              <el-checkbox v-model="indentOn" class="lv-indent-switch" @change="applyIndent">首行缩进</el-checkbox>
              <el-button id="btnCopyDoc" size="mini" icon="el-icon-copy-document">复制全文</el-button>
              <el-button id="btnDownloadDoc" size="mini" icon="el-icon-tickets">导出 Word</el-button>
              <el-button id="btnDownloadTxt" size="mini" icon="el-icon-document">导出 txt</el-button>
            </div>
          </div>
          <div class="lv-panel-body doc-body">
            <!-- 生成中：引擎同步写完预览，这里盖一层骨架屏做「正在排版」的过渡 -->
            <div v-if="generating" class="doc-generating">
              <lv-skeleton type="text" :rows="8" />
            </div>
            <div id="docPreview" class="doc-preview" contenteditable="true" spellcheck="false"></div>
          </div>
          <div class="lv-panel-foot doc-foot">
            <div class="foot-left"><span class="lv-foot-hint">预览区可直接编辑；字数按非空白字符统计。</span></div>
            <div id="docStat" class="doc-stat lv-tabular"></div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script>
/**
 * 律衡 · 文书撰写
 *
 * 接入范式同「合同审查」：Vue 只负责页面外壳与两个增强按钮，文书引擎
 * public/lvheng/js/draft.js 负责模板列表、动态表单、生成、复制、导出与历史入库。
 * 因此 #tplList / #draftForm / #docPreview / #docPanel 只能作为「空容器」交给引擎写
 * innerHTML：不能写成 el-组件、不能用 v-if 卸载、不能给它们塞子节点，否则引擎会
 * 被 Vue 的 patch 抹掉。
 */

/** 「从合同带入」：合同标题 → 各模板的当事人字段（9 个模板的字段 key 各不相同） */
const CONTRACT_FIELD_MAP = {
  complaint: { key: 'plaintiff', label: '原告名称' },
  'lawyer-letter': { key: 'client', label: '委托人' },
  termination: { key: 'sender', label: '通知方' },
  dunning: { key: 'creditor', label: '债权人（发函方）' },
  'labor-arb': { key: 'respondent', label: '被申请人（单位）' },
  defense: { key: 'respondent', label: '答辩人' },
  preservation: { key: 'applicant', label: '申请人（原告）' },
  jurisdiction: { key: 'applicant', label: '异议人（被告）' },
  poa: { key: 'principal', label: '委托人' }
}

/** 合同审查页写入的当前合同（src/lvheng/contract-store.js 的 STORE_KEY） */
const CONTRACT_STORE_KEY = 'lv_current_contract'

import LvSkeleton from '@/components/LvSkeleton'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { insertIntoContentEditable, rememberEditor, trackCaret, clearEditor } from '@/lvheng/workbench/nativeInsert'
import { openKbWithContext } from '@/lvheng/workbench/kb-open'
import editableMixin from '@/lvheng/workbench/editable'

export default {
  mixins: [editableMixin],
  name: 'LvDraftWrite',
  components: { LvSkeleton },
  filters: {
    num(n) {
      return Number(n || 0).toLocaleString('en-US')
    }
  },
  data() {
    return {
      templateCount: 9,
      indentOn: true,
      contractTitle: '',
      contractChars: 0,
      // 生成中：只用于骨架屏过渡，不影响引擎逻辑
      generating: false
    }
  },
  mounted() {
    this.initEngine()
    this.syncContractState()
    this.bindNativeInsert()
  },
  beforeDestroy() {
    this.unbindNativeInsert()
  },
  methods: {
    askKb() {
      openKbWithContext('文书起草')
    },
    /* ---------------- 原生光标插入（右侧口径抽屉的落点） ---------------- */
    bindNativeInsert() {
      this._onFocusIn = (e) => {
        const t = e && e.target
        if (t && t.id === 'docPreview') {
          rememberEditor(t)
          trackCaret(t)
        }
      }
      document.addEventListener('focusin', this._onFocusIn)
      const wb = useWorkbenchStore()
      wb.registerInsertHandler((text) => {
        const pv = document.getElementById('docPreview')
        if (!pv) return false
        return insertIntoContentEditable(pv, text)
      })
    },
    unbindNativeInsert() {
      if (this._onFocusIn) {
        document.removeEventListener('focusin', this._onFocusIn)
        this._onFocusIn = null
      }
      const pv = document.getElementById('docPreview')
      if (pv) clearEditor(pv)
      useWorkbenchStore().registerInsertHandler(null)
    },
    /* ---------------- 引擎初始化 ---------------- */
    initEngine() {
      const root = this.$refs.draftRoot
      if (!root) return
      // 引擎的 addEventListener 不能重复执行：同一份 DOM 只 init 一次。
      // 用 DOM 标记（而非单纯 window 标记）判断，页面被真正重建后仍能重新初始化。
      if (root.dataset.draftInited === '1') return
      if (typeof window.initDraft !== 'function') {
        this.$message.error('文书引擎未加载：请确认 public/index.html 已引入 lvheng/js/draft.js')
        return
      }
      try {
        window.initDraft()
        root.dataset.draftInited = '1'
        window.__lvDraftInited = true
        const items = document.querySelectorAll('#tplList .tpl-item')
        if (items.length) this.templateCount = items.length
        // 生成后按「首行缩进」开关重排（引擎在同一个 click 事件里同步渲染，故 defer 到下一拍）
        const btnGen = document.getElementById('btnGenerate')
        if (btnGen) btnGen.addEventListener('click', this.onAfterGenerate, true)
      } catch (e) {
        this.$message.error('文书引擎初始化失败：' + ((e && e.message) || e))
        // eslint-disable-next-line no-console
        console.error('[lvheng/draft] initDraft failed', e)
      }
    },
    onAfterGenerate() {
      // 引擎的 generateDoc 在同一个 click 事件里同步写完 #docPreview，故 defer 到下一拍再按开关重排：
      // 勾选则补/保留两字缩进，取消则全文顶格；无条件执行，避免引擎漏缩进的长段落「秃头」。
      window.setTimeout(() => {
        this.applyIndent()
        // 生成初稿后把光标自动放进正文：用户可立刻续写，
        // 也可直接 Ctrl+J / 点选区浮条把口径插到原生光标处（阶段 3 要求 3）
        this.focusPreview()
        // 骨架屏至少停留约两帧，避免生成瞬间完全看不到反馈
        window.setTimeout(() => {
          this.generating = false
        }, 240)
      }, 0)
    },
    /**
     * 初稿生成后聚焦正文并落好光标。
     * 之前 #docPreview 在未生成时高度为 0，focus 了也没有可见光标，
     * 所以要等引擎把面板显示出来、正文有内容之后再做。
     */
    focusPreview() {
      const pv = document.getElementById('docPreview')
      if (!pv) return
      if (!String(pv.innerText || '').trim()) return
      const panel = document.getElementById('docPanel')
      if (panel && panel.classList.contains('hidden')) return
      pv.focus()
      const sel = window.getSelection()
      if (sel) {
        const range = document.createRange()
        range.selectNodeContents(pv)
        range.collapse(false) // 落到正文末尾，续写最常见
        sel.removeAllRanges()
        sel.addRange(range)
      }
      rememberEditor(pv)
      trackCaret(pv)
    },

    /** 「生成文书」点击：Vue 的 @click.native 先于引擎的 click 监听注册，故先置 true 让骨架屏出现 */
    onGenerateClick() {
      this.generating = true
      window.setTimeout(() => {
        // 兜底：引擎未渲染（如模板校验未通过）时不要让骨架屏常驻
        if (this.generating) {
          const pv = document.getElementById('docPreview')
          if (!pv || !String(pv.innerText || '').trim()) this.generating = false
        }
      }, 600)
    },

    /* ---------------- 首行缩进（中文公文观感） ---------------- */
    applyIndent() {
      const pv = document.getElementById('docPreview')
      if (!pv) return
      const text = String(pv.innerText || '').replace(/\r\n/g, '\n')
      if (!text.trim()) return
      const lines = text.split('\n')
      const title = (lines.shift() || '').trim()
      const body = []
      lines.forEach(line => {
        const lead = (line.match(/^[\s\u3000]*/) || [''])[0]
        const plain = line.slice(lead.length).replace(/[\s\u3000]+$/, '')
        if (!plain) {
          body.push('')
          return
        }
        // 条目行（一、/（一）/1.）与叙述段落缩进；当事人、案号、此致、落款等短行顶格
        const isItem = /^[（(]?[一二三四五六七八九十百\d]+[、）).．]/.test(plain)
        if (!this.indentOn) {
          body.push(plain) // 关掉缩进：正文一律顶格
        } else if (lead) {
          body.push(lead + plain) // 引擎已缩进的行原样保留
        } else if (isItem || plain.length >= 24) {
          body.push('\u3000\u3000' + plain)
        } else {
          body.push(plain)
        }
      })
      while (body.length && !body[0]) body.shift()
      while (body.length && !body[body.length - 1]) body.pop()
      pv.innerHTML =
        '<div class="doc-title">' + this.esc(title) + '</div>' + this.esc(body.join('\n'))
    },
    esc(s) {
      return String(s == null ? '' : s)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
    },

    /* ---------------- 当前合同（合同审查页共享状态） ---------------- */
    readContract() {
      let data = null
      try {
        const raw = window.localStorage.getItem(CONTRACT_STORE_KEY)
        data = raw ? JSON.parse(raw) : null
      } catch (e) {
        data = null
      }
      if (!data || typeof data !== 'object') return null
      const text = typeof data.text === 'string' ? data.text : ''
      const named = typeof data.title === 'string' ? data.title.trim() : ''
      return { text, title: named || this.guessTitle(text) }
    },
    syncContractState() {
      const c = this.readContract()
      this.contractTitle = c ? c.title : ''
      this.contractChars = c ? this.countChars(c.text) : 0
    },
    guessTitle(text) {
      const first =
        String(text || '')
          .split('\n')
          .map(s => s.trim())
          .filter(Boolean)[0] || ''
      return first.slice(0, 40)
    },
    countChars(s) {
      return String(s || '').replace(/\s/g, '').length
    },
    importFromContract() {
      const c = this.readContract()
      if (!c || !String(c.text).trim()) {
        this.$message.warning('还没有当前合同：请先到「合同审查」页粘入合同并完成审查（会自动记为当前合同）')
        return
      }
      this.contractTitle = c.title
      this.contractChars = this.countChars(c.text)
      const active = document.querySelector('#tplList .tpl-item.is-active')
      const tplId = (active && active.getAttribute('data-id')) || ''
      const map = CONTRACT_FIELD_MAP[tplId]
      if (!map) {
        this.$message.warning('当前模板没有可自动带入的当事人字段，请手动填写')
        return
      }
      const input = document.getElementById('f_' + map.key)
      if (!input) {
        this.$message.warning('当事人字段未就绪，请先在左侧重新选择一次模板')
        return
      }
      const replaced = !!String(input.value || '').trim()
      input.value = c.title
      // 用引擎统一的小气泡提示（#toastWrap），与「已填入示例内容」同一套观感
      const msg =
        '已从合同带入「' +
        c.title +
        '」（正文 ' +
        this.contractChars +
        ' 字）→ ' +
        map.label +
        (replaced ? '（原内容已替换）' : '')
      if (typeof window.toast === 'function') window.toast(msg, 2600)
      else this.$message.success(msg)
    },
    openHistory() {
      this.$router.push('/lv/history/list')
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-draft-page {
  padding-bottom: 24px;

  .lv-head-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  .lv-foot-hint {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  /* 两栏：左侧模板竖列 244px，右侧 = 表单 + 预览（预览生成后与表单并排） */
  .draft-layout {
    display: grid;
    grid-template-columns: 244px minmax(0, 1fr);
    gap: 16px;
    align-items: start;
  }

  .tpl-panel {
    position: sticky;
    top: 12px;
  }

  /* 模板列表交给引擎写 innerHTML，容器本身不再自带内边距（由 .lv-panel-body 提供） */
  .tpl-list {
    padding: 0;
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  /* 模板项做成左侧竖列的胶囊：选中态 = .lv-pill--seal 的朱红 */
  ::v-deep .tpl-item {
    border-radius: 999px;
    border-color: transparent;
    padding: 7px 14px;
    text-align: left;

    b {
      font-size: var(--lv-fs-body);
      font-weight: 500;
      letter-spacing: .01em;
    }

    i {
      font-size: 10.5px;
      margin-top: 2px;
      line-height: 1.5;
      color: var(--lv-ink-4);
    }

    &:hover {
      border-color: var(--lv-line-2);
      background: var(--lv-surface-2);
    }

    &.is-active {
      /* 覆盖 engine.css 的方角选中态，改为胶囊 + 朱红描边 */
      border-radius: 999px;
      border-color: var(--lv-seal-line);
      background: var(--lv-seal-soft);
      box-shadow: inset 0 0 0 1px var(--lv-seal-line);

      b {
        color: var(--lv-seal);
        font-weight: 600;
      }

      i {
        color: var(--lv-seal);
        opacity: .78;
      }
    }
  }

  /* 表单与预览：预览隐藏时表单独占一行，出现后并排 */
  .draft-main {
    display: flex;
    flex-direction: row;
    flex-wrap: wrap;
    gap: 16px;
    align-items: flex-start;
    min-width: 0;
  }

  .form-panel {
    flex: 1 1 340px;
    min-width: 300px;
  }

  .lv-panel-body .hint {
    margin: 0 0 12px;
  }

  /* 依据法条 chip 行：引擎写 innerHTML，这里只调间距 */
  .basis-inline {
    flex-wrap: wrap;
    gap: 6px;
    min-height: 22px;
  }

  .doc-panel {
    flex: 1 1 420px;
    min-width: 340px;
    min-height: 0;
    /* 引擎 generateDoc() 用 .hidden 控制显隐；这里只补一条，保证隐藏时表单能占满整行 */
    &.hidden {
      display: none;
    }
  }

  .doc-body {
    position: relative;
    padding: 18px;
    background: var(--lv-surface-2);
  }

  /* 生成中的骨架屏：盖住预览区（引擎同步渲染，视觉上像正在排版） */
  .doc-generating {
    position: absolute;
    inset: 0;
    z-index: 2;
    padding: 26px 24px;
    background: var(--lv-surface);
    border-radius: var(--lv-r-sm);
  }

  /* 纸面：白底 + 宋体 + 行高 1.9 + 阴影，像一张打印出来的纸 */
  .doc-preview {
    font-family: var(--lv-serif);
    font-size: 15px;
    line-height: 1.9;
    padding: 44px 52px 52px;
    min-height: 520px;
    background: var(--lv-surface);
    color: var(--lv-ink);
    border-radius: 2px;
    box-shadow: var(--lv-shadow-md);
    outline: 1px solid var(--lv-line-2);
    outline-offset: -1px;
  }

  /* 纸面上的标题（引擎写入 .doc-title）也用令牌色，深色模式不刺眼 */
  ::v-deep .doc-preview .doc-title {
    color: var(--lv-ink);
  }

  .doc-stat {
    font-size: 12px;
    color: var(--lv-ink-3);
  }

  .lv-indent-switch {
    margin-right: 4px;
  }

  ::v-deep .el-checkbox__label {
    font-size: 12px;
    color: var(--lv-ink-3);
  }

  @media (max-width: 1280px) {
    .draft-layout {
      grid-template-columns: 1fr;
    }

    .tpl-panel {
      position: static;
    }

    /* 窄屏：模板胶囊横排换行，省下一整列高度 */
    ::v-deep .tpl-list {
      flex-direction: row;
      flex-wrap: wrap;
    }

    .doc-panel {
      flex: 1 1 100%;
      min-width: 0;
    }
  }
}

/* 窄屏下预览留白收一点 */
@media (max-width: 900px) {
  .lv-draft-page .doc-preview {
    padding: 24px 20px 32px;
    min-height: 380px;
  }

  .lv-draft-page .doc-body {
    padding: 12px;
  }
}
</style>
