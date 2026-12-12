/**
 * 案件台账案由。
 * 民事按《民事案件案由规定》常见分组收成 2–3 级；刑事按刑法分则章 → 常见罪名。
 * 只服务台账表单与列表展示，不替代类案检索里的引擎案由。
 */

export const CASE_CATEGORIES = [
  { value: '民事', label: '民事案件' },
  { value: '刑事', label: '刑事案件' }
]

/** 民事：立案 / 一审 / 二审 / 再审 / 执行 / 结案 */
export const CIVIL_STAGES = [
  { value: '立案', label: '立案' },
  { value: '一审', label: '一审' },
  { value: '二审', label: '二审' },
  { value: '再审', label: '再审' },
  { value: '执行', label: '执行' },
  { value: '结案', label: '结案' }
]

/** 刑事：侦查 / 审查起诉 / 一审 / 二审 / 结案 */
export const CRIMINAL_STAGES = [
  { value: '侦查', label: '侦查' },
  { value: '审查起诉', label: '审查起诉' },
  { value: '一审', label: '一审' },
  { value: '二审', label: '二审' },
  { value: '结案', label: '结案' }
]

/** 旧台账状态，已有案件仍按原文展示 */
export const LEGACY_STAGES = [
  { value: 'pending', label: '待办' },
  { value: 'trial', label: '开庭' },
  { value: 'appeal', label: '上诉' },
  { value: 'enforce', label: '执行' },
  { value: 'closed', label: '结案' },
  { value: 'draft', label: '草稿' },
  { value: 'active', label: '在办' }
]

export const PARTY_ROLES = [
  { value: '委托人', label: '委托人' },
  { value: '对方当事人', label: '对方当事人' },
  { value: '第三人', label: '第三人' }
]

export const PARTY_KINDS = [
  { value: '个人', label: '个人' },
  { value: '单位', label: '单位' }
]

/** 等级存原文。列宽够放下「普通」，不再限 A/B/C 单字 */
export const PARTY_LEVELS = [
  { value: '普通', label: '普通' },
  { value: 'A', label: 'A 类' },
  { value: 'B', label: 'B 类' },
  { value: 'C', label: 'C 类' }
]

/** 旧 case_type 短码 → 大类 + 细分，库里没回填时列表也能读 */
/** 阶段 4：标准案由代码 → 中文（案件台账 / 详情抽屉 / 顶栏选择器统一口径） */
export const TYPE_LABELS = {
  labor_arbitration: '劳动仲裁',
  gongshang: '工伤赔偿',
  injury: '工伤赔偿',
  labor: '劳动仲裁',
  civil: '民事诉讼',
  commercial: '商事纠纷',
  criminal: '刑事辩护',
  enforcement: '执行案件',
  enforce: '执行案件',
  general: '普通民事',
  sale: '买卖合同纠纷',
  lease: '租赁合同纠纷',
  loan: '借款合同纠纷',
  service: '服务合同纠纷',
  construction: '建设工程合同纠纷',
  guarantee: '保证合同纠纷',
  tort: '侵权责任纠纷'
}

/** 判断是不是「英文下划线代码」这类不应直接展示给律师的原始值 */
function looksLikeCode(value) {
  return typeof value === 'string' && /^[A-Za-z][A-Za-z0-9_-]*$/.test(value.trim())
}

/**
 * 阶段 4：全站统一的案件类型展示名。
 * 优先级：标准中文名 → 新分类·细分 → 旧短码翻译 → 中文原值 → 「其他」兜底。
 * 目标：任何页面都不再出现 labor_arbitration 这类英文下划线代码。
 */
export function caseTypeLabel(row) {
  if (row === null || row === undefined) return '—'
  const obj = typeof row === 'object' ? row : { caseType: row }
  const code = obj.caseTypeCode || obj.caseType || ''
  if (code && TYPE_LABELS[code]) return TYPE_LABELS[code]
  const category = obj.caseCategory || ''
  const subtype = obj.caseSubtype || ''
  if (category && subtype) return category + '·' + subtype
  if (category) return category
  const custom = obj.caseTypeCustom || ''
  if (custom && !looksLikeCode(custom)) return custom
  const legacy = LEGACY_TYPES[code]
  if (legacy) return legacy.category + '·' + legacy.subtype
  if (code && !looksLikeCode(code)) return code
  return '其他'
}

const LEGACY_TYPES = {
  general: { category: '民事', subtype: '普通民事', path: ['普通民事'] },
  sale: { category: '民事', subtype: '买卖合同纠纷', path: ['合同纠纷', '买卖合同纠纷'] },
  lease: { category: '民事', subtype: '租赁合同纠纷', path: ['合同纠纷', '租赁合同纠纷'] },
  service: { category: '民事', subtype: '服务合同纠纷', path: ['合同纠纷', '服务合同纠纷'] },
  labor: { category: '民事', subtype: '劳动争议', path: ['劳动争议、人事争议', '劳动争议'] },
  loan: { category: '民事', subtype: '借款合同纠纷', path: ['合同纠纷', '借款合同纠纷'] },
  construction: { category: '民事', subtype: '建设工程合同纠纷', path: ['合同纠纷', '建设工程合同纠纷'] },
  guarantee: { category: '民事', subtype: '保证合同纠纷', path: ['合同纠纷', '保证合同纠纷'] },
  tort: { category: '民事', subtype: '侵权责任纠纷', path: ['侵权责任纠纷'] }
}

const CIVIL_TREE = [
  { label: '普通民事' },
  {
    label: '合同纠纷',
    children: [
      { label: '买卖合同纠纷' },
      {
        label: '借款合同纠纷',
        children: [
          { label: '金融借款合同纠纷' },
          { label: '民间借贷纠纷' }
        ]
      },
      {
        label: '租赁合同纠纷',
        children: [
          { label: '房屋租赁合同纠纷' },
          { label: '融资租赁合同纠纷' }
        ]
      },
      {
        label: '建设工程合同纠纷',
        children: [
          { label: '建设工程施工合同纠纷' },
          { label: '建设工程设计合同纠纷' },
          { label: '建设工程分包合同纠纷' }
        ]
      },
      { label: '服务合同纠纷' },
      { label: '承揽合同纠纷' },
      { label: '运输合同纠纷' },
      { label: '委托合同纠纷' },
      { label: '保证合同纠纷' },
      { label: '保险合同纠纷' },
      { label: '技术合同纠纷' }
    ]
  },
  {
    label: '侵权责任纠纷',
    children: [
      { label: '机动车交通事故责任纠纷' },
      { label: '医疗损害责任纠纷' },
      { label: '产品责任纠纷' },
      { label: '提供劳务者受害责任纠纷' },
      { label: '网络侵权责任纠纷' },
      { label: '环境污染责任纠纷' }
    ]
  },
  {
    label: '婚姻家庭、继承纠纷',
    children: [
      { label: '离婚纠纷' },
      { label: '抚养纠纷' },
      { label: '赡养纠纷' },
      { label: '法定继承纠纷' },
      { label: '遗嘱继承纠纷' },
      { label: '遗赠纠纷' }
    ]
  },
  {
    label: '劳动争议、人事争议',
    children: [
      { label: '劳动争议' },
      { label: '劳动合同纠纷' },
      { label: '社会保险纠纷' },
      { label: '福利待遇纠纷' },
      { label: '人事争议' }
    ]
  },
  {
    label: '物权纠纷',
    children: [
      { label: '所有权纠纷' },
      { label: '用益物权纠纷' },
      {
        label: '担保物权纠纷',
        children: [
          { label: '抵押权纠纷' },
          { label: '质权纠纷' },
          { label: '留置权纠纷' }
        ]
      },
      { label: '占有保护纠纷' }
    ]
  },
  {
    label: '公司、证券、票据等商事纠纷',
    children: [
      { label: '股东资格确认纠纷' },
      { label: '股权转让纠纷' },
      { label: '公司决议纠纷' },
      { label: '损害公司利益责任纠纷' },
      { label: '证券欺诈责任纠纷' },
      {
        label: '票据纠纷',
        children: [
          { label: '票据付款请求权纠纷' },
          { label: '票据追索权纠纷' }
        ]
      }
    ]
  }
]

const CRIMINAL_TREE = [
  {
    label: '侵犯财产罪',
    children: [
      { label: '盗窃罪' },
      { label: '诈骗罪' },
      { label: '职务侵占罪' },
      { label: '抢劫罪' },
      { label: '抢夺罪' },
      { label: '挪用资金罪' },
      { label: '敲诈勒索罪' },
      { label: '故意毁坏财物罪' }
    ]
  },
  {
    label: '破坏社会主义市场经济秩序罪',
    children: [
      { label: '生产、销售伪劣产品罪' },
      { label: '走私普通货物、物品罪' },
      { label: '虚开增值税专用发票罪' },
      { label: '合同诈骗罪' },
      { label: '非法吸收公众存款罪' },
      { label: '集资诈骗罪' },
      { label: '信用卡诈骗罪' },
      { label: '逃税罪' }
    ]
  },
  {
    label: '侵犯公民人身权利、民主权利罪',
    children: [
      { label: '故意杀人罪' },
      { label: '故意伤害罪' },
      { label: '强奸罪' },
      { label: '非法拘禁罪' },
      { label: '绑架罪' },
      { label: '拐卖妇女、儿童罪' },
      { label: '侮辱罪' },
      { label: '诽谤罪' }
    ]
  },
  {
    label: '妨害社会管理秩序罪',
    children: [
      { label: '妨害公务罪' },
      { label: '聚众斗殴罪' },
      { label: '寻衅滋事罪' },
      { label: '赌博罪' },
      { label: '开设赌场罪' },
      { label: '污染环境罪' },
      { label: '走私、贩卖、运输、制造毒品罪' },
      { label: '容留他人吸毒罪' }
    ]
  },
  {
    label: '贪污贿赂罪',
    children: [
      { label: '贪污罪' },
      { label: '挪用公款罪' },
      { label: '受贿罪' },
      { label: '行贿罪' },
      { label: '单位受贿罪' },
      { label: '巨额财产来源不明罪' }
    ]
  },
  {
    label: '危害公共安全罪',
    children: [
      { label: '放火罪' },
      { label: '交通肇事罪' },
      { label: '危险驾驶罪' },
      { label: '重大责任事故罪' }
    ]
  },
  {
    label: '渎职罪',
    children: [
      { label: '滥用职权罪' },
      { label: '玩忽职守罪' },
      { label: '徇私枉法罪' }
    ]
  }
]

function toCascader(nodes) {
  return (nodes || []).map((node) => {
    const item = { value: node.label, label: node.label }
    if (node.children && node.children.length) item.children = toCascader(node.children)
    return item
  })
}

export function subtypeOptions(category) {
  if (category === '刑事') return toCascader(CRIMINAL_TREE)
  if (category === '民事') return toCascader(CIVIL_TREE)
  return []
}

export function stagesFor(category) {
  if (category === '刑事') return CRIMINAL_STAGES
  if (category === '民事') return CIVIL_STAGES
  return CIVIL_STAGES.concat(CRIMINAL_STAGES).filter((item, index, arr) => {
    return arr.findIndex((other) => other.value === item.value) === index
  })
}

export function defaultStage(category) {
  return category === '刑事' ? '侦查' : '立案'
}

export function forumLabel(category) {
  return category === '刑事' ? '受理检察院' : '受理法院'
}

export function legacyType(code) {
  return LEGACY_TYPES[code] || null
}

export function parseSubtypePath(raw) {
  if (!raw) return []
  if (Array.isArray(raw)) return raw.filter(Boolean)
  const text = String(raw).trim()
  if (!text) return []
  try {
    const parsed = JSON.parse(text)
    if (Array.isArray(parsed)) return parsed.filter(Boolean)
  } catch (e) {
    /* 兼容斜杠路径 */
  }
  return text.split('/').map((part) => part.trim()).filter(Boolean)
}

/** 在当前大类的树里找回路径，便于编辑时回填级联 */
export function findSubtypePath(category, subtype) {
  if (!subtype) return []
  const walk = (nodes, trail) => {
    for (let i = 0; i < nodes.length; i++) {
      const next = trail.concat(nodes[i].value)
      if (nodes[i].value === subtype) return next
      if (nodes[i].children) {
        const hit = walk(nodes[i].children, next)
        if (hit) return hit
      }
    }
    return null
  }
  return walk(subtypeOptions(category), []) || []
}

/**
 * 列表「类型」列：大类·细分。没有新字段时按旧短码翻译，翻译不了就原样显示。
 */
export function formatCaseType(row) {
  if (!row) return '—'
  const category = row.caseCategory || ''
  const subtype = row.caseSubtype || ''
  const custom = row.caseTypeCustom || ''
  if (category && subtype) return category + '·' + subtype
  if (category && custom) return category + '·' + custom
  if (category) return category
  const legacy = legacyType(row.caseType)
  if (legacy) return legacy.category + '·' + legacy.subtype
  return row.caseType || '—'
}

export function stageLabel(value) {
  const pools = CIVIL_STAGES.concat(CRIMINAL_STAGES, LEGACY_STAGES)
  const hit = pools.filter((item) => item.value === value)[0]
  return hit ? hit.label : (value || '—')
}

export function stagePill(value) {
  if (value === 'closed' || value === '结案') return 'lv-pill--pass'
  if (value === 'pending' || value === '立案' || value === '侦查') return 'lv-pill--mid'
  if (value === 'trial' || value === '一审') return 'lv-pill--seal'
  if (value === 'appeal' || value === 'enforce' || value === '二审' || value === '再审' || value === '审查起诉' || value === '执行') {
    return 'lv-pill--info'
  }
  return 'lv-pill--muted'
}
