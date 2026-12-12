<template>
  <div class="lv-page lv-approval-mine">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">我的审批 <em>MY APPROVALS</em></h2>
        <p class="lv-page-sub">待办、我发起、抄送我与处理过的审批单都在这里，一处看全所有流转。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" type="primary" icon="el-icon-plus" @click="openApply">发起审批</el-button>
      </div>
    </div>

    <!-- 统计：四张关键指标，前三张可点切换视角 -->
    <div class="lv-stat-row">
      <div class="lv-stat is-clickable" :class="{ 'is-active': box === 'todo' }"
           role="button" tabindex="0" @click="switchBox('todo')" @keyup.enter="switchBox('todo')">
        <div class="lv-stat-label">待我审批</div>
        <div class="lv-stat-value is-seal">{{ stats.todo || 0 }}</div>
        <div class="lv-stat-foot">只显示等我处理的单据</div>
      </div>
      <div class="lv-stat is-clickable" :class="{ 'is-active': box === 'mine' }"
           role="button" tabindex="0" @click="switchBox('mine')" @keyup.enter="switchBox('mine')">
        <div class="lv-stat-label">我发起的</div>
        <div class="lv-stat-value">{{ stats.mineRunning || 0 }}</div>
        <div class="lv-stat-foot">尚在流转，可撤回</div>
      </div>
      <div class="lv-stat is-clickable" :class="{ 'is-active': box === 'cc' }"
           role="button" tabindex="0" @click="switchBox('cc')" @keyup.enter="switchBox('cc')">
        <div class="lv-stat-label">抄送我的</div>
        <div class="lv-stat-value">{{ stats.ccUnread || 0 }}</div>
        <div class="lv-stat-foot">未读 {{ stats.ccUnread || 0 }} 条</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本月已完成</div>
        <div class="lv-stat-value is-pass">{{ stats.monthApproved || 0 }}</div>
        <div class="lv-stat-foot">本月通过 {{ stats.monthApproved || 0 }} · 驳回 {{ stats.monthRejected || 0 }}</div>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>{{ currentBoxLabel }}</h3>
          <span class="count">共 {{ total }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <el-button size="small" icon="el-icon-refresh" @click="refreshAll">刷新</el-button>
        </div>
      </div>
      <div class="lv-tabs">
        <el-radio-group v-model="box" size="small" @change="onBoxChange">
          <el-radio-button v-for="item in boxOptions" :key="item.value" :label="item.value">
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
      </div>
    <!-- 筛选条 -->
    <div class="lv-toolbar lv-toolbar--inset">
      <el-input
        v-model="keyword"
        size="small"
        clearable
        prefix-icon="el-icon-search"
        placeholder="标题 / 发起人 / 编号"
        class="lv-filter-keyword"
      />
      <el-select v-model="query.typeCode" size="small" clearable filterable placeholder="全部类型" class="lv-filter-select" @change="reload(1)">
        <el-option v-for="type in allTypes" :key="type.code" :label="type.name" :value="type.code" />
      </el-select>
      <el-select v-model="query.status" size="small" clearable placeholder="全部状态" class="lv-filter-select" @change="reload(1)">
        <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-date-picker
        v-model="dateRange"
        size="small"
        type="daterange"
        value-format="yyyy-MM-dd"
        range-separator="至"
        start-placeholder="提交起"
        end-placeholder="提交止"
        class="lv-filter-date"
      />
      <span class="spacer" />
      <span class="lv-toolbar-meta">共 {{ total }} 条 · 关键词与时间只过滤当前页</span>
    </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading" type="table" :rows="8" :cols="6" />
        <approval-table
          v-else
          :rows="filteredRows"
          :loading="loading"
          :total="total"
          :page-num="query.pageNum"
          :page-size="query.pageSize"
          :actions="currentActions"
          :show-type="true"
          :show-applicant="box !== 'mine'"
          foot-hint="双击任意行可打开详情；关键词与时间范围仅过滤当前页"
          @detail="openDetail"
          @approve="quickAction"
          @reject="quickAction"
          @transfer="quickAction"
          @cancel="quickCancel"
          @read="markRead"
          @page-change="onPageChange"
          @size-change="onSizeChange"
        >
          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">{{ emptyState.mark }}</div>
              <div class="lv-empty-title">{{ emptyState.title }}</div>
              <div class="lv-empty-desc">{{ emptyState.desc }}</div>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" @click="emptyAction(emptyState.actionKind)">
                  {{ emptyState.action }}
                </el-button>
                <el-button v-if="hasFilters" size="small" @click="clearFilters">清空筛选</el-button>
              </div>
            </div>
          </template>
        </approval-table>
      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          待我审批可直接在详情里通过 / 驳回 / 转审；我发起的单据在尚无人处理前可撤回；抄送单可标记已读。
        </span>
      </div>
    </div>

    <apply-dialog :visible.sync="applyVisible" @applied="onApplied" />
    <approval-detail
      :visible.sync="detailVisible"
      :approval-id="detailId"
      @changed="onDetailChanged"
    />
  </div>
</template>

<script>
import ApprovalTable from './components/ApprovalTable.vue'
import ApprovalDetail from './components/ApprovalDetail.vue'
import ApplyDialog from './components/ApplyDialog.vue'
import LvSkeleton from '@/components/LvSkeleton'
import {
  listApprovals,
  getApprovalStats,
  listApprovalTypes,
  readApprovalCc,
  cancelApproval
} from '@/api/lvheng/approval'
import { STATUS_OPTIONS, BOX_OPTIONS, flattenTypes, readPrefs } from './components/status'

/**
 * 我的审批：待我审批 / 我发起的 / 抄送我的 / 我处理过的 四个视角共用一张表。
 * 只做前端过滤（关键词、提交日期），后端 /lv/approval/list 无 keyword / 日期参数。
 */
export default {
  name: 'LvApprovalMy',
  components: { ApprovalTable, ApprovalDetail, ApplyDialog, LvSkeleton },
  data () {
    return {
      stats: {},
      typesPayload: null,
      rows: [],
      total: 0,
      loading: false,
      keyword: '',
      dateRange: [],
      box: 'todo',
      boxOptions: BOX_OPTIONS,
      statusOptions: STATUS_OPTIONS,
      query: {
        pageNum: 1,
        pageSize: 10,
        typeCode: '',
        status: ''
      },
      applyVisible: false,
      detailVisible: false,
      detailId: null,
      autoReadCc: false
    }
  },
  computed: {
    allTypes () {
      return flattenTypes(this.typesPayload)
    },
    currentBoxLabel () {
      const hit = this.boxOptions.filter((item) => item.value === this.box)[0]
      return (hit && hit.label) || '审批单'
    },
    currentActions () {
      if (this.box === 'todo') {
        return ['detail', 'approve', 'reject', 'transfer']
      }
      if (this.box === 'mine') {
        return ['detail', 'cancel']
      }
      if (this.box === 'cc') {
        return ['detail', 'read']
      }
      return ['detail']
    },
    hasFilters () {
      return !!(this.keyword || (this.dateRange && this.dateRange.length) || this.query.typeCode || this.query.status)
    },
    /** 空状态按视角给不同文案与下一步动作 */
    emptyState () {
      const map = {
        todo: {
          mark: '待',
          title: '还没有需要你处理的审批',
          desc: '当前没有等你处理的单据。可以切到「我发起的」看看流转进度，或清空筛选再查一次。',
          action: '看全部',
          actionKind: 'clear'
        },
        mine: {
          mark: '发',
          title: '还没有发起过审批',
          desc: '请假、报销、用印、立案都可以从这里发起，提交后自动进入审批链。',
          action: '去发起',
          actionKind: 'apply'
        },
        cc: {
          mark: '抄',
          title: '暂时没有抄送给你的审批',
          desc: '被抄送后单据会出现在这里，可标记已读；也可以先看待办。',
          action: '看待我审批',
          actionKind: 'todo'
        },
        done: {
          mark: '办',
          title: '还没有处理过的审批',
          desc: '你通过、驳回或转审过的单据会归档在这里，便于回溯。',
          action: '看待我审批',
          actionKind: 'todo'
        }
      }
      return map[this.box] || map.todo
    },
    filteredRows () {
      const range = Array.isArray(this.dateRange) ? this.dateRange : []
      const start = range[0] || ''
      const end = range[1] || ''
      let list = this.rows
      if (start || end) {
        list = list.filter(function (row) {
          const day = String(row.createTime || '').slice(0, 10)
          if (!day) {
            return false
          }
          if (start && day < start) {
            return false
          }
          if (end && day > end) {
            return false
          }
          return true
        })
      }
      const kw = String(this.keyword || '').trim().toLowerCase()
      if (!kw) {
        return list
      }
      return list.filter(function (row) {
        const text = [row.title, row.applicantName, row.typeName, row.summary, row.id, row.deptName]
          .filter(function (item) { return item !== null && item !== undefined })
          .join(' ')
          .toLowerCase()
        return text.indexOf(kw) > -1
      })
    }
  },
  created () {
    const prefs = readPrefs()
    this.box = prefs.defaultBox || 'todo'
    this.query.pageSize = Number(prefs.pageSize) || 10
    this.autoReadCc = !!prefs.autoReadCc
    this.loadTypes()
    this.loadStats()
    this.reload()
  },
  methods: {
    loadTypes () {
      listApprovalTypes().then((res) => {
        this.typesPayload = (res && res.data) || null
      }).catch(() => {})
    },
    loadStats () {
      getApprovalStats().then((res) => {
        this.stats = (res && res.data) || {}
      }).catch(() => {})
    },
    reload (page) {
      if (page) {
        this.query.pageNum = page
      }
      this.loading = true
      const params = {
        box: this.box,
        pageNum: this.query.pageNum,
        pageSize: this.query.pageSize
      }
      if (this.query.typeCode) {
        params.typeCode = this.query.typeCode
      }
      if (this.query.status) {
        params.status = this.query.status
      }
      listApprovals(params).then((res) => {
        const data = res || {}
        this.rows = data.rows || []
        this.total = Number(data.total) || 0
      }).catch(() => {
        this.rows = []
        this.total = 0
      }).finally(() => {
        this.loading = false
      })
    },
    refreshAll () {
      this.loadStats()
      this.reload()
    },
    switchBox (value) {
      if (this.box === value) {
        return
      }
      this.box = value
      this.keyword = ''
      this.dateRange = []
      this.reload(1)
    },
    clearFilters () {
      this.keyword = ''
      this.dateRange = []
      this.query.typeCode = ''
      this.query.status = ''
      this.reload(1)
    },
    emptyAction (kind) {
      if (kind === 'apply') {
        this.openApply()
        return
      }
      if (kind === 'todo') {
        this.switchBox('todo')
        return
      }
      this.clearFilters()
    },
    onBoxChange () {
      this.keyword = ''
      this.dateRange = []
      this.reload(1)
    },
    onPageChange (page) {
      this.query.pageNum = page
      this.reload()
    },
    onSizeChange (size) {
      this.query.pageSize = size
      this.query.pageNum = 1
      this.reload()
    },
    openApply () {
      this.applyVisible = true
    },
    onApplied () {
      this.refreshAll()
    },
    openDetail (row) {
      this.detailId = row.id
      this.detailVisible = true
      if (this.box === 'cc' && !row.readAt && this.autoReadCc) {
        this.markRead(row, true)
      }
    },
    onDetailChanged () {
      this.refreshAll()
    },
    quickAction (row) {
      this.openDetail(row)
    },
    quickCancel (row) {
      this.$confirm('撤回后流程结束，确定撤回「' + (row.title || ('#' + row.id)) + '」？', '撤回审批', {
        confirmButtonText: '确认撤回',
        cancelButtonText: '再想想',
        type: 'warning'
      }).then(() => {
        cancelApproval(row.id).then(() => {
          this.$message({ message: '已撤回', type: 'success' })
          this.refreshAll()
        }).catch(() => {})
      }).catch(() => {})
    },
    markRead (row, silent) {
      readApprovalCc(row.id).then(() => {
        if (!silent) {
          this.$message({ message: '已标记为已读', type: 'success' })
        }
        row.readAt = new Date().toISOString()
        this.loadStats()
        if (!silent) {
          this.reload()
        }
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
/* 窄屏时面板头允许换行，避免视角切换按钮把页面撑出横向滚动 */
.lv-panel-head {
  flex-wrap: wrap;
}

.lv-filter-select {
  width: 124px;
}

.lv-filter-keyword {
  width: 200px;
}

.lv-filter-date {
  width: 250px;
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}
</style>
