<template>
  <div class="lv-page lv-approval-config">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">审批配置 <em>APPROVAL CONFIG</em></h2>
        <p class="lv-page-sub">全部审批类型、表单字段与流程节点一览。当前为只读视图：后端暂未开放类型与流程的维护接口。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-refresh" @click="load">刷新配置</el-button>
      </div>
    </div>

    <!-- 统计：类型与流程的四个口径 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">审批类型</div>
        <div class="lv-stat-value">{{ allTypes.length }}</div>
        <div class="lv-stat-foot">业务 / 人事 / 财务</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">已启用</div>
        <div class="lv-stat-value is-pass">{{ enabledCount }}</div>
        <div class="lv-stat-foot">可被发起，停用类型仍列在表里</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">内置类型</div>
        <div class="lv-stat-value">{{ builtinCount }}</div>
        <div class="lv-stat-foot">随系统出厂</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">流程节点合计</div>
        <div class="lv-stat-value">{{ nodeTotal }}</div>
        <div class="lv-stat-foot">全部类型的级数之和</div>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>类型与流程</h3>
          <span class="count">共 {{ filteredTypes.length }} 个</span>
        </div>
      </div>

      <div class="lv-tabs">
        <el-radio-group v-model="groupCode" size="small">
          <el-radio-button label="">全部</el-radio-button>
          <el-radio-button v-for="group in groupList" :key="group.code" :label="group.code">
            {{ group.name }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <div class="lv-toolbar lv-toolbar--inset">
        <el-input
          v-model="keyword"
          size="small"
          clearable
          prefix-icon="el-icon-search"
          placeholder="名称 / 编码 / 说明"
          class="lv-filter-keyword"
        />
        <span class="spacer" />
        <span class="lv-toolbar-meta">共 {{ filteredTypes.length }} 个类型 · 关键词只过滤当前页</span>
      </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading" type="table" :rows="8" :cols="5" />
        <template v-else>
          <el-alert
            v-if="error"
            :title="error"
            type="error"
            :closable="false"
            show-icon
            class="lv-page-alert"
          />
          <el-table :data="filteredTypes">
            <el-table-column type="expand">
              <template slot-scope="scope">
                <div class="lv-expand">
                  <div class="lv-expand-block">
                    <h5>表单字段（{{ formFields(scope.row).length }}）</h5>
                    <!-- 展开区是嵌套明细表，行高沿用全局舒适密度即可，不再单独设 size -->
                    <el-table v-if="formFields(scope.row).length" :data="formFields(scope.row)">
                      <el-table-column prop="key" label="键" width="140" />
                      <el-table-column prop="label" label="名称" width="150" />
                      <el-table-column label="类型" width="110">
                        <template slot-scope="inner">{{ fieldTypeLabel(inner.row.type) }}</template>
                      </el-table-column>
                      <el-table-column label="必填" width="70">
                        <template slot-scope="inner">{{ inner.row.required ? '是' : '否' }}</template>
                      </el-table-column>
                      <el-table-column label="可选值">
                        <template slot-scope="inner">
                          {{ (inner.row.options && inner.row.options.length) ? inner.row.options.join(' / ') : '—' }}
                        </template>
                      </el-table-column>
                    </el-table>
                    <div v-else class="lv-empty lv-empty--inline">
                      <div class="lv-empty-title">该类型未配置表单字段</div>
                      <div class="lv-empty-desc">发起这类审批时只会填标题与说明。</div>
                    </div>
                  </div>

                  <div class="lv-expand-block">
                    <h5>流程节点（{{ flowNodes(scope.row).length }}）</h5>
                    <div v-if="flowNodes(scope.row).length" class="lv-flow">
                      <div
                        v-for="node in flowNodes(scope.row)"
                        :key="node.seq"
                        class="lv-flow-node"
                      >
                        <span class="lv-flow-seq">{{ node.seq }}</span>
                        <div class="lv-flow-body">
                          <div class="lv-flow-name">
                            {{ node.name }}
                            <em v-if="node.mode === 'all'">会签</em>
                            <em v-else>或签</em>
                          </div>
                          <div class="lv-flow-meta">
                            <span>审批人：{{ approverLabel(node) }}</span>
                            <span v-if="node.deadlineHours">时限：{{ node.deadlineHours }} 小时</span>
                            <span v-if="node.condition" class="lv-flow-cond">条件：{{ node.condition }}</span>
                          </div>
                        </div>
                      </div>
                    </div>
                    <div v-else class="lv-empty lv-empty--inline">
                      <div class="lv-empty-title">该类型未配置流程节点</div>
                      <div class="lv-empty-desc">发起后不会产生审批节点，需先在库里补齐配置。</div>
                    </div>
                  </div>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="类型名称" min-width="220">
              <template slot-scope="scope">
                <div class="lv-type-cell">
                  <i :class="iconOf(scope.row)" class="lv-type-icon" />
                  <div class="lv-type-main">
                    <span class="lv-type-name">{{ scope.row.name }}</span>
                    <span class="lv-cell-sub lv-code">{{ scope.row.code }}</span>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="分组" width="120">
              <template slot-scope="scope">
                <span class="lv-pill lv-pill--info">{{ groupNameOf(scope.row.groupCode) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="字段" width="80" align="center" class-name="lv-num">
              <template slot-scope="scope">{{ formFields(scope.row).length }}</template>
            </el-table-column>
            <el-table-column label="审批级数" width="100" align="center" class-name="lv-num">
              <template slot-scope="scope">{{ flowNodes(scope.row).length }}</template>
            </el-table-column>
            <el-table-column label="属性" width="180">
              <template slot-scope="scope">
                <span class="lv-pill" :class="Number(scope.row.enabled) === 0 ? 'lv-pill--muted' : 'lv-pill--pass'">
                  {{ Number(scope.row.enabled) === 0 ? '已停用' : '已启用' }}
                </span>
                <span class="lv-pill" :class="Number(scope.row.builtin) === 1 ? 'lv-pill--info' : 'lv-pill--muted'">
                  {{ Number(scope.row.builtin) === 1 ? '内置' : '自定义' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="说明" min-width="200" show-overflow-tooltip>
              <template slot-scope="scope">{{ scope.row.remark || '—' }}</template>
            </el-table-column>

            <template slot="empty">
              <div class="lv-empty">
                <div class="lv-empty-mark">配</div>
                <div class="lv-empty-title">没有匹配的审批类型</div>
                <div class="lv-empty-desc">当前关键词或分组下没有类型，换个词，或清空筛选看全部。</div>
                <div class="lv-empty-actions">
                  <el-button size="small" type="primary" @click="clearFilters">清空筛选</el-button>
                </div>
              </div>
            </template>
          </el-table>
        </template>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          配置数据来自 GET /lv/approval/types；表 lv_approval_type 目前没有写接口，调整流程需改库或后续加维护接口。展开任意行可看该类型的表单字段与流程节点。
        </span>
      </div>
    </div>
  </div>
</template>

<script>
import LvSkeleton from '@/components/LvSkeleton'
import { listApprovalTypes } from '@/api/lvheng/approval'
import {
  GROUP_NAMES,
  FIELD_TYPES,
  flattenTypes,
  formFields,
  flowNodes,
  nodeCount,
  iconOf,
  tagStyle
} from './components/status'

/**
 * 审批配置（只读）：按分组查看每个审批类型的表单字段与流程节点。
 * 后端 LvApprovalController 只有 GET /types 与 /types/{code}，没有写入接口，
 * 页面因此不提供编辑能力，只把口径讲清楚（见文档偏差章节）。
 */
export default {
  name: 'LvApprovalConfig',
  components: { LvSkeleton },
  data () {
    return {
      loading: false,
      error: '',
      typesPayload: null,
      groupCode: '',
      keyword: ''
    }
  },
  computed: {
    allTypes () {
      return flattenTypes(this.typesPayload)
    },
    groupList () {
      const seen = []
      this.allTypes.forEach(function (type) {
        const code = type.groupCode || 'biz'
        if (!seen.some(function (item) { return item.code === code })) {
          seen.push({ code: code, name: type.groupName || GROUP_NAMES[code] || code })
        }
      })
      return seen
    },
    filteredTypes () {
      const groupCode = this.groupCode
      const kw = String(this.keyword || '').trim().toLowerCase()
      return this.allTypes.filter(function (type) {
        if (groupCode && (type.groupCode || 'biz') !== groupCode) {
          return false
        }
        if (!kw) {
          return true
        }
        const text = [type.name, type.code, type.remark].filter(function (item) {
          return item !== null && item !== undefined
        }).join(' ').toLowerCase()
        return text.indexOf(kw) > -1
      })
    },
    enabledCount () {
      return this.allTypes.filter(function (type) { return Number(type.enabled) !== 0 }).length
    },
    builtinCount () {
      return this.allTypes.filter(function (type) { return Number(type.builtin) === 1 }).length
    },
    nodeTotal () {
      return this.allTypes.reduce(function (sum, type) {
        return sum + nodeCount(type)
      }, 0)
    }
  },
  created () {
    this.load()
  },
  methods: {
    formFields,
    flowNodes,
    iconOf,
    tagStyle,
    groupNameOf (code) {
      return GROUP_NAMES[code] || code || '—'
    },
    fieldTypeLabel (type) {
      return FIELD_TYPES[type] || type || '文本'
    },
    approverLabel (node) {
      if (!node) {
        return '—'
      }
      if (node.approverType === 'deptLeader') {
        return '发起人部门负责人'
      }
      if (node.approverType === 'role') {
        return '角色：' + (node.approverValue || '—')
      }
      if (node.approverType === 'user') {
        return '指定人员：' + (node.approverValue || '—')
      }
      return (node.approverType || '—') + (node.approverValue ? '：' + node.approverValue : '')
    },
    clearFilters () {
      this.groupCode = ''
      this.keyword = ''
    },
    load () {
      this.loading = true
      this.error = ''
      listApprovalTypes().then((res) => {
        this.typesPayload = (res && res.data) || null
      }).catch(() => {
        this.typesPayload = null
        this.error = '审批类型加载失败，请确认已登录且有审批权限'
      }).finally(() => {
        this.loading = false
      })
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

.lv-filter-keyword {
  width: 200px;
}

.lv-page-alert {
  margin-bottom: 12px;
}

.lv-type-cell {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
}

.lv-type-main {
  min-width: 0;
}

.lv-type-icon {
  margin-top: 2px;
  font-size: 15px;
  color: var(--lv-seal);
}

.lv-type-name {
  display: block;
  font-size: var(--lv-fs-body);
  color: var(--lv-ink);
}

.lv-code {
  font-variant-numeric: tabular-nums;
  letter-spacing: .02em;
}

.lv-expand {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr);
  gap: 16px;
  padding: 10px 14px 14px;
  background: var(--lv-surface-2);
}

.lv-expand-block {
  min-width: 0;

  h5 {
    margin: 0 0 8px;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-meta);
    font-weight: 600;
    color: var(--lv-ink);
  }
}

.lv-flow {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.lv-flow-node {
  display: flex;
  gap: 8px;
  padding: 8px 10px;
  border: 1px solid var(--lv-line-2);
  border-radius: var(--lv-r-xs);
  background: var(--lv-surface);
}

.lv-flow-seq {
  flex: none;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--lv-seal-soft);
  color: var(--lv-seal);
  font-size: var(--lv-fs-meta);
  line-height: 20px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.lv-flow-body {
  min-width: 0;
}

.lv-flow-name {
  font-size: var(--lv-fs-body);
  font-weight: 600;
  color: var(--lv-ink);

  em {
    margin-left: 6px;
    padding: 1px 6px;
    border: 1px solid var(--lv-line);
    border-radius: 999px;
    font-style: normal;
    font-size: 10.5px;
    font-weight: 400;
    color: var(--lv-ink-3);
  }
}

.lv-flow-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 3px;
  font-size: var(--lv-fs-meta);
  color: var(--lv-ink-3);

  .lv-flow-cond {
    color: var(--lv-mid);
  }
}

/* 展开区里的空状态：不占整屏高度 */
.lv-empty--inline {
  padding: 14px 8px;
  align-items: flex-start;
  text-align: left;
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}

@media (max-width: 900px) {
  .lv-expand {
    grid-template-columns: 1fr;
  }
}
</style>
