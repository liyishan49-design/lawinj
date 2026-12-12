<template>
  <div class="sidebar-logo-container" :class="{'collapse':collapse}">
    <transition name="sidebarLogoFade">
      <router-link v-if="collapse" key="collapse" class="sidebar-logo-link" to="/" aria-label="LawinJ">
        <span class="lv-logo-seal" aria-hidden="true">律</span>
      </router-link>
      <router-link v-else key="expand" class="sidebar-logo-link" to="/" aria-label="LawinJ">
        <span class="lv-logo-seal" aria-hidden="true">律</span>
        <span class="lv-logo-text">
          <span class="lv-logo-name">LawinJ</span>
          <span class="lv-logo-sub">工作台</span>
        </span>
      </router-link>
    </transition>
  </div>
</template>

<script>
import variables from '@/assets/styles/variables.scss'

export default {
  name: 'SidebarLogo',
  props: {
    collapse: {
      type: Boolean,
      required: true
    }
  },
  computed: {
    variables() {
      return variables
    },
    sideTheme() {
      return this.$store.state.settings.sideTheme
    },
    navType() {
      return this.$store.state.settings.navType
    }
  },
  data() {
    return {
      // 品牌名写在模板里。不读 process.env.VUE_APP_TITLE，避免改 .env 需重启 dev server。
      title: 'LawinJ'
    }
  }
}
</script>

<style lang="scss" scoped>
.sidebarLogoFade-enter-active {
  transition: opacity 1.5s;
}

.sidebarLogoFade-enter,
.sidebarLogoFade-leave-to {
  opacity: 0;
}

.sidebar-logo-container {
  position: relative;
  height: 50px;
  line-height: 50px;
  /* 侧栏根上 font-size:0，这里必须给回字号，否则印章和字号会挤成一行 */
  font-size: 14px;
  text-align: center;
  overflow: hidden;
  border-bottom: 1px solid rgba(255, 255, 255, .06);

  /* #app .sidebar-container a 是 inline-block，特异性更高，必须压过它，否则方章独占一行、字号被裁掉 */
  & .sidebar-logo-link {
    height: 100%;
    width: 100%;
    display: flex !important;
    align-items: center;
    justify-content: flex-start;
    gap: 12px;
    padding: 0 14px;
    box-sizing: border-box;
    text-decoration: none;
  }

  /* 方章是图标，字收在章内，不跟右边的「律衡」连读 */
  & .lv-logo-seal {
    flex: none;
    width: 28px;
    height: 28px;
    display: grid;
    place-items: center;
    overflow: hidden;
    border-radius: 4px;
    background: var(--lv-seal);
    color: var(--lv-on-dark);
    font-family: var(--lv-serif);
    font-size: 13px;
    font-weight: 600;
    line-height: 1;
    box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .18);
  }

  & .lv-logo-text {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    justify-content: center;
    line-height: 1;
    min-width: 0;
  }

  & .lv-logo-name {
    font-family: var(--lv-serif);
    font-size: 16px;
    font-weight: 600;
    letter-spacing: .02em;
    line-height: 1.1;
    white-space: nowrap;
  }

  & .lv-logo-sub {
    margin-top: 3px;
    font-size: 8.5px;
    font-family: "Inter", "Segoe UI", Arial, sans-serif;
    letter-spacing: .26em;
    color: rgba(238, 241, 245, .42);
    line-height: 1;
  }

  &.collapse {
    .sidebar-logo-link {
      justify-content: center;
      padding: 0;
      gap: 0;
    }

    .lv-logo-text {
      display: none;
    }

    .lv-logo-seal {
      width: 26px;
      height: 26px;
      font-size: 12px;
    }
  }
}
</style>
