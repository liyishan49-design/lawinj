<template>
  <div class="lv-case-pick" :class="{ 'is-empty': !store.hasCase }">
    <i class="el-icon-folder-opened lv-case-pick__icon" />
    <span class="lv-case-pick__label">当前案件</span>
    <el-select
      v-model="picked"
      size="mini"
      filterable
      :loading="store.loading"
      class="lv-case-pick__select"
      placeholder="选择案件…"
      @change="onChange"
      @visible-change="onOpen"
    >
      <el-option
        v-for="item in store.options"
        :key="item.id"
        :label="item.caseNo ? item.name + '（' + item.caseNo + '）' : item.name"
        :value="item.id"
      >
        <span class="lv-opt__name">{{ item.name }}</span>
        <span class="lv-opt__meta">{{ item.caseNo || '无案号' }} · {{ typeOf(item) }} · 标的 {{ money(item.amount) }}</span>
      </el-option>
    </el-select>
    <el-tooltip v-if="store.hasCase" content="解除当前案件上下文" placement="bottom">
      <i class="el-icon-close lv-case-pick__clear" @click="clear" />
    </el-tooltip>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { caseTypeLabel } from '@/lvheng/case-taxonomy'

export default {
  name: 'LvCurrentCaseSelect',
  data() {
    return {
      picked: null
    }
  },
  computed: {
    store() {
      return useCurrentCaseStore()
    }
  },
  watch: {
    'store.caseId': {
      immediate: true,
      handler(val) {
        this.picked = val
      }
    }
  },
  mounted() {
    if (!this.store.options.length) {
      this.store.loadOptions()
    }
  },
  methods: {
    /** 阶段 4：顶栏选择器也显示中文案件类型 */
    typeOf(item) {
      return caseTypeLabel(item)
    },
    money(v) {
      if (v === null || v === undefined || v === '') return '—'
      const n = Number(v)
      if (isNaN(n)) return String(v)
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    onOpen(open) {
      if (open) this.store.loadOptions()
    },
    onChange(val) {
      const hit = this.store.options.filter((r) => String(r.id) === String(val))[0]
      this.store.setCase(hit || val)
    },
    clear() {
      this.picked = null
      this.store.clear()
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-case-pick {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 8px 0 10px;
  border-radius: 4px;
  border: 1px solid var(--lv-line, #d9dee6);
  background: var(--lv-surface, #fff);

  &__icon {
    font-size: 14px;
    color: var(--lv-accent, #a3231f);
  }

  &__label {
    font-size: 12px;
    color: var(--lv-text-weak, #8a919c);
    white-space: nowrap;
  }

  &__select {
    width: 240px;

    ::v-deep .el-input__inner {
      height: 26px;
      line-height: 26px;
      border: none;
      background: transparent;
      padding-left: 2px;
      font-size: 13px;
    }
  }

  &__clear {
    font-size: 13px;
    color: var(--lv-text-weak, #8a919c);
    cursor: pointer;

    &:hover {
      color: var(--lv-accent, #a3231f);
    }
  }

  &.is-empty {
    border-style: dashed;
  }
}

.lv-opt__name {
  margin-right: 8px;
}

.lv-opt__meta {
  font-size: 11px;
  color: #9aa2ad;
}
</style>
