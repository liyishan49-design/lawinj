<template>
  <div class="lv-skel-wrap" aria-busy="true" aria-live="polite">
    <!-- 卡片骨架 -->
    <template v-if="type === 'cards'">
      <div class="lv-stat-row">
        <div v-for="n in count" :key="'c' + n" class="lv-skel lv-skel--card" />
      </div>
    </template>

    <!-- 表格骨架 -->
    <template v-else-if="type === 'table'">
      <div class="lv-skel-table">
        <div class="lv-skel-head">
          <span v-for="n in cols" :key="'h' + n" class="lv-skel lv-skel--text" :style="{ width: 100 / cols + '%' }" />
        </div>
        <div class="lv-skel-rows">
          <div v-for="n in rows" :key="'r' + n" class="lv-skel-row">
            <span v-for="c in cols" :key="'rc' + c" class="lv-skel lv-skel--text" :style="{ width: 100 / cols + '%' }" />
          </div>
        </div>
      </div>
    </template>

    <!-- 纯文本骨架 -->
    <template v-else>
      <div class="lv-skel lv-skel--title" />
      <div v-for="n in rows" :key="'t' + n" class="lv-skel lv-skel--text" :style="{ width: widths[n % widths.length] }" />
    </template>
  </div>
</template>

<script>
/**
 * 律衡 · 骨架屏
 * <lv-skeleton type="table" :rows="6" :cols="5" />
 * <lv-skeleton type="cards" :count="4" />
 * <lv-skeleton type="text" :rows="5" />
 */
export default {
  name: 'LvSkeleton',
  props: {
    type: { type: String, default: 'table' },
    rows: { type: Number, default: 6 },
    cols: { type: Number, default: 5 },
    count: { type: Number, default: 4 }
  },
  data() {
    return { widths: ['92%', '76%', '84%', '58%'] }
  }
}
</script>
