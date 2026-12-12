/* ══════════════════════════════════════════════════════════
   lv-env.js — 「律衡」旧引擎在新前端里的运行环境适配层
   ------------------------------------------------------------
   旧版 review.js 的「AI 深审」标签页直接引用 llm.js 里的全局函数。
   新部署不加载 llm.js（它依赖旧版登录态 Auth 与本地 proxy.py），
   所以这里补齐同名全局：
     · 纯本地能力（脱敏、设置读写、提示词生成、模型输出解析/合并）
       直接沿用旧版实现，行为一致；
     · 需要网络/密钥的部分（直连大模型、探测本地代理、设置弹窗）
       降级为引导文案：提示词仍可复制到任意大模型对话框，
       再把回答粘回来解析合并——这条链路在本部署里完整可用。
   依赖：core.js（toast / showModal / copyText / escapeHtml / resolveLawName / getArticle）。
   ══════════════════════════════════════════════════════════ */

const AI_STORE_KEY = 'lvheng.ai.v1';
const AI_MASK_KEY = 'lvheng.ai.mask.v1';

/** 本次会话的调用状态（idle / running / done / error） */
let AI_STATE = { status: 'idle', text: '', error: '' };

/** 送审前脱敏：默认开启。只改写发出去的文本，本机合同原文不动。 */
function aiMaskEnabled() {
  try {
    const v = localStorage.getItem(AI_MASK_KEY);
    return v === null ? true : v !== '0';
  } catch (e) { return true; }
}

function setAIMaskEnabled(on) {
  try { localStorage.setItem(AI_MASK_KEY, on ? '1' : '0'); } catch (e) { /* 隐私模式忽略 */ }
}

/** 隐去身份证号、手机号、银行卡号、邮箱，避免合同原文里的个人信息直发外部模型 */
function maskSensitiveText(text) {
  let s = String(text == null ? '' : text);
  s = s.replace(/(?<!\d)\d{17}[\dXx](?!\d)/g, '〔身份证〕');
  s = s.replace(/(?<!\d)(?:62\d{14,17}|4\d{15}|5[1-5]\d{14})(?!\d)/g, '〔银行卡号〕');
  s = s.replace(/(?<!\d)1[3-9]\d{9}(?!\d)/g, '〔手机号〕');
  s = s.replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, '〔邮箱〕');
  return s;
}

function loadAISettings() {
  try {
    const raw = localStorage.getItem(AI_STORE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch (e) { return null; }
}

function saveAISettings(cfg) {
  try { localStorage.setItem(AI_STORE_KEY, JSON.stringify(cfg)); } catch (e) { /* 隐私模式下忽略 */ }
}

function aiConfigured() {
  const c = loadAISettings();
  return !!(c && c.base && c.key && c.model);
}

/** 旧版本地服务地址（本部署不提供，仅用于保持函数存在） */
function localProxyBase() {
  return 'http://127.0.0.1:8787/v1';
}

async function probeLocalProxy() {
  return false;
}

/* ───────── 提示词（与旧版一致：可复制到任意大模型对话框） ───────── */

function buildReviewPrompt(result, opts = {}) {
  const stanceText = result.stance === 'partyA' ? '我方是甲方'
    : result.stance === 'partyB' ? '我方是乙方' : '中立第三方视角';

  const known = result.findings
    .filter(f => !f.fromAI)
    .map(f => `- ${f.clauseLabel}｜${f.name}`)
    .join('\n') || '（无）';

  const rawClauseText = result.clauses
    .map(c => `${c.label}${c.title.startsWith(c.label) ? c.title.slice(c.label.length) : ''}\n${c.body}`)
    .join('\n\n')
    .slice(0, opts.maxChars || 14000);
  const clauseText = aiMaskEnabled() ? maskSensitiveText(rawClauseText) : rawClauseText;

  const system = [
    '你是一名执业十五年的中国商事合同律师，擅长从对方起草的合同里找出对我方不利的实质性问题。',
    '你的任务不是罗列常识，而是找出真正会在履行或诉讼中造成损失的条款。',
    '只输出 JSON，不要任何解释性文字、不要 Markdown 代码块以外的内容。',
  ].join('\n');

  const user = `请审查下面这份合同。${stanceText}，合同类型：${result.type}。

审查重点（按重要性排序）：
1. 权利义务是否失衡：一方只享有权利、另一方承担全部义务的具体条款；
2. 商业上是否可行：付款与交付/验收的先后顺序、风险转移时点、质保与尾款安排是否把我方置于被动；
3. 表述歧义：本条与它条冲突、"另行协商"导致规则落空、定义与正文不一致；
4. 法律效力：可能被认定无效或可撤销的约定（格式条款、免责条款、超法定上限）；
5. 缺失保护：对方违约时我方缺少的救济手段（解除权、留置、质量保证金、违约金上限）。

已经由规则引擎命中的问题（不要重复报告，只补充规则抓不到的）：
${known}

输出格式：JSON 数组，最多 8 项，按严重程度排序（只写最要命的几条，不要凑数）：
[
  {
    "level": "high" | "mid" | "low",
    "clause": "第X条 / 条款标题",
    "quote": "逐字摘自合同原文的关键句，不超过 60 字",
    "issue": "为什么这条会让我方在履行或诉讼中吃亏，要具体到后果，不要空话",
    "advice": "可直接替换进合同的条款文本（不是建议，是条款本身）",
    "basis": [{"law": "中华人民共和国民法典", "no": 585}]
  }
]

约束：
- quote 必须能在原文中逐字找到，不要改写、不要拼接；
- basis 只写你确实确定存在的法条，不确定就留空数组；
- level 用 high 仅限"不改就可能直接损失钱或丧失权利"的情形。

合同全文：
${clauseText}`;

  return { system, user };
}

/* ───────── 解析模型输出（沿用旧版实现） ───────── */

function parseAIFindings(raw) {
  if (!raw) return [];
  let text = String(raw).trim();

  text = text.replace(/^```[a-zA-Z]*\s*/g, '').replace(/```\s*$/g, '');

  const tryParse = (s) => {
    try {
      const v = JSON.parse(s);
      if (Array.isArray(v)) return v;
      if (v && Array.isArray(v.findings)) return v.findings;
      if (v && Array.isArray(v.items)) return v.items;
    } catch (e) { /* ignore */ }
    return null;
  };

  let arr = tryParse(text);

  if (!arr) {
    const start = text.indexOf('[');
    const end = text.lastIndexOf(']');
    if (start >= 0 && end > start) arr = tryParse(text.slice(start, end + 1));
  }

  if (!arr) {
    arr = [];
    const blocks = text.split(/\n(?=\s*[-\d]+\s*[.、)])/);
    for (const b of blocks) {
      const clause = (b.match(/第[一二三四五六七八九十百零〇\d]+条[^\n，。]{0,12}/) || [''])[0];
      const quote = (b.match(/["“"]([^"”"]{6,80})["”"]/) || [])[1] || '';
      if (!clause && !quote) continue;
      arr.push({
        level: /高|严重|high/i.test(b) ? 'high' : /中|mid/i.test(b) ? 'mid' : 'low',
        clause, quote,
        issue: b.replace(/\s+/g, ' ').slice(0, 160),
        advice: '',
        basis: [],
      });
    }
  }

  if (!Array.isArray(arr)) return [];

  const LEVELS = ['high', 'mid', 'low'];
  return arr
    .filter(x => x && typeof x === 'object')
    .map(x => ({
      level: LEVELS.includes(String(x.level).toLowerCase()) ? String(x.level).toLowerCase() : 'mid',
      clause: String(x.clause || x.条款 || '').slice(0, 60),
      quote: String(x.quote || x.原文 || '').slice(0, 200),
      issue: String(x.issue || x.问题 || '').slice(0, 600),
      advice: String(x.advice || x.建议 || '').slice(0, 600),
      basis: Array.isArray(x.basis)
        ? x.basis.map(b => ({
          law: typeof b === 'string' ? b : String((b && b.law) || ''),
          no: Number((b && b.no) || 0),
        })).filter(b => b.law && b.no)
        : [],
    }))
    .filter(x => x.issue || x.quote)
    .slice(0, 20);
}

/** 把模型结论并进审查结果（能定位到原文的，一并生成高亮位置） */
function mergeAIFindings(result, list) {
  const out = [];
  for (const item of list) {
    let span = null;
    if (item.quote) {
      const q = item.quote.replace(/[“”"']/g, '').trim();
      let at = result.text.indexOf(q);
      if (at < 0 && q.length > 12) at = result.text.indexOf(q.slice(0, 12));
      if (at >= 0) span = [at, at + q.length];
    }

    let clauseIndex = -1;
    if (span) {
      const c = result.clauses.find(cl => span[0] >= cl.start && span[0] < cl.end);
      if (c) clauseIndex = c.index;
    }
    if (clauseIndex < 0 && item.clause) {
      const c = result.clauses.find(cl => cl.title.includes(item.clause) || item.clause.includes(cl.label));
      if (c) clauseIndex = c.index;
    }

    out.push({
      ruleId: 'ai',
      fromAI: true,
      level: item.level,
      name: item.issue.length > 26 ? item.issue.slice(0, 26) + '…' : (item.issue || 'AI 提示'),
      issue: item.issue,
      category: 'AI 语义审查',
      basis: item.basis.filter(b => {
        const hit = typeof getArticle === 'function' && getArticle(b.law, b.no);
        return !!hit;
      }),
      clauseIndex: clauseIndex,
      clauseLabel: clauseIndex >= 0 ? result.clauses[clauseIndex].title : (item.clause || '全文'),
      excerpt: item.quote,
      why: item.issue,
      advice: item.advice || '（模型未给出替换文本，建议按上述问题人工拟写）',
      span,
      extra: 0,
    });
  }
  return out;
}

/* ───────── 直连大模型的入口：本部署降级为「手动模式」引导 ───────── */

function startAIReview() {
  if (typeof toast === 'function') {
    toast('本部署未接入大模型直连：请用「复制审查提示词」把提示词贴到任意对话框，再把回答粘回来解析');
  }
}

function abortAI() {
  AI_STATE = { status: 'idle', text: '', error: '' };
}

function refreshAIButton() { /* 旧版顶栏按钮，本部署无此按钮 */ }

function openAISettings() {
  if (typeof showModal === 'function') {
    showModal({
      title: 'AI 深审 · 手动模式',
      body: `<p>本部署不内置大模型密钥，也不启动本地代理，所以「直连模型」这条路径已关闭。</p>
             <p class="empty-tip" style="margin-top:10px">可用的做法：点「复制审查提示词」→ 贴到任意大模型对话框 → 把回答（JSON 数组或条目列表都可以）粘回本页下方文本框 → 点「解析并合并」。
             合并后的结论会定位到原文位置，与规则引擎的结论一起出现在「风险明细」里。</p>`,
      footer: '<span>规则与语义两层不需要任何外部服务，永远可用。</span>',
    });
  }
}

/* ══════════════════════════════════════════════════════════
   服务端 AI 网关接入（覆盖上面的「手动模式」实现）
   ------------------------------------------------------------
   review.js 的 AI 深审会调用三个全局：loadAISettings / callAI / openAISettings。
   这里把三者改接到后端 com.ruoyi.lvheng.service.LvAiService：
     POST /dev-api/lv/ai/chat   {system, user, module}
     GET  /dev-api/lv/ai/quota  配额与今日用量
   Key 只在服务器上，浏览器拿不到；每人每天默认 30 次，用完提示降级到手动模式。
   ══════════════════════════════════════════════════════════ */

const LV_AI_BASE = '/dev-api/lv/ai';
const LV_AI_MODEL_FALLBACK = 'deepseek-v4-1-flash-261017';

function lvToken() {
  try { return localStorage.getItem('lv_token') || ''; } catch (e) { return ''; }
}

/* review.js 只看 key/base/model 三个字段判断「已配置」——服务端代理恒为已配置 */
function loadAISettings() {
  return { base: LV_AI_BASE, key: 'server-side', model: LV_AI_MODEL_FALLBACK };
}
function saveAISettings() { /* 配置在服务器，前端不再保存 */ }
function aiConfigured() { return true; }
function localProxyBase() { return LV_AI_BASE; }
function probeLocalProxy() { return Promise.resolve(true); }
function refreshAIButton() { /* 新前端无顶栏 AI 按钮 */ }

function lvAiError(status, msg) {
  const e = new Error(msg || ('HTTP ' + status));
  e.status = status;
  return e;
}

/* 统一入口：review.js 用 `await callAI(buildReviewPrompt(r), onChunk)` */
async function callAI(prompt, onChunk) {
  const system = prompt && prompt.system ? prompt.system : '';
  const user = prompt && prompt.user ? prompt.user : String(prompt || '');
  if (typeof onChunk === 'function') onChunk('已提交到服务器，等待模型返回…');

  const t0 = Date.now();
  const ticker = typeof onChunk === 'function'
    ? setInterval(() => {
      const sec = Math.round((Date.now() - t0) / 1000);
      onChunk(`模型正在读合同…已等待 ${sec} 秒（长合同通常 30–90 秒，最长 4 分钟）`);
    }, 4000)
    : null;
  const stopTicker = () => { if (ticker) clearInterval(ticker); };

  let res;
  try {
    res = await fetch(LV_AI_BASE + '/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + lvToken() },
      body: JSON.stringify({ module: 'review', system: system, prompt: user }),
    });
  } catch (e) {
    stopTicker();
    throw new Error('NETWORK');
  }
  if (res.status === 401) throw lvAiError(401, '登录状态失效，请重新登录');
  if (res.status === 429) throw lvAiError(429, '今天的 AI 额度用完了');

  let data = null;
  try { data = await res.json(); } catch (e) { data = null; }
  stopTicker();
  if (!res.ok) throw lvAiError(res.status, (data && data.msg) || 'AI 网关返回 ' + res.status);
  if (data && data.code && data.code !== 200) throw lvAiError(data.code, data.msg || '调用失败');

  const body = (data && data.data) || data || {};
  const text = body.content || body.text || '';
  if (body.truncated) {
    if (typeof toast === 'function') toast('合同较长，已截断送审（保留前 2 万字）');
  }
  if (typeof onChunk === 'function') onChunk(text);
  return text;
}

/* 配置按钮改成「配额 + 说明」，没有可填的 Key 了 */
async function openAISettings() {
  let quota = null;
  try {
    const r = await fetch(LV_AI_BASE + '/quota', { headers: { Authorization: 'Bearer ' + lvToken() } });
    const j = await r.json();
    quota = j && (j.data || j);
  } catch (e) { quota = null; }

  const used = quota ? quota.todayCalls : null;
  const limit = quota ? quota.dailyLimit : null;
  const rest = quota ? quota.remaining : null;
  const model = (quota && quota.model) || LV_AI_MODEL_FALLBACK;

  if (typeof showModal !== 'function') return;
  showModal({
    title: 'AI 深审 · 服务端网关',
    body: `
      <p>模型调用由服务器统一发起，密钥保存在服务器上，浏览器拿不到。</p>
      <table class="ai-quota-table">
        <tr><th>模型</th><td>${escapeHtml(model)}</td></tr>
        <tr><th>今日已用</th><td>${used == null ? '（读取失败）' : used + ' 次'}</td></tr>
        <tr><th>每人每天上限</th><td>${limit == null ? '30 次' : limit + ' 次'}</td></tr>
        <tr><th>剩余</th><td>${rest == null ? '—' : rest + ' 次'}</td></tr>
      </table>
      <p class="empty-tip" style="margin-top:10px">
        额度用完不影响规则与语义两层，也不影响「复制审查提示词」手动模式。
        每份合同按前 2 万字送审，超出部分截断。
      </p>`,
    footer: '<span>密钥与限额由管理员在服务器 application.yml 的 lvheng.ai 下调整</span>',
  });
}
