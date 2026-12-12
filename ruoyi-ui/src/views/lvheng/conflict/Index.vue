<template>
  <div class="lv-page lv-conflict">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">利益冲突核查</div>
        <div class="lv-page__sub">检索全所案件当事人与客户名单，识别对方当事人是否与本所存在委托关系 · 核查单可直接导出 Word</div>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" icon="el-icon-refresh" @click="loadList">刷新</el-button>
      </div>
    </div>

    <div class="lv-split">
      <div class="lv-split__main">
        <div class="lv-card">
          <div class="lv-card__head">
            <span class="lv-card__title">新建核查</span>
            <span class="lv-card__hint">多个主体用逗号、分号或空格分隔</span>
          </div>
          <div class="lv-form-grid lv-form-grid--3">
            <el-form-item label="我方当事人">
              <el-input v-model="form.ourParties" type="textarea" :rows="2" placeholder="如：张三、江西恒达建筑工程有限公司" />
            </el-form-item>
            <el-form-item label="对方当事人">
              <el-input v-model="form.oppParties" type="textarea" :rows="2" placeholder="如：李四、南昌某某贸易有限公司" />
            </el-form-item>
            <el-form-item label="第三人">
              <el-input v-model="form.thirdParties" type="textarea" :rows="2" placeholder="可选" />
            </el-form-item>
          </div>
          <div class="lv-form-actions">
            <el-button type="primary" size="small" :loading="checking" @click="doCheck">开始核查</el-button>
            <el-button size="small" @click="resetForm">清空</el-button>
          </div>
        </div>

        <div v-if="result" class="lv-card lv-conflict__result">
          <div class="lv-card__head">
            <span class="lv-card__title">核查结论</span>
            <el-tag :type="resultTag" size="mini" effect="dark">{{ result.riskText || result.riskLevel }}</el-tag>
          </div>
          <div class="lv-conflict__summary">
            <span>命中 <b>{{ result.hitCount || 0 }}</b> 条</span>
            <span class="lv-conflict__advice">{{ result.advice }}</span>
          </div>
          <el-table :data="result.hits || []" size="mini" class="lv-dense-table" border max-height="320">
            <el-table-column prop="partyName" label="命中主体" min-width="160" />
            <el-table-column prop="role" label="案件角色" width="120" />
            <el-table-column prop="caseName" label="关联案件" min-width="220" show-overflow-tooltip />
            <el-table-column prop="caseNo" label="案号" width="180" show-overflow-tooltip />
            <el-table-column prop="source" label="来源" width="110" />
          </el-table>
        </div>
      </div>

      <div class="lv-split__side">
        <div class="lv-card__head">
          <span class="lv-card__title">核查记录</span>
          <el-input v-model="query.keyword" size="mini" placeholder="搜索当事人" clearable style="width:130px" @keyup.enter.native="loadList" />
        </div>
        <el-table :data="list" size="mini" class="lv-dense-table" border height="calc(100% - 40px)" @row-click="openRow">
          <el-table-column prop="createTime" label="时间" width="140" />
          <el-table-column label="风险" width="76">
            <template slot-scope="s">
              <el-tag :type="tagOf(s.row.riskLevel)" size="mini" effect="plain">{{ riskText(s.row.riskLevel) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ourParties" label="我方" min-width="120" show-overflow-tooltip />
          <el-table-column prop="oppParties" label="对方" min-width="120" show-overflow-tooltip />
          <el-table-column label="操作" width="120" fixed="right">
            <template slot-scope="s">
              <el-button type="text" size="mini" @click.stop="exportDoc(s.row)">核查单</el-button>
              <el-button type="text" size="mini" @click.stop="remove(s.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script>
import { conflictCheck, conflictList, delConflict, exportConflictDoc } from '@/api/lvheng/conflict'
import { saveBlob } from '@/lvheng/workbench/download'

export default {
  name: 'LvConflictIndex',
  data() {
    return {
      form: { ourParties: '', oppParties: '', thirdParties: '' },
      checking: false,
      result: null,
      list: [],
      total: 0,
      query: { pageNum: 1, pageSize: 50, keyword: '' }
    }
  },
  computed: {
    resultTag() {
      const l = this.result && this.result.riskLevel
      return l === 'HIGH' ? 'danger' : l === 'MEDIUM' ? 'warning' : 'success'
    }
  },
  mounted() {
    this.loadList()
  },
  methods: {
    tagOf(level) {
      return level === 'HIGH' ? 'danger' : level === 'MEDIUM' ? 'warning' : 'success'
    },
    riskText(level) {
      return level === 'HIGH' ? '高风险' : level === 'MEDIUM' ? '关注' : '无冲突'
    },
    resetForm() {
      this.form = { ourParties: '', oppParties: '', thirdParties: '' }
      this.result = null
    },
    doCheck() {
      if (!this.form.ourParties.trim() && !this.form.oppParties.trim()) {
        this.$message.warning('请至少填写我方或对方当事人')
        return
      }
      this.checking = true
      conflictCheck(this.form)
        .then(res => {
          this.result = res.data || null
          this.loadList()
          const t = this.result && this.result.riskLevel
          if (t === 'HIGH') {
            this.$message.error('发现高风险冲突，请立即停止接洽并报所内审批')
          } else if (t === 'MEDIUM') {
            this.$message.warning('存在同名/近名主体，请人工复核')
          } else {
            this.$message.success('未发现利益冲突')
          }
        })
        .catch(err => this.$message.error(err && err.msg ? err.msg : '核查失败'))
        .finally(() => {
          this.checking = false
        })
    },
    loadList() {
      conflictList(this.query).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
      })
    },
    openRow(row) {
      if (!row || !row.id) return
      import('@/api/lvheng/conflict').then(m => {
        m.conflictDetail(row.id).then(res => {
          const d = res.data || {}
          this.result = {
            riskLevel: d.riskLevel,
            riskText: this.riskText(d.riskLevel),
            hitCount: d.hitCount,
            advice: d.advice || '',
            hits: d.hits || []
          }
          this.form = {
            ourParties: d.ourParties || '',
            oppParties: d.oppParties || '',
            thirdParties: d.thirdParties || ''
          }
        })
      })
    },
    exportDoc(row) {
      exportConflictDoc(row.id).then(blob => {
        saveBlob(blob, '利益冲突核查单_' + (row.id || '') + '.docx', this)
      })
    },
    remove(row) {
      this.$confirm('确定删除该条核查记录？', '提示', { type: 'warning' })
        .then(() => delConflict(row.id))
        .then(() => {
          this.$message.success('已删除')
          this.loadList()
        })
        .catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-conflict {
  &__result {
    margin-top: 12px;
  }
  &__summary {
    display: flex;
    align-items: baseline;
    gap: 12px;
    padding: 6px 0 10px;
    font-size: 12.5px;
    color: var(--lv-ink-3);
    b {
      color: var(--lv-seal);
      font-size: 16px;
    }
  }
  &__advice {
    flex: 1;
    min-width: 0;
    color: var(--lv-ink-2);
  }
}
.lv-form-actions {
  display: flex;
  gap: 8px;
  padding: 2px 0 6px;
}
</style>
