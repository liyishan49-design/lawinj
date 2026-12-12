<template>
  <div class="lv-page lv-history-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          历史记录
          <em>WORK LOG</em>
        </h2>
        <p class="lv-page-sub">
          合同审查、类案检索、文书撰写与法条核对的全部工作留痕，可按模块筛选、检索、备份与还原。
        </p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-stat-chip">记录总数 <b>{{ total }}</b> 条</span>
        <span class="lv-stat-chip">当前 <b>{{ currentModuleLabel }}</b></span>
        <!-- 导出/导入/清空统一放进列表上方的 .lv-toolbar，页头只留刷新（主操作 ≤2） -->
        <el-button size="small" type="primary" icon="el-icon-refresh" :loading="loading" @click="getList">刷新</el-button>
        <input ref="fileInput" type="file" accept=".json,application/json" class="lv-file-input" @change="onFileChange" />
      </div>
    </div>

    <!-- 四张主指标 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">记录总数</div>
        <div class="lv-stat-value">{{ total }}</div>
        <div class="lv-stat-foot">条 · 全部模块按时间倒序</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">本页记录</div>
        <div class="lv-stat-value">{{ list.length }}</div>
        <div class="lv-stat-foot">条 · 第 {{ query.pageNum }} 页</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">总页数</div>
        <div class="lv-stat-value">{{ pages }}</div>
        <div class="lv-stat-foot">页 · 每页 {{ query.pageSize }} 条</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">模块种类</div>
        <div class="lv-stat-value">{{ modules.length }}</div>
        <div class="lv-stat-foot">类 · 点下方标签切换</div>
      </div>
    </div>

    <!-- 模块筛选 + 工具栏 + 按天卡片流 -->
    <section class="lv-panel lv-history-main">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>工作留痕</h3>
          <span class="count">{{ currentModuleLabel }} · 共 {{ total }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <span class="lv-toolbar-meta">按时间倒序 · 今天 / 昨天 / 更早</span>
        </div>
      </div>

      <!-- 模块筛选：胶囊标签行 -->
      <div class="lv-tabs lv-module-tabs">
        <button
          v-for="item in modules"
          :key="item.value || 'all'"
          type="button"
          class="lv-module-item lv-pill"
          :class="[modulePill(item.value), { 'is-active': query.module === item.value }]"
          @click="selectModule(item.value)"
        >
          <i :class="item.icon" class="lv-module-icon" />
          <span class="lv-module-label">{{ item.label }}</span>
        </button>
      </div>

      <!-- 工具栏：搜索 + 备份 -->
      <div class="lv-toolbar lv-toolbar--inset">
        <el-input
          v-model="query.q"
          size="small"
          clearable
          placeholder="搜索标题或内容"
          class="lv-history-search"
          @keyup.enter.native="handleQuery"
          @clear="handleQuery"
        >
          <i slot="prefix" class="el-icon-search" />
        </el-input>
        <el-button size="small" icon="el-icon-search" @click="handleQuery">搜索</el-button>
        <span class="spacer" />
        <span class="lv-toolbar-meta">{{ currentModuleLabel }} · 共 {{ total }} 条</span>
        <el-button size="small" icon="el-icon-download" :loading="exporting" @click="handleExport">导出</el-button>
        <el-button size="small" icon="el-icon-upload2" :loading="importing" @click="triggerImport">导入</el-button>
        <el-button size="small" type="danger" plain icon="el-icon-delete" @click="handleClear">清空</el-button>
      </div>

      <div class="lv-panel-body lv-history-body-inner">
        <!-- 加载中：骨架屏 -->
        <lv-skeleton v-if="loading" type="cards" :count="4" />

        <!-- 错误态 -->
        <div v-else-if="listError" class="lv-state">
          <el-alert title="记录加载失败" type="error" :closable="false" show-icon :description="listError" />
          <el-button size="small" class="lv-state-btn" @click="getList">重试</el-button>
        </div>

        <!-- 空态 -->
        <div v-else-if="groups.length === 0" class="lv-empty">
          <div class="lv-empty-mark">痕</div>
          <div class="lv-empty-title">{{ emptyText }}</div>
          <div class="lv-empty-desc">
            每一次审查、检索与撰写都会自动留痕在这里；先去做一件工作，回来就能看到。
          </div>
          <div class="lv-empty-actions">
            <el-button v-if="query.q || query.module" size="small" @click="clearFilter">清除筛选</el-button>
            <el-button size="small" type="primary" plain @click="goReview">去审查合同</el-button>
          </div>
        </div>

        <!-- 高密度列表：不再按天做卡片分组，一屏看更多留痕 -->
        <el-table
          v-if="flatRecords.length"
          :data="flatRecords"
          size="mini"
          class="lv-dense-table lv-history-table"
          @row-click="openDetail"
        >
          <el-table-column label="模块" width="96">
            <template slot-scope="sc">
              <span class="lv-pill" :class="modulePill(sc.row.module)">{{ moduleLabel(sc.row.module) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="标题" min-width="220" show-overflow-tooltip>
            <template slot-scope="sc">{{ sc.row.title || '未命名记录' }}</template>
          </el-table-column>
          <el-table-column label="摘要" min-width="320" show-overflow-tooltip>
            <template slot-scope="sc">
              <span :class="{ 'lv-muted': !sc.row.summary }">{{ sc.row.summary || '（无摘要）' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="时间" width="150">
            <template slot-scope="sc">
              <span class="lv-tabular">{{ fmtTime(sc.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="104" align="right">
            <template slot-scope="sc">
              <button type="button" class="lv-link-btn" @click.stop="openDetail(sc.row)">查看</button>
              <button type="button" class="lv-link-btn lv-danger" @click.stop="handleDelete(sc.row)">删除</button>
            </template>
          </el-table-column>
        </el-table>
        <div v-else class="lv-empty">
          <div class="lv-empty-mark">记</div>
          <div class="lv-empty-title">暂无工作留痕</div>
          <div class="lv-empty-desc">合同审查、类案检索、文书撰写与法条核对的操作会自动记录在这里。</div>
        </div>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">第 {{ query.pageNum }} / {{ pages }} 页 · 每页 {{ query.pageSize }} 条</span>
        <el-pagination
          background
          :current-page="query.pageNum"
          :page-size="query.pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="onSizeChange"
          @current-change="onPageChange"
        />
      </div>
    </section>

    <!-- 详情抽屉 -->
    <el-drawer :visible.sync="drawerVisible" size="600px" :with-header="false" append-to-body custom-class="lv-history-drawer">
      <div class="lv-drawer">
        <lv-skeleton v-if="detailLoading" type="text" :rows="6" />
        <template v-else-if="detail.id">
          <div class="lv-drawer-head">
            <div class="lv-drawer-title-wrap">
              <div class="lv-drawer-tags">
                <span class="lv-pill" :class="modulePill(detail.module)">{{ moduleLabel(detail.module) }}</span>
                <span class="lv-drawer-time lv-tabular">{{ fmtTime(detail.createTime) }}</span>
              </div>
              <h3 class="lv-drawer-title">{{ detail.title || '未命名记录' }}</h3>
              <div v-if="detail.summary" class="lv-drawer-summary">{{ detail.summary }}</div>
            </div>
            <button type="button" class="lv-drawer-close" @click="drawerVisible = false">
              <i class="el-icon-close" />
            </button>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-drawer-section-head">
              <h4>记录内容</h4>
              <span class="lv-section-ops">
                <el-button type="text" size="mini" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
                <el-button type="text" size="mini" icon="el-icon-document-copy" @click="copyContent">复制内容</el-button>
              </span>
            </div>
            <el-input v-if="detail.content" v-model="detailEdit" type="textarea" :rows="14" data-lv-editable class="lv-content-edit" placeholder="可直接编辑，编辑后可复制或继续查答复" />
            <div v-else class="lv-drawer-empty">该记录没有正文内容</div>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-drawer-section-head">
              <h4>
                输入快照
                <em>INPUT SNAPSHOT</em>
              </h4>
              <el-button type="text" size="mini" icon="el-icon-document-copy" @click="copySnapshot">复制 JSON</el-button>
            </div>
            <div v-if="snapshotText" class="lv-snapshot">
              <pre>{{ snapshotText }}</pre>
            </div>
            <div v-else class="lv-drawer-empty">该记录没有输入快照</div>
          </div>

          <div class="lv-drawer-foot">
            <el-button size="small" @click="drawerVisible = false">关 闭</el-button>
            <el-button size="small" type="danger" plain icon="el-icon-delete" @click="handleDelete(detail)">删除记录</el-button>
          </div>
        </template>
        <div v-else class="lv-drawer-loading">该记录已不存在，请刷新列表后再试</div>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { saveAs } from 'file-saver'
import { listHistory, getHistory, delHistory, clearHistory, importHistory, exportHistory } from '@/api/lvheng/history'
import { copyText } from '@/lvheng/utils'
import LvSkeleton from '@/components/LvSkeleton'
import { openKbWithContext } from '@/lvheng/workbench/kb-open'
import editableMixin from '@/lvheng/workbench/editable'

/** 模块字典：value 为后端存储值 */
const MODULES = [
  { value: '', label: '全部记录', icon: 'el-icon-files' },
  { value: 'review', label: '合同审查', icon: 'el-icon-document-checked' },
  { value: 'caselaw', label: '类案检索', icon: 'el-icon-search' },
  { value: 'draft', label: '文书撰写', icon: 'el-icon-edit-outline' },
  { value: 'statute', label: '法条核对', icon: 'el-icon-reading' }
]

/** 后端可能出现的其它 module 值 → 中文（徽标兜底） */
const MODULE_FALLBACK = {
  misc: '其他',
  contract: '合同审查',
  law: '法条核对',
  document: '文书撰写'
}

/** 模块名转合法的 CSS 类后缀 */
function moduleKey(value) {
  const key = String(value || '').toLowerCase().replace(/[^a-z0-9_-]/g, '')
  return key || 'misc'
}

/** 后端日期（yyyy-MM-dd HH:mm:ss / ISO）→ 展示用 */
function parseDate(value) {
  if (!value) return null
  const text = String(value)
  if (/^\d{4}-\d{2}-\d{2}[ T]/.test(text)) {
    return new Date(
      Number(text.slice(0, 4)),
      Number(text.slice(5, 7)) - 1,
      Number(text.slice(8, 10)),
      Number(text.slice(11, 13) || 0),
      Number(text.slice(14, 16) || 0),
      Number(text.slice(17, 19) || 0)
    )
  }
  const date = new Date(text)
  return isNaN(date.getTime()) ? null : date
}

function pad(num) {
  return num < 10 ? '0' + num : String(num)
}

function dateKey(value) {
  const date = parseDate(value)
  if (!date) return ''
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
}

/** 今天 / 昨天 / 更早 */
function dayGroupOf(value) {
  const date = parseDate(value)
  if (!date) return 'earlier'
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const target = new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()
  const diff = Math.round((today - target) / 86400000)
  if (diff <= 0) return 'today'
  if (diff === 1) return 'yesterday'
  return 'earlier'
}

export default {
  mixins: [editableMixin],
  name: 'LvHistoryList',
  components: { LvSkeleton },
  data() {
    return {
      modules: MODULES,

      // 列表
      list: [],
      total: 0,
      pages: 1,
      loading: false,
      listError: '',
      query: { pageNum: 1, pageSize: 10, module: '', q: '' },
      detailEdit: '',

      // 详情
      drawerVisible: false,
      detailLoading: false,
      detail: {},
      snapshotText: '',

      // 备份
      exporting: false,
      importing: false
    }
  },
  computed: {
    /** 列表化：按天分组的数据拍平成一维表数据（阶段 3） */
    flatRecords() {
      const rows = []
      ;(this.groups || []).forEach((g) => {
        ;(g.items || []).forEach((it) => rows.push(it))
      })
      return rows
    },

    currentModuleLabel() {
      const hit = MODULES.filter((item) => item.value === this.query.module)[0]
      return hit ? hit.label : '全部记录'
    },
    emptyText() {
      if (this.query.q) return '没有匹配「' + this.query.q + '」的记录'
      if (this.query.module) return '「' + this.currentModuleLabel + '」暂无记录'
      return '还没有任何工作记录'
    },
    /** 按天分组：今天 / 昨天 / 更早 */
    groups() {
      const bucket = { today: [], yesterday: [], earlier: [] }
      this.list.forEach((item) => {
        bucket[dayGroupOf(item.createTime)].push(item)
      })
      const defs = [
        { key: 'today', title: '今天' },
        { key: 'yesterday', title: '昨天' },
        { key: 'earlier', title: '更早' }
      ]
      const result = []
      defs.forEach((def) => {
        const items = bucket[def.key]
        if (!items.length) return
        const last = items[items.length - 1]
        result.push({
          key: def.key,
          title: def.title,
          date: def.key === 'earlier' ? '… ' + dateKey(last.createTime) : dateKey(items[0].createTime),
          items: items
        })
      })
      return result
    }
  },
  created() {
    this.getList()
  },
  methods: {
    askKb() {
      openKbWithContext('历史文书')
    },
    /* ---------------- 字典 ---------------- */
    moduleKey,
    moduleLabel(value) {
      const key = String(value || '')
      const hit = MODULES.filter((item) => item.value && item.value === key)[0]
      if (hit) return hit.label
      return MODULE_FALLBACK[key] || key || '未分类'
    },
    /** 模块 → 公共胶囊语义色（review 朱红 / case 蓝 / caselaw 绿 / draft 橙 / statute 灰 / 全部 灰） */
    modulePill(value) {
      const key = moduleKey(value)
      if (key === 'review' || key === 'contract') return 'lv-pill--seal'
      if (key === 'case' || key === 'analysis') return 'lv-pill--info'
      if (key === 'caselaw') return 'lv-pill--pass'
      if (key === 'draft' || key === 'document') return 'lv-pill--mid'
      if (key === 'statute' || key === 'law') return 'lv-pill--low'
      return 'lv-pill--muted'
    },
    /** 空态「清除筛选」：清掉关键词与模块，回到全部记录 */
    clearFilter() {
      this.query.q = ''
      this.query.module = ''
      this.query.pageNum = 1
      this.getList()
    },
    goReview() {
      this.$router.push('/lv/contract/review')
    },
    fmtTime(value) {
      const date = parseDate(value)
      if (!date) return '—'
      const now = new Date()
      const sameDay = date.getFullYear() === now.getFullYear() && date.getMonth() === now.getMonth() && date.getDate() === now.getDate()
      const time = pad(date.getHours()) + ':' + pad(date.getMinutes())
      if (sameDay) return time
      return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate()) + ' ' + time
    },

    /* ---------------- 列表 ---------------- */
    getList() {
      this.loading = true
      this.listError = ''
      const params = { pageNum: this.query.pageNum, pageSize: this.query.pageSize }
      if (this.query.module) params.module = this.query.module
      if (this.query.q && this.query.q.trim()) params.q = this.query.q.trim()

      listHistory(params).then((res) => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.pages = Math.max(1, Math.ceil(this.total / this.query.pageSize))
      }).catch((err) => {
        this.list = []
        this.total = 0
        this.pages = 1
        this.listError = (err && err.message) || '记录加载失败'
      }).finally(() => {
        this.loading = false
      })
    },
    selectModule(value) {
      if (this.query.module === value) return
      this.query.module = value
      this.query.pageNum = 1
      this.getList()
    },
    handleQuery() {
      this.query.pageNum = 1
      this.getList()
    },
    onPageChange(page) {
      this.query.pageNum = page
      this.getList()
    },
    onSizeChange(size) {
      this.query.pageSize = size
      this.query.pageNum = 1
      this.getList()
    },

    /* ---------------- 详情 ---------------- */
    openDetail(item) {
      if (!item || !item.id) return
      this.drawerVisible = true
      this.detailLoading = true
      this.detail = {}
      this.detailEdit = ''
      this.snapshotText = ''
      getHistory(item.id).then((res) => {
        const data = (res && res.data) || {}
        this.detail = data
        this.detailEdit = data.content || ''
        const snapshot = res.inputSnapshot
        if (snapshot !== null && snapshot !== undefined) {
          this.snapshotText = this.prettyJson(snapshot)
        } else if (data.input) {
          // 兼容后端未解析出对象时，直接格式化原始文本
          this.snapshotText = this.prettyJson(data.input)
        } else {
          this.snapshotText = ''
        }
      }).catch((err) => {
        this.detail = {}
        this.$message.error((err && err.message) || '记录详情加载失败')
      }).finally(() => {
        this.detailLoading = false
      })
    },
    prettyJson(value) {
      if (value === null || value === undefined || value === '') return ''
      if (typeof value === 'string') {
        const text = value.trim()
        if (!text) return ''
        try {
          return JSON.stringify(JSON.parse(text), null, 2)
        } catch (e) {
          return text
        }
      }
      try {
        return JSON.stringify(value, null, 2)
      } catch (e) {
        return String(value)
      }
    },
    copyContent() {
      copyText(this.detailEdit || this.detail.content || '').then((ok) => {
        this.$message[ok ? 'success' : 'error'](ok ? '内容已复制' : '复制失败，请手动选择文本')
      })
    },
    copySnapshot() {
      copyText(this.snapshotText || '').then((ok) => {
        this.$message[ok ? 'success' : 'error'](ok ? '快照 JSON 已复制' : '复制失败，请手动选择文本')
      })
    },

    /* ---------------- 删除 ---------------- */
    handleDelete(item) {
      if (!item || !item.id) return
      this.$confirm('确认删除记录「' + (item.title || '未命名记录') + '」？该操作不可恢复。', '删除记录', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return delHistory(item.id)
      }).then(() => {
        this.$message.success('记录已删除')
        if (this.drawerVisible && this.detail.id === item.id) this.drawerVisible = false
        if (this.list.length === 1 && this.query.pageNum > 1) this.query.pageNum -= 1
        this.getList()
      }).catch(() => {
        // 取消或接口失败（失败已由拦截器提示）
      })
    },

    /* ---------------- 导出 / 导入 / 清空 ---------------- */
    handleExport() {
      this.exporting = true
      exportHistory().then((res) => {
        // 后端返回 AjaxResult.success(list)，即 { code, msg, data: [...] }；同时兼容裸数组
        let rows = []
        if (Array.isArray(res)) rows = res
        else if (res && Array.isArray(res.data)) rows = res.data
        if (!rows.length) {
          this.$message.warning('暂无可导出的记录')
          return
        }
        const now = new Date()
        const stamp = '' + now.getFullYear() + pad(now.getMonth() + 1) + pad(now.getDate())
        const blob = new Blob([JSON.stringify(rows, null, 2)], { type: 'application/json;charset=utf-8' })
        saveAs(blob, '历史记录备份-' + stamp + '.json')
        this.$message.success('已导出 ' + rows.length + ' 条记录')
      }).catch((err) => {
        this.$message.error((err && err.message) || '导出失败')
      }).finally(() => {
        this.exporting = false
      })
    },
    triggerImport() {
      const input = this.$refs.fileInput
      if (!input) return
      input.value = ''
      input.click()
    },
    onFileChange(event) {
      const files = (event.target && event.target.files) || []
      if (!files.length) return
      const file = files[0]
      const reader = new FileReader()
      reader.onload = (e) => {
        let rows = null
        try {
          rows = JSON.parse(String(e.target.result || ''))
        } catch (err) {
          this.$message.error('文件不是合法的 JSON，无法导入')
          return
        }
        if (!Array.isArray(rows)) {
          if (rows && Array.isArray(rows.data)) rows = rows.data
          else {
            this.$message.error('备份文件格式不正确：应为记录数组')
            return
          }
        }
        if (!rows.length) {
          this.$message.warning('备份文件里没有记录')
          return
        }
        this.$confirm('即将导入「' + file.name + '」中的 ' + rows.length + ' 条记录（追加，不会覆盖现有记录），是否继续？', '导入备份', {
          confirmButtonText: '开始导入',
          cancelButtonText: '取消',
          type: 'info'
        }).then(() => {
          this.importing = true
          return importHistory(rows)
        }).then((res) => {
          this.$message.success((res && res.msg) || '导入完成')
          this.query.pageNum = 1
          this.getList()
        }).catch(() => {
          // 取消或接口失败（失败已由拦截器提示）
        }).finally(() => {
          this.importing = false
        })
      }
      reader.onerror = () => {
        this.$message.error('文件读取失败')
      }
      reader.readAsText(file, 'utf-8')
    },
    handleClear() {
      const moduleValue = this.query.module
      const label = this.currentModuleLabel
      const tip = moduleValue
        ? '确认清空「' + label + '」模块的全部记录？该操作不可恢复。'
        : '当前选中「全部记录」，将清空本人所有模块的记录，确认继续？该操作不可恢复。'
      this.$confirm(tip, '清空记录', {
        confirmButtonText: '确认清空',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return clearHistory(moduleValue)
      }).then((res) => {
        this.$message.success((res && res.msg) || '已清空')
        this.query.pageNum = 1
        this.getList()
      }).catch(() => {
        // 取消或接口失败（失败已由拦截器提示）
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-history-page {
  .lv-head-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  .lv-file-input {
    display: none;
  }

  /* ---------- 模块筛选：面板顶部的胶囊标签行 ---------- */
  .lv-module-tabs {
    align-items: center;
    padding-bottom: 10px;
  }

  .lv-module-item {
    /* theme 的 .lv-pill 是内联小标签，这里覆盖成可点的筛选项 */
    width: auto;
    height: auto;
    min-height: 30px;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 5px 13px;
    font-size: var(--lv-fs-body);
    line-height: 1.4;
    text-align: left;
    cursor: pointer;
    border-radius: 999px;
    transition: background var(--lv-dur-1) var(--lv-ease), color var(--lv-dur-1) var(--lv-ease),
      box-shadow var(--lv-dur-1) var(--lv-ease);

    &:hover {
      box-shadow: var(--lv-shadow-xs);
    }

    &.is-active {
      font-weight: 600;
      box-shadow: inset 0 0 0 1px var(--lv-seal-line), var(--lv-shadow-xs);
    }
  }

  .lv-module-icon {
    font-size: 13px;
    opacity: .85;
  }

  .lv-module-label {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .lv-foot-hint {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  /* ---------- 工具栏 + 按天分组卡片流 ---------- */
  .lv-history-main {
    min-width: 0;
  }

  .lv-history-search {
    width: 240px;
  }

  .lv-history-body-inner {
    min-height: 260px;
  }

  /* 列表骨架屏与卡片对齐 */
  ::v-deep .lv-skel-cards {
    padding: 4px 0;
  }

  .lv-state {
    padding: 44px 0;
    text-align: center;
  }

  .lv-state-btn {
    margin-top: 12px;
  }

  /* 空态：面板里收窄留白，别撑出一大片空白 */
  .lv-empty {
    padding: 48px 16px;
  }

  .lv-day-group {
    padding: 4px 0 12px;

    & + .lv-day-group {
      border-top: 1px dashed var(--lv-line-2);
      padding-top: 16px;
    }
  }

  .lv-day-head {
    display: flex;
    align-items: baseline;
    gap: 9px;
    margin-bottom: 8px;
  }

  .lv-day-title {
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-body);
    font-weight: 600;
    letter-spacing: .02em;
    color: var(--lv-ink);
  }

  .lv-day-date {
    font-size: 11.5px;
    color: var(--lv-ink-4);
    font-variant-numeric: tabular-nums;
  }

  .lv-day-count {
    margin-left: auto;
    font-size: 11.5px;
    color: var(--lv-ink-4);
    font-variant-numeric: tabular-nums;
  }

  .lv-record-list {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  /* 卡片流：hover 轻微上浮，像可以拿起来的一张卡 */
  .lv-record {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
    padding: 12px 16px;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface);
    cursor: pointer;
    transition: border-color var(--lv-dur-1) var(--lv-ease), box-shadow var(--lv-dur-2) var(--lv-ease),
      transform var(--lv-dur-2) var(--lv-ease), background var(--lv-dur-1) var(--lv-ease);

    &:hover {
      border-color: var(--lv-seal-line);
      background: var(--lv-surface-2);
      box-shadow: var(--lv-shadow-sm);
      transform: translateY(-2px);

      .lv-record-title {
        color: var(--lv-seal);
      }
    }
  }

  .lv-record-main {
    min-width: 0;
    flex: 1;
  }

  .lv-record-title-row {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
  }

  .lv-record-title {
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-lead);
    font-weight: 600;
    color: var(--lv-ink);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    transition: color var(--lv-dur-1) var(--lv-ease);
  }

  .lv-record-summary {
    margin-top: 5px;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-3);
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  .lv-record-side {
    flex: none;
    display: flex;
    flex-direction: column;
    align-items: flex-end;
    gap: 6px;
  }

  .lv-record-time {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-record-actions {
    display: flex;
    gap: 2px;
    opacity: .55;
    transition: opacity var(--lv-dur-1) var(--lv-ease);
  }

  .lv-record:hover .lv-record-actions {
    opacity: 1;
  }

  .lv-danger {
    color: var(--lv-high);
  }

  /* 记录/抽屉里的模块胶囊：比 theme 的内联标签再紧凑一点 */
  .lv-record .lv-pill,
  .lv-drawer-tags .lv-pill {
    flex: none;
    font-size: 11px;
    padding: 1px 8px;
    letter-spacing: .02em;
  }

  /* ---------- 抽屉 ---------- */
  .lv-drawer {
    padding: 20px 22px 24px;
    min-height: 100%;
    display: flex;
    flex-direction: column;
  }

  .lv-drawer-loading {
    padding: 40px 0;
    text-align: center;
    color: var(--lv-ink-4);
    font-size: 12.5px;
  }

  .lv-drawer-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 12px;
    padding-bottom: 14px;
    border-bottom: 1px solid var(--lv-line-2);
  }

  .lv-drawer-title-wrap {
    min-width: 0;
  }

  .lv-drawer-tags {
    display: flex;
    align-items: center;
    gap: 9px;
    margin-bottom: 8px;
  }

  .lv-drawer-time {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }

  .lv-drawer-title {
    margin: 0;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    font-weight: 600;
    color: var(--lv-ink);
    line-height: 1.45;
    word-break: break-word;
  }

  .lv-drawer-summary {
    margin-top: 7px;
    font-size: 12.5px;
    line-height: 1.7;
    color: var(--lv-ink-3);
  }

  .lv-drawer-close {
    flex: none;
    border: 0;
    background: transparent;
    color: var(--lv-ink-4);
    font-size: 16px;
    cursor: pointer;
    padding: 4px;
    border-radius: var(--lv-r-xs);

    &:hover {
      background: var(--lv-surface-3);
      color: var(--lv-ink-2);
    }
  }

  .lv-drawer-section {
    padding: 14px 0 6px;
    border-bottom: 1px solid var(--lv-line-2);
  }

  .lv-drawer-section-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 9px;

    h4 {
      margin: 0;
      font-family: var(--lv-serif);
      font-size: 14px;
      font-weight: 600;
      color: var(--lv-ink);
      display: flex;
      align-items: baseline;
      gap: 8px;

      em {
        font-family: var(--lv-sans);
        font-style: normal;
        font-size: 10px;
        letter-spacing: .12em;
        color: var(--lv-ink-4);
      }
    }
  }

  .lv-drawer-empty {
    font-size: 12px;
    color: var(--lv-ink-4);
    line-height: 1.8;
    padding: 2px 0 10px;
  }

  .lv-content-body {
    font-size: var(--lv-fs-body);
    line-height: 1.95;
    color: var(--lv-ink-2);
    white-space: pre-wrap;
    word-break: break-word;
    padding: 2px 0 12px;
  }

  .lv-snapshot {
    max-height: 320px;
    overflow: auto;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface-2);
    margin-bottom: 12px;

    pre {
      margin: 0;
      padding: 12px 14px;
      font-family: var(--lv-mono);
      font-size: 11.5px;
      line-height: 1.7;
      color: var(--lv-ink-2);
      white-space: pre-wrap;
      word-break: break-word;
    }
  }

  .lv-drawer-foot {
    margin-top: auto;
    padding-top: 16px;
    display: flex;
    justify-content: flex-end;
    gap: 10px;
  }
}

/* 窄屏：标签行自动换行，搜索框占满 */
@media (max-width: 1100px) {
  .lv-history-page {
    .lv-module-tabs {
      padding-bottom: 8px;
    }

    .lv-history-search {
      width: 100%;
    }
  }
}
</style>

<style lang="scss">
/* 抽屉挂在 body 上，需非 scoped 样式 */
.lv-history-drawer.el-drawer {
  .el-drawer__body {
    overflow: auto;
    background: var(--lv-surface);
  }
}
</style>
