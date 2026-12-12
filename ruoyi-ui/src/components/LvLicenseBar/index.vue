<template>
  <div v-if="visible" class="lv-license-bar" :class="'is-' + tone" role="status" aria-live="polite">
    <span class="lv-license-bar-dot" />
    <span class="lv-license-bar-text" :title="text">{{ text }}</span>
    <el-button type="text" size="mini" class="lv-license-bar-link" @click="goLicense">查看授权</el-button>
    <button type="button" class="lv-license-bar-close" title="本次会话不再提示" aria-label="关闭提醒" @click="dismiss">
      ×
    </button>
  </div>
</template>

<script>
import { getLicense } from '@/api/lvheng/license'
import { getToken } from '@/utils/auth'

const DISMISS_KEY = 'lv_license_bar_dismissed'
const DISMISS_MODE_KEY = 'lv_license_bar_dismissed_mode'
const POLL_MS = 30 * 60 * 1000
const LICENSE_PATH = '/system/license'

/**
 * 律衡 · 授权提醒横幅
 * 三种情况才出现：试用剩余 ≤7 天 / 已到期 / 授权剩余 ≤30 天。
 * 关闭后仅本次会话、且仅当前 mode 内不再提示；mode 一变重新出现。
 * 授权接口失败一律静默，绝不因为授权服务影响页面使用。
 */
export default {
  name: 'LvLicenseBar',
  data () {
    return {
      status: null,
      dismissedMode: '',
      timer: null
    }
  },
  computed: {
    mode () {
      return (this.status && this.status.mode) || ''
    },
    tone () {
      if (this.mode === 'trial') return 'mid'
      if (this.mode === 'expired') return 'high'
      return 'info'
    },
    remainDays () {
      if (!this.status) return null
      const raw = this.mode === 'trial' ? this.status.trialDaysLeft : this.status.daysLeft
      const n = Number(raw)
      return isNaN(n) ? null : n
    },
    text () {
      if (this.mode === 'trial') return '试用还剩 ' + this.remainDays + ' 天，到期后系统进入只读模式'
      if (this.mode === 'expired') return '授权已到期，系统处于只读模式（数据仍可查看和导出）'
      if (this.mode === 'licensed') return '授权还剩 ' + this.remainDays + ' 天到期'
      return ''
    },
    visible () {
      if (!this.status) return false
      const mode = this.mode
      if (mode !== 'trial' && mode !== 'expired' && mode !== 'licensed') return false
      let show = false
      if (mode === 'expired') {
        show = true
      } else if (mode === 'trial') {
        show = this.remainDays !== null && this.remainDays <= 7
      } else {
        show = this.remainDays !== null && this.remainDays <= 30
      }
      if (!show) return false
      // 只在同一个 mode 内抑制；换 mode（试用→已授权→已到期）要重新出现
      if (this.dismissedMode && this.dismissedMode === mode) return false
      return true
    }
  },
  mounted () {
    this.readDismissed()
    if (this.loggedIn()) {
      this.fetch()
      this.timer = setInterval(this.fetch, POLL_MS)
    }
    window.addEventListener('lv-license-changed', this.fetch)
  },
  beforeDestroy () {
    if (this.timer) {
      clearInterval(this.timer)
      this.timer = null
    }
    window.removeEventListener('lv-license-changed', this.fetch)
  },
  methods: {
    loggedIn () {
      try {
        return !!getToken() || !!this.$store.getters.token
      } catch (e) {
        return false
      }
    },
    readDismissed () {
      try {
        if (window.sessionStorage.getItem(DISMISS_KEY) === '1') {
          this.dismissedMode = window.sessionStorage.getItem(DISMISS_MODE_KEY) || ''
        }
      } catch (e) {
        // 隐私模式 / 禁用 storage：降级为仅本次内存生效
        this.dismissedMode = ''
      }
    },
    async fetch () {
      if (!this.loggedIn()) return
      try {
        const res = await getLicense()
        const data = res && res.data
        if (data && data.mode) this.status = data
      } catch (e) {
        // 授权接口不可用时静默：不显示横幅，不弹错，不影响页面
        this.status = null
      }
    },
    dismiss () {
      this.dismissedMode = this.mode
      try {
        window.sessionStorage.setItem(DISMISS_KEY, '1')
        window.sessionStorage.setItem(DISMISS_MODE_KEY, this.mode)
      } catch (e) {
        // storage 不可用时只在本组件实例内抑制
      }
    },
    goLicense () {
      const result = this.$router.push(LICENSE_PATH)
      if (result && typeof result.catch === 'function') result.catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-license-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  box-sizing: border-box;
  flex: none;
  height: 36px;
  padding: 0 14px;
  border-left: 3px solid var(--lv-line-3);
  border-bottom: 1px solid var(--lv-line-2);
  background: var(--lv-surface-2);
  color: var(--lv-ink-2);
  font-size: 12.5px;
  line-height: 1;
  overflow: hidden;
}

.lv-license-bar.is-mid {
  border-left-color: var(--lv-mid);
  background: var(--lv-mid-bg);
}

.lv-license-bar.is-high {
  border-left-color: var(--lv-high);
  background: var(--lv-high-bg);
}

.lv-license-bar.is-info {
  border-left-color: var(--lv-blue);
  background: var(--lv-blue-soft);
}

.lv-license-bar-dot {
  flex: none;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--lv-ink-4);
}

.lv-license-bar.is-mid .lv-license-bar-dot {
  background: var(--lv-mid);
}

.lv-license-bar.is-high .lv-license-bar-dot {
  background: var(--lv-high);
}

.lv-license-bar.is-info .lv-license-bar-dot {
  background: var(--lv-blue);
}

.lv-license-bar-text {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--lv-ink-2);
}

.lv-license-bar-link.el-button--text {
  flex: none;
  height: auto;
  padding: 0 2px;
  font-size: 12.5px;
  color: var(--lv-seal);
}

.lv-license-bar-link.el-button--text:hover {
  color: var(--lv-seal-dark);
  text-decoration: underline;
}

.lv-license-bar-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 20px;
  height: 20px;
  padding: 0;
  border: none;
  border-radius: var(--lv-r-xs);
  background: transparent;
  color: var(--lv-ink-4);
  font-size: 15px;
  line-height: 1;
  cursor: pointer;
  transition: background var(--lv-dur-1) var(--lv-ease), color var(--lv-dur-1) var(--lv-ease);
}

.lv-license-bar-close:hover {
  background: var(--lv-surface-3);
  color: var(--lv-ink-2);
}

.lv-license-bar-close:focus-visible {
  outline: 2px solid var(--lv-ring);
  outline-offset: 1px;
}
</style>

<style lang="scss">
/* 横幅走普通流（钉在内容区顶部、跟随布局），插入后 .fixed-header 与 .app-main
   不再相邻，会绕过 AppMain.vue 里的 `.fixed-header + .app-main` 定位/滚动规则。
   下面几条只在该横幅存在时生效，等价补回那套规则，其余情况完全不受影响。 */
.fixed-header + .lv-license-bar + .app-main {
  margin-top: 50px;
  height: calc(100vh - 86px); /* 50 导航 + 36 横幅 */
  min-height: 0;
  overflow-y: auto;
}

.hasTagsView .fixed-header + .lv-license-bar + .app-main {
  margin-top: 84px;
  height: calc(100vh - 120px); /* 84 导航 + 页签 + 36 横幅 */
}

@media screen and (max-width: 991px) {
  .fixed-header + .lv-license-bar + .app-main,
  .hasTagsView .fixed-header + .lv-license-bar + .app-main {
    padding-bottom: max(60px, calc(constant(safe-area-inset-bottom) + 40px));
    padding-bottom: max(60px, calc(env(safe-area-inset-bottom) + 40px));
  }
}
</style>
