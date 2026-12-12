<template>
  <div class="lv-page lv-placeholder-page">
    <div class="lv-page-head">
      <div>
        <div class="lv-eyebrow">
          <span class="lv-eyebrow-dot" />
          LawinJ · 功能规划
        </div>
        <h2 class="lv-page-title">
          {{ pageTitle }}
          <em>PLANNED</em>
        </h2>
        <p class="lv-page-sub">{{ pageDesc }}</p>
      </div>
      <div class="lv-head-actions">
        <span class="lv-pill lv-pill--muted">下一阶段上线</span>
        <el-button size="small" type="primary" @click="go('/lv/contract/review')">前往合同审查</el-button>
      </div>
    </div>

    <div class="lv-panel">
      <div class="lv-panel-head">
        <div class="lv-panel-title">
          <h3>本页将做什么</h3>
          <span class="count">规划要点</span>
        </div>
      </div>

      <div class="lv-panel-body">
        <el-table :data="pointRows" size="mini" class="lv-dense-table lv-planned-table">
          <el-table-column label="#" width="48" align="center">
            <template slot-scope="sc">{{ sc.$index + 1 }}</template>
          </el-table-column>
          <el-table-column label="规划要点" min-width="420">
            <template slot-scope="sc">{{ sc.row.text }}</template>
          </el-table-column>
        </el-table>

        <div class="lv-notice">
          <i class="el-icon-info" />
          本页为路线图占位。当前阶段仅完成品牌化改造、法条检索、法条核对与合同审查界面骨架，其余功能按规划分批接入。
        </div>

        <div class="lv-actions">
          <el-button size="small" plain @click="go('/lv/law/search-page')">前往法条检索</el-button>
          <el-button size="small" plain @click="go('/lv/law/check-page')">前往法条核对</el-button>
          <el-button size="small" type="primary" @click="go('/lv/contract/review')">前往合同审查</el-button>
        </div>
      </div>

      <div class="lv-panel-foot">
        <span class="lv-foot-hint">菜单已就位、功能按批次接入；提前点开可以先看规划口径与交互设想。</span>
      </div>
    </div>
  </div>
</template>


<script>
/**
 * 通用占位页
 * 菜单 component 复用本文件，标题取路由 meta.title，说明文案按路径映射
 */
const PAGE_MAP = {
  '/lv/contract/triage': {
    desc: '按己方立场梳理争议点与可让步区间，形成可执行的谈判清单。',
    points: [
      '依据合同类型与立场，列出核心谈判条款与优先次序',
      '标注可让步项、底线条款与替代方案',
      '导出谈判清单，供面谈与内部审批使用'
    ]
  },
  '/lv/contract/numbers': {
    desc: '校验合同中的金额、期限、比例等数字要素是否前后一致。',
    points: [
      '识别金额大小写、币种、含税口径是否一致',
      '核对期限、付款节点与违约比例的逻辑关系',
      '标出矛盾之处并给出修正建议'
    ]
  },
  '/lv/contract/template': {
    desc: '将待审合同与标准模板逐条比对，定位删改与遗漏。',
    points: [
      '按条款序号对齐模板与合同文本',
      '高亮新增、删除、替换的条款内容',
      '输出偏差清单与风险等级'
    ]
  },
  '/lv/contract/compare': {
    desc: '对比两版合同文本，逐条展示修订差异。',
    points: [
      '双栏对照显示条文级差异',
      '标记实质修改与措辞调整',
      '生成版本修订说明'
    ]
  },
  '/lv/contract/batch': {
    desc: '批量导入合同并生成审查报告，适合标准化合同的集中处理。',
    points: [
      '批量上传或指定目录导入合同文本',
      '统一规则批量扫描并标记高风险合同',
      '导出汇总审查报告'
    ]
  },
  '/lv/contract/milestones': {
    desc: '将审查结论与关键节点写入合同台账，便于后续跟踪。',
    points: [
      '登记合同签署、履行与到期关键节点',
      '审查结论与修改建议归档',
      '临期与违约风险提醒'
    ]
  },
  '/lv/case/list': {
    desc: '案件台账，统一登记案件基本信息、进度与期限。',
    points: [
      '案件立案、承办人、对方当事人登记',
      '程序节点与开庭、举证期限跟踪',
      '案件文书与材料关联归档'
    ]
  },
  '/lv/tools/caselaw': {
    desc: '案例与类案检索，辅助判断裁判倾向与争议焦点。',
    points: [
      '按案由、关键词、法院层级检索裁判文书',
      '推送事实与争议焦点相近的类案',
      '摘录裁判要旨并关联到当前案件'
    ]
  },
  '/lv/tools/draft': {
    desc: '文书撰写，基于模板与要素快速生成常见法律文书。',
    points: [
      '起诉状、答辩状、律师函等模板化生成',
      '自动带入当事人、诉请与事实要素',
      '生成后可直接编辑并导出 Word'
    ]
  }
}

export default {
  computed: {
    /** 列表化：规划要点转成表格行（阶段 3） */
    pointRows() {
      return (this.pagePoints || []).map((t) => ({ text: t }))
    },

    pageInfo() {
      return PAGE_MAP[this.$route.path] || null
    },
    pageDesc() {
      if (this.pageInfo) return this.pageInfo.desc
      return '该功能正在规划中，将按路线图分批上线。'
    },
    pagePoints() {
      if (this.pageInfo) return this.pageInfo.points
      return [
        '确认需求范围与数据结构',
        '完成界面与交互设计',
        '接入后端接口并联合调试'
      ]
    }
  },
  methods: {
    go(path) {
      this.$router.push(path)
    }
  }
}
</script>

<style lang="scss" scoped>
.lv-placeholder-page {
  .lv-eyebrow {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 11px;
    letter-spacing: .14em;
    color: var(--lv-ink-4);
    margin-bottom: 8px;
  }

  .lv-eyebrow-dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: var(--lv-seal);
    opacity: .7;
  }

  .lv-planned {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
    gap: 10px;
  }

  .lv-planned-item {
    display: flex;
    gap: 10px;
    align-items: flex-start;
    padding: 12px 14px;
    border: 1px solid var(--lv-line-2);
    border-radius: var(--lv-r-md);
    background: var(--lv-surface-2);
  }

  .lv-planned-index {
    flex: none;
    width: 20px;
    height: 20px;
    line-height: 20px;
    text-align: center;
    border-radius: 6px;
    background: var(--lv-seal-soft);
    color: var(--lv-seal);
    font-size: 11px;
    font-weight: 600;
    border: 1px solid var(--lv-seal-line);
  }

  .lv-planned-text {
    font-size: var(--lv-fs-body);
    line-height: 1.75;
    color: var(--lv-ink-2);
  }

  .lv-notice {
    margin-top: 16px;
    padding: 10px 14px;
    border-radius: var(--lv-r-sm);
    background: var(--lv-blue-soft);
    border: 1px solid var(--lv-line-2);
    color: var(--lv-blue);
    font-size: var(--lv-fs-meta);
    line-height: 1.75;

    i {
      margin-right: 5px;
    }
  }

  .lv-actions {
    margin-top: 16px;
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
  }
}

/* 简图版：页头右侧操作区 / 面板底注 / 双栏容器（全局未定义，本页自补） */
.lv-page .lv-head-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}

.lv-page .lv-foot-hint {
  font-size: var(--lv-fs-meta, 12px);
  line-height: 1.7;
  color: var(--lv-ink-4);
}

.lv-page .lv-split {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.lv-page .lv-split > * {
  flex: 1 1 0;
  min-width: 0;
}

.lv-page .lv-split > .lv-panel {
  margin-top: 0;
}

@media (max-width: 1180px) {
  .lv-page .lv-split {
    flex-direction: column;
  }

  .lv-page .lv-split > .lv-panel {
    width: 100%;
  }
}

</style>
