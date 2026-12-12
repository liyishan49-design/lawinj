/* ══════════════════════════════════════════════════════════
   diff.js — 合同文本差异比对（相似度 / 行级 / 词级 / 条款级）
   纯函数，不碰 DOM；供「版本对比」与「模板比对」共用
   输出统一为 [{ type:'same'|'add'|'del', ... }]，便于逐段渲染
   ══════════════════════════════════════════════════════════ */

/** 行级 LCS 上限：超过 4000 行直接退化为整体删除 + 整体新增 */
const DIFF_MAX_LINES = 4000;

/** 去掉空白与标点，只保留汉字、字母、数字（用于 n-gram 相似度） */
function _diffClean(s) {
  return String(s == null ? '' : s).replace(/[^\u4e00-\u9fa5A-Za-z0-9]/g, '');
}

/** 文本相似度 0..1：去空白标点后取 2-gram 集合，算 Jaccard 系数 */
function textSim(a, b) {
  const x = _diffClean(a);
  const y = _diffClean(b);
  if (!x || !y) return 0;

  const grams = (s) => {
    const set = new Set();
    if (s.length < 2) {
      set.add(s);
      return set;
    }
    for (let i = 0; i < s.length - 1; i++) set.add(s.slice(i, i + 2));
    return set;
  };

  const A = grams(x);
  const B = grams(y);
  let inter = 0;
  A.forEach((g) => {
    if (B.has(g)) inter++;
  });
  const union = A.size + B.size - inter;
  return union ? inter / union : 0;
}

/**
 * 标准 LCS 动态规划，返回对齐操作序列
 * 每项 { type:'same'|'add'|'del', ai, bi }，ai/bi 为 0 基下标（不适用时为 -1）
 * 单元格数超过 maxCells 时退化为「先全删、后全加」
 */
function _lcsOps(a, b, maxCells) {
  const n = a.length;
  const m = b.length;
  const ops = [];

  if (n * m > maxCells) {
    for (let i = 0; i < n; i++) ops.push({ type: 'del', ai: i, bi: -1 });
    for (let j = 0; j < m; j++) ops.push({ type: 'add', ai: -1, bi: j });
    return ops;
  }

  const dp = [];
  for (let i = 0; i <= n; i++) dp.push(new Int32Array(m + 1));
  for (let i = n - 1; i >= 0; i--) {
    for (let j = m - 1; j >= 0; j--) {
      dp[i][j] = a[i] === b[j]
        ? dp[i + 1][j + 1] + 1
        : Math.max(dp[i + 1][j], dp[i][j + 1]);
    }
  }

  let i = 0;
  let j = 0;
  while (i < n && j < m) {
    if (a[i] === b[j]) {
      ops.push({ type: 'same', ai: i, bi: j });
      i++;
      j++;
    } else if (dp[i + 1][j] >= dp[i][j + 1]) {
      ops.push({ type: 'del', ai: i, bi: -1 });
      i++;
    } else {
      ops.push({ type: 'add', ai: -1, bi: j });
      j++;
    }
  }
  while (i < n) {
    ops.push({ type: 'del', ai: i, bi: -1 });
    i++;
  }
  while (j < m) {
    ops.push({ type: 'add', ai: -1, bi: j });
    j++;
  }
  return ops;
}

/** 行级差异：aLine / bLine 为 1 基行号，新增行没有 aLine，删除行没有 bLine */
function diffLines(a, b) {
  /* 统一换行：Windows 文本的 CRLF 不能把每一行都算成改动 */
  const A = String(a == null ? '' : a).replace(/\r\n?/g, '\n').split('\n');
  const B = String(b == null ? '' : b).replace(/\r\n?/g, '\n').split('\n');
  const out = [];

  if (A.length > DIFF_MAX_LINES || B.length > DIFF_MAX_LINES) {
    A.forEach((line, i) => out.push({ type: 'del', text: line, aLine: i + 1, bLine: null }));
    B.forEach((line, j) => out.push({ type: 'add', text: line, aLine: null, bLine: j + 1 }));
    return out;
  }

  const ops = _lcsOps(A, B, DIFF_MAX_LINES * DIFF_MAX_LINES);
  for (const op of ops) {
    out.push({
      type: op.type,
      text: op.type === 'add' ? B[op.bi] : A[op.ai],
      aLine: op.ai >= 0 ? op.ai + 1 : null,
      bLine: op.bi >= 0 ? op.bi + 1 : null,
    });
  }
  return out;
}

/** 词级 token：连续 ASCII 字母数字串算一个 token，中文与标点逐字，空白连续算一个 */
function _diffTokens(s) {
  const str = String(s == null ? '' : s);
  const arr = [];
  const re = /[A-Za-z0-9]+|[\u4e00-\u9fa5]|[^\sA-Za-z0-9\u4e00-\u9fa5]|\s+/g;
  let m;
  while ((m = re.exec(str))) {
    /* 空白统一成一个空格 token，避免 CRLF / Tab 造成假差异 */
    arr.push(/^\s/.test(m[0]) ? ' ' : m[0]);
  }
  return arr;
}

/** 词级差异：返回 [{type, text}]，相邻同类 token 自动合并，便于整段渲染 */
function diffWords(a, b) {
  const A = _diffTokens(a);
  const B = _diffTokens(b);
  const ops = _lcsOps(A, B, 4000000);
  const out = [];
  for (const op of ops) {
    const text = op.type === 'add' ? B[op.bi] : A[op.ai];
    const last = out[out.length - 1];
    if (last && last.type === op.type) last.text += text;
    else out.push({ type: op.type, text: text });
  }
  return out;
}

/** 统一条款形状：兼容 splitClauses 的 label 与骨架的 head，忽略多余字段 */
function _diffClauseShape(c) {
  if (!c) return { head: '', title: '', body: '' };
  return {
    head: String(c.head || c.label || '').replace(/\s+/g, ''),
    title: String(c.title == null ? '' : c.title).trim(),
    body: String(c.body == null ? '' : c.body),
  };
}

/** 条款级比对：先按条号配对，再用相似度 ≥0.45 的贪心一对一补配 */
function diffClauses(oldClauses, newClauses) {
  const olds = (oldClauses || []).map(_diffClauseShape);
  const news = (newClauses || []).map(_diffClauseShape);

  const oldUsed = olds.map(() => false);
  const newUsed = news.map(() => false);
  const matchOf = news.map(() => -1);   // 新条款下标 → 旧条款下标

  // ① 按条号（第三条 / 第一条）配对
  for (let i = 0; i < olds.length; i++) {
    const head = olds[i].head;
    if (!head) continue;
    for (let j = 0; j < news.length; j++) {
      if (newUsed[j]) continue;
      if (news[j].head === head) {
        matchOf[j] = i;
        oldUsed[i] = true;
        newUsed[j] = true;
        break;
      }
    }
  }

  // ② 条号没配上（或合同没编号）的，用相似度补配
  const cands = [];
  for (let i = 0; i < olds.length; i++) {
    if (oldUsed[i]) continue;
    for (let j = 0; j < news.length; j++) {
      if (newUsed[j]) continue;
      const sim = textSim(olds[i].title + olds[i].body, news[j].title + news[j].body);
      if (sim >= 0.45) cands.push({ i: i, j: j, sim: sim });
    }
  }
  cands.sort((p, q) => q.sim - p.sim);
  for (const c of cands) {
    if (oldUsed[c.i] || newUsed[c.j]) continue;
    matchOf[c.j] = c.i;
    oldUsed[c.i] = true;
    newUsed[c.j] = true;
  }

  const pairs = [];
  const stats = { same: 0, changed: 0, added: 0, removed: 0 };

  // ③ 按新合同顺序输出：配上的判 same / changed，没配上的为 added
  for (let j = 0; j < news.length; j++) {
    const oldIdx = matchOf[j];
    if (oldIdx < 0) {
      stats.added++;
      pairs.push({
        status: 'added',
        old: null,
        new: news[j],
        sim: 0,
        wordDiff: [{ type: 'add', text: news[j].body }],
      });
      continue;
    }
    const sim = textSim(olds[oldIdx].title + olds[oldIdx].body, news[j].title + news[j].body);
    const status = sim >= 0.98 ? 'same' : 'changed';
    stats[status]++;
    pairs.push({
      status: status,
      old: olds[oldIdx],
      new: news[j],
      sim: sim,
      wordDiff: diffWords(olds[oldIdx].body, news[j].body),
    });
  }

  // ④ 旧合同里没配上的条款为 removed，追加在后面
  for (let i = 0; i < olds.length; i++) {
    if (oldUsed[i]) continue;
    stats.removed++;
    pairs.push({
      status: 'removed',
      old: olds[i],
      new: null,
      sim: 0,
      wordDiff: [{ type: 'del', text: olds[i].body }],
    });
  }

  return { pairs: pairs, stats: stats };
}
