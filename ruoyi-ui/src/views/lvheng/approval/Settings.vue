<template>
  <div class="lv-page lv-approval-settings">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">审批设置 <em>APPROVAL SETTINGS</em></h2>
        <p class="lv-page-sub">查看自己的审批身份与权限，调整列表默认视角；流程规则由后端与角色决定，此处只做说明。</p>
      </div>
      <div class="lv-head-actions">
        <el-button size="small" type="primary" @click="savePrefs">保存设置</el-button>
      </div>
    </div>

    <!-- 统计：身份与偏好的四个口径 -->
    <div class="lv-stat-row">
      <div class="lv-stat">
        <div class="lv-stat-label">我的角色</div>
        <div class="lv-stat-value is-seal">{{ profile.roles.length }}</div>
        <div class="lv-stat-foot">{{ profile.nickName || '未登录' }}<template v-if="profile.deptName"> · {{ profile.deptName }}</template></div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">默认每页</div>
        <div class="lv-stat-value">{{ prefs.pageSize }}</div>
        <div class="lv-stat-foot">仅存本机浏览器</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">流程规则</div>
        <div class="lv-stat-value">{{ rules.length }}</div>
        <div class="lv-stat-foot">按级流转 / 会签 / 财务复核</div>
      </div>
      <div class="lv-stat">
        <div class="lv-stat-label">角色可见范围</div>
        <div class="lv-stat-value">{{ permRows.length }}</div>
        <div class="lv-stat-foot">菜单与按钮权限码口径</div>
      </div>
    </div>

    <div class="lv-settings-grid">
      <!-- 我的审批身份 -->
      <div class="lv-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title"><h3>我的审批身份</h3></div>
        </div>
        <div class="lv-panel-body">
          <div class="lv-kv">
            <span class="lv-kv-k">姓名</span>
            <span class="lv-kv-v">{{ profile.nickName || '—' }}</span>
          </div>
          <div class="lv-kv">
            <span class="lv-kv-k">账号</span>
            <span class="lv-kv-v">{{ profile.userName || '—' }}</span>
          </div>
          <div class="lv-kv">
            <span class="lv-kv-k">用户 ID</span>
            <span class="lv-kv-v">{{ profile.userId || '—' }}</span>
          </div>
          <div class="lv-kv">
            <span class="lv-kv-k">部门</span>
            <span class="lv-kv-v">{{ profile.deptName || '—' }}</span>
          </div>
          <div class="lv-kv">
            <span class="lv-kv-k">角色</span>
            <span class="lv-kv-v">
              <template v-if="profile.roles.length">
                <span v-for="role in profile.roles" :key="role" class="lv-pill lv-pill--seal lv-role-pill">{{ roleLabel(role) }}</span>
              </template>
              <span v-else class="lv-muted">—</span>
            </span>
          </div>
        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">
            身份信息取自登录态（vuex），审批人判断以你自己的 userId 为准；若你是部门负责人或财务角色，会自动出现在对应节点的待办里。
          </span>
        </div>
      </div>

      <!-- 列表偏好 -->
      <div class="lv-panel">
        <div class="lv-panel-head">
          <div class="lv-panel-title"><h3>列表与提醒偏好</h3></div>
        </div>
        <div class="lv-panel-body">
          <el-form label-width="112px" size="small">
            <el-form-item label="每页条数">
              <el-select v-model="prefs.pageSize" class="lv-field-120">
                <el-option :value="10" label="10 条" />
                <el-option :value="20" label="20 条" />
                <el-option :value="50" label="50 条" />
              </el-select>
            </el-form-item>
            <el-form-item label="默认打开的视角">
              <el-select v-model="prefs.defaultBox" class="lv-field-160">
                <el-option v-for="item in boxOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="打开抄送单即已读">
              <el-switch v-model="prefs.autoReadCc" />
              <span class="lv-inline-hint">打开「抄送我的」里的单据时自动标记已读</span>
            </el-form-item>
          </el-form>
          <div class="lv-form-actions">
            <el-button size="small" @click="resetPrefs">恢复默认</el-button>
          </div>
        </div>
        <div class="lv-panel-foot">
          <span class="lv-foot-hint">
            这些偏好只保存在当前浏览器的 localStorage（键 lv-approval-prefs），不会写入数据库，也不改变任何审批流转规则；换设备需重新设置。
          </span>
        </div>
      </div>
    </div>

    <!-- 流程规则 -->
    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>审批流程规则</h3>
          <span class="count">{{ rules.length }} 条</span>
        </div>
      </div>
      <div class="lv-panel-body">
        <ol class="lv-rule-list">
          <li v-for="rule in rules" :key="rule.title">
            <strong>{{ rule.title }}</strong>
            <span>{{ rule.detail }}</span>
          </li>
        </ol>
      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">规则由后端流程引擎与角色配置决定，设置页只做说明，不能在此修改流程级数、审批人或时限。</span>
      </div>
    </div>

    <!-- 权限与可见范围 -->
    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>菜单权限与可见范围</h3>
          <span class="count">{{ permRows.length }} 个角色</span>
        </div>
      </div>
      <div class="lv-panel-body">
        <el-table :data="permRows">
          <el-table-column prop="role" label="角色" width="180" />
          <el-table-column prop="menus" label="默认可见页面" min-width="320" />
          <el-table-column prop="note" label="说明" min-width="220" />

          <template slot="empty">
            <div class="lv-empty">
              <div class="lv-empty-mark">权</div>
              <div class="lv-empty-title">暂无权限说明</div>
              <div class="lv-empty-desc">菜单权限口径随角色配置变化，暂未拿到可展示的数据。</div>
            </div>
          </template>
        </el-table>
      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">
          页面按钮权限码：lv:approval:my / biz / hr / fin / config / settings。配置页与设置页只对管理员与财务开放；只读角色只能看到「我的审批」。
        </span>
      </div>
    </div>

    <!-- 快捷入口 -->
    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title"><h3>快捷入口</h3></div>
      </div>
      <div class="lv-panel-body">
        <div class="lv-shortcuts">
          <el-button size="small" icon="el-icon-s-order" @click="go('/lv/approval/My')">我的审批</el-button>
          <el-button size="small" icon="el-icon-suitcase" @click="go('/lv/approval/Biz')">业务审批</el-button>
          <el-button size="small" icon="el-icon-user" @click="go('/lv/approval/Hr')">行政人事</el-button>
          <el-button size="small" icon="el-icon-coin" @click="go('/lv/approval/Fin')">财务审批</el-button>
          <el-button size="small" icon="el-icon-setting" @click="go('/lv/approval/Config')">审批配置</el-button>
        </div>
      </div>
      <div class="lv-panel-foot">
        <span class="lv-foot-hint">入口能否打开取决于菜单是否已导入并授权；未授权时跳转会被权限守卫拦下。</span>
      </div>
    </div>
  </div>
</template>

<script>
import { BOX_OPTIONS, DEFAULT_PREFS, readPrefs, writePrefs } from './components/status'

const ROLE_LABELS = {
  admin: '系统管理员',
  firmAdmin: '律所管理员',
  lawyer: '律师',
  assistant: '律师助理',
  finance: '财务',
  readonly: '只读'
}

/**
 * 审批设置：个人身份 / 前端展示偏好 / 流程规则说明 / 权限说明 / 快捷入口。
 *
 * 后端没有「审批偏好」与「流程管理」接口，因此：
 *   - 偏好只落 localStorage（status.js 的 readPrefs / writePrefs）；
 *   - 规则与权限区是只读说明，数据口径来自后端实现与菜单 SQL。
 */
export default {
  name: 'LvApprovalSettings',
  data () {
    return {
      prefs: Object.assign({}, DEFAULT_PREFS),
      boxOptions: BOX_OPTIONS,
      rules: [
        {
          title: '按级顺序流转',
          detail: '流程节点按 seq 从小到大推进；当前节点的审批人处理后，单据进入下一级，直到最后一级通过或任一级驳回。'
        },
        {
          title: '或签与会签',
          detail: '节点 mode=any 为或签，任一审批人处理即推进；mode=all 为会签，需要该节点所有待处理人都处理完才推进。'
        },
        {
          title: '财务复核自动追加',
          detail: '报销 / 采购 / 付款三类单据，当金额大于 5000 元时自动追加「财务复核」节点（角色 finance）；金额不满足则跳过该节点并写审计记录 approval.nodeSkip。'
        },
        {
          title: '加急与排序',
          detail: '待我审批列表中加急单置顶，其余按提交时间正序（越早越靠前）；我发起的、抄送我的、处理过的按提交时间倒序。'
        },
        {
          title: '撤回',
          detail: '仅发起人可撤回，且必须尚无任何节点被处理；撤回后单据状态变为已撤回，流程终止。'
        },
        {
          title: '转审',
          detail: '转审会把当前节点改派给他人，原节点记录为「已转审」并由新审批人继续处理，转审说明会写进审批意见。'
        },
        {
          title: '抄送与已读',
          detail: '抄送人可见单据全文但无审批按钮，需要标记已读；未读数量计入统计卡片的「抄送未读」。'
        },
        {
          title: '关键词检索',
          detail: '后端列表接口只支持 box / typeCode / status，不支持关键词；页面内的搜索框只过滤当前已加载的这一页，翻页后需重新搜索。'
        }
      ],
      permRows: [
        { role: '律所管理员（firmAdmin）', menus: '我的审批、业务审批、行政人事、财务审批、审批配置、审批设置', note: '全部页面' },
        { role: '财务（finance）', menus: '我的审批、业务审批、行政人事、财务审批、审批配置、审批设置', note: '可看配置口径，便于核对金额规则' },
        { role: '律师（lawyer）', menus: '我的审批、业务审批、行政人事、财务审批', note: '不能改配置与个人偏好页' },
        { role: '律师助理（assistant）', menus: '我的审批、业务审批、行政人事、财务审批', note: '同上' },
        { role: '只读（readonly）', menus: '我的审批', note: '仅查看与自己相关的单据' }
      ]
    }
  },
  computed: {
    profile () {
      const getters = (this.$store && this.$store.getters) || {}
      const roles = Array.isArray(getters.roles) ? getters.roles : []
      return {
        nickName: getters.nickName || '',
        userName: getters.name || '',
        userId: getters.id || '',
        deptName: getters.deptName || '',
        roles: roles
      }
    }
  },
  created () {
    this.prefs = readPrefs()
  },
  methods: {
    roleLabel (role) {
      return ROLE_LABELS[role] || role
    },
    savePrefs () {
      const ok = writePrefs(this.prefs)
      if (ok) {
        this.$message({ message: '设置已保存到本机浏览器', type: 'success' })
      } else {
        this.$message({ message: '浏览器本地存储不可用，设置未能保存', type: 'warning' })
      }
    },
    resetPrefs () {
      this.prefs = Object.assign({}, DEFAULT_PREFS)
      writePrefs(this.prefs)
      this.$message({ message: '已恢复默认设置', type: 'success' })
    },
    go (path) {
      if (!this.$router) {
        return
      }
      this.$router.push(path).catch(() => {
        this.$message({ message: '该页面尚未授权或菜单未导入：' + path, type: 'info' })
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

.lv-settings-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;

  .lv-panel + .lv-panel {
    margin-top: 0;
  }
}

.lv-kv {
  display: flex;
  gap: 10px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--lv-line-2);
  font-size: 12.5px;

  &:last-of-type {
    border-bottom: none;
  }
}

.lv-kv-k {
  flex: none;
  width: 72px;
  color: var(--lv-ink-4);
}

.lv-kv-v {
  color: var(--lv-ink);
  word-break: break-word;
}

.lv-role-pill {
  margin: 0 4px 2px 0;
}

.lv-field-120 {
  width: 120px;
}

.lv-field-160 {
  width: 160px;
}

.lv-inline-hint {
  margin-left: 10px;
  font-size: 11.5px;
  color: var(--lv-ink-4);
}

.lv-form-actions {
  display: flex;
  gap: 8px;
  margin: 4px 0 10px 112px;
}

.lv-foot-hint {
  font-size: var(--lv-fs-meta);
  line-height: 1.7;
  color: var(--lv-ink-4);
}

.lv-muted {
  font-size: 12px;
  color: var(--lv-ink-4);
}

.lv-rule-list {
  margin: 0;
  padding-left: 20px;

  li {
    margin-bottom: 9px;
    font-size: 12.5px;
    line-height: 1.75;
    color: var(--lv-ink-3);

    strong {
      margin-right: 8px;
      font-weight: 600;
      color: var(--lv-ink);
    }
  }
}

.lv-shortcuts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

@media (max-width: 960px) {
  .lv-settings-grid {
    grid-template-columns: 1fr;
  }
}
</style>
