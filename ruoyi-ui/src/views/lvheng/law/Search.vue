<template>
  <div class="lv-page lv-search-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          法条检索
          <em>STATUTE SEARCH</em>
        </h2>
        <p class="lv-page-sub">
          在 {{ stats.articles | num }} 条条文中检索，或按法律名称进入全文；检索结果支持关键词高亮与一键复制。
        </p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-stat-chip">现行 <b>{{ stats.laws | num }}</b> 部</span>
        <span class="lv-stat-chip">条文 <b>{{ stats.articles | num }}</b> 条</span>
        <el-button size="small" @click="$router.push({ path: '/lv/law/check-page' })">法条核对</el-button>
      </div>
    </div>

    <!-- 四张主指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">收录法律</div>
        <div class="lv-stat-value">{{ stats.laws | num }}</div>
        <div class="lv-stat-foot">部 · 现行有效</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">收录条文</div>
        <div class="lv-stat-value">{{ stats.articles | num }}</div>
        <div class="lv-stat-foot">条 · 可全文关键词检索</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已废止</div>
        <div class="lv-stat-value">{{ stats.retired | num }}</div>
        <div class="lv-stat-foot">部 · 仅作历史对照</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">当前命中</div>
        <div class="lv-stat-value">{{ activeKeyword ? result.total : '—' }}</div>
        <div class="lv-stat-foot">{{ activeKeyword ? ('关键词「' + activeKeyword + '」') : '尚未检索' }}</div>
      </div>
    </div>

    <!-- 检索区：这一页的视觉主体 -->
    <div class="lv-panel lv-search-bar">
      <div class="lv-search-eyebrow">
        <span class="lv-search-lead">
          在 <b>{{ stats.articles | num }}</b> 条条文中检索
        </span>
        <span class="lv-search-enter-hint">按 <kbd class="lv-kbd">Enter</kbd> 开始检索</span>
      </div>
      <div class="lv-search-row">
        <el-input
          v-model="keyword"
          size="large"
          clearable
          class="lv-search-input"
          placeholder="输入条文关键词，如「表见代理」「违约金过高」「不可抗力」"
          @keyup.enter.native="doSearch"
          @clear="resetSearch"
        >
          <i slot="prefix" class="el-icon-search lv-search-icon" />
        </el-input>
        <el-button type="primary" size="large" class="lv-search-btn" :loading="searching" @click="doSearch">检 索</el-button>
      </div>
      <div class="lv-quick">
        <span class="lv-quick-label">常用</span>
        <button
          v-for="word in quickWords"
          :key="word"
          class="lv-quick-chip"
          @click="quickSearch(word)"
        >{{ word }}</button>
        <span class="lv-quick-hint">共 {{ stats.articles | num }} 条条文，命中结果最多显示前 50 条</span>
      </div>
    </div>

    <!-- 主体：左目录 / 右结果 -->
    <div class="lv-body">
      <!-- 左：法律目录 -->
      <aside class="lv-side lv-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>法律目录</h3>
            <span class="count">{{ lawsTotal }} 部</span>
          </div>
        </div>
        <div class="lv-toolbar lv-toolbar--inset lv-side-filter">
          <el-input
            v-model="lawFilter"
            size="small"
            clearable
            placeholder="筛选法律名称"
            @keyup.enter.native="searchLaws"
            @clear="searchLaws"
          >
            <i slot="prefix" class="el-icon-search" />
          </el-input>
        </div>
        <div class="lv-panel-body lv-side-list">
          <lv-skeleton v-if="lawsLoading" type="text" :rows="8" />
          <div v-else-if="laws.length === 0" class="lv-side-empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">法</div>
              <div class="lv-empty-title">没有匹配的法律</div>
              <div class="lv-empty-desc">换个名称关键字，或清空筛选看全部目录。</div>
              <div class="lv-empty-actions">
                <el-button size="mini" @click="resetLawFilter">清空筛选</el-button>
              </div>
            </div>
          </div>
          <template v-else>
            <button
              v-for="law in laws"
              :key="law.id"
              class="lv-law-item"
              :class="{ 'is-active': currentLaw && currentLaw.id === law.id }"
              @click="openLaw(law)"
            >
              <span class="lv-law-name">{{ law.shortName || law.name }}</span>
              <span class="lv-law-meta">
                <span class="lv-law-count">{{ law.articleCount || 0 }} 条</span>
                <span v-if="law.status && law.status !== 'in_force'" class="lv-law-flag">{{ lawStatusLabel(law.status) }}</span>
              </span>
            </button>
          </template>
        </div>
        <div class="lv-panel-foot lv-side-foot">
          <el-pagination
            small
            layout="prev, pager, next"
            :page-size="lawQuery.pageSize"
            :current-page="lawQuery.pageNum"
            :total="lawsTotal"
            @current-change="onLawPage"
          />
        </div>
      </aside>

      <!-- 右：结果区 -->
      <section class="lv-main lv-panel">
        <!-- 模式一：检索结果 -->
        <template v-if="view === 'search'">
          <div class="lv-panel-head">
            <div class="lv-panel-title">
              <h3>检索结果</h3>
              <span v-if="activeKeyword" class="count">「{{ activeKeyword }}」</span>
            </div>
            <div class="lv-panel-tools">
              <span v-if="!searchError && activeKeyword" class="lv-result-count">
                条文命中 <b>{{ result.total | num }}</b> 处 · 法律命中 <b>{{ result.laws.length }}</b> 部
              </span>
            </div>
          </div>

          <!-- 有结果时才出现结果类型切换 -->
          <div v-if="!searchError && activeKeyword && !searching" class="lv-tabs">
            <el-radio-group v-model="activeTab" size="small">
              <el-radio-button label="articles">条文命中 ({{ result.total }})</el-radio-button>
              <el-radio-button label="laws">法律名称 ({{ result.laws.length }})</el-radio-button>
            </el-radio-group>
          </div>

          <div class="lv-panel-body lv-result-wrap">
            <!-- 错误态 -->
            <div v-if="searchError" class="lv-state">
              <el-alert
                title="检索失败"
                type="error"
                :closable="false"
                show-icon
                :description="searchError"
              />
              <el-button size="small" class="lv-state-btn" @click="doSearch">重试</el-button>
            </div>

            <!-- 空态（未检索）：给例子，点一下就能试 -->
            <div v-else-if="!activeKeyword" class="lv-empty">
              <div class="lv-empty-mark">检</div>
              <div class="lv-empty-title">输入关键词开始检索</div>
              <div class="lv-empty-desc">
                用条文里的说法检索命中率最高。试试点下面这几个词——例如「违约金」能查到调整过高违约金的依据，「竞业限制」能查到期限与补偿的规定。
              </div>
              <div class="lv-empty-actions">
                <button
                  v-for="word in quickWords"
                  :key="'empty-' + word"
                  type="button"
                  class="lv-quick-chip"
                  @click="quickSearch(word)"
                >{{ word }}</button>
              </div>
            </div>

            <lv-skeleton v-else-if="searching" type="text" :rows="8" />

            <!-- 条文命中：卡片流 -->
            <div v-else-if="activeTab === 'articles'">
              <div v-if="result.articles.length === 0" class="lv-empty">
                <div class="lv-empty-mark">空</div>
                <div class="lv-empty-title">没有条文命中「{{ activeKeyword }}」</div>
                <div class="lv-empty-desc">
                  条文检索只比对条文原文，换一个更接近法条措辞的词更容易命中；也可以只搜一个核心词。
                </div>
                <div class="lv-empty-actions">
                  <button v-for="word in quickWords" :key="'miss-' + word" type="button" class="lv-quick-chip" @click="quickSearch(word)">{{ word }}</button>
                </div>
              </div>
              <div v-else class="lv-law-stream">
                <div v-for="art in result.articles" :key="art.id" class="lv-law-row">
                  <div class="lv-law-row-head">
                    <span class="lv-law-row-no">第 {{ art.no }} 条</span>
                    <button class="lv-law-jump" @click="openLawById(art.lawId, art.lawShort, art.lawName)">
                      《{{ art.lawShort || art.lawName }}》
                    </button>
                    <span class="lv-art-spacer" />
                    <button class="lv-link-btn" @click="copyArticle(art)">
                      <i class="el-icon-document-copy" /> 复制
                    </button>
                  </div>
                  <div class="lv-article-body" v-html="renderText(art.content)" />
                </div>
                <div v-if="result.total > result.articles.length" class="lv-list-more">
                  共 {{ result.total | num }} 条命中，当前仅展示前 {{ result.articles.length }} 条，请细化关键词
                </div>
              </div>
            </div>

            <!-- 法律名称命中：法律卡片 -->
            <div v-else>
              <div v-if="result.laws.length === 0" class="lv-empty">
                <div class="lv-empty-mark">法</div>
                <div class="lv-empty-title">没有名称匹配的法律</div>
                <div class="lv-empty-desc">切到「条文命中」看看条文里有没有这个词，或改用法律的简称再搜。</div>
                <div class="lv-empty-actions">
                  <el-button size="small" @click="activeTab = 'articles'">看条文命中</el-button>
                </div>
              </div>
              <div v-else class="lv-law-cards">
                <div v-for="law in result.laws" :key="law.id" class="lv-law-card">
                  <div class="lv-law-card-main">
                    <div class="lv-law-card-name">{{ law.name }}</div>
                    <div class="lv-law-card-meta">
                      <el-tag size="mini" :type="lawStatusTagType(law.status)">{{ lawStatusLabel(law.status) }}</el-tag>
                      <span>{{ law.articleCount || 0 }} 条</span>
                      <span v-if="law.lawType">{{ law.lawType }}</span>
                      <span v-if="law.docNo">文号 {{ law.docNo }}</span>
                      <span v-if="law.effectiveDate">施行 {{ law.effectiveDate }}</span>
                    </div>
                  </div>
                  <div class="lv-law-card-actions">
                    <el-button type="text" size="mini" @click="openLaw(law)">查看条文</el-button>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div class="lv-panel-foot">
            <span class="lv-foot-hint">条文检索只比对条文原文，换个更接近法条措辞的词更容易命中。</span>
            <span class="lv-foot-hint">{{ activeKeyword ? ('当前关键词「' + activeKeyword + '」') : '尚未检索' }}</span>
          </div>
        </template>

        <!-- 模式二：某部法律的条文 -->
        <template v-else>
          <div class="lv-panel-head">
            <div class="lv-panel-title">
              <button class="lv-link-btn lv-back" @click="backToSearch">
                <i class="el-icon-arrow-left" /> 返回检索
              </button>
              <h3 class="lv-law-title">{{ currentLaw.name }}</h3>
              <el-tag v-if="currentLaw.status" size="mini" :type="lawStatusTagType(currentLaw.status)">
                {{ lawStatusLabel(currentLaw.status) }}
              </el-tag>
              <span v-if="currentLaw.docNo" class="lv-law-docno">文号 {{ currentLaw.docNo }}</span>
              <span class="count">{{ articlesTotal | num }} 条</span>
            </div>
            <div class="lv-panel-tools">
              <span v-if="currentLaw.shortName && currentLaw.shortName !== currentLaw.name" class="lv-law-short">{{ currentLaw.shortName }}</span>
            </div>
          </div>

          <div class="lv-panel-body lv-articles-body">
            <div v-if="articlesError" class="lv-state">
              <el-alert title="条文加载失败" type="error" :closable="false" show-icon :description="articlesError" />
              <el-button size="small" class="lv-state-btn" @click="loadArticles">重试</el-button>
            </div>
            <lv-skeleton v-else-if="articlesLoading" type="text" :rows="8" />
            <div v-else-if="articles.length === 0" class="lv-empty">
              <div class="lv-empty-mark">无</div>
              <div class="lv-empty-title">这部法律暂无可展示的条文</div>
              <div class="lv-empty-desc">可能是法条库还没同步这部法律的条文；可换一部法律，或回到检索用关键词定位。</div>
              <div class="lv-empty-actions">
                <el-button size="small" @click="backToSearch">返回检索</el-button>
                <el-button size="small" type="primary" plain @click="loadArticles">刷新条文</el-button>
              </div>
            </div>
            <div v-else class="lv-law-stream">
              <div v-for="art in articles" :key="art.id" class="lv-law-row">
                <div class="lv-law-row-head">
                  <span class="lv-law-row-no">第 {{ art.no }} 条</span>
                  <span class="lv-art-spacer" />
                  <button class="lv-link-btn" @click="copyArticle(art)">
                    <i class="el-icon-document-copy" /> 复制
                  </button>
                </div>
                <div class="lv-article-body" v-html="renderText(art.content)" />
              </div>
            </div>
          </div>

          <div class="lv-panel-foot">
            <span class="lv-foot-hint">
              {{ currentLaw.name }} · 第 {{ articleQuery.pageNum }} / {{ articlePages }} 页
            </span>
            <el-pagination
              background
              layout="prev, pager, next, jumper"
              :page-size="articleQuery.pageSize"
              :current-page="articleQuery.pageNum"
              :total="articlesTotal"
              @current-change="onArticlePage"
            />
          </div>
        </template>
      </section>
    </div>
  </div>
</template>

<script>
import { getLawStats, listLaw, searchLaw, listLawArticles } from '@/api/lvheng/law'
import { highlight, escapeHtml, copyText, lawStatusLabel, lawStatusTagType } from '@/lvheng/utils'
import LvSkeleton from '@/components/LvSkeleton'

export default {
  name: 'LvLawSearch',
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
      keyword: '',
      activeKeyword: '',
      quickWords: ['表见代理', '违约金', '不可抗力', '竞业限制', '善意取得'],

      // 检索结果
      view: 'search',
      activeTab: 'articles',
      searching: false,
      searchError: '',
      result: { articles: [], laws: [], total: 0 },

      // 左侧法律目录
      laws: [],
      lawsLoading: false,
      lawsTotal: 0,
      lawFilter: '',
      lawQuery: { pageNum: 1, pageSize: 10 },

      // 某部法律的条文
      currentLaw: {},
      articles: [],
      articlesLoading: false,
      articlesError: '',
      articlesTotal: 0,
      articleQuery: { pageNum: 1, pageSize: 20 }
    }
  },
  computed: {
    articlePages() {
      const size = this.articleQuery.pageSize || 20
      return Math.max(1, Math.ceil(this.articlesTotal / size))
    }
  },
  created() {
    this.loadStats()
    this.searchLaws()
    this.applyRouteQuery(this.$route.query)
  },
  watch: {
    '$route.query': {
      handler(query) {
        this.applyRouteQuery(query)
      },
      deep: true
    }
  },
  methods: {
    lawStatusLabel,
    lawStatusTagType,

    /* ---------- 统计 ---------- */
    loadStats() {
      getLawStats().then((res) => {
        this.stats = res.data || { laws: 0, articles: 0, retired: 0 }
      }).catch(() => {
        // 统计失败不阻断主流程，静默降级为 0
      })
    },

    /* ---------- 检索 ---------- */
    doSearch() {
      const q = (this.keyword || '').trim()
      if (!q) {
        this.$message.warning('请输入检索关键词')
        return
      }
      this.activeKeyword = q
      this.searching = true
      this.searchError = ''
      this.activeTab = 'articles'

      searchLaw(q, 50).then((res) => {
        const data = res.data || {}
        this.result = {
          articles: data.articles || [],
          laws: data.laws || [],
          total: data.total || (data.articles ? data.articles.length : 0)
        }
        if (this.result.articles.length === 0 && this.result.laws.length > 0) {
          this.activeTab = 'laws'
        }
      }).catch((err) => {
        this.searchError = (err && err.message) ? err.message : '网络异常，请稍后重试'
        this.result = { articles: [], laws: [], total: 0 }
      }).finally(() => {
        this.searching = false
      })
    },
    quickSearch(word) {
      this.keyword = word
      this.doSearch()
    },
    resetSearch() {
      this.activeKeyword = ''
      this.result = { articles: [], laws: [], total: 0 }
      this.searchError = ''
    },

    /* ---------- 左目录 ---------- */
    resetLawFilter() {
      this.lawFilter = ''
      this.searchLaws()
    },
    searchLaws() {
      this.lawQuery.pageNum = 1
      this.loadLaws()
    },
    loadLaws() {
      this.lawsLoading = true
      const query = {
        pageNum: this.lawQuery.pageNum,
        pageSize: this.lawQuery.pageSize
      }
      if (this.lawFilter && this.lawFilter.trim()) {
        query.q = this.lawFilter.trim()
      }
      listLaw(query).then((res) => {
        this.laws = res.rows || []
        this.lawsTotal = res.total || 0
      }).catch(() => {
        this.laws = []
        this.lawsTotal = 0
      }).finally(() => {
        this.lawsLoading = false
      })
    },
    onLawPage(page) {
      this.lawQuery.pageNum = page
      this.loadLaws()
    },

    /* ---------- 某部法律的条文 ---------- */
    openLaw(law) {
      if (!law || !law.id) return
      this.currentLaw = law
      this.view = 'law'
      this.articleQuery.pageNum = 1
      this.articles = []
      this.articlesTotal = 0
      this.loadArticles()
    },
    openLawById(lawId, shortName, fullName) {
      if (!lawId) return
      // 优先从已加载的目录里取完整信息，取不到时用检索结果组装
      const inList = this.laws.find((item) => item.id === lawId)
      if (inList) {
        this.openLaw(inList)
        return
      }
      this.openLaw({
        id: lawId,
        name: fullName || shortName || '法律全文',
        shortName: shortName || fullName,
        status: ''
      })
    },
    loadArticles() {
      if (!this.currentLaw || !this.currentLaw.id) return
      this.articlesLoading = true
      this.articlesError = ''
      listLawArticles(this.currentLaw.id, {
        pageNum: this.articleQuery.pageNum,
        pageSize: this.articleQuery.pageSize
      }).then((res) => {
        this.articles = res.rows || []
        this.articlesTotal = res.total || 0
      }).catch((err) => {
        this.articlesError = (err && err.message) ? err.message : '网络异常，请稍后重试'
        this.articles = []
      }).finally(() => {
        this.articlesLoading = false
      })
    },
    onArticlePage(page) {
      this.articleQuery.pageNum = page
      this.loadArticles()
      const scroller = this.$el.querySelector('.lv-articles-body')
      if (scroller) scroller.scrollTop = 0
    },
    backToSearch() {
      this.view = 'search'
      this.currentLaw = {}
      this.articles = []
    },

    /* ---------- 渲染与复制 ---------- */
    renderText(content) {
      return this.activeKeyword ? highlight(content, this.activeKeyword) : escapeHtml(content)
    },
    copyArticle(art) {
      const text = art.content || ''
      copyText(text).then((ok) => {
        if (ok) {
          this.$message.success('条文已复制')
        } else {
          this.$message.error('复制失败，请手动选择文本复制')
        }
      })
    },

    /* ---------- 路由参数（从「法条核对」跳转进入） ---------- */
    applyRouteQuery(query) {
      if (!query) return
      const lawId = query.lawId ? parseInt(query.lawId, 10) : null
      if (!lawId || this.currentLaw.id === lawId) return
      // 先按目标条号定位页码，再打开，避免重复请求
      if (query.no) {
        const target = parseInt(query.no, 10)
        if (target && target > 0) {
          this.articleQuery.pageNum = Math.max(1, Math.ceil(target / this.articleQuery.pageSize))
        }
      }
      this.openLawById(lawId, query.lawShort, query.lawName)
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-search-page {
  .lv-head-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  /* 检索条：这一页的视觉主体，输入框做成大号 */
  .lv-search-bar {
    padding: 18px 22px 15px;
    margin-bottom: 16px;
    background:
      radial-gradient(560px 150px at 10% -60%, var(--lv-seal-soft), transparent 72%),
      var(--lv-surface);
  }

  .lv-search-eyebrow {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
    margin-bottom: 12px;
  }

  .lv-search-lead {
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    letter-spacing: .02em;
    color: var(--lv-ink-2);

    b {
      font-family: var(--lv-mono);
      font-size: 19px;
      font-weight: 700;
      color: var(--lv-seal);
      padding: 0 2px;
    }
  }

  .lv-search-enter-hint {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-search-row {
    display: flex;
    gap: 10px;
  }

  .lv-search-input {
    flex: 1;

    ::v-deep .el-input__inner {
      font-size: 17px;
      height: 54px;
      line-height: 54px;
      padding-left: 44px;
      border-radius: var(--lv-r-md);
      letter-spacing: .01em;
    }

    ::v-deep .el-input__prefix {
      left: 14px;
    }
  }

  .lv-search-icon {
    line-height: 54px;
    font-size: 19px;
    color: var(--lv-ink-4);
  }

  .lv-search-btn {
    height: 54px;
    padding: 0 30px;
    font-size: var(--lv-fs-lead);
    letter-spacing: .22em;
    border-radius: var(--lv-r-md);
  }

  .lv-quick {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    margin-top: 10px;
  }

  .lv-quick-label {
    font-size: 11.5px;
    color: var(--lv-ink-4);
    letter-spacing: .1em;
  }

  .lv-quick-chip {
    border: 1px solid var(--lv-line-2);
    background: var(--lv-surface-2);
    color: var(--lv-ink-2);
    font-size: 12px;
    padding: 3px 10px;
    border-radius: 999px;
    cursor: pointer;
    transition: all .16s;

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-seal-soft);
      color: var(--lv-seal);
    }
  }

  .lv-quick-hint {
    margin-left: auto;
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  /* 两栏 */
  .lv-body {
    display: flex;
    gap: 16px;
    align-items: stretch;
  }

  .lv-side {
    width: 262px;
    flex: none;
    display: flex;
    flex-direction: column;
    max-height: calc(100vh - 262px);
    min-height: 420px;
  }

  .lv-side-filter {
    /* 嵌在面板顶部的一条工具栏：样式交给 .lv-toolbar--inset */
    ::v-deep .el-input__inner {
      border-radius: var(--lv-r-sm);
    }
  }

  .lv-side-list {
    flex: 1;
    overflow-y: auto;
    padding: 8px;
    min-height: 120px;
  }

  .lv-side-empty {
    text-align: center;
    color: var(--lv-ink-4);
    font-size: 12.5px;

    /* 侧栏里的空态收窄，避免把 10 条目录位置撑满 */
    ::v-deep .lv-empty,
    .lv-empty {
      padding: 26px 8px;
      gap: 6px;
    }

    .lv-empty-mark {
      width: 34px;
      height: 34px;
      font-size: 14px;
    }

    .lv-empty-title {
      font-size: var(--lv-fs-body);
    }

    .lv-empty-desc {
      font-size: 11.5px;
      line-height: 1.7;
    }
  }

  .lv-law-item {
    width: 100%;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    padding: 8px 10px;
    border: 0;
    border-radius: 8px;
    background: transparent;
    cursor: pointer;
    text-align: left;
    transition: background .14s;

    &:hover {
      background: var(--lv-surface-2);
    }

    &.is-active {
      background: var(--lv-seal-soft);
      box-shadow: inset 3px 0 0 var(--lv-seal);

      .lv-law-name {
        color: var(--lv-seal);
        font-weight: 600;
      }
    }
  }

  .lv-law-name {
    font-size: 13px;
    color: var(--lv-ink-2);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .lv-law-meta {
    display: flex;
    align-items: center;
    gap: 6px;
    flex: none;
  }

  .lv-law-count {
    font-size: 11px;
    color: var(--lv-ink-4);
    font-variant-numeric: tabular-nums;
  }

  .lv-law-flag {
    font-size: 10px;
    color: var(--lv-ink-4);
    border: 1px solid var(--lv-line-2);
    border-radius: 4px;
    padding: 0 4px;
  }

  .lv-side-foot {
    padding: 8px 10px;
    justify-content: center;

    ::v-deep .el-pagination {
      padding: 0;
    }
  }

  .lv-main {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    max-height: calc(100vh - 262px);
    min-height: 420px;
  }

  .lv-result-wrap {
    flex: 1;
    overflow-y: auto;
    padding: 16px 20px 18px;
  }

  .lv-articles-body {
    flex: 1;
    overflow-y: auto;
    min-height: 200px;
  }

  .lv-result-count {
    font-size: 12px;
    color: var(--lv-ink-3);

    b {
      color: var(--lv-seal);
      font-variant-numeric: tabular-nums;
    }
  }

  .lv-law-title {
    font-family: var(--lv-serif);
    font-size: 17px;
    margin: 0;
    color: var(--lv-ink);
    letter-spacing: .02em;
  }

  .lv-back {
    font-size: 12.5px;
  }

  .lv-law-short {
    font-size: 11.5px;
    color: var(--lv-ink-4);
    letter-spacing: .04em;
  }

  /* 条文结果：卡片流（.lv-law-row），一条一卡 */
  .lv-law-stream {
    display: flex;
    flex-direction: column;
    gap: 10px;
    padding-top: 2px;
  }

  .lv-law-row {
    padding: 13px 16px 14px;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface);
    transition: border-color var(--lv-dur-1) var(--lv-ease), box-shadow var(--lv-dur-2) var(--lv-ease),
      background var(--lv-dur-1) var(--lv-ease);

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-surface-2);
      box-shadow: var(--lv-shadow-xs);
    }
  }

  .lv-law-row-head {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-bottom: 7px;
  }

  .lv-law-row-no {
    font-family: var(--lv-serif);
    font-size: 13px;
    font-weight: 600;
    color: var(--lv-seal);
    letter-spacing: .02em;
  }

  .lv-law-jump {
    border: 0;
    background: transparent;
    padding: 0;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-lead);
    font-weight: 500;
    letter-spacing: .01em;
    color: var(--lv-blue);
    cursor: pointer;

    &:hover {
      text-decoration: underline;
    }
  }

  /* 条文正文：行高放宽到 1.85，长条文更好读 */
  .lv-article-body {
    font-size: var(--lv-fs-body);
    line-height: 1.85;
    color: var(--lv-ink-2);
  }

  .lv-art-spacer {
    flex: 1;
  }

  .lv-list-more {
    margin-top: 14px;
    padding: 10px 12px;
    border: 1px dashed var(--lv-line-3);
    border-radius: 8px;
    font-size: 12px;
    color: var(--lv-ink-3);
    text-align: center;
    background: var(--lv-surface-2);
  }

  /* 法律卡片（tab2） */
  .lv-law-cards {
    padding-top: 6px;
  }

  .lv-law-card {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 14px;
    padding: 12px 14px;
    border: 1px solid var(--lv-line-2);
    border-radius: 10px;
    margin-bottom: 9px;
    transition: border-color .16s, box-shadow .16s;

    &:hover {
      border-color: var(--lv-seal-line);
      box-shadow: var(--lv-shadow-xs);
    }
  }

  .lv-law-card-name {
    font-size: 13.5px;
    font-weight: 600;
    color: var(--lv-ink);
  }

  .lv-law-card-meta {
    margin-top: 6px;
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-law-card-actions {
    flex: none;
  }

  /* 状态区 */
  .lv-state {
    padding: 26px 8px;

    .lv-state-btn {
      margin-top: 12px;
    }
  }

  /* 结果区骨架屏留白与列表对齐 */
  .lv-result-wrap ::v-deep .lv-skel-rows,
  .lv-articles-body ::v-deep .lv-skel-rows {
    padding: 10px 0 0;
  }

  .lv-empty-actions {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
    justify-content: center;
  }

  .lv-foot-hint {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-tabs {
    align-items: center;
  }
}

@media (max-width: 1180px) {
  .lv-search-page {
    .lv-body {
      flex-direction: column;
    }

    .lv-side {
      width: 100%;
      max-height: 300px;
      min-height: 0;
    }

    .lv-main {
      max-height: none;
    }
  }
}
</style>
