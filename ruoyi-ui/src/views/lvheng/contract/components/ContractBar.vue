<template>
  <div class="lv-cbar lv-panel lv-contract-bar">
    <div class="lv-panel-head">
      <div class="lv-panel-title">
        <h3>当前合同</h3>
        <span class="lv-cbar-name" :class="{ 'is-empty': !hasText }" :title="displayTitle">{{ displayTitle }}</span>
        <span v-if="hasText" class="lv-cbar-meta">
          <b>{{ chars | num }}</b> 字 · <b>{{ clauses }}</b> 条条款 · {{ contractTypeLabel }} · {{ stanceText }}
        </span>
        <span v-else class="lv-cbar-meta">还没有带入合同正文</span>
      </div>

      <div class="lv-panel-tools lv-cbar-ops">
        <el-select v-model="type" size="small" class="lv-cbar-select" placeholder="合同类型">
          <el-option
            v-for="item in types"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-select v-model="stance" size="small" class="lv-cbar-select" placeholder="审查立场">
          <el-option
            v-for="item in stances"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <button class="lv-link-btn" :disabled="loading" @click="fromReview">
          <i class="el-icon-download" /> {{ loading ? '读取中…' : '从合同审查带入' }}
        </button>
        <button class="lv-link-btn" @click="openPaste">
          <i class="el-icon-edit-outline" /> 粘贴
        </button>
        <button class="lv-link-btn" @click="clearCurrent">
          <i class="el-icon-delete" /> 清空
        </button>
      </div>
    </div>

    <div v-if="note || contract.storageError" class="lv-panel-body lv-cbar-body">
      <p v-if="note" class="lv-cbar-note">{{ note }}</p>
      <p v-if="contract.storageError" class="lv-cbar-note lv-cbar-warn">
        正文较长，本地缓存写入失败：本次会话内仍可用，刷新页面后需要重新带入。
      </p>
    </div>

    <el-dialog
      title="粘贴合同正文"
      :visible.sync="pasteVisible"
      width="720px"
      append-to-body
    >
      <el-input
        v-model="pasteText"
        type="textarea"
        :rows="14"
        resize="vertical"
        placeholder="把合同全文粘到这里（纯文本即可，Word 请用「合同审查」页的导入）"
      />
      <div class="lv-tool-hint" style="margin-top:8px">
        本合同与「合同审查」共用同一份正文：也可以去那边粘贴/导入，再回来点「从合同审查带入」。
      </div>
      <span slot="footer">
        <el-button size="small" @click="pasteVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="confirmPaste">写入当前合同</el-button>
      </span>
    </el-dialog>
  </div>
</template>


<script>
import {
  CONTRACT_TYPES,
  STANCES,
  contractState,
  contractBus,
  setContract,
  clearContract as clearStore,
  hasContract,
  reloadFromStorage,
  loadLatestFromServer,
  typeNote,
  typeLabel,
  stanceLabel
} from '@/lvheng/contract-store'
import { charCount, clauseCount } from '@/lvheng/contract-tools'

export default {
  name: 'LvContractBar',
  data() {
    return {
      types: CONTRACT_TYPES,
      stances: STANCES,
      loading: false,
      pasteVisible: false,
      pasteText: ''
    }
  },
  computed: {
    contract() {
      return contractState
    },
    hasText() {
      return hasContract()
    },
    displayTitle() {
      if (contractState.title) return contractState.title
      return this.hasText ? '未命名合同' : '（未带入）'
    },
    chars() {
      return charCount(contractState.text)
    },
    clauses() {
      return clauseCount(contractState.text)
    },
    contractTypeLabel() {
      return typeLabel(contractState.type)
    },
    stanceText() {
      return stanceLabel(contractState.stance)
    },
    note() {
      return typeNote(contractState.type)
    },
    type: {
      get() {
        return contractState.type
      },
      set(value) {
        setContract({ type: value })
        const tip = typeNote(value)
        if (tip && this.$message) {
          this.$message({ message: tip, type: 'info', duration: 5000, showClose: true })
        }
      }
    },
    stance: {
      get() {
        return contractState.stance
      },
      set(value) {
        setContract({ stance: value })
      }
    }
  },
  methods: {
    /** 先认本地缓存（合同审查刚保存的就是它），本地没有才去后端找最近一份 */
    async fromReview() {
      if (reloadFromStorage()) {
        contractBus.$emit('change', {})
        this.$message.success('已带入本地这份合同：' + this.displayTitle)
        return
      }
      if (hasContract()) {
        this.$message({
          message: '已经是本地这份合同（' + this.displayTitle + '），可以直接分析；要换成后端最近一份，请先「清空」。',
          type: 'info',
          duration: 5000
        })
        return
      }
      this.loading = true
      try {
        const state = await loadLatestFromServer()
        if (state) {
          this.$message.success('已从后端带入最近一份合同：' + this.displayTitle)
        } else {
          this.$message.warning('「合同审查」里还没有带正文的合同：先去粘贴或导入一份，再点「开始审查」。')
        }
      } catch (e) {
        this.$message.error('读取后端合同失败：' + ((e && e.message) || '接口异常'))
      } finally {
        this.loading = false
      }
    },
    openPaste() {
      this.pasteText = ''
      this.pasteVisible = true
    },
    confirmPaste() {
      const text = String(this.pasteText || '')
      if (!text.trim()) {
        this.$message.warning('内容为空，没有写入')
        return
      }
      const patch = { text: text }
      if (!contractState.title) {
        const firstLine = text.split('\n').map(function (s) { return s.trim() }).filter(Boolean)[0] || ''
        patch.title = firstLine.slice(0, 40)
      }
      setContract(patch)
      this.pasteVisible = false
      this.$message.success('已写入当前合同：' + charCount(text).toLocaleString('en-US') + ' 字')
    },
    clearCurrent() {
      if (!hasContract()) {
        this.$message.info('当前没有合同')
        return
      }
      this.$confirm(
        '清空当前合同？只清本地这份，已保存到后端的合同不受影响。',
        '清空当前合同',
        { type: 'warning', confirmButtonText: '清空', cancelButtonText: '取消' }
      ).then(() => {
        clearStore()
        this.$message.success('已清空当前合同')
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
/* .lv-cbar-* 的结构样式在 @/lvheng/contract-tools.scss（只读）；
   简图版把这条横条压成一页「当前合同」面板：这里只做结构覆盖与令牌化，
   保证深色模式不糊，也不和 .lv-panel 的通用样式打架。 */
.lv-cbar.lv-contract-bar {
  display: block;
  padding: 0;
  margin: 12px 0 0;
  border-left: 3px solid var(--lv-seal);
  overflow: hidden;
}

.lv-contract-bar .lv-panel-head {
  padding-bottom: 12px;
}

.lv-cbar-name {
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--lv-ink-2);
  font-size: 13px;
}

.lv-cbar-name.is-empty {
  color: var(--lv-high);
}

.lv-cbar-meta {
  font-size: var(--lv-fs-meta, 12px);
  color: var(--lv-ink-4);
}

.lv-cbar-meta b {
  color: var(--lv-ink-2);
  font-variant-numeric: tabular-nums;
}

.lv-cbar-ops {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.lv-cbar-select {
  width: 128px;
}

.lv-cbar-body {
  padding-top: 0;
  padding-bottom: 12px;
}

.lv-cbar-note {
  margin: 0;
  font-size: var(--lv-fs-meta, 12px);
  line-height: 1.7;
  color: var(--lv-ink-3);
}

.lv-cbar-note + .lv-cbar-note {
  margin-top: 4px;
}

.lv-cbar-warn {
  color: var(--lv-high);
}
</style>
