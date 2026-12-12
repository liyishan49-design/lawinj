<template>
  <div class="lv-page lv-kb-search">
    <div class="lv-page__head">
      <div class="lv-page__title">
        最高法实务答复库
        <span class="lv-page__sub">最高法答复 / 司法解释 / 法答网 · 一键引用到光标</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-input
        v-model="query.keyword"
        size="mini"
        style="width: 300px"
        placeholder="关键词，空格分词（如：工伤 停工留薪）"
        clearable
        prefix-icon="el-icon-search"
        @keyup.enter.native="search(true)"
        @clear="search"
      />
      <el-select v-model="query.category" size="mini" style="width: 150px" placeholder="全部分类" clearable @change="search">
        <el-option v-for="f in facets.category" :key="f.k" :label="categoryLabel(f.k) + ' (' + f.c + ')'" :value="f.k" />
      </el-select>
      <el-select v-model="query.validity" size="mini" style="width: 108px" placeholder="效力" clearable @change="search">
        <el-option label="现行有效" value="valid" />
        <el-option label="已废止" value="abolished" />
      </el-select>
      <el-select v-model="query.authority" size="mini" style="width: 122px" placeholder="层级" clearable @change="search">
        <el-option label="司法解释" value="binding" />
        <el-option label="答复/指导" value="guidance" />
        <el-option label="参考资料" value="refer" />
      </el-select>
      <el-select v-model="query.year" size="mini" style="width: 100px" placeholder="年份" clearable @change="search">
        <el-option v-for="f in facets.year" :key="f.k" :label="f.k + ' 年'" :value="f.k" />
      </el-select>
      <el-checkbox v-model="query.onlyBookmarked" @change="search">只看收藏</el-checkbox>
      <span class="lv-toolbar__grow" />
      <span class="lv-muted">命中 {{ total }} 条 / 全库 {{ facetsTotal }} 条</span>
      <el-button size="mini" icon="el-icon-time" @click="openEvolution">答复演进</el-button>
      <el-button size="mini" icon="el-icon-refresh" :loading="loading" @click="search(true)">检索</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="mini"
      class="lv-dense-table lv-dense lv-kb-table lv-kb-table--full"
      empty-text="没有命中答复。换关键词，或去掉筛选条件"
      @row-click="openDetail"
    >
      <el-table-column label="答复" min-width="340">
        <template slot-scope="s">
          <div class="lv-kb-title">
            <i class="lv-kb-star el-icon-star-on" v-if="s.row.bookmarked" @click.stop="toggleBookmark(s.row)" />
            <i class="lv-kb-star el-icon-star-off" v-else @click.stop="toggleBookmark(s.row)" />
            <span class="lv-strong" v-html="s.row.shortTitle || s.row.coreArticle" />
            <el-tag v-if="s.row.validityStatus === 'abolished'" size="mini" type="danger" class="lv-kb-tag">已废止</el-tag>
            <el-tag v-if="s.row.docCategory === 'fada'" size="mini" type="warning" class="lv-kb-tag">法答网</el-tag>
          </div>
          <div class="lv-kb-snip" v-if="s.row.snippet" v-html="s.row.snippet" />
        </template>
      </el-table-column>
      <el-table-column prop="coreArticle" label="条号" width="165" show-overflow-tooltip>
        <template slot-scope="s">{{ s.row.coreArticle || '—' }}</template>
      </el-table-column>
      <el-table-column prop="docNumber" label="文号" width="165" show-overflow-tooltip>
        <template slot-scope="s"><span class="lv-muted">{{ s.row.docNumber || '—' }}</span></template>
      </el-table-column>
      <el-table-column prop="category" label="分类" width="145">
        <template slot-scope="s">{{ categoryLabel(s.row.category) }}</template>
      </el-table-column>
      <el-table-column prop="year" label="年份" width="80" align="center" class-name="lv-col-year" />
      <el-table-column prop="authorityLevel" label="层级" width="125" align="center">
        <template slot-scope="s">
          <el-tag size="mini" :type="authorityTag(s.row.authorityLevel)">{{ authorityLabel(s.row.authorityLevel) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sourceChannelLabel" label="信源" width="165" show-overflow-tooltip>
        <template slot-scope="s"><span class="lv-muted">{{ s.row.sourceChannelLabel || s.row.publishDate || '—' }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="90" align="center" fixed="right">
        <template slot-scope="s">
          <el-button type="text" @click.stop="openInDrawer(s.row)">抽屉</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="lv-pager">
      <el-pagination
        background
        small
        layout="total, sizes, prev, pager, next"
        :total="total"
        :page-sizes="[20, 50, 100]"
        :page-size="query.pageSize"
        :current-page.sync="query.pageNum"
        @size-change="onSizeChange"
        @current-change="search"
      />
    </div>

    <el-drawer :title="detail ? detail.shortTitle || detail.coreArticle : '答复详情'" :visible.sync="drawer" direction="rtl" size="640px" append-to-body>
      <div v-loading="detailLoading" class="lv-kb-detail">
        <template v-if="detail">
          <div class="lv-kb-detail__meta">
            <span v-if="detail.docNumber">{{ detail.docNumber }}</span>
            <span v-if="detail.coreArticle">· {{ detail.coreArticle }}</span>
            <span v-if="detail.publishDate">· {{ detail.publishDate }}</span>
            <el-tag v-if="detail.validityStatus === 'abolished'" size="mini" type="danger">已废止</el-tag>
          </div>
          <div class="lv-kb-detail__sec"><label>问题</label><p>{{ detail.question }}</p></div>
          <div class="lv-kb-detail__sec"><label>要旨</label><p>{{ detail.gist }}</p></div>
          <div class="lv-kb-detail__sec" v-if="detail.rationale"><label>法理</label><p>{{ detail.rationale }}</p></div>
          <div class="lv-kb-detail__sec" v-if="detail.practiceConnection"><label>实务关联</label><p>{{ detail.practiceConnection }}</p></div>
          <div class="lv-kb-detail__sec" v-if="detail.actionSteps"><label>实务操作</label><p>{{ detail.actionSteps }}</p></div>
          <div class="lv-kb-detail__sec is-arg"><label>说理段落（可直接引用）</label><p>{{ detail.argumentText }}</p></div>
          <div class="lv-kb-detail__sec" v-if="detail.validityNote"><label>时效说明</label><p>{{ detail.validityNote }}</p></div>
          <div class="lv-kb-detail__acts">
            <el-button size="mini" type="primary" icon="el-icon-bottom" @click="insert(detail)">插入到光标</el-button>
            <el-button size="mini" icon="el-icon-document-copy" @click="copy(detail)">复制说理</el-button>
            <el-button size="mini" :icon="detail.bookmarked ? 'el-icon-star-on' : 'el-icon-star-off'" @click="toggleBookmark(detail)">
              {{ detail.bookmarked ? '已收藏' : '收藏' }}
            </el-button>
            <el-button size="mini" icon="el-icon-s-fold" @click="openInDrawer(detail)">在右侧抽屉打开</el-button>
          </div>
          <div v-if="!workbench.insertReady" class="lv-muted" style="margin-top: 8px; font-size: 11.5px">
            当前页面没有可插入的编辑器；到「文书撰写」或「合同审查」页面即可插入原生光标处。
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog title="答复演进对照" :visible.sync="evoOpen" width="820px" append-to-body>
      <el-table v-loading="evoLoading" :data="evoRows" size="mini" class="lv-dense-table" border max-height="480">
        <el-table-column prop="disputeTopic" label="争点" width="150" show-overflow-tooltip />
        <el-table-column prop="oldRule" label="旧答复" min-width="180" show-overflow-tooltip />
        <el-table-column prop="newRule" label="新答复" min-width="180" show-overflow-tooltip />
        <el-table-column prop="docRef" label="依据" width="150" show-overflow-tooltip />
        <el-table-column prop="effectiveDate" label="生效" width="96" />
        <el-table-column prop="transitionGuidance" label="衔接提示" min-width="180" show-overflow-tooltip />
      </el-table>
    </el-dialog>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import {
  searchKb,
  getKbDoc,
  kbFacets,
  listKbEvolution,
  addKbBookmark,
  delKbBookmark
} from '@/api/lvheng/kb'

const CATEGORY_LABEL = {
  labor: '工伤社保与劳动',
  commercial: '民商事与公司',
  criminal: '刑事与行政',
  enforcement: '执行与程序',
  tables: '数据表',
  bookmarks: '答复收藏'
}

const AUTH_LABEL = { binding: '司法解释', guidance: '答复/指导', refer: '参考' }
const AUTH_TAG = { binding: 'danger', guidance: 'warning', refer: 'info' }

export default {
  name: 'LvKbIndex',
  data() {
    return {
      loading: false,
      detailLoading: false,
      evoLoading: false,
      evoOpen: false,
      evoRows: [],
      rows: [],
      total: 0,
      facets: { category: [], year: [], validity: [], authority: [], source: [], docCategory: [] },
      facetsTotal: 0,
      query: {
        keyword: '',
        category: '',
        validity: '',
        authority: '',
        year: '',
        onlyBookmarked: false,
        pageNum: 1,
        pageSize: 20
      },
      drawer: false,
      detail: null
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    },
    workbench() {
      return useWorkbenchStore()
    }
  },
  async mounted() {
    await this.caseStore.ensure()
    this.loadFacets()
    this.search()
  },
  methods: {
    onSizeChange(size) {
      this.query.pageSize = size
      this.query.pageNum = 1
      this.search()
    },
    categoryLabel(k) {
      return CATEGORY_LABEL[k] || k || '—'
    },
    authorityLabel(k) {
      return AUTH_LABEL[k] || k || '—'
    },
    authorityTag(k) {
      return AUTH_TAG[k] || 'info'
    },
    loadFacets() {
      kbFacets()
        .then((res) => {
          const d = (res && res.data) || {}
          this.facets = Object.assign(this.facets, d)
          this.facetsTotal = d.total || 0
        })
        .catch(() => {})
    },
    isNew(row) {
      if (!row || !row.fetchedAt) return false
      const t = new Date(String(row.fetchedAt).replace(/-/g, '/'))
      if (isNaN(t.getTime())) return false
      return Date.now() - t.getTime() < 7 * 24 * 3600 * 1000
    },
    search(notify) {
      this.loading = true
      const params = Object.assign({}, this.query)
      if (!params.category) delete params.category
      if (!params.validity) delete params.validity
      if (!params.authority) delete params.authority
      if (!params.year) delete params.year
      if (params.onlyBookmarked) params.onlyBookmarked = true
      searchKb(params)
        .then((res) => {
          this.rows = (res && res.rows) || []
          this.total = (res && res.total) || 0
          if (notify === true) {
            this.$message.success(`检索已更新，共 ${this.total} 条`)
          }
        })
        .finally(() => {
          this.loading = false
        })
    },
    openDetail(row) {
      this.drawer = true
      this.detailLoading = true
      getKbDoc(row.id)
        .then((res) => {
          this.detail = (res && res.data) || null
        })
        .catch(() => {
          this.detail = null
        })
        .finally(() => {
          this.detailLoading = false
        })
    },
    insert(doc) {
      const text = doc.argumentText || doc.gist || ''
      if (this.workbench.insertAtCursor(text)) {
        this.$message.success('已插入到光标处')
      } else {
        this.$message.warning('当前页面没有可插入的编辑器，请到文书撰写/合同审查页再试')
      }
    },
    copy(doc) {
      const text = doc.argumentText || doc.gist || ''
      const ta = document.createElement('textarea')
      ta.value = text
      ta.style.position = 'fixed'
      ta.style.opacity = '0'
      document.body.appendChild(ta)
      ta.select()
      try {
        document.execCommand('copy')
        this.$message.success('已复制')
      } catch (e) {
        this.$message.warning('复制失败')
      }
      document.body.removeChild(ta)
    },
    toggleBookmark(doc) {
      const done = () => {
        doc.bookmarked = !doc.bookmarked
        this.rows.forEach((r) => {
          if (r.id === doc.id) r.bookmarked = doc.bookmarked
        })
        if (this.detail && this.detail.id === doc.id) this.detail.bookmarked = doc.bookmarked
        this.$message.success(doc.bookmarked ? '已收藏到答复收藏' : '已取消收藏')
      }
      if (doc.bookmarked) {
        delKbBookmark(doc.id).then(done).catch(() => {})
      } else {
        addKbBookmark({ docId: doc.id, caseId: this.caseStore.caseId, note: '' }).then(done).catch(() => {})
      }
    },
    openInDrawer(doc) {
      this.workbench.openKb({
        keyword: doc.coreArticle || doc.shortTitle || this.query.keyword,
        origin: '来自答复库：' + (doc.shortTitle || '')
      })
    },
    openEvolution() {
      this.evoOpen = true
      this.evoLoading = true
      listKbEvolution(this.query.keyword)
        .then((res) => {
          // 后端 evolution/list 走 getDataTable → TableDataInfo（rows/total 在顶层）
          const body = res || {}
          const list = body.rows || (body.data && (body.data.rows || body.data.list)) || (Array.isArray(body.data) ? body.data : [])
          this.evoRows = list || []
        })
        .catch(() => {
          this.evoRows = []
        })
        .finally(() => {
          this.evoLoading = false
        })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-kb-table {
  ::v-deep .el-table__row {
    cursor: pointer;
  }
}

.lv-kb-title {
  display: flex;
  align-items: center;
  gap: 5px;
}

.lv-kb-star {
  cursor: pointer;
  color: #d8b45a;
  font-size: 13px;
}

.lv-kb-tag {
  transform: scale(0.92);
}

.lv-kb-snip {
  font-size: 11.5px;
  color: #8a919c;
  margin-top: 2px;
  line-height: 1.7;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;

  ::v-deep em {
    font-style: normal;
    color: #a3231f;
    background: #fbf3f1;
    padding: 0 1px;
  }
}

.lv-kb-detail {
  padding: 12px 16px 24px;

  &__meta {
    font-size: 12px;
    color: #8a919c;
    padding-bottom: 8px;
    border-bottom: 1px solid #eef1f4;
  }

  &__sec {
    margin-top: 10px;

    label {
      display: block;
      font-size: 11.5px;
      color: #98a0ab;
      margin-bottom: 3px;
    }

    p {
      margin: 0;
      font-size: 13px;
      line-height: 1.85;
      color: #39424e;
      white-space: pre-wrap;
    }

    &.is-arg p {
      background: #fbf8f3;
      border-left: 3px solid var(--lv-accent, #a3231f);
      padding: 8px 10px;
    }
  }

  &__acts {
    margin-top: 16px;
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
  }
}

.lv-kb-new {
  display: inline-block;
  margin-right: 5px;
  padding: 0 4px;
  height: 15px;
  line-height: 15px;
  font-size: 10.5px;
  border-radius: 2px;
  color: #fff;
  background: #a3231f;
  vertical-align: 1px;
}
</style>
