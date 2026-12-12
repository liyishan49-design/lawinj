/**
 * 律衡 · 案例研判页的引擎适配层（案例分析 / 类案检索共用）
 *
 * 背景：public/lvheng/js/case.js 里 analyzeCase / renderCase / detectCaseType /
 * relatedArticles / matchedTerms 都是 function 声明，会挂到 window 上，页面可以
 * 直接调用；而 CASE_TYPES / SAMPLE_CASE / MAX_INPUT_CHARS 是顶层 const，只在全局
 * 词法环境里，模块取不到，所以这里把「页面真正需要的元数据」复制一份（案由下拉、
 * 示例案情），计算与渲染一律走引擎，避免两套规则。
 *
 * caselaw.js 是 IIFE，只导出 window.initCaseLaw()，buildPlan / renderResult / SAMPLE
 * 全部私有，因此类案检索页采用「旧 id 容器 + initCaseLaw」的接入方式：页面照旧渲染
 * 真实的 #clsText / #clsType / #clsResult，再放一个隐藏的 #btnClsRun 由页面点击触发，
 * 检索式、三套预设、裁判口径、法条 chip、Word 报告全部由引擎渲染，页面只管外层卡片、
 * 法条原文预取与后端留档。
 *
 * 数据流（两页一致）：
 *   案情文本 → analyzeCase() 纯计算（不碰 DOM）→ 取出需要原文的法条 pairs
 *   → await LV_prefetchArticles(pairs)（写 window.LV_ART_CACHE）
 *   → renderCase() / 触发引擎 runSearch() 渲染（法条 chip 才能点开看到原文）
 */

const G = typeof window !== 'undefined' ? window : {}

/* ───────── 引擎可用性 ───────── */

/** 取引擎的全局函数，未加载时返回 null（页面据此提示「刷新页面」） */
export function engineFn(name) {
  return G && typeof G[name] === 'function' ? G[name] : null
}

/** 案例分析所需：analyzeCase + renderCase + 法条预取 */
export function caseEngineReady() {
  return !!(engineFn('analyzeCase') && engineFn('renderCase') && engineFn('LV_prefetchArticles'))
}

/** 类案检索所需：initCaseLaw（IIFE 唯一出口） */
export function caselawEngineReady() {
  return typeof G.initCaseLaw === 'function'
}

export function engineVersion() {
  return (G.LV_ENGINE_INFO && G.LV_ENGINE_INFO.version) || (G.APP_VERSION || '')
}

/* ───────── 元数据（引擎里是 const，取不到，按引擎原值复制） ───────── */

/** 9 类案由 + 自动识别，取值与 case.js CASE_TYPES 的 key 完全一致 */
export const CASE_TYPE_OPTIONS = [
  { value: 'auto', label: '自动识别（按案情判断）' },
  { value: 'sale', label: '买卖合同纠纷', group: '合同' },
  { value: 'service', label: '服务 / 承揽合同纠纷', group: '合同' },
  { value: 'loan', label: '民间借贷 / 借款合同纠纷', group: '合同' },
  { value: 'lease', label: '房屋租赁合同纠纷', group: '合同' },
  { value: 'construction', label: '建设工程施工合同纠纷', group: '合同' },
  { value: 'labor', label: '劳动争议', group: '劳动' },
  { value: 'tort', label: '侵权损害赔偿纠纷', group: '侵权' },
  { value: 'guarantee', label: '保证 / 担保责任纠纷', group: '合同' },
  { value: 'general', label: '合同 / 民商事纠纷（通用）', group: '通用' }
]

/** 我方视角：取值与 case.js analyzeCase 的 role 完全一致 */
export const ROLE_OPTIONS = [
  { value: 'plaintiff', label: '原告 / 申请人' },
  { value: 'defendant', label: '被告 / 被申请人' },
  { value: 'neutral', label: '中立研判' }
]

export function roleLabel(value) {
  for (let i = 0; i < ROLE_OPTIONS.length; i++) {
    if (ROLE_OPTIONS[i].value === value) return ROLE_OPTIONS[i].label
  }
  return ROLE_OPTIONS[2].label
}

export function caseTypeLabel(value) {
  for (let i = 0; i < CASE_TYPE_OPTIONS.length; i++) {
    if (CASE_TYPE_OPTIONS[i].value === value) return CASE_TYPE_OPTIONS[i].label
  }
  return '未指定'
}

/** 引擎单次处理上限（core.js MAX_INPUT_CHARS = 200000） */
export const MAX_INPUT_CHARS = 200000

/** 示例案情：与 case.js 的 SAMPLE_CASE 同一条（买卖合同货款纠纷） */
export const CASE_SAMPLE = `买卖合同货款纠纷

2023年5月10日，杭州某贸易公司（甲方）与苏州某制造公司（乙方）签订《采购合同》，约定甲方向乙方供应工业传感器1000台，单价500元，合同总价500,000元，乙方应于收货后30日内付清全款。

2023年5月25日，甲方按约将全部货物送达乙方指定仓库，乙方签收确认。

2023年6月24日付款期届满，乙方仅支付200,000元，余款300,000元经甲方多次催告仍未支付。

2023年8月1日，甲方向乙方发送律师函，要求支付余款300,000元及逾期利息。乙方以货物存在质量问题为由拒付，但未提供任何检验报告，也从未在收货后的合理期限内提出书面异议。

现甲方拟起诉乙方，要求支付货款300,000元及自逾期之日起按同期LPR计算的逾期利息。`

/** 示例案情：与 caselaw.js 内部 SAMPLE 同一条（设备采购逾期交付） */
export const CASELAW_SAMPLE =
  '2025 年 3 月，甲公司与乙公司签订《设备采购合同》，约定乙公司向甲公司供应生产线设备一套，' +
  '总价 86 万元，2025 年 6 月 30 日前交付并完成安装调试，逾期交货按合同总价的 0.5%／日支付违约金。' +
  '乙公司 2025 年 7 月 18 日才交付设备，安装调试后又出现质量问题、参数不达标，甲公司多次书面催告整改仍未解决，已付货款 60 万元。' +
  '甲公司想起诉要求解除合同、返还货款并主张违约金；乙公司则主张违约金过高，设备问题是正常调试偏差。'

/** 类案检索里允许出现在「相关法条」中的法（与 caselaw.js 的 ARTICLE_LAWS 一致） */
export const CASELAW_ARTICLE_LAWS = [
  '中华人民共和国民法典',
  '中华人民共和国劳动合同法',
  '中华人民共和国劳动争议调解仲裁法',
  '中华人民共和国民事诉讼法'
]

/* ───────── 页面之间传案情（案例分析 → 类案检索） ───────── */

export const TEXT_STORE_KEY = 'lv_case_analysis_text'

export function saveCaseText(text) {
  try {
    localStorage.setItem(TEXT_STORE_KEY, String(text || ''))
  } catch (e) {
    /* 隐私模式下不可用，忽略 */
  }
}

export function readCaseText() {
  try {
    const v = localStorage.getItem(TEXT_STORE_KEY)
    return v == null ? '' : String(v)
  } catch (e) {
    return ''
  }
}

export function clearCaseText() {
  try {
    localStorage.removeItem(TEXT_STORE_KEY)
  } catch (e) {
    /* ignore */
  }
}

/**
 * 类案检索页的路由地址。
 * 该页已从「案件研判」提为一级菜单，路径固定为 /caselaw；
 * 早期子菜单形态（/lv/case-study/caselaw、/lv/case/caselaw）作为候选兜底。
 */
export function caselawPath(router) {
  const candidates = ['/caselaw', '/lv/case/caselaw', '/lv/case-study/caselaw']
  for (let i = 0; i < candidates.length; i++) {
    const path = candidates[i]
    if (!router) return path
    try {
      const res = router.resolve(path)
      if (!isMissRoute(res)) return path
    } catch (e) {
      /* resolve 失败就继续试下一个 */
    }
  }
  return candidates[0]
}

/**
 * 判断 router.resolve 的结果是不是「没注册、落到兜底路由」。
 * 本项目的兜底规则是 { path: '*', redirect: '/404' }，resolve 之后
 * matched 里剩下的那条路径是 /404（不是 '*'），所以要一并认掉，
 * 否则会误判成「路由存在」而 push 到 404 页。
 */
function isMissRoute(res) {
  const m = (res && res.route && res.route.matched) || []
  if (!m.length) return true
  const last = m[m.length - 1]
  const lastPath = last.path || ''
  if (lastPath === '*' || lastPath === '/*' || lastPath === '/404') return true
  if (last.name === '404' || last.name === '*') return true
  const full = (res.route && res.route.fullPath) || ''
  if (full === '/404' || full.indexOf('/404?') === 0) return true
  return false
}

/* ───────── 字数（引擎 countChars 不计空白） ───────── */

export function charCount(text) {
  const f = engineFn('countChars')
  if (f) {
    try {
      return f(text || '')
    } catch (e) {
      /* 兜底 */
    }
  }
  return String(text || '').replace(/\s/g, '').length
}

/* ───────── 案由「把握度」 ───────── */

/**
 * 引擎 detectCaseType 返回 { id, name, s }，s 是命中该案由识别正则的条数。
 * 库里 8 个具体案由各配 2-3 条识别特征、通用案由 1 条，因此：
 *   s >= 2 → 高（两条以上特征同时命中），s == 1 → 中（单条特征命中），s == 0 → 低。
 * 手动指定案由时不看 s，直接标注「手动指定」。
 */
export function confidenceOf(result) {
  if (!result) return { key: 'low', text: '—', hit: 0 }
  const detected = result.detected || {}
  const hit = Number(detected.s || 0)
  if (result.type !== detected.id) {
    return { key: 'manual', text: '手动指定', hit: hit }
  }
  if (!hit) return { key: 'low', text: '低', hit: 0 }
  if (hit === 1) return { key: 'mid', text: '中', hit: 1 }
  return { key: 'high', text: '高', hit: hit }
}

export function levelText(level) {
  if (level === 'high') return '证据缺口较大'
  if (level === 'mid') return '基本成立，待补证'
  return '证据较充分'
}

/* ───────── 法条预取 ───────── */

const seenSet = function () {
  return typeof Set === 'function' ? new Set() : null
}

/**
 * 从 analyzeCase() 的结果里收集「需要先取原文」的法条 pairs：[{ law, no }]。
 * renderCase 的 chip、caselaw 的 pickRelated 都只认已缓存的条文
 * （caselaw.js pickRelated 里 `if (!getArticle(law,no)) return`），不预取就是空列表。
 *
 * @param {Object} result analyzeCase() 的返回值
 * @param {Object} [opts] { broad: true } 时额外收集 relatedArticles(terms, 40) 的候选，
 *                        供类案检索页的「相关法条」用（引擎按 4 部法过滤后取前 10 条）
 */
export function collectLawPairs(result, opts) {
  const pairs = []
  const set = seenSet()
  const seen = {}
  const push = function (law, no) {
    if (!law || no == null) return
    const n = String(no).trim()
    if (!/^\d+$/.test(n)) return
    const key = law + '|' + n
    if (seen[key]) return
    if (set) {
      if (set.has(key)) return
      set.add(key)
    }
    seen[key] = 1
    pairs.push({ law: law, no: n })
  }
  const pushList = function (list) {
    if (!list || !list.length) return
    for (let i = 0; i < list.length; i++) {
      const x = list[i]
      if (x && x.law) push(x.law, x.no)
    }
  }

  if (!result) return pairs
  pushList(result.related)
  if (result.typeInfo) pushList(result.typeInfo.basis)
  pushList(result.focuses)
  pushList(result.focusMiss)

  // focuses 里的 basis 是数组，上面 pushList 会把 focus 对象当 {law,no} 过滤掉，这里补一遍
  const bases = function (list) {
    if (!list || !list.length) return
    for (let i = 0; i < list.length; i++) {
      const f = list[i]
      if (f && f.basis) pushList(f.basis)
    }
  }
  bases(result.focuses)
  bases(result.focusMiss)

  if (opts && opts.broad) {
    const ra = engineFn('relatedArticles')
    const mt = engineFn('matchedTerms')
    if (ra && mt) {
      try {
        const terms = mt(result.text, result.type) || []
        const candidates = ra(terms, 40) || []
        for (let i = 0; i < candidates.length; i++) {
          const x = candidates[i]
          if (!x || CASELAW_ARTICLE_LAWS.indexOf(x.law) < 0) continue
          push(x.law, x.no)
        }
      } catch (e) {
        /* 召回失败不影响主流程 */
      }
    }
  }

  return pairs
}

/** 预取法条原文进 window.LV_ART_CACHE，失败不阻断渲染 */
export function prefetchArticles(pairs) {
  const f = engineFn('LV_prefetchArticles')
  if (!f || !pairs || !pairs.length) return Promise.resolve({ total: 0, fetched: 0, missed: 0 })
  try {
    return Promise.resolve(f(pairs)).catch(function () {
      return { total: pairs.length, fetched: 0, missed: pairs.length }
    })
  } catch (e) {
    return Promise.resolve({ total: pairs.length, fetched: 0, missed: pairs.length })
  }
}

/* ───────── 纯计算（不碰 DOM） ───────── */

/**
 * 跑一次引擎分析。返回 null 表示引擎没加载 / 文本为空。
 * @param {String} text 案情
 * @param {String} typeSel 'auto' 或 9 类 key
 * @param {String} role plaintiff / defendant / neutral
 */
export function runAnalysis(text, typeSel, role) {
  const fn = engineFn('analyzeCase')
  const t = String(text || '').trim()
  if (!fn || !t) return null
  try {
    return fn(t, typeSel || 'auto', role || 'neutral')
  } catch (e) {
    return null
  }
}

/** 结果摘要：给结果区顶部的摘要条用（引擎渲染区里已有明细） */
export function summaryOf(result) {
  if (!result) return null
  const conf = confidenceOf(result)
  const fee = result.fee || 0
  return {
    type: result.type,
    typeLabel: (result.typeInfo && result.typeInfo.label) || '未识别',
    typeGroup: (result.typeInfo && result.typeInfo.group) || '',
    roleLabel: roleLabel(result.role),
    confidence: conf,
    score: result.score,
    level: result.level,
    levelText: levelText(result.level),
    amount: result.amount || 0,
    amountText: result.amount ? result.amount.toLocaleString('zh-CN') + ' 元' : '未识别',
    fee: fee,
    feeText: fee ? fee.toLocaleString('zh-CN') + ' 元' : '—',
    elements: (result.counts && result.counts.elements) || 0,
    elementHit: result.elements ? result.elements.filter(function (e) { return e.hit }).length : 0,
    missCount: result.missList ? result.missList.length : 0,
    focuses: (result.counts && result.counts.focuses) || 0,
    related: (result.counts && result.counts.related) || 0,
    dates: result.dates ? result.dates.length : 0,
    limitState: (result.limit && result.limit.state) || 'unknown',
    limitText: { ok: '时效内', warn: '临近时效', bad: '可能已过时效', unknown: '未识别日期' }[result.limit && result.limit.state] || '未识别',
    chars: charCount(result.text)
  }
}

/**
 * 落库用：把结果裁成「可序列化、可回看」的瘦身版。
 * 引擎结果里的 elements.evidence 带 RegExp（JSON.stringify 会变 {}），
 * 全文也没必要存两遍，所以只留结论字段。
 */
export function stripResultForSave(result) {
  if (!result) return null
  const pickBasis = function (basis) {
    return (basis || []).map(function (x) { return { law: x.law, no: x.no } })
  }
  return {
    engine: engineVersion(),
    type: result.type,
    typeName: (result.typeInfo && result.typeInfo.label) || '',
    typeGroup: (result.typeInfo && result.typeInfo.group) || '',
    role: result.role,
    roleLabel: roleLabel(result.role),
    detected: { id: result.detected && result.detected.id, name: result.detected && result.detected.name, hits: result.detected && result.detected.s },
    score: result.score,
    level: result.level,
    levelText: levelText(result.level),
    amount: result.amount,
    amountRaw: result.amountRaw,
    fee: result.fee,
    limit: { state: result.limit && result.limit.state, years: result.limit && result.limit.years, note: result.limit && result.limit.note, anchor: result.limit && result.limit.anchor ? result.limit.anchor.date : null },
    elements: (result.elements || []).map(function (e) { return { name: e.name, weight: e.weight, desc: e.desc, hit: e.hit } }),
    missList: (result.missList || []).map(function (e) { return e.name }),
    focuses: (result.focuses || []).map(function (f) { return { name: f.name, note: f.note, basis: pickBasis(f.basis) } }),
    focusMiss: (result.focusMiss || []).map(function (f) { return f.name }),
    evidence: (result.evidence || []).map(function (e) { return { name: e.name, purpose: e.purpose, have: e.have, checked: e.checked } }),
    strategies: (result.strategies || []).map(function (s) { return { title: s.title, points: (s.points || []).slice() } }),
    related: (result.related || []).map(function (x) { return { law: x.law, no: x.no, label: x.label } }),
    dates: (result.dates || []).map(function (d) { return { date: d.date } }),
    chars: charCount(result.text),
    counts: result.counts
  }
}

/** 默认标题：「买卖合同纠纷 · 2026-11-18 21:30」 */
export function defaultTitle(result) {
  const label = (result && result.typeInfo && result.typeInfo.label) || '案例分析'
  const d = new Date()
  const pad = function (n) { return n < 10 ? '0' + n : String(n) }
  return label + ' · ' + d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) +
    ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes())
}

/* ───────── 引擎弹窗的关闭绑定 ───────── */

/**
 * 引擎的 #modal（证据目录 / 法条原文）是 public/index.html 里的静态节点，
 * 但引擎脚本里没有给 .modal-x / .modal-mask 的 [data-close] 绑定事件
 * （core.js 只定义了 closeModal，没找到调用点），所以弹窗打开后点 ✕、
 * 点遮罩都关不掉，用户会被卡住。
 *
 * 这里补一个委托监听：点 [data-close] 或按 Esc 调引擎的 closeModal()。
 * 只加在 #modal 上、用 dataset 标记幂等，重复调用不会重复绑定；
 * 不修改 public/lvheng/js 下的引擎文件。
 */
export function bindEngineModalClose() {
  if (typeof document === 'undefined') return
  const modal = document.getElementById('modal')
  if (!modal || modal.dataset.closeBound) return
  modal.dataset.closeBound = '1'
  modal.addEventListener('click', function (e) {
    const t = e.target
    if (!t || !t.closest) return
    if (!t.closest('[data-close]')) return
    const close = engineFn('closeModal')
    if (close) close()
  })
  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Escape') return
    if (modal.classList.contains('hidden')) return
    const close = engineFn('closeModal')
    if (close) close()
  })
}

/* ───────── 类案检索页：读引擎渲染出来的东西 ───────── */

/** 稳定取元素的 id 版 $（引擎自己也会用 document.querySelector） */
export function byId(id) {
  if (typeof document === 'undefined') return null
  return document.getElementById(id)
}

/** 引擎渲染完的检索式文本（#clsQuery 是 textarea，用户可能改过） */
export function readSearchQuery() {
  const ta = byId('clsQuery')
  return ta ? String(ta.value || '').trim() : ''
}

/** 引擎渲染的元素 chips：[{ key, text, on }] */
export function readFacets() {
  const host = byId('clsResult')
  if (!host) return []
  const nodes = host.querySelectorAll('.cls-facet')
  const out = []
  for (let i = 0; i < nodes.length; i++) {
    out.push({
      key: nodes[i].getAttribute('data-facet') || '',
      text: (nodes[i].textContent || '').trim(),
      on: nodes[i].className.indexOf('is-on') >= 0
    })
  }
  return out
}

/** 引擎渲染的三套预设：[{ key, text, note }] */
export function readPresets() {
  const host = byId('clsResult')
  if (!host) return []
  const nodes = host.querySelectorAll('[data-preset]')
  const out = []
  for (let i = 0; i < nodes.length; i++) {
    const title = nodes[i].querySelector('.cls-preset-title')
    const note = nodes[i].querySelector('.cls-preset-note')
    out.push({
      key: nodes[i].getAttribute('data-preset') || '',
      text: title ? (title.textContent || '').trim() : (nodes[i].textContent || '').trim(),
      note: note ? (note.textContent || '').trim() : ''
    })
  }
  return out
}

/** 引擎渲染的相关法条 chip 数量（.law-chip 在「相关法条」与「裁判规则依据」里都会出现） */
export function countLawChips() {
  const host = byId('clsResult')
  if (!host) return 0
  // 「四、相关法条」那一栏才是引擎召回的条文数（hero 里的「N 条相关法条」同源）；
  // 裁判口径里的法条 chip 是依据标注，不重复计入，否则页面上的数字会自相矛盾。
  const arts = host.querySelectorAll('.cls-arts .law-chip')
  if (arts.length) return arts.length
  return host.querySelectorAll('.law-chip').length
}

/** 引擎渲染的检索式数量（三套预设） */
export function countPresets() {
  const host = byId('clsResult')
  return host ? host.querySelectorAll('[data-preset]').length : 0
}

/** 类案检索页的落库数据：keywords 必填（后端校验），facets / result 存 JSON */
export function caselawSavePayload(text, typeSel) {
  const result = runAnalysis(text, typeSel, 'neutral')
  const facets = readFacets()
  const presets = readPresets()
  const query = readSearchQuery()
  const fallback = String(text || '').trim().slice(0, 60)
  return {
    caseType: (result && result.type) || (typeSel && typeSel !== 'auto' ? typeSel : 'general'),
    keywords: (presets.length && presets[0].text ? presets[0].text : query || fallback).slice(0, 480),
    facets: {
      type: (result && result.typeInfo && result.typeInfo.label) || caseTypeLabel(typeSel),
      typeId: (result && result.type) || typeSel,
      facets: facets.map(function (f) { return { key: f.key, text: f.text, on: f.on } }),
      amount: (result && result.amount) || 0,
      focuses: (result && result.focuses || []).map(function (f) { return f.name }),
      chars: charCount(text)
    },
    result: {
      engine: engineVersion(),
      query: query,
      presets: presets.map(function (p) { return { key: p.key, title: p.text, note: p.note } }),
      relatedCount: countLawChips(),
      typeName: (result && result.typeInfo && result.typeInfo.label) || '',
      typeId: (result && result.type) || typeSel,
      amount: (result && result.amount) || 0,
      focuses: (result && result.focuses || []).map(function (f) { return f.name }),
      chars: charCount(text)
    }
  }
}
