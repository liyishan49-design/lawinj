<template>
  <div class="lv-page lv-approval-delegate">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">代理审批 <em>DELEGATION</em></h2>
        <p class="lv-page-sub">出差、开庭、休假时把「待我审批」临时交给同事，到期自动失效；同事处理时审批轨迹会写明「谁代谁审批」。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" type="primary" icon="el-icon-plus" @click="openDialog()">委托他人代我审批</el-button>
      </div>
    </div>

    <div v-if="rejectedCount" class="lv-reject-bar">
      <i class="el-icon-warning-outline" />
      <div class="lv-reject-bar-body">
        <strong>有 {{ rejectedCount }} 条委托被对方拒绝了</strong>
        <span>这些审批仍由你自己处理；可以重新选人委托一次。</span>
      </div>
      <el-button size="mini" @click="dismissAlert">知道了</el-button>
    </div>

    <!-- 统计：委托关系四条线 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">我委托出去</div>
        <div class="lv-stat-value">{{ out.length }}</div>
        <div class="lv-stat-foot">含已失效的历史委托</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">生效中</div>
        <div class="lv-stat-value is-pass">{{ activeCount }}</div>
        <div class="lv-stat-foot">对方已接受且在有效期内</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">待接受</div>
        <div class="lv-stat-value is-seal">{{ pendingCount }}</div>
        <div class="lv-stat-foot">对方接受后才生效</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">别人委托给我</div>
        <div class="lv-stat-value">{{ inn.length }}</div>
        <div class="lv-stat-foot">其中 {{ incomingPendingCount }} 条待接受</div>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>我委托出去的</h3>
          <span class="count">共 {{ out.length }} 条</span>
        </div>
        <div class="lv-panel-tools">
          <el-button size="small" icon="el-icon-refresh" @click="load">刷新</el-button>
        </div>
      </div>

      <div class="lv-toolbar lv-toolbar--inset">
        <span class="lv-toolbar-meta">单次委托最长 90 天，到期自动失效</span>
        <span class="spacer" />
        <span class="lv-toolbar-meta">生效中 {{ activeCount }} · 待接受 {{ pendingCount }}</span>
      </div>

      <div class="lv-panel-body">
        <lv-skeleton v-if="loading" type="table" :rows="4" :cols="5" />
        <el-table v-else :data="out">
          <el-table-column prop="delegateName" label="代理人" width="120" />
          <el-table-column label="适用范围" min-width="200">
            <template slot-scope="{ row }">
              <template v-if="row.typeScope">
                <span v-for="c in row.typeScope.split(',')" :key="c" class="lv-pill lv-pill--info lv-scope-pill">{{ typeName(c) }}</span>
              </template>
              <span v-else class="lv-pill lv-pill--muted">全部审批类型</span>
            </template>
          </el-table-column>
          <el-table-column label="有效期" width="210" class-name="lv-num">
            <template slot-scope="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
          </el-table-column>
          <el-table-column prop="reason" label="原因" min-width="160" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.reason || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="statePill(row)">{{ stateLabel(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" align="center">
            <template slot-scope="{ row }">
              <el-button type="text" size="mini" @click="openDialog(row)">编辑</el-button>
              <el-button type="text" size="mini" class="lv-danger-text" @click="drop(row)">删除</el-button>
            </template>
          </el-table-column>

          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">代</div>
              <div class="lv-empty-title">还没有委托记录</div>
              <div class="lv-empty-desc">开庭、出差或休假前，把待办临时交给同事，到期自动失效，审批轨迹会记明代审批关系。</div>
              <div class="lv-empty-actions">
                <el-button size="small" type="primary" @click="openDialog()">委托他人代我审批</el-button>
              </div>
            </div>
          </template>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">编辑或删除立即生效：删除后同事立刻不能再代你审批，委托到期也会自动失效。</span>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>别人委托给我的</h3>
          <span class="count">共 {{ inn.length }} 条</span>
        </div>
      </div>

      <div class="lv-panel-body">
        <el-table :data="inn">
          <el-table-column prop="userName" label="委托人" width="120" />
          <el-table-column label="可代办的审批" min-width="220">
            <template slot-scope="{ row }">
              <template v-if="row.typeScope">
                <span v-for="c in row.typeScope.split(',')" :key="c" class="lv-pill lv-pill--info lv-scope-pill">{{ typeName(c) }}</span>
              </template>
              <span v-else class="lv-pill lv-pill--muted">全部审批类型</span>
            </template>
          </el-table-column>
          <el-table-column label="有效期" width="210" class-name="lv-num">
            <template slot-scope="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
          </el-table-column>
          <el-table-column prop="reason" label="原因" min-width="170" show-overflow-tooltip>
            <template slot-scope="{ row }">{{ row.reason || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template slot-scope="{ row }">
              <span class="lv-pill" :class="statePill(row)">{{ stateLabel(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" align="center">
            <template slot-scope="{ row }">
              <template v-if="row.status === 'pending'">
                <el-button type="text" size="mini" @click="decide(row, 'accept')">接受</el-button>
                <el-button type="text" size="mini" class="lv-danger-text" @click="decide(row, 'reject')">拒绝</el-button>
              </template>
              <span v-else class="lv-muted">—</span>
            </template>
          </el-table-column>

          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">托</div>
              <div class="lv-empty-title">暂时没有人委托你</div>
              <div class="lv-empty-desc">同事把待办委托给你后会出现在这里，需要你接受后才生效。</div>
              <div class="lv-empty-actions">
                <el-button size="small" @click="load">刷新</el-button>
              </div>
            </div>
          </template>
        </el-table>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          代你审批时「待我审批」里会直接出现这些单据，审批轨迹记「实际处理人」、不算你自己的审批；委托需对方接受后才生效，拒绝或一直未接受时仍只等你本人处理；抄送与已办结记录不会转交。
        </span>
      </div>
    </div>

    <el-dialog :title="form.id ? '编辑委托' : '委托他人代我审批'" :visible.sync="dialog" width="520px" append-to-body>
      <el-form label-width="92px" size="small">
        <el-form-item label="代理人">
          <el-select v-model="form.delegateId" filterable placeholder="选择同事" style="width: 100%">
            <el-option
              v-for="u in users"
              :key="u.userId"
              :label="u.nickName + (u.deptName ? '（' + u.deptName + '）' : '')"
              :value="u.userId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="有效期">
          <el-date-picker
            v-model="range"
            type="daterange"
            value-format="yyyy-MM-dd"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="适用范围">
          <el-select v-model="form.typeScopeList" multiple collapse-tags placeholder="不选 = 全部审批类型" style="width: 100%">
            <el-option v-for="t in types" :key="t.code" :label="t.name" :value="t.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="原因">
          <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="例如：明后两天开庭" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button size="small" @click="dialog = false">取消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submit">保存</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { listApprovalTypes } from '@/api/lvheng/approval'
import { listDelegate, listDelegateUsers, saveDelegate, removeDelegate, acceptDelegate, rejectDelegate } from '@/api/lvheng/delegate'
import { LvAlerts, readAlerts, refreshAlerts } from '@/lvheng/alerts'

export default {
  name: 'LvApprovalDelegate',
  data () {
    return {
      loading: false,
      saving: false,
      dialog: false,
      out: [],
      inn: [],
      users: [],
      types: [],
      range: [],
      rejectedCount: 0,
      form: { id: null, delegateId: null, typeScopeList: [], reason: '' }
    }
  },
  computed: {
    activeCount () {
      const self = this
      return this.out.filter(function (row) { return self.isActive(row) }).length
    },
    pendingCount () {
      return this.out.filter(function (row) { return row.status === 'pending' }).length
    },
    incomingPendingCount () {
      return this.inn.filter(function (row) { return row.status === 'pending' }).length
    }
  },
  created () {
    this.rejectedCount = LvAlerts.rejected
    if (!this.rejectedCount) {
      refreshAlerts().then(() => { this.rejectedCount = LvAlerts.rejected })
    }
    this.load()
    this.loadUsers()
    this.loadTypes()
  },
  methods: {
    dismissAlert () {
      this.rejectedCount = 0
      readAlerts().then(() => refreshAlerts())
    },
    load () {
      this.loading = true
      listDelegate().then(res => {
        const d = (res && res.data) || {}
        this.out = Array.isArray(d.out) ? d.out : []
        this.inn = Array.isArray(d.in) ? d.in : []
      }).catch(() => {}).finally(() => { this.loading = false })
    },
    loadUsers () {
      listDelegateUsers().then(res => { this.users = (res && res.data) || [] }).catch(() => {})
    },
    loadTypes () {
      listApprovalTypes().then(res => {
        const d = (res && res.data) || {}
        let list = []
        if (Array.isArray(d)) list = d
        else if (Array.isArray(d.types)) list = d.types
        else if (Array.isArray(d.groups)) {
          d.groups.forEach(g => { (g.types || []).forEach(t => list.push(t)) })
        }
        this.types = list
        this.$forceUpdate()
      }).catch(() => {})
    },
    typeName (code) {
      const t = (this.types || []).find(x => x.code === code)
      return t ? t.name : code
    },
    isActive (row) {
      if (!row || row.enabled !== 1 || row.status !== 'accepted') return false
      const today = new Date().toISOString().slice(0, 10)
      return today >= row.startDate && today <= row.endDate
    },
    stateLabel (row) {
      if (!row) return ''
      if (row.status === 'rejected') return '已拒绝'
      if (row.status === 'pending') return '待接受'
      return this.isActive(row) ? '生效中' : '已失效'
    },
    /** 状态 → 公共胶囊变体：生效中 pass / 待接受 mid / 已拒绝 high / 已失效 muted */
    statePill (row) {
      if (!row) return 'lv-pill--muted'
      if (row.status === 'pending') return 'lv-pill--mid'
      if (row.status === 'rejected') return 'lv-pill--high'
      return this.isActive(row) ? 'lv-pill--pass' : 'lv-pill--muted'
    },
    stateTag (row) {
      if (!row) return 'info'
      if (row.status === 'pending') return 'warning'
      if (row.status === 'rejected') return 'danger'
      return this.isActive(row) ? 'success' : 'info'
    },
    decide (row, action) {
      const et = action === 'accept' ? '接受' : '拒绝'
      this.$confirm(`确认${et}「${row.userName}」的委托（${row.startDate} ~ ${row.endDate}）？`, et + '委托', { type: 'warning' }).then(() => {
        const fn = action === 'accept' ? acceptDelegate : rejectDelegate
        fn(row.id).then(() => {
          this.$message.success('已' + et)
          this.load()
        }).catch(() => {})
      }).catch(() => {})
    },
    openDialog (row) {
      if (row) {
        this.form = {
          id: row.id,
          delegateId: row.delegateId,
          typeScopeList: row.typeScope ? row.typeScope.split(',') : [],
          reason: row.reason || ''
        }
        this.range = [row.startDate, row.endDate]
      } else {
        this.form = { id: null, delegateId: null, typeScopeList: [], reason: '' }
        this.range = []
      }
      this.dialog = true
    },
    submit () {
      if (!this.form.delegateId) { this.$message.warning('请选择代理人'); return }
      if (!this.range || this.range.length !== 2) { this.$message.warning('请选择有效期'); return }
      this.saving = true
      saveDelegate({
        id: this.form.id,
        delegateId: this.form.delegateId,
        typeScope: (this.form.typeScopeList || []).join(','),
        startDate: this.range[0],
        endDate: this.range[1],
        reason: this.form.reason
      }).then(() => {
        this.$message.success('已保存')
        this.dialog = false
        this.load()
      }).catch(() => {}).finally(() => { this.saving = false })
    },
    drop (row) {
      this.$confirm('删除这条委托？删除后同事立刻不能再代你审批。', '删除委托', { type: 'warning' }).then(() => {
        removeDelegate(row.id).then(() => {
          this.$message.success('已删除')
          this.load()
        }).catch(() => {})
      }).catch(() => {})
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

/* 被拒绝提示条：红底左边框的轻提示，不整条铺满红色 */
.lv-reject-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 10px 14px;
  border: 1px solid var(--lv-line);
  border-left: 3px solid var(--lv-high);
  border-radius: var(--lv-r-sm);
  background: var(--lv-high-bg);
  color: var(--lv-ink-2);
  font-size: var(--lv-fs-body);

  > i {
    color: var(--lv-high);
    font-size: 16px;
  }
}

.lv-reject-bar-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;

  strong {
    font-weight: 600;
    color: var(--lv-high);
  }

  span {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
  }
}

.lv-reject-bar .el-button {
  margin-left: auto;
}

/* 适用范围可能有多枚胶囊，等宽间距 */
.lv-scope-pill {
  margin-right: 4px;
  margin-bottom: 2px;
}

.lv-danger-text {
  color: var(--lv-high);
}

.lv-muted {
  color: var(--lv-ink-4);
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}
</style>
