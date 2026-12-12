/* ══════════════════════════════════════════════════════════
   review.js — 合同审查引擎与结果渲染
   ══════════════════════════════════════════════════════════ */

const SAMPLE_CONTRACT = `采购合同

甲方（采购方）：杭州云栖科技有限公司
住所：杭州市余杭区文一西路 969 号
乙方（供应方）：苏州恒泰精密制造有限公司
住所：苏州市吴中区木渎镇金枫路 18 号

第一条 合同标的
乙方向甲方供应型号为 HT-220 的工业传感器 500 台，单价人民币 1,200 元，总价人民币 600,000 元。

第二条 质量与验收
乙方保证货物符合国家标准及甲方技术要求。甲方应在收到货物后 3 日内完成验收，逾期未提出书面异议的，视为验收合格。验收标准以乙方出具的出厂检验报告为准。

第三条 付款方式
本合同签订后 5 个工作日内，甲方向乙方支付合同总价款的 60%；剩余 40% 于验收合格后 30 日内付清。

第四条 违约责任
乙方逾期交货的，每逾期一日按合同总价款的 5% 向甲方支付违约金，累计不超过合同总价款的 80%。甲方逾期付款的，应按日万分之五向乙方支付违约金。因乙方原因导致甲方损失的，乙方应赔偿甲方因此遭受的一切损失，包括但不限于直接损失、间接损失、可得利益损失及维权费用。

第五条 定金
本合同签订时，甲方向乙方支付定金人民币 100,000 元。若乙方违约，应双倍返还定金；若甲方违约，乙方有权没收定金并另行主张违约金。

第六条 知识产权
乙方交付的货物及其技术资料的知识产权归甲方所有。本合同条款的最终解释权归甲方所有。

第七条 争议解决
因本合同发生的争议，双方应友好协商解决；协商不成的，可向甲方所在地人民法院起诉，或提交苏州仲裁委员会仲裁。

第八条 其他
乙方有权根据生产情况单方调整交货时间。本合同一式两份，双方各执一份，自双方盖章之日起生效，有效期至 ____ 年 __ 月 __ 日。`;

const LEVEL_META = {
  high: { text: '高危', color: 'var(--high)' },
  mid:  { text: '中危', color: 'var(--mid)' },
  low:  { text: '提示', color: 'var(--low)' },
};

/* ───────── 本所审查规则（用户自定义，存在本机浏览器） ───────── */

const CUSTOM_RULES_KEY = 'lvheng.customRules.v1';
const CUSTOM_LEVEL_ORDER = { high: 0, mid: 1, low: 2 };

function normalizeCustomRule(raw) {
  const r = raw || {};
  const keyword = String(r.keyword || '').trim().slice(0, 40);
  if (!keyword) return null;
  return {
    id: String(r.id || ('cr_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7))),
    keyword,
    level: CUSTOM_LEVEL_ORDER[r.level] !== undefined ? r.level : 'mid',
    name: String(r.name || '').trim().slice(0, 40),
    advice: String(r.advice || '').trim().slice(0, 300),
    enabled: r.enabled !== false,
  };
}

function loadCustomRules() {
  try {
    if (typeof localStorage === 'undefined') return [];
    const raw = localStorage.getItem(CUSTOM_RULES_KEY);
    const arr = raw ? JSON.parse(raw) : [];
    return Array.isArray(arr) ? arr.map(normalizeCustomRule).filter(Boolean) : [];
  } catch (e) {
    return [];
  }
}

function saveCustomRulesLocal(list) {
  try {
    if (typeof localStorage === 'undefined') return;
    localStorage.setItem(CUSTOM_RULES_KEY, JSON.stringify(list || []));
  } catch (e) { /* 隐私模式或配额满：本次仍按内存里的规则跑 */ }
}

function saveCustomRules(list) {
  saveCustomRulesLocal(list);
  queueRulesSync(list);
}

/* ───── 本所规则 · 跟账号走（RuoYi 平台：存 lv_review_rule，换机器不丢） ───── */

const LV_RULE_API = '/dev-api/lv/review/rule';
let RULE_SYNC_TIMER = null;
let RULE_SYNC_STATE = 'idle'; // idle | synced | local | error

function lvRuleToken() {
  try {
    return (typeof localStorage !== 'undefined' && localStorage.getItem('lv_token')) || '';
  } catch (e) { return ''; }
}

function markRuleSync(state) {
  RULE_SYNC_STATE = state;
  if (typeof updateCustomRulesBadge === 'function') updateCustomRulesBadge();
}

function rulesForServer(list) {
  return (list || []).filter(Boolean).map(r => ({
    keyword: r.keyword,
    level: r.level,
    name: r.name,
    advice: r.advice,
    enabled: r.enabled ? 1 : 0,
  }));
}

function queueRulesSync(list) {
  if (RULE_SYNC_TIMER) clearTimeout(RULE_SYNC_TIMER);
  RULE_SYNC_TIMER = setTimeout(() => { pushRulesToServer(list); }, 600);
}

async function pushRulesToServer(list) {
  if (typeof fetch !== 'function') return;
  const t = lvRuleToken();
  if (!t) { markRuleSync('local'); return; }
  try {
    const res = await fetch(LV_RULE_API + '/sync', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + t },
      body: JSON.stringify(rulesForServer(list)),
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const j = await res.json();
    if (j && j.code && j.code !== 200) throw new Error(j.msg || ('code ' + j.code));
    markRuleSync('synced');
  } catch (e) {
    markRuleSync('error');
  }
}

async function pullRulesFromServer() {
  if (typeof fetch !== 'function') return null;
  const t = lvRuleToken();
  if (!t) { markRuleSync('local'); return null; }
  try {
    const res = await fetch(LV_RULE_API + '/list?pageNum=1&pageSize=500', {
      headers: { 'Authorization': 'Bearer ' + t },
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const j = await res.json();
    const rows = (j && (j.rows || (j.data && j.data.rows))) || [];
    const serverRules = rows.map(row => normalizeCustomRule({
      id: 'srv_' + row.id,
      keyword: row.keyword,
      level: row.level,
      name: row.name,
      advice: row.advice,
      enabled: row.enabled !== 0 && row.enabled !== false,
    })).filter(Boolean);
    const local = loadCustomRules();
    if (serverRules.length || !local.length) {
      saveCustomRulesLocal(serverRules);
      markRuleSync('synced');
      return serverRules.length;
    }
    // 服务端还没有、本地有：首次迁移，把本地推上去
    pushRulesToServer(local);
    return local.length;
  } catch (e) {
    markRuleSync('error');
    return null;
  }
}

function ruleSyncHint() {
  if (RULE_SYNC_STATE === 'synced') return '已同步到服务器，规则跟账号走，换机器也在。';
  if (RULE_SYNC_STATE === 'local') return '未登录服务器：规则只存在这台电脑的浏览器里。';
  if (RULE_SYNC_STATE === 'error') return '与服务器同步失败：规则已存本机，稍后重试。';
  return '规则正在与服务器同步…';
}

/** 合并导入的规则：保留原有规则，按关键词去重，返回新增/跳过条数 */
function mergeCustomRules(existing, incoming) {
  const list = (existing || []).slice();
  const seen = new Set(list.map(r => r.keyword));
  let added = 0;
  let skipped = 0;
  (incoming || []).forEach(raw => {
    const r = normalizeCustomRule(raw);
    if (!r || seen.has(r.keyword)) { skipped += 1; return; }
    seen.add(r.keyword);
    list.push(r);
    added += 1;
  });
  return { list, added, skipped };
}

/** 把本所规则套到合同上：每条规则只报第一处，其余次数记在 extra 里 */
function customRuleFindings(text, clauses, rules) {
  const out = [];
  const src = String(text || '');
  for (const r of (rules || [])) {
    if (!r || !r.enabled || !r.keyword) continue;
    const kw = r.keyword;
    let idx = src.indexOf(kw);
    if (idx < 0) continue;
    let count = 0;
    let p = idx;
    while (p >= 0) { count += 1; p = src.indexOf(kw, p + kw.length); }
    const clause = (clauses || []).find(c => idx >= c.start && idx < c.end)
      || (clauses || [])[clauses.length - 1] || null;
    out.push({
      ruleId: 'custom:' + r.id,
      level: r.level,
      name: r.name || ('本所关注：' + kw),
      category: '本所规则',
      basis: [],
      clauseIndex: clause ? clause.index : 0,
      clauseLabel: clause ? clause.title : '全文',
      excerpt: src.slice(Math.max(0, idx - 30), Math.min(src.length, idx + kw.length + 30)),
      why: '本所规则命中关键词「' + kw + '」。',
      advice: r.advice || '请按本所审查口径复核该处，确认是否需要在合同中补充或改写。',
      span: [idx, idx + kw.length],
      extra: Math.max(0, count - 1),
      fromCustom: true,
    });
  }
  return out;
}

/* ───────── 条款切分 ───────── */

function splitClauses(text) {
  const lines = text.split('\n');
  const marks = [];
  let offset = 0;

  for (const line of lines) {
    const t = line.trim();
    if (t) {
      let m = t.match(/^第([一二三四五六七八九十百千零〇\d]{1,8})条[\s、.．:：]*(.*)$/);
      if (!m) m = t.match(/^([一二三四五六七八九十]{1,3})[、.．]\s*(.*)$/);
      if (!m) m = t.match(/^(\d{1,2})[、.．]\s*(.{0,40})$/);

      if (m) {
        const at = offset + line.indexOf(t);
        const head = m[0].slice(0, m[0].length - (m[2] || '').length).trim();
        marks.push({ at, head, title: (m[2] || '').trim() });
      }
    }
    offset += line.length + 1;
  }

  const clauses = [];
  if (!marks.length) {
    return [{
      index: 0, start: 0, end: text.length,
      label: '全文', title: '合同全文',
      body: text,
    }];
  }

  if (marks[0].at > 0) {
    const pre = text.slice(0, marks[0].at);
    if (pre.trim()) {
      clauses.push({
        index: 0, start: 0, end: marks[0].at,
        label: '首部', title: '合同首部（当事人信息）',
        body: pre,
      });
    }
  }

  marks.forEach((mk, i) => {
    const end = i + 1 < marks.length ? marks[i + 1].at : text.length;
    const label = mk.head.replace(/[\s、.．:：]+$/, '');
    clauses.push({
      index: clauses.length,
      start: mk.at,
      end,
      label,
      title: mk.title ? `${label} ${mk.title}` : label,
      body: text.slice(mk.at, end),
    });
  });

  return clauses;
}

/* ───────── 审查执行 ───────── */

/** 这些规则在整份合同里只报一次（同一类提示分散在多条里没有意义） */
const GLOBAL_ONCE_RULES = new Set(['amount-uppercase']);

function runReview(text, type, stance) {
  const clauses = splitClauses(text);
  const ctx = { text, clauses, type, stance };

  clauses.forEach(c => { c.ctx = ctx; });

  const findings = [];
  const seen = new Map();

  for (const clause of clauses) {
    for (const rule of REVIEW_RULES) {
      let hits = [];
      try { hits = rule.scan(clause, ctx) || []; } catch (e) { hits = []; }
      for (const h of hits) {
        // 同一条规则在同一款里只报一次，避免刷屏；额外命中记为「另有 N 处」
        // 少数规则（如金额大写）全文只报一次
        const key = GLOBAL_ONCE_RULES.has(rule.id) ? rule.id : `${rule.id}|${clause.index}`;
        if (seen.has(key)) {
          const exist = seen.get(key);
          exist.extra = (exist.extra || 1) + 1;
          continue;
        }
        const item = {
          ruleId: rule.id,
          level: rule.level,
          name: rule.name,
          category: rule.category,
          basis: rule.basis || [],
          clauseIndex: clause.index,
          clauseLabel: clause.title,
          excerpt: h.excerpt || '',
          why: h.why || '',
          advice: h.advice || '',
          span: h.span || null,
          extra: 0,
        };
        seen.set(key, item);
        findings.push(item);
      }
    }
  }

  // 必备条款核对
  const missing = [];
  for (const req of REQUIRED_CLAUSES) {
    if (req.onlyFor && !req.onlyFor.includes(type)) continue;
    const ok = req.test(text);
    if (!ok) missing.push(req);
  }

  // 语义层：规则看「出现了什么词」，这一层看「谁对谁、指向哪、数对不对」。
  // 与规则命中同位置的重叠项不再重复报，避免同一句话被说两遍。
  const semantics = analyzeSemantics(text, clauses, type, stance);
  const ruleFindings = findings.slice();
  const semAccepted = [];
  for (const f of semantics.findings) {
    if (overlapsFinding(f, ruleFindings) || overlapsFinding(f, semAccepted)) continue;
    semAccepted.push(f);
    findings.push(f);
  }
  semantics.accepted = semAccepted;

  // 本所规则：默认规则跑完后追加（关键词 → 提示），不影响默认规则本身
  const customRules = loadCustomRules();
  if (customRules.length) findings.push(...customRuleFindings(text, clauses, customRules));

  // 逐条称重，用于「哪几条对我方最不利」
  semantics.perClause = clauses.map(c => {
    const b = analyzeBalance(c.body);
    return { clause: c, advA: b.advA, total: b.total, stat: b.stat };
  });

  // 排序：级别 → 条款顺序
  const order = { high: 0, mid: 1, low: 2 };
  findings.sort((a, b) =>
    (order[a.level] - order[b.level]) || (a.clauseIndex - b.clauseIndex));

  // 谈判分档：这一条是「必须改」还是「可以拿来交换」，顺带把让步策略挂上去
  if (typeof triageOf === 'function') {
    findings.forEach((f) => {
      const t = triageOf(f);
      f.bucket = t.bucket;
      f.nego = t.nego;
    });
  }

  const counts = {
    high: findings.filter(f => f.level === 'high').length,
    mid: findings.filter(f => f.level === 'mid').length,
    low: findings.filter(f => f.level === 'low').length,
    missing: missing.length,
  };

  // 用指数衰减而非线性扣分：合同再糟也不会被压成个位数，
  // 干净的合同也不会因为一项提示就掉到及格线附近。
  const penalty = counts.high * 6 + counts.mid * 3 + counts.low * 1 + counts.missing * 2;
  const score = Math.max(5, Math.round(100 * Math.exp(-penalty / 95)));

  let level = 'low';
  if (score < 60) level = 'high';
  else if (score < 80) level = 'mid';

  return { text, clauses, findings, missing, counts, score, level, type, stance, semantics };
}

/** 两个命中是否压在原文同一处（同一句只报一次） */
function overlapsFinding(f, list) {
  if (!f.span) return false;
  const lenF = Math.max(1, f.span[1] - f.span[0]);
  for (const o of list) {
    if (!o.span || o.clauseIndex !== f.clauseIndex) continue;
    const s = Math.max(f.span[0], o.span[0]);
    const e = Math.min(f.span[1], o.span[1]);
    if (e <= s) continue;
    // 用交并比，而不是「交集占短文本的比例」——
    // 否则一条覆盖整款的规则（如"赔偿范围过宽"）会把落在它里面的所有精确命中都吞掉
    const lenO = Math.max(1, o.span[1] - o.span[0]);
    const iou = (e - s) / (lenF + lenO - (e - s));
    if (iou > 0.45) return true;
  }
  return false;
}

/* ───────── 上下文摘录（带高亮） ───────── */

/** 以命中位置为中心截取固定长度的上下文（太长会把整段铺出来） */
function getContext(text, span, maxLen = 136, bounds = null) {
  if (!span) return null;
  const [s, e] = span;
  const spanLen = Math.max(1, e - s);
  const width = Math.max(maxLen, Math.min(spanLen + 40, 180));
  const center = (s + e) / 2;

  let from = Math.round(center - width / 2);
  let to = from + width;
  if (from < 0) { to -= from; from = 0; }
  if (to > text.length) { from = Math.max(0, from - (to - text.length)); to = text.length; }
  // 摘录不越过本条边界，避免把上一条的尾部带进来
  if (bounds) {
    if (from < bounds.start) { to += bounds.start - from; from = bounds.start; }
    if (to > bounds.end) { from = Math.max(bounds.start, from - (to - bounds.end)); to = bounds.end; }
    if (from < bounds.start) from = bounds.start;
  }

  const ctxText = text.slice(from, to);
  const prefix = from > 0 ? '…' : '';
  const suffix = to < text.length ? '…' : '';

  // 只高亮落在窗口内的部分
  const hs = Math.max(s, from) - from + prefix.length;
  const he = Math.min(e, to) - from + prefix.length;
  const spans = he > hs ? [[hs, he]] : [];

  return {
    html: prefix + markMatches(ctxText, spans) + suffix,
  };
}

/* ───────── 渲染 ───────── */

let CURRENT = null;
let CURRENT_TAB = 'risks';

function renderReview(result) {
  CURRENT = result;
  CURRENT_TAB = 'risks';

  const host = $('#reviewResult');
  host.classList.remove('hidden');
  const tip = $('#reviewTip');
  if (tip) tip.classList.add('hidden');

  const { counts, score, level, findings } = result;

  const levelText = level === 'high' ? '高风险' : level === 'mid' ? '中风险' : '风险较低';
  const levelColor = level === 'high' ? 'var(--high)' : level === 'mid' ? 'var(--mid)' : 'var(--pass)';
  const levelBg = level === 'high' ? 'var(--high-bg)' : level === 'mid' ? 'var(--mid-bg)' : 'var(--pass-bg)';

  const summary = findings.length
    ? `识别出 ${findings.length} 处风险，其中高危 ${counts.high} 处、中危 ${counts.mid} 处，另有 ${counts.missing} 项建议补充的条款。`
    : '未命中现有规则库中的风险模式，请结合交易背景人工复核。';

  host.innerHTML = `
    <div class="verdict">
      <div class="verdict-score">
        <div class="score-num" style="color:${levelColor}">${score}<small>/100</small></div>
        <div class="score-label">合规评分</div>
        <div class="score-level" style="background:${levelBg};color:${levelColor}">${levelText}</div>
      </div>
      <div class="verdict-meta">
        <div>
          <div class="verdict-title">${summary}</div>
          <div class="verdict-desc" style="margin-top:4px">共 ${result.clauses.length} 个条款 · ${result.type === 'labor' ? '劳动/劳务合同' : '商务合同'}审查口径 · ${result.stance === 'neutral' ? '中立审查' : result.stance === 'partyA' ? '甲方立场' : '乙方立场'}</div>
        </div>
        <div class="stat-row">
          <div class="stat s-high"><b>${counts.high}</b>高危</div>
          <div class="stat s-mid"><b>${counts.mid}</b>中危</div>
          <div class="stat s-low"><b>${counts.low}</b>提示</div>
          <div class="stat s-miss"><b>${counts.missing}</b>条款缺失</div>
          <div class="stat s-pass"><b>${result.clauses.length}</b>条款总数</div>
          <button class="link-btn" id="btnExportReview" style="margin-left:4px">导出 Word 报告</button>
        </div>
      </div>
    </div>

    <div class="tabs" id="reviewTabs">
      <button class="tab is-active" data-tab="risks">风险明细 <span class="n">${findings.length}</span></button>
      <button class="tab" data-tab="semantic">语义天平 <span class="n">${result.semantics ? result.semantics.accepted.length : 0}</span></button>
      <button class="tab" data-tab="missing">缺失条款 <span class="n">${counts.missing}</span></button>
      <button class="tab" data-tab="annotate">全文标注</button>
      <button class="tab" data-tab="revise">修改清单 <span class="n">${findings.length}</span></button>
      <button class="tab" data-tab="clause">条款留痕 <span class="n">${result.clauses.length}</span></button>
      <button class="tab tab-ai" data-tab="ai">AI 深审 <span class="n" id="aiCount">${(result.aiFindings || []).length || 'beta'}</span></button>
    </div>
    <div class="tab-body"><div class="tab-panel" id="reviewTabBody"></div></div>
  `;

  renderTab('risks');
  bindReviewTabs(result);

  const exportBtn = $('#btnExportReview');
  if (exportBtn) exportBtn.addEventListener('click', exportReviewReport);

  setInputCollapsed(true);
  host.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

function bindReviewTabs(result) {
  $$('#reviewTabs .tab').forEach(tab => {
    tab.addEventListener('click', () => {
      $$('#reviewTabs .tab').forEach(t => t.classList.toggle('is-active', t === tab));
      renderTab(tab.dataset.tab);
    });
  });
}

function renderTab(name) {
  const body = $('#reviewTabBody');
  const r = CURRENT;
  if (!r) return;
  CURRENT_TAB = name;

  if (name === 'risks') body.innerHTML = renderRiskList(r);
  else if (name === 'missing') body.innerHTML = renderMissing(r);
  else if (name === 'annotate') body.innerHTML = renderAnnotate(r);
  else if (name === 'revise') body.innerHTML = renderRevise(r);
  else if (name === 'semantic') body.innerHTML = renderSemantic(r);
  else if (name === 'clause') { body.innerHTML = renderClauseTab(r); }
  else if (name === 'ai') { body.innerHTML = renderAITab(r); bindAIBtns(r); }

  bindLawChips(body);
  bindCopyButtons(body);

  // 分段渲染：大合同命中过多时先渲染前 N 条，点「展开」再渲染全量，避免 DOM 卡顿
  bindFindingPager(name, r.findings ? r.findings.length : 0);

  // 风险点「忽略/批注」
  if (name === 'risks') bindAnnotations(body);

  // 反馈闭环：给「风险明细」「语义」里的结论卡片加「判得对/错」按钮
  if ((name === 'risks' || name === 'semantic') && typeof bindFeedbackButtons === 'function') {
    bindFeedbackButtons(body, r);
  }

  // 增强层：缺失条款补写按钮、修改清单的对照稿导出
  if (typeof ReviewPlus !== 'undefined') ReviewPlus.decorate(name, body, r);
}

// —— 风险点「忽略/批注」：本地标注，仅存本机浏览器 ——
const ANN_KEY = 'lvheng.review.annotations.v1';
function getAnnotations() {
  try { return JSON.parse(localStorage.getItem(ANN_KEY) || '{}'); } catch (e) { return {}; }
}
function saveAnnotations(map) {
  try { localStorage.setItem(ANN_KEY, JSON.stringify(map)); } catch (e) {}
}

// —— 分段渲染：超大合同命中过多时先渲染前 N 条，避免 DOM 卡顿 ——
const FINDING_PAGE_LIMIT = 200;
const expandedLists = {};

function pagedFindings(r, name) {
  if (expandedLists[name]) return r.findings;
  return r.findings.slice(0, FINDING_PAGE_LIMIT);
}

function findingMoreBtn(name, total) {
  if (expandedLists[name] || total <= FINDING_PAGE_LIMIT) return '';
  const rest = total - FINDING_PAGE_LIMIT;
  return `<div class="more-wrap"><button class="link-btn" id="btnMore-${name}">显示剩余 ${rest} 条（当前仅渲染前 ${FINDING_PAGE_LIMIT} 条，避免超大合同卡顿）</button></div>`;
}

function bindFindingPager(name, total) {
  if (!total || total <= FINDING_PAGE_LIMIT) return;
  const btn = $(`#btnMore-${name}`);
  if (btn) btn.addEventListener('click', () => { expandedLists[name] = true; renderTab(name); });
}

function bindAnnotations(body) {
  body.querySelectorAll('.rc-actions [data-ann]').forEach(btn => {
    btn.addEventListener('click', () => {
      const card = btn.closest('.risk-card');
      if (!card) return;
      const fkey = card.getAttribute('data-fkey');
      const map = getAnnotations();
      const ann = map[fkey] || {};
      if (btn.getAttribute('data-ann') === 'ignore') {
        ann.ignored = !ann.ignored;
        if (ann.ignored || ann.note) { map[fkey] = ann; } else { delete map[fkey]; }
        saveAnnotations(map);
        renderTab('risks');
        toast(ann.ignored ? '已忽略该风险点，可在风险明细中取消忽略' : '已取消忽略');
      } else {
        const note = window.prompt('给这条风险加批注（留空清除批注）：', ann.note || '');
        if (note === null) return;
        if (note.trim() === '') { delete ann.note; } else { ann.note = note.trim(); }
        if (ann.ignored || ann.note) { map[fkey] = ann; } else { delete map[fkey]; }
        saveAnnotations(map);
        renderTab('risks');
      }
    });
  });
}

function renderRiskList(r) {
  // 反馈统计条（有反馈数据时显示，提示反馈闭环在生效）
  let fbBar = '';
  if (typeof Feedback !== 'undefined') {
    const s = Feedback.stats();
    if (s.total > 0) {
      const tc = (typeof Telemetry !== 'undefined') ? Telemetry.cfg() : { enabled: true, endpoint: '' };
      fbBar = `
        <div class="fb-summary">
          <span>已积累 <b>${s.total}</b> 条反馈（判对 ${s.rightCount} · 纠错 ${s.wrongCount}），
            纠错会自动纳入准确度回归，帮助引擎越用越准</span>
          <label class="fb-toggle" title="关闭后不再匿名上报纠错数据">
            <input type="checkbox" id="fbOptin" ${tc.enabled ? 'checked' : ''}>
            参与改进（匿名·已脱敏）
          </label>
          <button class="link-btn" id="btnFbExport">导出反馈</button>
        </div>`;
      setTimeout(() => {
        const btn = $('#btnFbExport');
        if (btn) btn.addEventListener('click', () => {
          downloadFile('审查反馈_' + dateStamp() + '.json', JSON.stringify(Feedback.list(), null, 2), 'application/json;charset=utf-8');
          toast('已导出，可用 tools/analyze_feedback.py 分析热点');
        });
        const opt = $('#fbOptin');
        if (opt && typeof Telemetry !== 'undefined') {
          opt.addEventListener('change', () => {
            Telemetry.setCfg({ enabled: opt.checked, endpoint: Telemetry.cfg().endpoint });
            toast(opt.checked ? '已开启参与改进（匿名脱敏上报）' : '已关闭参与改进，不再上报');
          });
        }
      }, 0);
    }
  }
  if (!r.findings.length) {
    return fbBar + `<p class="empty-tip">规则库未命中风险点。这不等于合同没有问题——建议仍逐条通读，特别注意商业条款的合理性。</p>`;
  }
  const items = pagedFindings(r, 'risks');
  return fbBar + items.map(f => findingCard(r, f)).join('') + findingMoreBtn('risks', r.findings.length);
}

function findingCard(r, f) {
  const cl = r.clauses[f.clauseIndex];
  const ctxHtml = getContext(r.text, f.span, 136, cl ? { start: cl.start, end: cl.end } : null)
    || { html: escapeHtml(f.excerpt) };
  const basis = f.basis && f.basis.length
    ? `<div class="rc-basis"><span class="basis-label">法律依据</span>${f.basis.map(b => lawChipHtml(b.law, b.no)).join('')}</div>`
    : '';
  const tag = f.fromAI ? '<span class="rc-tag">AI</span>'
    : f.fromCustom ? '<span class="rc-tag">本所</span>'
    : (f.ruleId && /^(vague|abs|dangling|num|party|dup|role|penalty)/.test(f.ruleId) ? '<span class="rc-tag sem">语义</span>' : '');
  const fkey = f.ruleId + '|' + (f.span && f.span.length ? f.span[0] : (f.clauseIndex || 0));
  const ann = getAnnotations()[fkey] || {};
  const ignoredCls = ann.ignored ? ' is-ignored' : '';
  const actions = `
        <div class="rc-actions">
          <button class="link-btn" type="button" data-ann="ignore">${ann.ignored ? '取消忽略' : '忽略'}</button>
          <button class="link-btn" type="button" data-ann="note">${ann.note ? '改批注' : '批注'}</button>
          ${ann.note ? `<span class="rc-ann-note">${escapeHtml(ann.note)}</span>` : ''}
        </div>`;
  return `
      <div class="risk-card ${f.level}${ignoredCls}" data-fkey="${escapeHtml(fkey)}">
        <div class="rc-top">
          <span class="rc-badge">${LEVEL_META[f.level].text}</span>
          <div class="rc-title">${escapeHtml(f.name)}${tag}</div>
          <span class="rc-clause">${escapeHtml(f.clauseLabel)}</span>
        </div>
        <blockquote class="rc-quote">${ctxHtml.html}</blockquote>
        <div class="rc-body">
          <div class="rc-block"><h4>问题所在</h4><p>${escapeHtml(f.why)}</p>${f.extra ? `<p style="font-size:11px;color:var(--ink-4);margin-top:6px">全文另有 ${f.extra} 处同类问题，已在「全文标注」中标出。</p>` : ''}</div>
          <div class="rc-block advice"><h4>${f.fromCustom ? '本所提示' : '建议改为'}</h4><p>${escapeHtml(f.advice)}</p></div>
        </div>
        ${basis}
        ${actions}
      </div>`;
}

function renderMissing(r) {
  const all = REQUIRED_CLAUSES.filter(q => !q.onlyFor || q.onlyFor.includes(r.type));
  const items = all.map(q => {
    const isMiss = r.missing.some(m => m.key === q.key);
    return `
      <div class="miss-item ${isMiss ? 'miss' : 'ok'}">
        <span class="miss-ico">${isMiss ? '!' : '✓'}</span>
        <div>
          <div class="miss-name">${escapeHtml(q.name)}</div>
          <div class="miss-desc">${escapeHtml(q.desc)}</div>
        </div>
      </div>`;
  }).join('');

  const tip = r.counts.missing
    ? `<p class="empty-tip" style="margin-bottom:12px">《民法典》第 470 条列明合同一般应包含的条款，下列 ${r.counts.missing} 项未在文本中出现，建议补充。</p>`
    : `<p class="empty-tip" style="margin-bottom:12px">必备条款基本齐全。</p>`;

  return tip + `<div class="miss-grid">${items}</div>`;
}

function renderAnnotate(r) {
  // 合并所有命中的 span，按级别取最高
  const spans = r.findings
    .filter(f => f.span)
    .map(f => ({ s: f.span[0], e: f.span[1], level: f.level, name: f.name }))
    .sort((a, b) => a.s - b.s || b.e - a.e);

  const merged = [];
  for (const sp of spans) {
    const last = merged[merged.length - 1];
    if (last && sp.s < last.e) {
      last.e = Math.max(last.e, sp.e);
      if (sp.level === 'high') last.level = 'high';
      else if (sp.level === 'mid' && last.level !== 'high') last.level = 'mid';
      if (!last.names.includes(sp.name)) last.names.push(sp.name);
    } else {
      merged.push({ s: sp.s, e: sp.e, level: sp.level, names: [sp.name] });
    }
  }

  let out = '', cursor = 0;
  for (const m of merged) {
    if (m.s < cursor) continue;
    out += escapeHtml(r.text.slice(cursor, m.s));
    out += `<span class="mk ${m.level}" title="${escapeHtml(m.names.join(' / '))}">${escapeHtml(r.text.slice(m.s, m.e))}</span>`;
    cursor = m.e;
  }
  out += escapeHtml(r.text.slice(cursor));

  return `
    <div class="annotate-legend">
      <span><i class="legend-swatch" style="background:rgba(173,47,38,.35)"></i>高危</span>
      <span><i class="legend-swatch" style="background:rgba(168,106,18,.35)"></i>中危</span>
      <span><i class="legend-swatch" style="background:rgba(76,107,122,.3)"></i>提示</span>
      <span style="margin-left:auto;color:var(--ink-4)">悬停查看命中规则</span>
    </div>
    <div class="annotate-doc">${out}</div>`;
}

function renderRevise(r) {
  if (!r.findings.length) return `<p class="empty-tip">暂无修改建议。</p>`;
  const items = pagedFindings(r, 'revise');
  return items.map((f, i) => `
    <div class="revise-item">
      <div class="revise-no">${i + 1}</div>
      <div class="revise-body">
        <div class="revise-title">${escapeHtml(f.clauseLabel)} · ${escapeHtml(f.name)}</div>
        <div class="revise-text">${escapeHtml(f.advice)}
          <button class="copy-mini" data-copy="${escapeHtml(f.advice)}">复制</button>
        </div>
      </div>
    </div>`).join('') + findingMoreBtn('revise', r.findings.length);
}

function renderClauseTab(r) {
  if (typeof ClauseMark === 'undefined') {
    return `<p class="empty-tip">条款留痕模块未加载，请确认 assets/js/clause.js 已引入。</p>`;
  }
  const html = ClauseMark.render(r);
  // 渲染后绑定按钮（延迟到本轮事件循环，确保 DOM 已插入）
  setTimeout(() => {
    const body = $('#reviewTabBody');
    if (body) {
      ClauseMark.bind(r, body);
      bindCopyButtons(body);
    }
  }, 0);
  return html;
}

function bindCopyButtons(root) {
  $$('[data-copy]', root).forEach(btn => {
    if (btn.dataset.bound) return;
    btn.dataset.bound = '1';
    btn.addEventListener('click', () => copyText(btn.dataset.copy));
  });
}

/* ───────── 语义天平 ───────── */

function renderSemantic(r) {
  const sem = r.semantics;
  if (!sem || !sem.balance) return `<p class="empty-tip">未运行语义分析。</p>`;

  const { A, B } = sem.balance.stat;
  const advA = sem.balance.advA;
  const leanA = advA > 0;
  const magnitude = Math.min(1, Math.abs(advA) / Math.max(4, sem.balance.total * 0.4));
  const fillPct = 10 + magnitude * 40;

  const stance = r.stance;
  const against = stance === 'partyA' ? -advA : stance === 'partyB' ? advA : -Math.abs(advA);

  let verdict, tone;
  const tolerance = Math.max(2, Math.round(sem.balance.total * 0.15));
  if (Math.abs(advA) <= tolerance) {
    tone = 'ok';
    verdict = `双方的权利与义务表述大体对等（甲方 ${A.right} 权／${A.duty} 义，乙方 ${B.right} 权／${B.duty} 义）。条数相等不等于责任相当，具体落到哪几条更重，看下面列出的单项问题。`;
  } else if (stance === 'neutral') {
    tone = 'warn';
    verdict = `全文${leanA ? '偏向甲方' : '偏向乙方'}：${leanA ? '甲方' : '乙方'}的权利性表述 ${leanA ? A.right : B.right} 处、义务性表述 ${leanA ? A.duty : B.duty} 处，另一方相反。`;
  } else {
    const bad = against > 0;
    tone = bad ? 'bad' : 'ok';
    const my = stance === 'partyA' ? '甲方' : '乙方';
    const other = stance === 'partyA' ? '乙方' : '甲方';
    verdict = bad
      ? `站在${my}立场，这份文本对你不利：${my}承担义务 ${stance === 'partyA' ? A.duty : B.duty} 处、享有权利仅 ${stance === 'partyA' ? A.right : B.right} 处，而${other}正好相反。谈判时应优先改写下面列出的几条。`
      : `站在${my}立场，文本整体对${my}相对有利，但仍需注意个别条款的单方限制。`;
  }

  const reliable = sem.balance.reliable !== false;
  if (!reliable) {
    tone = 'warn';
    verdict = `统计结果可能失真：本次统计为「甲方 ${A.right} 权／${A.duty} 义、乙方 ${B.right} 权／${B.duty} 义」，一方几乎没有权利性表述，通常意味着句级归类漏计，而不是合同真的这样写。请以下面的条款级问题为准，不要只凭天平下结论。`;
  }

  const rows = (sem.perClause || []).filter(x => Math.abs(x.advA) >= 2);
  const ranked = stance === 'partyB'
    ? [...rows].sort((a, b) => b.advA - a.advA)
    : [...rows].sort((a, b) => a.advA - b.advA);
  const top = (stance === 'neutral' ? [...rows].sort((a, b) => Math.abs(b.advA) - Math.abs(a.advA)) : ranked).slice(0, 3);

  const rankHtml = top.length ? `
    <div class="sem-rank">
      <div class="sem-rank-title">${stance === 'neutral' ? '倾斜最明显的条款' : '对我方最不利的条款'}</div>
      ${top.map((x, i) => `
        <div class="sem-rank-row">
          <span class="sem-rank-no">${i + 1}</span>
          <span class="sem-rank-name">${escapeHtml(x.clause.title)}</span>
          <span class="sem-rank-stat">甲 ${x.stat.A.right} 权/${x.stat.A.duty} 义 · 乙 ${x.stat.B.right} 权/${x.stat.B.duty} 义</span>
        </div>`).join('')}
    </div>` : '';

  const cards = sem.accepted && sem.accepted.length
    ? sem.accepted.map(f => findingCard(r, f)).join('')
    : `<p class="empty-tip">语义层未发现结构性问题（表述确定性、数字一致性、交叉引用、条款重复均正常）。</p>`;

  return `
    <div class="sem-card">
      <div class="sem-head">
        <h4>权利义务天平</h4>
        <span>句级主语归属统计 · 含"一切损失／按日／双倍"等加重情形加权 · 仅供参考</span>
      </div>
      <div class="sem-cols">
        <div class="sem-side">
          <div class="sem-name">甲方</div>
          <div class="sem-metrics"><span>权利 <b>${A.right}</b></span><span>义务 <b>${A.duty}</b></span></div>
        </div>
        <div class="sem-scale">
          <div class="sem-scale-bar">
            <div class="sem-fill ${leanA ? 'left' : 'right'}" style="width:${fillPct}%"></div>
            <div class="sem-mid"></div>
          </div>
          <div class="sem-scale-label">${leanA ? '← 偏甲方' : '偏乙方 →'}</div>
        </div>
        <div class="sem-side right">
          <div class="sem-name">乙方</div>
          <div class="sem-metrics"><span>权利 <b>${B.right}</b></span><span>义务 <b>${B.duty}</b></span></div>
        </div>
      </div>
      <div class="sem-verdict ${tone}">${escapeHtml(verdict)}</div>
      ${rankHtml}
    </div>
    <div class="sem-list">${cards}</div>`;
}

/* ───────── AI 深审 ───────── */

function updateAITabCount(r) {
  const el = $('#aiCount');
  if (!el) return;
  const n = (r.aiFindings || []).length;
  el.textContent = n ? String(n) : 'beta';
}

function renderAITab(r) {
  const cfg = loadAISettings();
  const configured = !!(cfg && cfg.key && cfg.base && cfg.model);
  const list = r.aiFindings || [];
  const st = AI_STATE;
  const maskOn = (typeof aiMaskEnabled === 'function') ? aiMaskEnabled() : true;
  const maskRow = `
    <label class="ai-mask-row" for="aiMaskToggle">
      <input type="checkbox" id="aiMaskToggle" ${maskOn ? 'checked' : ''}>
      <span>送审前脱敏：身份证号 / 手机号 / 银行卡号 / 邮箱</span>
      <span class="ai-hint">只改写发出去和复制的文本，本机原文不动</span>
    </label>`;

  const disclaimer = `
    <div class="ai-disclaimer">本分析由系统规则与模型自动生成，仅供法律实务参考，不构成正式法律意见；请结合具体案情与最新现行法规核验，正式意见请由执业律师出具。</div>`;

  let hero;
  if (st.status === 'running') {
    hero = `
      <div class="ai-hero running">
        <div class="ai-pulse"></div>
        <div class="ai-hero-body">
          <b>正在逐条读合同…</b>
          <p>${escapeHtml(cfg.model || '模型')} 正在分析，通常 20–60 秒。可以点右侧按钮中断。</p>
        </div>
        <button class="link-btn" id="aiStop">停止</button>
      </div>
      <pre class="ai-stream" id="aiStream">${escapeHtml(st.text.slice(-1600))}</pre>`;
  } else if (st.status === 'error') {
    hero = `
      <div class="ai-hero err">
        <div class="ai-hero-body"><b>没跑通</b><p>${escapeHtml(st.error)}</p></div>
        ${configured ? '<button class="link-btn" id="aiStart">重试</button>' : '<button class="link-btn" id="btnAIConfig2">重新配置</button>'}
        ${/跨域|CORS|发不出去/.test(st.error) ? '<button class="link-btn" id="aiUseProxy">改用本地代理</button>' : ''}
      </div>`;
  } else if (r.aiFromHistory && list.length) {
    const meta = r.aiMeta || {};
    const when = String(meta.at || '').slice(0, 16).replace('T', ' ');
    hero = `
      <div class="ai-hero ok">
        <div class="ai-hero-body">
          <b>这是历史记录中的 AI 结论</b>
          <p>模型 ${escapeHtml(meta.model || '未记录')}${when ? ' · ' + escapeHtml(when) : ''}。${configured ? '点「重新深审」会用当前配置重新分析并覆盖。' : '配置模型后可重新深审并覆盖。'}</p>
        </div>
      </div>`;
  } else if (!configured) {
    hero = `
      <div class="ai-hero">
        <div class="ai-hero-body">
          <b>这一步需要一个大模型</b>
          <p>规则与语义两层已经跑完，共 ${r.findings.length} 条结论。剩下「这条约定在商业上对我方不利」这类判断需要模型来读。
          你可以填自己的接口（Key 只存本机、直连服务商），也可以不配置，直接把下方提示词复制到任意对话框，再把回答粘回来。</p>
        </div>
        <button class="btn-secondary" id="btnAIConfig2">配置模型</button>
      </div>
      <div class="ai-split">
        <div>
          <h5>模型能补上的</h5>
          <ul>
            <li>付款与交付顺序把我方置于被动、风险转移时点不利</li>
            <li>条款之间互相矛盾、定义与正文对不上</li>
            <li>缺失的救济手段：解除权、留置、质保金、违约金上限</li>
          </ul>
        </div>
        <div>
          <h5>仍然不能替代的</h5>
          <ul>
            <li>交易背景与商业意图（模型看不到你和对方谈过什么）</li>
            <li>证据状况与履行事实</li>
            <li>正式法律意见——请执业律师复核</li>
          </ul>
        </div>
      </div>`;
  } else {
    hero = `
      <div class="ai-hero ok">
        <div class="ai-hero-body">
          <b>已连接 ${escapeHtml(cfg.model)}</b>
          <p>会把合同全文（默认先隐去身份证号、手机号、银行卡号、邮箱）+ 已命中的规则一并送给模型，要求它只补充规则抓不到的实质性问题，并给出可直接替换的条款文本。</p>
        </div>
      </div>`;
  }

  const toolbar = (st.status === 'running') ? '' : `
    <div class="ai-actions">
      ${configured ? `<button class="btn-primary" id="aiStart">${list.length ? '重新深审' : '开始 AI 深审'}</button>` : ''}
      <button class="btn-secondary" id="aiCopyPrompt">复制审查提示词</button>
      ${list.length ? `<button class="link-btn" id="aiClear">清空 AI 结论</button>` : ''}
      ${configured ? `<span class="ai-hint">${escapeHtml(cfg.base)}</span>` : ''}
    </div>`;

  // 印证统计：AI 结论中，有多少与规则引擎结论「重叠」（都指向同一处原文）
  let crosscheckHtml = '';
  if (list.length) {
    const ruleSpans = r.findings.filter(f => !f.fromAI && f.span).map(f => f.span);
    const overlaps = (span) => {
      if (!span) return false;
      return ruleSpans.some(rs => {
        const s = Math.max(span[0], rs[0]), e = Math.min(span[1], rs[1]);
        return e > s && (e - s) / Math.max(1, span[1] - span[0]) > 0.4;
      });
    };
    const matched = list.filter(f => overlaps(f.span)).length;
    const onlyAI = list.length - matched;
    crosscheckHtml = `
      <div class="ai-crosscheck">
        <div class="ai-cc-item ok"><b>${matched}</b> 条与规则引擎结论互相印证（可信度较高）</div>
        <div class="ai-cc-item warn"><b>${onlyAI}</b> 条仅 AI 提出（规则未命中，建议人工复核，避免模型幻觉）</div>
      </div>`;
  }

  const results = list.length
    ? crosscheckHtml + `<div class="ai-results">${list.map(f => findingCard(r, f)).join('')}</div>`
    : '';

  const manual = `
    <details class="ai-manual" ${list.length ? '' : 'open'}>
      <summary>手动模式：把提示词贴到任意对话框，再把回答粘回来</summary>
      <textarea id="aiPaste" spellcheck="false" placeholder="把模型返回的 JSON 数组粘到这里，点下面的按钮解析。模型没严格按格式回也能处理。"></textarea>
      <div class="ai-actions">
        <button class="btn-secondary" id="aiImport">解析并合并</button>
        <span class="ai-hint">解析后会定位到原文位置，和规则结论一起出现在风险明细里</span>
      </div>
    </details>`;

  const rawBlock = (r.aiRaw && st.status !== 'running')
    ? `<details class="ai-manual"><summary>查看模型完整返回（${r.aiRaw.length} 字）</summary>
         <pre class="ai-stream">${escapeHtml(r.aiRaw)}</pre></details>`
    : '';

  return `<div class="ai-wrap">${hero}${maskRow}${disclaimer}${toolbar}${results}${manual}${rawBlock}</div>`;
}

function bindAIBtns(r) {
  const start = $('#aiStart');
  if (start) start.addEventListener('click', () => startAIReview(r));

  const maskToggle = $('#aiMaskToggle');
  if (maskToggle) maskToggle.addEventListener('change', () => {
    if (typeof setAIMaskEnabled === 'function') setAIMaskEnabled(maskToggle.checked);
    toast(maskToggle.checked ? '已开启送审前脱敏' : '已关闭脱敏：合同原文会直接发送');
  });

  const useProxy = $('#aiUseProxy');
  if (useProxy) useProxy.addEventListener('click', async () => {
    const ok = await probeLocalProxy();
    if (!ok) { toast('本地服务未启动，请先双击「' + LAUNCHER_NAME + '」'); return; }
    const cfg = loadAISettings() || {};
    saveAISettings(Object.assign({}, cfg, { base: localProxyBase() }));
    refreshAIButton();
    startAIReview(r);
  });

  const stop = $('#aiStop');
  if (stop) stop.addEventListener('click', () => { abortAI(); AI_STATE.status = 'idle'; toast('已中断'); renderTab('ai'); });

  const copyBtn = $('#aiCopyPrompt');
  if (copyBtn) copyBtn.addEventListener('click', () => {
    const p = buildReviewPrompt(r);
    copyText(`${p.system}\n\n${p.user}`);
  });

  const cfgBtn = $('#btnAIConfig2');
  if (cfgBtn) cfgBtn.addEventListener('click', openAISettings);

  const clearBtn = $('#aiClear');
  if (clearBtn) clearBtn.addEventListener('click', () => {
    r.aiFindings = [];
    r.aiRaw = '';
    r.aiFromHistory = false;
    updateAITabCount(r);
    renderTab('ai');
    // 清空也要同步到历史库，否则重开记录又会冒出来
    saveReviewHistory(r.text, r.type, r.stance, r, null, { bump: false });
  });

  const imp = $('#aiImport');
  if (imp) imp.addEventListener('click', () => {
    const raw = ($('#aiPaste') || {}).value || '';
    const list = parseAIFindings(raw);
    if (!list.length) { toast('没解析出结论，检查一下粘贴的内容是否是 JSON 或条目列表'); return; }
    r.aiFindings = mergeAIFindings(r, list);
    r.aiFromHistory = false;
    AI_STATE.status = 'done';
    updateAITabCount(r);
    renderTab('ai');
    saveReviewHistory(r.text, r.type, r.stance, r, {
      findings: r.aiFindings,
      raw: String(raw || '').slice(0, 200000),
      model: '手动导入',
      at: new Date().toISOString(),
    }, { bump: false });
    toast(`已合并 ${r.aiFindings.length} 条 AI 结论`);
  });
}

async function startAIReview(r) {
  const cfg = loadAISettings();
  if (!cfg || !cfg.key || !cfg.base || !cfg.model) { openAISettings(); return; }

  AI_STATE = { status: 'running', text: '', error: '' };
  renderTab('ai');

  try {
    const out = await callAI(buildReviewPrompt(r), (txt) => {
      AI_STATE.text = txt;
      const pre = $('#aiStream');
      if (pre) {
        pre.textContent = txt.slice(-1600);
        pre.scrollTop = pre.scrollHeight;
      }
    });
    const list = parseAIFindings(out);
    r.aiRaw = out;
    r.aiFindings = mergeAIFindings(r, list);
    r.aiFromHistory = false;
    AI_STATE.status = 'done';
    AI_STATE.text = '';
    if (list.length) {
      saveReviewHistory(r.text, r.type, r.stance, r, {
        findings: r.aiFindings,
        raw: String(out || '').slice(0, 200000),
        model: cfg.model || '',
        at: new Date().toISOString(),
      }, { bump: false });
    }
    if (!list.length) {
      AI_STATE.status = 'error';
      AI_STATE.error = '模型返回的内容无法解析成结构化结论。原文已保留，可改为手动模式粘贴解析。';
    }
  } catch (e) {
    AI_STATE.status = 'error';
    AI_STATE.error = aiErrorMessage(e);
  }

  updateAITabCount(r);
  renderTab('ai');
}

function aiErrorMessage(e) {
  if (!e) return '未知错误';
  if (e.message === 'NO_CONFIG') return '还没有填写接口地址、模型名和 Key。';
  if (e.message === 'NETWORK') {
    return '请求发不出去，多半是服务商不允许浏览器直连（跨域 CORS）。两种办法：一是双击项目里的「' + LAUNCHER_NAME + '」，再点上面的「改用本地代理」；二是用下面的手动模式，把提示词贴到任意对话框。';
  }
  if (e.status === 401 || e.status === 403) return 'Key 无效或没有该模型的权限（HTTP ' + e.status + '）。';
  if (e.status === 404) return '接口地址或模型名不对（HTTP 404）。检查 base 是否以 /v1 结尾、模型名是否与服务商一致。';
  if (e.status === 429) return '触发限流或余额不足（HTTP 429），稍后再试。';
  return e.message || '调用失败';
}

/* ───────── 历史记录 ───────── */

function saveReviewHistory(text, type, stance, r, ai, opts) {
  if (!window.HistoryStore || window.HISTORY_RESTORING) return;
  const labels = { general: '通用合同', sale: '买卖/采购', lease: '租赁', service: '服务/承揽', labor: '劳动/劳务', loan: '借款' };
  const title = (text.split('\n').find(line => line.trim()) || '未命名合同').trim().slice(0, 40);
  const record = {
    module: 'review',
    title,
    summary: (labels[type] || type) + ' · 评分 ' + r.score + ' · 高危 ' + r.counts.high +
      ' · 中危 ' + r.counts.mid + ' · 缺失 ' + r.counts.missing,
    searchText: text.slice(0, 3000),
    engine: APP_VERSION,
    extra: {
      score: r.score, high: r.counts.high, mid: r.counts.mid,
      low: r.counts.low, missing: r.counts.missing, chars: countChars(text),
    },
    input: { text, type, stance },
  };
  // ai 省略 = 保留库里的旧结论；ai: null = 清空；ai: {...} = 覆盖
  if (ai !== undefined) record.ai = ai;
  if (opts && opts.bump === false) record.bump = false;
  HistoryStore.add(record).then(function () {
    if (window.HistoryUI) HistoryUI.refreshIfOpen();
  }).catch(function () { /* 历史库不可用时不影响审查 */ });
}

/* ───────── 审查报告导出（Word） ───────── */

function exportReviewReport() {
  const r = CURRENT;
  if (!r) return;

  const esc = escapeHtml;
  const lvText = r.level === 'high' ? '高风险' : r.level === 'mid' ? '中风险' : '风险较低';
  const typeName = r.type === 'labor' ? '劳动 / 劳务合同' : '商务合同';
  const stanceName = r.stance === 'neutral' ? '中立审查' : r.stance === 'partyA' ? '甲方立场' : '乙方立场';

  const summary = r.findings.length
    ? `共识别 ${r.findings.length} 处风险，其中高危 ${r.counts.high} 处、中危 ${r.counts.mid} 处、提示 ${r.counts.low} 处；另有 ${r.counts.missing} 项《民法典》第 470 条列举的条款未在文本中出现。`
    : '未命中现有规则库中的风险模式。这不等于合同没有问题，商业条款的合理性与履行可行性仍需人工判断。';

  /* ── 封面信息表 ── */
  let h = wordTable(['项目', '内容'], [
    ['审查日期', today()],
    ['合规评分', `${r.score} / 100（${lvText}）`],
    ['审查口径', `${typeName} · ${stanceName}`],
    ['条款数量', `${r.clauses.length} 个`],
    ['风险统计', `高危 ${r.counts.high} 处 · 中危 ${r.counts.mid} 处 · 提示 ${r.counts.low} 处 · 条款缺失 ${r.counts.missing} 项`],
  ], ['22%', '78%']);

  /* ── 一、结论 ── */
  h += '<h2 class="doc-h2">一、审查结论</h2>';
  h += `<p class="doc-p">${esc(summary)}</p>`;
  h += `<p class="doc-p">合规评分 <b>${r.score}</b> 分，判定为 <b>${lvText}</b>。评分由加权罚分后做指数衰减得出（高危 ×6 + 中危 ×3 + 提示 ×1 + 缺失 ×2），
        用于同类合同横向比较，不是绝对质量结论。风险等级含义：高危指该条款在诉讼中很可能不被支持或产生重大不利后果；
        中危指需要修改但通常可补救；提示为建议优化项。</p>`;

  /* ── 二、风险明细 ── */
  h += '<h2 class="doc-h2">二、风险明细</h2>';
  if (!r.findings.length) {
    h += '<p class="doc-p">规则库未命中风险点。</p>';
  } else {
    r.findings.forEach((f, i) => {
      h += `<h3 class="doc-h3">${i + 1}. 【${LEVEL_META[f.level].text}】${esc(f.clauseLabel)} · ${esc(f.name)}</h3>`;
      if (f.excerpt) h += `<div class="doc-quote">${esc(f.excerpt.replace(/\n/g, ' '))}</div>`;
      h += wordTable(['问题所在', '建议改为'], [[esc(f.why), esc(f.advice)]], ['50%', '50%']);
      if (f.basis && f.basis.length) {
        h += `<p class="doc-note">法律依据：${f.basis.map(b => `《${esc(lawShortName(b.law))}》${esc(artLabel(b.no))}`).join('、')}</p>`;
      }
      if (f.extra) h += `<p class="doc-note">全文另有 ${f.extra} 处同类问题，未逐条列出。</p>`;
    });
  }

  /* ── 三、缺失条款 ── */
  h += '<h2 class="doc-h2">三、必备条款核对</h2>';
  h += `<p class="doc-p">对照《民法典》第 470 条，逐项核对合同是否包含下列条款。</p>`;
  const allReq = REQUIRED_CLAUSES.filter(q => !q.onlyFor || q.onlyFor.includes(r.type));
  h += wordTable(['条款', '应有内容', '状态'], allReq.map(q => {
    const miss = r.missing.some(m => m.key === q.key);
    return [esc(q.name), esc(q.desc), miss ? '<span class="lv-high">缺失</span>' : '<span class="lv-pass">已具备</span>'];
  }), ['20%', '62%', '18%']);

  /* ── 四、权利义务天平 ── */
  if (r.semantics && r.semantics.balance) {
    const s = r.semantics.balance.stat;
    const adv = r.semantics.balance.advA;
    const verdict = Math.abs(adv) <= Math.max(2, Math.round(r.semantics.balance.total * 0.15))
      ? '双方权利义务表述大体对等。'
      : adv > 0 ? '整体偏向甲方。' : '整体偏向乙方。';

    h += '<h2 class="doc-h2">四、权利义务天平</h2>';
    h += wordTable(['主体', '权利性表述', '义务性表述', '净倾斜'], [
      ['甲方', String(s.A.right), String(s.A.duty), String(s.A.right - s.A.duty)],
      ['乙方', String(s.B.right), String(s.B.duty), String(s.B.right - s.B.duty)],
    ], ['25%', '25%', '25%', '25%']);
    h += `<p class="doc-p">句级统计结论：${esc(verdict)}净倾斜值 ${adv > 0 ? '+' : ''}${adv}（正为倾向甲方）。</p>`;

    const rows = (r.semantics.perClause || []).filter(x => Math.abs(x.advA) >= 2);
    const top = [...rows].sort((a, b) => Math.abs(b.advA) - Math.abs(a.advA)).slice(0, 5);
    if (top.length) {
      h += '<h3 class="doc-h3">倾斜最明显的条款</h3>';
      h += wordTable(['条款', '甲方（权/义）', '乙方（权/义）', '净倾斜'], top.map(x => [
        esc(x.clause.title),
        `${x.stat.A.right} / ${x.stat.A.duty}`,
        `${x.stat.B.right} / ${x.stat.B.duty}`,
        String(x.advA),
      ]), ['40%', '20%', '20%', '20%']);
    }
    if (r.semantics.balance.reliable === false) {
      h += `<p class="doc-note">注意：某项统计近乎为零，通常意味着句级归类漏计而非合同真的如此，天平结论仅作参考，请以条款级问题为准。</p>`;
    }
  }

  /* ── 五、AI 深审补充 ── */
  if (r.aiFindings && r.aiFindings.length) {
    h += '<h2 class="doc-h2">五、AI 深度审查补充</h2>';
    h += '<p class="doc-note">以下条目由外部大模型生成，未经规则引擎复核，采纳前请自行判断。</p>';
    r.aiFindings.forEach((f, i) => {
      h += `<h3 class="doc-h3">${i + 1}. 【${LEVEL_META[f.level].text}】${esc(f.clauseLabel)}</h3>`;
      if (f.excerpt) h += `<div class="doc-quote">${esc(f.excerpt.replace(/\n/g, ' '))}</div>`;
      h += wordTable(['问题所在', '建议改为'], [[esc(f.why), esc(f.advice)]], ['50%', '50%']);
    });
  }

  /* ── 六、修改清单速查 ── */
  if (r.findings.length) {
    h += '<h2 class="doc-h2">六、修改清单（可直接交对方）</h2>';
    h += wordTable(['序号', '条款', '建议表述'], r.findings.map((f, i) => [
      String(i + 1), esc(f.clauseLabel), esc(f.advice),
    ]), ['8%', '22%', '70%']);
  }

  downloadWordReport(`合同审查报告_${dateStamp()}.doc`, h, `${typeName} · ${stanceName} · 规则与语义双层初筛`, '合同审查报告');
  toast('审查报告已导出为 Word');
}

/* ───────── 初始化 ───────── */

function setInputCollapsed(collapsed) {
  const ta = $('#contractText');
  const btn = $('#btnToggleInput');
  if (!ta || !btn) return;
  ta.style.height = collapsed ? '96px' : '300px';
  ta.style.minHeight = collapsed ? '96px' : '260px';
  btn.textContent = collapsed ? '展开原文' : '收起原文';
  ta.dataset.collapsed = collapsed ? '1' : '';
}

function initReview() {
  const ta = $('#contractText');
  const count = $('#contractCount');

  const refreshCount = () => {
    const n = countChars(ta.value);
    count.textContent = n ? `${n} 字` : '0 字';
  };
  ta.addEventListener('input', refreshCount);

  // 刷新不丢草稿
  const DRAFT_KEY = 'lvheng.review.text';
  try {
    const saved = sessionStorage.getItem(DRAFT_KEY);
    if (saved && !ta.value) { ta.value = saved; refreshCount(); }
  } catch (e) { /* 隐私模式忽略 */ }
  const persist = debounce(() => {
    try { sessionStorage.setItem(DRAFT_KEY, ta.value); } catch (e) { /* ignore */ }
  }, 400);
  ta.addEventListener('input', persist);

  const doReview = () => {
    const text = ta.value.trim();
    if (!text) { toast('请先粘贴合同全文'); ta.focus(); return; }
    if (countChars(text) < 60) { toast('文本过短，至少需要一段完整条款'); return; }
    if (countChars(text) > MAX_INPUT_CHARS) {
      toast(`文本 ${countChars(text).toLocaleString('en-US')} 字，超过单次上限 ${MAX_INPUT_CHARS.toLocaleString('en-US')} 字，请分段审查`);
      return;
    }
    const type = $('#contractType').value;
    const stance = $('#stance').value;
    const result = runReview(text, type, stance);
    renderReview(result);
    saveReviewHistory(text, type, stance, result);
  };

  $('#btnReview').addEventListener('click', doReview);

  ta.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { e.preventDefault(); doReview(); }
  });

  $('#btnSample').addEventListener('click', () => {
    ta.value = SAMPLE_CONTRACT;
    refreshCount();
    toast('已载入示例合同，可直接点「开始审查」');
  });

  $('#btnClear').addEventListener('click', () => {
    ta.value = '';
    refreshCount();
    try { sessionStorage.removeItem(DRAFT_KEY); } catch (e) { /* ignore */ }
    $('#reviewResult').classList.add('hidden');
    $('#reviewResult').innerHTML = '';
    const tip = $('#reviewTip');
    if (tip) tip.classList.remove('hidden');
  });

  $('#btnToggleInput').addEventListener('click', () => {
    setInputCollapsed(!ta.dataset.collapsed);
  });

  $('#btnPaste').addEventListener('click', async () => {
    try {
      const t = await navigator.clipboard.readText();
      if (!t.trim()) { toast('剪贴板是空的'); return; }
      ta.value = t;
      refreshCount();
      toast(`已粘贴 ${countChars(t)} 字`);
    } catch (e) {
      toast('浏览器未授权读取剪贴板，请手动 Ctrl+V');
    }
  });

  refreshCount();
  bindLawChips();
  initCustomRules();
}

/* ───────── 本所规则：设置弹窗 ───────── */

function updateCustomRulesBadge() {
  const badge = $('#customRulesCount');
  if (!badge) return;
  const n = loadCustomRules().filter(r => r.enabled).length;
  badge.textContent = n ? String(n) : '';
  badge.classList.toggle('hidden', !n);
  const total = loadCustomRules().length;
  badge.title = total
    ? '本所规则 ' + total + ' 条（启用 ' + n + '）· ' + ruleSyncHint()
    : '还没有本所规则 · ' + ruleSyncHint();
}

function renderCustomRuleList(root, rules) {
  const box = root.querySelector('#crList');
  if (!box) return;
  if (!rules.length) {
    box.innerHTML = '<p class="empty-tip">还没有本所规则。加一条试试：关键词填「排他」，级别选高危。</p>';
    return;
  }
  box.innerHTML = rules.map(r => `
    <div class="cr-item" data-id="${escapeHtml(r.id)}" style="display:flex;gap:8px;align-items:flex-start;padding:8px 0;border-bottom:1px solid var(--line, #e5e5e5)">
      <input type="checkbox" data-act="toggle" ${r.enabled ? 'checked' : ''} title="启用 / 停用" style="margin-top:3px">
      <div style="flex:1;min-width:0">
        <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap">
          <span class="rc-badge ${r.level}" style="position:static">${LEVEL_META[r.level].text}</span>
          <b>${escapeHtml(r.name || r.keyword)}</b>
          <span style="color:var(--ink-4);font-size:12px">关键词：${escapeHtml(r.keyword)}</span>
        </div>
        <div style="color:var(--ink-3);font-size:12px;margin-top:2px">${escapeHtml(r.advice || '按本所口径复核该处')}</div>
      </div>
      <button class="link-btn" data-act="del" type="button">删除</button>
    </div>`).join('');

  box.querySelectorAll('.cr-item').forEach(el => {
    const id = el.dataset.id;
    const cb = el.querySelector('[data-act="toggle"]');
    if (cb) cb.addEventListener('change', () => {
      const list = loadCustomRules().map(x => x.id === id ? Object.assign({}, x, { enabled: cb.checked }) : x);
      saveCustomRules(list);
      updateCustomRulesBadge();
    });
    const del = el.querySelector('[data-act="del"]');
    if (del) del.addEventListener('click', () => {
      const list = loadCustomRules().filter(x => x.id !== id);
      saveCustomRules(list);
      updateCustomRulesBadge();
      renderCustomRuleList(root, list);
      toast('已删除这条本所规则');
    });
  });
}

function openCustomRulesDialog() {
  const rules = loadCustomRules();
  showModal({
    title: '本所审查规则',
    body: `
      <p class="hint" style="margin-bottom:6px">合同里出现关键词时，会在风险明细里追加一条带「本所」标记的提示。规则存服务器、跟账号走，不改默认规则。</p>
      <p class="hint" id="crSyncHint" style="margin-bottom:10px;color:var(--ink-3)">${escapeHtml(ruleSyncHint())}</p>
      <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;margin-bottom:8px">
        <button class="link-btn" id="crExport" type="button">导出规则</button>
        <button class="link-btn" id="crImport" type="button">导入规则</button>
        <span class="hint" style="margin-left:auto">只含关键词、级别和提示语，不含合同内容</span>
        <input type="file" id="crFile" accept=".json,application/json" class="hidden">
      </div>
      <div id="crList"></div>
      <div style="margin-top:14px;padding-top:12px;border-top:1px solid var(--line, #e5e5e5)">
        <div style="display:flex;gap:10px;flex-wrap:wrap;align-items:flex-end">
          <label class="field-inline"><span>关键词</span><input id="crKeyword" maxlength="40" placeholder="如：排他 / 竞业 / 审计" style="width:190px"></label>
          <label class="field-inline"><span>级别</span><select id="crLevel"><option value="high">高危</option><option value="mid" selected>中危</option><option value="low">提示</option></select></label>
          <label class="field-inline"><span>名称</span><input id="crName" maxlength="40" placeholder="可选" style="width:150px"></label>
        </div>
        <label class="field-inline" style="display:flex;margin-top:8px"><span>提示语</span><textarea id="crAdvice" rows="2" maxlength="300" placeholder="可选，例如：本所要求排他期不超过 12 个月" style="flex:1;min-height:56px"></textarea></label>
        <div style="margin-top:8px"><button class="btn-primary" id="crAdd" type="button">添加规则</button></div>
      </div>`,
    footer: '<button class="link-btn" id="crClose" type="button">关闭</button>',
  });

  const root = $('#modalBody');
  renderCustomRuleList(root, rules);
  $('#crClose').addEventListener('click', closeModal);

  $('#crExport').addEventListener('click', () => {
    const list = loadCustomRules();
    if (!list.length) { toast('还没有规则可导出'); return; }
    const payload = { version: 1, exportedAt: new Date().toISOString(), rules: list };
    downloadFile(`本所审查规则_${dateStamp()}.json`, JSON.stringify(payload, null, 2), 'application/json;charset=utf-8');
    toast(`已导出 ${list.length} 条规则，可发给同事导入`);
  });

  const fileEl = $('#crFile');
  $('#crImport').addEventListener('click', () => fileEl.click());
  fileEl.addEventListener('change', () => {
    const f = fileEl.files && fileEl.files[0];
    if (!f) return;
    const reader = new FileReader();
    reader.onload = () => {
      let data;
      try {
        data = JSON.parse(String(reader.result || ''));
      } catch (e) {
        toast('文件不是有效的 JSON');
        fileEl.value = '';
        return;
      }
      const incoming = Array.isArray(data) ? data : (data && Array.isArray(data.rules) ? data.rules : null);
      if (!incoming) {
        toast('文件里没有 rules 数组');
        fileEl.value = '';
        return;
      }
      const merged = mergeCustomRules(loadCustomRules(), incoming);
      if (merged.added) {
        saveCustomRules(merged.list);
        updateCustomRulesBadge();
        renderCustomRuleList(root, merged.list);
      }
      toast(`导入完成：新增 ${merged.added} 条，跳过 ${merged.skipped} 条（重复或无效）`);
      fileEl.value = '';
    };
    reader.onerror = () => { toast('读取文件失败'); fileEl.value = ''; };
    reader.readAsText(f, 'utf-8');
  });

  $('#crAdd').addEventListener('click', () => {
    const kw = ($('#crKeyword').value || '').trim();
    if (!kw) { toast('请先填关键词'); $('#crKeyword').focus(); return; }
    const list = loadCustomRules();
    if (list.some(r => r.keyword === kw)) { toast('这个关键词已经加过了'); return; }
    list.push(normalizeCustomRule({
      keyword: kw,
      level: $('#crLevel').value,
      name: ($('#crName').value || '').trim(),
      advice: ($('#crAdvice').value || '').trim(),
    }));
    saveCustomRules(list);
    updateCustomRulesBadge();
    renderCustomRuleList(root, list);
    ['crKeyword', 'crName', 'crAdvice'].forEach(id => {
      const el = document.getElementById(id);
      if (el) el.value = '';
    });
    toast('已添加，下次审查生效');
  });
}

function initCustomRules() {
  const btn = $('#btnCustomRules');
  if (btn) btn.addEventListener('click', openCustomRulesDialog);
  updateCustomRulesBadge();
  // 进入页面时引擎可能比登录态更早就绪，token 还没写进来 → 重试几次
  let tries = 0;
  const syncOnce = () => {
    tries += 1;
    pullRulesFromServer().then((n) => {
      updateCustomRulesBadge();
      const hint = $('#crSyncHint');
      if (hint) hint.textContent = ruleSyncHint();
      const needRetry = (n === null || n === 0) && tries < 4 && !lvRuleToken();
      if (needRetry) setTimeout(syncOnce, tries * 1200);
    });
  };
  syncOnce();
}
