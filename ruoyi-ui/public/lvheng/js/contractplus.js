/* ══════════════════════════════════════════════════════════
   contractplus.js — 合同审查增强层（数据与规则）
   依赖 rules.js（REVIEW_RULES / REQUIRED_CLAUSES / MFL / LCL），
   本文件只提供数据与纯函数，不碰 DOM：
     A. TRIAGE         命中项分档（必须改 / 争取改 / 可接受）+ 让步策略
     B. auditNumbers   金额、比例、日期、期限的一致性校验
     C. TYPE_RULES     六类合同专属规则（并入 REVIEW_RULES）
     D. SENSITIVE_RULES 敏感条款清单（并入 REVIEW_RULES）
     E. CLAUSE_LIBRARY 常见条款的可粘贴文本（甲方 / 乙方 / 通用）
     F. fillClauseFor  按必备条款 key 补写一条条款
     G. scaffoldFor    六类合同的标准条款骨架（用于模板比对）
     H. extractMilestones 从合同中抽取交付/验收/付款/质保/期限节点
   ══════════════════════════════════════════════════════════ */

/* rules.js 的常量在浏览器里同处一个全局词法作用域；单独加载时用兜底值 */
const LAW_MFL = (typeof MFL === 'undefined') ? '中华人民共和国民法典' : MFL;
const LAW_LCL = (typeof LCL === 'undefined') ? '中华人民共和国劳动合同法' : LCL;

/* ─────────────────────────────────────────────
   A. 谈判分档：这一条「必须改」还是「可以拿来交换」
   bucket: must 必须改 / nego 争取改 / accept 可接受
   nego:   给律师的让步策略——能退到哪里、退的话换什么
   ───────────────────────────────────────────── */

const TRIAGE = {
  /* ── 既有 21 条 ── */
  'penalty-rate': { bucket: 'must', nego: '违约金比例是硬约束：日万分之五封顶、总额不超过合同价 20%。对方坚持高比例时，用「封顶条款 + 5 日宽限期」换取比例下调。' },
  'deposit-cap': { bucket: 'must', nego: '超过 20% 的部分改为「预付款」，定金比例本身不再谈；可让对方以「签约即退部分定金」作为签约条件。' },
  'deposit-plus-penalty': { bucket: 'nego', nego: '「定金与违约金择一」必须写清，但可让步为「定金罚则优先，不足以弥补损失的部分另行赔偿」。' },
  'dispute-conflict': { bucket: 'must', nego: '诉讼与仲裁必须二选一。若对方坚持仲裁，可用「仲裁机构设在我方所在地」作为交换条件。' },
  'unfair-terms': { bucket: 'must', nego: '单方解释权、概不退换必须删除；可退让为「双方按合同目的协商解释」，并在免责范围上让对方收窄。' },
  'unilateral-change': { bucket: 'must', nego: '单方变更权必须绑定客观触发条件；可让步到「每年一次调整、幅度不超过 5%，且提前 30 日书面通知」。' },
  'unilateral-terminate': { bucket: 'nego', nego: '可接受有通知期的单方解除，但通知期要拉到 60 日，并约定对已投入成本的补偿。' },
  'blank-fields': { bucket: 'must', nego: '空白项签署前必须填实或划线注销，没有谈判空间；不能确定的先出「待确认清单」附在合同后。' },
  'acceptance-short': { bucket: 'nego', nego: '验收期从 3 日谈到 15 个工作日；退让时换取「隐蔽瑕疵不受验收期限限制」。' },
  'acceptance-unilateral': { bucket: 'nego', nego: '可接受第三方检测，检测费分担可让到「责任方承担、责任不明各半」。' },
  'damages-unlimited': { bucket: 'must', nego: '直接损失全赔可以接受，但必须加「赔偿总额以合同价款为限」；可退到「2 倍价款封顶，故意与重大过失除外」。' },
  'prepay-high': { bucket: 'nego', nego: '预付从 60% 压到 30% 是主目标；对方坚持时，换「预付款开同等金额保函」或折价 2%。' },
  'noncompete': { bucket: 'must', nego: '补偿标准可以谈（月均工资 20%–30%），但「必须支付补偿」不能删；范围可让到「同类业务 + 省内」。' },
  'probation': { bucket: 'must', nego: '试用期上限是法定红线，不能超；可加「表现优异可提前转正」作为对方接受的台阶。' },
  'nda-oneway': { bucket: 'accept', nego: '单向保密可以接受；顺手加一条「已公开、合法取得、依法披露」的例外即可。' },
  'nda-forever': { bucket: 'accept', nego: '接受「至信息公开为止」，可交换「一般经营信息保密 3 年」的明确期限。' },
  'venue': { bucket: 'nego', nego: '不必死守本方所在地，退到「被告住所地」或「合同履行地」都是可交代的结果。' },
  'auto-renew': { bucket: 'accept', nego: '接受自动续约，但把不续约通知期从 30 日改到 60 日，并限定续展不超过两次。' },
  'ip-ownership': { bucket: 'nego', nego: '成果归我方是核心诉求，可让「对方保留背景知识产权 + 我方免费许可使用」。' },
  'joint-liability': { bucket: 'must', nego: '连带责任必须限定在「因己方过错造成」的范围，不接受无限连带。' },
  'amount-uppercase': { bucket: 'accept', nego: '补一个大写金额而已，零谈判成本，直接改。' },

  /* ── C. 类型专属规则 ── */
  'type-sale-01': { bucket: 'nego', nego: '验收期给到 15 个工作日；退让时换「隐蔽瑕疵不受验收期限限制」。' },
  'type-sale-02': { bucket: 'accept', nego: '风险随交付转移是法定默认规则，可以接受；只需把交付地点与签收方式写清楚。' },
  'type-sale-03': { bucket: 'nego', nego: '所有权保留可以接受，但要加「登记 + 取回程序」；可退到「保留至付清 90% 价款」。' },
  'type-sale-04': { bucket: 'nego', nego: '异议期与质保期分开写：异议期 15 日、质保 12 个月，两者可以各让一步。' },
  'type-lease-01': { bucket: 'must', nego: '押金退还条件必须写死（扣减项 + 退还期限）；可让「退还需扣除未结水电与损坏赔偿」。' },
  'type-lease-02': { bucket: 'nego', nego: '转租须书面同意可以接受，交换「出租方不得无理拒绝」。' },
  'type-lease-03': { bucket: 'nego', nego: '装修添附归出租方可以接受，但要求「折价补偿」或「租期届满可拆除」。' },
  'type-service-01': { bucket: 'must', nego: '验收标准必须可量化；退让为「以双方签字确认的验收清单为准」。' },
  'type-service-02': { bucket: 'nego', nego: '付款跟着节点走：可让 20% 节点款延到验收合格后支付。' },
  'type-service-03': { bucket: 'nego', nego: '成果归委托方是行规，可让「受托方保留通用工具、方法与背景技术」。' },
  'type-labor-01': { bucket: 'must', nego: '试用期只能约定一次，这是法定要求；可把期限本身缩短到 1 个月作为让步。' },
  'type-labor-02': { bucket: 'nego', nego: '加班口径按法定；可让「调休优先、当季结清」，但加班费基数不能低于最低工资。' },
  'type-labor-03': { bucket: 'must', nego: '解除条件不得突破法定情形；可让「增加协商解除 + 经济补偿」的出口。' },
  'type-loan-01': { bucket: 'must', nego: '利率上限是法定红线；可退到「LPR 四倍以内」，但不能接受超限表述。' },
  'type-loan-02': { bucket: 'must', nego: '砍头息必须删；可交换「利息按月后付、到期随本一次结清」。' },
  'type-loan-03': { bucket: 'nego', nego: '提前还款补偿可以接受，但上限压到 1 个月利息；复利原则不接受。' },
  'type-general-01': { bucket: 'nego', nego: '生效条件写清楚即可，可让「双方签字或盖章之日起生效」。' },
  'type-general-02': { bucket: 'accept', nego: '附件效力顺手补一句「附件与正文同等效力」，不必交换条件。' },

  /* ── D. 敏感条款 ── */
  'sens-unlimited-liability': { bucket: 'must', nego: '责任上限是底线；可让「故意或重大过失造成的损失不受上限限制」。' },
  'sens-anytime-terminate': { bucket: 'must', nego: '任意解除权必须删，或加「提前 60 日通知 + 补偿已投入成本」。' },
  'sens-price-adjust': { bucket: 'nego', nego: '调价机制可以保留，但绑定公开指数并设 5% 年度上限。' },
  'sens-waive-defense': { bucket: 'must', nego: '放弃抗辩权、抵销权不接受；可让「抵销仅限已到期且无争议的债权」。' },
  'sens-exclusive': { bucket: 'nego', nego: '独家可以接受，但必须配「最低采购量 + 期限 + 未达标自动解除」，否则改非独家。' },
  'sens-noncompete-wide': { bucket: 'must', nego: '地域与期限必须限缩；可让「离职后 2 年、省内、同类业务」。' },
  'sens-penalty-punitive': { bucket: 'must', nego: '违约金必须保留司法酌减空间；可让「累计不超过合同价 30%」。' },
  'sens-ip-free-transfer': { bucket: 'nego', nego: '无偿转让只限「本项目成果」；背景知识产权与通用组件必须保留。' },
};

const BUCKET_META = {
  must: { text: '必须改', hint: '不改会有法律效力或重大商业风险，谈判优先级最高' },
  nego: { text: '争取改', hint: '可以让，但要让对方拿等价条件来换' },
  accept: { text: '可接受', hint: '知情即可，不必消耗谈判筹码' },
};

/** 命中项 → 分档 + 让步策略；表里没有的按级别兜底 */
function triageOf(finding) {
  const f = finding || {};
  const id = f.ruleId || f.id || '';
  const hit = TRIAGE[id];
  if (hit) return { bucket: hit.bucket, nego: hit.nego };

  const bucket = f.level === 'high' ? 'must' : (f.level === 'low' ? 'accept' : 'nego');
  const nego = bucket === 'must'
    ? '属于高风险项，原则上不接受原样保留；确需让步时，应换取对方在价款、期限或责任上限上的实质对价。'
    : bucket === 'nego'
      ? '可以作为谈判筹码：先按建议表述提出，对方坚持时再逐步退让，每次退让都要换回一个条件。'
      : '知情即可，不必为此消耗谈判资源；对方若主动调整，顺势接受。';
  return { bucket: bucket, nego: nego };
}

/* ─────────────────────────────────────────────
   B. 数字与日期一致性校验
   原则：抽不到就跳过，宁可少报也不制造噪音
   ───────────────────────────────────────────── */

/** 中文数字（含大写）转阿拉伯数字：零一二三…十百千万亿、壹贰叁…拾佰仟 */
function cnNum(s) {
  if (s == null) return NaN;
  const str = String(s).replace(/[整正]/g, '').trim();
  if (!str) return NaN;
  if (/^\d+(?:\.\d+)?$/.test(str)) return parseFloat(str);

  const D = {
    零: 0, 〇: 0, 一: 1, 壹: 1, 二: 2, 贰: 2, 两: 2, 三: 3, 叁: 3, 四: 4, 肆: 4,
    五: 5, 伍: 5, 六: 6, 陆: 6, 七: 7, 柒: 7, 八: 8, 捌: 8, 九: 9, 玖: 9,
  };
  const U = { 十: 10, 拾: 10, 百: 100, 佰: 100, 千: 1000, 仟: 1000 };
  let total = 0;
  let section = 0;
  let num = 0;
  let seen = false;

  for (const ch of str) {
    if (ch in D) {
      num = D[ch];
      seen = true;
    } else if (ch in U) {
      section += (num || 1) * U[ch];
      num = 0;
      seen = true;
    } else if (ch === '万') {
      total += (section + num) * 10000;
      section = 0;
      num = 0;
      seen = true;
    } else if (ch === '亿') {
      total = (total + section + num) * 100000000;
      section = 0;
      num = 0;
      seen = true;
    }
  }
  return seen ? total + section + num : NaN;
}

/** 阿拉伯数字串（含千分位）→ 数字 */
function _cpNormalizeNum(s) {
  const v = parseFloat(String(s).replace(/[,，\s]/g, ''));
  return Number.isFinite(v) ? v : null;
}

/** 单位换算：万元 / 万 → ×10000 */
function _cpUnitMul(unit) {
  return (unit === '万元' || unit === '万') ? 10000 : 1;
}

/** 按句号/分号/换行切句，保留原文下标 */
function _cpSentences(text) {
  const out = [];
  const re = /[^。；\n]+/g;
  let m;
  while ((m = re.exec(text))) out.push({ text: m[0], index: m.index });
  return out;
}

/** 抽取全部「绝对日期」（2025-06-30 / 2025年6月30日 / 2025/6/30） */
function _cpDates(text) {
  const re = /(\d{4})\s*[年\/\-.]\s*(\d{1,2})\s*[月\/\-.]\s*(\d{1,2})\s*日?/g;
  const out = [];
  let m;
  while ((m = re.exec(text))) {
    const y = parseInt(m[1], 10);
    const mo = parseInt(m[2], 10);
    const d = parseInt(m[3], 10);
    if (mo < 1 || mo > 12 || d < 1 || d > 31) continue;
    out.push({ index: m.index, end: m.index + m[0].length, y: y, mo: mo, d: d, raw: m[0] });
  }
  return out;
}

/** 日期 → 可比较的整数 YYYYMMDD */
function _cpDateNum(d) {
  return d.y * 10000 + d.mo * 100 + d.d;
}

/** 在某个关键词附近找日期：优先关键词之后 afterLen 字内，其次之前 12 字内 */
function _cpRoleDate(text, dates, kwRe, afterLen) {
  const re = new RegExp(kwRe, 'g');
  let km;
  while ((km = re.exec(text))) {
    if (!km[0]) { re.lastIndex++; continue; }
    const at = km.index + km[0].length;
    for (let k = 0; k < dates.length; k++) {
      const dt = dates[k];
      if (dt.index >= at && dt.index - at <= afterLen) return dt;
      if (dt.end <= km.index && km.index - dt.end <= 12) return dt;
    }
  }
  return null;
}

/** 取一段原文作为摘录 */
function _cpExcerpt(text, from, to) {
  const a = Math.max(0, from - 6);
  const b = Math.min(text.length, to + 10);
  return text.slice(a, b).replace(/\s+/g, ' ').trim().slice(0, 160);
}

/** 数字 / 日期一致性校验，返回与规则命中同形的数组 */
function auditNumbers(text) {
  const out = [];
  const src = String(text == null ? '' : text);
  if (!src.trim()) return out;

  const seen = new Set();
  const push = (id, level, name, excerpt, why, advice, span) => {
    const ex = String(excerpt || '').trim().slice(0, 160);
    const key = id + '|' + ex;
    if (seen.has(key)) return;
    seen.add(key);
    out.push({
      id: id, level: level, name: name, excerpt: ex, why: why, advice: advice,
      span: span || [0, 0],
    });
  };

  /* ① 大写金额与小写金额不一致 */
  const UPPER = '[零〇一二三四五六七八九十百千万亿壹贰叁肆伍陆柒捌玖拾佰仟两]';
  const reUpper = new RegExp(
    '(\\d[\\d,，]*(?:\\.\\d+)?)\\s*(万元|万|元)[^。；\\n]{0,24}?大写\\s*[：:]?\\s*(?:人民币)?\\s*(' + UPPER + '{1,24})', 'g');
  let m;
  while ((m = reUpper.exec(src))) {
    const low = _cpNormalizeNum(m[1]) * _cpUnitMul(m[2]);
    const up = cnNum(m[3]);
    if (low == null || !Number.isFinite(up)) continue;
    if (Math.abs(up - low) > 1) {
      push('num-case-amount', 'high', '大写金额与小写金额不一致',
        m[0],
        '大小写金额对不上，是最容易被对方抓住的形式瑕疵：争议时一方主张按大写、一方主张按小写，还得先打一场「合同解释」的官司。若被认定为笔误，实际金额可能按不利于起草方的一方解释（《民法典》第 498 条）。',
        `两处金额必须统一。建议以「人民币 ${low.toLocaleString('zh-CN')} 元（大写：${m[3]}${up !== low ? '……' : ''}）」的形式重写，并加一句「大小写不一致时以大写为准」。`,
        [m.index, m.index + m[0].length]);
    }
  }

  /* ② 单价 × 数量 ≠ 总价（同一句内同时抽到三个数） */
  for (const s of _cpSentences(src)) {
    const t = s.text;
    const uM = /单价[^。；\n]{0,12}?(\d[\d,，]*(?:\.\d+)?)\s*元/.exec(t);
    const totalM = /(?:总价|价款合计|合计金额|合同总价|总金额)[^。；\n]{0,12}?(\d[\d,，]*(?:\.\d+)?)\s*元/.exec(t);
    if (!uM || !totalM) continue;
    const qM = /数量[^。；\n]{0,10}?(\d[\d,，]*(?:\.\d+)?)\s*(?:台|件|套|吨|个|只|箱|批|份|米|平方米|张|块|辆|条)/
      .exec(t)
      || /(\d[\d,，]*(?:\.\d+)?)\s*(?:台|件|套|吨|个|只|箱|批|份|米|平方米|张|块|辆|条)/.exec(t);
    if (!qM) continue;
    const qty = _cpNormalizeNum(qM[1]);
    const unit = _cpNormalizeNum(uM[1]);
    const total = _cpNormalizeNum(totalM[1]);
    if (!qty || !unit || !total) continue;
    if (total === unit) continue;
    const calc = qty * unit;
    if (Math.abs(calc - total) > 1) {
      push('num-unit-price', 'high', '单价 × 数量与总价对不上',
        t.slice(Math.max(0, qM.index - 4), Math.min(t.length, totalM.index + totalM[0].length)),
        `按单价 ${unit} × 数量 ${qty} 计算应为 ${calc}，合同却写总价 ${total}。金额条款前后矛盾，履行时究竟按单价结算还是按总价结算会直接引发争议；若一方已按低价付款，另一方还可能主张显失公平。`,
        '三处数字统一：要么改总价、要么改单价，并在价款条款中写明「总价以单价 × 实际交付数量结算，不一致时以单价为准」。',
        [s.index + qM.index, s.index + totalM.index + totalM[0].length]);
    }
  }

  /* ③ 付款比例合计 ≠ 100% */
  for (const s of _cpSentences(src)) {
    const t = s.text;
    if (!/(付款|支付|预付|首付|尾款|余款|验收|发货|签订)/.test(t)) continue;
    if (/(违约金|定金|利率|年化|税|服务费比例)/.test(t)) continue;
    const vals = [];
    const re = /(\d+(?:\.\d+)?)\s*%/g;
    let pm;
    while ((pm = re.exec(t))) vals.push({ v: parseFloat(pm[1]), index: pm.index });
    if (vals.length < 2) continue;
    const sum = vals.reduce((acc, x) => acc + x.v, 0);
    if (sum > 100.5 && sum < 160) {
      push('num-pay-ratio', 'mid', `付款比例合计为 ${sum}%，超过 100%`,
        t.trim().slice(0, 160),
        '各期付款比例加起来超过 100%，等于约定超付。履行中付款方按哪一期付款都会与另一期冲突，收款方则可能主张按对其有利的排列组合收款，最终要么多付、要么陷入对账僵局。',
        '把各期比例重算为 100%（如 30% + 60% + 10%），并写明「各期付款比例合计为合同总价款的 100%，累计支付不超过合同总价款」。',
        [s.index, s.index + t.length]);
    } else if (sum < 99.5 && sum > 50) {
      push('num-pay-ratio', 'low', `付款比例合计为 ${sum}%，不足 100%`,
        t.trim().slice(0, 160),
        '各期比例合计不足 100%，剩余款项没有对应付款节点，实践中容易被解释为「尾款待定」，也可能被对方主张无需支付。',
        '补齐剩余比例并明确对应节点（如「剩余 10% 作为质保金，质保期满后支付」）。',
        [s.index, s.index + t.length]);
    }
  }

  /* ④ 日期顺序颠倒 */
  const dates = _cpDates(src);
  if (dates.length >= 2) {
    const sign = _cpRoleDate(src, dates, '(?:签订|签署)(?:日期|时间|之日|日)?', 16);
    const deliver = _cpRoleDate(src, dates, '(?:交付|交货|供货|发货|履行期限|履行时间)', 20);
    const accept = _cpRoleDate(src, dates, '验收', 20);
    const wEnd = _cpRoleDate(src, dates, '(?:质保|保修|缺陷责任期)[^。；\\n]{0,10}?(?:至|到)', 6);

    if (sign && deliver && _cpDateNum(deliver) < _cpDateNum(sign)) {
      push('num-date-order', 'high', '履行/交付日期早于签订日',
        _cpExcerpt(src, Math.min(sign.index, deliver.index), Math.max(sign.end, deliver.end)),
        '合同还没签，交付义务就已经到期。这种写法要么是笔误，要么意味着签约前已实际发货，一旦发生纠纷，逾期起算点、风险转移时点都会变成糊涂账。',
        '核对真实签约与交付时间：签约日之后的日期才写入合同；如系倒签，应另附《确认书》说明实际履行时间。',
        [Math.min(sign.index, deliver.index), Math.max(sign.end, deliver.end)]);
    }

    for (let k = 0; k + 1 < dates.length; k++) {
      const between = src.slice(dates[k].end, dates[k + 1].index);
      if (between.length > 8 || !/(至|到|~|～|—|－|-)/.test(between)) continue;
      if (_cpDateNum(dates[k + 1]) < _cpDateNum(dates[k])) {
        push('num-date-order', 'mid', '期限结束日早于开始日',
          _cpExcerpt(src, dates[k].index, dates[k + 1].end),
          '期间写成「自 X 至 Y」但终点早于起点，属于期间约定不能。合同期限、质保期、服务期一旦这样写，起算与届满都无法确定。',
          '调换两个日期，或改写为「自 X 起 N 个月」，避免口头推算。',
          [dates[k].index, dates[k + 1].end]);
      }
    }

    if (accept && wEnd && _cpDateNum(wEnd) < _cpDateNum(accept)) {
      push('num-date-order', 'mid', '质保期终点早于验收日',
        _cpExcerpt(src, Math.min(accept.index, wEnd.index), Math.max(accept.end, wEnd.end)),
        '质保期在验收之前就已届满，等于没有质保。验收合格后的质量问题将失去合同依据，只能退回法定质量责任，举证与追责都更困难。',
        '质保期应自「验收合格之日」起算，并写明「质保期自验收合格之日起 12 个月」。',
        [Math.min(accept.index, wEnd.index), Math.max(accept.end, wEnd.end)]);
    }
  }

  /* ⑤ 「日万分之 X」与「年化 X%」互相矛盾 */
  const cnDaily = /日\s*万分之\s*([零〇一二三四五六七八九十两]+)/.exec(src);
  const numDaily = /日\s*万分之\s*(\d+(?:\.\d+)?)/.exec(src);
  const dailyRaw = cnDaily ? cnNum(cnDaily[1]) : (numDaily ? parseFloat(numDaily[1]) : NaN);
  const annual = /(?:年化|年利率|年利息|年息)[^。；\n]{0,10}?(\d+(?:\.\d+)?)\s*%/.exec(src)
    || /(\d+(?:\.\d+)?)\s*%\s*(?:的)?年(?:化|利率)/.exec(src);
  if (Number.isFinite(dailyRaw) && annual) {
    const dailyPct = dailyRaw / 100;          // 万分之五 = 0.05%
    const annualCalc = dailyPct * 365;
    const stated = parseFloat(annual[1]);
    if (stated > 0 && Math.abs(annualCalc - stated) / stated > 0.2) {
      const m2 = cnDaily || numDaily;
      push('num-daily-annual', 'mid', '日万分之违约金与年化利率对不上',
        _cpExcerpt(src, m2.index, annual.index + annual[0].length),
        `按日万分之 ${dailyRaw} 折算，年化约 ${annualCalc.toFixed(2)}%，但文中又写年化 ${stated}%，两种口径自相矛盾。主张违约金时对方必然按对自己有利的口径解释，法院也可能据此认定约定不明而按实际损失调整。`,
        `统一为一种表述：要么只写「日万分之 ${dailyRaw}（年化约 ${annualCalc.toFixed(2)}%）」，要么只写年化利率，并注明「按 365 日折算」。`,
        [Math.min(m2.index, annual.index), Math.max(m2.index + m2[0].length, annual.index + annual[0].length)]);
    }
  }

  /* ⑥ 同一金额在文中前后不一致（各出现 ≥1 次且相差 > 1%） */
  const amtRe = /(?:合同总?价[款格]?|合同总金额|总金额|总价款|价款总额)[^。；\n]{0,10}?(\d[\d,，]*(?:\.\d+)?)\s*(万元|万|元)/g;
  const amts = [];
  while ((m = amtRe.exec(src))) {
    const v = _cpNormalizeNum(m[1]) * _cpUnitMul(m[2]);
    if (v > 0) amts.push({ v: v, m: m });
  }
  if (amts.length >= 2) {
    let max = amts[0];
    let min = amts[0];
    for (const a of amts) {
      if (a.v > max.v) max = a;
      if (a.v < min.v) min = a;
    }
    if (max.v !== min.v && (max.v - min.v) / max.v > 0.01) {
      push('num-inconsistent', 'high', '合同金额前后不一致',
        _cpExcerpt(src, min.m.index, max.m.index + max.m[0].length),
        `同一份合同出现两个总价（${min.v} 与 ${max.v}），相差超过 1%。这通常来自反复修改却没同步全文，签署后双方各引一处，付款、开票、违约金基数都会打架。`,
        '逐处核对并统一金额；如确有两份标的不同的合同，应拆成两份文件，不要在正文里出现两个总价。',
        [min.m.index, max.m.index + max.m[0].length]);
    }
  }

  /* ⑦ 百分比写法混用且数值不一致（同一句内「30%」与「百分之三十」并存） */
  for (const s of _cpSentences(src)) {
    const t = s.text;
    const ar = [];
    const cn = [];
    const reA = /(\d+(?:\.\d+)?)\s*%/g;
    const reC = /百分之\s*([零〇一二三四五六七八九十百两]+)/g;
    let am;
    while ((am = reA.exec(t))) ar.push(parseFloat(am[1]));
    while ((am = reC.exec(t))) {
      const v = cnNum(am[1]);
      if (Number.isFinite(v)) cn.push(v);
    }
    if (!ar.length || !cn.length) continue;
    const diff = ar.length !== cn.length || ar.some((v) => !cn.some((c) => Math.abs(c - v) < 0.01));
    if (diff) {
      push('num-percent-style', 'low', '百分比写法混用，数值可能不一致',
        t.trim().slice(0, 160),
        '同一句话里既有「%」又有「百分之……」，两种写法通常来自拼接不同版本的条款。若数值也不对应，履行时按哪一个都可能被对方反驳。',
        '统一为一种写法（建议全用阿拉伯数字 %），并逐一核对数值。',
        [s.index, s.index + t.length]);
    }
  }

  /* ⑧ 期限表述冲突（「30 日内」与「一个月内」指向同一义务且口径不同） */
  for (const s of _cpSentences(src)) {
    const t = s.text;
    const dM = /(\d+)\s*(?:日|天)(?:内|以内)/.exec(t);
    const mM = /([一二三四五六七八九十两\d]+)\s*(?:个)?月(?:内|以内)/.exec(t);
    if (!dM || !mM) continue;
    const days = parseInt(dM[1], 10);
    const months = cnNum(mM[1]);
    if (!Number.isFinite(months)) continue;
    if (Math.abs(days - months * 30) > 2) {
      push('num-term-conflict', 'mid', '同一义务的期限口径不一致',
        t.trim().slice(0, 160),
        `同一句话里出现「${days} 日内」与「${mM[0]}」，两者不是同一口径（一个月按 30 日计为 ${months * 30} 日）。期限起算与届满会因适用哪一句而不同，逾期责任随之变化。`,
        '统一为「日」或统一为「月」，并写明起算点（如「自验收合格之日起 30 日内」）。',
        [s.index, s.index + t.length]);
    }
  }

  /* ⑨ 币种 / 单位缺失 */
  const hasAmount = /\d[\d,，]*\s*元/.test(src);
  const hasCurrency = /(人民币|RMB|CNY|美元|欧元|港币|港元|日元|英镑|USD|EUR|HKD|JPY|GBP)/.test(src);
  if (hasAmount && !hasCurrency) {
    const am = /\d[\d,，]*\s*元/.exec(src);
    push('num-currency-missing', 'low', '出现了「元」但未写明币种',
      am[0],
      '只写「元」，在跨境或涉外交易中可能被解释为美元、港币或其他货币，金额差异巨大；即便国内交易，也建议明确为人民币，避免开票与结算争议。',
      '在金额首次出现处写明「人民币」，并在价款条款中加一句「本合同所有金额均以人民币计价与支付」。',
      [am.index, am.index + am[0].length]);
  }
  const bareRe = /(?:价款|金额|总价|单价|报酬|服务费)[^。；\n]{0,8}?(\d[\d,，]{2,})(?![0-9,，])(?!\s*(?:元|万元|%|年|月|日|个|台|件|吨|套|份|只|箱|批))/g;
  let bare;
  let bareCount = 0;
  while ((bare = bareRe.exec(src)) && bareCount < 3) {
    // 数字前面还必须是非数字/非千分位，避免从一长串数字中间切开
    const numStart = bare.index + bare[0].lastIndexOf(bare[1]);
    const prevCh = numStart > 0 ? src.charAt(numStart - 1) : '';
    if (/[0-9,，]/.test(prevCh)) continue;
    bareCount++;
    push('num-unit-missing', 'low', '金额缺少计量单位',
      _cpExcerpt(src, bare.index, bare.index + bare[0].length),
      '金额后面没有跟「元 / 万元」，到底是单价、总价还是百分比的基数无法确定。合同解释时只能结合上下文推断，容易得出对起草方不利的结论。',
      '金额一律写明币种与单位，例如「人民币 600,000 元」；涉及单价的再注明「含税 / 不含税」。',
      [bare.index, bare.index + bare[0].length]);
  }

  /* ⑩ 违约金日利率口径前后不一致（如对甲方「每逾期一日 5%」、对乙方「日万分之五」） */
  const dailyRates = [];
  const pctDaily = /(?:每逾期一日|每逾期1日|每逾期一天|每日|每天|按日)\s*(?:按|以)?[^。；\n]{0,14}?(\d+(?:\.\d+)?)\s*%/g;
  while ((m = pctDaily.exec(src))) dailyRates.push({ v: parseFloat(m[1]) / 100, index: m.index, end: m.index + m[0].length });
  const wfDaily = /日\s*万分之\s*([零〇一二三四五六七八九十两]+|\d+(?:\.\d+)?)/g;
  while ((m = wfDaily.exec(src))) {
    const v = /^[\d.]+$/.test(m[1]) ? parseFloat(m[1]) : cnNum(m[1]);
    if (Number.isFinite(v)) dailyRates.push({ v: v / 10000, index: m.index, end: m.index + m[0].length });
  }
  if (dailyRates.length >= 2) {
    let hi = dailyRates[0];
    let lo = dailyRates[0];
    for (const r of dailyRates) {
      if (r.v > hi.v) hi = r;
      if (r.v < lo.v) lo = r;
    }
    const ratio = lo.v > 0 ? hi.v / lo.v : 0;
    if (ratio >= 2) {
      const from = Math.min(hi.index, lo.index);
      const to = Math.max(hi.end, lo.end);
      push('num-penalty-imbalance', 'mid', '违约金日利率标准前后不一致',
        _cpExcerpt(src, from, to),
        '同一份合同里出现两种日违约金口径（一处日 ' + (hi.v * 100).toFixed(2) + '%，一处日 ' + (lo.v * 100).toFixed(2) + '%，相差约 ' + ratio.toFixed(0) + ' 倍）。通常源于甲乙双方各写各的违约条款，结果是双方违约成本严重不对等，弱势一方事后可能主张显失公平或请求调整。',
        '统一为同一日利率口径（建议「每逾期一日按逾期部分金额的万分之五」）；如确系双方协商的对等安排，应分别写明各自适用的违约情形，避免被认定为条款失衡。',
        [from, to]);
    }
  }

  return out;
}

/* ─────────────────────────────────────────────
   C. 六类合同专属规则
   每条 scan 先按 ctx.type 过滤，再在条款内找特征
   ───────────────────────────────────────────── */

const TYPE_RULES = [

  /* ── 买卖 / 采购 ── */
  {
    id: 'type-sale-01',
    level: 'mid',
    name: '验收期限未约定或短于合理检验期',
    category: '买卖专属',
    basis: [{ law: LAW_MFL, no: 621 }, { law: LAW_MFL, no: 622 }],
    scan(clause, ctx) {
      if (ctx.type !== 'sale') return [];
      const b = clause.body;
      if (!/验收|检验/.test(b)) return [];
      const dm = b.match(/(\d+)\s*(日|天|个工作日)内?[^。；\n]{0,10}(验收|检验)/);
      const days = dm ? parseInt(dm[1], 10) : null;
      if (days != null && days >= 5) return [];
      const seg = b.match(/[^。；\n]{0,30}(验收|检验)[^。；\n]{0,30}/);
      return [{
        clause,
        excerpt: (seg ? seg[0] : b).trim().slice(0, 120),
        why: days == null
          ? '只写了「验收」，没有约定验收期限。依《民法典》第 621 条，未约定检验期限的，买受人应在发现或应当发现瑕疵的合理期限内提出；「合理」由法院事后判断，等于把时间主动权交给了对方。'
          : `约定 ${days} 天内完成验收，短于多数货物的合理检验期。依第 622 条，约定检验期过短的，视为对外观瑕疵的异议期间，隐蔽瑕疵仍可在合理期限内提出，但举证会明显变难。`,
        advice: '写明「甲方应在收到货物后 15 个工作日内完成验收；外观瑕疵在验收时提出，隐蔽瑕疵在发现后 7 日内提出且不受验收期限限制」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-sale-02',
    level: 'mid',
    name: '未约定货物风险转移时点',
    category: '买卖专属',
    basis: [{ law: LAW_MFL, no: 604 }],
    scan(clause, ctx) {
      if (ctx.type !== 'sale') return [];
      const b = clause.body;
      if (!/交付|交货|发货|提货|运输/.test(b)) return [];
      if (/风险[^。；\n]{0,12}(转移|负担|承担)|毁损|灭失/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '约定了交付却没有约定风险转移时点。运输途中货物毁损灭失由谁承担，直接决定损失归属；虽然《民法典》第 604 条默认「交付时转移」，但「交付」是签收、发货还是承运人收货，双方往往各执一词。',
        advice: '增加「货物毁损、灭失的风险自货物交付并经甲方签收时起由甲方承担；交付前的风险由乙方承担，包括运输途中的损失」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-sale-03',
    level: 'mid',
    name: '所有权保留与付款进度脱节',
    category: '买卖专属',
    basis: [{ law: LAW_MFL, no: 641 }],
    scan(clause, ctx) {
      if (ctx.type !== 'sale') return [];
      const b = clause.body;
      if (!/所有权[^。；\n]{0,10}(保留|不转移|仍归)/.test(b)) return [];
      if (/付清|清偿|登记|取回|善意第三人/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '写了「所有权保留」，但没写保留到哪一期款项、如何登记、买方转卖或破产时如何取回。依《民法典》第 641 条，保留条款本身有效，但未经登记不得对抗善意第三人，实际操作中很容易落空。',
        advice: '补齐三件事：「所有权保留至买方付清全部价款及违约金之日；双方办理保留登记；买方违约或进入破产程序时，卖方有权取回标的物，已付价款按使用情况折抵」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-sale-04',
    level: 'mid',
    name: '质量异议期与质保期混同',
    category: '买卖专属',
    basis: [{ law: LAW_MFL, no: 621 }],
    scan(clause, ctx) {
      if (ctx.type !== 'sale') return [];
      const b = clause.body;
      if (!/异议|检验期限|质量异议/.test(b)) return [];
      const m = b.match(/(?:质量)?异议(?:期限|期)?[^。；\n]{0,12}?(?:为|是)?\s*(\d+)\s*(?:个)?(月|年)/)
        || b.match(/质保期[^。；\n]{0,10}(?:内)?[^。；\n]{0,8}(提出)?异议/);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '把「质量异议期」写成了月或年，与质保期混在一起。异议期解决的是「是否算交付合格」，质保期解决的是「交付后一段时间内的质量责任」，两者法律效果不同；混同后，对方可主张异议期已过、质量责任随质保期届满而消灭。',
        advice: '拆成两句：「外观与数量异议：签收后 15 日内提出；质量异议：质保期内发现即提出。质保期为验收合格后 12 个月，质保期内乙方负责免费维修或更换。」',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 租赁 ── */
  {
    id: 'type-lease-01',
    level: 'mid',
    name: '押金退还条件缺失',
    category: '租赁专属',
    basis: [{ law: LAW_MFL, no: 509 }],
    scan(clause, ctx) {
      if (ctx.type !== 'lease') return [];
      const b = clause.body;
      if (!/押金|保证金|履约保证金/.test(b)) return [];
      if (/押金[^。；\n]{0,20}(退还|返还|抵扣|扣除)/.test(ctx.text)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '约定了押金却没说什么时候退、能扣什么。租期届满后出租方常以「房屋有损耗」「费用未结清」为由扣留，承租方只能起诉，成本远高于押金本身。',
        advice: '写明「押金于租赁期届满、承租方腾退并结清费用后 7 日内无息退还；仅在承租方欠租、损坏租赁物或未结清水电物业费时可相应抵扣，抵扣应提供凭证」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-lease-02',
    level: 'mid',
    name: '转租限制缺失或未要求书面同意',
    category: '租赁专属',
    basis: [{ law: LAW_MFL, no: 716 }],
    scan(clause, ctx) {
      if (ctx.type !== 'lease') return [];
      const b = clause.body;
      if (/转租|转借|分租/.test(b)) {
        if (/书面同意|经出租人同意|不得转租|禁止转租/.test(b)) return [];
        return [{
          clause,
          excerpt: b.trim().slice(0, 100),
          why: '提到了转租，但没有要求出租人书面同意。依《民法典》第 716 条，承租人未经同意转租的，出租人可以解除合同；可「是否同意」若无书面要求，事后很难举证，出租方反而被动。',
          advice: '改为「未经出租人书面同意，承租方不得转租、转借或以合作经营等名义变相转租；经同意转租的，承租方仍对出租人承担本合同项下全部责任」。',
          span: [clause.start, clause.start + Math.min(b.length, 100)],
        }];
      }
      if (!/房屋|租赁物|场地|商铺|写字楼/.test(b)) return [];
      if (/转租/.test(ctx.text)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 100),
        why: '合同没有约定能否转租。不约定并不等于禁止：依第 716 条，承租人经同意可以转租，实践中容易演变为「二房东」层层转租，出租方对实际使用人失去控制。',
        advice: '增加「未经出租人书面同意，承租方不得转租、转借；违反的，出租人有权解除合同并要求承租方承担违约金」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-lease-03',
    level: 'mid',
    name: '装修与添附归属未约定',
    category: '租赁专属',
    basis: [{ law: LAW_MFL, no: 715 }],
    scan(clause, ctx) {
      if (ctx.type !== 'lease') return [];
      const b = clause.body;
      if (!/装修|添附|改造|增设|固定设施|装饰/.test(b)) return [];
      if (/归属|折价|补偿|拆除|恢复原状/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '允许装修却没说装修物归谁、退租时拆不拆、要不要补偿。依《民法典》第 715 条，未经同意的改善或增设，出租人可要求恢复原状或赔偿；即便同意，归属不明也会在退租时变成拉锯。',
        advice: '写明「承租方装修方案须经出租方书面同意；租期届满或解除时，固定装修无偿归出租方所有，可移动设备由承租方自行搬离；因出租方违约提前解除的，出租方应按未使用年限折价补偿装修费用」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },

  /* ── 服务 / 承揽 ── */
  {
    id: 'type-service-01',
    level: 'mid',
    name: '服务成果验收标准缺失',
    category: '服务专属',
    basis: [{ law: LAW_MFL, no: 781 }],
    scan(clause, ctx) {
      if (ctx.type !== 'service') return [];
      const b = clause.body;
      if (!/验收|交付成果|工作成果|提交/.test(b)) return [];
      if (/标准|合格|清单|国标|行标|技术规范|检测|指标/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '只写「验收」不写标准，验收就成了一方的主观判断。依《民法典》第 781 条，工作成果不符合质量要求的，定作人可要求修理、重作、减少报酬或赔偿；但「符合要求」要靠可量化的标准证明，否则诉讼中很难说服法官。',
        advice: '写明验收依据：「以附件《验收清单》列明的功能、性能、文档完整度为准；验收不合格的，受托方应在 10 个工作日内免费整改并重新提交验收，整改超过两次仍不合格的，委托方有权解除合同」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-service-02',
    level: 'mid',
    name: '付款节点未与交付/验收挂钩',
    category: '服务专属',
    basis: [{ law: LAW_MFL, no: 525 }, { law: LAW_MFL, no: 526 }],
    scan(clause, ctx) {
      if (ctx.type !== 'service') return [];
      const b = clause.body;
      if (!/(付款|支付|款项|服务费)/.test(b)) return [];
      if (!/\d+\s*%/.test(b)) return [];
      if (/(交付|提交|验收|上线|里程碑|阶段|成果|节点)/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '按比例付款，却没有任何交付或验收节点作为付款前提。付款方先付钱、后拿成果，对方拖延交付时只能主张违约，无法用「暂缓付款」施压（第 525、526 条的抗辩权以对待给付为前提）。',
        advice: '把每笔款绑定节点：「合同签订后支付 30%；阶段成果经书面确认后支付 40%；全部成果验收合格后支付 20%；剩余 10% 于质保期满后支付」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-service-03',
    level: 'mid',
    name: '服务成果的知识产权归属未约定',
    category: '服务专属',
    basis: [{ law: LAW_MFL, no: 470 }],
    scan(clause, ctx) {
      if (ctx.type !== 'service') return [];
      const b = clause.body;
      if (!/成果|交付物|源代码|设计图纸|方案|文档/.test(b)) return [];
      if (/归属|归(甲方|乙方|委托方|受托方|双方)|所有权|知识产权|著作权|许可/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '约定了交付成果，却没约定成果的知识产权归谁。委托开发、设计、定制开发场景下，成果权属不清会导致委托方付了钱却不能自行使用、修改或申请专利，受托方也可能把同一成果卖给竞争对手。',
        advice: '增加「基于本合同产生的全部成果（含源代码、设计图纸、文档）的著作权及专利申请权归委托方所有；受托方保留其背景知识产权，并授予委托方为使用成果所必需的永久、免费许可」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },

  /* ── 劳动 / 劳务 ── */
  {
    id: 'type-labor-01',
    level: 'high',
    name: '试用期被重复约定或延长',
    category: '劳动专属',
    basis: [{ law: LAW_LCL, no: 19 }, { law: LAW_LCL, no: 83 }],
    scan(clause, ctx) {
      if (ctx.type !== 'labor') return [];
      if (!/试用期/.test(clause.body)) return [];
      if (!/试用期[^。；\n]{0,8}(延长|重新|再次|另计)|延长[^。；\n]{0,6}试用期/.test(ctx.text)) return [];
      return [{
        clause,
        excerpt: clause.body.trim().slice(0, 120),
        why: '同一用人单位与同一劳动者只能约定一次试用期（《劳动合同法》第 19 条）。约定「延长试用期」或离职后再入职重新试用，超期部分无效；已履行的，依第 83 条还要按转正工资标准支付赔偿金。',
        advice: '删除延长/重新约定试用期的表述，试用期一次约定到位，并包含在劳动合同期限内。',
        span: [clause.start, clause.start + Math.min(clause.body.length, 100)],
      }];
    },
  },
  {
    id: 'type-labor-02',
    level: 'mid',
    name: '加班与调休口径不明',
    category: '劳动专属',
    basis: [{ law: LAW_LCL, no: 31 }],
    scan(clause, ctx) {
      if (ctx.type !== 'labor') return [];
      const b = clause.body;
      if (!/加班|延长工作时间|加点|调休/.test(b)) return [];
      if (/加班费|加班工资|调休|补休|1\.5|2\s*倍|三倍|150%|200%|300%/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '只写了「服从加班安排」，没有写加班费或调休口径。依《劳动合同法》第 31 条，安排加班应支付加班费；口径不明时，劳动者可主张按法定标准（工作日 1.5 倍、休息日 2 倍、法定节假日 3 倍）计算，用人单位很难抗辩。',
        advice: '写明「加班须经书面审批；工作日加班按工资的 150% 支付加班费，休息日加班优先安排调休、无法调休的按 200% 支付，法定节假日加班按 300% 支付」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-labor-03',
    level: 'high',
    name: '解除条件违反法定情形',
    category: '劳动专属',
    basis: [{ law: LAW_LCL, no: 39 }, { law: LAW_LCL, no: 42 }],
    scan(clause, ctx) {
      if (ctx.type !== 'labor') return [];
      const b = clause.body;
      if (!/解除|辞退|开除|终止/.test(b)) return [];
      const m = /(怀孕|孕期|产期|哺乳|工伤|医疗期|患病)[^。；\n]{0,20}(解除|辞退|终止)|(随时|无条件)[^。；\n]{0,6}(解除|辞退)/.exec(b);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '把孕期、产期、哺乳期、工伤、医疗期等情形也列为可解除事由，违反了《劳动合同法》第 42 条的禁止性规定；「随时无条件解除」也不符合第 39、40 条的法定情形。这类条款不仅无效，还可能被认定为违法解除，按第 87 条支付 2 倍经济补偿。',
        advice: '按第 39、40、41 条重写解除情形，并明确「女职工在孕期、产期、哺乳期内，以及患职业病或因工负伤并被确认丧失或部分丧失劳动能力的，用人单位不得依第 40、41 条解除合同」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 借款 ── */
  {
    id: 'type-loan-01',
    level: 'high',
    name: '利率约定缺失或可能超过 LPR 四倍',
    category: '借款专属',
    basis: [{ law: LAW_MFL, no: 680 }],
    scan(clause, ctx) {
      if (ctx.type !== 'loan') return [];
      const b = clause.body;
      if (!/利率|利息|借款/.test(b)) return [];
      const m = /(?:年利率|年化|利率|利息)[^。；\n]{0,10}?(\d+(?:\.\d+)?)\s*%/.exec(b);
      if (!m) {
        if (/利率|利息/.test(ctx.text)) return [];
        return [{
          clause,
          excerpt: b.trim().slice(0, 120),
          why: '借款条款没有约定利息或利率。依《民法典》第 680 条，借款合同对支付利息没有约定的，视为没有利息；出借人想主张利息将缺乏依据，只能主张逾期利息，收益预期落空。',
          advice: '写明「借款年利率为 ____%（不超过合同成立时一年期 LPR 的四倍），利息按月支付，到期随本金一次结清」。',
          span: [clause.start, clause.start + Math.min(b.length, 100)],
        }];
      }
      const rate = parseFloat(m[1]);
      if (rate <= 24) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: `约定年利率 ${rate}%，明显高于司法保护上限。依《民法典》第 680 条及民间借贷司法解释，超过合同成立时一年期 LPR 四倍的部分不受保护；写成固定高利率，超出部分不仅拿不到，还可能被认定为高利放贷。`,
        advice: `改为「年利率 ____%（不超过合同成立时一年期 LPR 的四倍）」，并约定「利率随 LPR 调整，调整后的利率不超过上限」。`,
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'type-loan-02',
    level: 'high',
    name: '约定砍头息（预先扣除利息）',
    category: '借款专属',
    basis: [{ law: LAW_MFL, no: 670 }],
    scan(clause, ctx) {
      if (ctx.type !== 'loan') return [];
      const b = clause.body;
      if (!/利息|本金|借款/.test(b)) return [];
      const m = /砍头息|(?:预先|提前|先)[^。；\n]{0,6}(?:扣除|扣收)[^。；\n]{0,6}利息|(?:本金|借款)[^。；\n]{0,10}(?:中)?(?:扣除|扣收)[^。；\n]{0,6}利息/.exec(b);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '预先在本金中扣除利息（砍头息），依《民法典》第 670 条，应按实际借款数额返还并计算利息。也就是说「借 100 万先扣 5 万利息」实际只算借了 95 万，多扣的部分反而会变成出借人的风险。',
        advice: '删除预扣表述，改为「借款本金全额发放，利息自放款之日起按实际借款金额计算，按月/到期支付」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'type-loan-03',
    level: 'mid',
    name: '复利或提前还款条件约定不清',
    category: '借款专属',
    basis: [{ law: LAW_MFL, no: 675 }, { law: LAW_MFL, no: 680 }],
    scan(clause, ctx) {
      if (ctx.type !== 'loan') return [];
      const b = clause.body;
      if (/复利/.test(b)) {
        if (/不得|不计|禁止|不再计算/.test(b)) return [];
        return [{
          clause,
          excerpt: b.trim().slice(0, 120),
          why: '约定对未付利息再计复利，实践中通常不被支持，除非符合司法解释对「利息计入后期本金」的严格条件；写进合同容易给借款人留下抗辩空间，也增加计算争议。',
          advice: '删除复利表述，改为「逾期未付利息按年利率 ____% 计收逾期利息，但不计算复利」。',
          span: [clause.start, clause.start + Math.min(b.length, 100)],
        }];
      }
      if (!/提前(还款|清偿|返还)/.test(b)) return [];
      if (/利息|补偿|违约金|手续费|提前通知/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '提到提前还款，但没写要不要补偿、要不要提前通知。依《民法典》第 675 条，除另有约定外，借款人提前返还的按实际借款期间计息；约定不明时，出借人想收补偿缺乏依据，借款人想随时还款也可能被拒。',
        advice: '写明「借款人提前还款应提前 15 日书面通知；提前还款的，按实际借款期间计息，出借人可收取不超过 1 个月利息的补偿」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },

  /* ── 通用 ── */
  {
    id: 'type-general-01',
    level: 'mid',
    name: '合同生效条件不明',
    category: '通用补充',
    basis: [{ law: LAW_MFL, no: 502 }],
    scan(clause, ctx) {
      if (ctx.type !== 'general') return [];
      const b = clause.body;
      if (!/生效|成立/.test(b)) return [];
      if (/(签字|盖章|签章|签署)[^。；\n]{0,10}(生效|之日起)|自[^。；\n]{0,12}(签订|签署|盖章)[^。；\n]{0,6}(之日)?起[^。；\n]{0,4}生效|附(生效)?条件|附期限/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '写了「生效」却没有生效条件或时间点。依《民法典》第 502 条，依法成立的合同自成立时生效，但「成立」本身需要签字、盖章或双方约定的其他方式；约定不明时，双方对合同是否已经生效各执一词。',
        advice: '改为「本合同自双方法定代表人或授权代表签字并加盖公章之日起生效；一方先盖章、另一方后签字的，以最后一方完成签署之日为生效日」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'type-general-02',
    level: 'low',
    name: '附件效力与合同份数未约定',
    category: '通用补充',
    basis: [{ law: LAW_MFL, no: 470 }],
    scan(clause, ctx) {
      if (ctx.type !== 'general') return [];
      const b = clause.body;
      if (!/附件|补充协议|合同份数|一式/.test(b)) return [];
      if (/同等(法律)?效力|组成部分|具有同等/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '提到了附件或补充协议，却没有确认其效力位阶。发生冲突时（正文与附件不一致），没有约定就按合同解释规则处理，结果未必符合起草方预期。',
        advice: '增加「本合同附件与正文具有同等法律效力；附件与正文不一致的，以正文为准（或另行明确以附件为准）；补充协议与本合同不一致的，以补充协议为准」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
];

/* ─────────────────────────────────────────────
   D. 敏感条款清单：出现即提示，不因合同类型而豁免
   ───────────────────────────────────────────── */

const SENSITIVE_RULES = [
  {
    id: 'sens-unlimited-liability',
    level: 'high',
    name: '责任不封顶 / 无限责任',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 584 }],
    scan(clause) {
      const m = /(不受任何限制|无限(?:连带)?责任|不设(?:责任)?上限|不以[^。；\n]{0,8}为限)/.exec(clause.body);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '约定责任不受限制，等于把一方的风险敞口放大到全部资产。依《民法典》第 584 条，赔偿以违约方订立合同时可预见的损失为限；但条款一旦写成「不受限制」，对方会据此主张远超合同对价的赔偿，抗辩成本极高。',
        advice: '改为「违约方赔偿守约方的直接损失，赔偿总额以本合同总价款为限；因故意或重大过失造成的损失不受此限」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'sens-anytime-terminate',
    level: 'high',
    name: '单方任意解除权',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 563 }],
    scan(clause) {
      const b = clause.body;
      if (!/解除|终止/.test(b)) return [];
      if (/双方|任何一方/.test(b)) return [];
      const m = /(?:有权|可)[^。；\n]{0,8}(?:随时|任意|无条件)[^。；\n]{0,6}(?:解除|终止)|(?:随时|任意|无条件)[^。；\n]{0,8}(?:解除|终止)/.exec(b);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '赋予一方随时、无条件的解除权，对方为履约投入的备货、人力、设备成本将无法收回。法定解除权（第 563 条）以根本违约为前提，这类约定实质上是把「退出自由」单方面给了对方。',
        advice: '删除任意解除权，改为「提前 60 日书面通知解除，并赔偿对方已实际投入且无法弥补的成本」；或改为双方对等的解除条件。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'sens-price-adjust',
    level: 'mid',
    name: '单方随意调价权',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 543 }],
    scan(clause) {
      const b = clause.body;
      if (!/价格|价款|单价|租金|服务费|利率|费用/.test(b)) return [];
      const m = /(?:有权|可)[^。；\n]{0,10}(?:单方|自行|随时)[^。；\n]{0,8}(?:调整|变更|提高|上浮|下浮)/.exec(b);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '合同价格本应双方协商确定（第 543 条），约定一方可单方调价，等于把已签合同变成「随行就市」的报价单。对方可在不利时点调价，另一方既不能拒绝，也难以证明损失。',
        advice: '改为「价格调整以双方书面确认为准；确需挂钩市场因素的，应以公开指数为基准、每年调整不超过一次、幅度不超过 5%」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'sens-waive-defense',
    level: 'high',
    name: '放弃抗辩权或抵销权',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 568 }],
    scan(clause) {
      const m = /放弃[^。；\n]{0,10}(?:抗辩|抵销|抗辩权|抵销权)|不得[^。；\n]{0,6}(?:抗辩|主张抵销)|无权[^。；\n]{0,6}(?:抗辩|抵销)/.exec(clause.body);
      if (!m) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '抗辩权与抵销权是法定的自我保护手段（如第 525、526、568 条）。预先放弃后，即便对方交付不合格或欠款，你也只能先付款、再去追偿，资金压力与执行风险都落在自己身上。',
        advice: '删除放弃抗辩/抵销的表述；确需保留抵销安排的，限定为「仅可就已到期且无争议的债权主张抵销」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'sens-exclusive',
    level: 'mid',
    name: '排他性 / 独家限制',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 509 }],
    scan(clause) {
      const m = /(独家(?:代理|经销|供应|合作|授权)|排他性?(?:合作|供应|销售|授权)|不得[^。；\n]{0,8}(?:与|向)[^。；\n]{0,8}(?:第三方|其他)[^。；\n]{0,6}(?:合作|供货|销售|采购))/.exec(clause.body);
      if (!m) return [];
      if (/最低(?:采购|销售)量|保底|业绩考核/.test(clause.body)) return [];
      return [{
        clause,
        excerpt: m[0].trim(),
        why: '独家或排他安排限制了另一方的交易自由，却没有配套的业绩承诺或退出机制。对方可以「占着独家不做事」，你既不能另找合作方，也没有解除依据。',
        advice: '增加「独家期内乙方年度最低采购/销售额为 ____，未达 80% 的，甲方有权取消独家并解除合同；独家期限不超过 2 年」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
  {
    id: 'sens-noncompete-wide',
    level: 'high',
    name: '竞业限制范围过宽（无地域、期限限制）',
    category: '敏感条款',
    basis: [{ law: LAW_LCL, no: 24 }],
    scan(clause) {
      const b = clause.body;
      if (!/竞业限制|竞业禁止|不得从事[^。；\n]{0,10}(?:同类|竞争)/.test(b)) return [];
      const hasScope = /(地域|区域|省份|城市|本市|范围内)/.test(b);
      const hasTerm = /(\d+|[一二三四五六七八九十])\s*年/.test(b);
      if (hasScope && hasTerm) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '竞业限制没有地域和期限边界，等于终身、全国禁业。依《劳动合同法》第 24 条，竞业限制期限不得超过 2 年，范围应限于「与本单位生产或经营同类产品、从事同类业务的有竞争关系的其他用人单位」，过宽部分无效。',
        advice: '限定为「离职后 2 年内，在 ____ 省范围内，不得入职与本单位生产、经营同类产品且有竞争关系的用人单位，或自营同类业务」，并约定按月支付补偿。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'sens-penalty-punitive',
    level: 'high',
    name: '惩罚性违约金且排除司法调整',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 585 }],
    scan(clause) {
      const b = clause.body;
      if (!/违约金/.test(b)) return [];
      const m = /(不得(?:要求)?(?:调整|减少|酌减|变更)|无权(?:要求)?(?:调整|减少|酌减)|概不调整|一经约定[^。；\n]{0,6}(?:不予|不得)(?:调整|减少))/.exec(b);
      if (!m) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '约定违约金「不得调整」，试图排除《民法典》第 585 条第 2 款的司法酌减权。该排除条款本身无效，法院仍可依请求减少；但对方会据此主张高额违约金，诉讼中增加你的举证与谈判成本。',
        advice: '删除「不得调整」的表述，改为「违约金以实际损失为基础，累计不超过合同总价款的 20%；违约金过分高于损失的，任何一方均可请求调整」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
  {
    id: 'sens-ip-free-transfer',
    level: 'mid',
    name: '知识产权全部无偿转让',
    category: '敏感条款',
    basis: [{ law: LAW_MFL, no: 470 }],
    scan(clause) {
      const b = clause.body;
      if (!/知识产权|著作权|专利权|商标|技术成果/.test(b)) return [];
      if (!/(无偿|免费|不支付[^。；\n]{0,6}(?:对价|报酬|费用))/.test(b)) return [];
      if (!/(转让|归属|归[^。；\n]{0,6}(?:所有|享有))/.test(b)) return [];
      return [{
        clause,
        excerpt: b.trim().slice(0, 120),
        why: '把全部知识产权无偿转让，往往连转让方的背景技术、通用组件一并卷走。转让后转让方可能连自己原有技术都不能继续使用，超出本项目对价的合理范围。',
        advice: '限定转让范围：「仅限基于本合同新产生的成果，且不含转让方在本合同签订前已拥有的背景知识产权及通用组件；后者由转让方保留并授予受让方免费使用许可」。',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },
];

/* 并入既有规则库：rules.js 的 REVIEW_RULES 是 const 数组，push 合法 */
if (typeof REVIEW_RULES !== 'undefined') {
  REVIEW_RULES.push(...TYPE_RULES, ...SENSITIVE_RULES);
}

/* ─────────────────────────────────────────────
   E. 条款库：常见条款的可粘贴文本
   side：'a' 偏甲方 / 'b' 偏乙方 / 'any' 通用
   ───────────────────────────────────────────── */

const CLAUSE_LIBRARY = {
  dispute: {
    name: '争议解决', keys: ['争议', '诉讼', '仲裁', '管辖', '法院'],
    variants: [
      { side: 'a', title: '诉讼 · 甲方所在地管辖', body: '因本合同引起的或与本合同有关的任何争议，双方应先行协商解决；协商不成的，任何一方均有权向甲方住所地有管辖权的人民法院提起诉讼。胜诉方为维权支出的律师费、保全费、公证费及差旅费由败诉方承担。本条款独立于合同其他条款，不因合同无效、被撤销或解除而失效。' },
      { side: 'b', title: '仲裁 · 乙方所在地仲裁', body: '因本合同引起的或与本合同有关的任何争议，提交乙方住所地仲裁委员会，按照申请仲裁时该会现行有效的仲裁规则进行仲裁。仲裁裁决为终局的，对双方均有约束力。仲裁费、律师费由败诉方承担。' },
      { side: 'any', title: '诉讼 · 被告住所地（对等）', body: '因本合同引起的或与本合同有关的任何争议，双方应友好协商解决；协商不成的，任何一方均可向被告住所地有管辖权的人民法院提起诉讼。本条款独立于合同其他条款，不因合同无效、被撤销或解除而失效。' },
    ],
  },
  penalty: {
    name: '违约责任', keys: ['违约金', '逾期', '赔偿', '违约责任', '损失'],
    variants: [
      { side: 'a', title: '买方立场 · 违约金封顶', body: '乙方逾期交付的，每逾期一日按逾期部分货款的万分之五向甲方支付违约金，累计不超过合同总价款的 20%；逾期超过 30 日的，甲方有权解除合同并要求乙方赔偿实际损失。甲方逾期付款的，按同等标准承担违约责任。' },
      { side: 'b', title: '卖方立场 · 逾期付款责任', body: '甲方逾期付款的，每逾期一日按未付金额的万分之五向乙方支付违约金；逾期超过 15 日的，乙方有权暂停交付并要求甲方承担因此增加的费用。乙方逾期交付的，按同等标准承担责任，但因甲方原因或不可抗力导致的迟延除外。' },
      { side: 'any', title: '双向对等 · 以实际损失为限', body: '任何一方违反本合同约定的，应向守约方支付违约金，违约金以违约行为所涉合同金额的 20% 为限；违约金不足以弥补守约方实际损失的，违约方应就差额部分予以赔偿。' },
    ],
  },
  terminate: {
    name: '合同解除', keys: ['解除', '终止', '退出', '解除权'],
    variants: [
      { side: 'a', title: '甲方立场 · 违约解除', body: '有下列情形之一的，甲方有权书面通知乙方解除本合同：（1）乙方逾期交付超过 30 日；（2）交付成果经两次验收仍不合格；（3）乙方擅自转包或泄露甲方商业秘密。合同解除后，乙方应在 10 日内返还已收取但未履行部分的款项，并赔偿甲方因此遭受的直接损失。' },
      { side: 'b', title: '乙方立场 · 欠款解除', body: '有下列情形之一的，乙方有权书面通知甲方解除本合同：（1）甲方逾期支付到期款项超过 30 日；（2）甲方未按约定提供协作条件，致使乙方无法履行超过 30 日。合同解除后，甲方应在 15 日内结清乙方已完成部分的价款及合理费用。' },
      { side: 'any', title: '通用 · 对等解除与结算', body: '经双方协商一致，可以书面解除本合同。一方主张解除的，应提前 30 日书面通知对方；通知到达对方时合同解除，但对方有异议的，可请求人民法院或仲裁机构确认解除的效力。解除不影响结算、保密、争议解决条款的效力。' },
    ],
  },
  confidential: {
    name: '保密条款', keys: ['保密', '商业秘密', '披露', 'NDA', '信息'],
    variants: [
      { side: 'a', title: '甲方立场 · 单向保密 + 违约金', body: '乙方及其员工、关联方对因履行本合同知悉的甲方商业秘密、技术资料、客户信息及未公开的经营数据负有保密义务，未经甲方书面同意不得披露、使用或允许第三方使用。保密期限自本合同签订之日起至该信息进入公有领域之日止。违反本条的，乙方应支付违约金人民币 20 万元，并赔偿甲方因此遭受的全部损失。' },
      { side: 'b', title: '乙方立场 · 对等保密', body: '甲方及其员工对乙方提供的技术方案、报价信息、生产工艺等非公开信息负有同等保密义务。双方仅可为履行本合同之目的使用对方保密信息，并应在本合同终止后 5 年内继续履行保密义务；接收方能够证明相关信息已公开或系其独立开发的除外。' },
      { side: 'any', title: '通用 · 双向保密 + 例外', body: '双方对因履行本合同而知悉的对方商业秘密及未公开信息互负保密义务，未经披露方书面同意不得向任何第三方披露或用于本合同之外的目的。下列信息不属于保密信息：已进入公有领域的、接收方合法持有的、依法律或监管要求必须披露的（披露方应提前通知对方）。保密义务在本合同终止后继续有效 3 年。' },
    ],
  },
  force: {
    name: '不可抗力', keys: ['不可抗力', '免责', '疫情', '自然灾害'],
    variants: [
      { side: 'a', title: '甲方立场 · 通知与证明义务', body: '因不可抗力致使一方不能履行或不能完全履行本合同的，该方应在不可抗力发生后 5 日内书面通知对方，并在 15 日内提供有权机构出具的证明。不可抗力影响期间，受影响义务的履行相应中止；不可抗力持续超过 60 日的，任何一方有权解除合同，双方按已履行部分结算，互不承担违约责任。' },
      { side: 'b', title: '乙方立场 · 免责范围明确', body: '不可抗力包括自然灾害、战争、政府行为、疫情防控措施及双方认可的其他客观情形。因不可抗力不能履行合同的一方，在履行通知与证明义务后，可部分或全部免除责任，但迟延履行后发生不可抗力的除外。' },
      { side: 'any', title: '通用 · 法定表述', body: '因不可抗力不能履行民事义务的，不承担民事责任。遭遇不可抗力的一方应及时通知对方以减轻损失，并在合理期限内提供证明；未及时通知致使损失扩大的，就扩大部分不能免责。不可抗力致使合同目的不能实现的，任何一方可以解除合同。' },
    ],
  },
  ip: {
    name: '知识产权', keys: ['知识产权', '著作权', '专利', '成果归属', '源代码'],
    variants: [
      { side: 'a', title: '甲方立场 · 成果归委托方', body: '基于本合同产生的全部工作成果（包括但不限于源代码、设计图纸、文档、数据、商标标识及专利申请权）的著作权、专利申请权及其他知识产权归甲方所有。乙方在本合同签订前已拥有的知识产权仍归乙方所有，但乙方在此授予甲方为使用上述成果所必需的、永久性、不可撤销、免许可费的使用许可。' },
      { side: 'b', title: '乙方立场 · 保留背景技术', body: '乙方交付成果中包含的既有知识产权及通用组件仍归乙方所有，甲方仅获得在本项目范围内使用该成果的非独占许可，不得转售、反向工程或用于与本合同无关的项目。甲方提供的资料、商标及背景知识产权归甲方所有。' },
      { side: 'any', title: '通用 · 共有 + 收益分配', body: '双方各自在本合同签订前拥有的知识产权归各自所有；基于本合同新产生的成果，其知识产权由双方共有，任何一方均可自行实施，但许可第三方实施需经另一方书面同意，所得收益按 5:5 分配。' },
    ],
  },
  invoice: {
    name: '发票与税费', keys: ['发票', '税率', '含税', '增值税', '税费'],
    variants: [
      { side: 'a', title: '甲方立场 · 先票后款', body: '乙方应在每次收款前向甲方开具税率为 13% 的增值税专用发票，发票内容应与实际交付的货物或服务一致。乙方未开具发票或发票不合规的，甲方有权拒绝付款且不构成违约，由此产生的税务风险及损失由乙方承担。' },
      { side: 'b', title: '乙方立场 · 收款后开票', body: '甲方应在收到乙方合规发票后 15 日内付款。本合同价款为含税价，税率按国家规定执行；因税收政策调整导致税负变化的，双方应相应调整合同价款。乙方应在收款后 10 日内开具等额发票。' },
      { side: 'any', title: '通用 · 含税价 + 换开顺延', body: '本合同价款为含税价，双方按国家现行税收政策各自承担法定税费。收款方应在收款后 10 个工作日内向付款方开具合法有效的增值税发票；发票不合规的，付款方有权要求换开，换开期间付款期限相应顺延。' },
    ],
  },
  notice: {
    name: '通知与送达', keys: ['送达', '通知', '地址', '电子邮件', '联系方式'],
    variants: [
      { side: 'a', title: '甲方立场 · 甲方地址为准', body: '双方确认本合同首部载明的地址为有效送达地址，其中甲方地址同时作为司法文书送达地址。一方变更送达地址的，应提前 5 日书面通知对方；未通知的，按原地址寄送即视为送达。以快递方式寄送的，自寄出之日起第 3 日视为送达。' },
      { side: 'b', title: '乙方立场 · 电子送达有效', body: '双方确认本合同首部载明的地址及电子邮箱为有效送达方式。以电子邮件方式发送的通知，进入对方指定邮箱系统时即视为送达；一方变更联系方式未及时通知的，由此产生的送达不能视为已送达。' },
      { side: 'any', title: '通用 · 地址 + 视为送达', body: '本合同项下的通知应以书面形式送达对方确认的地址或电子邮箱。一方变更联系方式应在 3 日内书面通知对方，否则由此产生的送达不能视为已送达。诉讼或仲裁中，上述地址亦可作为司法文书送达地址。' },
    ],
  },
  payment: {
    name: '付款方式', keys: ['付款', '支付', '预付款', '尾款', '质保金'],
    variants: [
      { side: 'a', title: '甲方立场 · 分期 + 质保金', body: '合同总价款分三期支付：签订后 5 个工作日内支付 30% 预付款；全部货物交付并验收合格后 30 日内支付 60%；剩余 10% 作为质保金，于质保期满且无质量问题后 15 日内无息退还。乙方未按约定交付或验收不合格的，甲方有权暂停支付后续款项。' },
      { side: 'b', title: '乙方立场 · 发货前付清', body: '甲方应于本合同签订后 5 个工作日内支付合同总价款的 50% 作为预付款，乙方收到预付款后安排生产；剩余 50% 于发货前一次性付清。甲方逾期付款的，乙方有权顺延交货期，且不承担逾期交付责任。' },
      { side: 'any', title: '通用 · 节点付款 + 逾期利息', body: '合同价款按交付进度分期支付，每期款项以对应交付节点完成并经双方书面确认为付款前提。付款方逾期付款超过 15 日的，收款方有权暂停履行并可主张逾期利息。' },
    ],
  },
};

const CLAUSE_KEYS = ['dispute', 'penalty', 'terminate', 'confidential', 'force', 'ip', 'invoice', 'notice', 'payment'];

/** 按立场取条款备选：side 为空或 'any' 返回全部，'a'/'b' 返回该立场 + 通用 */
function clauseVariants(key, side) {
  const group = CLAUSE_LIBRARY[key];
  if (!group) return [];
  const list = group.variants || [];
  if (!side || side === 'any') return list.slice();
  return list.filter((v) => v.side === 'any' || v.side === side);
}

/* ─────────────────────────────────────────────
   F. 必备条款补写：按 REQUIRED_CLAUSES 的 key 生成可插入文本
   ───────────────────────────────────────────── */

const FILL_TITLES = {
  parties: '当事人信息', subject: '标的', quantity: '数量', quality: '质量与验收',
  price: '价款或报酬', perform: '履行期限、地点与方式', breach: '违约责任',
  dispute: '争议解决', force: '不可抗力', confidential: '保密条款',
  notice: '通知与送达', terminate: '合同解除', ip: '知识产权归属',
  invoice: '发票与税费', transfer: '转让与分包限制',
};

const FILL_TEXT = {
  parties: '甲方（名称、统一社会信用代码、住所、法定代表人、联系人及电话）：____\n乙方（名称、统一社会信用代码、住所、法定代表人、联系人及电话）：____\n双方确认上述主体信息真实、有效，并以上述地址作为本合同项下通知与司法文书的送达地址。',
  subject: '本合同标的为：____（名称、规格型号、技术参数、服务范围等详见附件一）。附件一为本合同不可分割的组成部分，与正文具有同等效力。',
  quantity: '合同数量为 ____（计量单位：____），允许的溢短装比例为 ±____%。数量以双方共同确认的交付清单或计量结果为准。',
  quality: '质量标准按国家标准 GB/T ____（或行业标准 / 双方封样）执行。甲方应在收到货物或成果后 15 个工作日内组织验收：外观与数量瑕疵在验收时提出，隐蔽瑕疵在发现后 7 日内提出且不受验收期限限制；验收不合格的，乙方应在 10 个工作日内无偿整改并重新提交验收。',
  price: '合同总价款为人民币 ____ 元（大写：____ 元整），为含税价。支付方式：合同签订后 5 个工作日内支付 30%；验收合格后 30 日内支付 60%；剩余 10% 作为质保金，质保期满且无质量问题后 15 日内无息退还。',
  perform: '履行期限：自 ____ 年 __ 月 __ 日起至 ____ 年 __ 月 __ 日止。交付地点：____。运输方式及费用：____。货物毁损、灭失的风险自交付并经对方签收时起转移。',
  breach: '一方违反本合同约定的，应赔偿守约方因此遭受的直接损失；逾期履行的，每逾期一日按合同总价款的万分之五支付违约金。违约金及赔偿总额以合同总价款的 20% 为限，但故意或重大过失造成的损失不受此限。',
  dispute: '因本合同引起的或与本合同有关的任何争议，双方应友好协商解决；协商不成的，任何一方均有权向 ____ 人民法院提起诉讼（或提交 ____ 仲裁委员会仲裁）。本条款独立于合同其他条款。',
  force: '因不可抗力不能履行本合同的，根据不可抗力的影响，部分或全部免除责任。遭遇不可抗力的一方应在事件发生后 5 日内书面通知对方，并在 15 日内提供有权机构出具的证明；未及时通知致使损失扩大的，就扩大部分不能免责。不可抗力持续超过 60 日的，任何一方可解除合同。',
  confidential: '双方对因履行本合同知悉的对方商业秘密、技术资料及未公开信息互负保密义务，未经对方书面同意不得向第三方披露或用于本合同之外的目的。保密义务在本合同终止后继续有效 3 年；已进入公有领域或接收方合法持有的信息除外。',
  notice: '双方确认本合同首部载明的地址、电子邮箱为有效送达地址。一方变更送达地址的，应提前 5 日书面通知对方；未通知的，按原地址寄送即视为送达。以快递方式寄送的，自寄出之日起第 3 日视为送达。',
  terminate: '有下列情形之一的，任何一方有权书面通知解除本合同：（1）对方逾期履行主要义务超过 30 日；（2）对方根本违约致使合同目的不能实现；（3）不可抗力持续超过 60 日。合同解除后，双方应在 15 日内完成结算，已交付部分的价款按约定支付。',
  ip: '基于本合同产生的全部工作成果（含源代码、设计图纸、文档及专利申请权）的知识产权归 {me} 所有；{other} 在本合同签订前已拥有的知识产权仍归其所有，并授予 {me} 为使用交付成果所必需的、不可转让的永久许可。',
  invoice: '本合同价款为含税价，{other} 应在收款前向 {me} 开具税率为 ____% 的增值税专用发票，发票内容应与实际交付的货物或服务一致。发票不合规或未开具的，{me} 有权拒绝付款且不构成违约。',
  transfer: '未经对方书面同意，任何一方不得将本合同项下的权利义务全部或部分转让给第三方，亦不得将主要工作分包或转委托。违反本条的转让、分包对对方不发生效力。',
};

/** 按必备条款 key 生成一条可直接插入合同的文本；取不到时返回通用兜底 */
function fillClauseFor(reqKey, type, stance) {
  const key = String(reqKey || '');
  const me = stance === 'partyB' ? '乙方' : '甲方';
  const other = me === '甲方' ? '乙方' : '甲方';
  const title = FILL_TITLES[key];
  const body = FILL_TEXT[key];

  if (!body) {
    const name = title || key || '补充事项';
    return '第X条 ' + name + '\n双方就' + name + '（' + (type || '本合同') + '）相关事项另行约定如下：____。本条约定与本合同其他条款具有同等效力。';
  }
  return '第X条 ' + title + '\n' + body.replace(/\{me\}/g, me).replace(/\{other\}/g, other);
}

/* ─────────────────────────────────────────────
   G. 标准模板骨架：六类合同各 9–12 条，用于「模板比对」
   ───────────────────────────────────────────── */

const SCAFFOLD_ORDINALS = [
  '第一条', '第二条', '第三条', '第四条', '第五条', '第六条',
  '第七条', '第八条', '第九条', '第十条', '第十一条', '第十二条',
];

const SCAFFOLD = {
  sale: [
    { title: '当事人信息', body: '写明双方名称、统一社会信用代码、住所、法定代表人及联系方式，并确认签约主体与收款主体一致。' },
    { title: '标的与规格', body: '明确货物名称、品牌、型号、规格、技术参数及质量标准，附件或封样作为验收依据。' },
    { title: '数量与计量', body: '约定数量、计量单位、允许的溢短装比例及计量方式，散装货物以双方认可的计量结果为准。' },
    { title: '价款与支付', body: '写明单价、总价、是否含税、结算方式、各期付款比例及付款前提条件。' },
    { title: '交付与风险', body: '约定交付时间、交付地点、运输方式、卸货义务及货物毁损灭失风险的转移时点。' },
    { title: '质量与验收', body: '约定验收标准、验收期限、检验方法、异议提出方式及隐蔽瑕疵的处理。' },
    { title: '包装与运输', body: '约定包装标准、标记要求、运输责任与保险安排，以及易损货物的特殊保护措施。' },
    { title: '违约责任', body: '分别约定逾期交货、逾期付款、质量不符的责任方式，并设置违约金与赔偿总额上限。' },
    { title: '所有权保留', body: '如约定所有权保留，应明确保留至哪一期款项、是否办理登记及出卖人的取回程序。' },
    { title: '保密与知识产权', body: '约定技术资料与商业秘密的保密义务，以及货物所涉知识产权的权利担保。' },
    { title: '争议解决与其他', body: '明确争议解决方式（诉讼或仲裁择一）、合同份数、生效条件及附件效力。' },
  ],
  lease: [
    { title: '当事人与租赁物', body: '写明出租方、承租方信息及租赁物坐落、面积、权属证书编号与附属设施清单。' },
    { title: '租赁期限', body: '约定起止日期、免租期及续租条件；租赁期限超过 20 年的部分无效。' },
    { title: '租金与支付', body: '明确租金标准、支付周期、支付方式、收款账户及逾期付款的违约责任。' },
    { title: '押金及退还', body: '约定押金金额、抵扣范围、退还条件与退还期限，退还时不得无故扣减。' },
    { title: '交付与验收', body: '写明租赁物交付时的状态、双方交接确认手续及水电物业费用的结清时点。' },
    { title: '使用与维修', body: '约定租赁物用途、日常维修责任与主体结构维修义务的分担。' },
    { title: '转租与装修', body: '转租须经出租人书面同意；装修、添附的审批、费用承担、归属与拆除复原。' },
    { title: '解除与收回', body: '约定解除条件、提前退租的处理、腾退期限及逾期腾退的占用费标准。' },
    { title: '违约责任', body: '分别约定出租方不能交付、承租方欠租、损坏租赁物等情形下的责任承担。' },
    { title: '优先购买与优先承租', body: '出租人出售租赁物的，应提前通知承租人，承租人享有同等条件下的优先购买权。' },
    { title: '争议解决与其他', body: '争议解决方式、通知送达地址、合同份数及生效条件。' },
  ],
  service: [
    { title: '当事人信息', body: '委托方与受托方的基本信息、联系人及有效送达地址。' },
    { title: '服务范围与成果', body: '逐项列明服务内容、交付成果的形式、数量、技术标准及交付时间表。' },
    { title: '服务期限与地点', body: '约定服务起止时间、履行地点及双方协作配合事项。' },
    { title: '服务费用与支付', body: '明确费用总额、计费方式、各期付款比例与付款前提（提交成果、验收合格、开具发票）。' },
    { title: '验收标准与程序', body: '约定可量化的验收标准、验收期限、验收组织方式及不合格的整改与复验。' },
    { title: '双方权利义务', body: '委托方提供资料与配合，受托方按约定投入人员与设备并保证服务质量。' },
    { title: '知识产权归属', body: '明确成果权属、背景知识产权保留、许可范围及第三方素材的授权责任。' },
    { title: '保密与数据', body: '双方对履约中知悉的信息保密；涉及个人信息的应约定处理目的、范围与安全措施。' },
    { title: '违约与解除', body: '约定逾期交付、成果不合格、逾期付款的责任，以及解除后的结算与成果交付。' },
    { title: '争议解决与其他', body: '争议解决方式、不可抗力、通知送达及合同生效条件。' },
  ],
  labor: [
    { title: '当事人信息', body: '用人单位名称、住所、法定代表人与劳动者姓名、身份证号、住址、联系方式。' },
    { title: '合同期限', body: '明确合同类型（固定期限、无固定期限、以完成一定工作任务为期限）及起止日期。' },
    { title: '工作内容与地点', body: '约定岗位、工作职责、工作地点及用人单位合理调整岗位的条件。' },
    { title: '工作时间与休息休假', body: '明确工时制度、休息日、法定节假日及加班审批与调休安排。' },
    { title: '劳动报酬', body: '约定工资构成、支付周期、支付日期、加班费计算基数及调整机制。' },
    { title: '社会保险与福利', body: '用人单位依法为劳动者缴纳社会保险与住房公积金，并约定补充福利。' },
    { title: '劳动保护与职业培训', body: '提供符合国家标准的劳动条件与防护用品，约定职业培训与保密培训。' },
    { title: '保密与竞业限制', body: '约定保密范围与期限；约定竞业限制的，须同时约定按月支付的经济补偿。' },
    { title: '合同解除与终止', body: '约定协商解除、劳动者解除与用人单位解除的情形、程序及经济补偿。' },
    { title: '违约责任', body: '约定违反服务期、竞业限制、保密义务的违约责任，不得约定违法的违约金。' },
    { title: '争议解决与其他', body: '约定劳动争议处理程序（协商、调解、仲裁、诉讼）及合同生效条件。' },
  ],
  loan: [
    { title: '当事人信息', body: '出借人与借款人的基本信息、联系方式及收款账户。' },
    { title: '借款金额与用途', body: '明确借款本金数额（大小写）、币种及借款用途，禁止挪作他用。' },
    { title: '借款期限', body: '约定借款起止日期、展期条件及到期一次性或分期还款安排。' },
    { title: '利率与利息', body: '明确利率标准、计息方式、付息周期，利率不得违反国家关于民间借贷利率上限的规定。' },
    { title: '放款与还款', body: '约定放款时间、放款方式、还款账户及还款顺序。' },
    { title: '提前还款', body: '约定借款人提前还款的条件、通知期限及是否支付补偿金。' },
    { title: '担保安排', body: '约定保证、抵押、质押等担保方式、担保范围及担保登记办理义务。' },
    { title: '违约责任', body: '约定逾期还款的罚息标准、是否计算复利及出借人实现债权的费用承担。' },
    { title: '争议解决', body: '明确管辖法院或仲裁机构，并约定送达地址。' },
    { title: '其他', body: '约定合同生效条件、份数、通知方式及债权转让的限制或通知义务。' },
  ],
  general: [
    { title: '当事人信息', body: '双方名称、住所、法定代表人、联系方式及送达地址。' },
    { title: '合同标的', body: '明确交易对象、范围、规格与数量，附件作为合同组成部分。' },
    { title: '双方权利义务', body: '逐项约定各方主要义务、协作事项及履行标准。' },
    { title: '价款与支付', body: '约定金额、计价方式、税费承担、支付节点与结算凭证。' },
    { title: '履行期限与地点', body: '明确起止时间、履行地点、交付或服务方式及验收安排。' },
    { title: '违约责任', body: '约定各类违约情形对应的责任方式、违约金标准与赔偿范围上限。' },
    { title: '保密条款', body: '约定保密信息范围、保密期限、例外情形及违约后果。' },
    { title: '不可抗力', body: '约定不可抗力的范围、通知与证明义务及合同解除后的处理。' },
    { title: '争议解决', body: '诉讼或仲裁择一，并明确管辖机构与适用法律。' },
    { title: '生效与其他', body: '约定生效条件、合同份数、附件效力、变更与转让限制。' },
  ],
};

/** 取某类合同的标准条款骨架；未知类型回落到通用骨架 */
function scaffoldFor(type) {
  const list = SCAFFOLD[type] || SCAFFOLD.general;
  return list.map((c, i) => ({
    head: SCAFFOLD_ORDINALS[i] || ('第 ' + (i + 1) + ' 条'),
    title: c.title,
    body: c.body,
  }));
}

/* ─────────────────────────────────────────────
   H. 关键节点抽取：交付 / 验收 / 付款 / 质保 / 期限
   ───────────────────────────────────────────── */

const _MS_KINDS = [
  { kind: 'delivery', name: '交付', re: /(交付|交货|供货|发货|提货)/ },
  { kind: 'accept', name: '验收', re: /(验收|检验|初验|终验)/ },
  { kind: 'pay', name: '付款', re: /(付款|支付|付清|预付|价款|结算)/ },
  { kind: 'warranty', name: '质保期届满', re: /(质保|保修|缺陷责任期)/ },
  { kind: 'term', name: '合同期限', re: /(合同期限|有效期|租赁期|服务期|借款期限)/ },
];

/** 在字符串里找「离参照点最近」的节点关键词；pickLast=true 取最靠后的一个 */
function _msNearest(str, pickLast) {
  let best = null;
  let bestAt = pickLast ? -1 : Infinity;
  for (const k of _MS_KINDS) {
    const re = new RegExp(k.re.source, 'g');
    let m;
    while ((m = re.exec(str))) {
      if (!m[0]) { re.lastIndex++; continue; }
      const at = pickLast ? m.index + m[0].length : m.index;
      if (pickLast ? at > bestAt : at < bestAt) {
        bestAt = at;
        best = k;
      }
    }
  }
  return best;
}

/** 从一段上下文里判断节点类型：先看日期之后的文字（越近越可信），再看之前的 */
function _msKindOf(before, after) {
  return _msNearest(after, false) || _msNearest(before, true);
}

/** 补零 */
function _msPad(n) {
  return (n < 10 ? '0' : '') + n;
}

/** 数字日期 → YYYY-MM-DD */
function _msFmt(y, mo, d) {
  return y + '-' + _msPad(mo) + '-' + _msPad(d);
}

/** 日期加 N 天（用 UTC 计算，避免时区与夏令时干扰） */
function _msAddDays(y, mo, d, n) {
  const t = Date.UTC(y, mo - 1, d) + n * 86400000;
  const dt = new Date(t);
  return _msFmt(dt.getUTCFullYear(), dt.getUTCMonth() + 1, dt.getUTCDate());
}

/** 抽取合同关键节点：返回 [{name, date, raw, kind}]，按日期升序 */
function extractMilestones(text) {
  const src = String(text == null ? '' : text);
  const out = [];
  if (!src.trim()) return out;

  const dates = _cpDates(src);

  // 签订日：用作「签订后 N 日」的换算基准
  let sign = null;
  {
    const re = /(?:签订|签署)(?:日期|时间|之日|日)?[^。；\n]{0,10}?(\d{4})\s*[年\/\-.]\s*(\d{1,2})\s*[月\/\-.]\s*(\d{1,2})/;
    const m = re.exec(src);
    if (m) {
      sign = { y: parseInt(m[1], 10), mo: parseInt(m[2], 10), d: parseInt(m[3], 10) };
    } else {
      const re2 = /(\d{4})\s*[年\/\-.]\s*(\d{1,2})\s*[月\/\-.]\s*(\d{1,2})\s*日?[^。；\n]{0,8}?(?:签订|签署)/;
      const m2 = re2.exec(src);
      if (m2) sign = { y: parseInt(m2[1], 10), mo: parseInt(m2[2], 10), d: parseInt(m2[3], 10) };
    }
  }

  const add = (name, date, raw, kind) => {
    const d = String(date || '');
    const key = kind + '|' + d + '|' + String(raw || '').trim();
    for (const x of out) {
      if (x.__key === key) return;
      if (d && x.kind === kind && x.date === d) return;   // 同一天同类去重
    }
    out.push({ name: name, date: d, raw: String(raw || '').replace(/\s+/g, ' ').trim().slice(0, 80), kind: kind, __key: key });
  };

  // ① 绝对日期：看日期前后各 18/20 字，判断它属于哪个节点
  for (const dt of dates) {
    const before = src.slice(Math.max(0, dt.index - 24), dt.index);
    const after = src.slice(dt.end, dt.end + 24);
    const k = _msKindOf(before, after);
    if (!k) continue;
    add(k.name, _msFmt(dt.y, dt.mo, dt.d), (before.slice(-8) + dt.raw + after.slice(0, 12)).trim(), k.kind);
  }

  // ② 相对期限：签订后 N 个工作日 / 收到货物后 N 日内 / 验收合格后 N 日内
  const relRe = /(\d+)\s*(个工作日|工作日|日|天|个月|月)(内|以内|后)?/g;
  let rm;
  while ((rm = relRe.exec(src))) {
    const before = src.slice(Math.max(0, rm.index - 24), rm.index);
    const after = src.slice(rm.index + rm[0].length, rm.index + rm[0].length + 24);
    if (!/(内|以内|后|届满|止)/.test(rm[0] + after)) continue;
    const k = _msKindOf(before, after);
    if (!k) continue;

    const n = parseInt(rm[1], 10);
    if (!Number.isFinite(n)) continue;
    const unit = rm[2];
    const rawStart = Math.max(0, rm.index - 10);
    const raw = src.slice(rawStart, rm.index + rm[0].length).trim();

    let date = '';
    if (sign && /签订|签署|本合同生效/.test(before)) {
      let days = n;
      if (unit === '个工作日' || unit === '工作日') days = Math.round(n * 1.4);
      else if (unit === '个月' || unit === '月') days = n * 30;
      date = _msAddDays(sign.y, sign.mo, sign.d, days);
    }
    add(k.name, date, raw, k.kind);
  }

  // ③ 合同期限起止：「自 X 至 Y」
  for (let k = 0; k + 1 < dates.length; k++) {
    const between = src.slice(dates[k].end, dates[k + 1].index);
    if (between.length > 8 || !/(至|到|~|～|—|－)/.test(between)) continue;
    add('合同期限', _msFmt(dates[k].y, dates[k].mo, dates[k].d),
      src.slice(dates[k].index, dates[k].end).trim(), 'term');
    add('合同期限届满', _msFmt(dates[k + 1].y, dates[k + 1].mo, dates[k + 1].d),
      src.slice(dates[k + 1].index, dates[k + 1].end).trim(), 'term');
  }

  // 去掉「同题材但有日期」的重复空条目：raw 互相包含就认为是同一条被抽了两次
  for (let i = out.length - 1; i >= 0; i--) {
    const a = out[i];
    if (a.date) continue;
    for (const b of out) {
      if (!b.date || b === a) continue;
      const ra = a.raw, rb = b.raw;
      if (!ra || !rb) continue;
      if (ra === rb || rb.indexOf(ra) >= 0 || ra.indexOf(rb) >= 0) { out.splice(i, 1); break; }
    }
  }

  // 排序：有日期的按日期升序，没有日期的排在后面
  out.sort((a, b) => {
    if (a.date && b.date) return a.date < b.date ? -1 : (a.date > b.date ? 1 : 0);
    if (a.date) return -1;
    if (b.date) return 1;
    return 0;
  });

  return out.map((x) => ({ name: x.name, date: x.date, raw: x.raw, kind: x.kind }));
}
