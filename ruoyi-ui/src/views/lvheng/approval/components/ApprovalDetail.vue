<template>
  <el-dialog
    :title="dialogTitle"
    :visible.sync="innerVisible"
    width="720px"
    top="6vh"
    append-to-body
    :close-on-click-modal="false"
    custom-class="lv-approval-detail-dialog"
  >
    <div v-loading="loading" class="lv-detail">
      <el-alert
        v-if="error"
        :title="error"
        type="error"
        :closable="false"
        show-icon
        class="lv-detail-error"
      />

      <template v-if="approval">
        <!-- 概要 -->
        <div class="lv-detail-head">
          <div class="lv-detail-title">
            <h3>{{ approval.title || ('审批单 #' + approval.id) }}</h3>
            <span class="lv-pill" :class="statusPillClass(approval.status)">{{ statusLabel }}</span>
            <span v-if="isUrgent" class="lv-pill lv-pill--seal">加急</span>
          </div>
          <div class="lv-meta lv-detail-meta">
            <span><em>类型</em>{{ approval.typeName || approval.typeCode || '—' }}</span>
            <span><em>发起人</em>{{ approval.applicantName || ('用户 #' + approval.applicantId) }}</span>
            <span><em>部门</em>{{ approval.deptName || '—' }}</span>
            <span><em>提交</em>{{ formatTime(approval.createTime) }}</span>
            <span v-if="approval.finishTime"><em>办结</em>{{ formatTime(approval.finishTime) }}</span>
            <span v-if="bizLink"><em>关联</em><el-link type="primary" :underline="false" @click="openBiz">{{ bizLink.text }}</el-link></span>
          </div>
          <p v-if="approval.summary" class="lv-page-sub lv-detail-summary">{{ approval.summary }}</p>
        </div>

        <!-- 申请内容 -->
        <section class="lv-detail-section">
          <h4 class="lv-detail-h4">
            申请内容
            <span class="lv-detail-hint">{{ fields.length }} 个字段</span>
          </h4>
          <div v-if="!fields.length" class="lv-muted">该类型没有配置表单字段，或表单 schema 不可解析。</div>
          <div v-else class="lv-form-grid">
            <div
              v-for="field in fields"
              :key="field.key"
              class="lv-form-item"
              :class="{ 'is-wide': field.type === 'textarea' }"
            >
              <span class="lv-form-label">{{ field.label || field.key }}</span>
              <span class="lv-form-value" :class="{ 'is-pre': field.type === 'textarea' }">
                {{ fieldText(field, formValues[field.key]) }}
              </span>
            </div>
          </div>
        </section>

        <!-- 节点时间线 -->
        <section class="lv-detail-section">
          <h4 class="lv-detail-h4">
            审批节点
            <span class="lv-detail-hint">{{ nodes.length }} 行 · 当前第 {{ currentNode }} 级</span>
          </h4>
          <el-timeline v-if="timelineNodes.length" class="lv-detail-timeline">
            <el-timeline-item
              v-for="node in timelineNodes"
              :key="node.id"
              :color="nodeColor(node)"
              :timestamp="nodeTimestamp(node)"
              placement="top"
            >
              <div class="lv-node-line">
                <span class="lv-node-seq lv-num">第 {{ node.seq }} 级</span>
                <span class="lv-node-name">{{ node.nodeName || '审批节点' }}</span>
                <span class="lv-pill lv-pill--xs" :class="actionPillClass(node.action)">
                  {{ actionMeta(node.action).label }}
                </span>
                <span v-if="node.mode === 'all'" class="lv-pill lv-pill--muted lv-pill--xs">会签</span>
                <span v-if="isMyPendingNode(node)" class="lv-pill lv-pill--seal lv-pill--xs">待我处理</span>
              </div>
              <div class="lv-node-sub">
                <span>审批人：{{ node.approverName || ('用户 #' + node.approverId) }}</span>
                <span v-if="node.deadline">要求完成：{{ formatTime(node.deadline) }}</span>
              </div>
              <p v-if="node.opinion" class="lv-node-opinion">{{ node.opinion }}</p>
            </el-timeline-item>
          </el-timeline>
          <div v-else class="lv-muted">暂无节点记录。</div>
        </section>

        <!-- 抄送 -->
        <section class="lv-detail-section">
          <h4 class="lv-detail-h4">
            抄送
            <span class="lv-detail-hint">{{ ccUsers.length }} 人</span>
          </h4>
          <div v-if="!ccUsers.length" class="lv-muted">无抄送人。</div>
          <div v-else class="lv-cc-list">
            <span v-for="cc in ccUsers" :key="cc.id" class="lv-cc-item">
              {{ cc.userName || cc.nickName || ('用户 #' + cc.userId) }}
              <em :class="{ 'is-read': !!cc.readAt }">{{ cc.readAt ? '已读' : '未读' }}</em>
            </span>
          </div>
        </section>
      </template>
    </div>

    <span slot="footer" class="lv-detail-foot">
      <el-button size="small" @click="innerVisible = false">关闭</el-button>
      <el-button v-if="canCancel" size="small" :loading="acting" @click="handleCancel">撤回</el-button>
      <el-button v-if="canAct" size="small" :loading="acting" @click="openTransfer">转审</el-button>
      <el-button v-if="canAct" size="small" type="danger" :loading="acting" @click="handleReject">驳回</el-button>
      <el-button v-if="canAct" size="small" type="primary" :loading="acting" @click="handleApprove">通过</el-button>
    </span>
    <!-- 转审 -->
    <el-dialog
      title="转审给他人"
      :visible.sync="transferVisible"
      width="440px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form label-width="76px" size="small">
        <el-form-item label="转审给">
          <el-select
            v-model="transferToUserId"
            filterable
            clearable
            placeholder="选择接收人"
            class="lv-transfer-select"
            :loading="usersLoading"
          >
            <el-option
              v-for="user in transferUsers"
              :key="user.userId"
              :label="user.userName + (user.deptName ? '（' + user.deptName + '）' : '')"
              :value="user.userId"
            />
          </el-select>
          <div v-if="usersFailed" class="lv-transfer-tip">
            成员列表加载失败，可直接填用户 ID：
            <el-input v-model.number="manualUserId" size="mini" placeholder="用户 ID" class="lv-manual-input" />
          </div>
        </el-form-item>
        <el-form-item label="转审说明">
          <el-input
            v-model="transferOpinion"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="说明为什么转审（可空）"
          />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button size="small" @click="transferVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="acting" @click="submitTransfer">确认转审</el-button>
      </span>
    </el-dialog>
  </el-dialog>
</template>

<script>
import {
  getApprovalDetail,
  approveApproval,
  rejectApproval,
  transferApproval,
  cancelApproval,
  listMemberOptions
} from '@/api/lvheng/approval'
import {
  NODE_ACTION,
  actionMeta,
  statusMeta,
  tagStyle,
  parseJson,
  fieldText,
  formatTime,
  formValuesOf,
  currentUserId
} from './status'

/**
 * 审批单详情：只读展示表单 + 节点时间线 + 抄送，并承载 通过/驳回/转审/撤回。
 *
 * 用法：<approval-detail :visible.sync="show" :approval-id="id" @changed="reload" />
 * 动作成功后 emit('changed')，父级刷新列表即可；本组件自身也会重新拉一次详情。
 */
export default {
  name: 'LvApprovalDetail',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    approvalId: {
      type: [Number, String],
      default: null
    }
  },
  data () {
    return {
      loading: false,
      acting: false,
      error: '',
      detail: null,
      transferVisible: false,
      usersLoading: false,
      usersFailed: false,
      transferUsers: [],
      transferToUserId: null,
      transferOpinion: '',
      manualUserId: null
    }
  },
  computed: {
    /** 办结后回填的业务单据入口（立案 → 案件；用印 → 用印台账） */
    bizLink () {
      const a = this.approval
      if (!a) return null
      if (a.bizModule === 'case' && a.bizId) {
        return { text: '查看案件 #' + a.bizId, path: '/lv/case/list' }
      }
      if (a.typeCode === 'seal_use' && a.status === 'approved') {
        return { text: '查看用印台账', path: '/lv/approval/seal' }
      }
      return null
    },
    innerVisible: {
      get () {
        return this.visible
      },
      set (val) {
        this.$emit('update:visible', val)
      }
    },
    approval () {
      return (this.detail && this.detail.approval) || null
    },
    dialogTitle () {
      if (!this.approval) {
        return '审批单详情'
      }
      return '审批单详情 · ' + (this.approval.typeName || this.approval.typeCode || '')
    },
    statusLabel () {
      return statusMeta(this.approval && this.approval.status).label
    },
    statusColor () {
      return statusMeta(this.approval && this.approval.status).color
    },
    isUrgent () {
      return !!(this.approval && Number(this.approval.urgent) === 1)
    },
    fields () {
      const schema = parseJson(this.detail && this.detail.formSchema, [])
      return Array.isArray(schema) ? schema : []
    },
    formValues () {
      return formValuesOf(this.approval)
    },
    nodes () {
      if (this.detail && Array.isArray(this.detail.nodes)) {
        return this.detail.nodes
      }
      if (this.approval && Array.isArray(this.approval.nodes)) {
        return this.approval.nodes
      }
      return []
    },
    timelineNodes () {
      return this.nodes.slice().sort(function (a, b) {
        const sa = Number(a.seq) || 0
        const sb = Number(b.seq) || 0
        if (sa !== sb) {
          return sa - sb
        }
        return (Number(a.id) || 0) - (Number(b.id) || 0)
      })
    },
    ccUsers () {
      if (this.detail && Array.isArray(this.detail.ccUsers)) {
        return this.detail.ccUsers
      }
      if (this.approval && Array.isArray(this.approval.ccUsers)) {
        return this.approval.ccUsers
      }
      return []
    },
    currentNode () {
      return (this.approval && Number(this.approval.currentNode)) || 0
    },
    myUserId () {
      return currentUserId(this)
    },
    canAct () {
      if (!this.detail) {
        return false
      }
      if (Number(this.detail.canAct) === 1) {
        return true
      }
      return !!(this.approval && Number(this.approval.canAct) === 1)
    },
    canCancel () {
      if (!this.approval) {
        return false
      }
      return this.approval.status === 'running' &&
        this.myUserId !== null &&
        Number(this.approval.applicantId) === this.myUserId
    },
    myPendingNode () {
      const self = this
      return this.nodes.filter(function (node) {
        return self.isMyPendingNode(node)
      })[0] || null
    }
  },
  watch: {
    visible (val) {
      if (val) {
        this.load()
      }
    },
    approvalId (val) {
      if (this.visible && val) {
        this.load()
      }
    }
  },
  methods: {
    openBiz () {
      const link = this.bizLink
      if (!link) return
      this.innerVisible = false
      this.$emit('update:visible', false)
      if (this.$route.path !== link.path) this.$router.push(link.path)
    },
    tagStyle,
    actionMeta,
    fieldText,
    formatTime,
    /** 单据状态 → 公共胶囊变体（橙=审批中、绿=通过、红=驳回、灰=撤回、蓝=草稿） */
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
    /** 节点动作 → 公共胶囊变体（通过 pass / 待办 mid / 驳回 high / 转审 info / 跳过 muted） */
    actionPillClass (action) {
      const map = {
        pending: 'lv-pill--mid',
        approved: 'lv-pill--pass',
        rejected: 'lv-pill--high',
        transferred: 'lv-pill--info',
        skipped: 'lv-pill--muted'
      }
      return map[action] || 'lv-pill--muted'
    },
    /** 时间轴节点色统一用主题令牌，深色模式自动跟随（el-timeline-item 的 color 走内联背景色） */
    nodeColor (node) {
      const map = {
        pending: 'var(--lv-mid)',
        approved: 'var(--lv-pass)',
        rejected: 'var(--lv-high)',
        transferred: 'var(--lv-blue)',
        skipped: 'var(--lv-ink-4)'
      }
      return map[node && node.action] || 'var(--lv-ink-4)'
    },
    isMyPendingNode (node) {
      if (!node || node.action !== 'pending') {
        return false
      }
      if (this.myUserId === null || Number(node.approverId) !== this.myUserId) {
        return false
      }
      return Number(node.seq) === this.currentNode
    },
    nodeTimestamp (node) {
      if (node.actedAt) {
        return actionMeta(node.action).label + ' · ' + formatTime(node.actedAt)
      }
      const color = actionMeta(node.action).color
      return actionMeta(node.action).label + (color === NODE_ACTION.pending.color ? ' · 等待处理' : '')
    },
    load () {
      if (!this.approvalId) {
        return
      }
      this.loading = true
      this.error = ''
      getApprovalDetail(this.approvalId).then((res) => {
        this.detail = (res && res.data) || null
        if (!this.detail || !this.detail.approval) {
          this.error = '接口未返回审批单数据'
        }
      }).catch((err) => {
        this.detail = null
        this.error = (err && err.message) ? err.message : '审批单加载失败（可能是无权限查看）'
      }).finally(() => {
        this.loading = false
      })
    },
    refreshAll (message) {
      this.$message({ message: message, type: 'success' })
      this.$emit('changed')
      this.load()
    },
    handleApprove () {
      this.$prompt('审批意见（可空）', '通过审批', {
        confirmButtonText: '确认通过',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '可填写审批意见，也可留空',
        customClass: 'lv-approval-prompt'
      }).then((result) => {
        this.submitApprove(result && result.value ? String(result.value).trim() : '')
      }).catch(() => {})
    },
    submitApprove (opinion) {
      this.acting = true
      approveApproval(this.approvalId, { opinion: opinion, nodeId: this.myPendingNode ? this.myPendingNode.id : null })
        .then(() => this.refreshAll('已通过'))
        .catch(() => {})
        .finally(() => { this.acting = false })
    },
    handleReject () {
      this.$prompt('请填写驳回理由（必填）', '驳回审批', {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '驳回理由会写进审批记录并发给发起人',
        inputValidator: (value) => {
          return (value && String(value).trim()) ? true : '驳回理由不能为空'
        },
        inputErrorMessage: '驳回理由不能为空',
        customClass: 'lv-approval-prompt'
      }).then((result) => {
        this.submitReject(String(result.value).trim())
      }).catch(() => {})
    },
    submitReject (reason) {
      this.acting = true
      rejectApproval(this.approvalId, {
        opinion: reason,
        reason: reason,
        nodeId: this.myPendingNode ? this.myPendingNode.id : null
      })
        .then(() => this.refreshAll('已驳回'))
        .catch(() => {})
        .finally(() => { this.acting = false })
    },
    openTransfer () {
      this.transferVisible = true
      this.transferToUserId = null
      this.manualUserId = null
      this.transferOpinion = ''
      if (this.transferUsers.length) {
        return
      }
      this.usersLoading = true
      this.usersFailed = false
      listMemberOptions().then((res) => {
        const rows = (res && res.data) || []
        const self = this.myUserId
        this.transferUsers = rows
          .filter((row) => Number(row.userId) !== self)
          .map((row) => ({
            userId: Number(row.userId),
            userName: row.userName || ('用户 #' + row.userId),
            deptName: row.deptName || ''
          }))
        this.usersFailed = !this.transferUsers.length
      }).catch(() => {
        this.transferUsers = []
        this.usersFailed = true
      }).finally(() => {
        this.usersLoading = false
      })
    },
    submitTransfer () {
      const toUserId = this.transferToUserId || this.manualUserId
      if (!toUserId) {
        this.$message({ message: '请选择转审接收人', type: 'warning' })
        return
      }
      if (this.myUserId !== null && Number(toUserId) === this.myUserId) {
        this.$message({ message: '不能转审给自己', type: 'warning' })
        return
      }
      const opinion = String(this.transferOpinion || '').trim()
      this.acting = true
      transferApproval(this.approvalId, {
        toUserId: Number(toUserId),
        opinion: opinion,
        reason: opinion,
        nodeId: this.myPendingNode ? this.myPendingNode.id : null
      }).then(() => {
        this.transferVisible = false
        this.refreshAll('已转审')
      }).catch(() => {}).finally(() => {
        this.acting = false
      })
    },
    handleCancel () {
      this.$confirm('撤回后流程结束，审批单不能再继续流转，确定撤回？', '撤回审批', {
        confirmButtonText: '确认撤回',
        cancelButtonText: '再想想',
        type: 'warning'
      }).then(() => {
        this.acting = true
        cancelApproval(this.approvalId).then(() => {
          this.refreshAll('已撤回')
        }).catch(() => {}).finally(() => {
          this.acting = false
        })
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-detail {
  max-height: 66vh;
  overflow-y: auto;
  padding-right: 4px;
}

.lv-detail-error {
  margin-bottom: 12px;
}

.lv-detail-head {
  padding: 14px 16px;
  border: 1px solid var(--lv-line-2);
  border-radius: var(--lv-r-md);
  background: var(--lv-surface-2);
}

.lv-detail-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;

  h3 {
    margin: 0;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    font-weight: 600;
    color: var(--lv-ink);
  }
}

.lv-detail-meta {
  margin-top: 10px;
}

.lv-detail-summary {
  margin: 8px 0 0;
}

.lv-detail-section {
  margin-top: 18px;
}

.lv-detail-h4 {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 0 0 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--lv-line-2);
  font-family: var(--lv-serif);
  font-size: var(--lv-fs-body);
  font-weight: 600;
  color: var(--lv-ink);
}

.lv-detail-hint {
  font-family: var(--lv-sans);
  font-size: var(--lv-fs-meta);
  font-weight: 400;
  color: var(--lv-ink-4);
}

.lv-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 18px;
}

.lv-form-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;

  &.is-wide {
    grid-column: 1 / -1;
  }
}

.lv-form-label {
  font-size: 11.5px;
  color: var(--lv-ink-4);
}

.lv-form-value {
  font-size: 13px;
  line-height: 1.65;
  color: var(--lv-ink);
  word-break: break-word;

  &.is-pre {
    white-space: pre-wrap;
  }
}

.lv-detail-timeline {
  padding-left: 4px;
}

.lv-node-line {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.lv-node-seq {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
  font-variant-numeric: tabular-nums;
}

.lv-node-name {
  font-size: var(--lv-fs-body);
  font-weight: 600;
  color: var(--lv-ink);
}

/* 节点行/详情头部的小号胶囊（公共 .lv-pill 的紧凑版） */
.lv-pill--xs {
  height: 20px;
  padding: 0 7px;
  font-size: 11px;
}

.lv-node-sub {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  margin-top: 4px;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-3);
}

.lv-node-opinion {
  margin: 6px 0 0;
  padding: 6px 9px;
  border-radius: 6px;
  background: var(--lv-surface-2);
  font-size: 12px;
  line-height: 1.65;
  color: var(--lv-ink-2);
  white-space: pre-wrap;
}

.lv-cc-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.lv-cc-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border: 1px solid var(--lv-line);
  border-radius: 999px;
  font-size: 12px;
  color: var(--lv-ink-2);

  em {
    font-style: normal;
    font-size: 10.5px;
    color: var(--lv-ink-4);

    &.is-read {
      color: var(--lv-pass);
    }
  }
}

.lv-transfer-select {
  width: 100%;
}

.lv-transfer-tip {
  margin-top: 4px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--lv-mid);
}

.lv-manual-input {
  width: 120px;
  margin-top: 4px;
}

.lv-muted {
  font-size: 12px;
  color: var(--lv-ink-4);
}

.lv-detail-foot {
  display: inline-flex;
  gap: 8px;
}

@media (max-width: 720px) {
  .lv-form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
