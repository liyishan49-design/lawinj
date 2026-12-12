<template>
  <div v-loading="loading" class="lv-page lv-license-page" element-loading-text="读取授权状态…">
    <!-- 页头 -->
    <div class="lv-page-head">
      <div class="lv-head-main">
        <h2 class="lv-page-title">
          授权信息
          <em>LICENSE</em>
        </h2>
        <div class="lv-page-sub">
          本机软件授权与机器码。授权文件与本机机器码绑定，到期后系统进入只读模式（数据仍可查看和导出）。
        </div>
      </div>
      <div class="lv-head-side">
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="refresh">刷新</el-button>
      </div>
    </div>

    <!-- 状态条 -->
    <div class="lv-license-status" :class="'is-' + (mode || 'unknown')">
      <span class="lv-pill" :class="statusPillClass">{{ statusPillText }}</span>
      <span class="lv-license-status-msg">{{ statusMessage }}</span>
      <span class="spacer" />
      <span v-if="mode === 'trial' && status.trialStart" class="lv-license-status-meta">
        试用开始于 {{ status.trialStart }}
      </span>
      <span v-else-if="mode === 'licensed' && status.expire" class="lv-license-status-meta">
        有效期至 {{ status.expire }}
      </span>
    </div>

    <!-- 读取失败提示 -->
    <div v-if="loadError" class="lv-load-error">
      <span>授权状态读取失败，页面显示的数据可能不是最新的。</span>
      <el-button size="mini" type="text" @click="refresh">重试</el-button>
    </div>

    <!-- 主指标（6 张，等高） -->
    <div class="lv-stat-row lv-stat-row--n6">
      <div class="lv-stat">
        <div class="lv-stat-label">授权客户</div>
        <div class="lv-stat-value lv-stat-value--text" :title="status.customer || ''">
          {{ status.customer || '—' }}
        </div>
        <div class="lv-stat-foot">Licensee</div>
      </div>

      <div class="lv-stat">
        <div class="lv-stat-label">版本</div>
        <div class="lv-stat-value lv-stat-value--text">{{ editionText }}</div>
        <div class="lv-stat-foot">{{ status.edition || 'edition' }}</div>
      </div>

      <div class="lv-stat">
        <div class="lv-stat-label">席位</div>
        <div class="lv-stat-value" :class="seatClass">{{ seatText }}</div>
        <div class="lv-stat-foot">{{ seatFoot }}</div>
      </div>

      <div class="lv-stat">
        <div class="lv-stat-label">到期日</div>
        <div class="lv-stat-value lv-stat-value--text">{{ status.expire || '—' }}</div>
        <div class="lv-stat-foot">{{ mode === 'trial' ? '试用到期后进入只读' : 'Expiry date' }}</div>
      </div>

      <div class="lv-stat">
        <div class="lv-stat-label">剩余天数</div>
        <div class="lv-stat-value" :class="daysClass">{{ remainDaysText }}</div>
        <div class="lv-stat-foot">{{ mode === 'trial' ? '试用剩余天数' : 'days left' }}</div>
      </div>

      <div class="lv-stat">
        <div class="lv-stat-label">机器码</div>
        <div class="lv-stat-value lv-stat-value--mono" :title="machineFull">{{ machineShort }}</div>
        <div class="lv-stat-foot">完整机器码见下方</div>
      </div>
    </div>

    <!-- 本机机器码 -->
    <el-card class="lv-license-card" shadow="never">
      <div slot="header" class="lv-card-head">
        <h3 class="lv-card-title">本机机器码 <span class="en">MACHINE ID</span></h3>
      </div>
      <div class="lv-machine-row">
        <code class="lv-machine-code">{{ machineFull || '—' }}</code>
        <el-button size="small" icon="el-icon-document-copy" :disabled="!machineFull" @click="copyMachine">
          复制
        </el-button>
      </div>
      <p class="lv-card-hint">
        把这串机器码发给供应商换取授权文件（.lic）；授权文件与本机一一绑定，换机器需重新申请。
      </p>
      <div v-if="otherCandidates.length" class="lv-machine-alt">
        <span class="lv-machine-alt-label">其他可用机器码</span>
        <code v-for="c in otherCandidates" :key="c" class="lv-machine-alt-code">{{ c }}</code>
      </div>
    </el-card>

    <!-- 导入授权 -->
    <el-card class="lv-license-card" shadow="never">
      <div slot="header" class="lv-card-head">
        <h3 class="lv-card-title">导入授权 <span class="en">IMPORT</span></h3>
        <span class="spacer" />
        <el-tag v-if="!isAdmin" size="mini" type="info">仅管理员可导入</el-tag>
      </div>

      <el-radio-group v-model="importMode" size="small" class="lv-import-mode" @change="resetImport">
        <el-radio-button label="file">选择授权文件</el-radio-button>
        <el-radio-button label="text">粘贴授权内容</el-radio-button>
      </el-radio-group>

      <div v-if="importMode === 'file'" class="lv-import-body">
        <input ref="file" type="file" accept=".lic,.json,.txt" class="lv-file-input" @change="onFile" />
        <el-button size="small" icon="el-icon-folder-opened" @click="pickFile">选择文件</el-button>
        <span class="lv-import-file" :class="{ 'is-empty': !fileName }">
          {{ fileName || '未选择文件（支持 .lic / .json / .txt）' }}
        </span>
      </div>

      <div v-else class="lv-import-body">
        <el-input
          v-model="pasteText"
          type="textarea"
          :rows="6"
          resize="vertical"
          placeholder='把授权文件的全文粘贴到这里，形如 {"payload":"...","signature":"..."}'
        />
      </div>

      <div class="lv-import-actions">
        <el-button
          type="primary"
          size="small"
          icon="el-icon-upload2"
          :loading="importing"
          :disabled="!canImport"
          @click="doImport"
        >
          导入
        </el-button>
        <span class="lv-card-hint">
          {{ isAdmin ? '导入成功后立即生效，无需重启服务。' : '导入授权仅限管理员账号操作。' }}
        </span>
      </div>
    </el-card>

    <!-- 授权范围 -->
    <el-card class="lv-license-card" shadow="never">
      <div slot="header" class="lv-card-head">
        <h3 class="lv-card-title">授权范围 <span class="en">FEATURES</span></h3>
        <span class="spacer" />
        <span class="lv-card-hint">{{ editionText }} · 席位 {{ seatText }}</span>
      </div>
      <div v-if="featureList.length" class="lv-feature-list">
        <el-tag v-for="f in featureList" :key="f.key" size="small" class="lv-feature-tag" :type="f.known ? '' : 'info'">
          {{ f.label }}
        </el-tag>
      </div>
      <p v-else class="lv-card-hint">后端未返回功能清单（features 为空）。</p>
    </el-card>

    <!-- 授权维护（仅管理员） -->
    <el-card v-if="isAdmin" class="lv-license-card lv-danger-card" shadow="never">
      <div slot="header" class="lv-card-head">
        <h3 class="lv-card-title">授权维护 <span class="en">DANGER ZONE</span></h3>
      </div>
      <p class="lv-card-hint">
        移除后会立即退回试用模式：已录入的业务数据不会删除，但超出试用范围的功能会受限。换机器、换客户时再导入新授权文件即可。
      </p>
      <el-button type="danger" size="small" plain icon="el-icon-delete" :loading="removing" @click="doRemove">
        移除授权
      </el-button>
    </el-card>
  </div>
</template>

<script>
import { getLicense, getMachine, importLicense, removeLicense } from '@/api/lvheng/license'

const EDITION_LABEL = {
  enterprise: '企业版',
  professional: '专业版',
  standard: '标准版',
  team: '团队版',
  trial: '试用版'
}

const FEATURE_LABEL = {
  contract: '合同审查',
  approval: '审批流',
  case: '案件台账',
  client: '客户档案',
  seal: '用印台账',
  law: '法条检索',
  draft: '文书撰写',
  member: '成员管理',
  history: '历史记录',
  finance: '财务',
  knowledge: '知识库',
  export: '数据导出'
}

export default {
  name: 'SystemLicense',
  data () {
    return {
      loading: false,
      loadError: false,
      status: {},
      machineInfo: { machine: '', candidates: [] },
      importMode: 'file',
      fileName: '',
      fileText: '',
      pasteText: '',
      importing: false,
      removing: false
    }
  },
  computed: {
    isAdmin () {
      const roles = this.$store.getters.roles || []
      return roles.indexOf('admin') >= 0
    },
    mode () {
      return this.status.mode || ''
    },
    machineFull () {
      return this.machineInfo.machine || this.status.machine || ''
    },
    machineShort () {
      const m = this.machineFull
      if (!m) return '—'
      return m.length > 8 ? m.slice(0, 8) + '…' : m
    },
    otherCandidates () {
      const list = this.machineInfo.candidates || []
      return list.filter(c => c && c !== this.machineFull)
    },
    editionText () {
      const e = this.status.edition
      if (!e) return '—'
      return EDITION_LABEL[e] || e
    },
    seatText () {
      const seats = Number(this.status.seats)
      const used = Number(this.status.used)
      if (!seats || isNaN(seats)) return '—'
      return (isNaN(used) ? 0 : used) + ' / ' + seats
    },
    seatFoot () {
      const seats = Number(this.status.seats)
      const used = Number(this.status.used)
      if (!seats || isNaN(seats)) return 'seats'
      const free = Math.max(0, seats - (isNaN(used) ? 0 : used))
      return '剩余 ' + free + ' 席'
    },
    seatClass () {
      const seats = Number(this.status.seats)
      const used = Number(this.status.used)
      if (!seats || isNaN(seats)) return ''
      if (used >= seats) return 'is-high'
      if (used / seats >= 0.9) return 'is-seal'
      return ''
    },
    remainDays () {
      const raw = this.mode === 'trial' ? this.status.trialDaysLeft : this.status.daysLeft
      const n = Number(raw)
      return isNaN(n) ? null : n
    },
    remainDaysText () {
      return this.remainDays === null ? '—' : String(this.remainDays)
    },
    daysClass () {
      const n = this.remainDays
      if (n === null) return ''
      if (n <= 7) return 'is-high'
      if (n <= 30) return 'is-seal'
      return ''
    },
    statusPillClass () {
      if (this.mode === 'licensed') return 'lv-pill--pass'
      if (this.mode === 'trial') return 'lv-pill--mid'
      if (this.mode === 'expired') return 'lv-pill--high'
      return 'lv-pill--muted'
    },
    statusPillText () {
      if (this.mode === 'licensed') return '已授权'
      if (this.mode === 'trial') {
        return this.remainDays === null ? '试用中' : '试用中 · 还剩 ' + this.remainDays + ' 天'
      }
      if (this.mode === 'expired') return '已到期 · 只读模式'
      return '状态未知'
    },
    statusMessage () {
      if (this.status.message) return this.status.message
      if (this.mode === 'licensed') return '授权有效'
      if (this.mode === 'trial') {
        return this.remainDays === null ? '试用中，到期后进入只读模式' : '试用剩余 ' + this.remainDays + ' 天，到期后进入只读模式'
      }
      if (this.mode === 'expired') return '授权已到期，系统处于只读模式（数据仍可查看和导出）'
      return '未获取到授权状态，请检查后端授权接口。'
    },
    featureList () {
      const arr = this.status.features || []
      return arr.map(key => ({
        key: key,
        label: FEATURE_LABEL[key] || key,
        known: !!FEATURE_LABEL[key]
      }))
    },
    importText () {
      const raw = this.importMode === 'file' ? this.fileText : this.pasteText
      return String(raw || '').trim()
    },
    canImport () {
      return this.isAdmin && !!this.importText && !this.importing
    }
  },
  created () {
    this.loadAll()
  },
  methods: {
    async loadAll () {
      this.loading = true
      this.loadError = false
      await Promise.all([this.loadStatus(), this.loadMachine()])
      this.loading = false
    },
    async loadStatus () {
      try {
        const res = await getLicense()
        this.status = (res && res.data) || {}
      } catch (e) {
        this.loadError = true
      }
    },
    async loadMachine () {
      try {
        const res = await getMachine()
        const d = (res && res.data) || {}
        this.machineInfo = {
          machine: d.machine || '',
          candidates: Array.isArray(d.candidates) ? d.candidates : []
        }
      } catch (e) {
        // 机器码单独失败不影响授权状态展示
        this.machineInfo = { machine: this.status.machine || '', candidates: [] }
      }
    },
    refresh () {
      return this.loadAll()
    },
    pickFile () {
      if (this.$refs.file) this.$refs.file.click()
    },
    onFile (e) {
      const file = e && e.target && e.target.files && e.target.files[0]
      if (!file) {
        this.fileName = ''
        this.fileText = ''
        return
      }
      const reader = new FileReader()
      reader.onload = ev => {
        this.fileText = String((ev && ev.target && ev.target.result) || '')
        this.fileName = file.name
      }
      reader.onerror = () => {
        this.fileName = ''
        this.fileText = ''
        this.$message.error('文件读取失败，请重新选择')
      }
      reader.readAsText(file)
      if (e && e.target) e.target.value = ''
    },
    resetImport () {
      this.fileName = ''
      this.fileText = ''
    },
    async doImport () {
      if (!this.isAdmin) {
        this.$message.warning('导入授权仅限管理员账号')
        return
      }
      const text = this.importText
      if (!text) {
        this.$message.warning('请先选择授权文件，或粘贴授权内容')
        return
      }
      this.importing = true
      try {
        const res = await importLicense(text)
        const d = (res && res.data) || {}
        this.$message.success(d.message || '授权导入成功')
        this.resetImport()
        this.pasteText = ''
        await this.loadAll()
        this.notifyChanged()
      } catch (e) {
        this.$message.error(this.errMsg(e, '导入失败：请确认授权文件完整且与本机机器码匹配'))
      } finally {
        this.importing = false
      }
    },
    doRemove () {
      this.$confirm(
        '移除后会立即退回试用模式：已录入的业务数据不会删除，但超出试用范围的功能会受限。确定移除本机授权？',
        '移除授权',
        { type: 'warning', confirmButtonText: '确定移除', cancelButtonText: '取消' }
      ).then(async () => {
        this.removing = true
        try {
          await removeLicense()
          this.$message.success('已移除授权，当前为试用模式')
          await this.loadAll()
          this.notifyChanged()
        } catch (e) {
          this.$message.error(this.errMsg(e, '移除授权失败，请稍后重试'))
        } finally {
          this.removing = false
        }
      }).catch(() => {})
    },
    errMsg (e, fallback) {
      const msg = e && e.message
      return msg && msg !== 'error' ? msg : fallback
    },
    notifyChanged () {
      try {
        window.dispatchEvent(new CustomEvent('lv-license-changed'))
      } catch (e) {
        // 老浏览器不支持 CustomEvent 构造时忽略，横幅仍会按 30 分钟轮询刷新
      }
    },
    copyMachine () {
      const text = this.machineFull
      if (!text) {
        this.$message.warning('暂无可复制的机器码')
        return
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(() => {
          this.$message.success('机器码已复制')
        }).catch(() => {
          this.copyMachineLegacy(text)
        })
        return
      }
      this.copyMachineLegacy(text)
    },
    copyMachineLegacy (text) {
      let ok = false
      try {
        const ta = document.createElement('textarea')
        ta.value = text
        ta.setAttribute('readonly', 'readonly')
        ta.style.position = 'fixed'
        ta.style.top = '-1000px'
        ta.style.opacity = '0'
        document.body.appendChild(ta)
        ta.select()
        ta.setSelectionRange(0, text.length)
        ok = document.execCommand('copy')
        document.body.removeChild(ta)
      } catch (e) {
        ok = false
      }
      if (ok) {
        this.$message.success('机器码已复制')
      } else {
        this.$message.error('复制失败，请手动选中机器码后复制')
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-license-page {
  .lv-head-side {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  /* 主指标里的长文本（客户名 / 日期 / 机器码）压到与卡片节奏一致 */
  .lv-stat-value--text {
    font-size: var(--lv-fs-lead);
    line-height: 1.35;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .lv-stat-value--mono {
    font-family: var(--lv-mono);
    font-size: 15px;
    letter-spacing: 0.04em;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  /* ---------------- 状态条 ---------------- */
  .lv-license-status {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
    margin-bottom: 16px;
    padding: 11px 16px;
    border: 1px solid var(--lv-line);
    border-left: 3px solid var(--lv-line-3);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface);
    box-shadow: var(--lv-shadow-xs);
    font-size: var(--lv-fs-body);
    color: var(--lv-ink-2);
  }

  .lv-license-status.is-licensed {
    border-left-color: var(--lv-pass);
    background: var(--lv-pass-bg);
  }

  .lv-license-status.is-trial {
    border-left-color: var(--lv-mid);
    background: var(--lv-mid-bg);
  }

  .lv-license-status.is-expired {
    border-left-color: var(--lv-high);
    background: var(--lv-high-bg);
  }

  .lv-license-status-msg {
    color: var(--lv-ink-2);
    line-height: 1.6;
  }

  .lv-license-status-meta {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
    font-variant-numeric: tabular-nums;
  }

  .lv-load-error {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 16px;
    padding: 9px 14px;
    border: 1px solid var(--lv-high);
    border-radius: var(--lv-r-sm);
    background: var(--lv-high-bg);
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-2);
  }

  /* ---------------- 卡片 ---------------- */
  .lv-license-card {
    border-radius: var(--lv-r-md);

    & + .lv-license-card {
      margin-top: 16px;
    }

    ::v-deep .el-card__body {
      padding: 16px 18px;
    }
  }

  .lv-card-head {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0;
  }

  .lv-card-title {
    display: flex;
    align-items: baseline;
    gap: 8px;
    margin: 0;
    font-family: var(--lv-serif);
    font-size: var(--lv-fs-h3);
    font-weight: 600;
    color: var(--lv-ink);
    white-space: nowrap;

    .en {
      font-family: var(--lv-sans);
      font-size: 11px;
      font-weight: 400;
      letter-spacing: 0.14em;
      color: var(--lv-ink-4);
    }
  }

  .lv-card-hint {
    margin: 0;
    font-size: var(--lv-fs-meta);
    line-height: 1.7;
    color: var(--lv-ink-4);
  }

  /* ---------------- 机器码 ---------------- */
  .lv-machine-row {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
  }

  .lv-machine-code {
    display: inline-block;
    padding: 9px 14px;
    border: 1px dashed var(--lv-line-3);
    border-radius: var(--lv-r-sm);
    background: var(--lv-surface-2);
    font-family: var(--lv-mono);
    font-size: 16px;
    letter-spacing: 0.08em;
    color: var(--lv-ink);
    word-break: break-all;
    user-select: all;
  }

  .lv-machine-row + .lv-card-hint {
    margin-top: 10px;
  }

  .lv-machine-alt {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    margin-top: 10px;
  }

  .lv-machine-alt-label {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-4);
  }

  .lv-machine-alt-code {
    padding: 2px 7px;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-xs);
    background: var(--lv-surface-2);
    font-family: var(--lv-mono);
    font-size: 11.5px;
    color: var(--lv-ink-3);
  }

  /* ---------------- 导入 ---------------- */
  .lv-import-mode {
    margin-bottom: 14px;
  }

  .lv-import-body {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
  }

  .lv-file-input {
    display: none;
  }

  .lv-import-file {
    font-size: var(--lv-fs-meta);
    color: var(--lv-ink-3);
    word-break: break-all;

    &.is-empty {
      color: var(--lv-ink-4);
    }
  }

  .lv-import-actions {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
    margin-top: 14px;
    padding-top: 14px;
    border-top: 1px solid var(--lv-line-2);
  }

  /* ---------------- 授权范围 ---------------- */
  .lv-feature-list {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  .lv-feature-tag {
    font-family: var(--lv-sans);
  }

  /* ---------------- 维护 ---------------- */
  .lv-danger-card {
    border-left: 3px solid var(--lv-high);

    .lv-card-hint {
      margin-bottom: 12px;
    }
  }
}

@media (max-width: 900px) {
  .lv-license-page {
    .lv-stat-value--text,
    .lv-stat-value--mono {
      font-size: var(--lv-fs-body);
    }

    .lv-machine-code {
      font-size: 13px;
    }
  }
}
</style>
