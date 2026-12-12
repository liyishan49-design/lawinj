/* ══════════════════════════════════════════════════════════
   draft.js — 法律文书模板与生成
   ══════════════════════════════════════════════════════════ */

const MFL_ = '中华人民共和国民法典';
const MSF_ = '中华人民共和国民事诉讼法';
const LCL_ = '中华人民共和国劳动合同法';
const ZCF_ = '中华人民共和国劳动争议调解仲裁法';

/** 多行文本 → 分条；style: cn=一、 paren=（一） num=1. */
function numbered(text, style = 'cn') {
  const items = String(text || '').split('\n').map(s => s.trim()).filter(Boolean);
  if (!items.length) return '';
  const CN = ['一', '二', '三', '四', '五', '六', '七', '八', '九', '十'];
  const indent = style === 'paren' ? '\u3000\u3000\u3000\u3000' : '\u3000\u3000';

  return items.map((it, i) => {
    if (/^[（(]?[一二三四五六七八九十\d]+[、）).．]/.test(it)) return indent + it;
    if (style === 'paren') return `${indent}（${CN[i] || (i + 1)}）${it}`;
    if (style === 'num') return `${indent}${i + 1}. ${it}`;
    return `${indent}${CN[i] || (i + 1)}、${it}`;
  }).join('\n');
}

/** 多行文本 → 首行缩进的连续段落（用于事实与理由这类叙述） */
function paras(text) {
  return String(text || '')
    .split('\n').map(s => s.trim()).filter(Boolean)
    .map(p => '\u3000\u3000' + p)
    .join('\n');
}

const DRAFT_TEMPLATES = [
  /* ─────────── 1. 民事起诉状 ─────────── */
  {
    id: 'complaint',
    name: '民事起诉状',
    desc: '合同纠纷一审起诉',
    hint: '按《民事诉讼法》第 124 条逐项填写当事人信息与请求',
    fields: [
      { key: 'plaintiff', label: '原告名称', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'plaintiffAddr', label: '原告住所地', ph: '如：杭州市余杭区文一西路 969 号' },
      { key: 'plaintiffRep', label: '原告法定代表人', ph: '如：张明（执行董事）' },
      { key: 'plaintiffTel', label: '原告联系电话', ph: '如：0571-8888 6666' },
      { key: 'defendant', label: '被告名称', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'defendantAddr', label: '被告住所地', ph: '如：苏州市吴中区木渎镇金枫路 18 号' },
      { key: 'defendantRep', label: '被告法定代表人', ph: '如：李强' },
      { key: 'court', label: '受诉法院', ph: '如：杭州市余杭区人民法院', required: true },
      { key: 'claims', label: '诉讼请求', type: 'textarea', wide: true, required: true,
        ph: '每行一条，如：\n判令被告向原告支付逾期交货违约金 120,000 元\n判令被告承担本案全部诉讼费用' },
      { key: 'facts', label: '事实与理由', type: 'textarea', wide: true, required: true,
        ph: '写明合同签订情况、履行过程、违约事实、损失金额，以及主张的法律依据' },
      { key: 'evidence', label: '证据清单', type: 'textarea', wide: true,
        ph: '每行一项，如：\n《采购合同》一份，证明双方合同关系及权利义务约定\n银行付款凭证三份，证明原告已支付货款 600,000 元' },
      { key: 'date', label: '具状日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MFL_, no: 577 }, { law: MSF_, no: 124 }],
    demo: {
      plaintiff: '杭州云栖科技有限公司',
      plaintiffAddr: '杭州市余杭区文一西路 969 号',
      plaintiffRep: '张明（执行董事）',
      plaintiffTel: '0571-8888 6666',
      defendant: '苏州恒泰精密制造有限公司',
      defendantAddr: '苏州市吴中区木渎镇金枫路 18 号',
      defendantRep: '李强',
      court: '杭州市余杭区人民法院',
      claims: '判令被告向原告支付逾期交货违约金人民币 120,000 元\n判令被告继续履行合同，于判决生效后十日内交付剩余 HT-220 传感器 200 台\n判令被告承担本案全部诉讼费用',
      facts: '2026年3月1日，原告与被告签订《采购合同》，约定由被告向原告供应 HT-220 工业传感器 500 台，总价款 600,000 元，交货日期为 2026年5月30日前。合同签订后，原告已按约支付预付款 360,000 元。被告至 2026年6月30日仅交付 300 台，剩余 200 台经原告多次催告仍未交付。\n依《中华人民共和国民法典》第五百七十七条，被告未按约履行合同义务，应当承担继续履行、采取补救措施或者赔偿损失等违约责任。',
      evidence: '《采购合同》一份，证明双方合同关系及交付期限约定\n银行电子回单三份，证明原告已支付预付款 360,000 元\n催告函及快递签收记录各一份，证明原告已履行催告义务\n被告送货单两份，证明实际交付数量为 300 台',
      date: '2026年11月16日',
    },
    build(v) {
      const CN = ['一', '二', '三', '四', '五', '六', '七', '八', '九', '十'];
      const claims = String(v.claims || '').split('\n').map(s => s.trim()).filter(Boolean);
      const hasFee = claims.some(c => /诉讼费/.test(c));
      if (!hasFee) claims.push('本案诉讼费用由被告承担。');
      const claimsBlock = claims
        .map((c, i) => `\u3000\u3000${CN[i] || (i + 1)}${/^[（(]?[一二三四五六七八九十\d]+[、）).．]/.test(c) ? '' : '、'}${c}`)
        .join('\n');

      return `民事起诉状

原告：${v.plaintiff}
住所地：${v.plaintiffAddr}
法定代表人：${v.plaintiffRep}
联系电话：${v.plaintiffTel}

被告：${v.defendant}
住所地：${v.defendantAddr}
法定代表人：${v.defendantRep}

诉讼请求
${claimsBlock}

事实与理由
${paras(v.facts)}

\u3000\u3000综上所述，原告的诉讼请求事实清楚、证据充分、于法有据，恳请贵院依法予以支持。

此致
${v.court}

附：
\u3000\u3000一、本起诉状副本一份；
${v.evidence ? '\u3000\u3000二、证据材料如下：\n' + numbered(v.evidence, 'paren') : '\u3000\u3000二、证据材料若干份。'}

具状人：${v.plaintiff}
${v.date || today()}`;
    },
  },

  /* ─────────── 2. 律师函 ─────────── */
  {
    id: 'lawyer-letter',
    name: '律师函',
    desc: '催告、交涉、警示',
    hint: '事实、法律意见、要求三段式，语气与期限要匹配',
    fields: [
      { key: 'firm', label: '律师事务所', ph: '如：浙江天册律师事务所' },
      { key: 'lawyer', label: '律师姓名', ph: '如：王振宇' },
      { key: 'license', label: '执业证号', ph: '如：13301201011234567' },
      { key: 'client', label: '委托人', ph: '如：杭州云栖科技有限公司' },
      { key: 'receiver', label: '收函方', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'subject', label: '事由', ph: '如：关于贵司逾期交付货物事宜', required: true },
      { key: 'facts', label: '基本事实', type: 'textarea', wide: true, required: true,
        ph: '按时间顺序写明合同、履行、违约经过，涉及金额与日期要准确' },
      { key: 'opinion', label: '法律意见', type: 'textarea', wide: true,
        ph: '指出违约行为对应的法条与责任，如《民法典》第五百七十七条' },
      { key: 'demand', label: '具体要求', type: 'textarea', wide: true, required: true,
        ph: '每行一条，写明要求对方做什么、做到什么程度' },
      { key: 'deadline', label: '答复期限（日）', ph: '7' },
      { key: 'date', label: '发函日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MFL_, no: 577 }, { law: MFL_, no: 584 }],
    demo: {
      firm: '浙江天册律师事务所',
      lawyer: '王振宇',
      license: '13301201011234567',
      client: '杭州云栖科技有限公司',
      receiver: '苏州恒泰精密制造有限公司',
      subject: '关于贵司逾期交付货物事宜',
      facts: '2026年3月1日，委托人（甲方）与贵司（乙方）签订《采购合同》，约定由贵司供应 HT-220 工业传感器 500 台，总价款人民币 600,000 元，交货期限为 2026年5月30日前。合同签订后，委托人已依约支付预付款人民币 360,000 元。\n截至本函发出之日，贵司仅交付 300 台，剩余 200 台经委托人于 2026年6月10日、6月28日两次书面催告，仍未交付，亦未说明理由。',
      opinion: '依《中华人民共和国民法典》第五百七十七条，当事人一方不履行合同义务或者履行合同义务不符合约定的，应当承担继续履行、采取补救措施或者赔偿损失等违约责任。贵司逾期交付且经催告仍不履行，已构成违约，委托人有权要求继续履行并主张违约金。',
      demand: '于收到本函之日起 7 日内交付剩余 HT-220 传感器 200 台\n按合同约定支付逾期交货违约金人民币 120,000 元\n就逾期原因及后续交付计划出具书面说明',
      deadline: '7',
      date: '2026年11月16日',
    },
    build(v) {
      const d = v.deadline || '7';
      return `律师函

致：${v.receiver}

${v.firm}接受${v.client}（以下称"委托人"）的委托，指派本律师就${v.subject}，根据委托人的陈述及所提供的材料，函告如下：

一、基本事实
${paras(v.facts)}

二、法律意见
${v.opinion ? numbered(v.opinion) : `\u3000\u3000依《中华人民共和国民法典》第五百七十七条，当事人一方不履行合同义务或者履行合同义务不符合约定的，应当承担继续履行、采取补救措施或者赔偿损失等违约责任。`}

三、我们的要求
${numbered(v.demand)}

\u3000\u3000请贵司于收到本函之日起 ${d} 日内予以书面答复并落实上述要求。逾期未答复或未予履行的，本律师将根据委托人的授权，通过诉讼、仲裁等法律途径主张权利，由此产生的全部法律后果及维权费用（含诉讼费、保全费、律师费、差旅费）将由贵司承担。

\u3000\u3000本函不构成对委托人任何权利的放弃或限制，委托人保留进一步追究贵司法律责任的权利。

${v.firm}
律师：${v.lawyer}
执业证号：${v.license}
${v.date || today()}`;
    },
  },

  /* ─────────── 3. 合同解除通知书 ─────────── */
  {
    id: 'termination',
    name: '合同解除通知书',
    desc: '法定或约定解除',
    hint: '解除事由与法律依据必须对应，否则解除可能被认定无效',
    fields: [
      { key: 'sender', label: '通知方', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'receiver', label: '收函方', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'contract', label: '合同名称', ph: '如：《采购合同》', required: true },
      { key: 'signDate', label: '合同签订日期', ph: '如：2026年3月1日' },
      { key: 'ground', label: '解除类型', type: 'select', options: ['法定解除（民法典第 563 条）', '约定解除（合同第 X 条）', '协商解除'], wide: true },
      { key: 'reason', label: '解除事由', type: 'textarea', wide: true, required: true,
        ph: '写明对方违约的事实经过、催告情况与时间节点' },
      { key: 'arrange', label: '解除后的安排', type: 'textarea', wide: true,
        ph: '每行一条，如：\n退还已支付但未交付部分对应的货款 240,000 元\n就已交付货物完成质量验收与结算' },
      { key: 'effectDate', label: '解除生效日', ph: '如：本通知送达之日' },
      { key: 'date', label: '发函日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MFL_, no: 563 }, { law: MFL_, no: 565 }],
    demo: {
      sender: '杭州云栖科技有限公司',
      receiver: '苏州恒泰精密制造有限公司',
      contract: '《采购合同》',
      signDate: '2026年3月1日',
      ground: '法定解除（民法典第 563 条）',
      reason: '我方与贵司于 2026年3月1日签订《采购合同》，约定贵司应于 2026年5月30日前交付 HT-220 工业传感器 500 台。截至本通知发出之日，贵司仅交付 300 台，剩余 200 台经我方于 2026年6月10日、6月28日两次书面催告，仍未在合理期限内交付，致使我方生产线停工待料，合同目的已不能实现。',
      arrange: '请贵司于收到本通知之日起 10 日内退还已支付但未交付部分对应的货款人民币 240,000 元\n就已交付的 300 台货物按实际数量结算，并按合同约定完成质量验收\n按合同第四条支付逾期交货违约金\n配合我方办理相关单据、资料的交接',
      effectDate: '本通知送达之日',
      date: '2026年11月16日',
    },
    build(v) {
      const CN2 = ['二', '三', '四', '五', '六', '七', '八', '九', '十'];
      const arrBlock = String(v.arrange || '')
        .split('\n').map(s => s.trim()).filter(Boolean)
        .map((it, i) => `\u3000\u3000${CN2[i] || (i + 2)}、${it}`)
        .join('\n');

      return `合同解除通知书

致：${v.receiver}

一、合同基本情况
\u3000\u3000我方与贵司于${v.signDate || '____年__月__日'}签订${v.contract}（以下称"本合同"），约定由贵司向我方供货，我方按约支付价款。

二、解除事由
${paras(v.reason)}

三、解除依据
\u3000\u3000${v.ground || '法定解除（民法典第 563 条）'}。依《中华人民共和国民法典》第五百六十三条，当事人一方迟延履行主要债务，经催告后在合理期限内仍未履行的，或者当事人一方迟延履行债务或有其他违约行为致使不能实现合同目的的，当事人可以解除合同；依第五百六十五条，合同自通知到达对方时解除。

四、解除的效力与后续安排
\u3000\u3000一、本合同自${v.effectDate || '本通知送达贵司之日'}起解除，双方权利义务终止履行。
${v.arrange ? arrBlock : ''}

五、其他
\u3000\u3000本通知一式两份，以特快专递及电子邮件方式同时送达。贵司如对本通知有异议，应于收到之日起七日内书面提出并说明理由；逾期未提出的，视为认可本通知内容。本通知不影响我方就贵司违约行为另行主张赔偿损失的权利。

通知人：${v.sender}
${v.date || today()}`;
    },
  },

  /* ─────────── 4. 催款函 ─────────── */
  {
    id: 'dunning',
    name: '催款函',
    desc: '货款、服务费催收',
    hint: '金额、到期日、已催告次数写清楚，便于日后举证',
    fields: [
      { key: 'creditor', label: '债权人（发函方）', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'debtor', label: '债务人（收函方）', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'basis', label: '欠款依据', ph: '如：《采购合同》第三条', wide: true },
      { key: 'amount', label: '欠款金额', ph: '如：人民币 240,000 元' },
      { key: 'dueDate', label: '应付日期', ph: '如：2026年8月30日' },
      { key: 'history', label: '已催告情况', type: 'textarea', wide: true,
        ph: '如：我方已于 2026年9月5日、9月20日通过邮件及电话催告，贵司均未付款' },
      { key: 'deadline', label: '要求付款期限（日）', ph: '10' },
      { key: 'date', label: '发函日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MFL_, no: 577 }, { law: MFL_, no: 584 }],
    demo: {
      creditor: '苏州恒泰精密制造有限公司',
      debtor: '杭州云栖科技有限公司',
      basis: '《采购合同》第三条',
      amount: '人民币 240,000 元',
      dueDate: '2026年8月30日',
      history: '我方已于 2026年9月5日、9月20日两次通过电子邮件及电话方式催告，贵司均以资金紧张为由未予支付。',
      deadline: '10',
      date: '2026年11月16日',
    },
    build(v) {
      return `催款函

致：${v.debtor}

\u3000\u3000就贵司拖欠我方款项一事，现函告如下：

一、欠款事实
\u3000\u3000根据${v.basis || '双方签订的合同'}的约定，贵司应于${v.dueDate || '____年__月__日'}前向我方支付${v.amount || '____元'}。我方已按约履行全部义务，贵司至今未支付上述款项。
${v.history ? '\n二、催告情况\n' + paras(v.history) + '\n' : ''}
${v.history ? '三' : '二'}、我方要求
\u3000\u3000请贵司于收到本函之日起 ${v.deadline || '10'} 日内，将上述款项支付至以下账户：
\u3000\u3000户名：${v.creditor}
\u3000\u3000开户行：______________
\u3000\u3000账号：______________

\u3000\u3000逾期未付的，我方将依《中华人民共和国民法典》第五百七十七条、第五百八十四条之规定，通过诉讼方式主张本金、逾期付款违约金（按同期全国银行间同业拆借中心公布的贷款市场报价利率计算）及实现债权的全部费用。

\u3000\u3000特此函告。

${v.creditor}
${v.date || today()}`;
    },
  },

  /* ─────────── 5. 劳动仲裁申请书 ─────────── */
  {
    id: 'labor-arb',
    name: '劳动仲裁申请书',
    desc: '劳动争议仲裁',
    hint: '仲裁时效为一年，自知道或应当知道权利被侵害之日起算',
    fields: [
      { key: 'applicant', label: '申请人姓名', ph: '如：李某某', required: true },
      { key: 'gender', label: '性别' },
      { key: 'idcard', label: '身份证号', ph: '如：3301**********1234' },
      { key: 'addr', label: '住址', ph: '如：杭州市余杭区××街道××小区' },
      { key: 'phone', label: '联系电话' },
      { key: 'respondent', label: '被申请人（单位）', ph: '如：××科技有限公司', required: true },
      { key: 'rep', label: '被申请人法定代表人', ph: '如：张××' },
      { key: 'respAddr', label: '被申请人地址', ph: '如：杭州市余杭区××路××号' },
      { key: 'commission', label: '受理仲裁委', ph: '如：杭州市余杭区劳动人事争议仲裁委员会', wide: true },
      { key: 'claims', label: '仲裁请求', type: 'textarea', wide: true, required: true,
        ph: '每行一条，写明金额与计算方式，如：\n裁决被申请人支付违法解除劳动合同赔偿金 80,000 元（月工资 20,000 元 × 2 年 × 2 倍）' },
      { key: 'facts', label: '事实与理由', type: 'textarea', wide: true, required: true,
        ph: '写明入职时间、岗位、工资标准、解除经过及主张依据' },
      { key: 'evidence', label: '证据清单', type: 'textarea', wide: true,
        ph: '每行一项，如：\n劳动合同一份\n工资银行流水十二页' },
      { key: 'date', label: '申请日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: ZCF_, no: 28 }, { law: ZCF_, no: 27 }, { law: LCL_, no: 87 }],
    demo: {
      applicant: '李某某',
      gender: '男',
      idcard: '3301**********1234',
      addr: '杭州市余杭区××街道××小区 3 幢 501 室',
      phone: '138****6666',
      respondent: '杭州××科技有限公司',
      rep: '张××',
      respAddr: '杭州市余杭区××路××号××大厦 12 层',
      commission: '杭州市余杭区劳动人事争议仲裁委员会',
      claims: '裁决被申请人支付违法解除劳动合同赔偿金人民币 80,000 元（离职前十二个月平均工资 20,000 元 × 工作年限 2 年 × 2 倍）\n裁决被申请人支付 2026 年 8 月至 10 月拖欠工资人民币 60,000 元\n裁决被申请人出具解除劳动合同证明并办理档案和社会保险关系转移手续',
      facts: '申请人于 2024 年 9 月 1 日入职被申请人处，任高级工程师，双方签订为期三年的劳动合同，约定月工资 20,000 元。2026 年 10 月 15 日，被申请人以"组织架构调整"为由口头通知申请人解除劳动合同，未提前三十日书面通知，亦未支付任何经济补偿。\n申请人认为，被申请人的解除行为不符合《中华人民共和国劳动合同法》第三十九条、第四十条规定的情形，属违法解除，应依该法第八十七条支付赔偿金。',
      evidence: '劳动合同一份，证明劳动关系及工资标准\n工资银行流水十二页，证明离职前十二个月平均工资为 20,000 元\n解除通知及微信聊天记录截图五页，证明被申请人单方解除的事实\n社保缴纳记录一份，证明工作年限',
      date: '2026年11月16日',
    },
    build(v) {
      return `劳动仲裁申请书

申请人：${v.applicant}　性别：${v.gender || '—'}
身份证号：${v.idcard}
住址：${v.addr}
联系电话：${v.phone}

被申请人：${v.respondent}
法定代表人：${v.rep}
地址：${v.respAddr}

仲裁请求
${numbered(v.claims)}

事实与理由
${paras(v.facts)}

\u3000\u3000综上，申请人的仲裁请求事实清楚、证据充分，恳请贵委依法裁决。

此致
${v.commission}

附：
\u3000\u3000一、本申请书副本一份；
${v.evidence ? '\u3000\u3000二、证据材料如下：\n' + numbered(v.evidence, 'paren') : '\u3000\u3000二、证据材料若干份。'}

申请人：${v.applicant}
${v.date || today()}`;
    },
  },

  /* ─────────── 6. 民事答辩状 ─────────── */
  {
    id: 'defense',
    name: '民事答辩状',
    desc: '应诉抗辩',
    hint: '针对起诉状逐项回应，程序抗辩与实体抗辩分开写',
    fields: [
      { key: 'respondent', label: '答辩人', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'respAddr', label: '答辩人住所地', ph: '如：苏州市吴中区木渎镇金枫路 18 号' },
      { key: 'respRep', label: '法定代表人', ph: '如：李强' },
      { key: 'plaintiff', label: '被答辩人（原告）', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'caseNo', label: '案号', ph: '如：（2026）浙0110民初12345号' },
      { key: 'court', label: '受理法院', ph: '如：杭州市余杭区人民法院' },
      { key: 'request', label: '答辩请求', type: 'textarea', wide: true, required: true,
        ph: '每行一条，如：\n驳回原告的全部诉讼请求\n本案诉讼费用由原告承担' },
      { key: 'reason', label: '答辩理由', type: 'textarea', wide: true, required: true,
        ph: '分点回应原告主张：事实不成立／责任已履行／损失计算无依据／诉讼时效已过等' },
      { key: 'date', label: '答辩日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MFL_, no: 577 }, { law: MSF_, no: 128 }],
    demo: {
      respondent: '苏州恒泰精密制造有限公司',
      respAddr: '苏州市吴中区木渎镇金枫路 18 号',
      respRep: '李强',
      plaintiff: '杭州云栖科技有限公司',
      caseNo: '（2026）浙0110民初12345号',
      court: '杭州市余杭区人民法院',
      request: '驳回原告的全部诉讼请求\n本案诉讼费用由原告承担',
      reason: '一、答辩人未按原定时间交付剩余 200 台货物，系因原告未按合同第三条约定支付第二期款项，答辩人依《民法典》第五百二十六条享有先履行抗辩权，不构成违约。\n二、原告主张的违约金按日 5% 计算明显过高，远超答辩人逾期交付可能造成的实际损失，依《民法典》第五百八十五条第二款应予调减。\n三、原告主张的间接损失与可得利益损失，不属于答辩人订立合同时可以预见的范围，依《民法典》第五百八十四条不应支持。',
      date: '2026年11月16日',
    },
    build(v) {
      return `民事答辩状

答辩人：${v.respondent}
住所地：${v.respAddr}
法定代表人：${v.respRep}

被答辩人：${v.plaintiff}
案号：${v.caseNo || '（____）____民初____号'}

\u3000\u3000答辩人因与被答辩人纠纷一案，现依法提出答辩如下：

答辩请求
${numbered(v.request)}

答辩理由
${numbered(v.reason)}

\u3000\u3000综上，被答辩人的诉讼请求缺乏事实和法律依据，恳请贵院依法驳回。

此致
${v.court}

答辩人：${v.respondent}
${v.date || today()}`;
    },
  },

  /* ─────────── 7. 财产保全申请书 ─────────── */
  {
    id: 'preservation',
    name: '财产保全申请书',
    desc: '诉前 / 诉中查封冻结',
    hint: '保全对象要明确、价值与请求相当，担保方式要写清',
    fields: [
      { key: 'applicant', label: '申请人（原告）', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'applAddr', label: '申请人住所地', ph: '如：杭州市余杭区文一西路 969 号' },
      { key: 'respondent', label: '被申请人（被告）', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'respAddr', label: '被申请人住所地', ph: '如：苏州市吴中区木渎镇金枫路 18 号' },
      { key: 'court', label: '受理法院', ph: '如：杭州市余杭区人民法院' },
      { key: 'request', label: '保全请求', type: 'textarea', wide: true, required: true,
        ph: '每行一条，如：\n冻结被申请人银行存款人民币 600,000 元\n查封被申请人名下位于 ____ 的房产' },
      { key: 'amount', label: '保全金额（元）', ph: '600000' },
      { key: 'guarantee', label: '担保方式', wide: true, ph: '如：以保险公司出具的财产保全责任保险提供担保，保函号 ____' },
      { key: 'date', label: '申请日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MSF_, no: 103 }, { law: MSF_, no: 104 }],
    demo: {
      applicant: '杭州云栖科技有限公司',
      applAddr: '杭州市余杭区文一西路 969 号',
      respondent: '苏州恒泰精密制造有限公司',
      respAddr: '苏州市吴中区木渎镇金枫路 18 号',
      court: '杭州市余杭区人民法院',
      request: '冻结被申请人苏州恒泰精密制造有限公司的银行存款人民币 600,000 元，或查封、扣押其等值财产',
      amount: '600000',
      guarantee: '以保险公司出具的诉讼财产保全责任保险提供担保，保函编号 ____，担保金额 600,000 元',
      date: '2026年11月16日',
    },
    build(v) {
      return `财产保全申请书

申请人：${v.applicant}
住所地：${v.applAddr}

被申请人：${v.respondent}
住所地：${v.respAddr}

申请事项
${numbered(v.request)}

事实与理由
\u3000\u3000申请人与被申请人因合同纠纷一案，已向贵院提起诉讼（即将提起诉讼）。本案中，被申请人存在转移财产、逃避债务的风险，若不及时采取保全措施，可能导致申请人胜诉后无法实现债权。

\u3000\u3000现依《中华人民共和国民事诉讼法》第一百零三条、第一百零四条之规定，特申请对被申请人价值人民币 ${v.amount || '____'} 元的财产采取保全措施。

担保
\u3000\u3000${v.guarantee || '申请人愿以 ____ 提供担保。'}

此致
${v.court}

申请人：${v.applicant}
${v.date || today()}`;
    },
  },

  /* ─────────── 8. 管辖权异议申请书 ─────────── */
  {
    id: 'jurisdiction',
    name: '管辖权异议申请书',
    desc: '程序抗辩 · 管辖',
    hint: '答辩期（收到起诉状 15 日）内提出，逾期失权',
    fields: [
      { key: 'applicant', label: '异议人（被告）', ph: '如：苏州恒泰精密制造有限公司', required: true },
      { key: 'applAddr', label: '异议人住所地', ph: '如：苏州市吴中区木渎镇金枫路 18 号' },
      { key: 'court', label: '已受理法院', ph: '如：杭州市余杭区人民法院', required: true },
      { key: 'caseNo', label: '案号', ph: '如：（2026）浙0110民初12345号' },
      { key: 'plaintiff', label: '原告', ph: '如：杭州云栖科技有限公司' },
      { key: 'targetCourt', label: '应移送法院', ph: '如：苏州市吴中区人民法院', required: true },
      { key: 'ground', label: '异议理由', type: 'textarea', wide: true, required: true,
        ph: '如：双方《采购合同》第七条约定争议由被告住所地法院管辖，本案被告住所地在苏州市吴中区，故应移送贵院审理' },
      { key: 'date', label: '申请日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MSF_, no: 34 }, { law: MSF_, no: 130 }],
    demo: {
      applicant: '苏州恒泰精密制造有限公司',
      applAddr: '苏州市吴中区木渎镇金枫路 18 号',
      court: '杭州市余杭区人民法院',
      caseNo: '（2026）浙0110民初12345号',
      plaintiff: '杭州云栖科技有限公司',
      targetCourt: '苏州市吴中区人民法院',
      ground: '一、双方于 2026年3月1日签订的《采购合同》第七条明确约定：「因本合同发生的争议，双方应友好协商解决；协商不成的，提交被告住所地人民法院诉讼解决。」\n二、异议人作为本案被告，住所地为苏州市吴中区。依《中华人民共和国民事诉讼法》第三十四条关于协议管辖的规定，本案应由苏州市吴中区人民法院管辖，贵院对本案无管辖权。',
      date: '2026年11月16日',
    },
    build(v) {
      return `管辖权异议申请书

异议人（被告）：${v.applicant}
住所地：${v.applAddr}

案号：${v.caseNo || '（____）____民初____号'}
原告：${v.plaintiff || ''}

申请事项
\u3000\u3000请求贵院将本案移送${v.targetCourt}审理。

事实与理由
${numbered(v.ground)}

\u3000\u3000综上，贵院对本案无管辖权，恳请依法将本案移送${v.targetCourt}审理。

此致
${v.court}

异议人：${v.applicant}
${v.date || today()}`;
    },
  },

  /* ─────────── 9. 授权委托书 ─────────── */
  {
    id: 'poa',
    name: '授权委托书',
    desc: '诉讼代理授权',
    hint: '特别授权须列明实体处分权限，否则视为一般授权',
    fields: [
      { key: 'principal', label: '委托人', ph: '如：杭州云栖科技有限公司', required: true },
      { key: 'principalAddr', label: '委托人住所地', ph: '如：杭州市余杭区文一西路 969 号' },
      { key: 'agent', label: '受托人', ph: '如：王振宇 律师', required: true },
      { key: 'agentUnit', label: '受托人所在单位', ph: '如：浙江天册律师事务所' },
      { key: 'caseDesc', label: '委托事项（案件）', ph: '如：与苏州恒泰精密制造有限公司买卖合同纠纷一案', required: true },
      { key: 'authority', label: '授权范围', type: 'select', options: ['特别授权（含代为承认、放弃、变更诉讼请求，进行和解，提起反诉或上诉等）', '一般授权（代为参加诉讼、提交证据、质证、辩论等）'], wide: true },
      { key: 'period', label: '委托期限', ph: '如：自签署之日起至本案一审终结之日止' },
      { key: 'date', label: '签署日期', ph: '如：2026年11月16日', wide: true },
    ],
    basis: [{ law: MSF_, no: 61 }],
    demo: {
      principal: '杭州云栖科技有限公司',
      principalAddr: '杭州市余杭区文一西路 969 号',
      agent: '王振宇',
      agentUnit: '浙江天册律师事务所',
      caseDesc: '与苏州恒泰精密制造有限公司买卖合同纠纷一案',
      authority: '特别授权（含代为承认、放弃、变更诉讼请求，进行和解，提起反诉或上诉等）',
      period: '自签署之日起至本案一审终结之日止',
      date: '2026年11月16日',
    },
    build(v) {
      return `授权委托书

委托人：${v.principal}
住所地：${v.principalAddr}

受托人：${v.agent}
所在单位：${v.agentUnit || ''}

\u3000\u3000委托人因${v.caseDesc}，现委托${v.agent}为委托人的诉讼代理人。

代理权限：${v.authority || '一般授权'}

委托期限：${v.period || '自签署之日起至本案终结之日止'}

委托人（盖章）：${v.principal}
${v.date || today()}`;
    },
  },
];

/* ───────── 状态与渲染 ───────── */

let CURRENT_TPL = DRAFT_TEMPLATES[0];

// —— 草稿防丢失：表单值 + 预览内容持久化到 localStorage ——
const DRAFT_KEY = 'lvheng.ruoyi.draft';
let DRAFT_TIMER = null;

function saveDraft() {
  clearTimeout(DRAFT_TIMER);
  DRAFT_TIMER = setTimeout(() => {
    try {
      const tpl = CURRENT_TPL;
      const values = collectForm();
      const previewEl = $('#docPreview');
      const preview = previewEl ? previewEl.innerText.trim() : '';
      localStorage.setItem(DRAFT_KEY, JSON.stringify({
        templateId: tpl.id, values: values, preview: preview, at: Date.now()
      }));
    } catch (e) { /* 忽略配额/隐私模式异常 */ }
  }, 400);
}

function restoreDraft() {
  try {
    const raw = localStorage.getItem(DRAFT_KEY);
    if (!raw) return;
    const d = JSON.parse(raw);
    if (!d || typeof d.templateId !== 'string') return;
    const tpl = DRAFT_TEMPLATES.find(t => t.id === d.templateId);
    if (!tpl) return;
    selectTemplate(tpl);
    if (d.values) {
      Object.entries(d.values).forEach(([k, val]) => {
        const el = $(`#f_${k}`);
        if (el && val) el.value = val;
      });
    }
    if (d.preview) {
      const panel = $('#docPanel');
      if (panel) panel.classList.remove('hidden');
      const lines = d.preview.split('\n');
      const title = (lines[0] || '').trim();
      const body = lines.slice(1).join('\n').replace(/^\n+/, '');
      $('#docPreview').innerHTML = `<div class="doc-title">${escapeHtml(title)}</div>${escapeHtml(body)}`;
      $('#docStat').textContent = `${countChars(d.preview)} 字 · ${tpl.name}`;
    }
    toast('已恢复上次未完成的文书草稿（点「重置」可清除）');
  } catch (e) { /* 忽略 */ }
}

function clearDraft() {
  try { localStorage.removeItem(DRAFT_KEY); } catch (e) { /* 忽略 */ }
}

function renderTplList() {
  $('#tplList').innerHTML = DRAFT_TEMPLATES.map((t, i) => `
    <button class="tpl-item ${i === 0 ? 'is-active' : ''}" data-id="${t.id}">
      <b>${escapeHtml(t.name)}</b>
      <i>${escapeHtml(t.desc)}</i>
    </button>`).join('');

  $$('#tplList .tpl-item').forEach(btn => {
    btn.addEventListener('click', () => {
      $$('#tplList .tpl-item').forEach(b => b.classList.toggle('is-active', b === btn));
      const tpl = DRAFT_TEMPLATES.find(t => t.id === btn.dataset.id);
      if (tpl) selectTemplate(tpl);
    });
  });
}

function selectTemplate(tpl) {
  CURRENT_TPL = tpl;
  $('#tplTitle').textContent = tpl.name;
  $('#tplHint').textContent = tpl.hint || '';
  $('#docPanel').classList.add('hidden');

  $('#tplBasis').innerHTML = (tpl.basis || []).length
    ? `<span class="basis-label">依据</span>${tpl.basis.map(b => lawChipHtml(b.law, b.no)).join('')}`
    : '';

  $('#draftForm').innerHTML = tpl.fields.map(f => {
    const wide = f.wide ? ' wide' : '';
    const req = f.required ? ' <em>*</em>' : '';
    if (f.type === 'textarea') {
      return `<div class="field${wide}">
        <label for="f_${f.key}">${escapeHtml(f.label)}${req}</label>
        <textarea id="f_${f.key}" data-key="${f.key}" placeholder="${escapeHtml(f.ph || '')}"></textarea>
      </div>`;
    }
    if (f.type === 'select') {
      return `<div class="field${wide}">
        <label for="f_${f.key}">${escapeHtml(f.label)}${req}</label>
        <select id="f_${f.key}" data-key="${f.key}" style="height:32px;border:1px solid var(--line);border-radius:6px;padding:0 8px;font-size:12.5px;background:#fff">
          ${(f.options || []).map(o => `<option>${escapeHtml(o)}</option>`).join('')}
        </select>
      </div>`;
    }
    return `<div class="field${wide}">
      <label for="f_${f.key}">${escapeHtml(f.label)}${req}</label>
      <input type="text" id="f_${f.key}" data-key="${f.key}" placeholder="${escapeHtml(f.ph || '')}">
    </div>`;
  }).join('');

  bindLawChips($('#tplBasis'));

  // 表单任何字段变化都触发草稿保存（防丢失）
  $$('#draftForm [data-key]').forEach(el => {
    el.addEventListener('input', saveDraft);
  });

  // 默认填今天的日期
  const dateField = tpl.fields.find(f => f.key === 'date');
  if (dateField) {
    const el = $(`#f_${dateField.key}`);
    if (el) el.value = today();
  }
}

function collectForm() {
  const vals = {};
  $$('#draftForm [data-key]').forEach(el => { vals[el.dataset.key] = el.value.trim(); });
  return vals;
}

function generateDoc() {
  const v = collectForm();
  const tpl = CURRENT_TPL;

  const miss = tpl.fields.filter(f => f.required && !v[f.key]);
  if (miss.length) {
    toast(`还有必填项未填：${miss[0].label}`);
    const el = $(`#f_${miss[0].key}`);
    if (el) { el.focus(); el.scrollIntoView({ block: 'center', behavior: 'smooth' }); }
    return;
  }

  const text = tpl.build(v).replace(/\n{3,}/g, '\n\n').trim();

  const panel = $('#docPanel');
  panel.classList.remove('hidden');

  // 首行是文书标题，单独居中排；其余作为正文按原样保留缩进与换行
  const lines = text.split('\n');
  const title = (lines[0] || '').trim();
  const body = lines.slice(1).join('\n').replace(/^\n+/, '').replace(/\n+$/, '');
  $('#docPreview').innerHTML =
    `<div class="doc-title">${escapeHtml(title)}</div>${escapeHtml(body)}`;

  $('#docStat').textContent = `${countChars(text)} 字 · ${tpl.name}`;
  panel.scrollIntoView({ behavior: 'smooth', block: 'start' });
  toast('文书已生成，可直接在预览区修改');
  saveDraftHistory(tpl, v, text);
  saveDraft();
}

function saveDraftHistory(tpl, values, text) {
  if (!window.HistoryStore || window.HISTORY_RESTORING) return;
  const who = values.client || values.debtor || values.plaintiff || values.applicant || '';
  const title = (who ? tpl.name + ' · ' + who : tpl.name).slice(0, 60);
  HistoryStore.add({
    module: 'draft',
    title,
    summary: tpl.name + ' · ' + countChars(text) + ' 字',
    searchText: (tpl.name + ' ' + text).slice(0, 3000),
    engine: APP_VERSION,
    extra: { template: tpl.name, chars: countChars(text) },
    input: { templateId: tpl.id, values },
  }).then(function () {
    if (window.HistoryUI) HistoryUI.refreshIfOpen();
  }).catch(function () { /* 历史库不可用时不影响生成 */ });
}

function initDraft() {
  renderTplList();
  selectTemplate(DRAFT_TEMPLATES[0]);
  restoreDraft();

  $('#btnGenerate').addEventListener('click', generateDoc);

  $('#btnFillDemo').addEventListener('click', () => {
    const demo = CURRENT_TPL.demo || {};
    Object.entries(demo).forEach(([k, val]) => {
      const el = $(`#f_${k}`);
      if (el) el.value = val;
    });
    toast('已填入示例内容');
  });

  $('#btnResetForm').addEventListener('click', () => {
    $$('#draftForm [data-key]').forEach(el => { el.value = ''; });
    const dateField = CURRENT_TPL.fields.find(f => f.key === 'date');
    if (dateField) {
      const el = $(`#f_${dateField.key}`);
      if (el) el.value = today();
    }
    $('#docPanel').classList.add('hidden');
    clearDraft();
  });

  $('#btnCopyDoc').addEventListener('click', () => {
    const t = $('#docPreview').innerText.trim();
    if (!t) { toast('还没有生成文书'); return; }
    copyText(t);
  });

  $('#btnDownloadDoc').addEventListener('click', () => {
    const t = $('#docPreview').innerText.trim();
    if (!t) { toast('还没有生成文书'); return; }
    downloadDoc(`${CURRENT_TPL.name}_${today().replace(/[年月]/g, '-').replace('日', '')}.doc`, t);
    toast('已导出 Word 文档');
  });

  $('#btnDownloadTxt').addEventListener('click', () => {
    const t = $('#docPreview').innerText.trim();
    if (!t) { toast('还没有生成文书'); return; }
    downloadFile(`${CURRENT_TPL.name}.txt`, t);
    toast('已导出文本文件');
  });
}
