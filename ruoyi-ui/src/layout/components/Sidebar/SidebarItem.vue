<template>
  <div v-if="!item.hidden">
    <template v-if="hasOneShowingChild(item.children,item) && (!onlyOneChild.children||onlyOneChild.noShowingChildren)&&!item.alwaysShow">
      <app-link v-if="onlyOneChild.meta" :to="resolvePath(onlyOneChild.path, onlyOneChild.query)">
        <el-menu-item :index="resolvePath(onlyOneChild.path)" :class="{'submenu-title-noDropdown':!isNest}">
          <item :icon="onlyOneChild.meta.icon||(item.meta&&item.meta.icon)" :title="onlyOneChild.meta.title" />
          <span v-if="badge" class="lv-menu-badge" :class="'is-' + badge.tone" :title="badge.hint">{{ badge.count }}</span>
        </el-menu-item>
      </app-link>
    </template>

    <el-submenu v-else ref="subMenu" :index="resolvePath(item.path)" popper-append-to-body>
      <template slot="title">
        <item v-if="item.meta" :icon="item.meta && item.meta.icon" :title="item.meta.title" />
        <span v-if="badge" class="lv-menu-badge is-dot" :class="'is-' + badge.tone" :title="badge.hint" />
      </template>
      <sidebar-item
        v-for="(child, index) in item.children"
        :key="child.path + index"
        :is-nest="true"
        :item="child"
        :base-path="resolvePath(child.path)"
        class="nest-menu"
      />
    </el-submenu>
  </div>
</template>

<script>
import path from 'path'
import { isExternal } from '@/utils/validate'
import Item from './Item'
import AppLink from './Link'
import FixiOSBug from './FixiOSBug'
import { LvAlerts, badgeOf } from '@/lvheng/alerts'

export default {
  name: 'SidebarItem',
  components: { Item, AppLink },
  mixins: [FixiOSBug],
  props: {
    // route object
    item: {
      type: Object,
      required: true
    },
    isNest: {
      type: Boolean,
      default: false
    },
    basePath: {
      type: String,
      default: ''
    }
  },
  data() {
    this.onlyOneChild = null
    return {}
  },
  computed: {
    alerts() {
      return LvAlerts
    },
    /**
     * 侧栏徽标统一入口（lvheng/alerts.js › badgeOf）
     * 支持：代理审批（被拒绝 / 等对方接受）、我的审批（待我审批数）、审批中心分组（汇总数）
     * 依赖 LvAlerts 的响应式字段，轮询刷新后自动重算。
     */
    badge() {
      // 触达响应式依赖
      const _ = LvAlerts.rejected + LvAlerts.pendingOut + LvAlerts.approvalTodo
      const meta = (this.onlyOneChild && this.onlyOneChild.meta) || (this.item && this.item.meta) || {}
      const title = String((this.item && this.item.meta && this.item.meta.title) || '')
      const childTitle = String((this.onlyOneChild && this.onlyOneChild.meta && this.onlyOneChild.meta.title) || '')
      const p = String((this.onlyOneChild && this.onlyOneChild.path) || (this.item && this.item.path) || '')
      return badgeOf(title + ' ' + childTitle, p) || (_ >= 0 ? null : null)
    }
  },
  methods: {
    hasOneShowingChild(children = [], parent) {
      if (!children) {
        children = []
      }
      const showingChildren = children.filter(item => {
        if (item.hidden) {
          return false
        }
        // Temp set(will be used if only has one showing child)
        this.onlyOneChild = item
        return true
      })

      // When there is only one child router, the child router is displayed by default
      if (showingChildren.length === 1) {
        return true
      }

      // Show parent if there are no child router to display
      if (showingChildren.length === 0) {
        this.onlyOneChild = { ... parent, path: '', noShowingChildren: true }
        return true
      }

      return false
    },
    resolvePath(routePath, routeQuery) {
      if (isExternal(routePath)) {
        return routePath
      }
      if (isExternal(this.basePath)) {
        return this.basePath
      }
      if (routeQuery) {
        let query = JSON.parse(routeQuery)
        return { path: path.resolve(this.basePath, routePath), query: query }
      }
      return path.resolve(this.basePath, routePath)
    }
  }
}
</script>
