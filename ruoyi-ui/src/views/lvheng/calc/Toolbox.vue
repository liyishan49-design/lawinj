<template>
  <div class="lv-page lv-toolbox">
    <div class="lv-page__head">
      <div>
        <div class="lv-page__title">诉讼费用与期限工具箱</div>
        <div class="lv-page__sub">按《诉讼费用交纳办法》分段计算诉讼费、保全费、执行费；按历年 LPR 分段计息；法定期限顺延推算</div>
      </div>
    </div>

    <el-tabs v-model="tab" class="lv-toolbox__tabs">
      <el-tab-pane label="案件受理费" name="fee">
        <div class="lv-toolbox__grid">
          <div class="lv-card">
            <div class="lv-form-grid lv-form-grid--2">
              <el-form-item label="案件类型">
                <el-select v-model="fee.caseType" size="small" style="width:100%">
                  <el-option label="财产案件（按标的额）" value="property" />
                  <el-option label="离婚案件" value="divorce" />
                  <el-option label="侵害人格权" value="personality" />
                  <el-option label="劳动争议" value="labor" />
                  <el-option label="行政案件" value="administrative" />
                  <el-option label="其他非财产案件" value="other" />
                </el-select>
              </el-form-item>
              <el-form-item label="标的额（元）">
                <el-input v-model="fee.amount" size="small" placeholder="如 1366500" />
              </el-form-item>
              <el-form-item label="减半交纳">
                <el-switch v-model="fee.half" active-text="简易/调解/撤诉" />
              </el-form-item>
            </div>
            <el-button type="primary" size="small" @click="calcFee">计算受理费</el-button>
          </div>
          <div class="lv-card lv-toolbox__result">
            <div class="lv-toolbox__total">
              <span class="lv-toolbox__total-label">应缴受理费</span>
              <span class="lv-toolbox__total-value">{{ money(result.fee) }}</span>
              <span v-if="result.originalFee && result.half" class="lv-toolbox__strike">原 {{ money(result.originalFee) }}</span>
            </div>
            <el-table :data="result.segments || []" size="mini" class="lv-dense-table" border>
              <el-table-column prop="label" label="计算段" min-width="260" show-overflow-tooltip />
              <el-table-column prop="rate" label="费率" width="90" align="center" />
              <el-table-column label="金额" width="120" align="right">
                <template slot-scope="s">{{ money(s.row.amount) }}</template>
              </el-table-column>
            </el-table>
            <div class="lv-toolbox__note">{{ result.basis }}</div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="保全费" name="preserve">
        <div class="lv-toolbox__grid">
          <div class="lv-card">
            <el-form-item label="保全财产价值（元）">
              <el-input v-model="preserve.amount" size="small" placeholder="如 500000" @keyup.enter.native="calcPreserve" />
            </el-form-item>
            <el-button type="primary" size="small" @click="calcPreserve">计算保全费</el-button>
            <div class="lv-toolbox__note">{{ preserveResult.basis }}</div>
          </div>
          <div class="lv-card lv-toolbox__result">
            <div class="lv-toolbox__total">
              <span class="lv-toolbox__total-label">保全费</span>
              <span class="lv-toolbox__total-value">{{ money(preserveResult.fee) }}</span>
              <el-tag v-if="preserveResult.capped" size="mini" type="warning">已封顶 5000 元</el-tag>
            </div>
            <el-table :data="preserveResult.segments || []" size="mini" class="lv-dense-table" border>
              <el-table-column prop="label" label="计算方式" min-width="260" show-overflow-tooltip />
              <el-table-column label="金额" width="120" align="right">
                <template slot-scope="s">{{ money(s.row.amount) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="执行费" name="exec">
        <div class="lv-toolbox__grid">
          <div class="lv-card">
            <el-form-item label="执行标的额（元，0 表示无金额）">
              <el-input v-model="exec.amount" size="small" placeholder="如 800000" @keyup.enter.native="calcExec" />
            </el-form-item>
            <el-button type="primary" size="small" @click="calcExec">计算执行费</el-button>
            <div class="lv-toolbox__note">{{ execResult.basis }}</div>
          </div>
          <div class="lv-card lv-toolbox__result">
            <div class="lv-toolbox__total">
              <span class="lv-toolbox__total-label">执行申请费</span>
              <span class="lv-toolbox__total-value">{{ money(execResult.fee) }}</span>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="逾期利息" name="interest">
        <div class="lv-toolbox__grid">
          <div class="lv-card">
            <div class="lv-form-grid lv-form-grid--2">
              <el-form-item label="本金（元）">
                <el-input v-model="it.principal" size="small" placeholder="如 1000000" />
              </el-form-item>
              <el-form-item label="利率口径">
                <el-select v-model="it.rateType" size="small" style="width:100%">
                  <el-option label="一年期 LPR" value="LPR" />
                  <el-option label="LPR 四倍（民间借贷上限）" value="LPR4X" />
                  <el-option label="固定年利率" value="fixed" />
                </el-select>
              </el-form-item>
              <el-form-item label="起算日">
                <el-date-picker v-model="it.startDate" type="date" size="small" value-format="yyyy-MM-dd" style="width:100%" />
              </el-form-item>
              <el-form-item label="截止日">
                <el-date-picker v-model="it.endDate" type="date" size="small" value-format="yyyy-MM-dd" style="width:100%" />
              </el-form-item>
              <el-form-item v-if="it.rateType === 'fixed'" label="年利率（%）">
                <el-input v-model="it.fixedRate" size="small" placeholder="如 3.45" />
              </el-form-item>
            </div>
            <el-button type="primary" size="small" @click="calcInterest">分段计息</el-button>
            <div class="lv-toolbox__note">{{ interestResult.basis }}</div>
          </div>
          <div class="lv-card lv-toolbox__result">
            <div class="lv-toolbox__total">
              <span class="lv-toolbox__total-label">利息合计</span>
              <span class="lv-toolbox__total-value">{{ money(interestResult.interest) }}</span>
              <span class="lv-toolbox__meta">本息合计 {{ money(interestResult.total) }} · {{ interestResult.days || 0 }} 天</span>
            </div>
            <el-table :data="interestResult.segments || []" size="mini" class="lv-dense-table" border>
              <el-table-column prop="label" label="区间" min-width="220" show-overflow-tooltip />
              <el-table-column prop="days" label="天数" width="70" align="right" />
              <el-table-column prop="rate" label="年利率" width="90" align="center" />
              <el-table-column label="利息" width="120" align="right">
                <template slot-scope="s">{{ money(s.row.amount) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="期限推算" name="deadline">
        <div class="lv-toolbox__grid">
          <div class="lv-card">
            <div class="lv-form-grid lv-form-grid--2">
              <el-form-item label="期限类型">
                <el-select v-model="dl.kind" size="small" style="width:100%">
                  <el-option v-for="k in kinds" :key="k.key" :label="k.label + '（' + k.amount + ' ' + k.unit + '）'" :value="k.key" />
                </el-select>
              </el-form-item>
              <el-form-item label="起算日">
                <el-date-picker v-model="dl.baseDate" type="date" size="small" value-format="yyyy-MM-dd" style="width:100%" />
              </el-form-item>
            </div>
            <el-button type="primary" size="small" @click="calcDeadline">推算届满日</el-button>
            <div class="lv-toolbox__note">{{ dlResult.basis }}</div>
          </div>
          <div class="lv-card lv-toolbox__result">
            <div class="lv-toolbox__total">
              <span class="lv-toolbox__total-label">{{ dlResult.label || '届满日' }}</span>
              <span class="lv-toolbox__total-value">{{ dlResult.endDate || '—' }}</span>
              <span class="lv-toolbox__meta">剩余 {{ dlResult.daysLeft }} 天</span>
            </div>
            <div class="lv-toolbox__note">{{ dlResult.note }}</div>
            <div v-if="dlResult.rawEndDate && dlResult.rawEndDate !== dlResult.endDate" class="lv-toolbox__note">
              计算届满日 {{ dlResult.rawEndDate }}，因休息日顺延。
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="LPR 利率表" name="lpr">
        <div class="lv-toolbox__lpr">
          <div class="lv-toolbox__lpr-head">
            <el-radio-group v-model="lprTerm" size="mini" @change="loadLpr">
              <el-radio-button label="1Y">一年期 LPR</el-radio-button>
              <el-radio-button label="5Y">五年期以上 LPR</el-radio-button>
            </el-radio-group>
            <span class="lv-toolbox__note">共 {{ lprRows.length }} 次公布；如遇新一次调整未收录，可在此补录</span>
          </div>
          <el-table :data="lprRows" size="mini" class="lv-dense-table" border height="360">
            <el-table-column prop="effectiveDate" label="生效日" width="130" />
            <el-table-column prop="rate" label="年利率（%）" width="120" align="right" />
            <el-table-column prop="note" label="备注" min-width="240" show-overflow-tooltip />
          </el-table>
          <div class="lv-toolbox__lpr-add">
            <el-date-picker v-model="newRate.effectiveDate" type="date" size="mini" value-format="yyyy-MM-dd" placeholder="生效日" style="width:150px" />
            <el-input v-model="newRate.rate" size="mini" placeholder="年利率，如 3.10" style="width:140px" />
            <el-input v-model="newRate.note" size="mini" placeholder="备注" style="width:220px" />
            <el-button size="mini" @click="addRate">补录</el-button>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script>
import { litigationFee, preservationFee, executionFee, interestCalc, lprRates, saveLprRate, deadlineKinds, deadlineCalc } from '@/api/lvheng/judicial'

export default {
  name: 'LvCalcToolbox',
  data() {
    return {
      tab: 'fee',
      fee: { caseType: 'property', amount: '', half: false },
      result: {},
      preserve: { amount: '' },
      preserveResult: {},
      exec: { amount: '' },
      execResult: {},
      it: { principal: '', rateType: 'LPR', startDate: '', endDate: '', fixedRate: '' },
      interestResult: {},
      dl: { kind: 'answer', baseDate: '' },
      kinds: [],
      dlResult: {},
      lprTerm: '1Y',
      lprRows: [],
      newRate: { effectiveDate: '', rate: '', note: '' }
    }
  },
  mounted() {
    deadlineKinds().then(res => {
      this.kinds = res.data || []
    })
  },
  watch: {
    tab(v) {
      if (v === 'lpr' && !this.lprRows.length) this.loadLpr()
    }
  },
  methods: {
    money(v) {
      const n = Number(v || 0)
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    calcFee() {
      litigationFee({ caseType: this.fee.caseType, amount: this.fee.amount || 0, half: this.fee.half })
        .then(res => {
          this.result = res.data || {}
        })
        .catch(err => this.$message.error(err && err.msg ? err.msg : '计算失败'))
    },
    calcPreserve() {
      preservationFee({ amount: this.preserve.amount || 0 }).then(res => {
        this.preserveResult = res.data || {}
      })
    },
    calcExec() {
      executionFee({ amount: this.exec.amount || 0 }).then(res => {
        this.execResult = res.data || {}
      })
    },
    calcInterest() {
      if (!this.it.principal || !this.it.startDate || !this.it.endDate) {
        this.$message.warning('请填写本金与起止日期')
        return
      }
      interestCalc(this.it)
        .then(res => {
          this.interestResult = res.data || {}
        })
        .catch(err => this.$message.error(err && err.msg ? err.msg : '计息失败'))
    },
    calcDeadline() {
      if (!this.dl.baseDate) {
        this.$message.warning('请选择起算日')
        return
      }
      deadlineCalc(this.dl).then(res => {
        this.dlResult = res.data || {}
      })
    },
    loadLpr() {
      lprRates(this.lprTerm).then(res => {
        this.lprRows = res.data || []
      })
    },
    addRate() {
      if (!this.newRate.effectiveDate || !this.newRate.rate) {
        this.$message.warning('请填写生效日与年利率')
        return
      }
      saveLprRate(Object.assign({ term: this.lprTerm }, this.newRate)).then(() => {
        this.$message.success('已保存')
        this.newRate = { effectiveDate: '', rate: '', note: '' }
        this.loadLpr()
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-toolbox {
  &__grid {
    display: grid;
    grid-template-columns: minmax(320px, 420px) minmax(0, 1fr);
    gap: 14px;
    align-items: start;
  }
  &__result {
    min-width: 0;
  }
  &__total {
    display: flex;
    align-items: baseline;
    gap: 12px;
    padding: 2px 0 10px;
  }
  &__total-label {
    font-size: 12.5px;
    color: var(--lv-ink-3);
  }
  &__total-value {
    font-family: var(--lv-serif);
    font-size: 26px;
    font-weight: 600;
    color: var(--lv-seal);
  }
  &__strike {
    font-size: 12px;
    color: var(--lv-ink-4);
    text-decoration: line-through;
  }
  &__meta {
    font-size: 12px;
    color: var(--lv-ink-3);
  }
  &__note {
    padding-top: 8px;
    font-size: 11.5px;
    line-height: 1.7;
    color: var(--lv-ink-4);
  }
  &__lpr-head {
    display: flex;
    align-items: center;
    gap: 14px;
    padding-bottom: 8px;
  }
  &__lpr-add {
    display: flex;
    align-items: center;
    gap: 8px;
    padding-top: 10px;
  }
}
@media (max-width: 1279px) {
  .lv-toolbox__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
