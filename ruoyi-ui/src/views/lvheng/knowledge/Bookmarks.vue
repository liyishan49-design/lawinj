<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        答复收藏
        <span class="lv-page__sub">按案件归集的最高法实务答复书签 · 出庭前速查</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-checkbox v-model="onlyCurrent" @change="load">仅当前案件</el-checkbox>
      <span class="lv-toolbar__grow" />
      <span class="lv-muted">共 {{ rows.length }} 条收藏</span>
      <el-button size="mini" icon="el-icon-refresh" @click="load">刷新</el-button>
      <el-button size="mini" icon="el-icon-search" @click="goSearch">去答复库检索</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="mini"
      class="lv-dense-table lv-dense-table--hover lv-dense"
      height="100%"
      empty-text="还没有收藏答复。在答复库列表点「收藏」即可归入当前案件"
      @row-click="open"
    >
      <el-table-column prop="shortTitle" label="答复" min-width="320" show-overflow-tooltip>
        <template slot-scope="s">
          <span class="lv-strong">{{ s.row.shortTitle }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="coreArticle" label="条号" width="180" show-overflow-tooltip>
        <template slot-scope="s">{{ s.row.coreArticle || '—' }}</template>
      </el-table-column>
      <el-table-column prop="category" label="分类" width="132">
        <template slot-scope="s">{{ labelOf(s.row.category) }}</template>
      </el-table-column>
      <el-table-column prop="year" label="年份" width="64" align="center" />
      <el-table-column prop="validityStatus" label="效力" width="78" align="center">
        <template slot-scope="s">
          <el-tag size="mini" :type="s.row.validityStatus === 'abolished' ? 'danger' : 'success'">
            {{ s.row.validityStatus === 'abolished' ? '已废止' : '有效' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="收藏时间" width="146">
        <template slot-scope="s"><span class="lv-muted">{{ s.row.createTime || '—' }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="106" align="center">
        <template slot-scope="s">
          <el-button type="text" @click.stop="open(s.row)">查看</el-button>
          <el-button type="text" class="is-danger" @click.stop="remove(s.row)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer :title="detail ? detail.shortTitle || detail.question : '答复详情'" :visible.sync="drawer" direction="rtl" size="600px" append-to-body>
      <div v-loading="detailLoading" class="lv-kb-detail">
        <template v-if="detail">
          <div class="lv-kb-detail__meta">
            <span v-if="detail.docNumber">{{ detail.docNumber }}</span>
            <span v-if="detail.coreArticle">· {{ detail.coreArticle }}</span>
            <span v-if="detail.publishDate">· {{ detail.publishDate }}</span>
          </div>
          <div class="lv-kb-detail__sec"><label>问题</label><p>{{ detail.question }}</p></div>
          <div class="lv-kb-detail__sec"><label>要旨</label><p>{{ detail.gist }}</p></div>
          <div class="lv-kb-detail__sec" v-if="detail.rationale"><label>法理</label><p>{{ detail.rationale }}</p></div>
          <div class="lv-kb-detail__sec is-arg"><label>说理段落（可直接引用）</label><p>{{ detail.argumentText }}</p></div>
          <div class="lv-kb-detail__acts">
            <el-button size="mini" type="primary" icon="el-icon-bottom" @click="insert(detail)">插入到光标</el-button>
            <el-button size="mini" icon="el-icon-document-copy" @click="copy(detail)">复制说理</el-button>
          </div>
          <div v-if="!workbench.insertReady" class="lv-muted" style="margin-top: 8px; font-size: 11.5px">
            当前页面没有可插入的编辑器；在文书撰写页可直接插入原生光标处。
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { listKbBookmarks, delKbBookmark, getKbDoc } from '@/api/lvheng/kb'

const CATEGORY_LABEL = {
  labor: '工伤社保与劳动',
  commercial: '民商事与公司',
  criminal: '刑事与行政',
  enforcement: '执行与程序',
  tables: '数据表',
  bookmarks: '答复收藏'
}

export default {
  name: 'LvKbBookmarks',
  data() {
    return {
      loading: false,
      detailLoading: false,
      rows: [],
      onlyCurrent: true,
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
  watch: {
    'caseStore.caseId'() {
      this.load()
    }
  },
  async mounted() {
    await this.caseStore.ensure()
    this.load()
  },
  methods: {
    labelOf(k) {
      return CATEGORY_LABEL[k] || k || '—'
    },
    load() {
      this.loading = true
      const caseId = this.onlyCurrent ? this.caseStore.caseId : null
      listKbBookmarks(caseId)
        .then((res) => {
          this.rows = (res && res.data) || []
        })
        .catch(() => {
          this.rows = []
        })
        .finally(() => {
          this.loading = false
        })
    },
    open(row) {
      this.drawer = true
      this.detailLoading = true
      getKbDoc(row.docId)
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
        this.$message.warning('当前页面没有可插入的编辑器')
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
    remove(row) {
      this.$confirm('从答复收藏移除「' + row.shortTitle + '」？', '确认', { type: 'warning' })
        .then(() => delKbBookmark(row.docId))
        .then(() => {
          this.$message.success('已移除')
          this.load()
        })
        .catch(() => {})
    },
    goSearch() {
      this.$router.push('/knowledge/search').catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.is-danger {
  color: #c0392b;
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
  }
}
</style>
