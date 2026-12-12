<template>
  <div class="lv-rail">
    <!-- 顶部：展开导航抽屉 -->
    <el-tooltip content="展开导航（☰）" effect="dark" placement="right">
      <button type="button" class="lv-rail__btn lv-rail__btn--brand" @click="openNav('')">
        <i class="el-icon-s-fold" />
      </button>
    </el-tooltip>

    <div class="lv-rail__sep" />

    <!-- 四大一级功能：点击直接滑出 260px 抽屉并展开对应分组 -->
    <el-tooltip
      v-for="item in primaryRouters"
      :key="item.path"
      :content="titleOf(item)"
      effect="dark"
      placement="right"
    >
      <button
        type="button"
        class="lv-rail__btn"
        :class="{ 'is-active': isActive(item) }"
        @click="openNav(item.path)"
      >
        <svg-icon :icon-class="iconOf(item)" class-name="lv-rail__ico" />
      </button>
    </el-tooltip>

    <div class="lv-rail__spacer" />

    <!-- 底部：系统管理 / 监控 / 工具（同样进抽屉，不再用小气泡） -->
    <el-tooltip v-if="extraRouters.length" content="系统管理 / 监控 / 工具" effect="dark" placement="right">
      <button type="button" class="lv-rail__btn lv-rail__btn--dim" @click="openNav('__system__')">
        <i class="el-icon-setting" />
      </button>
    </el-tooltip>
  </div>
</template>

<script>
/**
 * 54px 极窄图标栏（仅图标 + 单行 tooltip）。
 *
 * 这里**不再渲染 el-menu**：多级菜单一律交给左侧 260px 抽屉（NavDrawer）做垂直手风琴，
 * 从根本上消除 el-menu--popup 悬停浮层「移出就丢焦点 / 遮挡表格」的问题。
 */
import { useWorkbenchStore } from '@/store/pinia/workbench'

const PRIMARY_PATHS = ['/case', '/review', '/knowledge', '/doc']

function norm(p) {
  return '/' + String(p || '').replace(/^\//, '')
}

export default {
  name: 'Sidebar',
  computed: {
    store() {
      return useWorkbenchStore()
    },
    visibleRouters() {
      return (this.$store.getters.sidebarRouters || []).filter(r => r && !r.hidden)
    },
    primaryRouters() {
      const list = this.visibleRouters
      const picked = list.filter(r => PRIMARY_PATHS.indexOf(norm(r.path)) >= 0)
      picked.sort((a, b) => PRIMARY_PATHS.indexOf(norm(a.path)) - PRIMARY_PATHS.indexOf(norm(b.path)))
      return picked.length ? picked : list.slice(0, 4)
    },
    extraRouters() {
      const primary = this.primaryRouters
      return this.visibleRouters.filter(r => primary.indexOf(r) < 0)
    }
  },
  methods: {
    titleOf(item) {
      return (item.meta && item.meta.title) || item.path || ''
    },
    iconOf(item) {
      return (item.meta && item.meta.icon) || 'el-icon-menu'
    },
    isActive(item) {
      const base = norm(item.path)
      const cur = this.$route.path || ''
      return cur === base || cur.indexOf(base + '/') === 0
    },
    openNav(path) {
      this.store.openNav(path === '__system__' ? '' : path)
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-rail {
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
  padding: 10px 0 8px;
  box-sizing: border-box;
  background: #1b222b;

  .lv-rail__sep {
    width: 26px;
    height: 1px;
    margin: 8px 0;
    background: rgba(255, 255, 255, 0.08);
    flex: 0 0 auto;
  }

  .lv-rail__spacer {
    flex: 1 1 auto;
  }

  .lv-rail__btn {
    width: 38px;
    height: 38px;
    margin: 4px 0;
    flex: 0 0 auto;
    display: flex;
    align-items: center;
    justify-content: center;
    border: 0;
    border-radius: 6px;
    background: transparent;
    color: rgba(238, 241, 245, 0.62);
    font-size: 18px;
    cursor: pointer;
    transition: background 0.15s ease, color 0.15s ease;

    &:hover {
      color: #fff;
      background: rgba(255, 255, 255, 0.1);
    }

    &.is-active {
      color: #fff;
      background: #a3231f;
    }

    &--brand {
      font-size: 19px;
      color: rgba(238, 241, 245, 0.85);
    }

    &--dim {
      color: rgba(238, 241, 245, 0.45);
    }

    .lv-rail__ico {
      width: 18px;
      height: 18px;
    }
  }
}
</style>
