<template>
  <div class="lv-page lv-archive">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">常顾月报与结案归档</div>
        <div class="lv-page__sub">常年法律顾问工时按月汇总并出具 Word 月报；结案时按「诉讼文书 / 证据材料 / 庭审笔录 / 裁判文书」四分册打包电子卷宗</div>
      </div>
    </div>

    <el-tabs v-model="tab" class="lv-archive__tabs">
      <!-- 常顾工时月报 -->
      <el-tab-pane label="常顾工时月报" name="retainer">
        <div class="lv-archive__bar">
          <el-date-picker v-model="month" type="month" size="mini" value-format="yyyy-MM" placeholder="选择月份" style="width:130px" @change="loadRetainer" />
          <el-input v-model="form.clientName" size="mini" placeholder="顾问单位" style="width:200px" />
          <el-date-picker v-model="form.workDate" type="date" size="mini" value-format="yyyy-MM-dd" placeholder="工作日期" style="width:140px" />
          <el-input v-model="form.lawyer" size="mini" placeholder="承办人" style="width:110px" />
          <el-input v-model="form.hours" size="mini" placeholder="工时" style="width:80px" />
          <el-input v-model="form.item" size="mini" placeholder="工作事项，如：合同审查" style="width:200px" />
          <el-input v-model="form.note" size="mini" placeholder="备注" style="width:160px" />
          <el-switch v-model="form.billable" active-text="计费" />
          <el-button size="mini" type="primary" @click="addRetainer">登记</el-button>
          <el-button size="mini" icon="el-icon-download" :disabled="!rows.length" @click="exportMonthly">导出月报</el-button>
        </div>

        <div class="lv-archive__stats">
          <span>本月工时 <b>{{ summary.totalHours || 0 }}</b> 小时</span>
          <span>服务单位 <b>{{ summary.clientCount || 0 }}</b> 家</span>
          <span>工作记录 <b>{{ summary.entryCount || 0 }}</b> 条</span>
          <span class="lv-archive__stat-inline">
            按客户：<em v-for="c in (summary.byClient || [])" :key="c.name">{{ c.name }} {{ c.hours }}h</em>
          </span>
        </div>

        <el-table :data="rows" size="mini" class="lv-dense-table" border height="calc(100% - 92px)">
          <el-table-column prop="workDate" label="日期" width="110" />
          <el-table-column prop="clientName" label="顾问单位" min-width="200" show-overflow-tooltip />
          <el-table-column prop="lawyer" label="承办人" width="100" />
          <el-table-column label="工时" width="80" align="right">
            <template slot-scope="s">{{ Number(s.row.hours || 0).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column prop="item" label="工作事项" min-width="240" show-overflow-tooltip />
          <el-table-column prop="note" label="备注" min-width="160" show-overflow-tooltip />
          <el-table-column label="计费" width="70" align="center">
            <template slot-scope="s">
              <el-tag v-if="String(s.row.billable) === '1'" size="mini" type="success" effect="plain">是</el-tag>
              <span v-else class="lv-archive__no">否</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="70" fixed="right">
            <template slot-scope="s">
              <el-button type="text" size="mini" @click="removeRetainer(s.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 结案电子卷宗 -->
      <el-tab-pane label="结案电子卷宗" name="archive">
        <div class="lv-archive__bar">
          <span v-if="caseStore.hasCase" class="lv-archive__case">
            当前案件：{{ caseStore.label }}<span v-if="caseStore.caseNo"> {{ caseStore.caseNo }}</span>
          </span>
          <span v-else class="lv-archive__case lv-archive__case--warn">请先在顶栏选择案件</span>
          <el-button size="mini" icon="el-icon-magic-stick" :disabled="!caseId" :loading="autoing" @click="doAuto">自动归类</el-button>
          <el-checkbox v-model="replaceAuto" class="lv-archive__replace">覆盖已有自动项</el-checkbox>
          <el-button size="mini" icon="el-icon-plus" :disabled="!caseId" @click="openAdd">手动添加</el-button>
          <el-button size="mini" type="primary" icon="el-icon-folder-opened" :disabled="!caseId || !total" @click="exportZip">打包电子卷宗</el-button>
          <span class="lv-archive__hint">共 {{ total }} 份材料 · 空白分册也会保留目录</span>
        </div>

        <el-empty v-if="!caseId" description="请先在顶栏选择当前案件" :image-size="90" />
        <div v-else class="lv-archive__volumes">
          <div v-for="v in volumes" :key="v" class="lv-archive__volume">
            <div class="lv-archive__volume-head">
              <span class="lv-archive__volume-name">{{ v }}</span>
              <span class="lv-archive__volume-count">{{ (grouped[v] || []).length }} 份</span>
            </div>
            <el-table :data="grouped[v] || []" size="mini" class="lv-dense-table" border height="190">
              <el-table-column prop="docName" label="材料名称" min-width="220" show-overflow-tooltip />
              <el-table-column label="来源" width="76" align="center">
                <template slot-scope="s">
                  <el-tag size="mini" :type="s.row.source === 'auto' ? 'info' : 'success'" effect="plain">{{ s.row.source === 'auto' ? '自动' : '手动' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="66">
                <template slot-scope="s">
                  <el-button type="text" size="mini" @click="removeVolume(s.row)">移除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog :visible.sync="addOpen" title="手动添加卷宗材料" width="520px" append-to-body>
      <el-form label-width="80px" size="small">
        <el-form-item label="分册">
          <el-select v-model="addForm.volume" style="width:100%">
            <el-option v-for="v in volumes" :key="v" :label="v" :value="v" />
          </el-select>
        </el-form-item>
        <el-form-item label="材料名称"><el-input v-model="addForm.docName" placeholder="如：起诉状（2026-11-18）" /></el-form-item>
        <el-form-item label="文件路径"><el-input v-model="addForm.docPath" placeholder="相对 data/files 的路径，可留空" /></el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="addOpen = false">取消</el-button>
        <el-button type="primary" size="small" @click="saveAdd">保存</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { retainerList, saveRetainer, delRetainer, retainerSummary, monthlyWord, volumeList, saveVolume, delVolume, autoClassify, volumeZip } from '@/api/lvheng/archive'
import { saveBlob } from '@/lvheng/workbench/download'

export default {
  name: 'LvArchiveReport',
  data() {
    const d = new Date()
    const m = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0')
    return {
      tab: 'retainer',
      month: m,
      form: { clientName: '', workDate: '', lawyer: '', hours: '', item: '', note: '', billable: true },
      rows: [],
      summary: {},
      volumes: ['诉讼文书', '证据材料', '庭审笔录', '裁判文书'],
      grouped: {},
      total: 0,
      autoing: false,
      replaceAuto: true,
      addOpen: false,
      addForm: { volume: '诉讼文书', docName: '', docPath: '' }
    }
  },
  computed: {
    caseId() {
      return useCurrentCaseStore().caseId
    },
    caseStore() {
      return useCurrentCaseStore()
    }
  },
  watch: {
    tab(v) {
      if (v === 'archive' && this.caseId) this.loadVolumes()
    },
    caseId(v) {
      if (v && this.tab === 'archive') this.loadVolumes()
    }
  },
  mounted() {
    this.loadRetainer()
  },
  methods: {
    loadRetainer() {
      if (!this.month) return
      retainerList({ month: this.month, pageNum: 1, pageSize: 200 }).then(res => {
        this.rows = res.rows || []
      })
      retainerSummary(this.month).then(res => {
        this.summary = res.data || {}
      })
    },
    addRetainer() {
      if (!this.form.clientName || !this.form.workDate) {
        this.$message.warning('请填写顾问单位与工作日期')
        return
      }
      saveRetainer(Object.assign({}, this.form)).then(() => {
        this.$message.success('已登记')
        this.form.item = ''
        this.form.note = ''
        this.form.hours = ''
        this.loadRetainer()
      })
    },
    removeRetainer(row) {
      this.$confirm('删除该条工时记录？', '提示', { type: 'warning' })
        .then(() => delRetainer(row.id))
        .then(() => {
          this.$message.success('已删除')
          this.loadRetainer()
        })
        .catch(() => {})
    },
    exportMonthly() {
      monthlyWord(this.month).then(blob => {
        saveBlob(blob, '顾问服务工时月报_' + this.month + '.docx', this)
      })
    },
    loadVolumes() {
      volumeList(this.caseId).then(res => {
        const d = res.data || {}
        this.grouped = d.grouped || {}
        this.volumes = d.volumes || this.volumes
        this.total = d.total || 0
      })
    },
    doAuto() {
      this.autoing = true
      autoClassify({ caseId: this.caseId, replace: this.replaceAuto })
        .then(res => {
          this.$message.success((res.data && res.data.added) ? '自动归类完成，新增 ' + res.data.added + ' 份' : '自动归类完成，无新增材料')
          this.loadVolumes()
        })
        .catch(err => this.$message.error(err && err.msg ? err.msg : '归类失败'))
        .finally(() => {
          this.autoing = false
        })
    },
    openAdd() {
      this.addForm = { volume: '诉讼文书', docName: '', docPath: '' }
      this.addOpen = true
    },
    saveAdd() {
      if (!this.addForm.docName) {
        this.$message.warning('请填写材料名称')
        return
      }
      saveVolume({ caseId: this.caseId, volume: this.addForm.volume, docName: this.addForm.docName, docPath: this.addForm.docPath, source: 'manual' }).then(() => {
        this.$message.success('已添加')
        this.addOpen = false
        this.loadVolumes()
      })
    },
    removeVolume(row) {
      this.$confirm('从卷宗中移除该材料？', '提示', { type: 'warning' })
        .then(() => delVolume(row.id))
        .then(() => {
          this.$message.success('已移除')
          this.loadVolumes()
        })
        .catch(() => {})
    },
    exportZip() {
      volumeZip(this.caseId).then(blob => {
        if (saveBlob(blob, '电子卷宗_' + (this.caseStore.caseNo || this.caseStore.caseName || '') + '.zip', this)) {
          this.$message.success('已打包电子卷宗（四分册 + 卷宗目录）')
        }
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-archive {
  display: flex;
  flex-direction: column;
  min-height: 0;

  &__bar {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    padding-bottom: 8px;
  }
  &__stats {
    display: flex;
    align-items: baseline;
    gap: 18px;
    flex-wrap: wrap;
    padding: 2px 0 10px;
    font-size: 12.5px;
    color: var(--lv-ink-3);
    b {
      color: var(--lv-seal);
      font-size: 15px;
    }
    em {
      font-style: normal;
      margin-right: 10px;
      color: var(--lv-ink-2);
    }
  }
  &__stat-inline {
    flex: 1;
    min-width: 220px;
  }
  &__case {
    font-size: 12.5px;
    color: var(--lv-ink-2);
    &--warn {
      color: var(--lv-seal);
    }
  }
  &__hint {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }
  &__replace {
    font-size: 12px;
  }
  &__no {
    color: var(--lv-ink-4);
    font-size: 11.5px;
  }
  &__volumes {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }
  &__volume {
    min-width: 0;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-md);
    overflow: hidden;
    background: var(--lv-surface);
  }
  &__volume-head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    padding: 8px 12px;
    border-bottom: 1px solid var(--lv-line-2);
    background: var(--lv-th-bg);
  }
  &__volume-name {
    font-size: 12.5px;
    font-weight: 600;
    color: var(--lv-ink);
  }
  &__volume-count {
    font-size: 11.5px;
    color: var(--lv-ink-4);
  }
}
@media (max-width: 1279px) {
  .lv-archive__volumes {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
