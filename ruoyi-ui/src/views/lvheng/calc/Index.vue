<template>
  <div class="lv-page">
    <div class="lv-page__head">
      <div class="lv-page__title">
        精算
        <span class="lv-page__sub">工伤待遇 / 劳动争议 · 社平基数与地区口径内置</span>
      </div>
      <div class="lv-page__case" :class="{ 'is-empty': !caseStore.hasCase }">
        <i class="el-icon-folder-opened" />
        <span>{{ caseStore.label }}</span>
      </div>
    </div>

    <div class="lv-toolbar">
      <el-radio-group v-model="module" size="mini" @change="onModule">
        <el-radio-button label="injury">工伤待遇</el-radio-button>
        <el-radio-button label="labor">劳动争议</el-radio-button>
      </el-radio-group>
      <el-select v-model="form.region" size="mini" style="width: 150px" filterable placeholder="地区" @change="applyRegion">
        <el-option v-for="r in regions" :key="r.code" :label="r.name" :value="r.code">
          <span>{{ r.name }}</span>
          <span class="lv-muted" style="float:right">{{ r.socialAvgWage }}</span>
        </el-option>
      </el-select>
      <span class="lv-muted" v-if="regionMeta">
        社平 {{ regionMeta.socialAvgWage }} · 最低 {{ regionMeta.minWage }} · 口径年 {{ regionMeta.effectiveYear }}
        <el-tag v-if="regionMeta.verified" size="mini" type="success" style="margin-left:6px">已核</el-tag>
      </span>
      <span class="lv-toolbar__grow" />
      <el-button size="mini" icon="el-icon-document-checked" :disabled="!caseStore.hasCase" @click="doSaveProfile">保存档案</el-button>
      <el-button size="mini" type="primary" icon="el-icon-s-operation" :disabled="!caseStore.hasCase" :loading="previewing" @click="doPreview">试算</el-button>
      <el-button size="mini" icon="el-icon-folder-add" :disabled="!preview" :loading="saving" @click="doSave">保存结果</el-button>
      <el-button size="mini" icon="el-icon-document-copy" :disabled="!savedId" @click="toDocument">转文书</el-button>
    </div>

    <div class="lv-split">
      <div class="lv-split__main lv-calc-form">
        <el-form :model="form" label-width="86px" size="mini" class="lv-form-grid">
          <div class="lv-form-section">基础信息</div>
          <el-form-item label="劳动者"><el-input v-model="form.workerName" placeholder="姓名" /></el-form-item>
          <el-form-item label="用人单位"><el-input v-model="form.employerName" placeholder="单位全称" /></el-form-item>
          <el-form-item label="岗位"><el-input v-model="form.position" placeholder="如 装配工" /></el-form-item>
          <el-form-item label="月工资"><el-input v-model="form.wageMonthly" placeholder="元" /></el-form-item>
          <el-form-item label="入职日期"><el-date-picker v-model="form.entryDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item>
          <el-form-item label="离职日期"><el-date-picker v-model="form.leaveDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item>
          <el-form-item label="已参保">
            <el-switch v-model="form.insurancePaid" active-value="1" inactive-value="0" />
          </el-form-item>
          <el-form-item label="已解除">
            <el-switch v-model="form.terminated" active-value="1" inactive-value="0" />
          </el-form-item>
          <el-form-item label="解除类型">
            <el-select v-model="form.terminationType" style="width:100%">
              <el-option label="违法解除" value="illegal" />
              <el-option label="协商一致" value="negotiated" />
              <el-option label="无过失性辞退" value="no_fault" />
              <el-option label="合同到期" value="expire" />
              <el-option label="劳动者辞职" value="resign" />
            </el-select>
          </el-form-item>
          <el-form-item label="违法解除">
            <el-switch v-model="form.illegalTermination" active-value="1" inactive-value="0" />
          </el-form-item>

          <template v-if="module === 'injury'">
            <div class="lv-form-section">工伤事实</div>
            <el-form-item label="受伤日期"><el-date-picker v-model="form.injuryDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item>
            <el-form-item label="伤残等级">
              <el-select v-model="form.disabilityLevel" style="width:100%" placeholder="1-10 级">
                <el-option v-for="n in 10" :key="n" :label="n + ' 级'" :value="n" />
              </el-select>
            </el-form-item>
            <el-form-item label="医疗费"><el-input v-model="form.medicalFee" placeholder="据实" /></el-form-item>
            <el-form-item label="住院天数"><el-input v-model="form.hospitalDays" /></el-form-item>
            <el-form-item label="护理天数"><el-input v-model="form.nursingDays" /></el-form-item>
            <el-form-item label="停工留薪"><el-input v-model="form.stopWorkMonths" placeholder="月" /></el-form-item>
            <el-form-item label="交通食宿"><el-input v-model="form.transportFee" /></el-form-item>
            <el-form-item label="仲裁费"><el-input v-model="form.arbitrationCommission" /></el-form-item>
          </template>

          <template v-else>
            <div class="lv-form-section">劳动诉求</div>
            <el-form-item label="未签合同"><el-input v-model="form.unsignedMonths" placeholder="月（上限 11）" /></el-form-item>
            <el-form-item label="平日加班"><el-input v-model="form.overtimeWeekday" placeholder="小时" /></el-form-item>
            <el-form-item label="休息日加班"><el-input v-model="form.overtimeWeekend" placeholder="小时" /></el-form-item>
            <el-form-item label="法定假加班"><el-input v-model="form.overtimeHoliday" placeholder="小时" /></el-form-item>
            <el-form-item label="未休年假"><el-input v-model="form.annualLeaveDays" placeholder="天" /></el-form-item>
            <el-form-item label="拖欠工资"><el-input v-model="form.arrearsWage" placeholder="元" /></el-form-item>
            <el-form-item label="仲裁费"><el-input v-model="form.arbitrationCommission" /></el-form-item>
          </template>
        </el-form>
        <div v-if="form.note || regionMeta" class="lv-calc-basis">
          <div v-if="regionMeta"><b>地区依据：</b>{{ regionMeta.basis }}</div>
          <div v-if="regionMeta && regionMeta.note"><b>备注：</b>{{ regionMeta.note }}</div>
        </div>
      </div>

      <div class="lv-split__aside lv-calc-result">
        <div v-loading="previewing" class="lv-calc-panel">
          <div v-if="!preview" class="lv-calc-empty">
            <i class="el-icon-s-operation" />
            <p>填好事实后点「试算」</p>
            <span>基数自动按「本人工资」封顶 社平×3、托底 社平×60%</span>
          </div>
          <template v-else>
            <div class="lv-calc-total">
              <label>合计</label>
              <b>{{ money(preview.total) }}</b>
              <em>{{ preview.total_upper }}</em>
            </div>
            <div class="lv-calc-meta">
              <span>基数 {{ money(preview.meta.base_wage) }}</span>
              <span>封顶 {{ money(preview.meta.cap) }}</span>
              <span>托底 {{ money(preview.meta.floor) }}</span>
              <span>工龄 {{ preview.meta.tenure_years }} 年</span>
              <span v-if="preview.meta.comp_years">补偿年限 {{ preview.meta.comp_years }}</span>
            </div>
            <div class="lv-calc-meta">
              <span>基金承担 {{ money(preview.fund_total) }}</span>
              <span>单位承担 {{ money(preview.employer_total) }}</span>
              <span>{{ preview.meta.insured ? '已参保' : '未参保（单位全额）' }}</span>
            </div>

            <div class="lv-calc-items">
              <div v-for="it in preview.items" :key="it.key" class="lv-calc-item">
                <div class="lv-calc-item__l">
                  <span>{{ it.label }}</span>
                  <em>{{ it.formula }}</em>
                </div>
                <b>{{ money(it.amount) }}</b>
              </div>
            </div>

            <div v-if="preview.monthly_items && preview.monthly_items.length" class="lv-calc-items is-monthly">
              <div class="lv-calc-items__head">按月给付（不计入一次性合计）</div>
              <div v-for="it in preview.monthly_items" :key="it.key" class="lv-calc-item">
                <div class="lv-calc-item__l">
                  <span>{{ it.label }}</span>
                  <em>{{ it.formula }}</em>
                </div>
                <b>{{ money(it.amount) }}/月</b>
              </div>
            </div>

            <div v-if="preview.warnings && preview.warnings.length" class="lv-calc-warn">
              <div v-for="(w, i) in preview.warnings" :key="i"><i class="el-icon-warning" /> {{ w }}</div>
            </div>
          </template>
        </div>
      </div>
    </div>

    <el-dialog title="赔偿项目计算清单（可编辑 · 可插答复）" :visible.sync="docOpen" width="760px" append-to-body custom-class="lv-calc-doc-dialog">
      <div class="lv-editor-askbar">
        <span class="lv-editor-askbar__hint">{{ docId ? '文书 #' + docId + ' · 正文可在下方直接修改' : '未存档' }}</span>
        <el-button size="mini" type="text" icon="el-icon-search" @click="askKb">查最高法实务答复</el-button>
      </div>
      <el-input
        v-model="docText"
        type="textarea"
        :rows="18"
        data-lv-editable
        class="lv-calc-doc-edit"
        placeholder="计算清单正文"
      />
      <div slot="footer">
        <el-button size="small" @click="docOpen = false">关 闭</el-button>
        <el-button size="small" type="primary" icon="el-icon-document-copy" @click="copyDocText">复制清单</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import {
  listRegions,
  getLaborProfile,
  saveLaborProfile,
  previewCalc,
  saveCalc,
  calcToDocument
} from '@/api/lvheng/calc'
import { getDocument } from '@/api/lvheng/docgen'
import { copyText } from '@/lvheng/utils'
import { openKbWithContext } from '@/lvheng/workbench/kb-open'
import editableMixin from '@/lvheng/workbench/editable'

function emptyForm() {
  return {
    region: '',
    workerName: '',
    employerName: '',
    position: '',
    wageMonthly: '',
    entryDate: '',
    leaveDate: '',
    insurancePaid: '1',
    terminated: '0',
    terminationType: 'none',
    illegalTermination: '0',
    injuryDate: '',
    disabilityLevel: '',
    medicalFee: '',
    hospitalDays: '',
    nursingDays: '',
    stopWorkMonths: '',
    transportFee: '',
    unsignedMonths: '',
    overtimeWeekday: '',
    overtimeWeekend: '',
    overtimeHoliday: '',
    annualLeaveDays: '',
    arrearsWage: '',
    arbitrationCommission: '',
    note: ''
  }
}

export default {
  mixins: [editableMixin],
  name: 'LvCalcIndex',
  data() {
    return {
      docOpen: false,
      docText: '',
      docId: null,
      module: 'injury',
      regions: [],
      regionMeta: null,
      form: emptyForm(),
      preview: null,
      previewing: false,
      saving: false,
      savedId: null
    }
  },
  computed: {
    caseStore() {
      return useCurrentCaseStore()
    }
  },
  watch: {
    'caseStore.caseId'() {
      this.loadProfile()
    }
  },
  async mounted() {
    await this.caseStore.ensure()
    listRegions()
      .then((res) => {
        this.regions = (res && res.data) || []
      })
      .catch(() => {})
    this.loadProfile()
  },
  methods: {
    money(v) {
      const n = Number(v)
      if (isNaN(n)) return '—'
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    loadProfile() {
      this.preview = null
      this.savedId = null
      if (!this.caseStore.caseId) return
      getLaborProfile(this.caseStore.caseId)
        .then((res) => {
          const d = (res && res.data) || {}
          const merged = Object.assign(emptyForm(), {})
          Object.keys(merged).forEach((k) => {
            if (d[k] !== undefined && d[k] !== null) merged[k] = d[k]
          })
          merged.region = d.region || (d.regionMeta && d.regionMeta.code) || ''
          this.form = merged
          this.regionMeta = d.regionMeta || null
          if (d.caseTypeCode === 'labor' || d.caseTypeCode === 'injury') {
            this.module = d.caseTypeCode
          }
        })
        .catch(() => {})
    },
    applyRegion(code) {
      const r = this.regions.filter((x) => x.code === code)[0]
      this.regionMeta = r || null
      if (r && r.subsidyBase === 'social_avg_wage') {
        this.form.socialAvgWage = r.socialAvgWage
      }
    },
    onModule() {
      this.preview = null
      this.savedId = null
    },
    buildPayload() {
      const payload = Object.assign({}, this.form)
      payload.caseId = this.caseStore.caseId
      payload.caseTypeCode = this.module
      payload.module = this.module
      return payload
    },
    doPreview() {
      if (!this.caseStore.caseId) {
        this.$message.warning('请先在顶部选择当前案件')
        return
      }
      this.previewing = true
      previewCalc(this.buildPayload())
        .then((res) => {
          this.preview = (res && res.data) || null
          this.savedId = null
        })
        .catch(() => {})
        .finally(() => {
          this.previewing = false
        })
    },
    doSaveProfile() {
      if (!this.caseStore.caseId) return
      saveLaborProfile(this.buildPayload())
        .then(() => this.$message.success('劳动/工伤档案已保存到案件'))
        .catch(() => {})
    },
    doSave() {
      if (!this.preview) return
      const payload = this.buildPayload()
      payload.title = (this.module === 'injury' ? '工伤精算·' : '劳动争议精算·') + (this.caseStore.caseName || '案件')
      this.saving = true
      saveCalc(payload)
        .then((res) => {
          const d = (res && res.data) || {}
          this.savedId = d.id || null
          this.$message.success('精算结果已保存（#' + (d.id || '—') + '）')
        })
        .catch(() => {})
        .finally(() => {
          this.saving = false
        })
    },
    toDocument() {
      if (!this.savedId) return
      calcToDocument(this.savedId)
        .then((res) => {
          const d = (res && res.data) || {}
          this.docId = d.docId || null
          this.$message.success('已生成计算清单文书（#' + (this.docId || '—') + '）')
          if (this.docId) {
            return getDocument(this.docId).then((r2) => {
              const doc = (r2 && r2.data) || {}
              this.docText = doc.content || ''
              this.docOpen = true
            })
          }
          return null
        })
        .catch(() => {})
    },
    askKb() {
      openKbWithContext('计算清单')
    },
    copyDocText() {
      copyText(this.docText || '').then((ok) => {
        if (ok) this.$message.success('已复制计算清单')
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-calc-form {
  padding: 6px 10px 16px;
  overflow: auto;
}

.lv-calc-basis {
  margin: 8px 4px 0;
  padding: 8px 10px;
  background: #fbfaf7;
  border-left: 3px solid #d8cfc0;
  font-size: 11.5px;
  line-height: 1.8;
  color: #6b7480;
}

.lv-calc-panel {
  padding: 10px 12px 20px;
  overflow: auto;
  height: 100%;
}

.lv-calc-empty {
  text-align: center;
  color: #9aa3af;
  padding: 60px 20px;

  i {
    font-size: 30px;
    opacity: 0.5;
  }

  p {
    margin: 10px 0 4px;
    font-size: 13px;
    color: #6b7480;
  }

  span {
    font-size: 11.5px;
  }
}

.lv-calc-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 11.5px;
  color: #6b7480;
  padding: 6px 0;
}

.lv-calc-items {
  margin-top: 8px;
  border-top: 1px dashed #e8eaed;

  &__head {
    font-size: 11.5px;
    color: #98a0ab;
    padding: 6px 0 2px;
  }

  &.is-monthly {
    margin-top: 12px;
  }
}

.lv-calc-item {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding: 5px 0;
  border-bottom: 1px solid #f4f6f8;
  font-size: 12.5px;

  &__l {
    display: flex;
    flex-direction: column;
    min-width: 0;

    em {
      font-style: normal;
      font-size: 11px;
      color: #9aa3af;
    }
  }

  b {
    margin-left: 10px;
    font-weight: 600;
    color: #2f3742;
    white-space: nowrap;
  }
}

.lv-calc-warn {
  margin-top: 10px;
  padding: 8px 10px;
  background: #fdf6ec;
  border-radius: 3px;
  font-size: 11.5px;
  line-height: 1.8;
  color: #a06020;
}
</style>
