<template>
  <div class="lv-approval-table">
    <el-table
      v-loading="loading"
      :data="rows"
      highlight-current-row
      :row-class-name="rowClassName"
      @row-dblclick="onRowDblclick"
    >
      <el-table-column label="审批事项" min-width="260">
        <template slot-scope="scope">
          <div class="lv-at-title">
            <span v-if="Number(scope.row.urgent) === 1" class="lv-pill lv-pill--seal lv-at-urgent">加急</span>
            <span class="lv-at-text" @click="emitAction('detail', scope.row)">{{ scope.row.title || ('审批单 #' + scope.row.id) }}</span>
          </div>
          <div class="lv-at-sub">
            <span class="lv-at-no">#{{ scope.row.id }}</span>
            <span v-if="scope.row.summary" class="lv-cell-sub lv-at-summary">{{ scope.row.summary }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column v-if="showType" label="类型" width="132">
        <template slot-scope="scope">
          <span class="lv-at-type">{{ scope.row.typeName || scope.row.typeCode || '—' }}</span>
        </template>
      </el-table-column>

      <el-table-column v-if="showApplicant" label="发起人" width="150">
        <template slot-scope="scope">
          <div class="lv-at-person">{{ scope.row.applicantName || ('用户 #' + scope.row.applicantId) }}</div>
          <div class="lv-cell-sub">{{ scope.row.deptName || '—' }}</div>
        </template>
      </el-table-column>

      <el-table-column label="提交时间" width="140" class-name="lv-num">
        <template slot-scope="scope">
          <span class="lv-at-time">{{ formatTime(scope.row.createTime) }}</span>
        </template>
      </el-table-column>

      <el-table-column label="当前节点" width="132">
        <template slot-scope="scope">
          <span v-if="scope.row.status === 'running'" class="lv-at-node">
            第 {{ scope.row.currentNode || 1 }} 级
            <em v-if="isMine(scope.row)" class="lv-at-mine">待我处理</em>
          </span>
          <span v-else class="lv-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="状态" width="100">
        <template slot-scope="scope">
          <span class="lv-pill" :class="statusPillClass(scope.row.status)">
            {{ statusMeta(scope.row.status).label }}
          </span>
        </template>
      </el-table-column>

      <el-table-column label="操作" :width="actionWidth" fixed="right">
        <template slot-scope="scope">
          <div class="lv-at-actions">
            <el-button type="text" size="mini" @click="emitAction('detail', scope.row)">详情</el-button>
            <el-button v-if="canApprove(scope.row)" type="text" size="mini" @click="emitAction('approve', scope.row)">通过</el-button>
            <el-button v-if="canApprove(scope.row)" type="text" size="mini" class="lv-act-danger" @click="emitAction('reject', scope.row)">驳回</el-button>
            <el-button v-if="canApprove(scope.row)" type="text" size="mini" @click="emitAction('transfer', scope.row)">转审</el-button>
            <el-button v-if="canCancel(scope.row)" type="text" size="mini" @click="emitAction('cancel', scope.row)">撤回</el-button>
            <el-button v-if="canRead(scope.row)" type="text" size="mini" @click="emitAction('read', scope.row)">标记已读</el-button>
          </div>
        </template>
      </el-table-column>

      <!-- 空状态由使用方按当前视角定制；不传时用下面的通用文案 -->
      <template slot="empty">
        <slot name="empty">
          <div class="lv-empty">
            <div class="lv-empty-mark">审</div>
            <div class="lv-empty-title">还没有审批单</div>
            <div class="lv-empty-desc">换一个筛选条件，或先发起一张新的审批单。</div>
          </div>
        </slot>
      </template>
    </el-table>

    <div class="lv-at-foot">
      <span class="lv-at-hint lv-foot-hint">{{ footHint }}</span>
      <el-pagination
        background
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="onSizeChange"
        @current-change="onPageChange"
      />
    </div>
  </div>
</template>

<script>
import { statusMeta, tagStyle, formatTime, currentUserId } from './status'

/**
 * 审批单列表（纯展示 + 事件上抛），供我的审批 / 业务 / 人事 / 财务 四个页面复用。
 *
 * 用法：
 *   <approval-table :rows="rows" :loading="loading" :total="total" :page-num="q.pageNum"
 *                   :page-size="q.pageSize" :actions="['detail','approve','reject','transfer','cancel']"
 *                   :show-type="true" :show-applicant="true" foot-hint="仅当前页支持关键词过滤"
 *                   @detail="openDetail" @approve="quickApprove" @reject="quickReject"
 *                   @transfer="quickTransfer" @cancel="quickCancel" @read="markRead"
 *                   @page-change="onPage" @size-change="onSize" />
 *
 * 空状态：可选具名插槽 `empty`（放在 <approval-table> 内），用于按视角给出不同文案与下一步动作。
 *
 * 说明：后端 /lv/approval/list 只接受 box/typeCode/status，没有关键词参数，
 * 所以关键词过滤只能发生在当前页（页面上已如实提示）。
 */
export default {
  name: 'LvApprovalTable',
  props: {
    rows: {
      type: Array,
      default: function () { return [] }
    },
    loading: {
      type: Boolean,
      default: false
    },
    total: {
      type: Number,
      default: 0
    },
    pageNum: {
      type: Number,
      default: 1
    },
    pageSize: {
      type: Number,
      default: 10
    },
    /** 允许出现的动作：detail / approve / reject / transfer / cancel / read */
    actions: {
      type: Array,
      default: function () { return ['detail'] }
    },
    showType: {
      type: Boolean,
      default: true
    },
    showApplicant: {
      type: Boolean,
      default: true
    },
    footHint: {
      type: String,
      default: ''
    }
  },
  computed: {
    myUserId () {
      return currentUserId(this)
    },
    actionWidth () {
      let width = 68
      if (this.actions.indexOf('approve') > -1) { width += 34 }
      if (this.actions.indexOf('reject') > -1) { width += 34 }
      if (this.actions.indexOf('transfer') > -1) { width += 34 }
      if (this.actions.indexOf('cancel') > -1) { width += 34 }
      if (this.actions.indexOf('read') > -1) { width += 62 }
      return width
    }
  },
  methods: {
    statusMeta,
    tagStyle,
    formatTime,
    /** 状态 → 公共胶囊变体（色义固定：橙=进行中、绿=通过、红=驳回、灰=撤回、蓝=草稿） */
    statusPillClass (status) {
      const map = {
        draft: 'lv-pill--info',
        running: 'lv-pill--mid',
        approved: 'lv-pill--pass',
        rejected: 'lv-pill--high',
        canceled: 'lv-pill--muted'
      }
      return map[status] || 'lv-pill--muted'
    },
    has (name) {
      return this.actions.indexOf(name) > -1
    },
    /** 行上 canAct=1（box=todo 时后端会把当前用户的待处理行全部置 1）且单据仍在审批中 */
    canApprove (row) {
      if (!row || !this.has('approve')) {
        return false
      }
      if (row.status !== 'running') {
        return false
      }
      return this.isMine(row)
    },
    canCancel (row) {
      if (!row || !this.has('cancel') || row.status !== 'running') {
        return false
      }
      return this.myUserId !== null && Number(row.applicantId) === this.myUserId
    },
    canRead (row) {
      return !!row && this.has('read') && !row.readAt
    },
    isMine (row) {
      return !!row && Number(row.canAct) === 1
    },
    rowClassName (ctx) {
      const row = ctx && ctx.row
      if (row && Number(row.canAct) === 1) {
        return 'lv-at-row-mine'
      }
      return ''
    },
    onRowDblclick (row) {
      this.emitAction('detail', row)
    },
    emitAction (name, row) {
      this.$emit(name, row)
    },
    onPageChange (page) {
      this.$emit('update:pageNum', page)
      this.$emit('page-change', page)
    },
    onSizeChange (size) {
      this.$emit('update:pageSize', size)
      this.$emit('size-change', size)
    }
  }
}
</script>

<style lang="scss" scoped>
/* 空状态放进 Element 的 empty 插槽后，需要撑满整宽，避免被 .el-table__empty-text 的 50% 收窄 */
::v-deep .el-table__empty-text {
  width: 100%;
  line-height: 1.5;
}

.lv-approval-table {
  ::v-deep .el-table__row.lv-at-row-mine > td {
    background: var(--lv-seal-soft);
  }

  ::v-deep .el-table__row.lv-at-row-mine:hover > td {
    background: var(--lv-seal-soft);
  }
}

.lv-at-title {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.lv-at-urgent {
  flex: none;
  height: 20px;
  padding: 0 7px;
}

.lv-at-text {
  font-size: var(--lv-fs-body);
  color: var(--lv-ink);
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;

  &:hover {
    color: var(--lv-seal);
    text-decoration: underline;
  }
}

.lv-at-sub {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-top: 2px;
  min-width: 0;
}

.lv-at-no {
  flex: none;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
  font-variant-numeric: tabular-nums;
}

.lv-at-summary {
  margin-top: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lv-at-type {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-2);
}

.lv-at-person {
  font-size: var(--lv-fs-body);
  color: var(--lv-ink);
}

.lv-at-time {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-3);
  font-variant-numeric: tabular-nums;
}

.lv-at-node {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-2);
}

.lv-at-mine {
  margin-left: 4px;
  padding: 1px 6px;
  border-radius: 999px;
  font-style: normal;
  font-size: 10.5px;
  color: var(--lv-seal);
  background: var(--lv-seal-soft);
  border: 1px solid var(--lv-seal-line);
}

.lv-at-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0 2px;

  .el-button + .el-button {
    margin-left: 6px;
  }
}

.lv-act-danger {
  color: var(--lv-high);
}

.lv-muted {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
}

.lv-at-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--lv-line-2);
}

.lv-at-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.6;
  color: var(--lv-ink-4);
}
</style>
