/* ══════════════════════════════════════════════════════════
   rules.js — 合同审查规则库
   每条规则：在条款内匹配 → 命中即产出「问题 + 依据 + 建议」
   分级：high 高危（可能无效/重大不利） / mid 中危（谈判必改）
        low 提示（建议补充）
   ══════════════════════════════════════════════════════════ */

const MFL = '中华人民共和国民法典';
const LCL = '中华人民共和国劳动合同法';

/** 从条款文本里抽取百分比 */
function pctOf(m) {
  const v = parseFloat(m);
  return Number.isFinite(v) ? v : null;
}

/** 判断该条是否偏向对方（用于管辖/违约金等规则） */
function isOpponentSide(word, stance) {
  if (stance === 'partyA') return word === '乙方' || word === '供方' || word === '卖方' || word === '承租方';
  if (stance === 'partyB') return word === '甲方' || word === '需方' || word === '买方' || word === '出租方';
  return false;
}

/* ─────────────────────────────────────────────
   条款级规则
   ───────────────────────────────────────────── */

const REVIEW_RULES = [

  /* ── 1. 违约金比例过高 ── */
  {
    id: 'penalty-rate',
    level: 'high',
    name: '违约金比例过高，超出部分可能不被支持',
    category: '违约责任',
    basis: [{ law: MFL, no: 585 }],
    scan(clause, ctx) {
      const out = [];
      const body = clause.body;
      const seen = new Set();

      // 按日计算的违约金：认「每…日」「按日」「日万分之X」「每天」等写法
      const isDailyLike = /每[^。；\n]{0,6}(日|天)|按日|按天|日万分|日千分|每日|每天|逐日/.test(body);
      // 中文百分比 → 百分数：万分之三=0.03%，千分之五=0.5%
      const cnPct = (s) => {
        const m = s.match(/(万|千)分之([零一二三四五六七八九十百千两]+)/);
        if (!m) return null;
        const num = cn2num(m[2]);
        if (!Number.isFinite(num)) return null;
        return m[1] === '万' ? num / 10000 * 100 : num / 1000 * 100;
      };
      const pushOne = (pct, excerpt, spanStart, spanLen, daily) => {
        if (seen.has(excerpt)) return;
        seen.add(excerpt);
        if (daily) {
          // 按日：日万分之五=0.05% 属正常上限；≥0.1%（日千分之一及以上）才算过高
          if (pct < 0.1) return;
          out.push({
            clause, excerpt,
            why: `约定按日 ${excerpt} 计付违约金，折算约日 ${pct}%（年化约 ${(pct * 365).toFixed(0)}%），远超实际损失，属于「过分高于造成的损失」。依《民法典》第 585 条第 2 款，违约方可请求法院或仲裁机构予以适当减少。`,
            advice: `建议将日违约金降至「合同总价款的万分之五」以内，并约定「违约金累计不超过合同总价款的 20%」。`,
            span: [clause.start + spanStart, clause.start + spanStart + spanLen],
          });
        } else {
          if (pct <= 30) return;
          out.push({
            clause, excerpt,
            why: `约定违约金比例（或上限）为 ${pct}%。一般认为超过实际损失 30% 即可能被认定为「过分高于损失」而被酌减。`,
            advice: `建议约定为「合同总价款的 20%」以内，并附加「以实际损失为限，不足部分另行赔偿」的兜底表述。`,
            span: [clause.start + spanStart, clause.start + spanStart + spanLen],
          });
        }
      };

      // ① 阿拉伯数字 % 的违约金：双向都认
      //   「违约金 X%」「逾期…X%」 以及 「X% 的违约金」
      const re1 = /(违约金|逾期)[^。；\n]{0,40}?(\d+(?:\.\d+)?)\s*%/g;
      let m;
      while ((m = re1.exec(body))) {
        const pct = pctOf(m[2]);
        if (pct == null) continue;
        const before = m[0].slice(0, m[0].indexOf(m[2]));
        if (/(累计|上限|最高|总额|不超过|不高于)/.test(before)) continue;
        pushOne(pct, m[0].trim(), m.index, m[0].length, isDailyLike);
      }
      const re2 = /(\d+(?:\.\d+)?)\s*%\s*(的)?\s*(违约金|作为违约金)/g;
      while ((m = re2.exec(body))) {
        const pct = pctOf(m[1]);
        if (pct == null) continue;
        pushOne(pct, m[0].trim(), m.index, m[0].length, isDailyLike);
      }

      // ② 中文百分比：日万分之X / 日千分之X
      if (isDailyLike) {
        const cnRe = /(万|千)分之([零一二三四五六七八九十百千两]+)/g;
        while ((m = cnRe.exec(body))) {
          const p = cnPct(m[0]);
          if (p == null) continue;
          pushOne(p, m[0].trim(), m.index, m[0].length, true);
        }
      }

      // ③ 累计上限过高（「累计不超过 X%」，X>30 即过高）
      const capRe = /(累计|上限|最高|总额|不超过|不高于)[^。；\n]{0,24}?(\d+(?:\.\d+)?)\s*%/g;
      while ((m = capRe.exec(body))) {
        const pct = pctOf(m[2]);
        if (pct != null && pct > 30 && /违约/.test(body)) {
          pushOne(pct, m[0].trim(), m.index, m[0].length, false);
        }
      }
      return out;
    },
  },

  /* ── 2. 定金超 20% ── */
  {
    id: 'deposit-cap',
    level: 'high',
    name: '定金比例超过法定上限 20%',
    category: '违约责任',
    basis: [{ law: MFL, no: 586 }],
    scan(clause) {
      const out = [];
      const re = /定金[^。；\n]{0,40}?(\d+(?:\.\d+)?)\s*%/g;
      let m;
      while ((m = re.exec(clause.body))) {
        const pct = pctOf(m[1]);
        if (pct != null && pct > 20) {
          out.push({
            clause, excerpt: m[0].trim(),
            why: `约定定金为 ${pct}%，超过主合同标的额 20% 的部分不产生定金效力（《民法典》第 586 条）。超出部分只能作为预付款处理，不适用定金罚则。`,
            advice: `将定金比例调整为不超过主合同标的额的 20%；超出的金额改称「预付款」，并单独约定其退还与抵扣规则。`,
            span: [clause.start + m.index, clause.start + m.index + m[0].length],
          });
        }
      }
      return out;
    },
  },

  /* ── 3. 定金与违约金并用 ── */
  {
    id: 'deposit-plus-penalty',
    level: 'high',
    name: '定金罚则与违约金并用，存在被认定重复救济的风险',
    category: '违约责任',
    basis: [{ law: MFL, no: 588 }],
    scan(clause) {
      const b = clause.body;
      const combo = /(没收定金|双倍返还定金|不予返还定金)[^。；\n]{0,40}(违约金)|(违约金)[^。；\n]{0,40}(没收定金|双倍返还定金)/;
      const m = b.match(combo);
      if (!m) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: '同一违约行为同时适用定金罚则与违约金，依《民法典》第 588 条，守约方只能择一主张，不能并用。条款若写成「没收定金并另行主张违约金」，该约定在争议中很可能被认定无效或只能择一执行，威慑效果被高估。',
        advice: '改为「违约方适用定金罚则后，守约方不得再就同一违约行为主张违约金；定金不足以弥补损失的，可就不足部分另行主张赔偿」，把择一关系写清楚，避免条款落空。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 4. 争议解决方式冲突 ── */
  {
    id: 'dispute-conflict',
    level: 'high',
    name: '同时约定诉讼与仲裁，争议解决条款可能无效',
    category: '争议解决',
    basis: [{ law: MFL, no: 470 }],
    scan(clause) {
      const b = clause.body;
      const hasArb = /仲裁/.test(b);
      const hasCourt = /(人民法院|起诉|诉讼)/.test(b);
      if (!(hasArb && hasCourt)) return [];
      const m = b.match(/[^。；\n]{0,30}(仲裁|人民法院|起诉|诉讼)[^。；\n]{0,40}/);
      return [{
        clause, excerpt: (m ? m[0] : b).trim().slice(0, 120),
        why: '同一条款内既约定向法院起诉、又约定提交仲裁机构仲裁。仲裁与诉讼是互斥的争议解决方式，约定不明时仲裁条款可能被认定无效，最终仍回到法院管辖，且白白增加管辖争议的时间成本。',
        advice: '二选一，删掉另一种。倾向仲裁就写「提交××仲裁委员会按其届时有效的仲裁规则进行仲裁，仲裁裁决为终局的，对双方均有约束力」；倾向诉讼就写「向甲方住所地有管辖权的人民法院提起诉讼」，并注意级别管辖与专属管辖的限制。',
        span: [clause.start, clause.start + Math.min(b.length, 120)],
      }];
    },
  },

  /* ── 5. 格式条款无效情形 ── */
  {
    id: 'unfair-terms',
    level: 'high',
    name: '单方解释权／概不退换等条款，属于典型的无效格式条款',
    category: '格式条款',
    basis: [{ law: MFL, no: 497 }],
    scan(clause) {
      const patterns = [
        { re: /最终解释权(归|由)[^。；\n]{0,20}/, note: '「最终解释权归一方所有」排除了对方对合同的理解与解释权，属于加重对方责任、排除对方主要权利的情形。' },
        { re: /(概不负责|概不退换|概不退款|一律不予退还)/, note: '「概不负责／概不退换」属于免除自身责任、排除对方主要权利的表述。' },
        { re: /(不承担任何(法律)?责任|免除(本?公司|甲方|乙方)?全部责任)/, note: '概括性免除自身全部责任的条款，在造成对方人身损害或故意、重大过失致财产损失时无效。' },
      ];
      const out = [];
      for (const p of patterns) {
        const m = clause.body.match(p.re);
        if (m) {
          out.push({
            clause, excerpt: m[0].trim(),
            why: `${p.note}依《民法典》第 497 条，此类格式条款无效；且依第 496 条，提供格式条款一方对免除或减轻其责任等异常条款负有提示和说明义务，未履行该义务的，对方可主张该条款不成为合同内容。`,
            advice: '删除该表述。确需保留解释规则的，改为「本合同条款的理解发生争议时，双方应按照合同目的、交易习惯及诚实信用原则协商确定」，并把免责范围限定在「因不可抗力或对方原因造成的损失」。',
            span: [clause.start + m.index, clause.start + m.index + m[0].length],
          });
        }
      }
      return out;
    },
  },

  /* ── 6. 单方变更权 ── */
  {
    id: 'unilateral-change',
    level: 'high',
    name: '赋予一方单方变更合同内容的权利',
    category: '权利义务对等',
    basis: [{ law: MFL, no: 543 }, { law: MFL, no: 470 }],
    scan(clause) {
      const m = clause.body.match(/(有权|可)[^。；\n]{0,12}(单方|自行|随时)[^。；\n]{0,8}(变更|调整|修改|决定|解释)[^。；\n]{0,24}/)
        || clause.body.match(/(单方|自行|随时)[^。；\n]{0,8}(变更|调整|修改|决定|解释)[^。；\n]{0,24}/);
      if (!m) return [];
      if (/协商一致|双方书面/.test(clause.body)) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: '合同内容的变更原则上需双方协商一致（《民法典》第 543 条）。约定一方可单方调整价格、交期、服务范围等实质性内容，实质上把合同变成了「附随意变更权的承诺」，对方可主张该约定显失公平，实务中亦极易引发纠纷。',
        advice: '改为「任何一方需变更本合同内容的，应提前 15 日书面通知对方，经双方书面确认后生效；未能达成一致的，按原约定继续履行」。若确需保留调价机制，应绑定客观触发条件（如原材料价格指数波动超过 10%），并约定调整上限。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 7. 单方解除权不对等 ── */
  {
    id: 'unilateral-terminate',
    level: 'mid',
    name: '单方解除权仅赋予一方，权利义务不对等',
    category: '权利义务对等',
    basis: [{ law: MFL, no: 563 }, { law: MFL, no: 565 }],
    scan(clause, ctx) {
      const b = clause.body;
      if (!/解除|终止/.test(b)) return [];
      const oneSide = b.match(/(甲方|乙方|供方|需方|出租方|承租方)[^。；\n]{0,6}(有权|可)[^。；\n]{0,10}(随时|单方|任何时候)?[^。；\n]{0,6}(解除|终止)[^。；\n]{0,20}/)
        || b.match(/(甲方|乙方|供方|需方|出租方|承租方)(单方|随时)[^。；\n]{0,6}(解除|终止)[^。；\n]{0,20}/);
      if (!oneSide) return [];
      const party = oneSide[1];
      const mutual = /双方(均)?(有权|可)/.test(b) || /任何一方/.test(b);
      if (mutual) return [];
      const opponent = isOpponentSide(party, ctx.stance);
      return [{
        clause, excerpt: oneSide[0].trim(),
        why: `仅「${party}」享有解除权，对方没有对应的退出机制${opponent ? '，且该方为你的相对方，属于明显不利条款' : ''}。一旦对方随时解除，已投入的成本（备货、人力、专用设备）将难以收回；同时法定解除权（第 563 条）并不因此被排除，条款实际只单边放大了对方的选择权。`,
        advice: '改为对等条款：「有下列情形之一的，任何一方有权书面通知解除本合同：……（列举具体情形，如逾期履行超过 30 日、根本违约等）」，并补充解除后的结算、已交付部分的处理与损失赔偿安排。',
        span: [clause.start + oneSide.index, clause.start + oneSide.index + oneSide[0].length],
      }];
    },
  },

  /* ── 8. 空白项未填写 ── */
  {
    id: 'blank-fields',
    level: 'high',
    name: '存在未填写的空白项，签署前必须补齐',
    category: '签署完整性',
    basis: [],
    scan(clause) {
      const out = [];
      const res = [
        { re: /_{2,}/g, label: '下划线空白' },
        { re: /[（(]\s{2,}[)）]/g, label: '空括号' },
        { re: /(XX+|××+|\?\?+)/g, label: '占位符' },
        { re: /[（(]\s*[）)]/g, label: '空括号' },
      ];
      for (const r of res) {
        let m;
        while ((m = r.re.exec(clause.body))) {
          out.push({
            clause, excerpt: m[0].trim() || r.label,
            why: `条款中留有${r.label}，属于待填内容。空白条款在签署后极易被单方填写，产生「阴阳合同」或内容争议；若涉及金额、期限、数量等要素，还可能被认定为约定不明，需依《民法典》第 510、511 条补充解释，结果未必有利于你。`,
            advice: '签署前逐项填实；确实暂无法确定的，划线注销并由双方在修改处签章确认，不要留白。',
            span: [clause.start + m.index, clause.start + m.index + Math.max(m[0].length, 2)],
          });
          if (out.length > 6) return out;
        }
      }
      return out;
    },
  },

  /* ── 9. 验收期限过短 / 视为合格 ── */
  {
    id: 'acceptance-short',
    level: 'mid',
    name: '验收期限过短且默认视为合格',
    category: '质量与验收',
    basis: [{ law: MFL, no: 621 }, { law: MFL, no: 622 }],
    scan(clause) {
      const b = clause.body;
      if (!/验收|检验/.test(b)) return [];
      const dayM = b.match(/(\d+)\s*(日|天|个工作日)内?[^。；\n]{0,10}(验收|提出异议|书面异议)/);
      const deemed = /视为(验收)?合格|未提出异议[^。；\n]{0,10}视为/.test(b);
      if (!deemed) return [];
      const days = dayM ? parseInt(dayM[1], 10) : null;
      if (days && days > 15) return [];
      const excerpt = dayM ? dayM[0] : (b.match(/[^。；\n]{0,20}视为(验收)?合格[^。；\n]{0,10}/) || [''])[0];
      return [{
        clause, excerpt: excerpt.trim(),
        why: `约定的检验期限${days ? `仅 ${days} 天` : '过短'}，并附「逾期未提出异议视为合格」。依《民法典》第 621 条，约定检验期限过短的，视为对外观瑕疵的异议期间；对隐蔽瑕疵，买受人仍可在合理期限内提出。但「视为合格」的表述会把举证压力转移给你，一旦错过期限，质量索赔将非常被动。`,
        advice: `将检验期延长至「收到货物后 15 个工作日内」，并区分外观瑕疵与隐蔽瑕疵：「外观瑕疵应在签收后 15 日内提出；隐蔽瑕疵在发现后 7 日内提出，且不受前述期限限制，但最迟不超过质保期届满」。同时删除无条件的「视为合格」。`,
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },

  /* ── 10. 验收标准由一方单方确定 ── */
  {
    id: 'acceptance-unilateral',
    level: 'mid',
    name: '验收标准以一方出具的检验报告为准',
    category: '质量与验收',
    basis: [{ law: MFL, no: 511 }, { law: MFL, no: 621 }],
    scan(clause) {
      // 认「以甲方/乙方…（检验报告/标准/要求/确认）为准」的单方验收标准
      const m = clause.body.match(/以(甲方|乙方|供方|需方|卖方|买方|出租方|承租方)[^。；\n]{0,12}(的)?[^。；\n]{0,12}(报告|标准|要求|确认|数据|意见|检验|检测|验收)(为|作为)准/)
        || clause.body.match(/(验收|质量|技术)[^。；\n]{0,12}(以|按)(甲方|乙方|供方|需方)[^。；\n]{0,12}(要求|标准|确认|意见)(为|作为)准/);
      if (!m) return [];
      const party = (m[1] && /(甲方|乙方|供方|需方|卖方|买方|出租方|承租方)/.test(m[1]) && m[1])
        || (m[3] && /(甲方|乙方|供方|需方)/.test(m[3]) && m[3]);
      if (!party) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: `验收标准由「${party}」单方出具的报告或要求确定，等于把质量判定权完全交给一方，对方丧失了独立检验与异议的空间。一旦发生质量争议，这份「自证」很难被采信，条款实际无法起到定分止争的作用。`,
        advice: '改为「以双方共同封样或双方认可的第三方检测机构（如 SGS、××质检院）出具的检测报告为准；检测费用由责任方承担，双方均无责任时各半承担」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 11. 赔偿范围无限扩张 / 无责任上限 ── */
  {
    id: 'damages-unlimited',
    level: 'mid',
    name: '损失赔偿范围扩张或缺少责任上限',
    category: '违约责任',
    basis: [{ law: MFL, no: 584 }],
    scan(clause) {
      const b = clause.body;
      // 情形一：赔偿范围写成「一切/间接/可得利益」等
      const m = b.match(/(一切|全部|所有)损失|间接损失|可得利益|预期利益|商誉损失/);
      if (m) {
        const seg = b.match(/[^。；\n]{0,60}(一切|全部|所有)损失[^。；\n]{0,60}/) ||
                    b.match(/[^。；\n]{0,60}(间接损失|可得利益)[^。；\n]{0,60}/);
        return [{
          clause, excerpt: (seg ? seg[0] : m[0]).trim().slice(0, 140),
          why: '依《民法典》第 584 条，赔偿额以违约方「订立合同时预见到或者应当预见到」的损失为限。约定赔偿「一切损失，包括间接损失、可得利益」，超出可预见规则的部分难以获支持；同时该表述通常是对等的，若你方违约，反而会成为对方索赔的抓手。',
          advice: '改为「违约方应赔偿守约方因此遭受的直接损失；赔偿总额以本合同总价款为限，但故意或重大过失造成的损失不受此限」，为责任设置上限（cap）。',
          span: [clause.start, clause.start + Math.min(b.length, 120)],
        }];
      }
      // 情形二：约定了赔偿/责任，但全文没有责任上限（cap），责任敞口
      if (/赔偿|赔偿责任|承担责任|违约[^。；\n]{0,6}(损失|责任)/.test(b) && /承担(全部|一切|所有)/.test(b)) {
        if (!/(以[^。；\n]{0,12}为限|上限|最高不超过|限额|封顶|cap)/.test(b)) {
          return [{
            clause, excerpt: (b.match(/[^。；\n]{0,40}承担(全部|一切|所有)[^。；\n]{0,30}/) || [''])[0].trim().slice(0, 100) || b.trim().slice(0, 60),
            why: '约定了赔偿责任，但没有设置赔偿总额上限，责任处于敞口状态。一旦发生重大违约，赔偿金额可能远超合同本身的对价，把一方的风险无限放大。',
            advice: '增加责任上限：「赔偿总额以本合同总价款（或 X 元）为限，但一方故意或重大过失造成的损失不受此限」，为赔偿责任设 cap，兼顾公平与可执行。',
            span: [clause.start, clause.start + Math.min(b.length, 100)],
          }];
        }
      }
      return [];
    },
  },

  /* ── 12. 预付比例过高 / 付款全前置 ── */
  {
    id: 'prepay-high',
    level: 'mid',
    name: '付款大幅前置或比例过高，付款与交付风险错配',
    category: '付款条件',
    basis: [{ law: MFL, no: 525 }, { law: MFL, no: 526 }],
    scan(clause, ctx) {
      const b = clause.body;
      if (!/预付|首付|签订后|定金|一次性|全额|付清|支付|付款/.test(b)) return [];

      // 情形一：明确「X% 预付/首付」或「预付 X%」或「签订后…支付 X%」，比例 >30%
      const m = b.match(/(\d+(?:\.\d+)?)\s*%\s*[^。；\n]{0,4}(预付|首付|定金)/)
        || b.match(/(预付|首付)[^。；\n]{0,12}?(\d+(?:\.\d+)?)\s*%/)
        || b.match(/(签订|签署)[^。；\n]{0,16}?支付[^。；\n]{0,20}?(\d+(?:\.\d+)?)\s*%/);
      if (m) {
        // 取百分比数字（不同分支数字所在分组不同）
        let pct;
        if (m[1] != null && /^\d/.test(m[1])) pct = pctOf(m[1]);
        else pct = pctOf(m[2]);
        if (pct != null && pct > 30) {
          return [{
            clause, excerpt: m[0].trim(),
            why: `约定先付 ${pct}%，剩余款项在交付/验收后支付。付款义务大幅前置而交付在后，一旦对方迟延交付或交付不合格，你方将同时承担资金占用与追偿成本。依《民法典》第 526 条，先履行一方履行不符合约定时，后履行方有权拒绝其相应的履行请求，但前提是你在合同中保留了拒付/暂缓付款的权利。`,
            advice: `将预付比例降至 30% 以内，改为「30% 预付 + 60% 验收合格后 30 日内 + 10% 质保金（质保期满无息退还）」，并增加「乙方未按约定交付的，甲方有权暂停后续付款且不构成违约」。`,
            span: [clause.start + m.index, clause.start + m.index + m[0].length],
          }];
        }
      }

      // 情形二：一次性/全额/签订后即付清，没有「交付/验收后再付」和「质保金」
      if (/(一次性|全额|全部(合同)?价款|付清|结清)/.test(b) && /(支付|付款|付清)/.test(b)) {
        const noTail = !/(验收|交付|到货|质保|保证金|尾款|余款)[^。；\n]{0,12}(后|合格|完毕|届满)/.test(b);
        if (noTail) {
          return [{
            clause, excerpt: (b.match(/[^。；\n]{0,40}(一次性|全额|全部(合同)?价款|付清)[^。；\n]{0,30}/) || [''])[0].trim().slice(0, 100) || b.trim().slice(0, 60),
            why: '付款约定为签订后一次性（或全额）付清，交付、验收都排在付款之后，且没有预留质保金或尾款。一旦对方迟延交付或交付不合格，你方已全额付款，将失去「暂缓付款」这一最有力的制衡手段，追偿将非常被动。',
            advice: '改为分期付款：「30% 预付款 + 60% 验收合格后 30 日内支付 + 10% 质保金（质保期满无息退还）」，并保留「未按期交付或验收不合格的，甲方有权暂停后续付款」的条款。',
            span: [clause.start, clause.start + Math.min(b.length, 100)],
          }];
        }
      }

      return [];
    },
  },

  /* ── 13. 竞业限制 ── */
  {
    id: 'noncompete',
    level: 'high',
    name: '竞业限制未约定经济补偿，条款难以约束对方',
    category: '劳动人事',
    basis: [{ law: LCL, no: 23 }, { law: LCL, no: 24 }],
    scan(clause) {
      const out = [];
      const b = clause.body;
      // 入口：认「竞业限制/竞业禁止」明确字眼，也认「离职后…不得从事…相竞争/同类业务」这类实质竞业条款
      const isNoncompete = /竞业限制|竞业禁止/.test(b)
        || /离职[^。；\n]{0,20}(不得|禁止)[^。；\n]{0,20}(从事|经营|受聘)[^。；\n]{0,10}(相竞争|同类|相同|竞争)/.test(b);
      if (!isNoncompete) return [];

      if (!/补偿/.test(clause.ctx.text)) {
        out.push({
          clause, excerpt: b.trim().slice(0, 100),
          why: '约定了竞业限制义务，但全文未见经济补偿约定。依《劳动合同法》第 23 条，用人单位需在竞业限制期限内按月给予经济补偿；未约定补偿的，劳动者履行后仍可主张补偿，且用人单位长期不支付补偿的，劳动者可请求解除竞业限制约定。条款看似约束了对方，实际缺乏对价，执行力很弱。',
          advice: '补充「竞业限制期限为离职后 2 年，公司按月支付经济补偿，标准为离职前十二个月平均工资的 30%（不低于当地最低工资标准），于每月 15 日前支付」。',
          span: [clause.start, clause.start + Math.min(b.length, 100)],
        });
      }

      // 期限检查：认「竞业限制…X年」或「离职后…X年（内）」
      const yr = b.match(/(?:竞业限制|竞业禁止|离职)[^。；\n]{0,40}?(\d+|[一二三四五六七八九十])\s*年/);
      if (yr) {
        const years = /^\d+$/.test(yr[1]) ? parseInt(yr[1], 10) : cn2num(yr[1]);
        if (Number.isFinite(years) && years > 2) {
          out.push({
            clause, excerpt: yr[0].trim(),
            why: `约定竞业限制期限 ${years} 年。依《劳动合同法》第 24 条，竞业限制期限不得超过 2 年，超过部分无效。`,
            advice: '直接改为 2 年，并将地域、行业范围限定为「与本单位生产或经营同类产品、从事同类业务的有竞争关系的其他用人单位」，避免因范围过宽被认定无效。',
            span: [clause.start + yr.index, clause.start + yr.index + yr[0].length],
          });
        }
      }
      return out;
    },
  },

  /* ── 14. 试用期约定 ── */
  {
    id: 'probation',
    level: 'high',
    name: '试用期期限超出法定上限',
    category: '劳动人事',
    basis: [{ law: LCL, no: 19 }, { law: LCL, no: 83 }],
    scan(clause) {
      const b = clause.body;
      const m = b.match(/试用期[^。；\n]{0,24}?(\d+|[一二三四五六七八九十]{1,3})\s*(个)?月/);
      if (!m) return [];
      const months = /^\d+$/.test(m[1]) ? parseInt(m[1], 10) : cn2num(m[1]);
      if (!Number.isFinite(months)) return [];

      // 合同期限：优先找「X年」，再找「X个月」
      let termYears = null;
      const tm = clause.ctx.text.match(/合同(期限|期)[^。；\n]{0,12}?(\d+|[一二三四五六七八九十]{1,3})\s*年/);
      if (tm) {
        termYears = /^\d+$/.test(tm[2]) ? parseInt(tm[2], 10) : cn2num(tm[2]);
      } else {
        const tm2 = clause.ctx.text.match(/合同(期限|期)[^。；\n]{0,12}?(\d+|[一二三四五六七八九十]{1,3})\s*(个)?月/);
        if (tm2) {
          const mon = /^\d+$/.test(tm2[2]) ? parseInt(tm2[2], 10) : cn2num(tm2[2]);
          termYears = Number.isFinite(mon) ? mon / 12 : null;  // 换算成年
        }
      }

      let limit;
      if (termYears != null) {
        limit = termYears >= 3 ? 6 : (termYears >= 1 ? 2 : 1);
      } else {
        limit = 6;
      }
      if (months <= limit) return [];

      return [{
        clause, excerpt: m[0].trim(),
        why: `约定试用期 ${months} 个月${termYears ? `，而合同期限约 ${termYears} 年` : ''}。依《劳动合同法》第 19 条，劳动合同期限三个月以上不满一年的，试用期不得超过一个月；一年以上不满三年的，不得超过二个月；三年以上固定期限和无固定期限的，不得超过六个月。超期部分无效，且依第 83 条，已履行超期部分需按转正工资标准支付赔偿金。`,
        advice: `将试用期调整为不超过 ${limit} 个月；同一用人单位与同一劳动者只能约定一次试用期，试用期应包含在劳动合同期限内。`,
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 15. 保密义务单向 ── */
  {
    id: 'nda-oneway',
    level: 'low',
    name: '保密义务仅约束一方',
    category: '保密',
    basis: [{ law: MFL, no: 501 }],
    scan(clause) {
      const b = clause.body;
      if (!/保密/.test(b)) return [];
      if (/双方(均|都|应)|相互|彼此|互相/.test(b)) return [];
      const m = b.match(/(乙方|甲方|供方|需方|卖方|买方|出租方|承租方|员工|雇员|劳动者)[^。；\n]{0,8}(应|须|应当|不得|承担)[^。；\n]{0,30}保密/)
        || b.match(/(乙方|甲方|供方|需方|卖方|买方|出租方|承租方|员工|雇员|劳动者)[^。；\n]{0,30}(负有|承担)[^。；\n]{0,8}(保密义务|保密责任)/)
        || b.match(/保密[^。；\n]{0,12}(义务|责任)[^。；\n]{0,4}(仅|只)?[^。；\n]{0,8}(由|归|限于)[^。；\n]{0,4}(乙方|甲方|供方|需方)/);
      if (!m) return [];
      const party = (m[1] || m[5] || '').trim();
      return [{
        clause, excerpt: m[0].trim(),
        why: `保密义务只写在「${party || '一方'}」身上。若信息是双向流动的（如技术合作、联合开发），单向保密条款会让对方在使用你方信息时缺乏约束。`,
        advice: '改为双向条款：「双方对因履行本合同知悉的对方商业秘密、技术资料及未公开的经营信息负有保密义务，未经对方书面同意不得向第三方披露或用于本合同之外的目的，保密期限自本合同签订之日起至该信息公开之日止。」',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 16. 保密期限过长 ── */
  {
    id: 'nda-forever',
    level: 'low',
    name: '保密期限约定为永久或过长',
    category: '保密',
    basis: [{ law: MFL, no: 501 }],
    scan(clause) {
      const m = clause.body.match(/(永久|长期|无限期)[^。；\n]{0,6}保密|保密[^。；\n]{0,10}(永久|无限期)(有效|存续)/);
      if (!m) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: '「永久保密」在实务中通常被限缩解释为「至该信息公开为止」，并非真能无限期。但期限不明确会带来执行与举证上的麻烦，尤其涉及员工离职后的保密义务。',
        advice: '改为「保密期限自知悉之日起至该信息进入公有领域之日止」，并区分商业秘密与一般保密信息，分别约定 2–5 年与公开为止。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 17. 管辖法院单方指定 ── */
  {
    id: 'venue',
    level: 'mid',
    name: '管辖法院约定在对方所在地',
    category: '争议解决',
    basis: [{ law: MFL, no: 470 }],
    scan(clause, ctx) {
      const m = clause.body.match(/(由|向|在)(甲方|乙方|供方|需方|卖方|买方|出租方|承租方)所在地[^。；\n]{0,12}(人民法院|法院)/);
      if (!m) return [];
      const party = m[2];
      const opponent = isOpponentSide(party, ctx.stance);
      if (!opponent) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: `管辖约定在「${party}」所在地，而你站在相对方立场。异地诉讼意味着差旅、律师出庭、证据调取成本都会上升，且实践中「主场优势」客观存在。`,
        advice: '争取改为「由被告住所地人民法院管辖」，或折中约定「由合同履行地人民法院管辖」；若谈判空间有限，可退让为「由甲方所在地法院管辖」并同步争取其他条款的补偿。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },

  /* ── 18. 自动续约 ── */
  {
    id: 'auto-renew',
    level: 'low',
    name: '约定自动续约，需注意退出机制',
    category: '合同期限',
    basis: [{ law: MFL, no: 470 }],
    scan(clause) {
      const m = clause.body.match(/自动(续约|续期|顺延|延期|延长)/);
      if (!m) return [];
      return [{
        clause, excerpt: (clause.body.match(/[^。；\n]{0,40}自动(续约|续期|顺延|延期|延长)[^。；\n]{0,30}/) || [m[0]])[0].trim(),
        why: '自动续约条款会把「到期终止」变成「默认继续」，容易在疏忽中形成新的合同期；若同时约定提前通知期（如提前 90 日书面通知不续约），错过窗口就只能再履行一期。',
        advice: '补充「任一方拟不续约的，应于期限届满前 30 日书面通知对方；未通知的，本合同按原条件续展一年，续展次数不超过两次」，把不确定性收窄。',
        span: [clause.start, clause.start + Math.min(clause.body.length, 100)],
      }];
    },
  },

  /* ── 19. 知识产权归属 ── */
  {
    id: 'ip-ownership',
    level: 'mid',
    name: '知识产权归属约定不明或过度概括',
    category: '知识产权',
    basis: [{ law: MFL, no: 470 }],
    scan(clause, ctx) {
      const b = clause.body;
      if (!/知识产权|著作权|专利权|商标/.test(b)) return [];
      if (/归属|所有权|权益归|许可|归(甲方|乙方|供方|需方|卖方|买方|出租方|承租方)(所有|享有)/.test(b)) return [];
      return [{
        clause, excerpt: b.trim().slice(0, 100),
        why: '提到了知识产权，但没有约定归谁所有、许可范围多大、是否可转授权。委托开发、承揽加工场景下，成果归属不清会直接导致权属争议（《民法典》第 859 条以下、《著作权法》第 19 条均要求以合同约定优先）。',
        advice: '写明：「基于本合同产生的全部成果（含源代码、设计图纸、文档、商标标识）的著作权及专利申请权归甲方所有；乙方在履行本合同前已拥有的既有知识产权仍归乙方，但授予甲方为使用交付成果所必需的、不可转让的永久许可。」',
        span: [clause.start, clause.start + Math.min(b.length, 100)],
      }];
    },
  },

  /* ── 20. 无限连带责任 ── */
  {
    id: 'joint-liability',
    level: 'mid',
    name: '约定无限连带责任，责任边界不清',
    category: '责任限制',
    basis: [{ law: MFL, no: 178 }],
    scan(clause) {
      const m = clause.body.match(/无限连带责任|连带(赔偿)?责任/);
      if (!m) return [];
      return [{
        clause, excerpt: (clause.body.match(/[^。；\n]{0,30}(无限连带责任|连带(赔偿)?责任)[^。；\n]{0,30}/) || [m[0]])[0].trim(),
        why: '连带责任意味着债权人可直接向任一责任人主张全部债务，无需先向主债务人追偿。合同中出现「无限连带」表述，通常会把你方的责任放大到超出自身过错与收益的范围。',
        advice: '明确责任份额与追偿顺序：「各方按过错比例承担相应责任；一方对外承担超出其份额的部分，有权向其他方追偿」，并考虑设置责任总额上限。',
        span: [clause.start, clause.start + Math.min(clause.body.length, 100)],
      }];
    },
  },

  /* ── 21. 金额缺少大写 ── */
  {
    id: 'amount-uppercase',
    level: 'low',
    name: '金额仅有小写，建议补充中文大写',
    category: '签署完整性',
    basis: [],
    scan(clause) {
      const b = clause.body;
      if (!/\d[\d,，]*\.?\d*\s*元/.test(b)) return [];
      // 已有大写金额表述的不再提示
      if (/大写/.test(b) || /[壹贰叁肆伍陆柒捌玖拾佰仟]/.test(b)) return [];
      const m = b.match(/\d[\d,，]*\.?\d*\s*元/);
      if (!m) return [];
      return [{
        clause, excerpt: m[0].trim(),
        why: '金额只写阿拉伯数字。小写数字易被涂改或产生歧义（如 1,200 元与 1200 元的表述差异、小数点位置），一旦发生争议，举证成本会显著上升。',
        advice: '同时标注中文大写，例如「人民币 600,000 元（大写：陆拾万元整）」，并约定「大小写不一致时以大写为准」。',
        span: [clause.start + m.index, clause.start + m.index + m[0].length],
      }];
    },
  },
];

/* ─────────────────────────────────────────────
   必备条款核对清单
   ───────────────────────────────────────────── */

const REQUIRED_CLAUSES = [
  { key: 'parties', name: '当事人信息', desc: '名称/姓名、住所、统一社会信用代码或身份证号、联系方式、法定代表人', test: (t) => /(甲方|乙方|委托人|受托人|买方|卖方|出租方|承租方|用人单位|劳动者)/.test(t) },
  { key: 'subject', name: '标的', desc: '货物、服务或工程的具体名称、规格型号、技术参数', test: (t) => /(标的|货物|产品|设备|服务内容|工程名称|项目名称)/.test(t) },
  { key: 'quantity', name: '数量', desc: '数量及计量单位，允许的溢短装比例', test: (t) => /(数量|台|件|套|吨|批|平方米|人月|工时)/.test(t) },
  { key: 'quality', name: '质量与验收', desc: '质量标准（国标/行标/封样）、检验方法、异议期限', test: (t) => /(质量|验收|检验|技术标准|合格标准)/.test(t) },
  { key: 'price', name: '价款或报酬', desc: '单价、总价、计价方式、是否含税、支付节点与方式', test: (t) => /(价款|总价|单价|价格|报酬|服务费|合同金额|结算)/.test(t) },
  { key: 'perform', name: '履行期限、地点与方式', desc: '交付时间、交付地点、运输方式、风险转移时点', test: (t) => /(交付|交货|履行期限|履行地|交货地点|交付地点|运输)/.test(t) },
  { key: 'breach', name: '违约责任', desc: '逾期履行、质量不符、拒付等情形下的责任承担方式', test: (t) => /违约/.test(t) },
  { key: 'dispute', name: '争议解决', desc: '明确约定仲裁机构或管辖法院（二者只能择一）', test: (t) => /(争议|纠纷)/.test(t) },
  { key: 'force', name: '不可抗力', desc: '不可抗力范围、通知与证明义务、免责后果与解除权', test: (t) => /不可抗力/.test(t) },
  { key: 'confidential', name: '保密条款', desc: '保密范围、期限、例外情形与违约后果', test: (t) => /保密/.test(t) },
  { key: 'notice', name: '通知与送达', desc: '送达地址、电子送达方式、地址变更的通知义务与视为送达规则', test: (t) => /(送达|通知地址|通讯地址)/.test(t) },
  { key: 'terminate', name: '合同解除', desc: '约定解除条件、解除程序与解除后的结算安排', test: (t) => /(解除|终止)/.test(t) },
  { key: 'ip', name: '知识产权归属', desc: '成果权属、既有权利保留、许可使用范围', test: (t) => /(知识产权|著作权|专利|商标)/.test(t), onlyFor: ['service', 'general', 'sale'] },
  { key: 'invoice', name: '发票与税费', desc: '发票类型（专票/普票）、税率、开票时间与税费承担方', test: (t) => /(发票|税费|含税|税率)/.test(t) },
  { key: 'transfer', name: '转让与分包限制', desc: '是否允许一方将合同权利义务转让或分包，需经对方书面同意', test: (t) => /(转让|分包|转包|再委托)/.test(t) },
];
