/* ══════════════════════════════════════════════════════════
   case.js — 案例分析
   输入案情 → 识别案由 → 拆解请求权要件 → 定位争议焦点 →
   分配举证责任 → 估算时效与诉讼成本 → 输出结构化报告（可导出 Word）
   纯本地规则 + 本地法条库，不联网；结论为初筛，非法律意见。

   对外 API（tools/test_logic.js 依赖）：
   · analyzeCase(text, typeSel, role) → 结构化结果
   · detectCaseType(text) → { id, name }
   · estimateCourtFee(amount) → 受理费（元）
   ══════════════════════════════════════════════════════════ */

const C_MFL = '中华人民共和国民法典';
const C_LCL = '中华人民共和国劳动合同法';
const C_MSF = '中华人民共和国民事诉讼法';
const C_LDZC = '中华人民共和国劳动争议调解仲裁法';

const SAMPLE_CASE = `买卖合同货款纠纷

2023年5月10日，杭州某贸易公司（甲方）与苏州某制造公司（乙方）签订《采购合同》，约定甲方向乙方供应工业传感器1000台，单价500元，合同总价500,000元，乙方应于收货后30日内付清全款。

2023年5月25日，甲方按约将全部货物送达乙方指定仓库，乙方签收确认。

2023年6月24日付款期届满，乙方仅支付200,000元，余款300,000元经甲方多次催告仍未支付。

2023年8月1日，甲方向乙方发送律师函，要求支付余款300,000元及逾期利息。乙方以货物存在质量问题为由拒付，但未提供任何检验报告，也从未在收货后的合理期限内提出书面异议。

现甲方拟起诉乙方，要求支付货款300,000元及自逾期之日起按同期LPR计算的逾期利息。`;

/* ───────── 通用工具 ───────── */

function b(...pairs) { return pairs.map(([law, no]) => ({ law, no })); }

function pad(n) { return String(n).padStart(2, '0'); }

function extractAmount(text) {
  const re = /(?:人民币)?\s*([\d,，]+(?:\.\d+)?)\s*(万元|万|元)/g;
  let best = null, m;
  while ((m = re.exec(text))) {
    const v = parseFloat(m[1].replace(/[,，]/g, ''));
    if (!isFinite(v) || v <= 0) continue;
    const amt = (m[2] === '万元' || m[2] === '万') ? v * 10000 : v;
    if (!best || amt > best.amt) best = { amt, raw: m[0].trim() };
  }
  return best;
}

function extractDates(text) {
  const out = [];
  const re = /(\d{4})\s*[年.\-/]\s*(\d{1,2})\s*[月.\-/]\s*(\d{1,2})\s*日?/g;
  let m;
  while ((m = re.exec(text))) {
    const y = +m[1], mo = +m[2], d = +m[3];
    if (y >= 1900 && y < 2100 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31) {
      out.push({ date: `${y}-${pad(mo)}-${pad(d)}`, at: m.index, raw: m[0].trim() });
    }
  }
  const re2 = /([二〇零一二三四五六七八九]{4})年([一二三四五六七八九十]{1,3})月([一二三四五六七八九十]{1,3})日?/g;
  while ((m = re2.exec(text))) {
    const y = cn2num(m[1]), mo = cn2num(m[2]), d = cn2num(m[3]);
    if (isFinite(y) && isFinite(mo) && isFinite(d)) out.push({ date: `${y}-${pad(mo)}-${pad(d)}`, at: m.index, raw: m[0].trim() });
  }
  out.sort((a, b) => a.date.localeCompare(b.date));
  return out;
}

/** 案件受理费（财产案件，一审；简易程序/调解减半，以法院核定为准） */
function estimateCourtFee(amount) {
  if (!amount || amount <= 0) return null;
  const a = amount;
  let f;
  if (a <= 10000) f = 50;
  else if (a <= 100000) f = a * 0.025 - 200;
  else if (a <= 200000) f = a * 0.02 + 300;
  else if (a <= 500000) f = a * 0.015 + 1300;
  else if (a <= 1000000) f = a * 0.01 + 3800;
  else if (a <= 2000000) f = a * 0.009 + 4800;
  else if (a <= 5000000) f = a * 0.008 + 6800;
  else if (a <= 10000000) f = a * 0.007 + 11800;
  else f = a * 0.006 + 21800;
  return Math.round(f);
}

function focusLevel(name) {
  if (/时效|违法|无效|超|上限|过高|优先|精神|矛盾|落空|不成立|不存在/.test(name)) return 'high';
  if (/提示|注意|说明|审查/.test(name)) return 'low';
  return 'mid';
}

/* 检索相关条文：用命中的法律关键词在本地库里召回 */
function relatedArticles(terms, limit = 8) {
  if (!terms.length) return [];
  const scored = [];
  for (const [name, rec] of Object.entries(DB)) {
    const w = (rec.kind || '法律') === '法律' ? 1 : 0.55;
    for (const a of Object.values(rec.articles)) {
      let s = 0;
      for (const t of terms) if (a.text.includes(t.term)) s += t.weight * w;
      if (s > 0) scored.push({ law: name, no: a.no, label: a.label, text: a.text, score: s });
    }
  }
  scored.sort((x, y) => y.score - x.score);
  const seen = new Set(), out = [];
  for (const x of scored) {
    const k = x.law + '|' + x.no;
    if (seen.has(k)) continue;
    seen.add(k);
    out.push(x);
    if (out.length >= limit) break;
  }
  return out;
}

/* ───────── 案由与内容库 ───────── */

const CASE_TYPES = {

  sale: {
    label: '买卖合同纠纷',
    group: '合同',
    detect: [/买卖合同|采购|购销|买卖合同/, /货款|交付|验收|质保/, /买方|卖方|甲方.*货|乙方.*货/],
    basis: b([C_MFL, 577], [C_MFL, 584], [C_MFL, 585], [C_MFL, 621]),
    definition: '双方之间成立买卖合同关系（《民法典》第 595 条）。一方不履行付款或交付义务的，守约方可依第 577 条主张继续履行、采取补救措施或赔偿损失；损失赔偿额依第 584 条以「合同履行后可以获得的利益」为限。',
    elements: [
      { name: '合同关系成立', weight: '主要', desc: '双方就标的与价款达成合意，有书面合同、订单或可相互印证的口头约定。', test: /合同|订单|采购|买卖|协议|口头约定|确认单/ },
      { name: '我方已履行主要义务', weight: '主要', desc: '证明已按约交付货物或支付价款（主张对方违约时，须先证明守约方自身已履行）。', test: /交付|供货|发货|送达|签收|验收|已付|支付|履行/ },
      { name: '对方存在违约行为', weight: '主要', desc: '对方逾期付款、逾期交付、拒收货物或交付物质量不符约定。', test: /逾期|未付|未支付|拒付|拒收|迟延|质量|瑕疵|不符/ },
      { name: '损失与违约有因果关系且可计算', weight: '次要', desc: '损失金额、逾期利息起算日与计算方式可举证（对账单、发票、流水）。', test: /损失|违约金|利息|对账|发票|流水|金额|元/ },
    ],
    focuses: [
      { re: /违约金|逾期违约金|按日/, kw: '违约金', name: '违约金是否过高/过低', note: '约定违约金过分高于损失的，对方可请求酌减（第 585 条第 2 款）；过低的，守约方可请求增加。实务参照实际损失的 130% 调整，按日计算的高比例条款往往不被全额支持。', basis: b([C_MFL, 585]) },
      { re: /质量|检验|验收|异议|瑕疵/, kw: '质量', name: '质量异议是否在检验期内提出', note: '约定检验期限的，买受人应在期限内通知出卖人；未约定的，应在合理期限内（收到货物之日起二年内，有质保期除外）提出（第 621、622 条）。超期未提异议，质量主张将非常被动。', basis: b([C_MFL, 621], [C_MFL, 622], [C_MFL, 617]) },
      { re: /利息|资金占用|逾期利息/, kw: '利息', name: '逾期付款利息的起算与标准', note: '合同未约定逾期利息的，可主张按违约造成的损失（第 584 条）或参照 LPR 计算资金占用损失；约定的利息、违约金并用时注意不超过实际损失过多。', basis: b([C_MFL, 584]) },
      { re: /风险|毁损|灭失|运输/, kw: '风险', name: '风险负担与交付时点', note: '标的物毁损、灭失的风险自交付时转移（第 604 条），交付款项不等于交付货物，运输方式与验收顺序会直接影响责任归属。', basis: b([C_MFL, 604]) },
      { re: /定金/, kw: '定金', name: '定金罚则的适用', note: '定金不得超过主合同标的额的 20%，超出部分不产生定金效力（第 586 条）；定金与违约金只能择一主张（第 588 条）。', basis: b([C_MFL, 586], [C_MFL, 588]) },
      { re: /管辖|仲裁|法院|争议解决/, kw: '管辖', name: '管辖与争议解决方式', note: '合同纠纷由被告住所地或合同履行地法院管辖，可协议选择与争议有实际联系的地点（民诉法第 24、35 条）；仲裁与诉讼只能择一。', basis: b([C_MSF, 24], [C_MSF, 35]) },
    ],
    evidences: [
      { name: '合同 / 订单 / 确认单', purpose: '证明合同关系成立及价款、交付、验收、违约等核心约定。', haveRe: /合同|订单|确认单|采购/ },
      { name: '交付凭证（送货单、签收单、物流单）', purpose: '证明货物已交付、交付时间与签收人，固定风险转移时点。', haveRe: /送货|签收|物流|交付|送达/ },
      { name: '验收记录 / 质检报告', purpose: '证明货物质量符合约定，或反驳对方的质量抗辩。', haveRe: /验收|检验|质检|检测/ },
      { name: '付款凭证（银行流水、发票）', purpose: '证明已付款金额、付款时间，用于计算欠付余额。', haveRe: /付款|支付|发票|流水|转账/ },
      { name: '对账单 / 往来函件 / 催款记录', purpose: '证明双方对账结果、催告事实，并可中断诉讼时效。', haveRe: /对账|催告|催款|函|微信|邮件/ },
    ],
    strategies: [
      { title: '原告（主张货款）要点', points: ['先固定「合同 + 交付凭证 + 对账单」三件套，形成完整闭环；', '逾期利息主张写明起算日、基数和标准（约定利率或 LPR），避免模糊；', '对方以质量问题抗辩的，用「超检验期未提异议 + 未举证质量不符」回击；', '金额较大时同步申请财产保全，锁定回款。'] },
      { title: '被告（抗辩）要点', points: ['核验对方是否已履行（质量、数量、交付时间）；', '质量异议要落在检验期内，否则只能转向「隐蔽瑕疵」路径并举证；', '对违约金过高的，主动请求酌减，举证实际损失更小；', '审查诉讼时效是否已过，已过则提出时效抗辩。'] },
    ],
  },

  service: {
    label: '服务 / 承揽合同纠纷',
    group: '合同',
    detect: [/服务合同|承揽|委托|技术服务|设计|咨询|代运营|软件开发|系统开发|App开发|小程序/, /服务费|报酬|成果|验收/],
    basis: b([C_MFL, 577], [C_MFL, 582], [C_MFL, 509], [C_MFL, 591]),
    definition: '服务、承揽类合同多属无名合同，参照适用合同编通则并类推委托/承揽规则。核心争议通常不在「是否成立合同」，而在「成果是否合格、是否达到验收标准」。',
    elements: [
      { name: '合同关系及服务范围', weight: '主要', desc: '服务内容、交付成果、期限与验收标准有约定或可据交易习惯确定。', test: /服务|承揽|委托|设计|开发|咨询|成果|验收|范围/ },
      { name: '我方已履行或对方未履行', weight: '主要', desc: '已提供服务并交付成果，或对方未按约付款、未配合提供必要资料。', test: /交付|提交|完成|履行|提供|配合|未付|未支付/ },
      { name: '验收标准与异议期', weight: '主要', desc: '成果是否达到约定标准；验收标准不明时按国家标准、行业标准或通常标准（第 511 条）。', test: /验收|标准|合格|质量|异议/ },
      { name: '损失或费用已发生', weight: '次要', desc: '为履约投入的成本、可得利益损失可举证。', test: /损失|费用|成本|报酬|款/ },
    ],
    focuses: [
      { re: /验收|标准|合格/, kw: '验收', name: '验收标准是否明确、能否客观判断', note: '标准不明确时按强制性国标、推荐性国标、行业标准、通常标准的顺序确定（第 511 条）；「满意为止」类主观标准难以主张。', basis: b([C_MFL, 511], [C_MFL, 582]) },
      { re: /解除|终止/, kw: '解除', name: '单方解除是否构成违约', note: '定作人可随时解除承揽合同、委托人可随时解除委托合同，但应赔偿对方因此遭受的损失（第 787 条、第 933 条）；服务方无正当理由中途退出则构成违约。', basis: b([C_MFL, 933], [C_MFL, 584]) },
      { re: /知识产权|著作权|成果归属/, kw: '知识产权', name: '交付成果的知识产权归属', note: '成果权属以约定优先；未约定的，委托创作成果的著作权原则上归受托人，委托方仅取得约定范围的许可。', basis: b([C_MFL, 509]) },
      { re: /报酬|服务费|付款/, kw: '付款', name: '付款节点与工作成果是否对应', note: '先付款后验收的安排会把风险压给付款方，主张时应结合「是否已交付合格成果」抗辩或要求结算。', basis: b([C_MFL, 526], [C_MFL, 525]) },
      { re: /损失扩大|减损/, kw: '损失', name: '是否有防止损失扩大的义务', note: '守约方未采取适当措施致损失扩大的，就扩大部分不得请求赔偿（第 591 条）。', basis: b([C_MFL, 591]) },
    ],
    evidences: [
      { name: '合同 / 需求书 / 会议纪要', purpose: '固定服务范围、交付成果与验收标准。', haveRe: /合同|需求|纪要|范围|标准/ },
      { name: '交付记录（邮件、网盘、系统提交）', purpose: '证明成果已按时交付、内容可核查。', haveRe: /交付|提交|发送|邮件|上传/ },
      { name: '验收意见 / 修改往来', purpose: '证明验收结论或对方多次改稿的过程。', haveRe: /验收|修改|意见|确认/ },
      { name: '付款与发票', purpose: '证明已付/未付金额及开票情况。', haveRe: /付款|支付|发票/ },
    ],
    strategies: [
      { title: '服务方要点', points: ['把「已交付成果 + 对方已使用/未提异议」作为完成履行的证据主线；', '验收标准要提前书面化，避免「满意为止」；', '对方反复改稿的，主张增加工作量对应的合理费用。'] },
      { title: '委托方要点', points: ['扣住「成果不合格」举证，必要时申请第三方鉴定；', '检查是否有单方任意解除权，行使时注意赔偿范围；', '付款节点与验收绑定，未验收可暂缓付款。'] },
    ],
  },

  loan: {
    label: '民间借贷 / 借款合同纠纷',
    group: '合同',
    detect: [/借款|借贷|借条|欠条|出借|借款人|本息|还款/, /利息|利率|本金/],
    basis: b([C_MFL, 667], [C_MFL, 679], [C_MFL, 680], [C_MFL, 674]),
    definition: '借款合同自贷款人提供借款时成立（自然人之间）。本金、利息、逾期利息与利率上限是核心争点；高利放贷被禁止，利率不得超过合同成立时一年期 LPR 的四倍。',
    elements: [
      { name: '借贷合意', weight: '主要', desc: '有借条、借款合同，或转账附言、聊天记录能证明借贷意思。', test: /借条|借款|借据|借贷|出借|转账|附言/ },
      { name: '款项实际交付', weight: '主要', desc: '证明借款本金已实际出借（转账流水、现金收条、见证人）。', test: /转账|交付|出借|到账|流水|现金|收款/ },
      { name: '借款已到期或符合提前收回条件', weight: '主要', desc: '约定还款期届满，或未约定还款期但已合理催告；未按约定用途使用借款的，出借人可提前收回。', test: /到期|逾期|催告|未还|未归还|用途/ },
      { name: '利率约定合法', weight: '次要', desc: '约定利率不超过合同成立时一年期 LPR 的四倍，且利息未在本金中预先扣除。', test: /利率|利息|年化|%/ },
    ],
    focuses: [
      { re: /利息|利率|年化|LPR/, kw: '利息', name: '利率是否超过司法保护上限', note: '民间借贷利率超过合同成立时一年期 LPR 四倍的部分不受保护（第 680 条及民间借贷司法解释）；约定「砍头息」的，按实际借款数额还本计息（第 670 条）。', basis: b([C_MFL, 680], [C_MFL, 670]) },
      { re: /逾期|逾期利息/, kw: '逾期', name: '逾期利息的计算', note: '未按约定期限返还的，应按约定或国家有关规定支付逾期利息（第 674 条）；未约定借期利率的，逾期利息可参照当时 LPR 计算。', basis: b([C_MFL, 674]) },
      { re: /提前|提前还款/, kw: '提前', name: '提前还款与展期', note: '借款人提前返还的，除另有约定外按实际借款期间计算利息（第 675 条）；展期须经出借人同意。', basis: b([C_MFL, 675], [C_MFL, 677]) },
      { re: /用途|挪作他用/, kw: '用途', name: '借款用途违约', note: '未按约定用途使用借款的，出借人可停止发放、提前收回或解除合同（第 676 条）。', basis: b([C_MFL, 676]) },
      { re: /保证|担保|连带/, kw: '保证', name: '保证人的责任', note: '保证方式约定不明的，按一般保证处理（第 686 条），债权人须先就债务人财产强制执行；保证期间未约定的为主债务履行期届满后六个月。', basis: b([C_MFL, 686], [C_MFL, 692]) },
      { re: /时效|三年|诉讼时效/, kw: '时效', name: '诉讼时效', note: '借款合同适用三年诉讼时效（第 188 条），自约定还款期届满之日起算；定期催收可中断时效。', basis: b([C_MFL, 188]) },
    ],
    evidences: [
      { name: '借条 / 借款合同 / 借据', purpose: '证明借贷合意、金额、利率与还款期限。', haveRe: /借条|借据|借款|合同/ },
      { name: '转账凭证（银行流水、微信/支付宝）', purpose: '证明本金实际交付，是自然人借款成立的关键。', haveRe: /转账|流水|微信|支付宝|支付/ },
      { name: '催款记录', purpose: '证明催告事实并中断诉讼时效。', haveRe: /催款|催告|函|聊天/ },
      { name: '对方身份信息', purpose: '明确被告身份与送达地址，用于立案。', haveRe: /身份证|住址|电话/ },
    ],
    strategies: [
      { title: '出借人要点', points: ['转账备注写明「借款」，避免被辩称是货款/赠与；', '利息主张以「实际出借金额」为基数，剔除预先扣除部分；', '保证人一并列为被告并主张连带责任（若约定明确）。'] },
      { title: '借款人要点', points: ['核对本金是否被「砍头息」；', '主张利率超 LPR 四倍的部分无效；', '已还款项按先息后本或约定顺序主张抵扣；', '核查诉讼时效。'] },
    ],
  },

  lease: {
    label: '房屋租赁合同纠纷',
    group: '合同',
    detect: [/租赁|出租|承租|租金|押金|退租|租房/, /房东|租户/],
    basis: b([C_MFL, 703], [C_MFL, 708], [C_MFL, 722], [C_MFL, 716]),
    definition: '出租人交付房屋、承租人支付租金。欠租解除、押金退还、维修责任、转租与房屋买卖对租赁的影响是高频争点；六个月以上租赁应采用书面形式。',
    elements: [
      { name: '租赁关系成立', weight: '主要', desc: '有书面合同或能证明实际交付房屋、支付租金的事实。', test: /租赁|出租|承租|合同|押金|租金/ },
      { name: '我方已履行（交付/付租）', weight: '主要', desc: '出租人已交付房屋，或承租人已按约支付租金与押金。', test: /交付|交房|入住|支付|付租|押金/ },
      { name: '对方违约（欠租/擅自转租/毁损/拒退押金）', weight: '主要', desc: '承租人无正当理由欠租、转租，或出租人拒不退还押金、未尽维修义务。', test: /欠租|未付|转租|损坏|毁损|押金|维修|退还/ },
      { name: '损失与费用可计算', weight: '次要', desc: '欠付租金、房屋损坏损失、违约金等金额可举证。', test: /损失|违约金|费用|元|金额/ },
    ],
    focuses: [
      { re: /欠租|未付租金|逾期.*租/, kw: '租金', name: '欠付租金的解除权', note: '承租人无正当理由未支付或迟延支付租金的，出租人可催告其在合理期限内支付；逾期不支付的，出租人可解除合同（第 722 条）。', basis: b([C_MFL, 722], [C_MFL, 721]) },
      { re: /押金|保证金/, kw: '押金', name: '押金的性质与退还条件', note: '押金是履约担保，非损失不得随意扣留；返还条件、扣除范围与期限应在合同中明确，否则退还标准易生争议。', basis: b([C_MFL, 703]) },
      { re: /转租|转借/, kw: '转租', name: '转租是否经出租人同意', note: '承租人未经出租人同意转租的，出租人可解除合同（第 716 条）；次承租人造成的损失由承租人赔偿。', basis: b([C_MFL, 716]) },
      { re: /维修|修缮|设施损坏/, kw: '维修', name: '维修义务的承担', note: '除另有约定外，出租人应履行租赁物的维修义务（第 712 条）；承租人可请求维修，出租人怠于维修的，承租人可自行维修并主张费用（第 713 条）。', basis: b([C_MFL, 712], [C_MFL, 713]) },
      { re: /出售|买卖|所有权|优先购买/, kw: '买卖', name: '房屋出售对租赁的影响', note: '「买卖不破租赁」——租赁物在承租人占有期间所有权变动的，不影响租赁合同效力（第 725 条）；出租人出售前应通知承租人，承租人享同等条件优先购买权（第 726 条）。', basis: b([C_MFL, 725], [C_MFL, 726]) },
      { re: /租期|二十年|20年/, kw: '租期', name: '租赁期限的合法性', note: '租赁期限不得超过二十年，超过部分无效（第 705 条）；六个月以上应采用书面形式（第 707 条）。', basis: b([C_MFL, 705], [C_MFL, 707]) },
    ],
    evidences: [
      { name: '租赁合同', purpose: '证明租赁关系、租金、押金与使用范围约定。', haveRe: /合同|租赁/ },
      { name: '租金 / 押金支付凭证', purpose: '证明履约情况与已付金额。', haveRe: /支付|转账|流水|押金/ },
      { name: '房屋交接单 / 现状照片', purpose: '证明交付时房屋状态，区分自然损耗与人为损坏。', haveRe: /交接|照片|现状|验收/ },
      { name: '催租 / 解除通知', purpose: '证明已催告或已行使解除权，固定送达事实。', haveRe: /催告|催租|通知|解除/ },
      { name: '维修沟通 / 物业水电单据', purpose: '证明维修责任与费用承担。', haveRe: /维修|水电|物业|单据/ },
    ],
    strategies: [
      { title: '出租人要点', points: ['欠租解除前先书面催告，并保留送达证据；', '押金扣除要有明细（欠租、水电、损坏），不能「一律不退」；', '对擅自转租/改结构的，固定证据后行使解除权。'] },
      { title: '承租人要点', points: ['押金「一律不退」条款可能无效，主张按实际损失扣除；', '房屋存在安全隐患或未维修的，可主张减少租金；', '房东出售房屋的，主张优先购买权或「买卖不破租赁」。'] },
    ],
  },

  construction: {
    label: '建设工程施工合同纠纷',
    group: '合同',
    detect: [/建设工程|施工合同|承建|发包|承包/, /工程款|竣工验收|竣工|工程量|签证|造价|结算/, /开发商|中标|建筑公司/],
    basis: b([C_MFL, 509], [C_MFL, 577], [C_MFL, 807]),
    definition: '建设工程施工合同纠纷专业性强，涉及工程款结算、质量、工期与优先受偿权。工程价款债权就工程折价或拍卖价款优先受偿（第 807 条）；转包、违法分包、挂靠等情形还需对照《建工司法解释（一）》。',
    elements: [
      { name: '施工合同关系（含结算依据）', weight: '主要', desc: '有书面合同或中标文件，以及结算价、计价方式的约定。', test: /施工|合同|承包|发包|结算|计价|中标/ },
      { name: '工程已完工并交付 / 已验收', weight: '主要', desc: '竣工验收合格、已交付使用，或对方擅自使用。', test: /竣工|验收|交付|使用|完工/ },
      { name: '发包人未按约支付工程款', weight: '主要', desc: '有结算文件、对账单或欠付事实。', test: /未付|欠付|拖欠|工程款|未支付/ },
      { name: '质量与结算无实质争议', weight: '次要', desc: '已排除或能反驳质量、工期反诉，或已达成结算协议。', test: /质量|工期|签证|变更/ },
    ],
    focuses: [
      { re: /工程款|结算|欠付|拖欠/, kw: '工程款', name: '工程款结算依据与欠付事实', note: '结算书、签证单、竣工图是确定工程量的核心依据；无结算协议时可能需造价鉴定。', basis: b([C_MFL, 509]) },
      { re: /优先受偿|优先权|折价|拍卖/, kw: '优先受偿', name: '建设工程价款优先受偿权', note: '发包人逾期不支付的，承包人对工程折价或拍卖价款优先受偿（第 807 条），但行使有期限与范围限制，应及时主张。', basis: b([C_MFL, 807]) },
      { re: /质量|验收|不合格/, kw: '质量', name: '工程质量与竣工验收', note: '质量不合格且未修复的，工程款主张会受到抗辩；验收合格是请求支付的主要前提。', basis: b([C_MFL, 577]) },
      { re: /工期|延误|顺延/, kw: '工期', name: '工期延误的责任归属', note: '工期顺延须有签证或法定事由；发包方原因导致的停工、窝工可主张相应损失。', basis: b([C_MFL, 577]) },
      { re: /转包|分包|挂靠|实际施工人/, kw: '实际施工人', name: '转包、违法分包与实际施工人', note: '转包、违法分包、挂靠情形下合同效力与责任主体复杂，需结合《建工司法解释（一）》逐案判断。', basis: b([C_MFL, 509]) },
    ],
    evidences: [
      { name: '施工合同 / 中标通知书', purpose: '证明合同关系、承包范围与计价方式。', haveRe: /合同|中标|施工/ },
      { name: '竣工图 / 竣工验收报告', purpose: '证明工程量与验收合格，是结算的基础。', haveRe: /竣工|验收|报告/ },
      { name: '结算书 / 对账单 / 签证单', purpose: '证明工程量变更与应付款金额。', haveRe: /结算|对账|签证|变更/ },
      { name: '付款凭证', purpose: '证明已付款金额，计算欠付余额。', haveRe: /支付|付款|转账/ },
    ],
    strategies: [
      { title: '承包人要点', points: ['尽早固定「竣工验收 + 结算书」，避免拖入造价鉴定；', '及时在法定期限内主张优先受偿权；', '停工、窝工损失保留签证与同期记录。'] },
      { title: '发包人要点', points: ['以质量不合格、未验收为抗辩，必要时申请质量鉴定；', '核对工程量与签证真实性；', '对违法转包、挂靠，主张合同无效及相应后果。'] },
    ],
  },

  labor: {
    label: '劳动争议',
    group: '劳动',
    detect: [/劳动|用工|工资|加班|解除劳动合同|开除|试用期|竞业限制|工伤|社保/, /劳动者|用人单位|公司.*员工/],
    basis: b([C_LCL, 10], [C_LCL, 46], [C_LCL, 47], [C_LCL, 87], [C_LDZC, 27]),
    definition: '劳动争议实行「仲裁前置」，一般须先申请劳动仲裁（劳动争议调解仲裁法第 5 条），仲裁时效为一年。违法解除赔偿金为经济补偿的二倍；未签书面劳动合同有双倍工资风险。',
    elements: [
      { name: '劳动关系成立', weight: '主要', desc: '有劳动合同，或通过工资流水、考勤、社保、工作证等证明事实劳动关系。', test: /劳动合同|用工|工资|考勤|社保|工作证|劳动关系/ },
      { name: '争议所依据的事实', weight: '主要', desc: '违法解除、拖欠工资、未签书面合同、未缴社保等具体事实。', test: /解除|开除|拖欠|工资|未签|社保|加班|辞退/ },
      { name: '已履行仲裁前置程序', weight: '主要', desc: '已申请劳动仲裁；未经仲裁直接起诉的，法院一般不予受理（部分情形除外）。', test: /仲裁|申请仲裁/ },
      { name: '未超过仲裁时效', weight: '次要', desc: '自知道或应当知道权利被侵害之日起一年内申请仲裁。', test: /一年内|时效|近期|最近/ },
    ],
    focuses: [
      { re: /违法解除|违法终止|辞退|开除/, kw: '违法解除', name: '解除是否违法及赔偿金', note: '用人单位违法解除或终止劳动合同的，应按经济补偿标准的二倍支付赔偿金（第 87 条）；经济补偿按工作年限每满一年支付一个月工资（第 47 条）。', basis: b([C_LCL, 87], [C_LCL, 47], [C_LCL, 39]) },
      { re: /经济补偿|N\+1|补偿金/, kw: '经济补偿', name: '经济补偿的计算', note: '协商解除、无过失性辞退、合同终止等法定情形应支付经济补偿（第 46 条），标准见第 47 条（月工资、三倍封顶、十二年上限）。', basis: b([C_LCL, 46], [C_LCL, 47]) },
      { re: /双倍工资|二倍工资|未签订书面/, kw: '二倍工资', name: '未签书面劳动合同的双倍工资', note: '用工之日起超过一个月不满一年未签书面合同的，应每月支付二倍工资（第 82 条），主张有期限限制，须及时行使。', basis: b([C_LCL, 82], [C_LCL, 10]) },
      { re: /试用期/, kw: '试用期', name: '试用期的合法性', note: '试用期不得超过法定上限（第 19 条），试用期工资不得低于转正工资的 80% 且不低于最低工资（第 20 条）。', basis: b([C_LCL, 19], [C_LCL, 20]) },
      { re: /竞业限制|竞业禁止/, kw: '竞业限制', name: '竞业限制的效力与补偿', note: '竞业限制期限不超过二年，且用人单位须按月支付经济补偿（第 23、24 条），未约定补偿的条款执行力弱。', basis: b([C_LCL, 23], [C_LCL, 24]) },
      { re: /加班|加班费/, kw: '加班', name: '加班费的计算', note: '安排加班的，应按国家规定支付加班费（第 31 条）；「加班费已包含在工资中」的约定通常不被支持。', basis: b([C_LCL, 31]) },
      { re: /仲裁时效|一年/, kw: '时效', name: '仲裁时效与仲裁前置', note: '劳动仲裁时效为一年（第 27 条），欠付劳动报酬的时效自劳动关系终止之日起算；须先仲裁后诉讼（第 5 条）。', basis: b([C_LDZC, 27], [C_LDZC, 5]) },
    ],
    evidences: [
      { name: '劳动合同 / 录用通知', purpose: '证明劳动关系与约定条件。', haveRe: /合同|录用|入职/ },
      { name: '工资流水 / 考勤记录', purpose: '证明工资标准、发放时间与加班事实。', haveRe: /工资|流水|考勤|打卡/ },
      { name: '解除通知 / 辞退证明', purpose: '证明解除事实、理由与时间。', haveRe: /解除|辞退|通知|开除/ },
      { name: '社保记录 / 工作证 / 工作沟通', purpose: '证明事实劳动关系与在职期间。', haveRe: /社保|工作证|聊天|群/ },
      { name: '仲裁申请书 / 受理通知', purpose: '证明已履行仲裁前置程序。', haveRe: /仲裁/ },
    ],
    strategies: [
      { title: '劳动者要点', points: ['先固定劳动关系证据（合同、流水、考勤、沟通记录）；', '违法解除主张 2N，注意区分 N、N+1、2N 的适用情形；', '未签书面合同的双倍工资有期限，尽早主张；', '一年仲裁时效，从知道权利受损之日起算。'] },
      { title: '用人单位要点', points: ['举证解除的法定事由与程序（工会通知、送达）；', '对「违法解除」主张经济补偿而非赔偿金；', '双倍工资抗辩时效与「已补签」事实；', '竞业限制要补足经济补偿才能约束员工。'] },
    ],
  },

  tort: {
    label: '侵权损害赔偿纠纷',
    group: '侵权',
    detect: [/侵权|损害|人身|交通事故|医疗|名誉|隐私|打伤|撞伤|受伤/, /赔偿|医疗费|误工/],
    basis: b([C_MFL, 1165], [C_MFL, 1179], [C_MFL, 1191], [C_MFL, 1198]),
    definition: '一般侵权采过错责任：须同时具备加害行为、损害后果、因果关系与过错四要件（第 1165 条）。人身损害赔偿范围见第 1179 条；用人单位对其工作人员履职造成他人损害承担责任（第 1191 条）。',
    elements: [
      { name: '存在加害行为', weight: '主要', desc: '对方实施了侵害行为（作为或不作为），如碰撞、殴打、未尽安保义务。', test: /撞|打|侵害|碰撞|事故|未尽|疏于/ },
      { name: '存在损害后果', weight: '主要', desc: '人身或财产实际受损（医疗费、误工、财产毁损等），有票据或鉴定。', test: /受伤|医疗|误工|损失|损坏|残疾|死亡/ },
      { name: '行为与损害有因果关系', weight: '主要', desc: '损害系由该行为直接或相当程度地引起，必要时通过鉴定证明。', test: /导致|造成|引起|因/ },
      { name: '对方存在过错或应担责', weight: '次要', desc: '一般侵权须证明过错；特殊侵权（如用工、安保义务）适用相应归责规则。', test: /过错|故意|过失|责任/ },
    ],
    focuses: [
      { re: /过错|过失|故意/, kw: '过错', name: '归责原则与过错', note: '一般侵权由受害人举证对方过错（第 1165 条）；无民事行为能力人、用人单位责任等情形适用推定或替代责任。', basis: b([C_MFL, 1165]) },
      { re: /医疗费|误工费|护理费|残疾|丧葬|死亡赔偿/, kw: '医疗费', name: '人身损害赔偿项目', note: '人身损害可主张医疗费、护理费、交通费、营养费、住院伙食补助费、误工费，造成残疾或死亡的还有残疾赔偿金、丧葬费与死亡赔偿金（第 1179 条）。', basis: b([C_MFL, 1179]) },
      { re: /用人单位|员工|工作人员|执行工作/, kw: '用人单位', name: '用人单位替代责任', note: '用人单位的工作人员因执行工作任务造成他人损害的，由用人单位承担责任，可向有故意或重大过失的工作人员追偿（第 1191 条）。', basis: b([C_MFL, 1191]) },
      { re: /宾馆|商场|公共场所|安全保障/, kw: '安全保障', name: '安全保障义务', note: '经营场所、公共场所的经营者、管理者未尽安全保障义务造成损害的，承担相应责任（第 1198 条）。', basis: b([C_MFL, 1198]) },
      { re: /精神损害|精神抚慰/, kw: '精神损害', name: '精神损害赔偿', note: '侵害人身权益造成严重精神损害的，可主张精神损害赔偿；标准视过错程度、后果与当地经济水平酌定。', basis: b([C_MFL, 1165]) },
    ],
    evidences: [
      { name: '侵权事实证据（照片、视频、报警记录）', purpose: '证明加害行为发生的时间、地点与过程。', haveRe: /照片|视频|报警|监控|记录/ },
      { name: '损害后果证据（病历、票据、鉴定）', purpose: '证明损害范围与损失金额。', haveRe: /病历|医疗|票据|鉴定|伤残/ },
      { name: '因果关系证据（司法鉴定）', purpose: '证明损害由该行为引起。', haveRe: /鉴定|因果/ },
      { name: '责任主体证据（身份、雇佣关系）', purpose: '锁定被告与替代责任主体。', haveRe: /员工|雇佣|单位|公司/ },
    ],
    strategies: [
      { title: '受害人要点', points: ['第一时间固定现场证据与报警记录；', '保留全部医疗票据、交通票据，整理误工证明；', '伤情严重及时做伤残鉴定，锁定赔偿基数；', '把用人单位/经营者一并列为被告。'] },
      { title: '加害方要点', points: ['抗辩受害人自身过错，主张过错相抵；', '核对赔偿项目与标准，剔除无票据部分；', '证明已尽到注意或安全保障义务。'] },
    ],
  },

  guarantee: {
    label: '保证 / 担保责任纠纷',
    group: '合同',
    detect: [/保证|担保|连带责任|一般保证|抵押|质押|担保人/, /保证期间|保证人/],
    basis: b([C_MFL, 681], [C_MFL, 686], [C_MFL, 688], [C_MFL, 692]),
    definition: '保证合同为债权提供人保。保证方式约定不明的按一般保证（享有先诉抗辩权）；保证期间是保证人承担责任的期限，未约定或约定不明的为主债务履行期届满后六个月。',
    elements: [
      { name: '保证合同成立（书面）', weight: '主要', desc: '有书面保证合同、担保条款，或保证人在主合同上以保证人身份签字。', test: /保证|担保|保证人|保证条款/ },
      { name: '主债务成立且未清偿', weight: '主要', desc: '主债权债务合法有效，债务人到期未清偿。', test: /债务|借款|到期|未清偿|未还/ },
      { name: '保证方式与范围明确', weight: '主要', desc: '约定连带责任保证或一般保证，以及保证的债务范围。', test: /连带责任|一般保证|范围/ },
      { name: '未过保证期间', weight: '次要', desc: '在保证期间内已向保证人主张，或向债务人起诉/仲裁。', test: /保证期间|六个月|主张/ },
    ],
    focuses: [
      { re: /保证方式|一般保证|连带责任/, kw: '一般保证', name: '保证方式的认定', note: '保证方式没有约定或约定不明确的，按一般保证承担保证责任（第 686 条）；一般保证人享有先诉抗辩权，债权人须先就债务人财产强制执行。', basis: b([C_MFL, 686], [C_MFL, 687], [C_MFL, 688]) },
      { re: /保证期间/, kw: '保证期间', name: '保证期间是否已过', note: '未约定或约定不明的，保证期间为主债务履行期限届满之日起六个月（第 692 条）；期间内未主张的，保证人免责（第 693 条）。', basis: b([C_MFL, 692], [C_MFL, 693]) },
      { re: /主合同变更|变更/, kw: '变更', name: '主合同变更对保证人的影响', note: '未经保证人书面同意变更主合同加重债务的，保证人对加重部分不承担责任（第 695 条）。', basis: b([C_MFL, 695]) },
      { re: /债权转让|转让/, kw: '转让', name: '债权转让与保证', note: '债权转让未通知保证人的，对保证人不发生效力；约定禁止转让的，未经保证人书面同意，保证人对受让人免责（第 696 条）。', basis: b([C_MFL, 696]) },
      { re: /抗辩/, kw: '抗辩', name: '保证人的抗辩权', note: '保证人可主张债务人对债权人的抗辩；债务人放弃抗辩的，保证人仍有权主张（第 701 条）。', basis: b([C_MFL, 701]) },
    ],
    evidences: [
      { name: '保证合同 / 担保条款', purpose: '证明保证合意、方式、范围与期间。', haveRe: /保证|担保/ },
      { name: '主合同 / 债权凭证', purpose: '证明主债务成立与到期。', haveRe: /合同|借条|借款/ },
      { name: '催款通知（在保证期间内）', purpose: '证明已向保证人主张，未过保证期间。', haveRe: /催款|通知|主张/ },
      { name: '公司对外担保的决议文件', purpose: '涉及公司担保的，核对是否经股东会/董事会决议。', haveRe: /决议|股东会|董事会/ },
    ],
    strategies: [
      { title: '债权人要点', points: ['保证方式写清「连带责任保证」，避免落入一般保证的先诉抗辩；', '在保证期间内书面主张并保留送达证据；', '公司担保要审查决议，避免担保无效。'] },
      { title: '保证人要点', points: ['主张按一般保证处理，行使先诉抗辩权；', '核查保证期间是否已过；', '主张主合同加重部分与保证人无关；', '援引债务人的抗辩与诉讼时效。'] },
    ],
  },

};

CASE_TYPES.general = {
  label: '合同 / 民商事纠纷',
  group: '通用',
  detect: [/合同|协议|约定|履行|违约|争议|纠纷/],
  basis: b([C_MFL, 509], [C_MFL, 577], [C_MFL, 188]),
  definition: '未能明确归类为某一专类合同，按合同编通则的一般规则分析：全面履行（第 509 条）、违约责任（第 577 条）、损失赔偿（第 584 条）、诉讼时效三年（第 188 条）。',
  elements: [
    { name: '存在合同关系', weight: '主要', desc: '有书面或可证明的口头约定，双方主体明确。', test: /合同|协议|约定|双方/ },
    { name: '我方已履行 / 对方未履行', weight: '主要', desc: '证明自身履行与对方违约的事实。', test: /履行|交付|支付|违约|未付/ },
    { name: '损失与金额可计算', weight: '次要', desc: '损失金额、利息、费用有证据支撑。', test: /损失|金额|元|利息|费用/ },
  ],
  focuses: [
    { re: /违约/, kw: '违约', name: '违约责任', note: '一方不履行或不完全履行的，承担继续履行、补救或赔偿损失（第 577 条）；赔偿含可得利益，以可预见为限（第 584 条）。', basis: b([C_MFL, 577], [C_MFL, 584]) },
    { re: /解除/, kw: '解除', name: '合同解除', note: '法定解除情形见第 563 条，解除应通知对方（第 565 条），解除后仍可主张违约赔偿（第 566 条）。', basis: b([C_MFL, 563], [C_MFL, 565]) },
    { re: /时效|三年/, kw: '时效', name: '诉讼时效', note: '一般诉讼时效三年，自知道或应当知道权利受损及义务人之日起算（第 188 条）。', basis: b([C_MFL, 188]) },
  ],
  evidences: [
    { name: '合同 / 往来函件', purpose: '证明合同关系与约定内容。', haveRe: /合同|函|协议/ },
    { name: '履行凭证', purpose: '证明交付、付款等履行事实。', haveRe: /交付|支付|履行/ },
    { name: '催告 / 协商记录', purpose: '证明催告与协商过程，可中断时效。', haveRe: /催告|协商|通知/ },
  ],
  strategies: [
    { title: '通用主张要点', points: ['先厘清请求权基础（违约/解除/赔偿），再组织证据；', '金额主张写明计算过程；', '核查诉讼时效并固定中断证据。'] },
  ],
};

/* ───────── 案由识别 ───────── */

function detectCaseType(text) {
  let best = null;
  for (const [id, t] of Object.entries(CASE_TYPES)) {
    if (id === 'general') continue;
    let s = 0;
    for (const re of t.detect) if (re.test(text)) s += 1;
    if (!best || s > best.s) best = { id, name: t.label, s };
  }
  return (best && best.s > 0) ? best : { id: 'general', name: CASE_TYPES.general.label, s: 0 };
}

function matchedTerms(text, type) {
  const terms = [];
  const seen = new Set();
  const push = (term, weight) => {
    if (!term || seen.has(term)) return;
    seen.add(term);
    if (text.includes(term)) terms.push({ term, weight });
  };
  const t = CASE_TYPES[type] || CASE_TYPES.general;
  (t.focuses || []).forEach(f => { if (f.kw) push(f.kw, 5); });
  ['违约金', '逾期', '利息', '定金', '解除', '质量', '验收', '交付', '付款', '押金', '转租', '维修', '借款', '拖欠',
   '试用期', '竞业限制', '加班', '工资', '经济补偿', '赔偿金', '二倍工资', '书面劳动合同', '工伤', '社会保险',
   '时效', '侵权', '人身损害', '医疗费', '误工费', '精神损害', '交通事故', '名誉', '隐私', '个人信息', '保证',
   '连带责任', '一般保证', '保证期间', '担保', '股权', '出资', '股东', '工程款', '优先受偿', '竣工验收', '工期',
   '消费者', '欺诈', '格式条款'].forEach(k => push(k, 3));
  return terms;
}

function matchExcerpt(text, re) {
  try {
    const m = text.match(re);
    return m ? m[0].trim().slice(0, 40) : '';
  } catch (e) { return ''; }
}

/* ───────── 主流程 ───────── */

function analyzeCase(text, typeSel, role) {
  const t = String(text || '').trim();
  const detected = detectCaseType(t);
  const type = (typeSel === 'auto' || !CASE_TYPES[typeSel]) ? detected.id : typeSel;
  const typeInfo = Object.assign({ name: CASE_TYPES[type].label }, CASE_TYPES[type]);

  const amountObj = extractAmount(t);
  const amount = amountObj ? amountObj.amt : null;
  const amountRaw = amountObj ? amountObj.raw : '';
  const dates = extractDates(t);
  const fee = amount ? estimateCourtFee(amount) : null;

  // 时效估算（劳动仲裁 1 年，其余按 3 年）
  const years = type === 'labor' ? 1 : 3;
  const limLaw = type === 'labor' ? '《劳动争议调解仲裁法》第27条' : '《民法典》第188条';
  let limit;
  if (!dates.length) {
    limit = { years, expired: false, anchor: null, state: 'unknown', note: '文本中未识别出日期，无法估算时效起算点，请结合合同履行时间人工判断。' };
  } else {
    const anchor = dates[dates.length - 1];
    const [y, mo, d] = anchor.date.split('-').map(Number);
    const diff = (new Date() - new Date(y, mo - 1, d)) / (365.25 * 24 * 3600 * 1000);
    const expired = diff > years;
    if (expired) limit = { years, expired, anchor, state: 'bad', note: `最近可识别日期 ${anchor.date} 距现在约 ${(Math.round(diff * 10) / 10)} 年，已超过一般 ${years} 年时效，须重点核查是否存在时效中断、中止事由（催款、起诉、对方同意履行等），否则有败诉风险（${limLaw}）。` };
    else if (diff > years - 1) limit = { years, expired, anchor, state: 'warn', note: `最近可识别日期 ${anchor.date} 距现在约 ${(Math.round(diff * 10) / 10)} 年，接近 ${years} 年时效，建议尽快固定主张权利的证据（催款函、起诉或申请仲裁可中断时效，${limLaw}）。` };
    else limit = { years, expired, anchor, state: 'ok', note: `最近可识别日期 ${anchor.date} 距今约 ${(Math.round(diff * 10) / 10)} 年，处于 ${years} 年时效内（${limLaw}）。` };
  }

  // 构成要件命中
  const elements = (typeInfo.elements || []).map(e => Object.assign({}, e, { hit: !!(e.test && e.test.test(t)) }));
  const missList = elements.filter(e => !e.hit);

  // 争议焦点（命中 + 未命中）
  const focuses = [];
  const focusMiss = [];
  (typeInfo.focuses || []).forEach((f, i) => {
    const hit = f.re.test(t);
    const item = {
      id: 'f' + (i + 1),
      name: f.name,
      level: focusLevel(f.name),
      note: f.note,
      basis: f.basis || [],
      kw: f.kw,
      excerpt: hit ? matchExcerpt(t, f.re) : '',
    };
    if (hit) focuses.push(item);
    else focusMiss.push(item);
  });

  // 证据（checked 为「是否已收集」的可勾选状态，默认沿用案情线索判断）
  const evidence = (typeInfo.evidences || []).map(e => {
    const have = !!(e.haveRe && e.haveRe.test(t));
    return { name: e.name, purpose: e.purpose, have, checked: have };
  });

  const terms = matchedTerms(t, type);
  const related = relatedArticles(terms, 8);

  // 评分：证据完整度（主要要件缺 15、次要缺 8；时效已过再扣 30、临近扣 10）
  let score = 100;
  for (const e of elements) if (!e.hit) score -= (e.weight === '主要' ? 15 : 8);
  if (limit.state === 'bad') score -= 30;
  else if (limit.state === 'warn') score -= 10;
  score = Math.max(5, score);
  const level = score >= 80 ? 'low' : score >= 60 ? 'mid' : 'high';

  return {
    text: t, type, role,
    typeInfo, detected,
    score, level,
    amount, amountRaw,
    dates,
    limit,
    elements, missList,
    focuses, focusMiss,
    evidence,
    strategies: typeInfo.strategies || [],
    definition: typeInfo.definition || '',
    related,
    fee,
    counts: { focuses: focuses.length, elements: elements.length, related: related.length },
  };
}

/* ───────── 渲染 ───────── */

const LIM_META = { ok: ['ok', '时效内'], warn: ['warn', '临近时效'], bad: ['bad', '可能已过时效'], unknown: ['warn', '未识别到日期'] };

function caseResult() { return $('#caseResult'); }

function renderCase(r) {
  const host = caseResult();
  host.classList.remove('hidden');
  const tip = $('#caseTip');
  if (tip) tip.classList.add('hidden');

  const lim = LIM_META[r.limit.state] || ['warn', r.limit.state];
  const roleText = r.role === 'plaintiff' ? '原告 / 申请人视角' : r.role === 'defendant' ? '被告 / 被申请人视角' : '中立研判';
  const lvText = r.level === 'high' ? '证据缺口较大' : r.level === 'mid' ? '基本框架成立，待补证' : '证据较充分';

  const facts = [
    { label: '识别案由', value: r.typeInfo.label, cls: '' },
    { label: '我方视角', value: roleText, cls: '' },
    { label: '涉诉金额', value: r.amount ? `${r.amount.toLocaleString('zh-CN')} 元` : '未识别', note: r.amount ? `原文：${r.amountRaw}` : '可人工补全金额以估算诉讼费', cls: r.amount ? '' : 'warn' },
    { label: '关键日期', value: r.dates.length ? `${r.dates.length} 处` : '未识别', note: r.dates.length ? `最近：${r.dates[r.dates.length - 1].date}` : '补充日期可估算时效', cls: '' },
    { label: '时效状态', value: lim[1], cls: lim[0] },
    { label: '争议焦点', value: `${r.counts.focuses} 项`, cls: '' },
  ];
  const factsHtml = `<div class="case-facts">${facts.map(f => `
    <div class="fact ${f.cls}">
      <div class="fact-label">${escapeHtml(f.label)}</div>
      <div class="fact-value">${escapeHtml(f.value)}</div>
      ${f.note ? `<div class="fact-note">${escapeHtml(f.note)}</div>` : ''}
    </div>`).join('')}</div>`;

  const tlHtml = r.dates.length ? `
    <div class="panel">
      <div class="panel-head"><div class="panel-title"><h3>时间线</h3><span class="hint">按文本中出现的关键日期排序，用于核对履约与时效</span></div></div>
      <div style="padding:16px 20px 8px">
        <div class="tl">${r.dates.map((d, i) => {
          const ctx = escapeHtml(r.text.slice(Math.max(0, d.at - 20), Math.min(r.text.length, d.at + 36)).replace(/\s+/g, ' '));
          return `<div class="tl-row ${i === r.dates.length - 1 ? 'is-last' : ''}">
            <div class="tl-date">${escapeHtml(d.date)}</div>
            <div class="tl-text">${ctx}</div>
            <div class="tl-days">${i === r.dates.length - 1 ? '最新' : ''}</div>
          </div>`;
        }).join('')}</div>
        <div class="sem-verdict ${lim[0] === 'ok' ? 'ok' : lim[0] === 'bad' ? 'bad' : 'warn'}" style="margin:12px 0 8px">${escapeHtml(r.limit.note)}</div>
      </div>
    </div>` : '';

  const elementsHtml = `
    <div class="panel">
      <div class="panel-head"><div class="panel-title"><h3>请求权基础与构成要件</h3><span class="hint">「未提及」表示案情里还没写清，需补证，不代表不成立</span></div></div>
      <div style="padding:16px 20px">
        <div class="sem-verdict" style="margin:0 0 12px">${escapeHtml(r.definition)}</div>
        <div>${r.elements.map(e => {
          const state = e.hit ? 'ok' : 'miss';
          return `<div class="el-item ${state}">
            <span class="el-ico">${e.hit ? '✓' : '!'}</span>
            <div class="el-body">
              <div class="el-name">${escapeHtml(e.name)}<span class="el-weight">${escapeHtml(e.weight)}要件</span><span class="el-state">${e.hit ? '有表述' : '未提及'}</span></div>
              <div class="el-desc">${escapeHtml(e.desc)}</div>
              ${!e.hit ? `<div class="el-todo"><b>待补强：</b>补交能证明「${escapeHtml(e.name)}」的证据，或把相关事实写进案情。</div>` : ''}
            </div>
          </div>`;
        }).join('')}</div>
        <div class="el-basis"><span class="basis-label">核心依据</span>${r.typeInfo.basis.map(x => lawChipHtml(x.law, x.no)).join('')}</div>
      </div>
    </div>`;

  const focusHtml = `
    <div class="panel">
      <div class="panel-head"><div class="panel-title"><h3>争议焦点</h3><span class="hint">依据案情命中的焦点，逐项给出分析与法条</span></div></div>
      <div style="padding:16px 20px">
        ${r.focuses.length ? r.focuses.map(f => `
          <div class="strategy-block" style="margin-bottom:10px">
            <h4>${escapeHtml(f.name)}</h4>
            <p>${escapeHtml(f.note)}</p>
            ${f.basis && f.basis.length ? `<div class="el-basis" style="margin-top:8px"><span class="basis-label">依据</span>${f.basis.map(x => lawChipHtml(x.law, x.no)).join('')}</div>` : ''}
          </div>`).join('') : `<p class="empty-tip">未命中常见焦点关键词。可补充违约原因、金额、期限、质量、解除等要素，或在「案由」里手工选择。</p>`}
        ${r.focusMiss.length ? `
          <div style="margin-top:14px;border-top:1px dashed var(--line-2);padding-top:12px">
            <div style="font-size:11px;color:var(--ink-4);letter-spacing:.06em;margin-bottom:8px">其他可核查的焦点（未在案情中出现）</div>
            <div style="display:flex;flex-wrap:wrap;gap:6px">${r.focusMiss.map(f => `<span class="focus-tag">${escapeHtml(f.name)}</span>`).join('')}</div>
          </div>` : ''}
      </div>
    </div>`;

  const checkedCount = r.evidence.filter(e => e.checked).length;
  const evidenceHtml = `
    <div class="panel" id="evPanel">
      <div class="panel-head">
        <div class="panel-title"><h3>举证清单</h3><span class="hint">勾选已收集的证据，再一键生成法庭用的证据目录</span></div>
        <div class="panel-tools">
          <button class="link-btn" id="btnEvAll" type="button">全选</button>
          <button class="link-btn" id="btnEvNone" type="button">全不选</button>
          <button class="link-btn" id="btnEvCatalog" type="button">生成证据目录</button>
        </div>
      </div>
      <div style="padding:16px 20px">
        <div class="ev-list" id="evList">
          ${r.evidence.map((e, i) => `
            <label class="ev-row ${e.checked ? 'have' : ''}" data-idx="${i}">
              <input type="checkbox" class="ev-check" data-idx="${i}" ${e.checked ? 'checked' : ''}>
              <span class="ev-no">${i + 1}</span>
              <div class="ev-main">
                <div class="ev-name">${escapeHtml(e.name)}<span class="st ${e.checked ? 'ok' : 'warn'}">${e.checked ? '已收集' : '待收集'}</span></div>
                <div class="ev-purpose">${escapeHtml(e.purpose)}</div>
              </div>
            </label>`).join('')}
        </div>
        <div class="ev-counter" id="evCounter">已勾选 ${checkedCount} / ${r.evidence.length} 项 <span class="ev-counter-tip">（勾选后点右上角「生成证据目录」，可改页数/原件或复印件并导出 Word）</span></div>
        <p class="empty-tip" style="margin-top:8px">举证责任分配：主张法律关系成立/变更/消灭或权利受妨害的当事人，对该基本事实承担举证责任；主张对方违约的，就违约事实举证。</p>
      </div>
    </div>`;

  const strategyHtml = `
    <div class="panel">
      <div class="panel-head"><div class="panel-title"><h3>攻防要点与诉讼成本</h3></div></div>
      <div style="padding:16px 20px">
        ${r.strategies.map(s => `
          <div class="strategy-block">
            <h4>${escapeHtml(s.title)}</h4>
            <ul>${s.points.map(p => `<li>${escapeHtml(p)}</li>`).join('')}</ul>
          </div>`).join('')}
        <div class="strategy-block" style="background:var(--surface-2)">
          <h4>诉讼成本（估算）</h4>
          <p>${r.fee ? `按涉诉金额 ${r.amount.toLocaleString('zh-CN')} 元估算，一审案件受理费约 <b>${r.fee.toLocaleString('zh-CN')} 元</b>（简易程序、调解可减半，以法院实际核定为准）。` : '未识别到涉诉金额，无法估算受理费，可补充金额后重新分析。'} 另计：保全费、执行费、鉴定费、律师费；劳动仲裁阶段不按财产案件收取仲裁费。</p>
        </div>
      </div>
    </div>`;

  const relatedHtml = r.related.length ? `
    <div class="panel">
      <div class="panel-head"><div class="panel-title"><h3>延伸相关条文</h3><span class="hint">依据案情关键词在本地法条库中召回，点击查看原文</span></div></div>
      <div style="padding:14px 20px 18px">
        <div style="display:flex;flex-wrap:wrap;gap:6px">${r.related.map(x => lawChipHtml(x.law, x.no, `${lawShortName(x.law)} ${x.label}`)).join('')}</div>
      </div>
    </div>` : '';

  host.innerHTML = `
    <div class="verdict">
      <div class="verdict-score" style="width:190px">
        <div class="score-num" style="font-size:21px;white-space:nowrap">${escapeHtml(r.typeInfo.label)}</div>
        <div class="score-label">识别案由 · ${escapeHtml(r.typeInfo.group)}</div>
        <div class="score-level" style="background:${r.level === 'high' ? 'var(--high-bg)' : r.level === 'mid' ? 'var(--mid-bg)' : 'var(--pass-bg)'};color:${r.level === 'high' ? 'var(--high)' : r.level === 'mid' ? 'var(--mid)' : 'var(--pass)'}">${escapeHtml(lvText)}</div>
      </div>
      <div class="verdict-meta">
        <div>
          <div class="verdict-title">${escapeHtml(roleText)}：${r.focuses.length ? `已定位 ${r.focuses.length} 个争议焦点、${r.counts.elements} 项构成要件，${r.limit.state === 'bad' ? '但时效状态需重点核查' : '时效状态见下'}。` : '请补充违约原因、金额、期限等要素，以便更准确地定位焦点。'}</div>
          <div class="verdict-desc" style="margin-top:4px">字数 ${countChars(r.text).toLocaleString('zh-CN')} ｜ 证据完整度评分 ${r.score} / 100</div>
        </div>
        <div class="stat-row">
          <div class="stat s-pass"><b>${r.counts.focuses}</b>争议焦点</div>
          <div class="stat s-miss"><b>${r.missList.length}</b>待补强</div>
          <div class="stat s-low"><b>${r.related.length}</b>相关条文</div>
          <div class="stat ${lim[0] === 'ok' ? 's-pass' : lim[0] === 'bad' ? 's-high' : 's-mid'}"><b>${lim[1]}</b>时效</div>
          <button class="link-btn" id="btnExportCase" style="margin-left:4px">导出 Word 报告</button>
        </div>
      </div>
    </div>
    ${factsHtml}
    ${tlHtml}
    ${elementsHtml}
    ${focusHtml}
    ${evidenceHtml}
    ${strategyHtml}
    ${relatedHtml}
    <p class="first-tip">以上为规则层初筛，用于快速搭建分析框架；结论受限于文本信息，正式意见需执业律师结合证据、庭审与交易背景出具。法条原文取自全国人大「国家法律法规数据库」。</p>`;

  bindLawChips(host);
  bindEvidencePanel(r);
  const exportBtn = $('#btnExportCase');
  if (exportBtn) exportBtn.addEventListener('click', () => exportCaseReport(r));
  host.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

/* ───────── 举证清单交互 ───────── */

function bindEvidencePanel(r) {
  const list = $('#evList');
  if (!list) return;

  const syncRow = (cb) => {
    const row = cb.closest('.ev-row');
    if (!row) return;
    row.classList.toggle('have', cb.checked);
    const st = row.querySelector('.ev-name .st');
    if (st) {
      st.className = 'st ' + (cb.checked ? 'ok' : 'warn');
      st.textContent = cb.checked ? '已收集' : '待收集';
    }
  };
  const syncCounter = () => {
    const el = $('#evCounter');
    if (el) el.innerHTML = `已勾选 ${r.evidence.filter(e => e.checked).length} / ${r.evidence.length} 项 <span class="ev-counter-tip">（勾选后点右上角「生成证据目录」，可改页数/原件或复印件并导出 Word）</span>`;
  };

  list.addEventListener('change', (e) => {
    const cb = e.target.closest('.ev-check');
    if (!cb) return;
    const i = Number(cb.dataset.idx);
    if (!r.evidence[i]) return;
    r.evidence[i].checked = cb.checked;
    syncRow(cb);
    syncCounter();
  });

  const setAll = (v) => {
    r.evidence.forEach(e => { e.checked = v; });
    $$('#evList .ev-check').forEach(cb => { cb.checked = v; syncRow(cb); });
    syncCounter();
  };
  const allBtn = $('#btnEvAll');
  if (allBtn) allBtn.addEventListener('click', () => setAll(true));
  const noneBtn = $('#btnEvNone');
  if (noneBtn) noneBtn.addEventListener('click', () => setAll(false));

  const catBtn = $('#btnEvCatalog');
  if (catBtn) catBtn.addEventListener('click', () => openEvidenceCatalog(r));
}

/* ───────── 证据目录（可编辑 → 复制 / 打印 / 导出 Word） ───────── */

function openEvidenceCatalog(r) {
  const picked = [];
  r.evidence.forEach((e, i) => { if (e.checked) picked.push({ item: e, idx: i }); });
  if (!picked.length) { toast('还没有勾选证据，先勾选要提交的证据'); return; }

  const rows = picked.map((x, n) => ({
    idx: x.idx, no: n + 1, name: x.item.name, purpose: x.item.purpose,
    pages: 1, form: '复印件', note: '',
  }));

  showModal({
    title: '证据目录',
    body: `
      <p class="empty-tip" style="margin-bottom:10px">共 ${rows.length} 项已勾选。页数、形式（原件/复印件）、备注可直接修改，然后复制、打印或导出 Word。</p>
      <div class="ev-cat-wrap">
        <table class="ev-cat-table">
          <thead><tr><th style="width:44px">序号</th><th>证据名称</th><th>证明目的</th><th style="width:60px">页数</th><th style="width:88px">形式</th><th style="width:96px">备注</th></tr></thead>
          <tbody>
            ${rows.map((row, n) => `
              <tr>
                <td class="num">${row.no}</td>
                <td>${escapeHtml(row.name)}</td>
                <td class="purpose">${escapeHtml(row.purpose)}</td>
                <td><input type="number" min="1" class="ev-cat-pages" data-n="${n}" value="${row.pages}"></td>
                <td><select class="ev-cat-form" data-n="${n}"><option>复印件</option><option>原件</option></select></td>
                <td><input type="text" class="ev-cat-note" data-n="${n}" placeholder="可选"></td>
              </tr>`).join('')}
          </tbody>
        </table>
      </div>
      <p class="empty-tip" style="margin-top:10px">提示：证据目录各项应与实际提交的纸质材料顺序、页码一致；原件通常在庭审时出示核对。</p>`,
    footer: `
      <button class="link-btn" id="evCatCopy" type="button">复制目录</button>
      <button class="link-btn" id="evCatPrint" type="button">打印 / PDF</button>
      <button class="btn-primary" id="evCatWord" type="button" style="margin-left:auto">导出 Word</button>`,
  });

  const collect = () => rows.map((row, n) => {
    const pages = $('.ev-cat-pages[data-n="' + n + '"]');
    const form = $('.ev-cat-form[data-n="' + n + '"]');
    const note = $('.ev-cat-note[data-n="' + n + '"]');
    return Object.assign({}, row, {
      pages: pages && pages.value ? pages.value : '1',
      form: form ? form.value : row.form,
      note: note ? note.value.trim() : row.note,
    });
  });

  const copyBtn = $('#evCatCopy');
  if (copyBtn) copyBtn.addEventListener('click', () => {
    const data = collect();
    const text = ['证据目录', '', '序号\t证据名称\t证明目的\t页数\t形式\t备注']
      .concat(data.map(d => `${d.no}\t${d.name}\t${d.purpose}\t${d.pages}\t${d.form}\t${d.note || ''}`))
      .join('\n');
    copyText(text);
  });

  const printBtn = $('#evCatPrint');
  if (printBtn) printBtn.addEventListener('click', () => printEvidenceCatalog(r, collect()));

  const wordBtn = $('#evCatWord');
  if (wordBtn) wordBtn.addEventListener('click', () => exportEvidenceCatalogWord(r, collect()));
}

function evidenceCatalogHtml(r, data) {
  const roleText = r.role === 'plaintiff' ? '原告 / 申请人' : r.role === 'defendant' ? '被告 / 被申请人' : '中立';
  let html = `<h2 class="doc-h2">一、案件信息</h2>`;
  html += wordTable(['项目', '内容'], [
    ['案由', r.typeInfo.label],
    ['我方身份', roleText],
    ['提交日期', today()],
    ['证据件数', data.length + ' 件'],
  ], ['30%', '70%']);
  html += `<h2 class="doc-h2">二、证据目录</h2>`;
  html += wordTable(['序号', '证据名称', '证明目的', '页数', '形式', '备注'],
    data.map(d => [String(d.no), d.name, d.purpose, String(d.pages), d.form, d.note || '']),
    ['7%', '24%', '40%', '8%', '9%', '12%']);
  return html;
}

function exportEvidenceCatalogWord(r, data) {
  downloadWordReport(
    `证据目录_${dateStamp()}.doc`,
    evidenceCatalogHtml(r, data),
    `案由：${r.typeInfo.label} ｜ 共 ${data.length} 件 ｜ 生成于 ${today()}`,
    '证据目录'
  );
  toast('证据目录已导出为 Word');
}

function printEvidenceCatalog(r, data) {
  const win = window.open('', '_blank');
  if (!win) { toast('浏览器拦截了打印窗口，请允许弹窗后重试'); return; }
  const rows = data.map(d => `<tr><td>${escapeHtml(String(d.no))}</td><td>${escapeHtml(d.name)}</td><td>${escapeHtml(d.purpose)}</td><td>${escapeHtml(String(d.pages))}</td><td>${escapeHtml(d.form)}</td><td>${escapeHtml(d.note || '')}</td></tr>`).join('');
  win.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>证据目录</title>
<style>
  body { font-family: "宋体", SimSun, serif; font-size: 12pt; line-height: 1.9; padding: 24pt; }
  h1 { text-align: center; font-size: 20pt; letter-spacing: 6pt; margin: 0 0 18pt; }
  p.sub { text-align: center; font-size: 10pt; color: #555; margin: 0 0 16pt; }
  table { border-collapse: collapse; width: 100%; }
  th, td { border: 1px solid #666; padding: 5pt 6pt; font-size: 10.5pt; vertical-align: top; }
  th { background: #f2f2f2; }
  @media print { @page { size: A4; margin: 2cm; } }
</style></head><body>
<h1>证据目录</h1>
<p class="sub">案由：${escapeHtml(r.typeInfo.label)}　｜　共 ${data.length} 件　｜　${escapeHtml(today())}</p>
<table><thead><tr><th style="width:8%">序号</th><th style="width:24%">证据名称</th><th>证明目的</th><th style="width:8%">页数</th><th style="width:12%">形式</th><th style="width:14%">备注</th></tr></thead><tbody>${rows}</tbody></table>
</body></html>`);
  win.document.close();
  win.focus();
  setTimeout(() => { try { win.print(); } catch (e) { /* ignore */ } }, 300);
}

/* ───────── 导出 Word 报告 ───────── */

function exportCaseReport(r) {
  const lim = LIM_META[r.limit.state];
  const roleText = r.role === 'plaintiff' ? '原告 / 申请人' : r.role === 'defendant' ? '被告 / 被申请人' : '中立';

  let html = '';
  html += `<h2 class="doc-h2">一、案情概览</h2>`;
  html += wordTable(['项目', '内容'], [
    ['识别案由', r.typeInfo.label],
    ['我方视角', roleText],
    ['涉诉金额', r.amount ? `${r.amount.toLocaleString('zh-CN')} 元（原文：${r.amountRaw}）` : '未识别'],
    ['关键日期', r.dates.length ? r.dates.map(d => d.date).join('；') : '未识别'],
    ['时效状态', `${lim[1]} — ${r.limit.note}`],
  ], ['20%', '80%']);

  html += `<h2 class="doc-h2">二、请求权基础与构成要件</h2>`;
  html += `<p class="doc-p">${escapeHtml(r.definition)}</p>`;
  html += wordTable(['要件', '要件地位', '说明', '状态'],
    r.elements.map(e => [e.name, e.weight, e.desc, e.hit ? '有表述' : '未提及（待补强）']),
    ['22%', '10%', '52%', '16%']);

  html += `<h2 class="doc-h2">三、争议焦点</h2>`;
  if (r.focuses.length) {
    html += wordTable(['焦点', '分析', '依据'],
      r.focuses.map(f => [f.name, f.note, f.basis.map(x => `《${lawShortName(x.law)}》${artLabel(x.no)}`).join('、')]),
      ['20%', '60%', '20%']);
  } else {
    html += `<p class="doc-p">未命中常见焦点关键词。</p>`;
  }

  html += `<h2 class="doc-h2">四、证据清单</h2>`;
  html += wordTable(['序号', '证据', '证明目的', '状态'],
    r.evidence.map((e, i) => [String(i + 1), e.name, e.purpose, e.have ? '有线索' : '待收集']),
    ['8%', '26%', '54%', '12%']);

  html += `<h2 class="doc-h2">五、攻防要点与诉讼成本</h2>`;
  r.strategies.forEach(s => {
    html += `<h3 class="doc-h3">${escapeHtml(s.title)}</h3>`;
    html += `<p class="doc-p">${s.points.map((p, i) => `${i + 1}. ${escapeHtml(p)}`).join('</p><p class="doc-p">')}</p>`;
  });
  html += `<h3 class="doc-h3">诉讼成本（估算）</h3>`;
  html += `<p class="doc-p">${r.fee ? `按涉诉金额 ${r.amount.toLocaleString('zh-CN')} 元估算，一审案件受理费约 ${r.fee.toLocaleString('zh-CN')} 元（简易程序、调解可减半，以法院核定为准）。` : '未识别到涉诉金额，无法估算受理费。'} 另计保全费、执行费、鉴定费、律师费。</p>`;

  downloadWordReport(`案例分析报告_${dateStamp()}.doc`, html, `识别案由：${r.typeInfo.label} ｜ ${roleText} ｜ 生成于 ${today()}`, '案例分析报告');
  toast('案例分析报告已导出为 Word');
}

/* ───────── 初始化 ───────── */

/* ───────── 历史记录 ───────── */

function saveCaseHistory(r) {
  if (!window.HistoryStore || window.HISTORY_RESTORING) return;
  const title = (r.text.split('\n').find(line => line.trim()) || '未命名案情').trim().slice(0, 40);
  HistoryStore.add({
    module: 'case',
    title,
    summary: r.typeInfo.label + ' · 证据评分 ' + r.score + ' · 焦点 ' + r.counts.focuses +
      ' · 要件缺口 ' + r.missList.length,
    searchText: r.text.slice(0, 3000),
    engine: APP_VERSION,
    extra: {
      score: r.score, level: r.level, focuses: r.counts.focuses,
      elements: r.counts.elements, missing: r.missList.length,
      amount: r.amount || 0, chars: countChars(r.text),
    },
    input: { text: r.text, type: r.type, role: r.role },
  }).then(function () {
    if (window.HistoryUI) HistoryUI.refreshIfOpen();
  }).catch(function () { /* 历史库不可用时不影响分析 */ });
}

function initCase() {
  const ta = $('#caseText');
  const cnt = $('#caseCount');
  if (!ta) return;

  const refresh = () => { cnt.textContent = countChars(ta.value) ? `${countChars(ta.value)} 字` : '0 字'; };
  ta.addEventListener('input', refresh);

  const DRAFT_KEY = 'lvheng.case.text';
  try {
    const saved = sessionStorage.getItem(DRAFT_KEY);
    if (saved && !ta.value) { ta.value = saved; refresh(); }
  } catch (e) { /* 隐私模式忽略 */ }
  ta.addEventListener('input', debounce(() => {
    try { sessionStorage.setItem(DRAFT_KEY, ta.value); } catch (e) { /* ignore */ }
  }, 400));

  const doAnalyze = () => {
    const text = ta.value.trim();
    if (!text) { toast('请先粘贴案情描述'); ta.focus(); return; }
    if (countChars(text) < 20) { toast('案情过短，至少写清主体、事实与请求'); return; }
    if (countChars(text) > MAX_INPUT_CHARS) { toast(`文本过长（${countChars(text).toLocaleString('zh-CN')} 字），请精简后再分析`); return; }
    const result = analyzeCase(text, $('#caseType').value, $('#caseRole').value);
    renderCase(result);
    saveCaseHistory(result);
  };

  $('#btnCaseAnalyze').addEventListener('click', doAnalyze);
  ta.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { e.preventDefault(); doAnalyze(); }
  });

  $('#btnCaseSample').addEventListener('click', () => {
    ta.value = SAMPLE_CASE;
    refresh();
    toast('已载入示例案情，可点「开始分析」');
  });

  $('#btnCasePaste').addEventListener('click', async () => {
    try {
      const t = await navigator.clipboard.readText();
      if (!t.trim()) { toast('剪贴板是空的'); return; }
      ta.value = t;
      refresh();
      toast(`已粘贴 ${countChars(t)} 字`);
    } catch (e) { toast('浏览器未授权读取剪贴板，请手动 Ctrl+V'); }
  });

  $('#btnCaseClear').addEventListener('click', () => {
    ta.value = '';
    refresh();
    try { sessionStorage.removeItem(DRAFT_KEY); } catch (e) { /* ignore */ }
    caseResult().classList.add('hidden');
    caseResult().innerHTML = '';
    const tip = $('#caseTip');
    if (tip) tip.classList.remove('hidden');
  });

  refresh();
}
