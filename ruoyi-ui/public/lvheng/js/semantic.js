/* ══════════════════════════════════════════════════════════
   semantic.js — 语义分析层（不依赖规则词表的结构性判断）
   规则库看「出现了什么词」，这一层看「谁对谁、指向哪、数对不对」：
   1. 条款功能归类（标的/价款/违约/争议…）
   2. 权利义务天平（句级主语归属 → 谁的权利多、谁的义务多）
   3. 不确定表述（本应确定的位置用了「另行协商」「视情况」）
   4. 绝对化与免责（任何情况下、概不负责、视为放弃）
   5. 悬空交叉引用（「见第 9 条」但合同里没有第 9 条）
   6. 数字一致性（单价×数量≠总价、付款比例合计超 100%）
   7. 主体称谓混用（甲方/买方不分）
   8. 条款重复（两条内容高度重合，易冲突）
   ══════════════════════════════════════════════════════════ */

/* ───────── 1. 条款功能归类 ───────── */

const CLAUSE_ROLES = [
  { key: 'parties', name: '当事人信息', kw: ['甲方', '乙方', '住所', '法定代表人', '统一社会信用代码', '联系电话', '身份证'] },
  { key: 'subject', name: '标的与数量', kw: ['标的', '型号', '规格', '数量', '单价', '货物名称', '品名'] },
  { key: 'price', name: '价款与支付', kw: ['价款', '价格', '总价', '总额', '付款', '支付', '预付', '结算', '发票', '定金', '押金', '保证金'] },
  { key: 'performance', name: '履行与交付', kw: ['交付', '交货', '发货', '提货', '运输', '履行期限', '交付时间', '交货地点'] },
  { key: 'quality', name: '质量与验收', kw: ['质量', '验收', '检验', '标准', '保修', '质保', '瑕疵', '异议'] },
  { key: 'breach', name: '违约责任', kw: ['违约', '赔偿', '损失', '滞纳金', '罚款', '承担'] },
  { key: 'terminate', name: '解除与终止', kw: ['解除', '终止', '期满', '退订', '退出'] },
  { key: 'dispute', name: '争议解决', kw: ['争议', '诉讼', '仲裁', '管辖', '法院', '协商解决'] },
  { key: 'ip', name: '知识产权', kw: ['知识产权', '著作权', '专利', '商标', '技术秘密', '成果归属'] },
  { key: 'confidential', name: '保密', kw: ['保密', '商业秘密', '不得披露', '保密义务'] },
  { key: 'force', name: '不可抗力', kw: ['不可抗力', '自然灾害', '疫情', '政府行为'] },
];

function classifyClause(clause) {
  const body = clause.body;
  let best = { key: 'other', name: '其他约定', score: 0 };
  for (const role of CLAUSE_ROLES) {
    let score = 0;
    for (const w of role.kw) {
      let i = -1;
      while ((i = body.indexOf(w, i + 1)) >= 0) { score += 1; if (score > 40) break; }
    }
    // 标题里出现的权重更高
    if (role.kw.some(w => clause.title.includes(w))) score += 4;
    if (score > best.score) best = { key: role.key, name: role.name, score };
  }
  return best;
}

/* ───────── 2. 权利义务天平 ───────── */

const PARTY_WORDS = {
  A: ['甲方', '买方', '需方', '采购方', '采购人', '出租方', '委托方', '发包方', '用人单位', '定作人'],
  B: ['乙方', '卖方', '供方', '供应方', '承租方', '受托方', '承包方', '劳动者', '员工', '承揽人'],
};

const RE_RIGHT = /有权|可以|可要求|可单方|单方(决定|变更|解除|调整|终止)|自行(决定|选择|调整|处理)|无需|无须|不予|拒绝|享有/g;
// 「应」单字要排除 供应/相应/适应/响应/应当 这些非情态用法，否则会把「供应」数成义务
const RE_DUTY = /应当|(?<![供相响适])应(?![当用付收急该])|须|必须|需|负责|承担|保证|确保|赔偿|支付|付清|交付|提供|不得|负有|履行|退还|补足/g;
const RE_EXEMPT = /不承担|不负责|概不负责|不予赔偿|不予退还|免除[^，。；]{0,8}责任|不视为|不构成违约/g;

/** 责任的「重量」：带这些限定词的义务明显更重，按 2 倍计 */
const HEAVY_RE = /一切|全部|任何|双倍|每日|按日|无限|概不|一律|全额|所有损失|可得利益/;

/**
 * 句级主语归属：把每个「权利/义务/免责」动词归给离它最近的当事人。
 * 关键细节——「向甲方支付」里的甲方是被给付方，不是义务人，
 * 因此被介词（向/给/对/至）引导的当事人视为「宾语」，跳过不归属。
 */
function analyzeBalance(text) {
  const marks = [];
  for (const side of ['A', 'B']) {
    for (const w of PARTY_WORDS[side]) {
      let i = -1;
      while ((i = text.indexOf(w, i + 1)) >= 0) {
        const prev = i > 0 ? text[i - 1] : '';
        marks.push({
          at: i, end: i + w.length, side,
          // 注意：''.includes 恒为 true，句首的当事人不能被误判成介词宾语
          isObject: prev !== '' && '向给对至'.includes(prev),
        });
      }
    }
  }
  marks.sort((a, b) => a.at - b.at);

  const stat = {
    A: { right: 0, duty: 0, exempt: 0 },
    B: { right: 0, duty: 0, exempt: 0 },
  };
  const evidence = { A: [], B: [] };

  const sentenceOf = (pos) => {
    let s = pos, e = pos;
    while (s > 0 && !'。；;\n'.includes(text[s - 1])) s--;
    while (e < text.length && !'。；;\n'.includes(text[e])) e++;
    return text.slice(s, e).trim();
  };

  const attribute = (pos, kind) => {
    let owner = null;
    for (const m of marks) {
      if (m.end > pos) break;
      if (pos - m.end > 40) continue;
      if (m.isObject) continue;
      owner = m;
    }
    if (!owner) return;
    const s = sentenceOf(pos);
    const w = HEAVY_RE.test(s) ? 2 : 1;
    stat[owner.side][kind] += w;
    if (evidence[owner.side].length < 12) {
      if (s && !evidence[owner.side].some(x => x.text === s)) {
        evidence[owner.side].push({ text: s, kind });
      }
    }
  };

  let lastDutyEnd = -99;
  for (const [re, kind] of [[RE_RIGHT, 'right'], [RE_DUTY, 'duty'], [RE_EXEMPT, 'exempt']]) {
    re.lastIndex = 0;
    let m;
    while ((m = re.exec(text))) {
      // 「应当支付」「必须赔偿」是同一个义务谓语的修饰语，不重复计数
      if (kind === 'duty' && m.index - lastDutyEnd <= 4) {
        lastDutyEnd = m.index + m[0].length;
        continue;
      }
      attribute(m.index, kind);
      if (kind === 'duty') lastDutyEnd = m.index + m[0].length;
    }
  }

  // 对甲方而言：义务 + 对方权利 = 不利；权利 + 对方义务 = 有利
  const advA = (stat.A.right + stat.B.duty) - (stat.A.duty + stat.B.right);
  const total = stat.A.right + stat.A.duty + stat.B.right + stat.B.duty || 1;

  // 句级归属是启发式统计：如果双方都数不出任何「权利」，说明这一层的归类基本失效，
  // 此时不给出强弱结论，交由 UI 提示「仅供参考」。
  const rightsTotal = stat.A.right + stat.B.right;
  const reliable = total >= 6 && rightsTotal > 0;

  return { stat, evidence, advA, tilt: advA / total, total, reliable };
}

/* ───────── 3. 不确定表述 ───────── */

const VAGUE_PATTERNS = [
  { re: /另行(协商|商定|约定|确定|通知|补充)(?!.{0,8}(续约|续签|签订))/g, level: 'mid',
    name: '关键事项留给「另行」约定',
    why: '把可执行的内容推给「另行协商」，一旦谈不拢，该条实际上没有约定，争议时无法直接主张。',
    advice: '在本条内写死确定机制：例如「按双方确认的《技术规格书》执行；未能达成一致的，由甲方在 5 个工作日内书面确定，乙方有异议的应在 3 日内提出」。' },
  { re: /(视情况|视实际|必要时|酌情)/g, level: 'mid',
    name: '用「视情况」替代明确标准',
    why: '标准不确定，等于把决定权交给一方，另一方难以举证对方滥用。',
    advice: '改为可验证的客观标准，例如「以第三方检测机构出具的检测报告为准」或「达到 X 标准即视为满足」。' },
  { re: /(尽快|及时|尽早)(?!.{0,6}日内)/g, level: 'low',
    name: '「尽快／及时」缺少具体时限',
    why: '没有天数就没有违约判断的起点，逾期责任无法起算。',
    advice: '改为具体天数，例如「应在收到通知后 3 个工作日内」。' },
  { re: /(若干|适量|少量|大约|左右|上下)/g, level: 'mid',
    name: '数量／金额使用不确定表述',
    why: '标的数量或金额不确定，既无法交付验收，也难以计算违约金基数。',
    advice: '写明准确数字与计量单位，并约定允许的溢短装比例（如「±2% 以内」）。' },
];

/* ───────── 4. 绝对化与免责 ───────── */

const ABSOLUTE_PATTERNS = [
  { re: /(概不负责|不承担任何责任|不承担.{0,6}任何.{0,4}责任|不负任何责任)/g, level: 'high',
    name: '一方完全免除自身责任',
    why: '概括免责条款在造成对方人身损害、或因故意／重大过失造成财产损失时无效（《民法典》第 506 条），写了也不能免责，反而暴露谈判失衡。',
    advice: '删除概括免责，改为限定范围的限责条款，例如「除故意或重大过失外，一方对另一方的赔偿责任以本合同已收／已付款项为限」。',
    basis: [{ law: '中华人民共和国民法典', no: 506 }] },
  { re: /(视为(认可|同意|放弃|接受|无异议))/g, level: 'mid',
    name: '「视为」条款可能让己方在不知情中丧失权利',
    why: '沉默即视为认可，前提是对方已充分、及时地通知；若无通知义务的配套约定，该推定很难对己方生效，却容易在谈判中被对方援引。',
    advice: '补上通知方式与送达地址，并约定「未经书面通知的，不产生视为认可的效果」。' },
  { re: /(任何情况下|一律|无条件|不得以任何理由)/g, level: 'mid',
    name: '绝对化表述，实际难以执行',
    why: '绝对化措辞忽略了不可抗力、对方违约等法定例外，遇到争议时法院通常仍按法定规则调整。',
    advice: '加入法定例外，例如「除不可抗力及对方违约导致的情形外」。' },
];

/* ───────── 5. 悬空交叉引用 ───────── */

function findDanglingRefs(clauses) {
  const existed = new Set();
  clauses.forEach(c => {
    const m = String(c.label).match(/^第([一二三四五六七八九十百零〇\d]+)条/);
    if (m) existed.add(cn2num(m[1]));
  });

  const out = [];
  const re = /(?:见|按照|按|依据|根据|依|符合|适用)(?:本合同|合同)?第([一二三四五六七八九十百零〇\d]+)条/g;
  for (const clause of clauses) {
    re.lastIndex = 0;
    let m;
    while ((m = re.exec(clause.body))) {
      const before = clause.body.slice(Math.max(0, m.index - 14), m.index);
      if (before.includes('《')) continue;          // 引用外部法规，不是内部条款
      const no = cn2num(m[1]);
      if (!Number.isFinite(no)) continue;
      if (existed.has(no)) continue;
      out.push({
        ruleId: 'dangling-ref', level: 'mid', category: '条款结构',
        name: `引用了不存在的条款（第${num2cn(no)}条）`,
        basis: [],
        clauseIndex: clause.index, clauseLabel: clause.title,
        excerpt: m[0],
        why: '合同中找不到被引用的这一条，可能是条款增删后忘了同步修改。指向落空会让该处的权利义务失去依据。',
        advice: '核对条款编号后改为正确的条号；若该条已被删除，应把被引用位置的规则直接写清楚。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      });
    }
  }
  return out;
}

/* ───────── 6. 数字一致性 ───────── */

const numOf = (s) => parseFloat(String(s).replace(/,/g, '')) || 0;

function findNumberIssues(text, clauses) {
  const out = [];
  const clauseAt = (pos) => {
    for (let i = clauses.length - 1; i >= 0; i--) {
      if (pos >= clauses[i].start && pos <= clauses[i].end) return clauses[i];
    }
    return clauses[0];
  };

  // 6.1 单价 × 数量 ≠ 总价
  const unitM = text.match(/单价[^0-9]{0,8}([\d,]+(?:\.\d+)?)\s*元/);
  const qtyM = text.match(/([\d,]+(?:\.\d+)?)\s*(台|件|套|个|只|吨|千克|公斤|米|平方米|批|箱)/);
  const totalM = text.match(/(?:总价|总金额|合同总价款|合计|总计)[^0-9]{0,10}([\d,]+(?:\.\d+)?)\s*元/);
  if (unitM && qtyM && totalM) {
    const unit = numOf(unitM[1]);
    const qty = numOf(qtyM[1]);
    const total = numOf(totalM[1]);
    if (unit > 0 && qty > 0 && total > 0) {
      const calc = unit * qty;
      const diff = Math.abs(calc - total) / total;
      if (diff > 0.01) {
        const pos = text.indexOf(totalM[0]);
        const c = clauseAt(pos);
        out.push({
          ruleId: 'num-total-mismatch', level: 'high', category: '数字一致性',
          name: '单价 × 数量与总价不一致',
          basis: [],
          clauseIndex: c.index, clauseLabel: c.title,
          excerpt: totalM[0],
          why: `按单价 ${unit.toLocaleString('en-US')} 元 × ${qty.toLocaleString('en-US')} = ${calc.toLocaleString('en-US')} 元，与写明总价 ${total.toLocaleString('en-US')} 元相差 ${Math.abs(calc - total).toLocaleString('en-US')} 元（${(diff * 100).toFixed(1)}%）。结算时双方必然各执一词——买方按总价、卖方按明细。`,
          advice: `统一为 ${calc.toLocaleString('en-US')} 元，或补充一句「总价以单价×实际交付数量为准，本条总价仅为预估」。`,
          span: [pos, pos + totalM[0].length],
        });
      }
    }
  }

  // 6.2 付款比例合计异常
  const pctHits = [];
  const pctRe = /(\d+(?:\.\d+)?)\s*%/g;
  let pm;
  while ((pm = pctRe.exec(text))) {
    const before = text.slice(Math.max(0, pm.index - 30), pm.index);
    // 只要和付款有关的语境；但违约金上限、累计不超过、质保金这类不能算进「分期付款比例」
    if (!/支付|付款|预付|尾款|首付|进度款|货款/.test(before)) continue;
    if (/不超过|上限|最高|累计|违约|质保金|保证金|定金/.test(before)) continue;
    pctHits.push({ value: parseFloat(pm[1]), at: pm.index, raw: pm[0] });
  }
  const pctSum = pctHits.reduce((s, p) => s + p.value, 0);
  if (pctHits.length >= 2 && pctSum > 100.5) {
    const first = pctHits[0];
    const c = clauseAt(first.at);
    out.push({
      ruleId: 'num-payment-sum', level: 'mid', category: '数字一致性',
      name: '付款比例合计超过 100%',
      basis: [],
      clauseIndex: c.index, clauseLabel: c.title,
      excerpt: pctHits.map(p => p.raw).join(' + '),
      why: `各期付款比例相加为 ${pctSum.toFixed(1)}%，超出合同总价。多期付款时很可能是某一期的基数写错（比如以「尾款」为基数却写成了总价比例）。`,
      advice: '逐期核对基数，确保所有比例合计恰为 100%；若含质保金，单独列出「质保金 5%，质保期满后支付」。',
      span: [first.at, first.at + first.raw.length],
    });
  } else if (pctHits.length >= 2 && pctSum < 99.5) {
    const first = pctHits[0];
    const c = clauseAt(first.at);
    out.push({
      ruleId: 'num-payment-sum', level: 'low', category: '数字一致性',
      name: '付款比例合计不足 100%',
      basis: [],
      clauseIndex: c.index, clauseLabel: c.title,
      excerpt: pctHits.map(p => p.raw).join(' + '),
      why: `各期付款比例相加仅 ${pctSum.toFixed(1)}%，剩余款项的去向未约定。付款节点若不覆盖全额，容易在尾款、质保金或验收款的归属上产生争议。`,
      advice: '补全付款节点，使各期比例合计为 100%，或明确「剩余 X% 为质保金，质保期满后支付」。',
      span: [first.at, first.at + first.raw.length],
    });
  }

  return out;
}

/* ───────── 6.5 违约金是否对等 ───────── */

function sideBefore(s, at) {
  const seg = s.slice(0, at);
  let bestSide = null, bestAt = -1;
  for (const side of ['A', 'B']) {
    for (const w of PARTY_WORDS[side]) {
      const i = seg.lastIndexOf(w);
      if (i > bestAt) { bestAt = i; bestSide = side; }
    }
  }
  return bestSide;
}

/**
 * 「甲方违约日万分之五、乙方违约日 5%」——单边重罚。
 * 规则库只会说「这条比例太高」，但真正决定谈判筹码的是两边差多少倍。
 */
function findPenaltyAsymmetry(text, clauses) {
  const rates = { A: null, B: null };
  // 逐句扫描，但一句内可能有多处「X方…违约金…Y%」，需要逐个百分比归属到对应的主体
  const sentRe = /[^。；\n]+/g;
  let sm;
  while ((sm = sentRe.exec(text))) {
    const s = sm[0];
    if (!/违约/.test(s)) continue;
    // 提取这句话里所有的百分比（含中文「万分之X」「千分之X」）
    const pctRe = /(\d+(?:\.\d+)?)\s*%|万分之([一二三四五六七八九十百零〇\d.]+)|千分之([一二三四五六七八九十百零〇\d.]+)/g;
    let pm;
    while ((pm = pctRe.exec(s))) {
      let pct, raw;
      if (pm[1]) { pct = parseFloat(pm[1]); raw = pm[0].trim(); }
      else if (pm[2]) { const v = cn2num(pm[2]); pct = Number.isFinite(v) ? v * 0.01 : NaN; raw = pm[0]; }
      else if (pm[3]) { const v = cn2num(pm[3]); pct = Number.isFinite(v) ? v * 0.1 : NaN; raw = pm[0]; }
      else continue;
      if (!Number.isFinite(pct) || pct <= 0) continue;
      const side = sideBefore(s, pm.index);
      if (!side) continue;
      const daily = /每(?:逾期)?[一二三四五六七八九十\d]*\s*(?:日|天)|按日|逐日|每日|日万分|日千分/.test(s);
      const annual = daily ? pct * 365 : pct;
      if (!rates[side] || annual > rates[side].annual) {
        rates[side] = { pct, raw, daily, annual, at: sm.index + pm.index, sent: s.trim() };
      }
    }
  }
  if (!rates.A || !rates.B) {
    // 只有一方约定了违约金，另一方没有 → 违约责任单向
    const single = rates.A || rates.B;
    if (!single) return [];
    const singleSide = rates.A ? '甲方' : '乙方';
    const otherSide = singleSide === '甲方' ? '乙方' : '甲方';
    // 只有出现「违约」且明显只约束一方时才报，避免把「一方无违约情形」误判
    const hasOtherBreach = new RegExp(otherSide + '[^。；\\n]{0,20}违约').test(text);
    if (!hasOtherBreach && !/(双方|任何一方|任一方)[^。；\n]{0,10}违约/.test(text)) {
      return [{
        ruleId: 'penalty-asymmetry', level: 'mid', category: '责任分配',
        name: `违约责任只约定了一方（${singleSide}）`,
        basis: [{ law: '中华人民共和国民法典', no: 585 }],
        clauseIndex: clauses.length ? clauses[0].index : 0,
        clauseLabel: '违约责任',
        excerpt: single.sent.slice(0, 60),
        why: `只约定了${singleSide}违约时的责任，${otherSide}违约时没有对应约束。若${otherSide}不履行，守约方将缺少可直接主张的违约金依据，只能靠法定损害赔偿兜底，举证与计算都更麻烦。`,
        advice: `补上对等条款：「${otherSide}逾期履行／拒绝履行的，按相同标准向${singleSide}支付违约金」，让双方违约责任对称。`,
        span: [single.at, single.at + single.raw.length],
      }];
    }
    return [];
  }

  const hi = rates.A.annual >= rates.B.annual ? rates.A : rates.B;
  const lo = hi === rates.A ? rates.B : rates.A;
  const hiSide = hi === rates.A ? '甲方' : '乙方';
  const loSide = hiSide === '甲方' ? '乙方' : '甲方';
  const ratio = hi.annual / lo.annual;
  if (ratio < 3) return [];

  const fmt = (x) => `${x.raw}${x.daily ? '／日' : ''}`;
  const hit = clauses.find(c => lo.at >= c.start && lo.at < c.end) || clauses[0];
  return [{
    ruleId: 'penalty-asymmetry',
    level: ratio >= 10 ? 'high' : 'mid',
    category: '责任分配',
    name: `违约金责任不对等（相差约 ${ratio.toFixed(0)} 倍）`,
    basis: [{ law: '中华人民共和国民法典', no: 585 }],
    clauseIndex: hit ? hit.index : 0,
    clauseLabel: hit ? hit.title : '违约责任',
    excerpt: lo.sent.slice(0, 60),
    why: `${hiSide}一侧按 ${fmt(hi)} 计违约金，${loSide}一侧只有 ${fmt(lo)}，折算后相差约 ${ratio.toFixed(0)} 倍。单边重罚不当然无效，但一旦涉诉，法院会以实际损失为基准整体调整（《民法典》第 585 条），过高的部分拿不到；更现实的问题是，这种明显失衡的安排会让对方在谈判中要求对等，最终仍要回到同一标准。`,
    advice: `把两侧改成同一计算标准：按日万分之五、累计不超过合同总价款的 20%，并保留「违约金不足以弥补损失的，就差额部分另行赔偿」。`,
    span: [lo.at, lo.at + lo.raw.length],
  }];
}

/* ───────── 7. 主体称谓混用 ───────── */

function findPartyAliasIssues(text) {
  const roleOf = {};
  const re = /(甲方|乙方)\s*[（(]([^）)]{1,12})[）)]/g;
  let m;
  while ((m = re.exec(text))) {
    const alias = m[2].trim();
    if (!/方$|人$|单位$|公司$|者$|商$|户$/.test(alias)) continue;
    roleOf[m[1]] = alias;
  }
  const pairs = Object.entries(roleOf);

  for (const [main, alias] of pairs) {
    const mainCount = (text.match(new RegExp(main, 'g')) || []).length;
    const aliasCount = (text.match(new RegExp(alias, 'g')) || []).length;
    // 判定混用：本名与别名都多次出现；或「本名只在首部声明处出现 1 次、正文全用别名」这类明显混用
    const declaredOnly = mainCount === 1 && aliasCount >= 2;
    if ((mainCount >= 2 && aliasCount >= 2) || declaredOnly) {
      const pos = text.indexOf(alias);
      return [{
        ruleId: 'party-alias', level: 'low', category: '条款结构',
        name: `主体称谓不统一（${main}／${alias}混用）`,
        basis: [],
        clauseIndex: 0, clauseLabel: '全文',
        excerpt: `${main} 出现 ${mainCount} 次，${alias} 出现 ${aliasCount} 次`,
        why: '同一当事人在文中用两种称呼，一旦涉及「由买方负责」这类条款，对方可以主张指的是第三方或另有所指。',
        advice: `统一为一种称谓，或在首部加一句「${alias}即${main}，二者指同一主体」。`,
        span: [pos, pos + alias.length],
      }];
    }
  }
  return [];
}

/* ───────── 8. 条款重复 ───────── */

function findDuplicateClauses(clauses) {
  const out = [];
  for (let i = 0; i < clauses.length; i++) {
    for (let j = i + 1; j < clauses.length; j++) {
      const a = clauses[i], b = clauses[j];
      if (countChars(a.body) < 30 || countChars(b.body) < 30) continue;
      const sim = similarity(a.body, b.body);
      if (sim >= 0.78) {
        out.push({
          ruleId: 'dup-clause', level: 'mid', category: '条款结构',
          name: '两条内容高度重复',
          basis: [],
          clauseIndex: b.index, clauseLabel: b.title,
          excerpt: b.body.slice(0, 60).replace(/\n/g, ' ') + '…',
          why: `与「${a.title}」的文本重合度达 ${(sim * 100).toFixed(0)}%。重复约定在两处措辞不完全相同时，冲突时无法判断以哪条为准。`,
          advice: '保留其中一条并删除另一条；若两处规则确实不同，应合并为一条并写明适用顺序。',
          span: [b.start, Math.min(b.start + 40, b.end)],
        });
      }
    }
  }
  return out.slice(0, 3);
}

/* ───────── 汇总 ───────── */

function analyzeSemantics(text, clauses, type, stance) {
  const findings = [];
  const push = (f) => { if (f) findings.push(f); };

  // 3 / 4：逐条扫表述模式
  for (const clause of clauses) {
    for (const [group, patterns] of [['vague', VAGUE_PATTERNS], ['abs', ABSOLUTE_PATTERNS]]) {
      patterns.forEach((p, idx) => {
        p.re.lastIndex = 0;
        const m = p.re.exec(clause.body);
        if (!m) return;
        push({
          ruleId: `${group}-${idx + 1}`,
          level: p.level,
          category: group === 'vague' ? '表述确定性' : '责任分配',
          name: p.name,
          basis: p.basis || [],
          clauseIndex: clause.index,
          clauseLabel: clause.title,
          excerpt: m[0],
          why: p.why,
          advice: p.advice,
          span: [clause.start + m.index, clause.start + m.index + m[0].length],
        });
      });
    }
  }

  // 5 / 6 / 7 / 8
  findings.push(...findDanglingRefs(clauses));
  findings.push(...findNumberIssues(text, clauses));
  findings.push(...findPenaltyAsymmetry(text, clauses));
  findings.push(...findPartyAliasIssues(text));
  findings.push(...findDuplicateClauses(clauses));

  // 功能归类 + 同类条款重复出现
  const roles = clauses.map(classifyClause);
  const roleCount = {};
  clauses.forEach((c, i) => {
    if (roles[i].key === 'other') return;
    roleCount[roles[i].key] = roleCount[roles[i].key] || [];
    roleCount[roles[i].key].push(c);
  });
  for (const [key, list] of Object.entries(roleCount)) {
    if (list.length < 3) continue;
    if (['parties', 'other'].includes(key)) continue;
    const name = CLAUSE_ROLES.find(r => r.key === key).name;
    const c = list[1];
    push({
      ruleId: `role-dup-${key}`, level: 'low', category: '条款结构',
      name: `「${name}」出现 ${list.length} 次`,
      basis: [],
      clauseIndex: c.index, clauseLabel: c.title,
      excerpt: `${list.map(x => x.label).join('、')}`,
      why: '同类内容分散在多条，容易彼此冲突或形成「特别约定优先」的争议。',
      advice: '合并到同一条并按款分列，或明确注明「本条与第 X 条不一致时以本条为准」。',
      span: [c.start, Math.min(c.start + 30, c.end)],
    });
  }

  const balance = analyzeBalance(text);
  return { findings, balance, roles };
}
