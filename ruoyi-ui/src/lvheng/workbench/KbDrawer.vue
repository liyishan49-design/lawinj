<template>
  <div class="lv-kb-drawer" :class="{ 'is-open': store.kbDrawerOpen }">
    <div class="lv-kb-drawer__head">
      <div class="lv-kb-drawer__title">
        <i class="el-icon-search" />
        <span>最高法实务答复库</span>
        <em v-if="total" class="lv-kb-drawer__count">{{ total }}</em>
      </div>
      <div class="lv-kb-drawer__ops">
        <el-tooltip content="仅看收藏" placement="bottom">
          <i
            class="el-icon-star-off lv-kb-drawer__op"
            :class="{ 'is-on': onlyBookmarked }"
            @click="toggleBookmarkOnly"
          />
        </el-tooltip>
        <i class="el-icon-close lv-kb-drawer__op" @click="store.closeKb()" />
      </div>
    </div>

    <div class="lv-kb-drawer__search">
      <el-input
        v-model="keyword"
        size="mini"
        clearable
        placeholder="案由 / 法条 / 关键词"
        @keyup.enter.native="doSearch"
        @clear="doSearch"
      >
        <el-button slot="append" icon="el-icon-search" @click="doSearch" />
      </el-input>
      <div class="lv-kb-drawer__origin">
        <span v-if="store.kbOrigin">{{ store.kbOrigin }}</span>
        <span v-else-if="caseStore.hasCase">案件：{{ caseStore.caseName }}</span>
        <span v-else>未选择案件 · 独立检索</span>
      </div>
    </div>

    <div v-loading="loading" class="lv-kb-drawer__list">
      <div v-if="!rows.length && !loading" class="lv-kb-drawer__empty">
        {{ searched ? '没有匹配的口径' : '输入关键词，或从编辑器选中文本后呼出' }}
      </div>
      <div
        v-for="row in rows"
        :key="row.id"
        class="lv-kb-row"
        :class="{ 'is-active': active === row.id }"
      >
        <div class="lv-kb-row__line" @click="toggle(row)">
          <span class="lv-kb-row__title" v-html="row.shortTitle || row.question || row.docNumber" />
          <span class="lv-kb-row__badges">
            <i v-if="row.validityBadge" class="lv-badge" :class="validityClass(row)">{{ row.validityBadge }}</i>
            <i v-if="row.authorityBadge" class="lv-badge is-quiet">{{ row.authorityBadge }}</i>
            <em class="lv-kb-row__year">{{ row.year || '' }}</em>
          </span>
        </div>
        <div class="lv-kb-row__gist" v-html="row.snippet || row.gist" />
        <div v-if="active === row.id" class="lv-kb-row__detail">
          <div v-if="row.coreArticle" class="lv-kb-row__kv">
            <label>条号</label><span>{{ row.coreArticle }}</span>
          </div>
          <div v-if="row.docNumber" class="lv-kb-row__kv">
            <label>文号</label><span>{{ row.docNumber }}</span>
          </div>
          <div v-if="row.argumentText" class="lv-kb-row__arg">
            <label>说理段落（可引用）</label>
            <p>{{ row.argumentText }}</p>
          </div>
          <div v-if="row.rationale" class="lv-kb-row__arg">
            <label>法理</label>
            <p>{{ row.rationale }}</p>
          </div>
          <div class="lv-kb-row__acts">
            <el-button size="mini" type="primary" plain icon="el-icon-bottom" @click="insert(row)">
              插入到光标
            </el-button>
            <el-button size="mini" plain icon="el-icon-document-copy" @click="copy(row)">复制</el-button>
            <el-button
              size="mini"
              plain
              :icon="row.bookmarked ? 'el-icon-star-on' : 'el-icon-star-off'"
              @click="bookmark(row)"
            >
              {{ row.bookmarked ? '已收藏' : '收藏' }}
            </el-button>
          </div>
          <div v-if="!store.insertReady" class="lv-kb-row__hint">
            当前页面没有可插入的编辑器（在文书撰写或合同审查页可直接插入原生光标处）
          </div>
        </div>
      </div>
    </div>

    <div class="lv-kb-drawer__foot">
      <span>共 {{ total }} 条</span>
      <el-button size="mini" type="text" @click="goLibrary">打开最高法实务答复库全页</el-button>
    </div>
  </div>
</template>

<script>
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { searchKb, addKbBookmark, delKbBookmark } from '@/api/lvheng/kb'

export default {
  name: 'LvKbDrawer',
  data() {
    return {
      keyword: '',
      rows: [],
      total: 0,
      loading: false,
      searched: false,
      active: null,
      onlyBookmarked: false
    }
  },
  computed: {
    store() {
      return useWorkbenchStore()
    },
    caseStore() {
      return useCurrentCaseStore()
    }
  },
  watch: {
    'store.kbDrawerOpen'(open) {
      if (open) {
        if (this.store.kbQuery && this.store.kbQuery !== this.keyword) {
          this.keyword = this.store.kbQuery
        }
        this.doSearch()
      }
    },
    'store.kbStamp'(stamp) {
      if (stamp && this.store.kbDrawerOpen) {
        this.keyword = this.store.kbQuery || this.keyword
        this.doSearch()
      }
    }
  },
  methods: {
    validityClass(row) {
      const v = row.validityStatus || ''
      if (v === 'abolished') return 'is-dead'
      if (v === 'valid') return 'is-live'
      return ''
    },
    doSearch() {
      const kw = (this.keyword || '').trim()
      this.loading = true
      this.searched = true
      const params = {
        keyword: kw,
        pageNum: 1,
        pageSize: 50,
        onlyBookmarked: this.onlyBookmarked ? true : undefined,
        caseId: this.caseStore.caseId || undefined
      }
      searchKb(params)
        .then((res) => {
          // /lv/kb/search 返回 TableDataInfo（rows/total 在顶层），不是 AjaxResult 的 data 包一层
          const body = res || {}
          const rows = body.rows || (body.data && (body.data.rows || body.data.list)) || []
          this.rows = rows
          this.total = body.total || (body.data && body.data.total) || rows.length
          this.active = null
        })
        .catch(() => {
          this.rows = []
          this.total = 0
        })
        .finally(() => {
          this.loading = false
        })
    },
    toggle(row) {
      this.active = this.active === row.id ? null : row.id
    },
    toggleBookmarkOnly() {
      this.onlyBookmarked = !this.onlyBookmarked
      this.doSearch()
    },
    copy(row) {
      const text = row.argumentText || row.gist || ''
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
        this.$message.warning('复制失败，请手动选择')
      }
      document.body.removeChild(ta)
    },
    insert(row) {
      const text = row.argumentText || row.gist || ''
      if (!store_insert(this, text)) {
        this.$message.warning('当前页面没有可插入的编辑器')
      }
    },
    bookmark(row) {
      const payload = {
        docId: row.id,
        caseId: this.caseStore.caseId || null,
        note: row.shortTitle || ''
      }
      const done = () => {
        row.bookmarked = !row.bookmarked
        this.$message.success(row.bookmarked ? '已加入答复收藏' : '已取消收藏')
      }
      if (row.bookmarked) {
        delKbBookmark(row.id).then(done).catch(() => {})
      } else {
        addKbBookmark(payload).then(done).catch(() => {})
      }
    },
    goLibrary() {
      this.store.closeKb()
      if (this.$route.path !== '/knowledge/search') {
        this.$router.push('/knowledge/search')
      }
    }
  }
}

function store_insert(vm, text) {
  const ok = vm.store.insertAtCursor(text)
  if (ok) vm.$message.success('已插入到光标处')
  return ok
}
</script>

<style lang="scss" scoped>
.lv-kb-drawer {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  width: var(--lv-drawer-w, clamp(360px, 28vw, 520px));
  display: flex;
  flex-direction: column;
  background: var(--lv-surface, #fff);
  border-left: 1px solid var(--lv-line, #dde2e8);
  box-shadow: -8px 0 24px rgba(20, 28, 38, 0.08);
  transform: translateX(102%);
  transition: transform 0.22s ease;
  z-index: 2001;

  &.is-open {
    transform: translateX(0);
  }

  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 44px;
    padding: 0 12px;
    border-bottom: 1px solid var(--lv-line, #eef1f4);
  }

  &__title {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 14px;
    font-weight: 600;
    color: var(--lv-text, #1b222b);
  }

  &__count {
    font-style: normal;
    font-size: 11px;
    font-weight: 400;
    color: #fff;
    background: var(--lv-accent, #a3231f);
    border-radius: 9px;
    padding: 1px 6px;
  }

  &__ops {
    display: flex;
    gap: 10px;
  }

  &__op {
    font-size: 15px;
    color: #8a919c;
    cursor: pointer;

    &:hover {
      color: var(--lv-accent, #a3231f);
    }

    &.is-on {
      color: #d9a217;
    }
  }

  &__search {
    padding: 10px 12px 6px;
    border-bottom: 1px solid var(--lv-line, #f1f3f6);
  }

  &__origin {
    margin-top: 6px;
    font-size: 11px;
    color: #98a0ab;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__list {
    flex: 1;
    overflow-y: auto;
    padding: 4px 0;
  }

  &__empty {
    padding: 40px 16px;
    text-align: center;
    font-size: 12px;
    color: #a6adb8;
    line-height: 1.7;
  }

  &__foot {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 36px;
    padding: 0 12px;
    border-top: 1px solid var(--lv-line, #eef1f4);
    font-size: 12px;
    color: #8a919c;
  }
}

.lv-kb-row {
  padding: 8px 12px;
  border-bottom: 1px solid #f4f6f8;
  cursor: default;

  &.is-active {
    background: #faf7f2;
  }

  &__line {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;
    cursor: pointer;
  }

  &__title {
    font-size: 13px;
    font-weight: 600;
    color: var(--lv-text, #1b222b);
    line-height: 1.45;
  }

  &__badges {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    flex-shrink: 0;
  }

  &__year {
    font-style: normal;
    font-size: 11px;
    color: #98a0ab;
  }

  &__gist {
    margin-top: 3px;
    font-size: 12px;
    line-height: 1.6;
    color: #5b6470;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;

    ::v-deep em {
      font-style: normal;
      color: var(--lv-accent, #a3231f);
      background: #f7ece9;
      padding: 0 2px;
    }
  }

  &__detail {
    margin-top: 8px;
    padding-top: 8px;
    border-top: 1px dashed #e6eaef;
  }

  &__kv {
    display: flex;
    gap: 8px;
    font-size: 12px;
    line-height: 1.7;

    label {
      width: 34px;
      color: #98a0ab;
      flex-shrink: 0;
    }

    span {
      color: #39424e;
    }
  }

  &__arg {
    margin-top: 6px;

    label {
      display: block;
      font-size: 11px;
      color: #98a0ab;
      margin-bottom: 2px;
    }

    p {
      margin: 0;
      font-size: 12.5px;
      line-height: 1.75;
      color: #39424e;
      white-space: pre-wrap;
    }
  }

  &__acts {
    margin-top: 10px;
    display: flex;
    gap: 6px;
  }

  &__hint {
    margin-top: 6px;
    font-size: 11px;
    color: #b0b7c1;
  }
}

.lv-badge {
  font-style: normal;
  font-size: 10px;
  line-height: 16px;
  padding: 0 5px;
  border-radius: 3px;
  background: #eef1f4;
  color: #6b7480;

  &.is-live {
    background: #e8f3ea;
    color: #2f7a45;
  }

  &.is-dead {
    background: #f7ece9;
    color: #a3231f;
  }

  &.is-quiet {
    background: #f0f2f5;
    color: #7d8590;
  }
}
</style>
