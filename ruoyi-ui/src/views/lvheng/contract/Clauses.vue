<template>
  <div class="lv-page">
    <div class="lv-page-head">
      <div>
        <h2 class="lv-page-title">
          条款库
          <em>CLAUSE LIBRARY</em>
        </h2>
        <div class="lv-page-sub">
          九类常用条款、每类三种口径（偏甲方 / 偏乙方 / 通用）的备选表述。选一条最接近的，改两个字就能用——
          比自己现写更稳，条款之间的效力衔接也不会断。<b>这一页不需要合同正文也能用</b>，有正文时可以一键追加到末尾。
        </div>
      </div>
      <div class="lv-tool-statrow">
        <span class="lv-stat-chip">条款 <b>{{ options.length }}</b> 类</span>
        <span class="lv-stat-chip">当前 <b>{{ variants.length }}</b> 条表述</span>
      </div>
    </div>

    <contract-bar />

    <div class="lv-toolbar">
      <span class="lv-toolbar-meta">
        共 {{ options.length }} 类条款 · 当前 {{ variants.length }} 条表述
      </span>
      <span class="spacer" />
      <el-select v-model="libKey" size="small" style="width: 168px" placeholder="选择条款类别">
        <el-option
          v-for="item in options"
          :key="item.key"
          :label="item.name"
          :value="item.key"
        />
      </el-select>
      <el-select v-model="libSide" size="small" style="width: 152px" placeholder="立场">
        <el-option
          v-for="item in sides"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button size="small" type="primary" @click="goReview">
        <i class="el-icon-document-checked" /> 前往合同审查
      </el-button>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>备选表述 · {{ currentName }}</h3>
          <span class="count">{{ variants.length }} 条</span>
        </div>
      </div>

      <div class="lv-tool-runbar">
        <span class="lv-tool-hint">
          「追加到合同末尾」会写进当前合同（{{ hasContractText ? contractTitle : '当前为空，将新建一份正文' }}），
          之后到「合同审查」点开始审查就能看到新增条款的效果。
        </span>
      </div>

      <div v-if="rendering" class="lv-tool-loading">
        <lv-skeleton type="table" :rows="6" :cols="5" />
        <p class="lv-tool-hint">正在载入该类别的备选表述…</p>
      </div>

      <div v-else-if="!variants.length" class="lv-empty">
        <div class="lv-empty-mark">条</div>
        <div class="lv-empty-title">这一类还没有备选表述</div>
        <p class="lv-empty-desc">
          条款库脚本未加载时也会得到空列表：先换一个条款类别或立场试试，仍然为空请刷新页面。
        </p>
        <div class="lv-empty-actions">
          <el-button size="small" @click="renderVariants">重新载入</el-button>
          <el-button size="small" type="primary" @click="goReview">前往合同审查</el-button>
        </div>
      </div>

      <div v-show="variants.length && !rendering" ref="out" id="lvToolOut" class="lv-engine lv-tool-out" />
    </div>
  </div>
</template>

<script>
import ContractBar from './components/ContractBar'
import LvSkeleton from '@/components/LvSkeleton'
import contractPage from '@/lvheng/contract-page'
import {
  bindVariantActions,
  clauseOptions,
  clauseVariantsOf,
  variantsHtml
} from '@/lvheng/contract-tools'
import { appendToContract, contractState } from '@/lvheng/contract-store'
import { copyText } from '@/lvheng/utils'

export default {
  name: 'LvContractClauses',
  components: { ContractBar, LvSkeleton },
  mixins: [contractPage],
  data() {
    const options = clauseOptions()
    return {
      options: options,
      libKey: options.length ? options[0].key : '',
      libSide: 'any',
      sides: [
        { value: 'any', label: '任意口径' },
        { value: 'a', label: '偏甲方口径' },
        { value: 'b', label: '偏乙方口径' }
      ],
      variants: [],
      rendering: false
    }
  },
  computed: {
    currentName() {
      const hit = this.options.filter(item => item.key === this.libKey)[0]
      return hit ? hit.name : '条款'
    },
    contractTitle() {
      return contractState.title || '未命名合同'
    }
  },
  watch: {
    libKey() {
      this.renderVariants()
    },
    libSide() {
      this.renderVariants()
    }
  },
  mounted() {
    this.renderVariants()
  },
  methods: {
    /** 条款库与具体合同无关，换合同不需要清空 */
    resetResult() {},
    async renderVariants() {
      if (!this.libKey) {
        this.rendering = false
        await this.renderOut('<p class="empty-tip">条款库未加载，请确认 public/lvheng/js/contractplus.js 已引入后刷新页面。</p>')
        return
      }
      this.rendering = true
      const list = clauseVariantsOf(this.libKey, this.libSide)
      this.variants = list || []
      try {
        const out = await this.renderOut(variantsHtml(list))
        if (!out) return
        bindVariantActions(out, {
          list: this.variants,
          onAppend: this.appendBody,
          onCopy: this.copyBody
        })
      } finally {
        this.rendering = false
      }
    },
    async copyBody(body) {
      const ok = await copyText(body)
      if (ok) {
        this.$message.success('已复制全文，直接粘到 Word 里改')
      } else {
        this.$message.warning('浏览器未授权写剪贴板，请手动选中复制')
      }
    },
    appendBody(body) {
      if (!body) return
      const hadText = this.hasContractText
      appendToContract(body)
      this.$message.success(
        hadText
          ? '已追加到当前合同末尾，到「合同审查」点开始审查即可'
          : '当前合同为空，已新建一份正文，到「合同审查」点开始审查即可'
      )
    }
  }
}
</script>

<style lang="scss">
@import '~@/lvheng/contract-tools.scss';

.lv-tool-loading {
  padding: 14px 20px 20px;
}

.lv-tool-loading .lv-tool-hint {
  margin: 10px 0 0;
  text-align: center;
}
</style>
