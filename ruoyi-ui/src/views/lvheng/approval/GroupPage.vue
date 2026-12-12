<template>
  <div class="lv-page lv-approval-group" :class="'lv-group-' + groupCode">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">{{ pageTitle }} <em>{{ enName }}</em></h2>
        <p class="lv-page-sub">{{ intro }}</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" type="primary" icon="el-icon-plus" @click="openApply('')">发起审批</el-button>
      </div>
    </div>

    <!-- 统计：本分组四个关键指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">待我审批</div>
        <div class="lv-stat-value is-seal">{{ stats.todo || 0 }}</div>
        <div class="lv-stat-foot">本分组内等我处理</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本月通过</div>
        <div class="lv-stat-value is-pass">{{ stats.monthApproved || 0 }}</div>
        <div class="lv-stat-foot">本月本组已通过</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本月驳回</div>
        <div class="lv-stat-value is-high">{{ stats.monthRejected || 0 }}</div>
        <div class="lv-stat-foot">本月本组被驳回</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">可发起事项</div>
        <div class="lv-stat-value">{{ types.length }}</div>
        <div class="lv-stat-foot">本分组配置的审批类型</div>
      </div>
    </div>

    <!-- 可发起事项 -->
    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>可发起事项</h3>
          <span class="count">共 {{ types.length }} 项</span>
        </div>
        <div class="lv-panel-tools">
          <el-button size="small" icon="el-icon-refresh" @click="loadTypes">刷新</el-button>
        </div>
      </div>
      <div class="lv-panel-body">
        <lv-skeleton v-if="typesLoading" type="cards" :count="4" />
        <div v-else-if="typesFailed" class="lv-empty">
          <div class="lv-empty-mark">事</div>
          <div class="lv-empty-title">事项列表加载失败</div>
          <div class="lv-empty-desc">不影响发起：点右上角「发起审批」，在弹窗里手动选择类型即可。</div>
          <div class="lv-empty-actions">
            <el-button size="small" type="primary" @click="openApply('')">发起审批</el-button>
            <el-button size="small" @click="loadTypes">重试</el-button>
          </div>
        </div>
        <div v-else-if="!types.length" class="lv-empty">
          <div class="lv-empty-mark">空</div>
          <div class="lv-empty-title">该分组暂无可发起的审批事项</div>
          <div class="lv-empty-desc">后端还没有为这个分组配置启用的审批类型，可联系管理员补齐。</div>
        </div>
        <el-table v-else :data="types" size="mini" class="lv-dense-table lv-type-table" @row-click="onTypeRow">
          <el-table-column label="事项" min-width="180">
            <template slot-scope="sc">
              <i :class="iconOf(sc.row)" class="lv-type-icon" />
              <span class="lv-type-name">{{ sc.row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column label="审批级数" width="96" align="center">
            <template slot-scope="sc">{{ nodeCount(sc.row) }} 级</template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template slot-scope="sc">
              <span class="lv-pill" :class="Number(sc.row.enabled) === 0 ? 'lv-pill--muted' : 'lv-pill--pass'">
                {{ Number(sc.row.enabled) === 0 ? '已停用' : '可发起' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="240" show-overflow-tooltip>
            <template slot-scope="sc">{{ sc.row.remark || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="88" align="right">
            <template slot-scope="sc">
              <el-button type="text" size="mini" :disabled="Number(sc.row.enabled) === 0" @click.stop="openApply(sc.row.code)">发起</el-button>
            </template>
          </el-table-column>
        </el-table>

      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">事项来自后端审批类型配置，停用的类型仍会列出但不可点击发起。</span>
      </div>
    </div>

    <!-- 审批单列表 -->
    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>审批单</h3>
          <span class="count">共 {{ total }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <el-button size="small" icon="el-icon-refresh" @click="reload()">刷新</el-button>
        </div>
      </div>

      <div class="lv-tabs">
        <el-radio-group v-model="box" size="small" @change="reload(1)">
          <el-radio-button v-for="item in boxOptions" :key="item.value" :label="item.value">
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <div class="lv-toolbar lv-toolbar--inset">
        <el-select v-model="query.typeCode" size="small" clearable filterable placeholder="全部类型" class="lv-filter-select" @change="reload(1)">
          <el-option v-for="type in types" :key="type.code" :label="type.name" :value="type.code" />
        </el-select>
        <el-select v-model="query.status" size="small" clearable placeholder="全部状态" class="lv-filter-select" @change="reload(1)">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-input
          v-model="keyword"
          size="small"
          clearable
          prefix-icon="el-icon-search"
          placeholder="标题 / 发起人（仅当前页）"
          class="lv-filter-keyword"
        />
        <span class="spacer" />
        <span class="lv-toolbar-meta">共 {{ total }} 条 · 关键词只过滤当前页</span>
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
          :actions="['detail', 'approve', 'reject', 'transfer']"
          :show-type="true"
          :show-applicant="true"
          foot-hint="列表接口按创建时间倒序，关键词仅作用于当前页"
          @detail="openDetail"
          @approve="quickApprove"
          @reject="quickReject"
          @transfer="quickTransfer"
          @page-change="onPageChange"
          @size-change="onSizeChange"
        >
          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">审</div>
              <div class="lv-empty-title">这个视角下还没有审批单</div>
              <div class="lv-empty-desc">换个视角或清空筛选再查一次；这类事项也可以直接从右上角发起。</div>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" @click="openApply('')">发起审批</el-button>
                <el-button v-if="hasFilters" size="small" @click="clearFilters">清空筛选</el-button>
              </div>
            </div>
          </template>
        </approval-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          列表接口按创建时间倒序；关键词与类型、状态筛选都在当前页生效，翻页后请重新筛选；双击任意行可打开详情。
        </span>
      </div>
    </div>

    <apply-dialog
      :visible.sync="applyVisible"
      :group-code="groupCode"
      :default-type-code="applyTypeCode"
      @applied="onApplied"
    />
    <approval-detail
      :visible.sync="detailVisible"
      :approval-id="detailId"
      @changed="reload()"
    />
  </div>
</template>

<script>
import ApprovalTable from './components/ApprovalTable.vue'
import ApprovalDetail from './components/ApprovalDetail.vue'
import ApplyDialog from './components/ApplyDialog.vue'
import LvSkeleton from '@/components/LvSkeleton'
import { listApprovals, getApprovalStats, listApprovalTypes } from '@/api/lvheng/approval'
import {
  STATUS_OPTIONS,
  BOX_OPTIONS,
  typesOfGroup,
  nodeCount,
  iconOf,
  readPrefs
} from './components/status'

/**
 * 业务 / 人事 / 财务审批的通用页面：
 * 顶部统计 + 该分组的可发起事项 + 审批单列表（可发起、可审批、可看详情）。
 * 由 Biz.vue / Hr.vue / Fin.vue 三个薄壳传入 groupCode 与文案。
 */
export default {
  name: 'LvApprovalGroupPage',
  components: { ApprovalTable, ApprovalDetail, ApplyDialog, LvSkeleton },
  props: {
    groupCode: {
      type: String,
      required: true
    },
    pageTitle: {
      type: String,
      required: true
    },
    enName: {
      type: String,
      default: ''
    },
    intro: {
      type: String,
      default: ''
    }
  },
  data () {
    return {
      stats: {},
      typesPayload: null,
      typesLoading: false,
      typesFailed: false,
      rows: [],
      total: 0,
      loading: false,
      keyword: '',
      box: 'todo',
      boxOptions: BOX_OPTIONS,
      query: {
        pageNum: 1,
        pageSize: 10,
        typeCode: '',
        status: ''
      },
      applyVisible: false,
      applyTypeCode: '',
      detailVisible: false,
      detailId: null,
      statusOptions: STATUS_OPTIONS
    }
  },
  computed: {
    types () {
      return typesOfGroup(this.typesPayload, this.groupCode)
    },
    hasFilters () {
      return !!(this.keyword || this.query.typeCode || this.query.status)
    },
    filteredRows () {
      const kw = String(this.keyword || '').trim().toLowerCase()
      if (!kw) {
        return this.rows
      }
      return this.rows.filter(function (row) {
        const text = [row.title, row.applicantName, row.typeName, row.summary, row.id]
          .filter(function (item) { return item !== null && item !== undefined })
          .join(' ')
          .toLowerCase()
        return text.indexOf(kw) > -1
      })
    }
  },
  created () {
    this.query.pageSize = Number(readPrefs().pageSize) || 10
    this.loadTypes()
    this.loadStats()
    this.reload()
  },
  methods: {
    onTypeRow(row) {
      if (!row || Number(row.enabled) === 0) return
      this.openApply(row.code)
    },
    nodeCount,
    iconOf,
    loadTypes () {
      this.typesLoading = true
      this.typesFailed = false
      listApprovalTypes().then((res) => {
        this.typesPayload = (res && res.data) || null
      }).catch(() => {
        this.typesPayload = null
        this.typesFailed = true
      }).finally(() => {
        this.typesLoading = false
      })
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
    clearFilters () {
      this.keyword = ''
      this.query.typeCode = ''
      this.query.status = ''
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
    openApply (typeCode) {
      this.applyTypeCode = typeCode || ''
      this.applyVisible = true
    },
    openDetail (row) {
      this.detailId = row.id
      this.detailVisible = true
    },
    onApplied (data) {
      this.$message({ message: '已提交，审批单号 #' + ((data && data.id) || '—'), type: 'success' })
      this.reload(1)
      this.loadStats()
    },
    quickApprove (row) {
      this.detailId = row.id
      this.detailVisible = true
    },
    quickReject (row) {
      this.detailId = row.id
      this.detailVisible = true
    },
    quickTransfer (row) {
      this.detailId = row.id
      this.detailVisible = true
    }
  }
}
</script>

<style lang="scss" scoped>
/* 窄屏时面板头允许换行，避免视角切换按钮把页面撑出横向滚动 */
.lv-panel-head {
  flex-wrap: wrap;
}

.lv-type-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 12px;
}

.lv-type-card {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 13px 15px;
  border: 1px solid var(--lv-line);
  border-radius: var(--lv-r-md);
  background: var(--lv-surface);
  text-align: left;
  cursor: pointer;
  font-family: inherit;
  transition: border-color var(--lv-dur-1) var(--lv-ease), box-shadow var(--lv-dur-1) var(--lv-ease), transform var(--lv-dur-1) var(--lv-ease);

  &:hover:not(:disabled) {
    border-color: var(--lv-seal-line);
    box-shadow: var(--lv-shadow-sm);
    transform: translateY(-1px);
  }

  &:focus-visible {
    outline: none;
    box-shadow: var(--lv-ring);
  }

  &:disabled {
    cursor: not-allowed;
    opacity: .55;
  }
}

.lv-type-icon {
  font-size: 17px;
  color: var(--lv-seal);
}

.lv-type-name {
  font-size: var(--lv-fs-body);
  font-weight: 600;
  color: var(--lv-ink);
}

.lv-type-meta {
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-4);
}

.lv-type-remark {
  margin-top: 2px;
  font-size: var(--lv-fs-meta);
  line-height: 1.55;
  color: var(--lv-ink-4);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.lv-filter-select {
  width: 124px;
}

.lv-filter-keyword {
  width: 200px;
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}
</style>
