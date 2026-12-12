<template>
  <div v-if="open" class="lv-cmd-mask" @click.self="close">
    <div class="lv-cmd" role="dialog" aria-label="快速跳转">
      <div class="lv-cmd-input">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <circle cx="11" cy="11" r="7" /><path d="M20 20l-3.5-3.5" />
        </svg>
        <input
          ref="input"
          v-model="kw"
          placeholder="搜索菜单、案件、客户、合同，或直接输入动作…"
          @keydown.down.prevent="move(1)"
          @keydown.up.prevent="move(-1)"
          @keydown.enter.prevent="run"
          @keydown.esc.prevent="close"
        >
        <span class="lv-kbd">ESC</span>
      </div>
      <div class="lv-cmd-body">
        <template v-if="groups.length">
          <div v-for="g in groups" :key="g.name">
            <div class="lv-cmd-group">{{ g.name }}</div>
            <div
              v-for="item in g.items"
              :key="item.id"
              class="lv-cmd-item"
              :class="{ 'is-active': item.id === cursorId }"
              @mouseenter="hover(item)"
              @click="pick(item)"
            >
              <span class="lv-dot" :class="item.dot ? 'lv-dot--' + item.dot : ''" />
              <span>{{ item.label }}</span>
              <span class="lv-cmd-path">{{ item.path }}</span>
            </div>
          </div>
        </template>
        <div v-else class="lv-cmd-empty">没有匹配项，换个关键词试试</div>
      </div>
      <div class="lv-cmd-foot">
        <span><span class="lv-kbd">↑</span> <span class="lv-kbd">↓</span> 选择</span>
        <span><span class="lv-kbd">↵</span> 打开</span>
        <span><span class="lv-kbd">Ctrl</span> + <span class="lv-kbd">K</span> 唤起</span>
      </div>
    </div>
  </div>
</template>

<script>

/** 菜单扁平化：sidebarRouters → [{label, path, group}] */
function joinPath(base, p) {
  if (!p) return base || '/'
  if (p.startsWith('http')) return p
  if (p.startsWith('/')) return p
  const b = (base || '').replace(/\/+$/, '')
  return (b + '/' + p).replace(/\/{2,}/g, '/')
}

function flatten(routes, parent = [], basePath = '', out = []) {
  (routes || []).forEach(r => {
    if (!r || r.hidden) return
    const title = String((r.meta && r.meta.title) || r.name || '').trim()
    // 过滤掉空标题与字符串 'undefined'（部分路由 meta 缺失时会漏进来）
    const chain = (title ? parent.concat(title) : parent).filter(x => x && x !== 'undefined')
    const full = joinPath(basePath, r.path)
    if (r.children && r.children.length) {
      flatten(r.children, chain, full, out)
    } else if (r.path) {
      if (full === '/' || (full === '/index' && chain.length === 0)) return
      if (chain.length === 0) return
      out.push({
        label: chain.join(' / '),
        path: full,
        group: chain.length > 1 ? chain[0] : '页面'
      })
    }
  })
  return out
}

export default {
  name: 'LvCommand',
  data() {
    return {
      open: false,
      kw: '',
      cursor: 0,
      pages: [],
      acts: [
        { id: 'act-contract', label: '新建合同审查', group: '动作', path: '合同审查', to: '/lv/contract/review' },
        { id: 'act-case', label: '新建案件', group: '动作', path: '案件台账', to: '/lv/case/list' },
        { id: 'act-approval', label: '我的待办审批', group: '动作', path: '我的审批', to: '/lv/approval/my' },
        { id: 'act-client', label: '客户档案', group: '动作', path: '客户管理', to: '/lv/client/list' },
        { id: 'act-caselaw', label: '类案检索', group: '动作', path: '类案检索', to: '/caselaw' }
      ]
    }
  },
  computed: {
    items() {
      const kw = (this.kw || '').trim().toLowerCase()
      const all = this.pages.concat(this.acts)
      if (!kw) return all
      return all.filter(i => (i.label + ' ' + (i.path || '')).toLowerCase().indexOf(kw) >= 0)
    },
    groups() {
      const map = new Map()
      this.items.forEach(i => {
        const g = i.group || '页面'
        if (!map.has(g)) map.set(g, [])
        map.get(g).push(i)
      })
      return Array.from(map.entries()).map(([name, items]) => ({ name, items }))
    },
    flat() {
      return this.groups.reduce((acc, g) => acc.concat(g.items), [])
    },
    cursorId() {
      const it = this.flat[this.cursor]
      return it ? it.id : ''
    }
  },
  watch: {
    kw() {
      this.cursor = 0
    }
  },
  mounted() {
    this.buildPages()
    window.addEventListener('keydown', this.onKey)
    this.$root.$on('lv-command-open', this.show)
  },
  beforeDestroy() {
    window.removeEventListener('keydown', this.onKey)
    this.$root.$off('lv-command-open', this.show)
  },
  methods: {
    buildPages() {
      const routers = this.$store.state.permission.sidebarRouters || []
      const pages = flatten(routers)
      // 去掉重复与首页
      const seen = new Set()
      this.pages = pages.filter(p => {
        if (seen.has(p.path)) return false
        seen.add(p.path)
        return true
      })
    },
    onKey(e) {
      const k = (e.key || '').toLowerCase()
      if ((e.ctrlKey || e.metaKey) && k === 'k') {
        e.preventDefault()
        this.open ? this.close() : this.show()
        return
      }
      if (this.open && e.key === 'Escape') {
        e.preventDefault()
        this.close()
      }
    },
    show() {
      this.buildPages()
      this.open = true
      this.kw = ''
      this.cursor = 0
      this.$nextTick(() => {
        const el = this.$refs.input
        if (el) el.focus()
      })
    },
    close() {
      this.open = false
    },
    move(step) {
      const n = this.flat.length
      if (!n) return
      this.cursor = (this.cursor + step + n) % n
    },
    hover(item) {
      const idx = this.flat.findIndex(i => i.id === item.id)
      if (idx >= 0) this.cursor = idx
    },
    run() {
      const it = this.flat[this.cursor]
      if (it) this.pick(it)
    },
    pick(item) {
      this.close()
      const to = item.to || item.path
      if (!to) return
      if (this.$route.path === to) return
      this.$router.push(to).catch(() => {})
    }
  }
}
</script>
