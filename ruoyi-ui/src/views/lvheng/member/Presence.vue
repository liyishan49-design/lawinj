<template>
  <div class="lv-page lv-presence-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          成员状态
          <em>TEAM PRESENCE</em>
        </h2>
        <p class="lv-page-sub">
          谁在所、谁开庭、谁外勤，一眼看到；状态跟账号走，离开自动转「不在线」，每 60 秒自动刷新。
        </p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-stat-chip">在岗 <b>{{ onlineCount }}</b> 人</span>
        <span class="lv-stat-chip">共 <b>{{ summary.total }}</b> 人</span>
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="refresh(false)">刷新</el-button>
      </div>
    </div>

    <!-- 四张主指标：在所 / 开庭 / 外勤 / 不在 -->
    <div class="lv-stat-row">
      <button
        v-for="item in summaryCards.filter(card => ['office', 'court', 'field', 'offline'].indexOf(card.state) > -1)"
        :key="item.state"
        type="button"
        class="lv-stat is-clickable"
        :class="{ 'is-active': filterState === item.state }"
        role="button"
        tabindex="0"
        @click="toggleFilter(item.state)"
        @keyup.enter="toggleFilter(item.state)"
      >
        <span class="lv-stat-label">{{ item.label }}</span>
        <span class="lv-stat-value">{{ item.count }}</span>
        <span class="lv-stat-foot">占 {{ pct(item.count) }} · 点卡片筛选</span>
      </button>
    </div>

    <!-- 我的状态 -->
    <section class="lv-panel lv-me-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>我的状态</h3>
          <span class="count">{{ my.label || labelOf(my.state) }}</span>
        </div>
        <div class="lv-panel-tools">
          <span class="lv-toolbar-meta">状态跟页面走，关掉页面后自动转「不在线」</span>
        </div>
      </div>
      <div class="lv-panel-body lv-me-body">
        <div class="lv-me-left">
          <span class="lv-pill lv-me-badge" :class="statePill(my.state)">
            {{ my.label || labelOf(my.state) }}
          </span>
        </div>

        <div class="lv-meta lv-me-meta">
          <span><em>来源</em>{{ sourceText(my.source) }}</span>
          <span><em>最后心跳</em>{{ relativeTime(my.lastPing) }}</span>
          <span v-if="my.until"><em>有效期至</em>{{ my.until }}</span>
          <span><em>备注</em>{{ my.note || '—' }}</span>
        </div>

        <div class="lv-me-actions">
          <el-input
            v-model="draftNote"
            size="small"
            maxlength="40"
            show-word-limit
            clearable
            placeholder="一句话说明（≤40 字，可空）"
            class="lv-note-input"
          />
          <el-dropdown trigger="click" @command="handleSetState">
            <el-button size="small" type="primary" :loading="saving">
              设为状态
              <i class="el-icon-arrow-down el-icon--right" />
            </el-button>
            <el-dropdown-menu slot="dropdown">
              <el-dropdown-item v-for="opt in stateOptions" :key="opt.value" :command="opt.value">
                <span class="lv-pill" :class="statePill(opt.value)">{{ opt.label }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </el-dropdown>
          <el-button size="small" :loading="saving" @click="handleClearMine">清除人工状态</el-button>
        </div>
      </div>
    </section>

    <!-- 成员列表 -->
    <section class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>成员列表</h3>
          <span class="count">{{ filteredRows.length }} 人</span>
          <el-tag v-if="filterState" size="small" type="info" closable @close="filterState = ''">
            {{ labelOf(filterState) }}
          </el-tag>
        </div>
        <div class="lv-panel-tools">
          <el-button v-if="isAdmin" size="small" icon="el-icon-setting" @click="openLabels">叫法设置</el-button>
          <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="refresh(false)">刷新</el-button>
        </div>
      </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading && !rows.length" type="table" :rows="8" :cols="6" />
        <el-table v-else :data="filteredRows" class="lv-presence-table">
          <el-table-column label="成员" min-width="160">
            <template slot-scope="{ row }">
              <span class="lv-member-name">{{ row.userName || ('用户 #' + row.userId) }}</span>
              <span class="lv-cell-sub">{{ row.deptName || '未分配部门' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="112">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="statePill(row.state)">{{ row.stateLabel || labelOf(row.state) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="110">
            <template slot-scope="{ row }">
              <span :class="{ 'lv-muted': !row.source }">{{ sourceText(row.source) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="180" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <span :class="{ 'lv-muted': !row.noteView }">{{ row.noteView || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="最后心跳" width="130">
            <template slot-scope="{ row }">
              <span class="lv-cell-sub" :class="{ 'lv-muted': !row.lastPing }">{{ relativeTime(row.lastPing) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="96" align="right">
            <template slot-scope="{ row }">
              <el-button
                v-if="row.self || isAdmin"
                type="text"
                size="small"
                :disabled="!row.self"
                :title="row.self ? '清除人工状态' : '后端只开放清除本人状态的接口'"
                @click="handleClearRow(row)"
              >
                清除
              </el-button>
              <span v-else class="lv-muted">—</span>
            </template>
          </el-table-column>

          <div slot="empty" class="lv-table-empty">
            <div class="lv-empty">
              <span class="lv-empty-mark">员</span>
              <div class="lv-empty-title">还没有成员状态</div>
              <div class="lv-empty-desc">成员登录后会自动上报「在所 / 不在线」，也可手动设置开庭、外勤等状态。</div>
              <div class="lv-empty-actions">
                <el-button size="small" icon="el-icon-refresh" @click="refresh(false)">刷新</el-button>
              </div>
            </div>
          </div>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">共 {{ filteredRows.length }} 人 · 每 60 秒自动刷新，来源区分手动 / 自动 / 审批联动</span>
        <span class="lv-foot-hint">在岗 {{ onlineCount }} 人</span>
      </div>
    </section>

    <!-- 叫法设置（仅管理员） -->
    <el-dialog title="状态叫法设置" :visible.sync="labelsVisible" width="420px" append-to-body custom-class="lv-labels-dialog">
      <el-form label-width="86px" size="small" class="lv-labels-form">
        <el-form-item v-for="key in labelKeys" :key="key" :label="defaultLabel[key]">
          <el-input v-model="labelForm[key]" maxlength="8" show-word-limit />
        </el-form-item>
      </el-form>
      <p class="lv-dialog-tip">只改显示叫法，不改状态值；同事看到的就是这里的名字。</p>
      <span slot="footer">
        <el-button size="small" @click="labelsVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="labelSaving" @click="saveLabels">保存</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import {
  pingPresence,
  getMyPresence,
  setMyPresence,
  clearMyPresence,
  getPresenceBoard,
  getPresenceSummary,
  getPresenceLabels,
  setPresenceLabels
} from '@/api/lvheng/presence'
import LvSkeleton from '@/components/LvSkeleton'

/** 七态统一到全局 pill 语义色：绿=在所，seal=开庭，橙=外勤，蓝=出差，low=远程，红=请假，灰=离线/暂离 */
const STATE_PILL = {
  office: 'lv-pill--pass',
  court: 'lv-pill--seal',
  field: 'lv-pill--mid',
  trip: 'lv-pill--info',
  remote: 'lv-pill--low',
  leave: 'lv-pill--away',
  offline: 'lv-pill--muted',
  away: 'lv-pill--muted'
}

/** 默认叫法，接口未返回时兜底 */
const DEFAULT_LABELS = {
  office: '在所',
  court: '开庭',
  field: '外勤',
  trip: '出差',
  remote: '远程',
  leave: '请假',
  offline: '不在线',
  away: '暂离'
}

/** 可人工设置的状态（不含 offline / away） */
const MANUAL_STATES = ['office', 'court', 'field', 'trip', 'remote', 'leave']

/** 管理员可改叫法的 7 个状态（含 offline） */
const LABEL_KEYS = ['office', 'court', 'field', 'trip', 'remote', 'leave', 'offline']

export default {
  name: 'LvPresence',
  components: { LvSkeleton },
  data() {
    return {
      loading: false,
      saving: false,
      labelSaving: false,
      labelsVisible: false,
      errNotified: false,
      noteInit: false,
      timer: null,
      pinging: false,
      my: {
        state: 'offline',
        label: '',
        source: 'auto',
        note: '',
        until: null,
        isPublic: 1,
        lastPing: null
      },
      labels: Object.assign({}, DEFAULT_LABELS),
      labelForm: Object.assign({}, DEFAULT_LABELS),
      rows: [],
      summary: { total: 0, items: [] },
      filterState: '',
      draftNote: '',
      labelKeys: LABEL_KEYS,
      defaultLabel: DEFAULT_LABELS
    }
  },
  computed: {
    /** 超管 admin 或律所管理员 firmAdmin（后端对「改叫法」只认超管，见文档） */
    isAdmin() {
      const roles = this.$store.getters.roles || []
      return roles.indexOf('admin') > -1 || roles.indexOf('firmAdmin') > -1
    },
    stateOptions() {
      return MANUAL_STATES.map(value => ({
        value,
        label: this.labelOf(value)
      }))
    },
    /** 在岗人数：非「不在线 / 暂离」 */
    onlineCount() {
      return this.rows.filter(row => row.state !== 'offline' && row.state !== 'away').length
    },
    filteredRows() {
      if (!this.filterState) {
        return this.rows
      }
      return this.rows.filter(row => row.state === this.filterState)
    },
    /** 概览卡固定 8 张（全部 + 7 态），8 = 4x2 / 2x4 整除，避免 7 卡排成 6+1 */
    summaryCards() {
      const counts = {}
      ;(this.summary.items || []).forEach(it => { counts[it.state] = it.count })
      const cards = [{ state: '', label: '全部', count: this.summary.total }]
      LABEL_KEYS.forEach(key => {
        cards.push({ state: key, label: this.labelOf(key), count: counts[key] || 0 })
      })
      return cards
    }
  },
  created() {
    // 首次进入先 ping（否则本人会被显示成「不在线」），再拉数据并开定时器
    this.bootstrap()
  },
  beforeDestroy() {
    this.stopTimer()
  },
  methods: {
    async bootstrap() {
      await this.heartbeat()
      this.startTimer()
    },
    startTimer() {
      this.stopTimer()
      this.timer = setInterval(() => {
        this.heartbeat(true)
      }, 60000)
    },
    stopTimer() {
      if (this.timer) {
        clearInterval(this.timer)
        this.timer = null
      }
    },
    /** 心跳 + 刷新；quiet 用于 60 秒轮询，失败不重复弹提示 */
    async heartbeat(quiet) {
      if (this.pinging) {
        return
      }
      this.pinging = true
      try {
        await pingPresence()
        await this.refresh(quiet)
      } catch (e) {
        if (!quiet) {
          this.$message.error((e && e.message) || '心跳失败')
        }
      } finally {
        this.pinging = false
      }
    },
    /** 拉我的状态 / 看板 / 聚合 */
    async refresh(quiet) {
      if (!quiet) {
        this.loading = true
      }
      try {
        const [meRes, boardRes, sumRes] = await Promise.all([
          getMyPresence(),
          getPresenceBoard(),
          getPresenceSummary()
        ])

        const me = (meRes && meRes.data) || {}
        this.my = Object.assign({}, this.my, me)
        if (me.labels) {
          this.labels = Object.assign({}, DEFAULT_LABELS, me.labels)
        }
        if (!this.noteInit) {
          this.draftNote = me.note || ''
          this.noteInit = true
        }

        this.rows = Array.isArray(boardRes && boardRes.data) ? boardRes.data : []
        const sum = (sumRes && sumRes.data) || {}
        this.summary = {
          total: sum.total || 0,
          items: Array.isArray(sum.items) ? sum.items : []
        }
        this.errNotified = false
      } catch (e) {
        if (!this.errNotified) {
          this.errNotified = true
          this.$message.error((e && e.message) || '加载失败')
        }
      } finally {
        this.loading = false
      }
    },
    /** 点概览卡片筛选；再点一次取消筛选 */
    toggleFilter(state) {
      this.filterState = this.filterState === state ? '' : state
    },
    /** 设置人工状态 */
    async handleSetState(state) {
      if (this.saving) {
        return
      }
      this.saving = true
      try {
        await setMyPresence({
          state: state,
          note: (this.draftNote || '').trim(),
          until: null,
          isPublic: this.my.isPublic === 0 ? 0 : 1
        })
        this.$message.success('状态已更新为「' + this.labelOf(state) + '」')
        await this.refresh(true)
      } catch (e) {
        this.$message.error((e && e.message) || '设置状态失败')
      } finally {
        this.saving = false
      }
    },
    /** 清除我的人工状态 */
    async handleClearMine() {
      if (this.saving) {
        return
      }
      this.saving = true
      try {
        await clearMyPresence()
        this.$message.success('已恢复自动状态')
        await this.refresh(true)
      } catch (e) {
        this.$message.error((e && e.message) || '清除失败')
      } finally {
        this.saving = false
      }
    },
    /** 行内「清除」：本人可清；管理员的他人行按钮置灰（后端无该接口） */
    async handleClearRow(row) {
      if (!row || !row.self) {
        this.$message.warning('后端只提供清除本人状态的接口，请让对方在「我的状态」里清除')
        return
      }
      try {
        await this.$confirm('清除后状态将按心跳 / 日程自动推断，确定吗？', '清除人工状态', {
          type: 'warning',
          confirmButtonText: '清除',
          cancelButtonText: '取消'
        })
      } catch (e) {
        return
      }
      if (this.saving) {
        return
      }
      this.saving = true
      try {
        await clearMyPresence()
        this.$message.success('已恢复自动状态')
        await this.refresh(true)
      } catch (e) {
        this.$message.error((e && e.message) || '清除失败')
      } finally {
        this.saving = false
      }
    },
    /** 打开叫法设置弹窗，先取一次最新叫法 */
    async openLabels() {
      try {
        const res = await getPresenceLabels()
        const labels = Object.assign({}, DEFAULT_LABELS, (res && res.data) || {})
        this.labels = Object.assign({}, this.labels, labels)
        this.labelForm = Object.assign({}, labels)
        this.labelsVisible = true
      } catch (e) {
        this.$message.error((e && e.message) || '加载失败')
      }
    },
    /** 保存叫法 */
    async saveLabels() {
      const payload = {}
      for (let i = 0; i < LABEL_KEYS.length; i++) {
        const key = LABEL_KEYS[i]
        const value = (this.labelForm[key] || '').trim()
        if (!value) {
          this.$message.warning('「' + DEFAULT_LABELS[key] + '」的叫法不能为空')
          return
        }
        payload[key] = value
      }
      if (this.labelSaving) {
        return
      }
      this.labelSaving = true
      try {
        const res = await setPresenceLabels(payload)
        this.labels = Object.assign({}, DEFAULT_LABELS, (res && res.data) || payload)
        this.labelForm = Object.assign({}, this.labels)
        this.labelsVisible = false
        this.$message.success('叫法已保存')
        await this.refresh(true)
      } catch (e) {
        this.$message.error((e && e.message) || '保存失败')
      } finally {
        this.labelSaving = false
      }
    },
    labelOf(state) {
      return this.labels[state] || DEFAULT_LABELS[state] || state || '未知'
    },
    /** 状态 → 全局 .lv-pill 变体（七态统一色） */
    statePill(state) {
      return STATE_PILL[state] || 'lv-pill--muted'
    },
    /** 概览卡占比文案 */
    pct(count) {
      const total = this.summary.total
      if (!total) return '—'
      return Math.round((Number(count) || 0) / total * 100) + '%'
    },
    sourceText(source) {
      if (source === 'manual') {
        return '手动'
      }
      if (source === 'approval') {
        return '审批联动'
      }
      if (source === 'hidden') {
        return '隐藏'
      }
      if (source === 'auto') {
        return '自动'
      }
      return '自动'
    },
    /** 心跳时间→刚刚 / N 分钟前 / N 小时前 */
    relativeTime(value) {
      if (!value) {
        return '—'
      }
      const time = this.parseTime(value)
      if (!time) {
        return '—'
      }
      const diff = Math.floor((Date.now() - time.getTime()) / 60000)
      if (diff < 1) {
        return '刚刚'
      }
      if (diff < 60) {
        return diff + ' 分钟前'
      }
      const hours = Math.floor(diff / 60)
      if (hours < 24) {
        return hours + ' 小时前'
      }
      const days = Math.floor(hours / 24)
      if (days < 30) {
        return days + ' 天前'
      }
      return String(value).slice(0, 10)
    },
    parseTime(value) {
      if (value instanceof Date) {
        return value
      }
      const text = String(value).replace(/-/g, '/').replace('T', ' ').replace(/\.\d+$/, '')
      const date = new Date(text)
      return isNaN(date.getTime()) ? null : date
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-presence-page {
  /* theme.scss 里 .lv-toolbar-meta 只定义在 .lv-toolbar 后代，panel 头/脚里补一份 */
  .lv-toolbar-meta {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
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

  /* ---------------- 我的状态 ---------------- */
  .lv-me-panel {
    margin-bottom: 16px;
  }

  .lv-me-body {
    display: flex;
    align-items: center;
    gap: 14px 24px;
    flex-wrap: wrap;
    padding: 16px 20px;
  }

  .lv-me-left {
    display: flex;
    align-items: center;
    gap: 10px;
    flex: 0 0 auto;
  }

  .lv-me-badge {
    height: 26px;
    padding: 0 12px;
    font-size: var(--lv-fs-lead);
    font-weight: 600;
    letter-spacing: 0.02em;
  }

  .lv-me-meta {
    flex: 1 1 320px;
    min-width: 0;
  }

  .lv-me-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    margin-left: auto;
  }

  .lv-note-input {
    width: 240px;
  }

  /* ---------------- 统计卡（按钮形态） ---------------- */
  .lv-stat-row .lv-stat {
    width: 100%;
    font-family: inherit;
    text-align: left;
    appearance: none;

    &:focus-visible {
      outline: 2px solid var(--lv-ring);
      outline-offset: 1px;
    }
  }

  /* ---------------- 成员表 ---------------- */
  .lv-presence-table {
    width: 100%;
  }

  .lv-member-name {
    display: block;
    font-size: var(--lv-fs-body);
    font-weight: 550;
    color: var(--lv-ink);
  }

  .lv-table-empty {
    padding: 8px 0;
  }

  /* ---------------- 叫法设置 ---------------- */
  .lv-labels-form {
    ::v-deep .el-form-item {
      margin-bottom: 14px;
    }
  }

  .lv-dialog-tip {
    margin: 2px 0 0;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  @media (max-width: 1100px) {
    .lv-me-actions {
      width: 100%;
      margin-left: 0;
    }

    .lv-note-input {
      flex: 1 1 auto;
      width: auto;
    }
  }
}
</style>

<style lang="scss">
/* 叫法设置弹窗挂到 body 上，标题与内边距节奏由 theme.scss 统一 */
.lv-labels-dialog.el-dialog {
  border-radius: var(--lv-r-lg);
}
</style>
