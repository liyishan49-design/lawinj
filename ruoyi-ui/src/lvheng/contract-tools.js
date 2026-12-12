/**
 * 律衡 · 合同工具页的引擎适配层
 *
 * 背景：七个工具页的渲染逻辑原本写在 public/lvheng/js/review_plus.js 里，
 * 但那份文件是 IIFE，只对外导出 window.ReviewPlus，triageTab / numbersTab /
 * buildTemplate / renderTemplate / clausesTab / runCompare / batchTableHtml /
 * milestonesHtml 全部私有，且 public 下的引擎文件不允许改动。
 *
 * 所以这里按旧实现的 HTML 结构（类名沿用 engine.css 的 .cd-* / .cp-*，
 * 外层套 .lv-engine 即生效）复刻一遍渲染与事件绑定，纯计算一律调用引擎的
 * 全局函数：runReview / splitClauses / countChars / diffClauses / scaffoldFor /
 * auditNumbers / triageOf / clauseVariants / extractMilestones / wordTable /
 * downloadWordReport / bindLawChips / bindCopyButtons / LV_prefetchArticles。
 *
 * 那些是 function 声明（在 window 上），而 BUCKET_META / CLAUSE_LIBRARY /
 * CLAUSE_KEYS 是顶层 const（只在全局词法环境里），因此前者走 engineFn()，
 * 后者必须用裸标识符 + typeof 守卫。
 */

const G = typeof window !== 'undefined' ? window : {}

/** 取引擎全局函数，未加载时返回 null（页面据此给「刷新页面」提示） */
export function engineFn(name) {
  return G && typeof G[name] === 'function' ? G[name] : null
}

export function engineReady() {
  return !!(engineFn('runReview') && engineFn('splitClauses'))
}

export function engineVersionInfo() {
  const info = G.LV_ENGINE_INFO || {}
  const base = info.baseRules || 21
  const type = info.typeRules || 18
  const sensitive = info.sensitiveRules || 8
  return {
    base: base,
    type: type,
    sensitive: sensitive,
    total: info.rules || (base + type + sensitive),
    version: info.version || ''
  }
}

const ESC_MAP = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }

/** escapeHtml 在引擎里是 const（不在 window 上），取不到就用等价实现 */
export function h(value) {
  const esc = engineFn('escapeHtml')
  if (esc) {
    try {
      return esc(value == null ? '' : value)
    } catch (e) {
      // 落到下面的兜底
    }
  }
  return String(value == null ? '' : value).replace(/[&<>"']/g, function (k) { return ESC_MAP[k] })
}

const TYPE_LABELS = {
  general: '通用合同',
  sale: '买卖 / 采购',
  lease: '租赁',
  service: '服务 / 承揽',
  labor: '劳动 / 劳务',
  loan: '借款'
}
const STANCE_LABELS = { neutral: '中立审查', partyA: '站在甲方', partyB: '站在乙方' }
const LEVEL_TEXT = { high: '高危', mid: '中危', low: '提示' }
const BUCKET_ORDER = ['must', 'nego', 'accept']

export function charCount(text) {
  const f = engineFn('countChars')
  if (f) {
    try {
      return f(text || '')
    } catch (e) {
      // 兜底
    }
  }
  return String(text || '').replace(/\s/g, '').length
}

export function clauseCount(text) {
  const f = engineFn('splitClauses')
  if (!f || !text) return 0
  try {
    return f(text).length
  } catch (e) {
    return 0
  }
}

/** 跑一次规则引擎；引擎没加载时抛错，由页面转成提示 */
export function runEngine(text, engineType, stance) {
  const f = engineFn('runReview')
  if (!f) throw new Error('规则引擎未加载，请刷新页面后重试')
  return f(String(text || ''), engineType || 'general', stance || 'partyA')
}

/* ───────── 法条原文预取 ───────── */

/** 从审查结果里收集去重后的「法律|条号」，供 LV_prefetchArticles 拉原文 */
export function collectLawPairs(result) {
  const seen = {}
  const pairs = []
  const findings = (result && result.findings) || []
  findings.forEach(function (f) {
    const basis = f.basis || []
    basis.forEach(function (b) {
      if (!b || !b.law || !b.no) return
      const key = b.law + '|' + b.no
      if (seen[key]) return
      seen[key] = true
      pairs.push({ law: b.law, no: b.no })
    })
  })
  return pairs
}

export async function prefetchLawArticles(result) {
  const pairs = collectLawPairs(result)
  if (!pairs.length) return { total: 0, fetched: 0 }
  const f = engineFn('LV_prefetchArticles')
  if (!f) return { total: pairs.length, fetched: 0, skipped: true }
  try {
    const res = await f(pairs)
    return {
      total: pairs.length,
      fetched: (res && res.fetched != null) ? res.fetched : pairs.length,
      error: (res && res.error) || ''
    }
  } catch (e) {
    return { total: pairs.length, fetched: 0, error: (e && e.message) || String(e) }
  }
}

/* ───────── 共用小结构 ───────── */

export function padPanel(inner) {
  return '<div class="panel cd-panel"><div class="cd-pad">' + inner + '</div></div>'
}

function levelTag(level) {
  return '<span class="lv ' + (level || 'mid') + '">' + (LEVEL_TEXT[level] || '中危') + '</span>'
}

/** 结果顶部小结条；「看完整审查报告」由 bindEngineBody 绑定跳转 */
export function summaryHtml(result, label) {
  const c = result.counts || {}
  const levelText = result.level === 'high' ? '高风险' : result.level === 'mid' ? '中风险' : '风险较低'
  return '' +
    '<div class="cd-sum">' +
    '<div class="cd-sum-score"><b>' + result.score + '</b><small>/100</small><i>' + levelText + '</i></div>' +
    '<div class="cd-sum-body">' +
    '<div class="cd-sum-title">' + h(label) + ' · 共 ' + result.clauses.length + ' 个条款，命中 ' + result.findings.length + ' 处</div>' +
    '<div class="cd-sum-stats">' +
    '<span class="s-high">高危 ' + (c.high || 0) + '</span>' +
    '<span class="s-mid">中危 ' + (c.mid || 0) + '</span>' +
    '<span class="s-low">提示 ' + (c.low || 0) + '</span>' +
    '<span class="s-miss">缺失 ' + (c.missing || 0) + '</span>' +
    '<span class="cd-sum-meta">' + h(TYPE_LABELS[result.type] || '通用合同') + ' · ' + h(STANCE_LABELS[result.stance] || '中立审查') + '</span>' +
    '</div></div>' +
    '<button class="link-btn" data-act="full">看完整审查报告</button>' +
    '</div>'
}

function bindFullReport(root, router) {
  if (!root || !router) return
  const btn = root.querySelector('[data-act="full"]')
  if (!btn || btn.dataset.bound) return
  btn.dataset.bound = '1'
  btn.addEventListener('click', function () {
    router.push('/lv/contract/review')
  })
}

/** 给一段由 innerHTML 注入的结果挂上引擎的通用交互（法条卡片、复制按钮、跳转） */
export function bindEngineBody(root, router) {
  if (!root) return
  const lawChips = engineFn('bindLawChips')
  if (lawChips) {
    try {
      lawChips(root)
    } catch (e) {
      // 法条卡片绑定失败不影响主体
    }
  }
  const copyButtons = engineFn('bindCopyButtons')
  if (copyButtons) {
    try {
      copyButtons(root)
    } catch (e) {
      // 同上
    }
  }
  bindFullReport(root, router)
}

/* ══════════ 一、谈判清单 ══════════ */

function bucketMeta(bucket) {
  const defaults = {
    must: { text: '必须改', hint: '不改会有法律效力或重大商业风险，谈判优先级最高' },
    nego: { text: '争取改', hint: '有谈判空间，可以拿来交换其他条件' },
    accept: { text: '可接受', hint: '风险在可承受范围内，留着并留痕即可' }
  }
  try {
    if (typeof BUCKET_META !== 'undefined' && BUCKET_META && BUCKET_META[bucket]) return BUCKET_META[bucket]
  } catch (e) {
    // BUCKET_META 未加载
  }
  return defaults[bucket] || { text: bucket, hint: '' }
}

function bucketOf(finding) {
  if (finding.bucket) return finding.bucket
  const triageOf = engineFn('triageOf')
  if (!triageOf) return 'nego'
  try {
    return triageOf(finding).bucket || 'nego'
  } catch (e) {
    return 'nego'
  }
}

function negoOf(finding) {
  if (finding.nego) return finding.nego
  const triageOf = engineFn('triageOf')
  if (!triageOf) return ''
  try {
    return triageOf(finding).nego || ''
  } catch (e) {
    return ''
  }
}

/** 三档条数，页面顶部统计用 */
export function triageStats(result) {
  const groups = { must: 0, nego: 0, accept: 0 }
  const findings = (result && result.findings) || []
  findings.forEach(function (f) {
    const b = bucketOf(f)
    groups[b] = (groups[b] || 0) + 1
  })
  return { total: findings.length, must: groups.must, nego: groups.nego, accept: groups.accept }
}

export function triageHtml(result) {
  const groups = { must: [], nego: [], accept: [] }
  const findings = (result && result.findings) || []
  findings.forEach(function (f) {
    const b = bucketOf(f)
    ;(groups[b] || groups.nego).push(f)
  })

  const chips = '' +
    '<div class="cp-filter" id="cpTriageFilter">' +
    '<button class="cp-chip-btn is-on" data-bucket="all">全部 <b>' + findings.length + '</b></button>' +
    BUCKET_ORDER.map(function (b) {
      return '<button class="cp-chip-btn" data-bucket="' + b + '">' + h(bucketMeta(b).text) + ' <b>' + groups[b].length + '</b></button>'
    }).join('') +
    '</div>'

  const secs = BUCKET_ORDER.map(function (b) {
    const items = groups[b]
    const meta = bucketMeta(b)
    const body = items.length
      ? items.map(function (f) {
        const nego = negoOf(f)
        return '' +
          '<div class="cp-tri" data-bucket="' + b + '">' +
          '<div class="cp-tri-head">' + levelTag(f.level) +
          '<b>' + h(f.name) + '</b>' +
          '<span class="cp-tri-where">' + h(f.clauseLabel || '') + '</span></div>' +
          (f.excerpt ? '<div class="cp-tri-ex">' + h(f.excerpt) + '</div>' : '') +
          (nego ? '<div class="cp-tri-nego"><i>让步策略</i>' + h(nego) + '</div>' : '') +
          (f.advice ? '<div class="cp-tri-adv">' + h(f.advice) + '</div>' : '') +
          '</div>'
      }).join('')
      : '<p class="empty-tip">这一类没有命中项。</p>'
    return '' +
      '<section class="cp-sec" data-bucket="' + b + '">' +
      '<div class="cp-sec-head"><span class="cp-dot ' + b + '"></span><b>' + h(meta.text) + '</b>' +
      '<span class="cp-sec-hint">' + h(meta.hint || '') + '</span><em>' + items.length + '</em></div>' +
      body +
      '</section>'
  }).join('')

  const intro = '<p class="empty-tip" style="margin-bottom:12px">分档只回答一件事：' +
    '<b>哪一条不改会出事，哪一条可以用来交换</b>。具体让步幅度仍要结合客户的商业目标判断。</p>'
  return intro + chips + secs
}

/** 三档筛选 chips（照旧实现的 data-bucket 过滤） */
export function bindTriage(root) {
  if (!root) return
  const bar = root.querySelector('#cpTriageFilter')
  if (!bar || bar.dataset.bound) return
  bar.dataset.bound = '1'
  bar.addEventListener('click', function (e) {
    const btn = e.target.closest ? e.target.closest('.cp-chip-btn') : null
    if (!btn) return
    const bucket = btn.dataset.bucket
    const chips = bar.querySelectorAll('.cp-chip-btn')
    Array.prototype.forEach.call(chips, function (b) {
      b.classList.toggle('is-on', b === btn)
    })
    const blocks = root.querySelectorAll('.cp-sec, .cp-tri')
    Array.prototype.forEach.call(blocks, function (el) {
      el.classList.toggle('hidden', bucket !== 'all' && el.dataset.bucket !== bucket)
    })
  })
}

/* ══════════ 二、数字与日期校验 ══════════ */

export function numberIssues(text) {
  const f = engineFn('auditNumbers')
  if (!f) return null
  try {
    return f(text || '') || []
  } catch (e) {
    return []
  }
}

export function numbersStats(issues) {
  const list = issues || []
  return {
    total: list.length,
    high: list.filter(function (x) { return x.level === 'high' }).length
  }
}

export function numbersHtml(issues) {
  if (issues === null) {
    return '<p class="empty-tip">数字校验模块未加载，请确认 public/lvheng/js/contractplus.js 已引入。</p>'
  }
  if (!issues.length) {
    return '<p class="empty-tip">金额、比例、日期没有发现明显的前后矛盾。仍建议人工核对付款节点与验收节点是否对得上。</p>'
  }
  const rows = issues.map(function (it) {
    return '' +
      '<div class="cp-num">' +
      '<div class="cp-num-head">' + levelTag(it.level) + '<b>' + h(it.name) + '</b></div>' +
      (it.excerpt ? '<div class="cp-num-ex">' + h(it.excerpt) + '</div>' : '') +
      '<div class="cp-num-why">' + h(it.why) + '</div>' +
      (it.advice ? '<div class="cp-num-adv"><i>怎么改</i>' + h(it.advice) + '</div>' : '') +
      '</div>'
  }).join('')
  return '<p class="empty-tip" style="margin-bottom:12px">共 ' + issues.length +
    ' 处数字或日期问题。这类错误一旦写进合同，解释成本远高于改一次。</p>' + rows
}

/* ══════════ 三、模板比对 ══════════ */

export function templateIntro(result) {
  return '<p class="hint" style="margin:0 0 12px">用「' + h(TYPE_LABELS[result.type] || '通用') +
    '」类型的标准条款骨架逐条对照：骨架里该有而没有的、被改写得面目全非的、合同自己加的，都会列出来。' +
    '只做结构核对，不判断商业条款是否合理——那是「合同审查 · 风险明细」的事。</p>'
}

/** 返回 diffClauses 的结果 + total（骨架条数） */
export function buildTemplateCompare(result) {
  const scaffoldFor = engineFn('scaffoldFor')
  const diffClauses = engineFn('diffClauses')
  if (!scaffoldFor || !diffClauses) throw new Error('模板比对模块未加载，请刷新页面')
  const scaffold = scaffoldFor((result && result.type) || 'general') || []
  const oldClauses = scaffold.map(function (c) {
    return { head: c.head, title: c.title, body: c.title + '：' + c.body }
  })
  const res = diffClauses(oldClauses, (result && result.clauses) || [])
  res.total = scaffold.length
  return res
}

export function templateStats(t) {
  const stats = (t && t.stats) || {}
  return {
    total: (t && t.total) || 0,
    same: stats.same || 0,
    changed: stats.changed || 0,
    removed: stats.removed || 0,
    added: stats.added || 0
  }
}

export function templateHtml(t) {
  const stats = t.stats || {}
  const pairs = t.pairs || []
  const chip = function (s) {
    if (s === 'removed') return '<span class="cp-tag miss">骨架有、合同缺</span>'
    if (s === 'added') return '<span class="cp-tag extra">合同自拟</span>'
    if (s === 'changed') return '<span class="cp-tag changed">表述被改</span>'
    return '<span class="cp-tag same">一致</span>'
  }
  const rows = pairs.map(function (p) {
    const title = (p.old && p.old.title) || (p.new && p.new.title) || ''
    return '' +
      '<div class="cp-tmpl">' +
      '<div class="cp-tmpl-head">' + chip(p.status) + '<b>' + h(title) + '</b>' +
      (p.sim != null ? '<span class="cp-sim">相似度 ' + Math.round(p.sim * 100) + '%</span>' : '') +
      '</div>' +
      (p.status === 'same' ? '' :
        '<div class="cp-tmpl-cols">' +
        '<div><i>标准骨架</i>' + (p.old ? h(p.old.body || '') : '<span class="cp-none">（合同中没有对应条款）</span>') + '</div>' +
        '<div><i>合同实际</i>' + (p.new ? h(p.new.body || '') : '<span class="cp-none">（未采用）</span>') + '</div>' +
        '</div>') +
      '</div>'
  }).join('')
  return '<p class="empty-tip" style="margin-bottom:12px">骨架 ' + t.total + ' 条：一致 ' +
    ((stats.same || 0) + (stats.changed || 0)) + ' 条、缺失 ' + (stats.removed || 0) +
    ' 条、合同自拟 ' + (stats.added || 0) + ' 条。</p>' + rows
}

/* ══════════ 四、条款库 ══════════ */

export function clauseOptions() {
  try {
    if (typeof CLAUSE_KEYS !== 'undefined' && typeof CLAUSE_LIBRARY !== 'undefined' && CLAUSE_KEYS && CLAUSE_LIBRARY) {
      return CLAUSE_KEYS.map(function (k) {
        return { key: k, name: (CLAUSE_LIBRARY[k] && CLAUSE_LIBRARY[k].name) || k }
      })
    }
  } catch (e) {
    // 条款库未加载
  }
  return []
}

export function clauseVariantsOf(key, side) {
  const f = engineFn('clauseVariants')
  if (!f) return null
  try {
    return f(key, side) || []
  } catch (e) {
    return []
  }
}

export function variantsHtml(list) {
  if (list === null) {
    return '<p class="empty-tip">条款库模块未加载，请确认 public/lvheng/js/contractplus.js 已引入。</p>'
  }
  if (!list.length) {
    return '<p class="empty-tip">该组合下没有备选表述，可更换立场再试。</p>'
  }
  return list.map(function (v, i) {
    return '' +
      '<div class="cp-variant">' +
      '<div class="cp-variant-head"><b>' + h(v.title || '备选表述 ' + (i + 1)) + '</b>' +
      '<span class="cp-variant-side">' + (v.side === 'a' ? '偏甲方' : v.side === 'b' ? '偏乙方' : '通用') + '</span></div>' +
      '<div class="cp-variant-body">' + h(v.body) + '</div>' +
      '<div class="cp-variant-ops">' +
      '<button class="link-btn" data-vi="' + i + '" data-act="append">追加到合同末尾</button>' +
      '<button class="link-btn" data-vi="' + i + '" data-act="copy">复制</button>' +
      '</div></div>'
  }).join('')
}

/**
 * 给备选表述挂事件：handlers = { list, onAppend(body), onCopy(body) }
 * 用索引而不是把正文塞进 data 属性，避免长文本转义出错。
 */
export function bindVariantActions(root, handlers) {
  if (!root || !handlers) return
  const buttons = root.querySelectorAll('[data-vi]')
  Array.prototype.forEach.call(buttons, function (btn) {
    if (btn.dataset.bound) return
    btn.dataset.bound = '1'
    btn.addEventListener('click', function () {
      const item = (handlers.list || [])[Number(btn.dataset.vi)]
      if (!item) return
      if (btn.dataset.act === 'append') {
        if (handlers.onAppend) handlers.onAppend(item.body)
      } else if (handlers.onCopy) {
        handlers.onCopy(item.body)
      }
    })
  })
  const copyButtons = engineFn('bindCopyButtons')
  if (copyButtons) {
    try {
      copyButtons(root)
    } catch (e) {
      // 忽略
    }
  }
}

/* ══════════ 五、版本对比 ══════════ */

function deltaHtml(a, b) {
  const cls = b > a ? 'cp-up' : b < a ? 'cp-down' : ''
  return '<b class="' + cls + '">' + a + ' → ' + b + '</b>'
}

function compareHtml(r1, r2, diff) {
  const dScore = r2.score - r1.score
  const stats = diff.stats || {}
  const changed = (stats.changed || 0) + (stats.added || 0) + (stats.removed || 0)
  const color = dScore < 0 ? 'var(--high)' : dScore > 0 ? 'var(--pass)' : 'var(--ink-2)'
  const summary = '' +
    '<div class="verdict">' +
    '<div class="verdict-score">' +
    '<div class="score-num" style="color:' + color + '">' + (dScore > 0 ? '+' : '') + dScore + '<small>分</small></div>' +
    '<div class="score-label">回稿后评分变化</div>' +
    '<div class="score-level">' + r1.score + ' → ' + r2.score + '</div>' +
    '</div>' +
    '<div class="verdict-meta">' +
    '<div class="verdict-title">对方回稿改了 ' + changed + ' 处：改写 ' + (stats.changed || 0) +
    '、新增 ' + (stats.added || 0) + '、删除 ' + (stats.removed || 0) + '</div>' +
    '<div class="stat-row">' +
    '<div class="stat s-high">高危 ' + deltaHtml(r1.counts.high, r2.counts.high) + '</div>' +
    '<div class="stat s-mid">中危 ' + deltaHtml(r1.counts.mid, r2.counts.mid) + '</div>' +
    '<div class="stat s-low">提示 ' + deltaHtml(r1.counts.low, r2.counts.low) + '</div>' +
    '<div class="stat s-miss">缺失 ' + deltaHtml(r1.counts.missing, r2.counts.missing) + '</div>' +
    '</div></div></div>'

  const pairs = (diff.pairs || []).filter(function (p) { return p.status !== 'same' })
  const items = pairs.length
    ? pairs.map(function (p) {
      const tag = p.status === 'added' ? '<span class="cp-tag extra">新增</span>'
        : p.status === 'removed' ? '<span class="cp-tag miss">删除</span>'
          : '<span class="cp-tag changed">改写</span>'
      const title = (p.new && p.new.title) || (p.old && p.old.title) || ''
      const words = (p.wordDiff || []).map(function (w) {
        if (w.type === 'del') return '<del>' + h(w.text) + '</del>'
        if (w.type === 'add') return '<ins>' + h(w.text) + '</ins>'
        return h(w.text)
      }).join('')
      const body = words || h((p.new && p.new.body) || (p.old && p.old.body) || '')
      return '' +
        '<div class="cp-diff-item">' +
        '<div class="cp-diff-head">' + tag + '<b>' + h(title) + '</b>' +
        (p.sim != null ? '<span class="cp-sim">相似度 ' + Math.round(p.sim * 100) + '%</span>' : '') +
        '</div>' +
        '<div class="cp-diff-body">' + body + '</div>' +
        '</div>'
    }).join('')
    : '<p class="empty-tip">两版逐条一致，没有实质改动。</p>'

  return summary + '<div class="cp-diff-list">' + items + '</div>'
}

/** 左栏原稿 vs 右栏回稿：逐条 diff + 两次审查，评分变化一眼可见 */
export function compareTexts(oldText, newText, engineType, stance) {
  const splitClauses = engineFn('splitClauses')
  const diffClauses = engineFn('diffClauses')
  if (!splitClauses || !diffClauses) throw new Error('对比模块未加载，请刷新页面')
  const diff = diffClauses(splitClauses(oldText), splitClauses(newText))
  const r1 = runEngine(oldText, engineType, stance)
  const r2 = runEngine(newText, engineType, stance)
  return {
    diff: diff,
    oldResult: r1,
    newResult: r2,
    stats: diff.stats || {},
    scoreOld: r1.score,
    scoreNew: r2.score,
    dScore: r2.score - r1.score,
    html: compareHtml(r1, r2, diff)
  }
}

/* ══════════ 六、批量审查 ══════════ */

/** 导出批量汇总 Word（表头与旧实现一致） */
export function batchWordReport(records) {
  const wordTable = engineFn('wordTable')
  const downloadWordReport = engineFn('downloadWordReport')
  const dateStamp = engineFn('dateStamp')
  if (!wordTable || !downloadWordReport) throw new Error('导出模块未加载，请刷新页面')
  const list = records || []
  const rows = list.map(function (x) {
    if (x.error) {
      return [h(x.name), '<span class="cp-none">读取失败</span>', '—', '—', '—', '—', '—', h(x.error)]
    }
    const r = x.r
    const top = (r.findings || []).slice(0, 3).map(function (f) { return f.name }).join('；')
    return [
      h(x.name),
      String(r.clauses.length),
      String(r.score),
      String(r.counts.high),
      String(r.counts.mid),
      String(r.counts.low),
      String(r.counts.missing),
      h(top)
    ]
  })
  const table = wordTable(
    ['文件', '条款', '评分', '高危', '中危', '提示', '缺失', '主要问题'],
    rows,
    ['20%', '7%', '7%', '7%', '7%', '7%', '7%', '38%']
  )
  const stamp = dateStamp ? dateStamp() : new Date().toISOString().slice(0, 10)
  downloadWordReport(
    '批量审查汇总_' + stamp + '.doc',
    '<h2 class="doc-h2">批量审查汇总</h2>' + table,
    '按当前规则库扫描，结论需律师复核',
    '批量审查汇总'
  )
}

/* ══════════ 七、写入台账 ══════════ */

export const MIL_KIND = { delivery: '交付', accept: '验收', pay: '付款', warranty: '质保', term: '期限' }

/** 类型与节点名常常是同一个词（验收 / 交付），重复时只显示一个 */
export function milestoneLabel(m) {
  const kt = MIL_KIND[m.kind] || '节点'
  return m.name && m.name !== kt ? kt + ' · ' + m.name : kt
}

export function milestoneRows(text) {
  const extractMilestones = engineFn('extractMilestones')
  if (!extractMilestones) return null
  let list = []
  try {
    list = extractMilestones(text || '') || []
  } catch (e) {
    list = []
  }
  return list.map(function (m, i) {
    return {
      index: i,
      kind: m.kind || '',
      name: m.name || '',
      label: milestoneLabel(m),
      date: m.date || '',
      raw: m.raw || '',
      checked: !!m.date
    }
  })
}

/** 写台账时用的期限标题：类型前缀 + 节点名（避免「交付 · 交付」） */
export function milestoneDeadlineLabel(row) {
  const kt = MIL_KIND[row.kind] || ''
  const name = row.name || ''
  if (!kt) return name || '合同节点'
  if (!name || name.indexOf(kt) === 0) return name || kt
  return kt + '：' + name
}
