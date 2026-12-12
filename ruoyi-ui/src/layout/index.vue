<template>
  <div :class="[classObj, kbOpen ? 'lv-kb-open' : '']" class="app-wrapper" :style="{'--current-color': theme, '--current-color-light': theme + '1a', '--current-color-dark-bg': theme + '33'}">
    <div v-if="device==='mobile'&&sidebar.opened" class="drawer-bg" @click="handleClickOutside"/>
    <!-- 左侧 250px 常驻导航（原生圆角卡片，一体化固定布局） -->
    <lv-nav-drawer />
    <div :class="{hasTagsView:needTagsView,sidebarHide:sidebar.hide}" class="main-container">
      <div :class="{'fixed-header':fixedHeader}">
        <navbar @setLayout="setLayout"/>
        <tags-view v-if="needTagsView"/>
      </div>
      <lv-license-bar />
      <app-main/>
      <settings ref="settingRef"/>
      <lv-command />
      <div class="lv-kb-mask" :class="{ 'is-open': kbOpen }" @click="closeKb" />
    <lv-kb-edge-tab />
    <lv-kb-drawer />
      <lv-kb-selection-pill />
    </div>
  </div>
</template>

<script>
import { AppMain, Navbar, Settings, TagsView } from './components'
import LvCommand from '@/components/LvCommand'
import LvNavDrawer from '@/lvheng/workbench/NavDrawer'
import LvKbDrawer from '@/lvheng/workbench/KbDrawer'
import LvKbEdgeTab from '@/lvheng/workbench/KbEdgeTab'
import LvKbSelectionPill from '@/lvheng/workbench/KbSelectionPill'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { bindEngineModalClose } from '@/lvheng/case-study'
import ResizeMixin from './mixin/ResizeHandler'
import { mapState } from 'vuex'
import variables from '@/assets/styles/variables.scss'

export default {
  name: 'Layout',
  components: {
    AppMain,
    Navbar,
    Settings,
    TagsView,
    LvCommand,
    LvNavDrawer,
    LvKbDrawer,
    LvKbEdgeTab,
    LvKbSelectionPill
  },
  mixins: [ResizeMixin],
  computed: {
    ...mapState({
      theme: state => state.settings.theme,
      sideTheme: state => state.settings.sideTheme,
      sidebar: state => state.app.sidebar,
      device: state => state.app.device,
      needTagsView: state => state.settings.tagsView,
      fixedHeader: state => state.settings.fixedHeader
    }),
    classObj() {
      return {
        hideSidebar: !this.sidebar.opened,
        openSidebar: this.sidebar.opened,
        withoutAnimation: this.sidebar.withoutAnimation,
        mobile: this.device === 'mobile'
      }
    },
    variables() {
      return variables
    },
    kbOpen() {
      return useWorkbenchStore().kbDrawerOpen
    }
  },
  mounted() {
    // 旧规则引擎的 #modal（本所审查规则 / 条文原文 / 证据目录）在 core.js 里没有绑定关闭事件，
    // 只有类案检索页调过；在这里全局补一次（内部幂等，重复调用不会重复绑定）。
    try {
      bindEngineModalClose()
    } catch (e) {
      /* 引擎脚本未加载时忽略 */
    }
    // 统一壳子：左侧固定窄导航（图标轨 + 悬停弹出子菜单），不再默认展开宽侧栏
    if (this.device !== 'mobile' && this.sidebar.opened) {
      this.$store.dispatch('app/closeSideBar', { withoutAnimation: true })
    }
  },
  methods: {
    closeKb() {
      useWorkbenchStore().closeKb()
    },
    handleClickOutside() {
      this.$store.dispatch('app/closeSideBar', { withoutAnimation: false })
    },
    setLayout() {
      this.$refs.settingRef.openSetting()
    }
  }
}
</script>

<style lang="scss" scoped>
  @import "~@/assets/styles/mixin.scss";
  @import "~@/assets/styles/variables.scss";

  .app-wrapper {
    @include clearfix;
    position: relative;
    height: 100%;
    width: 100%;

    &.mobile.openSidebar {
      position: fixed;
      top: 0;
    }
  }

  .main-container:has(.fixed-header) {
    height: 100vh;
    overflow: hidden;
  }

  .drawer-bg {
    background: #000;
    opacity: 0.3;
    width: 100%;
    top: 0;
    height: 100%;
    position: absolute;
    z-index: 999;
  }

  .fixed-header {
    position: fixed;
    top: 0;
    right: 0;
    z-index: 9;
    width: calc(100% - #{$base-sidebar-width});
    transition: width 0.28s;
  }

  .hideSidebar .fixed-header {
    width: calc(100% - 54px);
  }

  .sidebarHide .fixed-header {
    width: 100%;
  }

  .mobile .fixed-header {
    width: 100%;
  }
</style>
