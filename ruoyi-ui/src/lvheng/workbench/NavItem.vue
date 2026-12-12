<template>
  <div v-if="!item.hidden">
    <template v-if="isLeaf">
      <el-menu-item
        :index="leafPath"
        @click="handleJump(leafPath)"
      >
        <svg-icon v-if="leafIcon" :icon-class="leafIcon" />
        <span slot="title">{{ leafTitle }}</span>
      </el-menu-item>
    </template>

    <el-submenu v-else :index="resolvePath(item.path)">
      <template slot="title">
        <svg-icon v-if="item.meta && item.meta.icon" :icon-class="item.meta.icon" />
        <span>{{ (item.meta && item.meta.title) || item.name }}</span>
      </template>
      <nav-item
        v-for="child in visibleChildren"
        :key="child.path"
        :item="child"
        :base-path="resolvePath(item.path)"
      />
    </el-submenu>
  </div>
</template>

<script>
export default {
  name: 'NavItem',
  props: {
    item: { type: Object, required: true },
    basePath: { type: String, default: '' }
  },
  computed: {
    visibleChildren() {
      return (this.item.children || []).filter(c => !c.hidden)
    },
    isLeaf() {
      if (this.visibleChildren.length === 0) return true
      if (this.visibleChildren.length === 1 && !this.item.alwaysShow) {
        const only = this.visibleChildren[0]
        const grandChildren = (only.children || []).filter(c => !c.hidden)
        return grandChildren.length === 0
      }
      return false
    },
    leafNode() {
      if (this.visibleChildren.length === 1 && !this.item.alwaysShow) {
        return this.visibleChildren[0]
      }
      return this.item
    },
    leafPath() {
      if (this.visibleChildren.length === 1 && !this.item.alwaysShow) {
        const parentResolved = this.resolvePath(this.item.path)
        return this.joinPath(parentResolved, this.leafNode.path)
      }
      return this.resolvePath(this.item.path)
    },
    leafIcon() {
      return (this.leafNode.meta && this.leafNode.meta.icon) || (this.item.meta && this.item.meta.icon) || ''
    },
    leafTitle() {
      return (this.leafNode.meta && this.leafNode.meta.title) || (this.item.meta && this.item.meta.title) || this.leafNode.name
    }
  },
  methods: {
    isExternal(p) {
      return /^(https?:|mailto:|tel:)/.test(p || '')
    },
    joinPath(base, sub) {
      if (!sub) return base || '/'
      if (this.isExternal(sub) || sub.startsWith('/')) return sub
      const cleanBase = (base || '').replace(/\/+$/, '')
      return `${cleanBase}/${sub}`.replace(/\/+/g, '/')
    },
    resolvePath(routePath) {
      if (this.isExternal(routePath)) return routePath
      if (this.isExternal(this.basePath)) return this.basePath
      return this.joinPath(this.basePath, routePath)
    },
    handleJump(target) {
      if (!target) return
      if (this.isExternal(target)) {
        window.open(target, '_blank', 'noopener,noreferrer')
        return
      }
      if (this.$route.path !== target) {
        this.$router.push(target).catch(() => {})
      }
    }
  }
}
</script>
