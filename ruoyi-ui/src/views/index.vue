<template>
  <div class="lv-page lv-home">
    <!-- 页头：今天该干什么，一句话说清 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          工作台
          <em>DASHBOARD</em>
        </h2>
        <p class="lv-page-sub">
          {{ greeting }}，{{ userName }}。今天是 {{ today }}。
          <template v-if="todo > 0">有 <b>{{ todo }}</b> 项审批等你处理，</template>
          <template v-if="upcomingCount > 0">未来 30 天有 <b>{{ upcomingCount }}</b> 个期限到期，</template>
          手头 <b>{{ caseTotal }}</b> 件在办案件。
        </p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-search" @click="go('/lv/law/search-page')">查法条</el-button>
        <el-button size="small" type="primary" icon="el-icon-document-checked" @click="go('/lv/contract/review')">审查合同</el-button>
      </div>
    </div>

    <!-- 四张主指标：每张都可点，直接进对应模块 -->
    <lv-skeleton v-if="kpiLoading" type="cards" :count="4" />
    <div v-else class="lv-stat-row lv-kpi-row">
      <div
        v-for="card in kpiCards.slice(0, 4)"
        :key="card.key"
        class="lv-stat is-clickable lv-stagger"
        role="button"
        tabindex="0"
        :title="card.hint || card.label"
        @click="go(card.path)"
        @keyup.enter="go(card.path)"
      >
        <div class="lv-stat-label">{{ card.label }}</div>
        <div class="lv-stat-value" :class="card.tone">{{ card.value }}</div>
        <div class="lv-stat-foot">{{ card.foot }}</div>
      </div>
    </div>

    <!-- 图表面板：堆叠柱 / 带网格折线 / 环形 -->
    <div class="gd-analytics" :class="{ 'is-loading': dashLoading }">
      <div class="lv-panel gd-card gd-card--bars">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>用印流水</h3>
            <span class="count">近 {{ monthSpan }} 个月 · 合同章与其他分色</span>
          </div>
          <div class="lv-period">
            <button
              v-for="span in [6, 12]"
              :key="span"
              type="button"
              class="lv-period-btn"
              :class="{ 'is-active': monthSpan === span }"
              @click="switchSpan(span)"
            >{{ span }} 个月</button>
          </div>
        </div>
        <div class="lv-panel-body">
          <svg class="gd-svg" viewBox="0 0 100 120" preserveAspectRatio="none" aria-hidden="true">
            <line v-for="n in 4" :key="'gb' + n" x1="0" :y1="n * 24" x2="100" :y2="n * 24" class="gd-grid-line" />
            <g v-for="bar in dash.bars" :key="bar.label">
              <rect :x="bar.contract.x" :y="bar.contract.y" :width="bar.contract.w" :height="bar.contract.h" rx="4" class="gd-bar-contract" />
              <rect :x="bar.other.x" :y="bar.other.y" :width="bar.other.w" :height="bar.other.h" rx="4" class="gd-bar-other" />
              <title>{{ bar.label }} · 共 {{ bar.total }} 次</title>
            </g>
          </svg>
          <div class="gd-axis">
            <span v-for="bar in dash.bars" :key="'l' + bar.label">{{ bar.label }}</span>
          </div>
          <div class="gd-legend">
            <span><i class="gd-dot gd-dot--contract" />合同章</span>
            <span><i class="gd-dot gd-dot--other" />其他印章</span>
            <span class="gd-legend-note">数据来源：用印台账最近 100 条流水</span>
          </div>
        </div>
      </div>

      <div class="lv-panel gd-card gd-card--line">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>近 14 天工作量</h3>
            <span class="count">合同审查、类案检索、文书撰写、法条核对都会留痕</span>
          </div>
        </div>
        <div class="lv-panel-body">
          <svg class="gd-svg" viewBox="0 0 100 120" preserveAspectRatio="none" aria-hidden="true">
            <line v-for="n in 4" :key="'lb' + n" x1="0" :y1="n * 24" x2="100" :y2="n * 24" class="gd-grid-line" />
            <polygon :points="dash.line.area" class="gd-line-area" />
            <polyline :points="dash.line.points" class="gd-line-path" />
            <circle v-for="(dot, i) in dash.line.dots" :key="'d' + i" :cx="dot.x" :cy="dot.y" r="1.4" class="gd-line-dot" />
          </svg>
          <div class="gd-axis gd-axis--scatter">
            <span v-for="(dot, i) in dash.line.labels" :key="'dl' + i">{{ dot.label }}</span>
          </div>
        </div>
      </div>

      <div class="lv-panel gd-card gd-card--donut">
        <div class="lv-panel-head">
          <div class="lv-panel-title">
            <h3>在办案件构成</h3>
            <span class="count">按细分类型聚合</span>
          </div>
        </div>
        <div class="lv-panel-body gd-donut-body">
          <svg class="gd-donut" viewBox="0 0 100 100" aria-hidden="true">
            <circle cx="50" cy="50" :r="40" class="gd-donut-track" />
            <circle
              v-for="(seg, i) in dash.donut.segs"
              :key="'sg' + i"
              cx="50"
              cy="50"
              :r="40"
              class="gd-donut-seg"
              :stroke="seg.color"
              :stroke-dasharray="seg.dash"
              :stroke-dashoffset="seg.offset"
            />
            <text x="50" y="47" class="gd-donut-num">{{ dash.donut.total }}</text>
            <text x="50" y="60" class="gd-donut-cap">在办</text>
          </svg>
          <ul class="gd-donut-legend">
            <li v-for="(seg, i) in dash.donut.segs" :key="'lg' + i">
              <i class="gd-dot" :style="{ background: seg.color }" />
              <span class="gd-donut-name">{{ seg.name }}</span>
              <span class="gd-donut-val lv-num">{{ seg.v }} · {{ seg.pct }}%</span>
            </li>
            <li v-if="!dash.donut.segs.length" class="gd-donut-empty">还没有在办案件</li>
          </ul>
        </div>
      </div>
    </div>

    <!-- 四列泳道看板 -->
    <div class="lv-panel gd-lanes">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>今日看板</h3>
          <span class="count">待审批、临期、在办、留痕，四列各取前四条</span>
        </div>
        <div class="lv-panel-tools">
          <button type="button" class="lv-link-btn" @click="go('/lv/approval/My')">
            审批中心 <i class="el-icon-arrow-right" />
          </button>
        </div>
      </div>
      <div class="lv-panel-body gd-lane-grid">
        <div class="gd-lane">
          <div class="gd-lane-head"><span>待我审批</span><b class="lv-num">{{ todo }}</b></div>
          <div v-for="row in dash.lanes.todo" :key="row.key" class="gd-lane-card" @click="go(row.path)">
            <div class="gd-lane-title">{{ row.title }}</div>
            <div class="gd-lane-meta"><span class="lv-pill" :class="row.pill">{{ row.meta }}</span></div>
          </div>
          <div v-if="!dash.lanes.todo.length" class="gd-lane-empty">没有等你处理的单子</div>
        </div>
        <div class="gd-lane">
          <div class="gd-lane-head"><span>30 天内到期</span><b class="lv-num">{{ upcomingCount }}</b></div>
          <div v-for="row in dash.lanes.due" :key="row.key" class="gd-lane-card" @click="go(row.path)">
            <div class="gd-lane-title">{{ row.title }}</div>
            <div class="gd-lane-meta"><span class="lv-pill" :class="row.pill">{{ row.meta }}</span></div>
          </div>
          <div v-if="!dash.lanes.due.length" class="gd-lane-empty">近 30 天没有到期期限</div>
        </div>
        <div class="gd-lane">
          <div class="gd-lane-head"><span>在办案件</span><b class="lv-num">{{ caseTotal }}</b></div>
          <div v-for="row in dash.lanes.cases" :key="row.key" class="gd-lane-card" @click="go(row.path)">
            <div class="gd-lane-title">{{ row.title }}</div>
            <div class="gd-lane-meta"><span class="lv-pill" :class="row.pill">{{ row.meta }}</span></div>
          </div>
          <div v-if="!dash.lanes.cases.length" class="gd-lane-empty">台账里还没有案件</div>
        </div>
        <div class="gd-lane">
          <div class="gd-lane-head"><span>最近留痕</span><b class="lv-num">{{ recent.length }}</b></div>
          <div v-for="row in dash.lanes.recent" :key="row.key" class="gd-lane-card" @click="go(row.path)">
            <div class="gd-lane-title">{{ row.title }}</div>
            <div class="gd-lane-meta"><span class="lv-pill" :class="row.pill">{{ row.meta }}</span></div>
          </div>
          <div v-if="!dash.lanes.recent.length" class="gd-lane-empty">还没有工作留痕</div>
        </div>
      </div>
    </div>

    <!-- 入口卡区：胶囊分组筛选 + Bento 网格 -->
    <div class="lv-filter-pills" role="tablist" aria-label="功能分组筛选">
      <button
        v-for="tab in ['全部'].concat(entryGroupNames)"
        :key="tab"
        type="button"
        role="tab"
        :aria-selected="activeGroup === tab"
        class="lv-filter-pill"
        :class="{ 'is-active': activeGroup === tab }"
        @click="activeGroup = tab"
      >
        {{ tab }}
      </button>
    </div>
    <div class="lv-entry-grid">
      <a
        v-for="entry in filteredEntries"
        :key="entry.path"
        class="lv-entry-card lv-stagger"
        :href="entry.path"
        @click.prevent="go(entry.path)"
      >
        <div class="lv-entry-top">
          <span class="lv-entry-icon" :class="'lv-entry-icon--' + entry.tone">
            <i :class="entry.icon" />
          </span>
          <span class="lv-entry-kicker">{{ entry.group }}</span>
        </div>
        <div class="lv-entry-title">{{ entry.title }}</div>
        <div class="lv-entry-desc">{{ entry.desc }}</div>
        <div class="lv-entry-foot">
          <span class="lv-entry-go">进入 <i class="el-icon-arrow-right" /></span>
        </div>
      </a>
    </div>

    <!-- 最近动态 -->
    <div class="lv-panel lv-recent">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>最近动态</h3>
          <span class="count">最近 {{ recent.length }} 条工作留痕</span>
        </div>
        <div class="lv-panel-tools">
          <button type="button" class="lv-link-btn" @click="go('/lv/history/list')">
            全部记录 <i class="el-icon-arrow-right" />
          </button>
        </div>
      </div>

      <div class="lv-panel-body lv-recent-body">
        <!-- 加载中：骨架屏 -->
        <lv-skeleton v-if="recentLoading" type="text" :rows="5" />

        <!-- 失败：可重试 -->
        <div v-else-if="recentError" class="lv-empty">
          <div class="lv-empty-mark"><i class="el-icon-warning-outline" /></div>
          <div class="lv-empty-title">最近动态加载失败</div>
          <div class="lv-empty-desc">{{ recentError }}</div>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" plain @click="loadRecent">重试</el-button>
            <el-button size="small" @click="go('/lv/history/list')">打开历史记录</el-button>
          </div>
        </div>

        <!-- 空态：给下一步 -->
        <div v-else-if="!recent.length" class="lv-empty">
          <div class="lv-empty-mark">无</div>
          <div class="lv-empty-title">还没有工作记录</div>
          <div class="lv-empty-desc">合同审查、类案检索、文书撰写与法条核对都会自动留痕，做完第一件事这里就有内容。</div>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" @click="go('/lv/contract/review')">去审查合同</el-button>
            <el-button size="small" @click="go('/lv/law/search-page')">查一条法条</el-button>
          </div>
        </div>

        <!-- 有数据 -->
        <ul v-else class="lv-feed">
          <li
            v-for="item in recent"
            :key="item.id"
            class="lv-feed-item"
            @click="openRecord(item)"
          >
            <span class="lv-pill" :class="modulePill(item.module)">{{ moduleLabel(item.module) }}</span>
            <span class="lv-feed-title">{{ item.title || '未命名记录' }}</span>
            <span class="lv-feed-summary">{{ item.summary || '' }}</span>
            <span class="lv-feed-time lv-num">{{ fmtTime(item.createTime) }}</span>
          </li>
        </ul>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">最近 8 条工作留痕 · 全部记录在「历史记录」里按模块与日期筛选</span>
        <button type="button" class="lv-link-btn" @click="go('/lv/history/list')">查看全部 <i class="el-icon-arrow-right" /></button>
      </div>
    </div>

    <!-- 版本信息 -->
    <div class="lv-footer">
      <span>LawinJ <b>v{{ version }}</b> · AGPL-3.0</span>
      <span class="lv-footer-sep">·</span>
      <span>基于 RuoYi-Vue <b>{{ ruoyiVersion }}</b> 前端框架</span>
      <span class="lv-footer-sep">·</span>
      <span>法条数据以现行有效法律为准，引用前请以「法条核对」复核</span>
    </div>
  </div>
</template>

<script>
import { mapGetters } from 'vuex'
import { getLawStats } from '@/api/lvheng/law'
import { getApprovalStats, listApprovals } from '@/api/lvheng/approval'
import { listCase, getUpcomingDeadlines } from '@/api/lvheng/case'
import { clientStats } from '@/api/lvheng/client'
import { getSealStats, listSeal } from '@/api/lvheng/seal'
import { listHistory } from '@/api/lvheng/history'
import LvSkeleton from '@/components/LvSkeleton'

/** 模块 -> 胶囊配色（与历史记录页同一套含义） */
const MODULE_PILL = {
  review: 'lv-pill--seal',
  case: 'lv-pill--info',
  caselaw: 'lv-pill--pass',
  draft: 'lv-pill--mid',
  statute: 'lv-pill--low'
}

const MODULE_LABEL = {
  review: '合同审查',
  case: '类案检索',
  caselaw: '类案检索',
  draft: '文书撰写',
  statute: '法条核对',
  misc: '其他',
  contract: '合同审查',
  law: '法条核对',
  analysis: '类案检索',
  document: '文书撰写'
}

/** v1.0 仍是占位的入口。并行改 entries 数组时不用改这份名单。 */
class HomeEntryGate {
  static deferred(entry) {
    if (!entry) return false
    if (entry.title === '案例与类案') return true
    return entry.path === '/lv/tools/caselaw'
  }
}

export default {
  name: 'LvHome',
  components: { LvSkeleton },
  filters: {
    num(value) {
      if (value === null || value === undefined || value === '') return '0'
      return String(value).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    }
  },
  data() {
    return {
      version: '0.1.0',
      ruoyiVersion: '3.9.2',
      lawBaseDate: '《民法典》施行后',

      // 指标
      kpiLoading: true,

      // 图表与泳道看板（纯 SVG，数据全部来自现有接口）
      dashLoading: true,
      monthSpan: 6,
      dash: {
        bars: [],
        barMax: 1,
        line: { points: '', area: '', dots: [], labels: [] },
        donut: { segs: [], total: 0, kinds: [] },
        lanes: { todo: [], due: [], cases: [], recent: [] }
      },
      stats: { laws: 0, articles: 0, retired: 0 },
      todo: 0,
      upcomingCount: 0,
      caseTotal: 0,
      clientTotal: 0,
      sealTotal: 0,
      sealMonth: 0,
      sealSampleFull: false,

      // 最近动态
      recent: [],
      recentLoading: true,
      recentError: '',
      activeGroup: '全部',

      /* 功能入口只改这个数组。12 张：4 列=3 行、3 列=4 行、2 列=6 行，三档都填满。
         分组按「合同 · 案件研判 · 业务办理 · 协同审批 · 客户档案 · 检索工具」六类。 */
      entries: [
        {
          group: '合同',
          title: '合同审查',
          desc: '粘贴合同全文，按类型与己方立场扫出风险条款，出审查意见与修改建议。',
          path: '/lv/contract/review',
          icon: 'el-icon-document-checked',
          tone: 'seal'
        },
        {
          group: '合同',
          title: '批量审查',
          desc: '一次放入多份合同，排队跑同一套规则，逐份给出评分与风险摘要。',
          path: '/lv/contract/batch',
          icon: 'el-icon-files',
          tone: 'ink'
        },
        {
          group: '合同',
          title: '版本对比',
          desc: '对照送审稿与回稿，看改了哪些条款、评分升降，以及新增或删掉的句子。',
          path: '/lv/contract/compare',
          icon: 'el-icon-copy-document',
          tone: 'ink'
        },
        {
          group: '类案检索',
          title: '类案检索',
          desc: '把案情拆成检索要素，生成三套检索式，并给出裁判口径与比对要点。',
          path: '/caselaw',
          icon: 'el-icon-search',
          tone: 'seal'
        },
        {
          group: '业务办理',
          title: '案件台账',
          desc: '在办案件的当事人、期限与进展集中在一处，临期先冒头。',
          path: '/lv/case/list',
          icon: 'el-icon-suitcase',
          tone: 'ink'
        },
        {
          group: '业务办理',
          title: '文书撰写',
          desc: '选模板、填要素，一键生成起诉状、答辩状、律师函并导出 Word。',
          path: '/lv/draft',
          icon: 'el-icon-edit-outline',
          tone: 'seal'
        },
        {
          group: '协同审批',
          title: '审批中心',
          desc: '待办、我发起、抄送与已办在一处处理，立案、用印、请假都从这里走。',
          path: '/lv/approval/My',
          icon: 'el-icon-s-check',
          tone: 'seal'
        },
        {
          group: '协同审批',
          title: '成员状态',
          desc: '看谁在办公室、谁外出开庭或请假，安排协作与代审前先看一眼。',
          path: '/lv/member/presence',
          icon: 'el-icon-s-custom',
          tone: 'ink'
        },
        {
          group: '客户档案',
          title: '客户管理',
          desc: '客户档案、联系人、关联案件与利冲提示，集中在一处维护。',
          path: '/lv/client/list',
          icon: 'el-icon-office-building',
          tone: 'seal'
        },
        {
          group: '检索工具',
          title: '法条检索',
          desc: '在数万条条文中检索，命中词高亮，法条原文一键复制引用。',
          path: '/lv/law/search-page',
          icon: 'el-icon-reading',
          tone: 'seal'
        },
        {
          group: '检索工具',
          title: '历史记录',
          desc: '审查、分析、检索与文书都自动留痕，按模块和日期翻回上一次的做法。',
          path: '/lv/history/list',
          icon: 'el-icon-time',
          tone: 'ink'
        }
      ]
    }
  },
  computed: {
    ...mapGetters(['name']),
    userName() {
      return this.name || '同事'
    },
    shownEntries() {
      return this.entries.filter(entry => !HomeEntryGate.deferred(entry))
    },
    filteredEntries() {
      if (!this.activeGroup || this.activeGroup === '全部') return this.shownEntries
      return this.shownEntries.filter(entry => entry.group === this.activeGroup)
    },
    entryGroupNames() {
      const names = []
      this.shownEntries.forEach((entry) => {
        if (entry.group && names.indexOf(entry.group) === -1) names.push(entry.group)
      })
      return names
    },
    greeting() {
      const hour = new Date().getHours()
      if (hour < 6) return '夜深了'
      if (hour < 12) return '上午好'
      if (hour < 14) return '午间好'
      if (hour < 18) return '下午好'
      return '晚上好'
    },
    today() {
      const now = new Date()
      const week = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
      return now.getFullYear() + ' 年 ' + (now.getMonth() + 1) + ' 月 ' + now.getDate() + ' 日 ' + week[now.getDay()]
    },
    kpiCards() {
      const num = this.$options.filters.num
      return [
        {
          key: 'approval',
          label: '待我审批',
          value: num(this.todo),
          tone: this.todo > 0 ? 'is-seal' : '',
          foot: this.todo > 0 ? '待处理，点此进入审批' : '暂无待办审批',
          icon: 'el-icon-s-check',
          path: '/lv/approval/my'
        },
        {
          key: 'upcoming',
          label: '未来 30 天到期',
          value: num(this.upcomingCount),
          tone: this.upcomingCount > 0 ? 'is-high' : 'is-pass',
          foot: this.upcomingCount > 0 ? '案件期限，点此查看' : '近期没有到期期限',
          icon: 'el-icon-alarm-clock',
          path: '/lv/tools/deadline'
        },
        {
          key: 'case',
          label: '在办案件',
          value: num(this.caseTotal),
          tone: '',
          foot: '含待立案与在审案件',
          icon: 'el-icon-suitcase',
          path: '/lv/case/list'
        },
        {
          key: 'client',
          label: '客户数',
          value: num(this.clientTotal),
          tone: '',
          foot: '客户档案与关联案件',
          icon: 'el-icon-user',
          path: '/lv/client/list'
        },
        {
          key: 'law',
          label: '法条库',
          value: num(this.stats.laws),
          tone: '',
          foot: '条文 ' + num(this.stats.articles) + ' 条 · 已废止 ' + num(this.stats.retired) + ' 部',
          icon: 'el-icon-reading',
          path: '/lv/law/search-page'
        },
        {
          key: 'seal',
          label: '本月用印',
          value: num(this.sealMonth),
          tone: '',
          foot: this.sealSampleFull
            ? '按最近 100 条流水估算，实际可能更多'
            : '累计 ' + num(this.sealTotal) + ' 次用印流水',
          icon: 'el-icon-postcard',
          path: '/lv/approval/seal'
        }
      ]
    }
  },
  created() {
    this.loadKpi()
    this.loadRecent()
    this.loadDash()
  },
  methods: {
    /* ---------------- 指标 ---------------- */
    loadKpi() {
      this.kpiLoading = true
      const pending = []
      const track = (promise) => {
        pending.push(promise)
        return promise
      }

      track(getLawStats().then((res) => {
        this.stats = res.data || { laws: 0, articles: 0, retired: 0 }
      }).catch(() => {
        // 统计失败不阻断首页展示，保留 0
      }))

      track(getApprovalStats().then((res) => {
        const data = (res && res.data) || {}
        this.todo = Number(data.todo || 0)
      }).catch(() => {}))

      track(getUpcomingDeadlines(30).then((res) => {
        const rows = (res && res.data) || []
        this.upcomingCount = rows.length
      }).catch(() => {}))

      track(listCase({ pageNum: 1, pageSize: 1 }).then((res) => {
        this.caseTotal = Number((res && res.total) || 0)
      }).catch(() => {}))

      track(clientStats().then((res) => {
        const data = (res && res.data) || {}
        this.clientTotal = Number(data.total || 0)
      }).catch(() => {}))

      track(getSealStats().then((res) => {
        const data = (res && res.data) || {}
        this.sealTotal = Number(data.total || 0)
      }).catch(() => {}))

      // 本月用印：/lv/seal/stats 只有累计口径，没有月份维度；
      // 这里取最近 100 条流水（接口 pageSize 上限 100）按用印日期落在本月计数，
      // 本月流水超过 100 条时会低估——已在验收报告里记为待补的接口缺口。
      track(listSeal({ pageNum: 1, pageSize: 100 }).then((res) => {
        const rows = (res && res.rows) || []
        const prefix = this.monthKey(new Date())
        this.sealMonth = rows.filter((row) => String(row.useDate || '').slice(0, 7) === prefix).length
        this.sealSampleFull = rows.length >= 100
      }).catch(() => {}))

      const settle = (promise) => promise.then(() => null, () => null)
      Promise.all(pending.map(settle)).then(() => {
        this.kpiLoading = false
      })
    },

    /* ---------------- 图表面板 ---------------- */
    loadDash() {
      this.dashLoading = true
      const safe = (p) => p.then((r) => r).catch(() => null)
      Promise.all([
        safe(listSeal({ pageNum: 1, pageSize: 100 })),
        safe(listHistory({ pageNum: 1, pageSize: 100 })),
        safe(listCase({ pageNum: 1, pageSize: 100 })),
        safe(listApprovals({ box: 1, pageNum: 1, pageSize: 4 })),
        safe(getUpcomingDeadlines(30))
      ]).then(([sealRes, hisRes, caseRes, todoRes, dueRes]) => {
        const seals = (sealRes && sealRes.rows) || []
        const histories = (hisRes && hisRes.rows) || []
        const cases = (caseRes && caseRes.rows) || []
        const todos = (todoRes && todoRes.rows) || []
        const dues = (dueRes && (dueRes.data || dueRes.rows)) || []

        this.dash.bars = this.buildStack(seals, this.monthSpan)
        this.dash.line = this.buildLine(histories)
        this.dash.donut = this.buildDonut(cases)
        this.dash.lanes = {
          todo: todos.slice(0, 4).map((r) => ({
            key: 'a' + r.id,
            title: r.title || r.typeName || '审批单 #' + r.id,
            meta: (r.applicant || r.createBy || '') + ' · ' + (r.typeName || ''),
            pill: this.approvalPill(r.status),
            path: '/lv/approval/My'
          })),
          due: dues.slice(0, 4).map((r, i) => ({
            key: 'd' + i + (r.id || ''),
            title: r.label || r.deadlineTypeLabel || '案件期限',
            meta: (r.caseName || '') + ' · ' + (r.date || ''),
            pill: this.duePill(r),
            path: '/lv/case/list'
          })),
          cases: cases.slice(0, 4).map((r) => ({
            key: 'c' + r.id,
            title: r.name || '案件 #' + r.id,
            meta: (r.caseSubtype || r.caseCategory || '') + ' · ' + (r.statusLabel || r.status || ''),
            pill: 'lv-pill--info',
            path: '/lv/case/list'
          })),
          recent: this.recent.slice(0, 4).map((r) => ({
            key: 'h' + r.id,
            title: r.title || '工作记录',
            meta: this.moduleLabel(r.module) + ' · ' + this.fmtTime(r.createTime),
            pill: this.modulePill(r.module),
            path: '/lv/history/list'
          }))
        }
      }).finally(() => {
        this.dashLoading = false
      })
    },

    /** 近 N 个月的用印数量：按「合同章 / 其他」拆成两段堆叠柱 */
    buildStack(rows, span) {
      const now = new Date()
      const months = []
      for (let i = span - 1; i >= 0; i -= 1) {
        const d = new Date(now.getFullYear(), now.getMonth() - i, 1)
        const mm = d.getMonth() + 1
        months.push({
          key: d.getFullYear() + '-' + (mm < 10 ? '0' + mm : String(mm)),
          label: (mm < 10 ? '0' + mm : String(mm)) + '月',
          contract: 0,
          other: 0
        })
      }
      rows.forEach((row) => {
        const key = String(row.useDate || row.createTime || '').slice(0, 7)
        const slot = months.find((m) => m.key === key)
        if (!slot) return
        if (String(row.sealType || '').indexOf('合同') >= 0) slot.contract += 1
        else slot.other += 1
      })
      const max = Math.max(1, ...months.map((m) => m.contract + m.other))
      const base = 96
      const gap = 100 / months.length
      const barW = Math.min(9, gap * 0.46)
      const bars = months.map((m, i) => {
        const x = +(gap * i + (gap - barW) / 2).toFixed(2)
        const hc = (m.contract / max) * base
        const ho = (m.other / max) * base
        return {
          label: m.label,
          x: x,
          w: barW,
          total: m.contract + m.other,
          contract: { x: x, y: +(base + 12 - hc).toFixed(2), w: barW, h: +Math.max(m.contract ? 2 : 0, hc).toFixed(2) },
          other: { x: x, y: +(base + 12 - hc - ho).toFixed(2), w: barW, h: +Math.max(m.other ? 2 : 0, ho).toFixed(2) }
        }
      })
      return bars
    },

    /** 近 14 天工作留痕数量：折线 + 面积 */
    buildLine(rows) {
      const days = []
      const now = new Date()
      for (let i = 13; i >= 0; i -= 1) {
        const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i)
        const mm = d.getMonth() + 1
        const dd = d.getDate()
        days.push({
          key: d.getFullYear() + '-' + (mm < 10 ? '0' + mm : String(mm)) + '-' + (dd < 10 ? '0' + dd : String(dd)),
          label: (mm < 10 ? '0' + mm : String(mm)) + '/' + (dd < 10 ? '0' + dd : String(dd)),
          v: 0
        })
      }
      rows.forEach((row) => {
        const key = String(row.createTime || '').slice(0, 10)
        const slot = days.find((d) => d.key === key)
        if (slot) slot.v += 1
      })
      const max = Math.max(1, ...days.map((d) => d.v))
      const W = 100
      const H = 96
      const step = W / (days.length - 1)
      const pts = days.map((d, i) => {
        const x = +(i * step).toFixed(2)
        const y = +(H + 12 - (d.v / max) * H).toFixed(2)
        return { x: x, y: y, v: d.v, label: d.label }
      })
      const points = pts.map((p) => p.x + ',' + p.y).join(' ')
      const area = '0,' + (H + 12) + ' ' + points + ' ' + W + ',' + (H + 12)
      return {
        points: points,
        area: area,
        dots: pts.filter((p) => p.v > 0),
        labels: [pts[0], pts[Math.floor(pts.length / 2)], pts[pts.length - 1]],
        max: max
      }
    },

    /** 在办案件按类型分的环形图 */
    buildDonut(rows) {
      const groups = []
      rows.forEach((row) => {
        const name = row.caseSubtype || row.caseCategory || '其他'
        const hit = groups.find((g) => g.name === name)
        if (hit) hit.v += 1
        else groups.push({ name: name, v: 1 })
      })
      groups.sort((a, b) => b.v - a.v)
      const top = groups.slice(0, 4)
      const rest = groups.slice(4).reduce((sum, g) => sum + g.v, 0)
      if (rest > 0) top.push({ name: '其他', v: rest })
      const total = top.reduce((sum, g) => sum + g.v, 0)
      const colors = ['var(--g-coral)', 'var(--g-teal)', 'var(--g-ochre)', 'var(--g-muted)', 'var(--g-line)']
      const R = 40
      const C = 2 * Math.PI * R
      let acc = 0
      const segs = top.map((g, i) => {
        const frac = total ? g.v / total : 0
        const seg = {
          name: g.name,
          v: g.v,
          pct: Math.round(frac * 100),
          color: colors[i % colors.length],
          dash: (frac * C).toFixed(2) + ' ' + C.toFixed(2),
          offset: (-acc * C).toFixed(2)
        }
        acc += frac
        return seg
      })
      return { segs: segs, total: total, kinds: top.length }
    },

    approvalPill(status) {
      const key = String(status || '')
      if (key === 'approved') return 'lv-pill--pass'
      if (key === 'rejected') return 'lv-pill--high'
      if (key === 'running') return 'lv-pill--seal'
      return 'lv-pill--muted'
    },

    duePill(row) {
      const days = Number(row.daysLeft)
      if (!isNaN(days) && days < 0) return 'lv-pill--high'
      if (!isNaN(days) && days <= 7) return 'lv-pill--mid'
      return 'lv-pill--low'
    },

    switchSpan(span) {
      if (this.monthSpan === span) return
      this.monthSpan = span
      listSeal({ pageNum: 1, pageSize: 100 }).then((res) => {
        this.dash.bars = this.buildStack((res && res.rows) || [], span)
      }).catch(() => {})
    },

    /* ---------------- 最近动态 ---------------- */
    loadRecent() {
      this.recentLoading = true
      this.recentError = ''
      listHistory({ pageNum: 1, pageSize: 5 }).then((res) => {
        this.recent = (res && res.rows) || []
      }).catch((err) => {
        this.recent = []
        this.recentError = (err && err.message) || '网络异常，请稍后重试'
      }).finally(() => {
        this.recentLoading = false
      })
    },
    openRecord(item) {
      if (!item) return
      this.go('/lv/history/list')
    },
    moduleLabel(value) {
      const key = String(value || '')
      return MODULE_LABEL[key] || key || '未分类'
    },
    modulePill(value) {
      const key = String(value || '')
      return MODULE_PILL[key] || 'lv-pill--muted'
    },
    monthKey(date) {
      const month = date.getMonth() + 1
      return date.getFullYear() + '-' + (month < 10 ? '0' + month : String(month))
    },
    dateKey(date) {
      const month = date.getMonth() + 1
      const day = date.getDate()
      return date.getFullYear() + '-' + (month < 10 ? '0' + month : String(month)) + '-' + (day < 10 ? '0' + day : String(day))
    },
    fmtTime(value) {
      if (!value) return '—'
      const text = String(value)
      if (text.length < 10) return text
      if (text.slice(0, 10) === this.dateKey(new Date())) {
        return text.slice(11, 16) || '今天'
      }
      return text.slice(5, 16) || text.slice(0, 10)
    },
    go(path) {
      this.$router.push(path)
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-home {
  max-width: 1320px;
}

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

/* 指标卡：数值语气色只承载含义 */
.lv-kpi-row {
  .lv-stat.is-clickable:hover .lv-stat-value {
    color: var(--lv-seal);
  }
}

/* 入口卡：≥1300 四列、900–1300 三列、<900 两列。12 张三档都填满。 */
.lv-entry-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 14px;
  margin-top: 4px;
  font-size: 12px;
  letter-spacing: .08em;
  color: var(--lv-ink-4);

  span {
    position: relative;
    padding-left: 10px;

    &::before {
      content: '';
      position: absolute;
      left: 0;
      top: 50%;
      width: 4px;
      height: 4px;
      margin-top: -2px;
      border-radius: 50%;
      background: var(--lv-seal);
    }
  }
}

.lv-entry-card {
  position: relative;
  text-align: left;
  text-decoration: none;
  color: inherit;
  padding: 18px 18px 14px;
  border: 1px solid var(--lv-line);
  border-radius: var(--lv-r-lg);
  background: var(--lv-surface);
  box-shadow: var(--lv-shadow-xs);
  cursor: pointer;
  transition: transform var(--lv-dur-2) var(--lv-ease), box-shadow var(--lv-dur-2) var(--lv-ease),
    border-color var(--lv-dur-2) var(--lv-ease);
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;

  &:hover {
    transform: translateY(-3px);
    border-color: var(--lv-seal-line);
    box-shadow: var(--lv-shadow-md);

    .lv-entry-go {
      color: var(--lv-seal);
    }
  }

  &:focus-visible {
    outline: none;
    box-shadow: var(--lv-ring);
  }
}

.lv-entry-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.lv-entry-icon {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border-radius: 9px;
  font-size: 17px;

  &--seal {
    background: var(--lv-seal-soft);
    color: var(--lv-seal);
    border: 1px solid var(--lv-seal-line);
  }

  &--ink {
    background: var(--lv-surface-3);
    color: var(--lv-ink-2);
    border: 1px solid var(--lv-line-2);
  }
}

.lv-entry-kicker {
  font-size: 10.5px;
  letter-spacing: .14em;
  color: var(--lv-ink-4);
}

.lv-entry-title {
  margin-top: 14px;
  font-family: var(--lv-serif);
  font-size: 16px;
  font-weight: 600;
  letter-spacing: .03em;
  color: var(--lv-ink);
}

.lv-entry-desc {
  margin-top: 8px;
  font-size: 12.5px;
  line-height: 1.8;
  color: var(--lv-ink-3);
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 5.4em;
}

.lv-entry-foot {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--lv-line-2);
}

.lv-entry-go {
  font-size: 11.5px;
  letter-spacing: .08em;
  color: var(--lv-ink-4);
  transition: color var(--lv-dur-1) var(--lv-ease);
}

/* 最近动态 */
.lv-recent {
  margin-top: 16px;
}

.lv-recent-body {
  padding: 0 0 6px;
}

.lv-feed {
  list-style: none;
  margin: 0;
  padding: 0;
}

.lv-feed-item {
  display: flex;
  align-items: center;
  gap: 12px;
  height: var(--lv-row-h);
  border-bottom: 1px solid var(--lv-line-2);
  cursor: pointer;
  transition: background var(--lv-dur-1) var(--lv-ease);

  &:last-child {
    border-bottom: 0;
  }

  &:hover {
    background: var(--lv-surface-2);

    .lv-feed-title {
      color: var(--lv-seal);
    }
  }
}

.lv-feed-title {
  font-size: var(--lv-fs-body);
  color: var(--lv-ink-2);
  font-weight: 500;
  max-width: 40%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  transition: color var(--lv-dur-1) var(--lv-ease);
}

.lv-feed-summary {
  flex: 1;
  min-width: 0;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lv-feed-time {
  flex: none;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
}

/* 版本信息 */
.lv-footer {
  margin-top: 18px;
  padding: 12px 4px 2px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: var(--lv-ink-4);

  b {
    color: var(--lv-ink-2);
    font-weight: 600;
  }
}

.lv-footer-sep {
  opacity: .45;
}

@media (max-width: 760px) {
  .lv-feed-item {
    height: auto;
    padding: 12px 0;
    flex-wrap: wrap;
  }

  .lv-feed-title {
    max-width: 100%;
  }

  .lv-feed-summary {
    display: none;
  }
}

.lv-filter-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
  margin-bottom: 14px;
}

.lv-filter-pill {
  height: 32px;
  padding: 0 15px;
  border-radius: 999px;
  border: 1px solid var(--lv-line);
  background: var(--lv-surface);
  color: var(--lv-ink-3);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition:
    background-color var(--lv-dur-1) var(--lv-ease),
    color var(--lv-dur-1) var(--lv-ease),
    border-color var(--lv-dur-1) var(--lv-ease),
    transform var(--lv-dur-1) var(--lv-ease);

  &:hover {
    color: var(--lv-ink);
    border-color: var(--lv-line-3);
    background: var(--lv-surface-2);
  }

  &.is-active {
    background: var(--lv-seal);
    border-color: var(--lv-seal);
    color: #ffffff;
    box-shadow: var(--lv-shadow-xs);
  }
}

.lv-entry-card:hover .lv-entry-go i {
  transform: translateX(4px);
}

.lv-entry-go i {
  display: inline-block;
  transition: transform var(--lv-dur-1) var(--lv-ease);
}



/* ---------------- 图表面板与泳道看板 ---------------- */
.gd-analytics {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1.35fr) minmax(0, 0.95fr);
  gap: 12px;
  margin-bottom: 12px;
}

.gd-analytics.is-loading {
  opacity: 0.55;
}

.gd-card .lv-panel-body {
  padding: 10px 16px 14px;
}

.gd-svg {
  display: block;
  width: 100%;
  height: 150px;
}

.gd-grid-line {
  stroke: var(--g-line, rgba(38, 30, 27, 0.1));
  stroke-width: 0.4;
  stroke-dasharray: 2 3;
}

.gd-bar-contract {
  fill: var(--g-coral, #a43c27);
  opacity: 0.92;
}

.gd-bar-other {
  fill: var(--g-ochre, #996300);
  opacity: 0.5;
}

.gd-line-area {
  fill: var(--g-coral, #a43c27);
  opacity: 0.1;
}

.gd-line-path {
  fill: none;
  stroke: var(--g-coral, #a43c27);
  stroke-width: 1.2;
  stroke-linejoin: round;
  stroke-linecap: round;
}

.gd-line-dot {
  fill: var(--g-surface, #fdfaf3);
  stroke: var(--g-coral, #a43c27);
  stroke-width: 0.9;
}

.gd-axis {
  display: flex;
  justify-content: space-between;
  margin-top: 4px;
  font-size: 10px;
  color: var(--lv-ink-4);
  letter-spacing: 0.04em;
}

.gd-axis--scatter span:nth-child(2) {
  margin-left: auto;
  margin-right: 24%;
}

.gd-legend {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
  font-size: 11px;
  color: var(--lv-ink-3);
}

.gd-legend-note {
  margin-left: auto;
  color: var(--lv-ink-4);
}

.gd-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  margin-right: 5px;
  border-radius: 50%;
  vertical-align: middle;
}

.gd-dot--contract { background: var(--g-coral, #a43c27); }
.gd-dot--other { background: var(--g-ochre, #996300); }

.lv-period {
  display: inline-flex;
  padding: 2px;
  gap: 2px;
  border-radius: 999px;
  background: var(--g-inner, rgba(255, 255, 255, 0.45));
}

.lv-period-btn {
  padding: 4px 11px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--lv-ink-3);
  font-size: 11.5px;
  cursor: pointer;
}

.lv-period-btn.is-active {
  background: var(--g-primary, #261e1b);
  color: #fdfaf3;
}

.gd-donut-body {
  display: flex;
  align-items: center;
  gap: 14px;
}

.gd-donut {
  width: 132px;
  height: 132px;
  flex: none;
}

.gd-donut-track {
  fill: none;
  stroke: var(--g-inner, rgba(38, 30, 27, 0.07));
  stroke-width: 13;
}

.gd-donut-seg {
  fill: none;
  stroke-width: 13;
  transform: rotate(-90deg);
  transform-origin: 50px 50px;
}

.gd-donut-num {
  fill: var(--lv-ink);
  font-size: 19px;
  font-weight: 600;
  text-anchor: middle;
  letter-spacing: -0.04em;
}

.gd-donut-cap {
  fill: var(--lv-ink-4);
  font-size: 7.5px;
  text-anchor: middle;
  letter-spacing: 0.18em;
}

.gd-donut-legend {
  list-style: none;
  margin: 0;
  padding: 0;
  flex: 1;
  min-width: 0;
}

.gd-donut-legend li {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 3px 0;
  font-size: 11.5px;
  color: var(--lv-ink-3);
}

.gd-donut-name {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.gd-donut-val {
  margin-left: auto;
  color: var(--lv-ink-2);
}

.gd-donut-empty {
  color: var(--lv-ink-4);
}

.gd-lane-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  padding: 14px 16px 16px;
}

.gd-lane {
  min-width: 0;
  padding: 10px 10px 8px;
  border-radius: 14px;
  background: var(--g-inner, rgba(38, 30, 27, 0.04));
}

.gd-lane-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
  font-size: 11px;
  letter-spacing: 0.08em;
  color: var(--lv-ink-3);
}

.gd-lane-head b {
  font-size: 15px;
  color: var(--lv-ink);
}

.gd-lane-card {
  padding: 8px 9px;
  margin-bottom: 6px;
  border-radius: 10px;
  background: linear-gradient(144deg, var(--g-card-light), transparent 66%), var(--g-card);
  box-shadow: inset 0 0 0 1px var(--g-rim, rgba(38, 30, 27, 0.08)), 0 1px 2px rgba(38, 30, 27, 0.05);
  cursor: pointer;
}

.gd-lane-card:hover {
  box-shadow: 0 3px 10px rgba(38, 30, 27, 0.1);
}

.gd-lane-title {
  font-size: 12px;
  color: var(--lv-ink);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.gd-lane-meta {
  margin-top: 4px;
  font-size: 10.5px;
}

.gd-lane-meta .lv-pill {
  max-width: 100%;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.gd-lane-empty {
  padding: 10px 4px;
  font-size: 11px;
  color: var(--lv-ink-4);
}

@media (max-width: 1280px) {
  .gd-analytics {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }
  .gd-card--donut {
    grid-column: 1 / -1;
  }
}

@media (max-width: 992px) {
  .gd-analytics,
  .gd-lane-grid {
    grid-template-columns: minmax(0, 1fr) !important;
  }
  .gd-donut-body {
    flex-direction: row;
  }
}

/* 超宽屏：内容铺满舞台，图表按屏幕高度长一点 */
@media (min-width: 1921px) {
  .lv-home {
    max-width: none;
  }

  .gd-svg {
    height: 210px;
  }

  .gd-card .lv-panel-body {
    padding: 12px 20px 16px;
  }

  .gd-donut {
    width: 168px;
    height: 168px;
  }
}
</style>
