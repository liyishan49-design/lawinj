<template>
  <div class="lv-page lv-poll">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">轮询任务 / 信源管理</div>
        <div class="lv-page__case">
          法条库与最高法实务答复库自动联网增量更新 · 官方信源真实抓取，断网静默跳过
        </div>
      </div>
      <div class="lv-toolbar lv-poll__head-ops">
        <span class="lv-poll__stamp">
          <i class="el-icon-link" :class="{ 'is-off': !settings.online }" />
          {{ settings.online ? '网络可用' : '当前离线' }}
        </span>
        <span class="lv-poll__stamp">
          近 7 天新增 <b>{{ settings.recentNew || 0 }}</b> 条
        </span>
        <span v-if="settings.last_sync_at" class="lv-poll__stamp">
          上次巡检 {{ settings.last_sync_at }}
        </span>
        <el-button type="primary" size="mini" icon="el-icon-refresh" :loading="syncing" @click="syncNow">
          立即巡检
        </el-button>
      </div>
    </div>

    <!-- 自动更新设置 -->
    <div class="lv-poll__settings">
      <div class="lv-poll__settings-title">自动更新设置</div>
      <div class="lv-poll__settings-row">
        <label class="lv-poll__field">
          <span>自动联网更新</span>
          <el-switch v-model="form.auto_enabled" active-value="1" inactive-value="0" />
        </label>
        <label class="lv-poll__field">
          <span>启动后检查一次</span>
          <el-switch v-model="form.boot_check" active-value="1" inactive-value="0" />
        </label>
        <label class="lv-poll__field">
          <span>巡检间隔（小时）</span>
          <el-input-number v-model="form.interval_hours" size="mini" :min="1" :max="168" controls-position="right" />
        </label>
        <el-button size="mini" type="primary" :loading="saving" @click="saveSettings">保存设置</el-button>
        <span class="lv-poll__hint">{{ settings.last_sync_result || '尚未执行过自动巡检' }}</span>
      </div>
    </div>

    <!-- 信源列表：全宽平铺，不再挤在单行滚动区里 -->
    <div class="lv-poll__block">
      <div class="lv-poll__block-head">
        <div class="lv-poll__block-title">信源列表 <em>{{ sources.length }}</em></div>
        <div class="lv-poll__block-ops">
          <el-button size="mini" icon="el-icon-refresh-right" :loading="sourcesLoading" @click="loadSources">刷新</el-button>
        </div>
      </div>
      <el-table
        v-loading="sourcesLoading"
        :data="sources"
        size="mini"
        class="lv-dense-table lv-poll__table"
        :empty-text="backendStale ? '当前后端版本较旧（缺少 /lv/kb/sources），换包后即可加载信源' : '暂无信源配置（点右下角「新增信源」或导入默认配置）'"
      >
        <el-table-column label="信源" min-width="220" show-overflow-tooltip>
          <template slot-scope="{ row }">
            <span class="lv-poll__label">{{ row.label }}</span>
            <span class="lv-poll__code">{{ row.code }}</span>
          </template>
        </el-table-column>
        <el-table-column label="地址" min-width="300" show-overflow-tooltip>
          <template slot-scope="{ row }">
            <span class="lv-poll__url">{{ row.url || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="解析器" width="130" prop="parser" show-overflow-tooltip />
        <el-table-column label="间隔" width="140" align="right" class-name="lv-no-wrap">
          <template slot-scope="{ row }">{{ intervalText(row.intervalSec) }}</template>
        </el-table-column>
        <el-table-column label="健康状态" width="150">
          <template slot-scope="{ row }">
            <span class="lv-pill" :class="healthPill(row)">{{ healthText(row) }}</span>
            <span v-if="Number(row.failCount) > 0" class="lv-poll__fail">失败 {{ row.failCount }} 次</span>
            <span v-if="!Number(row.enabled)" class="lv-poll__off">已停用</span>
          </template>
        </el-table-column>
        <el-table-column label="失败原因" min-width="180" show-overflow-tooltip>
          <template slot-scope="{ row }">
            <span class="lv-poll__err">{{ row.lastError || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="上次巡检" width="150" class-name="lv-no-wrap">
          <template slot-scope="{ row }">{{ row.lastRunAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="下次自动探活" width="150" class-name="lv-no-wrap">
          <template slot-scope="{ row }">{{ row.nextRetryAt || (Number(row.enabled) ? '—' : '已停用') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" align="right">
          <template slot-scope="{ row }">
            <el-button
              v-if="!Number(row.enabled)"
              type="text"
              size="mini"
              icon="el-icon-refresh-left"
              @click="toggleSource(row, true)"
            >启用 / 恢复</el-button>
            <el-button
              v-else
              type="text"
              size="mini"
              icon="el-icon-turn-off"
              @click="toggleSource(row, false)"
            >停用</el-button>
            <el-button
              type="text"
              size="mini"
              icon="el-icon-connection"
              :loading="row._testing"
              @click="retest(row)"
            >立即重测</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="sourceErrors.length" class="lv-poll__errors">
        <div v-for="(item, i) in sourceErrors" :key="i">
          <b>{{ item.label }}</b>：{{ item.message }}
        </div>
      </div>
    </div>

    <!-- 巡检日志：全宽表格，空态由 el-table 自己渲染，转圈一定会停 -->
    <div class="lv-poll__block">
      <div class="lv-poll__block-head">
        <div class="lv-poll__block-title">巡检日志 <em>{{ logs.length }}</em></div>
        <div class="lv-poll__block-ops">
          <el-button size="mini" icon="el-icon-refresh-right" :loading="logsLoading" @click="loadLogs">刷新</el-button>
        </div>
      </div>
      <el-table
        v-loading="logsLoading"
        :data="logs"
        size="mini"
        class="lv-dense-table lv-poll__table"
        :empty-text="backendStale ? '当前后端版本较旧（缺少 /lv/kb/logs），换包后即可看到巡检日志' : '暂无巡检记录，点右上角「立即巡检」发起一次真实抓取'"
      >
        <el-table-column label="开始时间" width="165" class-name="lv-no-wrap">
          <template slot-scope="{ row }">{{ row.startedAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="信源" width="180" show-overflow-tooltip>
          <template slot-scope="{ row }">{{ row.sourceLabel || ('#' + row.sourceId) }}</template>
        </el-table-column>
        <el-table-column label="抓取" width="70" align="right" prop="fetched" />
        <el-table-column label="新增" width="70" align="right">
          <template slot-scope="{ row }">
            <span :class="{ 'lv-poll__new': Number(row.inserted) > 0 }">{{ row.inserted }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新" width="70" align="right" prop="updated" />
        <el-table-column label="跳过" width="70" align="right" prop="skipped" />
        <el-table-column label="结果" width="92">
          <template slot-scope="{ row }">
            <span class="lv-pill" :class="resultPill(row.result)">{{ resultText(row.result) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="320" show-overflow-tooltip>
          <template slot-scope="{ row }">{{ row.message || '—' }}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script>
import {
  listKbLogs,
  listKbSources,
  enableKbSource,
  retestKbSource,
  getKbSettings,
  saveKbSettings,
  syncKbSources
} from '@/api/lvheng/kb'

export default {
  name: 'LvKnowledgePoll',
  data() {
    return {
      settings: { online: false, recentNew: 0, auto_enabled: '1', boot_check: '1', interval_hours: 24 },
      form: { auto_enabled: '1', boot_check: '1', interval_hours: 24 },
      sources: [],
      logs: [],
      sourceErrors: [],
      backendStale: false,
      sourcesLoading: false,
      logsLoading: false,
      syncing: false,
      saving: false
    }
  },
  created() {
    this.loadAll()
  },
  methods: {
    loadAll() {
      this.loadSettings()
      this.loadSources()
      this.loadLogs()
    },
    loadSettings() {
      getKbSettings()
        .then((res) => {
          const d = (res && res.data) || {}
          this.settings = Object.assign({}, this.settings, d)
          this.form = {
            auto_enabled: String(d.auto_enabled != null ? d.auto_enabled : '1') === '0' ? '0' : '1',
            boot_check: String(d.boot_check != null ? d.boot_check : '1') === '0' ? '0' : '1',
            interval_hours: Number(d.interval_hours || 24)
          }
        })
        .catch(() => {
          /* 旧后端未升级时静默：页面仍可看日志 */
        })
    },
    loadSources() {
      this.sourcesLoading = true
      listKbSources()
        .then((res) => {
          const rows = (res && res.data) || res || []
          this.sources = (Array.isArray(rows) ? rows : []).map((row) => Object.assign({ _testing: false }, row))
        })
        .catch((e) => {
          this.sources = []
          this.backendStale = true
          this.$message.warning(this.pickMsg(e, '信源列表加载失败，请升级后端服务'))
        })
        .finally(() => {
          this.sourcesLoading = false
        })
    },
    loadLogs() {
      this.logsLoading = true
      listKbLogs()
        .then((res) => {
          const rows = (res && res.data) || []
          this.logs = Array.isArray(rows) ? rows : []
        })
        .catch(() => {
          // 旧后端没有 /lv/kb/logs：不弹错，只标记需要在升级后刷新
          this.backendStale = true
        })
        .finally(() => {
          this.logsLoading = false
        })
    },
    syncNow() {
      this.syncing = true
      syncKbSources()
        .then((res) => {
          const d = (res && res.data) || {}
          if (Array.isArray(d.logs)) {
            this.logs = d.logs
          }
          this.collectErrors(d.results)
          this.$message.success((res && res.msg) || '巡检已完成')
          this.loadSettings()
          this.loadSources()
        })
        .catch((e) => {
          this.$message.error(this.pickMsg(e, '巡检失败'))
        })
        .finally(() => {
          this.syncing = false
        })
    },
    retest(row) {
      if (!row || !row.id) return
      this.$set(row, '_testing', true)
      retestKbSource(row.id)
        .then((res) => {
          const d = (res && res.data) || {}
          this.collectErrors([d])
          const ok = d.status === 'ok'
          const msg = (res && res.msg) || '重测完成'
          if (ok) {
            this.$message.success(msg)
          } else {
            this.$message.warning(msg)
          }
          this.loadSources()
          this.loadSettings()
          this.loadLogs()
        })
        .catch((e) => {
          this.$message.error(this.pickMsg(e, '重测失败'))
        })
        .finally(() => {
          this.$set(row, '_testing', false)
        })
    },
    toggleSource(row, enabled) {
      enableKbSource(row.id, enabled)
        .then(() => {
          this.$message.success(enabled ? '已启用，可点「立即重测」验证连通' : '已停用')
          this.loadSources()
        })
        .catch((e) => this.$message.error(this.pickMsg(e, '操作失败')))
    },
    saveSettings() {
      this.saving = true
      saveKbSettings({
        auto_enabled: this.form.auto_enabled,
        boot_check: this.form.boot_check,
        interval_hours: this.form.interval_hours
      })
        .then((res) => {
          const d = (res && res.data) || {}
          this.settings = Object.assign({}, this.settings, d)
          this.$message.success('设置已保存')
        })
        .catch((e) => this.$message.error(this.pickMsg(e, '保存失败')))
        .finally(() => {
          this.saving = false
        })
    },
    collectErrors(results) {
      const list = Array.isArray(results) ? results : []
      this.sourceErrors = list
        .filter((item) => item && item.status && item.status !== 'ok' && item.message)
        .map((item) => ({ label: item.label || item.code || '-', message: item.message }))
    },
    intervalText(sec) {
      const n = Number(sec || 0)
      if (!n) return '—'
      const day = n / 86400
      if (day >= 1 && day % 1 === 0) return day + ' 天（' + n + 's）'
      if (n >= 3600) return (n / 3600).toFixed(1) + ' 小时'
      return n + ' 秒'
    },
    healthText(row) {
      const h = row.health || 'HEALTHY'
      if (!Number(row.enabled)) return '已停用'
      if (h === 'FAILED') return '待恢复'
      if (h === 'DEGRADED') return '重试中'
      return '正常'
    },
    healthPill(row) {
      const h = row.health || 'HEALTHY'
      if (!Number(row.enabled)) return 'lv-pill--muted'
      if (h === 'FAILED') return 'lv-pill--danger'
      if (h === 'DEGRADED') return 'lv-pill--mid'
      return 'lv-pill--pass'
    },
    statusText(v) {
      if (v === 'ok') return '连通'
      if (v === 'fail') return '失败'
      if (v === 'skip') return '跳过'
      return '未巡检'
    },
    statusPill(v) {
      if (v === 'ok') return 'lv-pill--pass'
      if (v === 'fail') return 'lv-pill--danger'
      if (v === 'skip') return 'lv-pill--muted'
      return 'lv-pill--muted'
    },
    resultText(v) {
      if (v === 'ok') return '成功'
      if (v === 'partial') return '部分'
      return '失败'
    },
    resultPill(v) {
      if (v === 'ok') return 'lv-pill--pass'
      if (v === 'partial') return 'lv-pill--mid'
      return 'lv-pill--danger'
    },
    pickMsg(e, fallback) {
      return (e && (e.message || (e.msg || ''))) || fallback
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-poll__head-ops {
  display: flex;
  align-items: center;
  gap: 14px;
}

.lv-poll__stamp {
  font-size: 12px;
  color: var(--lv-ink-3, #6b7280);
  white-space: nowrap;
}

.lv-poll__stamp b {
  color: var(--lv-seal, #a3231f);
}

.lv-poll__stamp .is-off {
  color: #c0392b;
}

.lv-poll__settings {
  border: 1px solid rgba(0, 0, 0, 0.07);
  border-radius: 4px;
  padding: 10px 14px 12px;
  margin-bottom: 14px;
  background: rgba(0, 0, 0, 0.012);
}

.lv-poll__settings-title {
  font-size: 12.5px;
  font-weight: 600;
  margin-bottom: 8px;
}

.lv-poll__settings-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 20px;
}

.lv-poll__field {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
}

.lv-poll__field > span {
  color: var(--lv-ink-3, #6b7280);
}

.lv-poll__hint {
  font-size: 12px;
  color: var(--lv-ink-3, #6b7280);
}

.lv-poll__block {
  margin-bottom: 18px;
}

.lv-poll__block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.lv-poll__block-title {
  font-size: 12.5px;
  font-weight: 600;
}

.lv-poll__block-title em {
  font-style: normal;
  font-weight: 400;
  color: var(--lv-ink-3, #6b7280);
  margin-left: 6px;
}

.lv-poll__label {
  font-weight: 500;
}

.lv-poll__code {
  margin-left: 8px;
  font-size: 11.5px;
  color: var(--lv-ink-3, #9ca3af);
}

.lv-poll__url {
  font-size: 11.5px;
  color: var(--lv-ink-3, #6b7280);
}

.lv-poll__off {
  margin-left: 6px;
  font-size: 11.5px;
  color: #c0392b;
}

.lv-poll__new {
  color: var(--lv-seal, #a3231f);
  font-weight: 600;
}

.lv-poll__errors {
  margin-top: 8px;
  padding: 8px 12px;
  border-left: 3px solid #c0392b;
  background: rgba(192, 57, 43, 0.05);
  font-size: 12px;
  line-height: 1.7;
  color: #7a2b22;
}

.lv-poll__table ::v-deep .lv-no-wrap .cell,
.lv-poll__table ::v-deep .lv-no-wrap {
  white-space: nowrap;
}
</style>
