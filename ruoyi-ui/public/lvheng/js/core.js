/* ══════════════════════════════════════════════════════════
   core.js — 通用工具、法条库访问、弹窗与提示
   ══════════════════════════════════════════════════════════ */

const $  = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

/* ───────── 中文数字 ⇄ 阿拉伯数字 ───────── */

const CN_DIGIT = { 零:0, 〇:0, 一:1, 壹:1, 二:2, 贰:2, 两:2, 三:3, 叁:3, 四:4, 肆:4,
                   五:5, 伍:5, 六:6, 陆:6, 七:7, 柒:7, 八:8, 捌:8, 九:9, 玖:9 };
const CN_UNIT  = { 十:10, 拾:10, 百:100, 佰:100, 千:1000, 仟:1000 };

function cn2num(str) {
  if (str == null) return NaN;
  const s = String(str).trim();
  if (/^\d+$/.test(s)) return parseInt(s, 10);
  if (!s) return NaN;
  // 年份等无单位连写数字：二〇二四 → 2024（而不是最后一位 4）
  if (/^[零〇一二三四五六七八九]{2,}$/.test(s)) {
    return parseInt(Array.from(s, ch => CN_DIGIT[ch]).join(''), 10);
  }

  let total = 0, section = 0, num = 0, seen = false;

  for (const ch of s) {
    if (ch in CN_DIGIT) {
      num = CN_DIGIT[ch];
      seen = true;
    } else if (ch in CN_UNIT) {
      const u = CN_UNIT[ch];
      section += (num || 1) * u;
      num = 0;
      seen = true;
    } else if (ch === '万') {
      total += (section + num) * 10000;
      section = 0; num = 0; seen = true;
    } else if (ch === '亿') {
      total = (total + section + num) * 100000000;
      section = 0; num = 0; seen = true;
    } else {
      return NaN;
    }
  }
  if (!seen) return NaN;
  return total + section + num;
}

function num2cn(n) {
  n = parseInt(n, 10);
  if (!n || n < 0) return '零';
  const D = '零一二三四五六七八九';
  const U = ['', '十', '百', '千'];
  const big = ['', '万', '亿'];
  if (n < 10) return D[n];

  let out = '';
  let group = 0;
  while (n > 0) {
    let seg = n % 10000;
    n = Math.floor(n / 10000);
    if (seg) {
      let segStr = '';
      let zero = false;
      let local = seg;
      for (let i = 0; i < 4; i++) {
        const d = local % 10;
        local = Math.floor(local / 10);
        if (d === 0) {
          zero = true;
        } else {
          segStr = D[d] + U[i] + (zero ? '零' : '') + segStr;
          zero = false;
        }
      }
      out = segStr + big[group] + out;
    } else if (out) {
      out = '零' + out;
    }
    group++;
  }
  out = out.replace(/零+/g, '零').replace(/零$/, '');
  if (out.startsWith('一十')) out = out.slice(1);
  return out;
}

const artLabel = (n) => `第${num2cn(n)}条`;

/* ───────── 文本处理 ───────── */

const escapeHtml = (s) => String(s)
  .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;').replace(/'/g, '&#39;');

/** 去掉空白与标点，用于相似度比对 */
function normalizeForCompare(text) {
  return String(text)
    .replace(/第[一二三四五六七八九十百千零〇\d]+条/g, '')
    .replace(/[\s\u3000]/g, '')
    .replace(/[，。；：、！？""''（）()《》【】·…—\-"'"'.,;:!?"']/g, '');
}

/** Dice 相似度（基于二元组） */
function similarity(a, b) {
  const x = normalizeForCompare(a);
  const y = normalizeForCompare(b);
  if (!x || !y) return 0;
  if (x === y) return 1;
  if (x.length < 2 || y.length < 2) return x === y ? 1 : 0;
  return diceOnNorm(x, y);
}

function diceOnNorm(x, y) {
  const grams = new Map();
  for (let i = 0; i < x.length - 1; i++) {
    const g = x.slice(i, i + 2);
    grams.set(g, (grams.get(g) || 0) + 1);
  }
  let hit = 0;
  for (let i = 0; i < y.length - 1; i++) {
    const g = y.slice(i, i + 2);
    const c = grams.get(g);
    if (c) { hit++; grams.set(g, c - 1); }
  }
  return (2 * hit) / ((x.length - 1) + (y.length - 1));
}

/**
 * 包含度：短文本被长文本覆盖的比例。
 * 引用某一款时，条文中还有别款，用对称 Dice 会误判为「不符」，
 * 改用包含度才能正确判断「这段话是否出自该条」。
 */
function containment(shortText, longText) {
  const x = normalizeForCompare(shortText);
  const y = normalizeForCompare(longText);
  if (!x || !y) return 0;
  if (x.length < 2) return 0;
  if (y.includes(x)) return 1;

  const grams = new Map();
  for (let i = 0; i < y.length - 1; i++) {
    const g = y.slice(i, i + 2);
    grams.set(g, (grams.get(g) || 0) + 1);
  }
  let hit = 0;
  const total = x.length - 1;
  for (let i = 0; i < total; i++) {
    const g = x.slice(i, i + 2);
    const c = grams.get(g);
    if (c) { hit++; grams.set(g, c - 1); }
  }
  return hit / total;
}

/** 把命中的片段用 <mark> 包起来 */
function markMatches(text, spans) {
  if (!spans || !spans.length) return escapeHtml(text);
  const sorted = [...spans].sort((a, b) => a[0] - b[0]);
  let out = '', cursor = 0;
  for (const [s, e] of sorted) {
    if (s < cursor) continue;
    out += escapeHtml(text.slice(cursor, s));
    out += '<mark>' + escapeHtml(text.slice(s, e)) + '</mark>';
    cursor = e;
  }
  out += escapeHtml(text.slice(cursor));
  return out;
}

/* ───────── 法条库访问 ───────── */

const LAW_ALIAS = {
  // 宪法与宪法相关法
  '宪法': '中华人民共和国宪法（2018年修正文本）',
  '中华人民共和国宪法': '中华人民共和国宪法（2018年修正文本）',
  '立法法': '中华人民共和国立法法',
  '监察法': '中华人民共和国监察法',
  '国家安全法': '中华人民共和国国家安全法',

  // 民法商法
  '民法典': '中华人民共和国民法典',
  '中华人民共和国民法典': '中华人民共和国民法典',
  '破产法': '中华人民共和国企业破产法',
  '企业破产法': '中华人民共和国企业破产法',
  '票据法': '中华人民共和国票据法',
  '保险法': '中华人民共和国保险法',
  '证券法': '中华人民共和国证券法',
  '信托法': '中华人民共和国信托法',
  '海商法': '中华人民共和国海商法',
  '著作权法': '中华人民共和国著作权法',
  '专利法': '中华人民共和国专利法',
  '商标法': '中华人民共和国商标法',
  '电子商务法': '中华人民共和国电子商务法',
  '民法典担保制度': '最高人民法院关于适用《中华人民共和国民法典》有关担保制度的解释',

  // 劳动与社会保障
  '劳动合同法': '中华人民共和国劳动合同法',
  '中华人民共和国劳动合同法': '中华人民共和国劳动合同法',
  '劳动法': '中华人民共和国劳动法',
  '社保法': '中华人民共和国社会保险法',
  '社会保险法': '中华人民共和国社会保险法',
  '工会法': '中华人民共和国工会法',
  '安全生产法': '中华人民共和国安全生产法',

  // 诉讼与程序
  '民诉法': '中华人民共和国民事诉讼法',
  '民事诉讼法': '中华人民共和国民事诉讼法',
  '中华人民共和国民事诉讼法': '中华人民共和国民事诉讼法',
  '刑诉法': '中华人民共和国刑事诉讼法',
  '刑事诉讼法': '中华人民共和国刑事诉讼法',
  '行诉法': '中华人民共和国行政诉讼法',
  '行政诉讼法': '中华人民共和国行政诉讼法',
  '劳动仲裁法': '中华人民共和国劳动争议调解仲裁法',
  '劳动争议调解仲裁法': '中华人民共和国劳动争议调解仲裁法',
  '中华人民共和国劳动争议调解仲裁法': '中华人民共和国劳动争议调解仲裁法',
  '仲裁法': '中华人民共和国仲裁法',
  '人民调解法': '中华人民共和国人民调解法',

  // 行政法
  '行政处罚法': '中华人民共和国行政处罚法',
  '行政许可法': '中华人民共和国行政许可法',
  '行政强制法': '中华人民共和国行政强制法',
  '行政复议法': '中华人民共和国行政复议法',
  '治安管理处罚法': '中华人民共和国治安管理处罚法',
  '国家赔偿法': '中华人民共和国国家赔偿法',
  '食品安全法': '中华人民共和国食品安全法',
  '药品管理法': '中华人民共和国药品管理法',
  '环境保护法': '中华人民共和国环境保护法',
  '土地管理法': '中华人民共和国土地管理法',
  '网络安全法': '中华人民共和国网络安全法',
  '数据安全法': '中华人民共和国数据安全法',
  '个人信息保护法': '中华人民共和国个人信息保护法',

  // 经济法
  '公司法': '中华人民共和国公司法',
  '中华人民共和国公司法': '中华人民共和国公司法',
  '反垄断法': '中华人民共和国反垄断法',
  '反不正当竞争法': '中华人民共和国反不正当竞争法',
  '消费者权益保护法': '中华人民共和国消费者权益保护法',
  '消保法': '中华人民共和国消费者权益保护法',
  '产品质量法': '中华人民共和国产品质量法',
  '招标投标法': '中华人民共和国招标投标法',
  '政府采购法': '中华人民共和国政府采购法',
  '税收征管法': '中华人民共和国税收征收管理法',
  '个税法': '中华人民共和国个人所得税法',
  '个人所得税法': '中华人民共和国个人所得税法',
  '企业所得税法': '中华人民共和国企业所得税法',
  '预算法': '中华人民共和国预算法',
  '审计法': '中华人民共和国审计法',
  '价格法': '中华人民共和国价格法',
  '商业银行法': '中华人民共和国商业银行法',
  '中国人民银行法': '中华人民共和国中国人民银行法',
  '外汇管理条例': '中华人民共和国外汇管理条例',
  '中小企业促进法': '中华人民共和国中小企业促进法',
  '电子签名法': '中华人民共和国电子签名法',
  '建筑法': '中华人民共和国建筑法',
  '城市房地产管理法': '中华人民共和国城市房地产管理法',

  // 社会法
  '未成年人保护法': '中华人民共和国未成年人保护法',
  '妇女权益保障法': '中华人民共和国妇女权益保障法',
  '老年人权益保障法': '中华人民共和国老年人权益保障法',
  '残疾人保障法': '中华人民共和国残疾人保障法',
  '慈善法': '中华人民共和国慈善法',
  '就业促进法': '中华人民共和国就业促进法',
  '职业病防治法': '中华人民共和国职业病防治法',

  // 刑法
  '刑法': '中华人民共和国刑法',

  // 行政法规
  '劳动合同法实施条例': '中华人民共和国劳动合同法实施条例',
  '招标投标法实施条例': '中华人民共和国招标投标法实施条例',
  '消保法实施条例': '中华人民共和国消费者权益保护法实施条例',
  '消费者权益保护法实施条例': '中华人民共和国消费者权益保护法实施条例',
  '中小企业款项支付条例': '保障中小企业款项支付条例',
  '保障中小企业款项支付条例': '保障中小企业款项支付条例',

  // 司法解释（法院裁判时真正援引的规则，写文书常常要引）
  '合同编通则解释': '最高人民法院关于适用《中华人民共和国民法典》合同编通则若干问题的解释',
  '合同编通则司法解释': '最高人民法院关于适用《中华人民共和国民法典》合同编通则若干问题的解释',
  '民法典合同编通则解释': '最高人民法院关于适用《中华人民共和国民法典》合同编通则若干问题的解释',
  '担保制度解释': '最高人民法院关于适用《中华人民共和国民法典》有关担保制度的解释',
  '民法典担保制度解释': '最高人民法院关于适用《中华人民共和国民法典》有关担保制度的解释',
  '民诉法解释': '最高人民法院关于适用《中华人民共和国民事诉讼法》的解释',
  '民诉解释': '最高人民法院关于适用《中华人民共和国民事诉讼法》的解释',
  '劳动争议解释': '最高人民法院关于审理劳动争议案件适用法律问题的解释（一）',
  '劳动争议解释一': '最高人民法院关于审理劳动争议案件适用法律问题的解释（一）',
  '劳动争议解释（一）': '最高人民法院关于审理劳动争议案件适用法律问题的解释（一）',
  '建设工程施工合同解释': '最高人民法院关于审理建设工程施工合同纠纷案件适用法律问题的解释（一）',
  '建设工程施工合同解释（一）': '最高人民法院关于审理建设工程施工合同纠纷案件适用法律问题的解释（一）',
  '仲裁法解释': '最高人民法院关于适用《中华人民共和国仲裁法》若干问题的解释',
};

/** 已废止、被《民法典》取代的旧法 */
const REPEALED_LAWS = {
  '合同法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '中华人民共和国合同法': { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '物权法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '担保法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '侵权责任法':   { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '民法总则':     { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '民法通则':     { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '婚姻法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '继承法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
  '收养法':       { until: '2021-01-01', replaced: '中华人民共和国民法典' },
};

/** 旧法条号 → 民法典对应条号的参考对照（仅列高频，需人工复核） */
const OLD_TO_NEW = {
  '合同法': {
    8: 465, 44: 502, 52: 153, 54: 147, 58: 157, 60: 509, 66: 510, 67: 511,
    68: 527, 94: 563, 96: 565, 97: 566, 107: 577, 110: 580, 113: 584,
    114: 585, 115: 586, 116: 587, 117: 590, 119: 591, 121: 593, 122: 577,
    167: 634, 224: 807, 268: 833, 410: 933,
  },
};

const DB = (window.LAW_DB && window.LAW_DB.laws) ? window.LAW_DB.laws : {};

/** 法规名归一化：去掉书名号（含司法解释里嵌套的〈〉）与空白 */
function normLawKey(s) {
  return String(s == null ? '' : s).replace(/[《》〈〉\s]/g, '');
}

/** 精确名称索引：正式标题、简称都指向同一个 key */
const LAW_INDEX = (() => {
  const idx = {};
  for (const full of Object.keys(DB)) idx[normLawKey(full)] = full;
  for (const short of Object.keys(LAW_ALIAS)) {
    const target = LAW_ALIAS[short];
    if (DB[target]) idx[normLawKey(short)] = target;
  }
  return idx;
})();

/** 法规简称：去掉「中华人民共和国」前缀；司法解释用库里的 name 字段 */
function lawShortName(name) {
  const full = resolveLawName(name);
  const rec = full ? DB[full] : null;
  if (rec && rec.name) return rec.name;
  return String(name || '').replace(/^中华人民共和国/, '');
}

function resolveLawName(name) {
  if (!name) return null;
  const key = normLawKey(name);
  if (!key) return null;
  if (LAW_INDEX[key]) return LAW_INDEX[key];
  // 只接受补全「中华人民共和国」前缀后的精确匹配。
  // 不做后缀模糊匹配——否则「合同法」会撞上「劳动合同法」。
  const withPrefix = normLawKey('中华人民共和国' + key);
  if (LAW_INDEX[withPrefix]) return LAW_INDEX[withPrefix];
  return null;
}

/* ───────── 法条缓存：本部署不加载 10MB 的 laws.js ─────────
 * window.LV_ART_CACHE 的键统一为「法律全名|条号」，
 * 值形如 { lawName, no, text, label }（由后端 /lv/law/check 预取回来）。
 */
window.LV_ART_CACHE = window.LV_ART_CACHE || {};
/** 记录「后端也没有这一条」，避免每次审查重复请求 */
window.LV_ART_MISS = window.LV_ART_MISS || {};

/** 缓存键归一化：去书名号与空白，缺省补「中华人民共和国」前缀 */
function lvLawKey(name) {
  const raw = normLawKey(name);
  if (!raw) return '';
  return /^中华人民共和国/.test(raw) ? raw : '中华人民共和国' + raw;
}

function lvCacheGet(lawName, no) {
  const cache = window.LV_ART_CACHE;
  const bases = [];
  const raw = normLawKey(lawName);
  if (raw) bases.push(raw, lvLawKey(raw));
  for (const b of bases) {
    const hit = cache[b + '|' + no];
    if (hit) return hit;
  }
  return null;
}

/** 把缓存条目还原成 getArticle 的返回形状（openArticle 会读 .law / .label / .text） */
function lvCacheShape(hit, lawName, no) {
  const full = hit.lawName || lvLawKey(lawName);
  return {
    lawName: full,
    no: hit.no != null ? hit.no : no,
    text: hit.text || '',
    label: hit.label || artLabel(no),
    law: hit.law || {
      name: String(full).replace(/^中华人民共和国/, ''),
      officialTitle: full,
      timeliness: '现行有效',
      kind: '法律',
    },
  };
}

/**
 * 取法条：先查 LV_ART_CACHE（后端预取），再退回本地法条库（本部署为空）。
 * 查不到一律返回 null，不抛异常。
 */
function getArticle(lawName, no) {
  // ① 预取缓存
  const hit = lvCacheGet(lawName, no);
  if (hit) return lvCacheShape(hit, lawName, no);

  // ② 本地 10MB 法条库（只有加载了 laws.js 才有内容）
  const full = resolveLawName(lawName);
  if (!full) return null;
  const rec = DB[full];
  if (!rec) return null;
  // 刑法这类有「第X条之一」的条，直接用库内键取值（键形如 17-之一）
  if (typeof no === 'string' && !/^\d+$/.test(no)) {
    const art = rec.articles[no];
    return art ? Object.assign({}, art, { lawName: full, law: rec }) : null;
  }
  const n = typeof no === 'number' ? no : cn2num(no);
  if (!Number.isFinite(n)) return null;
  const art = rec.articles[String(n)];
  if (!art) return null;
  return Object.assign({}, art, { lawName: full, law: rec });
}

/** 该条是否还需要向后端预取（已缓存 / 已确认缺失的都不再请求） */
function lvNeedsFetch(lawName, no) {
  const key = lvLawKey(lawName) + '|' + no;
  return !window.LV_ART_CACHE[key] && !window.LV_ART_MISS[key];
}

/**
 * 批量预取法条原文（限并发），写入 window.LV_ART_CACHE。
 * @param {Array<{law:string,no:number|string}>} pairs
 * @param {{concurrency?:number, timeout?:number}} [opts]
 * @returns {Promise<{total:number,fetched:number,missed:number,cached:number}>}
 */
function LV_prefetchArticles(pairs, opts) {
  const conf = opts || {};
  const limit = Math.max(1, Math.min(12, conf.concurrency || 6));
  const timeout = conf.timeout || 8000;
  const cache = window.LV_ART_CACHE;
  const miss = window.LV_ART_MISS;
  const token = (typeof localStorage !== 'undefined' && localStorage.getItem('lv_token')) || '';
  const base = window.LV_API_BASE != null ? window.LV_API_BASE : '/dev-api';

  const seen = {};
  const queue = [];
  (Array.isArray(pairs) ? pairs : []).forEach(p => {
    if (!p || !p.law) return;
    const no = String(p.no == null ? '' : p.no).trim();
    if (!/^\d+$/.test(no)) return;
    const key = lvLawKey(p.law) + '|' + no;
    if (seen[key] || cache[key] || miss[key]) return;
    seen[key] = 1;
    queue.push({ law: lvLawKey(p.law), no });
  });

  const total = queue.length;
  const stat = { total, fetched: 0, missed: 0, cached: Object.keys(seen).length - total };
  if (!total) return Promise.resolve(stat);

  const one = job => new Promise(done => {
    const url = base + '/lv/law/check?law=' + encodeURIComponent(job.law) + '&no=' + encodeURIComponent(job.no);
    const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    const timer = ctrl ? setTimeout(() => ctrl.abort(), timeout) : null;
    const finish = ok => { if (timer) clearTimeout(timer); done(ok); };
    const headers = token ? { Authorization: 'Bearer ' + token } : {};
    fetch(url, { headers, credentials: 'omit', signal: ctrl ? ctrl.signal : null })
      .then(res => (res.ok ? res.json() : null))
      .then(json => {
        const data = json && (json.code === 200 || json.data) ? (json.data || null) : null;
        const art = data && data.article;
        const text = art && (art.content || art.text);
        const key = job.law + '|' + job.no;
        if (text) {
          cache[key] = {
            lawName: (data && data.lawName) || job.law,
            no: job.no,
            text: String(text),
            label: artLabel(job.no),
          };
          stat.fetched++;
        } else {
          miss[key] = 1;
          stat.missed++;
        }
        finish(true);
      })
      .catch(() => finish(false));
  });

  return new Promise(resolve => {
    let cursor = 0;
    let running = 0;
    let done = 0;
    const pump = () => {
      while (running < limit && cursor < queue.length) {
        running++;
        one(queue[cursor++]).then(() => {
          running--;
          done++;
          if (done === total) resolve(stat);
          else pump();
        });
      }
    };
    pump();
  });
}
window.LV_prefetchArticles = LV_prefetchArticles;

/** 法规层面的信息（时效、施行日期、官方链接） */
function lawInfo(lawName) {
  const full = resolveLawName(lawName);
  return full ? DB[full] : null;
}

/** 该法规的最大条号，用于判断「条号明显不存在」 */
function lawMaxArticle(lawName) {
  const rec = lawInfo(lawName);
  if (!rec) return null;
  const nums = Object.keys(rec.articles)
    .filter(k => !k.includes('-'))
    .map(Number);
  return nums.length ? Math.max(...nums) : null;
}

function dbStats() {
  const laws = Object.values(DB);
  const kinds = {};
  const cats = {};
  laws.forEach(l => {
    kinds[l.kind || '法律'] = (kinds[l.kind || '法律'] || 0) + 1;
    if (l.category) cats[l.category] = (cats[l.category] || 0) + 1;
  });
  return {
    laws: laws.length,
    articles: laws.reduce((s, l) => s + Object.keys(l.articles).length, 0),
    names: laws.map(l => l.name || l.officialTitle),
    kinds,
    cats,
  };
}

/* ───────── 法条弹窗 ───────── */

function openArticle(lawName, no) {
  const art = getArticle(lawName, no);
  const full = (art && art.lawName) || resolveLawName(lawName);

  if (!art) {
    const info = lawInfo(lawName);
    const all = dbStats();
    const labelTxt = typeof no === 'number' || /^\d+$/.test(String(no)) ? artLabel(no) : String(no);
    showModal({
      title: '条文未找到',
      body: `<p>《${escapeHtml(lawShortName(lawName) || lawName)}》${escapeHtml(labelTxt)} 没有检索到。</p>
             <p class="empty-tip" style="margin-top:10px">${info
        ? '该法规已收录，但官方原文中不存在此条号，请核对条号是否写错。'
        : `本部署未内置 10MB 本地法条库（laws.js），条文由审查结果引用后向后端 /lv/law/check 预取。这一条本次没有取到原文（本地库 ${all.laws} 部），可能该法规或条号尚未入库。`}}</p>`,
      footer: `<a href="https://flk.npc.gov.cn/" target="_blank" rel="noopener">前往国家法律法规数据库查询 →</a>`,
    });
    return;
  }

  const law = art.law || {};
  const bad = law.timeliness && !law.timeliness.includes('现行有效');
  showModal({
    title: `${art.label} · ${lawShortName(full)}`,
    body: `
      <div class="law-title">${escapeHtml(art.label)}
        <span class="st ${bad ? 'warn' : 'ok'}" style="margin-left:8px;vertical-align:2px">${escapeHtml(law.timeliness || '—')}</span>
        ${law.kind ? `<span class="law-kind">${escapeHtml(law.kind)}</span>` : ''}
      </div>
      ${law.officialTitle && law.officialTitle !== lawShortName(full)
        ? `<div class="law-official">${escapeHtml(law.officialTitle)}</div>` : ''}
      <div class="law-full">${escapeHtml(art.text)}</div>`,
    footer: `
      <span>${escapeHtml(law.publish ? '公布 ' + law.publish : '')}${law.implement ? ' ｜ 施行 ' + law.implement : ''}</span>
      ${law.url ? `<a href="${escapeHtml(law.url)}" target="_blank" rel="noopener">查看官方原文 →</a>` : ''}
      <span style="margin-left:auto">来源：全国人大·国家法律法规数据库</span>`,
  });
}

/** 生成可点击的法条小标签 */
function lawChipHtml(lawName, no, label) {
  const art = getArticle(lawName, no);
  const text = art ? art.label : artLabel(no);
  const short = lawShortName(lawName);
  return `<button class="law-chip" data-law="${escapeHtml(lawName)}" data-no="${no}">${escapeHtml(label || `${short} ${text}`)}</button>`;
}

function bindLawChips(root = document) {
  $$('.law-chip[data-law]', root).forEach(btn => {
    if (btn.dataset.bound) return;
    btn.dataset.bound = '1';
    btn.addEventListener('click', () => openArticle(btn.dataset.law, Number(btn.dataset.no)));
  });
}

/* ───────── 弹窗 ───────── */

let MODAL_LAST_FOCUS = null;

function showModal({ title, body, footer = '' }) {
  MODAL_LAST_FOCUS = document.activeElement;
  $('#modalTitle').textContent = title;
  $('#modalBody').innerHTML = body;
  $('#modalFoot').innerHTML = footer;
  $('#modal').classList.remove('hidden');
  bindLawChips($('#modalBody'));
  const box = $('#modalBox');
  const first = box && box.querySelector('button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])');
  (first || box || {}).focus && (first || box).focus();
}

function closeModal() {
  $('#modal').classList.add('hidden');
  if (MODAL_LAST_FOCUS && typeof MODAL_LAST_FOCUS.focus === 'function') {
    try { MODAL_LAST_FOCUS.focus(); } catch (e) { /* 元素可能已被移除 */ }
  }
  MODAL_LAST_FOCUS = null;
}

/* ───────── 提示 ───────── */

function toast(msg, ms = 1900) {
  const el = document.createElement('div');
  el.className = 'toast';
  el.textContent = msg;
  $('#toastWrap').appendChild(el);
  setTimeout(() => {
    el.classList.add('is-out');
    setTimeout(() => el.remove(), 260);
  }, ms);
}

/* ───────── 复制 / 下载 ───────── */

async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
    toast('已复制到剪贴板');
    return true;
  } catch (e) {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.cssText = 'position:fixed;left:-9999px';
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand('copy'); toast('已复制到剪贴板'); }
    catch (err) { toast('复制失败，请手动选择'); }
    ta.remove();
  }
}

function downloadFile(filename, content, mime = 'text/plain;charset=utf-8') {
  const blob = new Blob(['\ufeff', content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/** 导出为 Word 可打开的 .doc（HTML 封装，保留排版） */
function downloadDoc(filename, plainText) {  const body = plainText
    .split('\n')
    .map(line => {
      const t = line.trim();
      if (!t) return '<p class="blank">&nbsp;</p>';
      if (/^[^，。；：]{2,30}(状|书|函|通知书|申请书|答辩状|起诉状)$/.test(t) && t.length <= 24) {
        return `<p class="doc-title">${escapeHtml(t)}</p>`;
      }
      if (/^(此致|具状人|申请人|答辩人|原告|被告|委托代理人|年\s*月\s*日|\d{4}\s*年)/.test(t) || /^(附|附件)[:：]/.test(t)) {
        return `<p class="tail">${escapeHtml(t)}</p>`;
      }
      return `<p>${escapeHtml(line.replace(/^\u3000+/, m => '\u3000'.repeat(m.length)))}</p>`;
    })
    .join('');

  const html = `<html xmlns:o="urn:schemas-microsoft-com:office:office"
      xmlns:w="urn:schemas-microsoft-com:office:word" xmlns="http://www.w3.org/TR/REC-html40">
<head><meta charset="utf-8"><title>${escapeHtml(filename)}</title>
<style>
  @page { size: A4; margin: 2.54cm 3.17cm; }
  body { font-family: "仿宋_GB2312", "FangSong", "SimSun", serif; font-size: 16pt; line-height: 1.75; color: #000; }
  p { margin: 0; text-indent: 2em; font-size: 16pt; line-height: 1.75; }
  p.blank { text-indent: 0; }
  p.doc-title { text-indent: 0; text-align: center; font-family: "SimHei", "黑体", serif;
                font-size: 22pt; font-weight: bold; letter-spacing: 4pt; margin: 0 0 18pt; }
  p.tail { text-indent: 0; text-align: right; margin-top: 6pt; }
</style></head><body>${body}</body></html>`;

  downloadFile(filename, html, 'application/msword;charset=utf-8');
}

/* ───────── 结构化报告 → Word ───────── */

/** Word 用的表格：宽表头 + 等宽边框。宽度按百分比给，Word 认 colgroup */
function wordTable(headers, rows, widths) {
  const w = widths && widths.length === headers.length
    ? `<colgroup>${widths.map(x => `<col style="width:${x}">`).join('')}</colgroup>`
    : '';
  const head = `<tr>${headers.map(h => `<th>${escapeHtml(h)}</th>`).join('')}</tr>`;
  const body = rows.map(r => `<tr>${r.map(cell => `<td>${cell}</td>`).join('')}</tr>`).join('');
  return `<table class="doc-t">${w}<thead>${head}</thead><tbody>${body}</tbody></table>`;
}

/**
 * 把结构化 HTML 包成 Word 能直接打开的 .doc。
 * 走的是 Word 的 HTML 导入通道，表格、字号、页边距都能保留，
 * 用 WPS / Office / macOS Pages 打开都不会串版。
 */
function downloadWordReport(filename, innerHtml, subtitle, title) {
  const html = `<!DOCTYPE html>
<html xmlns:o="urn:schemas-microsoft-com:office:office"
      xmlns:w="urn:schemas-microsoft-com:office:word" xmlns="http://www.w3.org/TR/REC-html40">
<head><meta charset="utf-8"><title>${escapeHtml(filename)}</title>
<!--[if gte mso 9]><xml><w:WordDocument><w:View>Print</w:View><w:Zoom>100</w:Zoom></w:WordDocument></xml><![endif]-->
<style>
  @page { size: A4; margin: 2.2cm 2.4cm 2.2cm 2.4cm; mso-header-margin: 1.5cm; mso-footer-margin: 1.5cm; }
  body { font-family: "宋体", "SimSun", serif; font-size: 10.5pt; line-height: 1.75; color: #000; }
  h1.doc-h1 { font-family: "黑体", "SimHei", sans-serif; font-size: 20pt; font-weight: bold;
              text-align: center; letter-spacing: 3pt; margin: 0 0 8pt; }
  p.doc-sub { text-align: center; font-size: 9pt; color: #666; margin: 0 0 16pt;
              border-bottom: 1px solid #d9d9d9; padding-bottom: 10pt; }
  h2.doc-h2 { font-family: "黑体", "SimHei", sans-serif; font-size: 13pt; font-weight: bold;
              margin: 18pt 0 8pt; padding: 0 0 0 8pt; border-left: 4px solid #a3231f; line-height: 1.4; }
  h3.doc-h3 { font-family: "黑体", "SimHei", sans-serif; font-size: 11pt; font-weight: bold; margin: 12pt 0 6pt; }
  p.doc-p { margin: 0 0 6pt; text-align: justify; }
  p.doc-note { font-size: 9pt; color: #555; line-height: 1.7; }
  .doc-quote { margin: 0 0 8pt; padding: 7pt 10pt; border-left: 3px solid #c9a2a0;
               background: #faf7f7; font-size: 10pt; color: #333; line-height: 1.7; }
  table.doc-t { border-collapse: collapse; width: 100%; margin: 4pt 0 12pt; table-layout: fixed; }
  table.doc-t th, table.doc-t td { border: 1px solid #a6a6a6; padding: 5pt 7pt; font-size: 10pt;
               vertical-align: top; line-height: 1.65; word-wrap: break-word; }
  table.doc-t th { background: #f2f2f2; font-family: "黑体", "SimHei", sans-serif; font-weight: normal; }
  .lv-high { color: #b42318; font-weight: bold; }
  .lv-mid { color: #b54708; font-weight: bold; }
  .lv-low { color: #475467; }
  .lv-pass { color: #067647; font-weight: bold; }
  .doc-tag { display: inline-block; padding: 0 5pt; border: 1px solid #a6a6a6; border-radius: 2pt; font-size: 9pt; }
  .doc-foot { margin-top: 20pt; padding-top: 8pt; border-top: 1px solid #d9d9d9; font-size: 9pt; color: #666; line-height: 1.7; }
</style></head>
<body>
<h1 class="doc-h1">${escapeHtml(title || filename.replace(/\.doc$/, ''))}</h1>
${subtitle ? `<p class="doc-sub">${escapeHtml(subtitle)}</p>` : ''}
${innerHtml}
<p class="doc-foot">本报告由「LawinJ」依据本地规则与统计方法自动生成，属初筛结论，不构成法律意见。<br>
条文原文取自全国人大「国家法律法规数据库」公开文本，正式引用请核对官方原文；正式意见请由执业律师结合证据与交易背景出具。</p>
</body></html>`;

  downloadFile(filename, html, 'application/msword;charset=utf-8');
}

/** 报告文件名里的日期写法：2026-11-16 */
function dateStamp() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/* ───────── 杂项 ───────── */

function debounce(fn, ms) {
  let t;
  return (...args) => { clearTimeout(t); t = setTimeout(() => fn(...args), ms); };
}

function today() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}年${p(d.getMonth() + 1)}月${p(d.getDate())}日`;
}

function countChars(s) { return (s || '').replace(/\s/g, '').length; }

/** 单次处理的文本上限：超过这个规模，切分/规则/渲染会明显拖慢浏览器 */
const MAX_INPUT_CHARS = 200000;

/** 当前版本：写入历史记录，便于区分不同规则版本处理的结果 */
const APP_VERSION = 'v2.10';

/** 启动脚本名：macOS 是 .command，Windows 是 .bat */
const IS_MAC = /Mac|iPhone|iPad/i.test(
  (typeof navigator !== 'undefined' && (navigator.platform || navigator.userAgent)) || ''
);
const LAUNCHER_NAME = IS_MAC ? '打开律衡.command' : '打开律衡.bat';
