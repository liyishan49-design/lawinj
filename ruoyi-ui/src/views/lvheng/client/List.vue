<template>
  <div class="lv-page lv-client-page">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">客户档案 <em>CLIENTS</em></h2>
        <p class="lv-page-sub">
          统一沉淀委托人与潜在客户：分组看等级、按类型筛选、一键查看该客户名下的关联案件。
        </p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" type="primary" icon="el-icon-plus" @click="openCreate">新建客户</el-button>
      </div>
    </div>

    <!-- 统计 -->
    <lv-skeleton v-if="statsLoading" type="cards" :count="4" />
    <div v-else class="lv-stat-row lv-stat-row--n4">
      <div v-for="card in statCards" :key="card.key" class="lv-stat">
        <div class="lv-stat-label">{{ card.label }}</div>
        <div class="lv-stat-value lv-num">{{ card.value }}</div>
        <div class="lv-stat-foot">{{ card.hint }}</div>
      </div>
    </div>

    <!-- 列表 -->
    <div class="lv-panel lv-table-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>客户列表</h3>
          <span class="count">{{ total }} 位</span>
        </div>
        <div class="lv-panel-tools">
          <span v-if="listError" class="lv-list-error">{{ listError }}</span>
          <span v-else class="lv-toolbar-meta">点击客户名称查看档案与关联案件</span>
        </div>
      </div>

      <div class="lv-toolbar lv-toolbar--inset">
        <el-input
          v-model="query.keyword"
          size="small"
          clearable
          placeholder="客户名称 / 简称 / 联系人 / 电话"
          class="lv-toolbar-input"
          @keyup.enter.native="handleQuery"
          @clear="handleQuery"
        >
          <i slot="prefix" class="el-icon-search" />
        </el-input>
        <el-select v-model="query.clientType" size="small" clearable placeholder="全部类型" class="lv-toolbar-select" @change="handleQuery">
          <el-option v-for="item in clientTypes" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="query.level" size="small" clearable placeholder="全部等级" class="lv-toolbar-select" @change="handleQuery">
          <el-option v-for="item in levels" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="query.status" size="small" clearable placeholder="全部状态" class="lv-toolbar-select" @change="handleQuery">
          <el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <span class="spacer" />
        <span class="lv-toolbar-meta">{{ hasFilter ? '已按条件筛选' : '全部客户' }}</span>
        <el-button size="small" type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button size="small" icon="el-icon-refresh-left" @click="resetQuery">重置</el-button>
      </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading && !list.length" type="table" :rows="8" :cols="9" />
        <el-table v-else :data="list" class="lv-client-table">
          <el-table-column label="客户名称" min-width="240" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <button type="button" class="lv-client-name" @click="openView(row.id)">{{ row.name }}</button>
              <span v-if="row.shortName" class="lv-cell-sub">{{ row.shortName }}</span>
              <span v-if="tagList(row.tags).length" class="lv-name-tags">
                <span v-for="tag in tagList(row.tags).slice(0, 3)" :key="tag" class="lv-mini-tag">{{ tag }}</span>
                <span v-if="tagList(row.tags).length > 3" class="lv-mini-tag is-more">+{{ tagList(row.tags).length - 3 }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="100">
            <template slot-scope="{ row }">
              <span class="lv-pill lv-pill--muted">{{ typeLabel(row.clientType) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="等级" width="82">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="levelClass(row.level)">{{ levelLabel(row.level) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="联系人" min-width="140">
            <template slot-scope="{ row }">
              <span class="lv-contact-name">{{ row.contact || '—' }}</span>
              <span v-if="row.phone" class="lv-cell-sub">{{ row.phone }}</span>
            </template>
          </el-table-column>
          <el-table-column label="承办律师" width="100" show-overflow-tooltip>
            <template slot-scope="{ row }">
              <span>{{ row.ownerName || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="关联案件" width="98" align="right">
            <template slot-scope="{ row }">
              <button
                v-if="row.caseCount > 0"
                type="button"
                class="lv-case-count lv-num"
                title="查看该客户的关联案件"
                @click="openView(row.id)"
              >
                {{ row.caseCount }}
                <i class="el-icon-arrow-right" />
              </button>
              <span v-else class="lv-num lv-muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="94">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="statusPill(row.status)">{{ statusLabel(row.status) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="148">
            <template slot-scope="{ row }">
              <span class="lv-num">{{ fmtTime(row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="132" fixed="right">
            <template slot-scope="{ row }">
              <el-button type="text" size="small" @click="openView(row.id)">查看</el-button>
              <el-button type="text" size="small" @click="openEdit(row.id)">编辑</el-button>
              <el-button type="text" size="small" class="lv-danger-text" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>

          <div slot="empty" class="lv-table-empty">
            <div v-if="listError" class="lv-empty">
              <span class="lv-empty-mark">!</span>
              <div class="lv-empty-title">客户列表加载失败</div>
              <div class="lv-empty-desc">{{ listError }}</div>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" icon="el-icon-refresh" @click="getList">重试</el-button>
              </div>
            </div>
            <div v-else class="lv-empty">
              <span class="lv-empty-mark">客</span>
              <div class="lv-empty-title">{{ emptyText }}</div>
              <div class="lv-empty-desc">建档后可在这里维护联系人、等级与关联案件，承办律师一处可见。</div>
              <div class="lv-empty-actions">
                <el-button v-if="!hasFilter" size="small" type="primary" icon="el-icon-plus" @click="openCreate">新建客户</el-button>
                <el-button v-else size="small" icon="el-icon-refresh-left" @click="resetQuery">清空筛选</el-button>
              </div>
            </div>
          </div>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">共 {{ total }} 位客户 · 第 {{ query.pageNum }} / {{ pages }} 页</span>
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
    </div>

    <!-- 查看：右侧抽屉 -->
    <el-drawer
      :visible.sync="drawerVisible"
      size="640px"
      :with-header="false"
      append-to-body
      custom-class="lv-client-drawer"
    >
      <div v-loading="detailLoading" class="lv-drawer">
        <template v-if="detailClient.id">
          <div class="lv-drawer-head">
            <div class="lv-drawer-title-wrap">
              <h3 class="lv-drawer-title">{{ detailClient.name }}</h3>
              <div class="lv-drawer-tags">
                <span class="lv-pill lv-pill--muted">{{ typeLabel(detailClient.clientType) }}</span>
                <span class="lv-pill" :class="levelClass(detailClient.level)">{{ levelLabel(detailClient.level) }}</span>
                <span class="lv-pill" :class="statusPill(detailClient.status)">{{ statusLabel(detailClient.status) }}</span>
                <span v-if="detailClient.shortName" class="lv-drawer-short">{{ detailClient.shortName }}</span>
              </div>
            </div>
            <button type="button" class="lv-drawer-close" title="关闭" @click="drawerVisible = false">
              <i class="el-icon-close" />
            </button>
          </div>

          <div class="lv-meta">
            <span v-for="item in metaRows" :key="item.key">
              <em>{{ item.key }}</em>{{ item.value || '—' }}
            </span>
          </div>

          <div class="lv-drawer-section">
            <div class="lv-section-title">
              关联案件
              <span class="en">RELATED CASES</span>
              <span class="count">{{ detailCases.length }} 件</span>
            </div>
            <el-table v-if="detailCases.length" :data="detailCases" class="lv-case-table">
              <el-table-column label="案件名" min-width="150" show-overflow-tooltip>
                <template slot-scope="{ row }">
                  <span class="lv-case-cell-name">{{ row.name || '未命名案件' }}</span>
                  <span class="lv-cell-sub">{{ fmtTime(row.createTime) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="当事人" min-width="96" show-overflow-tooltip>
                <template slot-scope="{ row }">{{ row.party || '—' }}</template>
              </el-table-column>
              <el-table-column label="类型" width="96">
                <template slot-scope="{ row }">{{ caseTypeLabel(row.caseType) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="86">
                <template slot-scope="{ row }">
                  <span class="lv-pill" :class="caseStatusPill(row.status)">{{ caseStatusLabel(row.status) }}</span>
                </template>
              </el-table-column>
            </el-table>
            <div v-else class="lv-empty lv-empty--inline">
              <span class="lv-empty-mark">案</span>
              <div class="lv-empty-title">还没有关联案件</div>
              <div class="lv-empty-desc">建案件时选了这个客户，案件就会出现在这里。</div>
              <div class="lv-empty-actions">
                <el-button size="small" icon="el-icon-refresh" @click="loadDetail(detailClient.id)">刷新</el-button>
              </div>
            </div>
          </div>

          <div class="lv-drawer-foot">
            <el-button size="small" @click="drawerVisible = false">关 闭</el-button>
            <el-button size="small" type="primary" icon="el-icon-edit" @click="openEdit(detailClient.id)">编辑客户</el-button>
          </div>
        </template>
        <div v-else-if="!detailLoading" class="lv-drawer-empty">客户详情加载中…</div>
      </div>
    </el-drawer>

    <!-- 新建 / 编辑 -->
    <el-dialog append-to-body
      :title="isEdit ? '编辑客户' : '新建客户'"
      :visible.sync="dialogVisible"
      width="720px"
      :close-on-click-modal="false"
      custom-class="lv-client-dialog"
    >
      <el-form ref="clientForm" :model="form" :rules="rules" label-width="100px" size="small" class="lv-client-form">
        <el-row :gutter="16">
          <el-col :span="24">
            <el-form-item label="客户名称" prop="name">
              <el-input v-model="form.name" maxlength="200" show-word-limit placeholder="企业全称 / 个人姓名，如：某某科技有限公司" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="简称" prop="shortName">
              <el-input v-model="form.shortName" maxlength="100" placeholder="如：某某科技" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="类型" prop="clientType">
              <el-select v-model="form.clientType" class="lv-full" placeholder="请选择类型">
                <el-option v-for="item in clientTypes" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="等级" prop="level">
              <el-select v-model="form.level" class="lv-full" placeholder="请选择等级">
                <el-option v-for="item in levels" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-select v-model="form.status" class="lv-full" placeholder="请选择状态">
                <el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="信用代码" prop="creditCode">
              <el-input v-model="form.creditCode" maxlength="32" placeholder="统一社会信用代码 / 身份证号，可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="法定代表人" prop="legalPerson">
              <el-input v-model="form.legalPerson" maxlength="50" placeholder="可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="联系人" prop="contact">
              <el-input v-model="form.contact" maxlength="50" placeholder="可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="电话" prop="phone">
              <el-input v-model="form.phone" maxlength="20" placeholder="手机号或座机，可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="form.email" maxlength="64" placeholder="可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="地址" prop="address">
              <el-input v-model="form.address" maxlength="255" placeholder="可空" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="来源" prop="source">
              <el-input v-model="form.source" maxlength="50" placeholder="如：老客户介绍 / 官网咨询" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="承办律师" prop="ownerName">
              <el-input v-model="form.ownerName" maxlength="50" placeholder="默认当前用户" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="标签" prop="tags">
              <el-input v-model="form.tags" maxlength="200" placeholder="逗号分隔，如：VIP, 长期合作, 诉讼" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注" prop="note">
              <el-input
                v-model="form.note"
                type="textarea"
                :rows="3"
                maxlength="1000"
                show-word-limit
                placeholder="合作背景、沟通要点等，可空"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer" class="lv-dialog-foot">
        <el-button size="small" @click="dialogVisible = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitForm">保 存</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  listClient,
  getClient,
  clientStats,
  addClient,
  updateClient,
  deleteClient
} from '@/api/lvheng/client'
import LvSkeleton from '@/components/LvSkeleton'

/** 客户类型字典（与后端 client_type 口径一致） */
const CLIENT_TYPES = [
  { value: 'company', label: '企业' },
  { value: 'individual', label: '个人' },
  { value: 'gov', label: '政府' },
  { value: 'other', label: '其他' }
]

/** 客户等级。库字段是 VARCHAR(32)，「普通」可以原样保存，不再限单字 A/B/C */
const CLIENT_LEVELS = [
  { value: '普通', label: '普通' },
  { value: 'A', label: 'A 类' },
  { value: 'B', label: 'B 类' },
  { value: 'C', label: 'C 类' }
]

/** 客户状态字典：0 合作中 / 1 已结束 */
const CLIENT_STATUSES = [
  { value: '0', label: '合作中' },
  { value: '1', label: '已结束' }
]

/** 案件类型字典（抽屉里的关联案件展示，与 case 页保持一致） */
const CASE_TYPES = [
  { value: 'general', label: '普通民事' },
  { value: 'sale', label: '买卖合同' },
  { value: 'lease', label: '租赁合同' },
  { value: 'service', label: '服务合同' },
  { value: 'labor', label: '劳动争议' },
  { value: 'loan', label: '借款纠纷' },
  { value: 'construction', label: '建设工程' },
  { value: 'guarantee', label: '担保纠纷' }
]

/** 案件状态字典（与 case 页保持一致） */
const CASE_STATUSES = [
  { value: 'pending', label: '待办' },
  { value: 'trial', label: '开庭' },
  { value: 'appeal', label: '上诉' },
  { value: 'enforce', label: '执行' },
  { value: 'closed', label: '结案' },
  { value: 'draft', label: '草稿' }
]

/** 去首尾空格；null/undefined 归一为空串 */
function trim(value) {
  return value == null ? '' : String(value).trim()
}

/** 后端时间（yyyy-MM-dd HH:mm:ss / ISO）→ yyyy-MM-dd HH:mm */
function formatTime(value) {
  if (!value) return ''
  const text = String(value)
  if (text.length >= 16 && text.indexOf('T') === -1) return text.slice(0, 16)
  return text.replace('T', ' ').slice(0, 16)
}

/** 标签串 → 数组（支持中英文逗号、顿号、分号分隔） */
function splitTags(tags) {
  if (!tags) return []
  return String(tags)
    .split(/[,，、;；]/)
    .map((item) => item.trim())
    .filter((item) => !!item)
}

export default {
  name: 'LvClientList',
  components: { LvSkeleton },
  data() {
    return {
      clientTypes: CLIENT_TYPES,
      levels: CLIENT_LEVELS,
      statuses: CLIENT_STATUSES,

      // 列表
      list: [],
      total: 0,
      pages: 1,
      loading: false,
      listError: '',
      query: { pageNum: 1, pageSize: 10, keyword: '', clientType: '', level: '', status: '' },

      // 统计条
      stats: { total: 0, byType: [], byLevel: [] },
      statsLoading: false,

      // 详情抽屉
      drawerVisible: false,
      detailLoading: false,
      detail: { client: {}, cases: [] },

      // 新建 / 编辑
      dialogVisible: false,
      saving: false,
      isEdit: false,
      form: this.blankForm(),

      /** 校验规则：名称必填，电话/邮箱轻校验（可空时跳过），其余只限长度 */
      rules: {
        name: [
          { required: true, message: '请填写客户名称', trigger: 'blur' },
          { max: 200, message: '名称不超过 200 字', trigger: 'blur' }
        ],
        phone: [
          {
            pattern: /^[0-9+\-()（）\s]{6,20}$/,
            message: '电话格式不正确（可填手机号或座机，仅数字与 - + ( )）',
            trigger: 'blur'
          }
        ],
        email: [
          {
            pattern: /^[^\s@]+@[^\s@]+\.[A-Za-z]{2,}$/,
            message: '邮箱格式不正确',
            trigger: 'blur'
          }
        ],
        creditCode: [{ max: 32, message: '信用代码不超过 32 个字符', trigger: 'blur' }],
        shortName: [{ max: 100, message: '简称不超过 100 字', trigger: 'blur' }],
        legalPerson: [{ max: 50, message: '法定代表人不超过 50 字', trigger: 'blur' }],
        contact: [{ max: 50, message: '联系人不超过 50 字', trigger: 'blur' }],
        source: [{ max: 50, message: '来源不超过 50 字', trigger: 'blur' }],
        ownerName: [{ max: 50, message: '承办律师不超过 50 字', trigger: 'blur' }],
        tags: [{ max: 200, message: '标签不超过 200 字', trigger: 'blur' }],
        address: [{ max: 255, message: '地址不超过 255 字', trigger: 'blur' }],
        note: [{ max: 1000, message: '备注不超过 1000 字', trigger: 'blur' }]
      }
    }
  },
  computed: {
    hasFilter() {
      return !!(this.query.keyword.trim() || this.query.clientType || this.query.level || this.query.status)
    },
    emptyText() {
      return this.hasFilter ? '没有匹配的客户，试试调整筛选条件' : '还没有客户，先建档一位吧'
    },
    detailClient() {
      return (this.detail && this.detail.client) || {}
    },
    detailCases() {
      return (this.detail && this.detail.cases) || []
    },
    /** 统计条四个数字卡：总数 / 企业 / 个人 / A 类 */
    statCards() {
      return [
        { key: 'total', label: '客户总数', value: Number(this.stats.total) || 0, hint: '全所在册' },
        { key: 'company', label: '企业客户', value: this.typeCount('company'), hint: '公司 / 机构' },
        { key: 'individual', label: '个人客户', value: this.typeCount('individual'), hint: '自然人' },
        { key: 'a', label: 'A 类客户', value: this.levelCount('A'), hint: '重点关注' }
      ]
    },
    /** 抽屉里的字段清单（按档案习惯排序，长字段占满一行） */
    metaRows() {
      const c = this.detailClient
      return [
        { key: '客户名称', value: c.name },
        { key: '简称', value: c.shortName },
        { key: '类型', value: this.typeLabel(c.clientType) },
        { key: '等级', value: this.levelLabel(c.level) },
        { key: '状态', value: this.statusLabel(c.status) },
        { key: '信用代码/身份证', value: c.creditCode },
        { key: '法定代表人', value: c.legalPerson },
        { key: '联系人', value: c.contact },
        { key: '电话', value: c.phone },
        { key: '邮箱', value: c.email },
        { key: '来源', value: c.source },
        { key: '承办律师', value: c.ownerName },
        { key: '所属部门', value: c.deptName },
        { key: '标签', value: splitTags(c.tags).join('、') },
        { key: '创建时间', value: formatTime(c.createTime) },
        { key: '地址', value: c.address, full: true },
        { key: '备注', value: c.note, full: true }
      ]
    }
  },
  created() {
    this.loadStats()
    this.getList()
  },
  methods: {
    /* ---------------- 字典 ---------------- */
    typeLabel(value) {
      const hit = CLIENT_TYPES.filter((item) => item.value === value)[0]
      return hit ? hit.label : (value || '—')
    },
    levelLabel(value) {
      const hit = CLIENT_LEVELS.filter((item) => item.value === value)[0]
      return hit ? hit.label : (value || '—')
    },
    statusLabel(value) {
      const hit = CLIENT_STATUSES.filter((item) => String(item.value) === String(value))[0]
      return hit ? hit.label : (value == null || value === '' ? '—' : String(value))
    },
    statusTagType(value) {
      return String(value) === '1' ? 'info' : 'success'
    },
    /** 等级徽标：A 印章色 / B 橙色 / C 灰色，统一走全局 .lv-pill 变体 */
    levelClass(value) {
      if (value === 'A') return 'lv-pill--seal'
      if (value === 'B') return 'lv-pill--mid'
      if (value === 'C') return 'lv-pill--muted'
      return 'lv-pill--muted'
    },
    /** 客户状态 → 全局 .lv-pill 变体：绿=合作中，灰=停用/归档 */
    statusPill(value) {
      return String(value) === '1' ? 'lv-pill--muted' : 'lv-pill--pass'
    },
    /** 关联案件状态 → 全局 .lv-pill 变体 */
    caseStatusPill(value) {
      if (value === 'closed') return 'lv-pill--pass'
      if (value === 'pending') return 'lv-pill--mid'
      if (value === 'trial') return 'lv-pill--seal'
      if (value === 'appeal' || value === 'enforce') return 'lv-pill--info'
      if (value === 'draft') return 'lv-pill--muted'
      return 'lv-pill--muted'
    },
    caseTypeLabel(value) {
      const hit = CASE_TYPES.filter((item) => item.value === value)[0]
      return hit ? hit.label : (value || '—')
    },
    caseStatusLabel(value) {
      const hit = CASE_STATUSES.filter((item) => item.value === value)[0]
      return hit ? hit.label : (value || '—')
    },
    caseStatusTagType(value) {
      if (value === 'closed') return 'success'
      if (value === 'pending' || value === 'appeal') return 'warning'
      if (value === 'enforce' || value === 'draft') return 'info'
      return ''
    },
    tagList(tags) {
      return splitTags(tags)
    },
    fmtTime(value) {
      if (!value) return '—'
      return formatTime(value)
    },
    /* ---------------- 当前用户 ---------------- */
    currentUserId() {
      return (this.$store.state.user && this.$store.state.user.id) || null
    },
    currentUserName() {
      const user = this.$store.state.user || {}
      return user.nickName || user.name || ''
    },

    /* ---------------- 统计 ---------------- */
    typeCount(type) {
      const hit = (this.stats.byType || []).filter((item) => item.clientType === type)[0]
      return hit ? Number(hit.total) || 0 : 0
    },
    levelCount(level) {
      const hit = (this.stats.byLevel || []).filter((item) => item.level === level)[0]
      return hit ? Number(hit.total) || 0 : 0
    },
    async loadStats() {
      this.statsLoading = true
      try {
        const res = await clientStats()
        const data = (res && res.data) || {}
        this.stats = {
          total: Number(data.total) || 0,
          byType: data.byType || [],
          byLevel: data.byLevel || []
        }
      } catch (e) {
        this.stats = { total: 0, byType: [], byLevel: [] }
        this.$message.error((e && e.message) || '统计数据加载失败')
      } finally {
        this.statsLoading = false
      }
    },

    /* ---------------- 列表 ---------------- */
    async getList() {
      this.loading = true
      this.listError = ''
      const params = { pageNum: this.query.pageNum, pageSize: this.query.pageSize }
      const keyword = this.query.keyword.trim()
      if (keyword) params.keyword = keyword
      if (this.query.clientType) params.clientType = this.query.clientType
      if (this.query.level) params.level = this.query.level
      if (this.query.status) params.status = this.query.status

      try {
        const res = await listClient(params)
        this.list = (res && res.rows) || []
        this.total = Number(res && res.total) || 0
        this.pages = Math.max(1, Math.ceil(this.total / this.query.pageSize))
      } catch (e) {
        this.list = []
        this.total = 0
        this.pages = 1
        this.listError = (e && e.message) || '客户列表加载失败'
        this.$message.error(this.listError)
      } finally {
        this.loading = false
      }
    },
    handleQuery() {
      this.query.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.query = { pageNum: 1, pageSize: this.query.pageSize, keyword: '', clientType: '', level: '', status: '' }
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

    /* ---------------- 表单 ---------------- */
    blankForm() {
      return {
        id: null,
        name: '',
        shortName: '',
        clientType: 'company',
        level: 'B',
        status: '0',
        creditCode: '',
        legalPerson: '',
        contact: '',
        phone: '',
        email: '',
        address: '',
        source: '',
        ownerId: this.currentUserId(),
        ownerName: this.currentUserName(),
        deptName: '',
        tags: '',
        note: ''
      }
    },
    /** 列表行 → 表单：只取表单用到的字段，避免把 caseCount 等带回接口 */
    rowToForm(c) {
      return {
        id: c.id,
        name: c.name || '',
        shortName: c.shortName || '',
        clientType: c.clientType || 'company',
        level: c.level || 'B',
        status: c.status == null || c.status === '' ? '0' : String(c.status),
        creditCode: c.creditCode || '',
        legalPerson: c.legalPerson || '',
        contact: c.contact || '',
        phone: c.phone || '',
        email: c.email || '',
        address: c.address || '',
        source: c.source || '',
        ownerId: c.ownerId || null,
        ownerName: c.ownerName || '',
        deptName: c.deptName || '',
        tags: c.tags || '',
        note: c.note || ''
      }
    },
    openCreate() {
      this.isEdit = false
      this.form = this.blankForm()
      this.dialogVisible = true
      this.$nextTick(() => {
        if (this.$refs.clientForm) this.$refs.clientForm.clearValidate()
      })
    },
    async openEdit(id) {
      if (!id) return
      this.isEdit = true
      try {
        const res = await getClient(id)
        const data = (res && res.data) || {}
        this.form = this.rowToForm(data.client || {})
        this.dialogVisible = true
        this.$nextTick(() => {
          if (this.$refs.clientForm) this.$refs.clientForm.clearValidate()
        })
      } catch (e) {
        this.$message.error((e && e.message) || '客户信息加载失败')
      }
    },
    /** 表单 → 提交体：与后端 /lv/client 的 body 字段一一对应 */
    buildPayload() {
      const f = this.form
      return {
        name: trim(f.name),
        shortName: trim(f.shortName),
        clientType: f.clientType || 'company',
        creditCode: trim(f.creditCode),
        legalPerson: trim(f.legalPerson),
        contact: trim(f.contact),
        phone: trim(f.phone),
        email: trim(f.email),
        address: trim(f.address),
        level: f.level || 'B',
        source: trim(f.source),
        ownerId: f.ownerId || null,
        ownerName: trim(f.ownerName) || this.currentUserName(),
        deptName: trim(f.deptName),
        tags: trim(f.tags),
        status: f.status || '0',
        note: trim(f.note)
      }
    },
    submitForm() {
      const form = this.$refs.clientForm
      if (!form) return
      form.validate((valid) => {
        if (valid) this.save()
      })
    },
    async save() {
      const isEdit = this.isEdit
      const id = this.form.id
      this.saving = true
      try {
        if (isEdit) {
          await updateClient(id, this.buildPayload())
          this.$message.success('客户已更新')
        } else {
          await addClient(this.buildPayload())
          this.$message.success('客户已创建')
        }
        this.dialogVisible = false
        if (!isEdit) this.query.pageNum = 1
        await Promise.all([this.getList(), this.loadStats()])
        // 抽屉正开着同一客户时，同步刷新详情
        if (this.drawerVisible && this.detailClient.id === id) this.loadDetail(id)
      } catch (e) {
        this.$message.error((e && e.message) || '操作失败')
      } finally {
        this.saving = false
      }
    },
    handleDelete(row) {
      this.$confirm(
        '删除后该客户的关联案件不会被删除，只是不再显示客户名。确定删除「' + row.name + '」？',
        '删除客户',
        { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
      ).then(() => {
        return deleteClient(row.id)
      }).then(() => {
        this.$message.success('客户已删除')
        if (this.drawerVisible && this.detailClient.id === row.id) this.drawerVisible = false
        if (this.list.length === 1 && this.query.pageNum > 1) this.query.pageNum -= 1
        this.getList()
        this.loadStats()
      }).catch((e) => {
        // 取消时 e 为 'cancel'，不弹错误提示；接口失败才提示
        if (e === 'cancel' || e === 'close') return
        this.$message.error((e && e.message) || '操作失败')
      })
    },

    /* ---------------- 详情抽屉 ---------------- */
    openView(id) {
      if (!id) return
      this.drawerVisible = true
      this.detail = { client: {}, cases: [] }
      this.loadDetail(id)
    },
    async loadDetail(id) {
      this.detailLoading = true
      try {
        const res = await getClient(id)
        const data = (res && res.data) || {}
        this.detail = { client: data.client || {}, cases: data.cases || [] }
      } catch (e) {
        this.detail = { client: {}, cases: [] }
        this.$message.error((e && e.message) || '客户详情加载失败')
      } finally {
        this.detailLoading = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-client-page {
  /* theme.scss 里 .lv-toolbar-meta 只定义在 .lv-toolbar 后代，panel 头/脚里补一份 */
  .lv-toolbar-meta {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  /* .lv-foot-hint 目前只在 approval/My.vue 局部定义，这里补一份 */
  .lv-foot-hint {
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  /* ---------------- 工具栏 ---------------- */
  .lv-toolbar-input {
    width: 280px;
  }

  .lv-toolbar-select {
    width: 140px;
  }

  .lv-list-error {
    font-size: var(--lv-fs-meta);
    color: var(--lv-high);
  }

  /* ---------------- 表格 ---------------- */
  .lv-client-table {
    width: 100%;
  }

  .lv-client-name {
    display: inline;
    padding: 0;
    border: 0;
    background: none;
    font-family: inherit;
    font-size: var(--lv-fs-body);
    font-weight: 550;
    color: var(--lv-ink);
    text-align: left;
    cursor: pointer;

    &:hover {
      color: var(--lv-seal);
      text-decoration: underline;
      text-underline-offset: 2px;
    }
  }

  .lv-name-tags {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    margin-top: 3px;
    margin-left: 8px;
    vertical-align: middle;
  }

  .lv-mini-tag {
    display: inline-block;
    padding: 0 6px;
    font-size: 11px;
    line-height: 17px;
    color: var(--lv-ink-3);
    background: var(--lv-surface-2);
    border: 1px solid var(--lv-line-2);
    border-radius: 999px;

    &.is-more {
      color: var(--lv-ink-4);
      border-style: dashed;
    }
  }

  .lv-contact-name {
    display: block;
    font-size: var(--lv-fs-body);
    color: var(--lv-ink);
  }

  .lv-case-count {
    display: inline-flex;
    align-items: center;
    gap: 2px;
    padding: 0;
    border: 0;
    background: none;
    font-family: inherit;
    font-size: var(--lv-fs-body);
    font-weight: 600;
    color: var(--lv-seal);
    cursor: pointer;

    i {
      font-size: 11px;
    }

    &:hover {
      color: var(--lv-seal-dark);
      text-decoration: underline;
      text-underline-offset: 2px;
    }
  }

  .lv-danger-text {
    color: var(--lv-high);
  }

  .lv-table-empty {
    padding: 8px 0;
  }

  /* ---------------- 抽屉 ---------------- */
  .lv-drawer {
    display: flex;
    flex-direction: column;
    min-height: 100%;
    padding: 18px 22px 16px;
  }

  .lv-drawer-head {
    display: flex;
    align-items: flex-start;
    gap: 12px;
    padding-bottom: 14px;
    margin-bottom: 14px;
    border-bottom: 1px solid var(--lv-line-2);
  }

  .lv-drawer-title-wrap {
    flex: 1 1 auto;
    min-width: 0;
  }

  .lv-drawer-title {
    margin: 0 0 8px;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    font-weight: 600;
    line-height: 1.4;
    color: var(--lv-ink);
  }

  .lv-drawer-tags {
    display: flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
  }

  .lv-drawer-short {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-drawer-close {
    flex: 0 0 auto;
    width: 28px;
    height: 28px;
    padding: 0;
    border: 0;
    border-radius: var(--lv-r-xs);
    background: none;
    font-size: 15px;
    color: var(--lv-ink-4);
    cursor: pointer;

    &:hover {
      color: var(--lv-ink);
      background: var(--lv-surface-2);
    }
  }

  .lv-drawer-section {
    margin-top: 18px;
  }

  .lv-drawer-empty {
    padding: 10px 0;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  .lv-empty--inline {
    padding: 24px 12px;
  }

  .lv-case-table {
    width: 100%;

    ::v-deep .el-table .cell {
      padding: 0 10px;
    }
  }

  .lv-case-cell-name {
    display: block;
    font-size: var(--lv-fs-body);
    color: var(--lv-ink);
  }

  .lv-drawer-foot {
    display: flex;
    justify-content: flex-end;
    gap: 10px;
    padding-top: 16px;
    margin-top: auto;
  }

  /* ---------------- 弹窗 ---------------- */
  .lv-full {
    width: 100%;
  }

  .lv-client-form {
    ::v-deep .el-form-item {
      margin-bottom: 16px;
    }
  }

  .lv-dialog-foot {
    display: flex;
    justify-content: flex-end;
    gap: 10px;
  }

  @media (max-width: 1100px) {
    .lv-toolbar-input,
    .lv-toolbar-select {
      width: 100%;
    }
  }
}
</style>

<style lang="scss">
/* 抽屉挂到 body 上，内部节奏交给 theme.scss，仅处理容器 */
.lv-client-drawer.el-drawer {
  .el-drawer__body {
    overflow: auto;
    padding: 0;
    background: var(--lv-surface);
  }
}

.lv-client-dialog.el-dialog {
  border-radius: var(--lv-r-lg);
}
</style>
