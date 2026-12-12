<template>
  <aside class="lv-nav-drawer" aria-label="主导航">
    <router-link to="/index" class="lv-nav-drawer__brand">
      <span class="lv-nav-drawer__seal">律</span>
      <div class="lv-nav-drawer__brand-text">
        <div class="lv-nav-drawer__title">LawinJ</div>
        <div class="lv-nav-drawer__subtitle">合同与法务工作台</div>
      </div>
    </router-link>

    <div class="lv-nav-drawer__body">
      <el-menu
        :default-active="activeMenu"
        :default-openeds="defaultOpeneds"
        mode="vertical"
        :collapse="false"
        :unique-opened="false"
        class="lv-nav-menu"
      >
        <nav-item
          v-for="route in visibleRouters"
          :key="route.path"
          :item="route"
          :base-path="route.path"
        />
      </el-menu>
    </div>
  </aside>
</template>

<script>
import { mapGetters } from 'vuex'
import NavItem from './NavItem.vue'

export default {
  name: 'LvNavDrawer',
  components: { NavItem },
  computed: {
    ...mapGetters(['sidebarRouters']),
    activeMenu() {
      const { meta, path } = this.$route
      if (meta && meta.activeMenu) return meta.activeMenu
      return path
    },
    visibleRouters() {
      return (this.sidebarRouters || []).filter(r => !r.hidden)
    },
    defaultOpeneds() {
      const matched = this.$route.matched || []
      const opens = matched.map(m => m.path).filter(Boolean)
      if (!opens.length && this.visibleRouters.length) {
        opens.push(this.visibleRouters[0].path)
      }
      return opens
    }
  }
}
</script>
