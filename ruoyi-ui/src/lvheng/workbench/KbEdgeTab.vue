<template>
  <transition name="lv-edge-fade">
    <button
      v-if="!store.kbDrawerOpen"
      class="lv-edge-tab"
      type="button"
      title="最高法实务答复库 (Ctrl+J)"
      @click="open"
    >
      <i class="el-icon-search" />
      <span class="lv-edge-tab__text">实务答复</span>
    </button>
  </transition>
</template>

<script>
/**
 * 屏幕右侧中部边缘的竖排悬浮标签。
 * 长文书向下滚动时，顶栏按钮已滚出视野，这里可以随时点开最高法实务答复库抽屉。
 * 抽屉展开时自动隐藏（不再遮挡阅读），关闭后重新出现。
 */
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { openKbWithContext } from './kb-open'

export default {
  name: 'LvKbEdgeTab',
  computed: {
    store() {
      return useWorkbenchStore()
    }
  },
  methods: {
    open() {
      openKbWithContext('右侧悬浮标签')
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-edge-tab {
  position: fixed;
  top: 50%;
  right: 0;
  transform: translateY(-50%);
  z-index: 1999;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  width: 30px;
  padding: 12px 0 14px;
  border: 1px solid var(--lv-line-2, #e6ebf1);
  border-right: none;
  border-radius: 6px 0 0 6px;
  background: var(--lv-surface, #fff);
  color: var(--lv-ink-2, #4a525d);
  box-shadow: -2px 0 10px rgba(20, 26, 34, 0.08);
  cursor: pointer;
  transition: color 0.18s ease, background 0.18s ease, width 0.18s ease;
}

.lv-edge-tab:hover {
  color: #fff;
  background: var(--lv-seal, #a3231f);
  border-color: var(--lv-seal, #a3231f);
  width: 34px;
}

.lv-edge-tab__text {
  writing-mode: vertical-rl;
  letter-spacing: 0.18em;
  font-size: 12.5px;
}

.lv-edge-fade-enter-active,
.lv-edge-fade-leave-active {
  transition: opacity 0.18s ease;
}

.lv-edge-fade-enter,
.lv-edge-fade-leave-to {
  opacity: 0;
}
</style>
