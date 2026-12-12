<template>
  <div class="lv-page lv-check-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          法条核对
          <em>STATUTE VERIFY</em>
        </h2>
        <p class="lv-page-sub">
          核对某部法律的具体条号是否已收录，并返回条文原文；常用于引用前的效力与准确性校验。
        </p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-stat-chip">收录法律 <b>{{ stats.laws | num }}</b> 部</span>
        <span class="lv-stat-chip">收录条文 <b>{{ stats.articles | num }}</b> 条</span>
        <el-button size="small" @click="$router.push({ path: '/lv/law/search-page' })">去法条检索</el-button>
      </div>
    </div>

    <!-- 四张主指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">收录法律</div>
        <div class="lv-stat-value">{{ stats.laws | num }}</div>
        <div class="lv-stat-foot">单位：部 · 现行有效</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">收录条文</div>
        <div class="lv-stat-value">{{ stats.articles | num }}</div>
        <div class="lv-stat-foot">单位：条 · 可直接按条号核对</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已废止</div>
        <div class="lv-stat-value">{{ stats.retired | num }}</div>
        <div class="lv-stat-foot">单位：部 · 仅作历史对照</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本次核对</div>
        <div
          class="lv-stat-value"
          :class="stateKind === 'found' ? 'is-pass' : (stateKind === 'no_such_article' ? 'is-high' : (stateKind ? 'is-seal' : ''))"
        >
          {{ result ? stateLabel : '待核对' }}
        </div>
        <div class="lv-stat-foot">
          {{ result && result.no ? ('第 ' + result.no + ' 条') : '三种结果：已收录 / 未收录 / 无此条号' }}
        </div>
      </div>
    </div>

    <!-- 条件 + 结果 -->
    <div class="lv-panel lv-result-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>核对结果</h3>
          <span v-if="result && result.no" class="count">{{ result.lawName || result.law }} · 第 {{ result.no }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <span v-if="result" class="lv-pill" :class="statePill">{{ stateLabel }}</span>
          <el-tag v-if="result && result.lawStatus" size="mini" :type="lawStatusTagType(result.lawStatus)">
            {{ lawStatusLabel(result.lawStatus) }}
          </el-tag>
        </div>
      </div>

      <!-- 条件：法律名称 + 条号 + 核对 -->
      <div class="lv-toolbar lv-toolbar--inset lv-check-bar">
        <el-form ref="form" :model="form" inline class="lv-check-form" @submit.native.prevent>
          <el-form-item label="法律名称" class="lv-check-item">
            <el-input
              v-model="form.law"
              placeholder="全称或简称，如「民法典」"
              clearable
              class="lv-check-input lv-check-input--law"
              @keyup.enter.native="doCheck"
            >
              <i slot="prefix" class="el-icon-reading" />
            </el-input>
          </el-form-item>
          <el-form-item label="条号" class="lv-check-item">
            <el-input
              v-model="form.no"
              placeholder="如「151」或「第一百五十一条」"
              clearable
              class="lv-check-input lv-check-input--no"
              @keyup.enter.native="doCheck"
            >
              <i slot="prefix" class="el-icon-notebook-1" />
            </el-input>
          </el-form-item>
          <el-button
            type="primary"
            icon="el-icon-search"
            :loading="checking"
            class="lv-check-submit"
            @click="doCheck"
          >核 对</el-button>
        </el-form>

        <div class="lv-check-examples">
          <span class="lv-check-examples-label">示例</span>
          <button
            v-for="item in examples"
            :key="item.label"
            type="button"
            class="lv-chip"
            @click="fillExample(item)"
          >{{ item.label }}</button>
        </div>
        <div class="lv-check-hint">
          支持中文条号，系统自动转换为阿拉伯数字后查询（后端仅识别数字条号）。
        </div>
      </div>

      <div class="lv-panel-body lv-result-body">
        <!-- 查询中：骨架屏 -->
        <lv-skeleton v-if="checking" type="text" :rows="6" />

        <!-- 空态 -->
        <div v-else-if="!result && !error" class="lv-empty">
          <div class="lv-empty-mark">核</div>
          <div class="lv-empty-title">先填一条要核对的法条</div>
          <div class="lv-empty-desc">在上方填法律名称与条号后点「核对」；也可以直接点下面的示例，看看核对结果长什么样。</div>
          <div class="lv-empty-actions">
            <el-button
              v-for="item in examples"
              :key="'e-' + item.label"
              size="small"
              @click="fillExample(item)"
            >{{ item.label }}</el-button>
          </div>
        </div>

        <!-- 请求失败 -->
        <div v-else-if="error" class="lv-empty">
          <div class="lv-empty-mark"><i class="el-icon-warning-outline" /></div>
          <div class="lv-empty-title">核对请求失败</div>
          <div class="lv-empty-desc">{{ error }}</div>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" plain @click="doCheck">重试</el-button>
          </div>
        </div>

        <!-- 命中 -->
        <template v-else-if="stateKind === 'found'">
          <div class="lv-hit">
            <div class="lv-hit-head">
              <span class="lv-pill lv-pill--pass">
                <i class="el-icon-circle-check" /> 已收录
              </span>
              <span class="lv-hit-no">第 {{ result.article.no }} 条</span>
              <span class="lv-hit-law">{{ result.lawName }}</span>
            </div>
            <div class="lv-article-body lv-hit-text">{{ result.article.content }}</div>
            <div class="lv-hit-note">
              条文原文取自 LawinJ 法条库，正式引用前请再与官方发布文本核对一次。
            </div>
            <div class="lv-hit-actions">
              <el-button size="small" type="primary" icon="el-icon-document-copy" @click="copyResult">
                复制条文
              </el-button>
              <el-button size="small" @click="openInSearch">在检索中查看</el-button>
            </div>
          </div>
        </template>

        <!-- 未收录 / 条号不存在：三态中的另两态，各给「为什么 / 怎么办」 -->
        <template v-else>
          <div class="lv-verdict" :class="'is-' + stateKind">
            <div class="lv-verdict-head">
              <span class="lv-pill" :class="statePill">{{ stateLabel }}</span>
              <h4 class="lv-verdict-title">{{ missTitle }}</h4>
            </div>
            <div class="lv-verdict-row">
              <span class="lv-verdict-key">为什么</span>
              <p class="lv-verdict-text">{{ whyText }}</p>
            </div>
            <div class="lv-verdict-row">
              <span class="lv-verdict-key">怎么办</span>
              <p class="lv-verdict-text">{{ howText }}</p>
            </div>
            <div v-if="result.msg" class="lv-verdict-raw">{{ result.msg }}</div>
          </div>

          <!-- 该法未收录：给出相近/替代法律候选 -->
          <div v-if="stateKind === 'not_collected'" class="lv-candidates">
            <div class="lv-candidates-title">
              <i class="el-icon-warning-outline" /> 可能想找的法律
            </div>
            <button
              v-for="cand in result.candidates || []"
              :key="cand.id"
              type="button"
              class="lv-candidate"
              @click="openCandidate(cand)"
            >
              <span class="lv-candidate-name">{{ cand.name }}</span>
              <span class="lv-candidate-meta">
                <el-tag v-if="cand.status" size="mini" :type="lawStatusTagType(cand.status)">{{ lawStatusLabel(cand.status) }}</el-tag>
                <span>{{ cand.articleCount || 0 }} 条</span>
                <span v-if="cand.effectiveDate">施行 {{ cand.effectiveDate }}</span>
              </span>
              <i class="el-icon-arrow-right lv-candidate-go" />
            </button>
            <div v-if="!result.candidates || result.candidates.length === 0" class="lv-candidates-empty">
              暂无相近法律，可改用「法条检索」按关键词定位。
            </div>
          </div>

          <!-- 条号不存在：引导看该法全文 -->
          <div v-else class="lv-miss-actions">
            <el-button size="small" type="primary" plain @click="openInSearch">
              查看《{{ result.lawShort || result.lawName }}》全部条文
            </el-button>
          </div>
        </template>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">条号支持「151」或「第一百五十一条」，中文条号自动转数字再查。</span>
        <span class="lv-foot-hint">核对结果仅供参考，正式引用请以官方发布文本为准。</span>
      </div>
    </div>
  </div>
</template>

<script>
import { checkLawArticle, getLawStats } from '@/api/lvheng/law'
import { cnNumberToArabic, lawStatusLabel, lawStatusTagType, copyText } from '@/lvheng/utils'
import LvSkeleton from '@/components/LvSkeleton'

export default {
  name: 'LvLawCheck',
  components: { LvSkeleton },
  filters: {
    num(value) {
      if (value === null || value === undefined || value === '') return '0'
      return String(value).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    }
  },
  data() {
    return {
      stats: { laws: 0, articles: 0, retired: 0 },
      form: {
        law: '民法典',
        no: '第一百五十一条'
      },
      checking: false,
      error: '',
      result: null,
      examples: [
        { label: '民法典 · 第一百五十一条', law: '民法典', no: '第一百五十一条' },
        { label: '劳动合同法 · 第八十二条', law: '劳动合同法', no: '第八十二条' },
        { label: '合同法 · 第一百五十一条（已废止）', law: '合同法', no: '第一百五十一条' }
      ]
    }
  },
  computed: {
    /** 三态：found 已收录 / not_collected 本库未收录 / no_such_article 条号不存在 */
    stateKind() {
      if (!this.result) return ''
      if (this.result.found) return 'found'
      if (this.result.reason === 'no_such_article') return 'no_such_article'
      return 'not_collected'
    },
    stateLabel() {
      if (this.stateKind === 'found') return '已收录'
      if (this.stateKind === 'no_such_article') return '条号不存在'
      return '本库未收录'
    },
    statePill() {
      if (this.stateKind === 'found') return 'lv-pill--pass'
      if (this.stateKind === 'no_such_article') return 'lv-pill--high'
      return 'lv-pill--mid'
    },
    missTitle() {
      if (!this.result) return ''
      if (this.stateKind === 'not_collected') {
        return '本库未收录《' + (this.result.law || '') + '》'
      }
      return '《' + (this.result.lawName || this.result.law) + '》没有第 ' + this.result.no + ' 条'
    },
    whyText() {
      if (!this.result) return ''
      if (this.stateKind === 'not_collected') {
        return 'LawinJ 法条库只收现行有效法律，未收录这部法规，因此无法给出条号对应的原文与效力状态。'
      }
      return '这部法律已经收录，但条文范围内查不到这个条号——常见原因是条号写错、该条已被修正删除，或这部法律的总条数少于该条号。'
    },
    howText() {
      if (!this.result) return ''
      if (this.stateKind === 'not_collected') {
        return '在下方候选里选择对应的现行法律再核对；或改用「法条检索」按关键词定位。引用时请以官方发布文本为准。'
      }
      return '先核对条号（支持「151」或「第一百五十一条」）；再点下面的按钮打开该法全文，对照目录确认条号与条文。'
    }
  },
  created() {
    this.loadStats()
  },
  methods: {
    lawStatusLabel,
    lawStatusTagType,

    loadStats() {
      getLawStats().then((res) => {
        this.stats = res.data || { laws: 0, articles: 0, retired: 0 }
      }).catch(() => {})
    },

    fillExample(item) {
      this.form.law = item.law
      this.form.no = item.no
      this.doCheck()
    },

    doCheck() {
      const law = (this.form.law || '').trim()
      const rawNo = (this.form.no || '').trim()
      if (!law) {
        this.$message.warning('请填写法律名称')
        return
      }
      if (!rawNo) {
        this.$message.warning('请填写条号')
        return
      }

      // 中文条号 → 阿拉伯数字（后端 /lv/law/check 只识别数字）
      const no = cnNumberToArabic(rawNo)
      if (no === null || no === undefined || isNaN(no)) {
        this.$message.warning('条号格式无法识别，请输入「151」或「第一百五十一条」')
        return
      }

      this.checking = true
      this.error = ''

      checkLawArticle(law, no).then((res) => {
        this.result = res.data || null
      }).catch((err) => {
        this.error = (err && err.message) ? err.message : '网络异常，请稍后重试'
        this.result = null
      }).finally(() => {
        this.checking = false
      })
    },

    copyResult() {
      if (!this.result || !this.result.article) return
      copyText(this.result.article.content).then((ok) => {
        if (ok) {
          this.$message.success('条文已复制')
        } else {
          this.$message.error('复制失败，请手动选择文本复制')
        }
      })
    },

    /* 跳到「法条检索」页面并定位到该法条文 */
    goLaw(lawId, lawName, lawShort, no) {
      if (!lawId) return
      this.$router.push({
        path: '/lv/law/search-page',
        query: {
          lawId: String(lawId),
          lawName: lawName || '',
          lawShort: lawShort || '',
          no: no ? String(no) : ''
        }
      })
    },

    openInSearch() {
      if (!this.result) return
      const article = this.result.article || {}
      const lawId = article.lawId || this.result.lawId
      if (lawId) {
        this.goLaw(lawId, this.result.lawName, this.result.lawShort || (article.lawShort || ''), this.result.no)
        return
      }
      // 未命中且无 article.lawId 时，退化为按名称检索
      this.$router.push({
        path: '/lv/law/search-page',
        query: { q: this.result.lawName || this.result.law }
      })
    },

    openCandidate(cand) {
      this.goLaw(cand.id, cand.name, cand.shortName, '')
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-check-page {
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

  /* 条件条：嵌在结果面板顶部，一行放完，窄屏才换行 */
  .lv-check-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .lv-check-form {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;

    ::v-deep .el-form-item {
      margin-bottom: 0;
      margin-right: 0;
      display: flex;
      align-items: center;
    }

    ::v-deep .el-form-item__label {
      padding-right: 8px;
      font-size: var(--lv-fs-meta);
      color: var(--lv-ink-3);
      line-height: 34px;
    }

    ::v-deep .el-input__inner {
      height: 34px;
      line-height: 34px;
      border-radius: var(--lv-r-sm);
    }
  }

  .lv-check-input {
    &--law {
      width: 236px;
    }

    &--no {
      width: 206px;
    }
  }

  .lv-check-submit {
    margin-left: 2px;
  }

  .lv-check-examples {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    padding-top: 10px;
    border-top: 1px dashed var(--lv-line-2);
  }

  .lv-check-examples-label {
    font-size: var(--lv-fs-meta);
    letter-spacing: .1em;
    color: var(--lv-ink-4);
  }

  .lv-chip {
    border: 1px solid var(--lv-line-2);
    background: var(--lv-surface-2);
    color: var(--lv-ink-2);
    font-size: 11.5px;
    padding: 3px 10px;
    border-radius: 999px;
    cursor: pointer;
    transition: border-color var(--lv-dur-1) var(--lv-ease), background var(--lv-dur-1) var(--lv-ease),
      color var(--lv-dur-1) var(--lv-ease);

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-seal-soft);
      color: var(--lv-seal);
    }
  }

  .lv-check-hint {
    font-size: 11.5px;
    line-height: 1.6;
    color: var(--lv-ink-4);
  }

  .lv-result-body {
    min-height: 320px;
  }

  /* 命中：绿边纸面 */
  .lv-hit {
    border: 1px solid var(--lv-line-2);
    border-left: 3px solid var(--lv-pass);
    border-radius: var(--lv-r-md);
    padding: 16px 18px;
    background: linear-gradient(180deg, var(--lv-surface), var(--lv-pass-bg));
  }

  .lv-hit-head {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
    margin-bottom: 10px;
  }

  .lv-hit-no {
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-lead);
    font-weight: 600;
    color: var(--lv-seal);
  }

  .lv-hit-law {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
  }

  .lv-hit-text {
    font-size: var(--lv-fs-lead);
    line-height: 1.85;
    color: var(--lv-ink);
  }

  .lv-hit-note {
    margin-top: 12px;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  .lv-hit-actions {
    margin-top: 16px;
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
  }

  /* 未命中：为什么 / 怎么办 */
  .lv-verdict {
    border: 1px solid var(--lv-line-2);
    border-left: 3px solid var(--lv-mid);
    border-radius: var(--lv-r-md);
    padding: 15px 18px 16px;
    background: var(--lv-surface-2);

    &.is-not_collected {
      border-left-color: var(--lv-mid);
      background: linear-gradient(180deg, var(--lv-surface), var(--lv-mid-bg));
    }

    &.is-no_such_article {
      border-left-color: var(--lv-high);
      background: linear-gradient(180deg, var(--lv-surface), var(--lv-high-bg));
    }
  }

  .lv-verdict-head {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
    margin-bottom: 12px;
  }

  .lv-verdict-title {
    margin: 0;
    font-size: var(--lv-fs-lead);
    font-weight: 600;
    color: var(--lv-ink);
    letter-spacing: .01em;
  }

  .lv-verdict-row {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    padding: 5px 0;
  }

  .lv-verdict-key {
    flex: none;
    width: 48px;
    font-size: 11.5px;
    letter-spacing: .06em;
    color: var(--lv-ink-4);
    line-height: 1.85;
  }

  .lv-verdict-text {
    margin: 0;
    flex: 1;
    min-width: 0;
    font-size: var(--lv-fs-body);
    line-height: 1.85;
    color: var(--lv-ink-2);
  }

  .lv-verdict-raw {
    margin-top: 10px;
    padding-top: 9px;
    border-top: 1px dashed var(--lv-line-2);
    font-size: 11.5px;
    line-height: 1.7;
    color: var(--lv-ink-4);
    white-space: pre-line;
  }

  /* 候选法律 */
  .lv-candidates {
    margin-top: 16px;
  }

  .lv-candidates-title {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
    margin-bottom: 9px;
  }

  .lv-candidate {
    width: 100%;
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 10px 12px;
    margin-bottom: 8px;
    border: 1px solid var(--lv-line-2);
    border-radius: 10px;
    background: var(--lv-surface);
    cursor: pointer;
    text-align: left;
    transition: border-color var(--lv-dur-1) var(--lv-ease), background var(--lv-dur-1) var(--lv-ease);

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-seal-soft);

      .lv-candidate-name {
        color: var(--lv-seal);
      }
    }
  }

  .lv-candidate-name {
    font-size: var(--lv-fs-body);
    font-weight: 600;
    color: var(--lv-ink);
    flex: 1;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .lv-candidate-meta {
    display: flex;
    align-items: center;
    gap: 10px;
    flex: none;
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-candidate-go {
    flex: none;
    color: var(--lv-ink-4);
  }

  .lv-candidates-empty {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
    padding: 6px 2px;
  }

  .lv-miss-actions {
    margin-top: 14px;
  }

  .lv-empty-actions {
    flex-wrap: wrap;
  }
}

@media (max-width: 860px) {
  .lv-check-page {
    .lv-check-form {
      ::v-deep .el-form-item {
        width: 100%;
      }
    }

    .lv-check-input {
      &--law,
      &--no {
        width: 100%;
      }
    }
  }
}
</style>
