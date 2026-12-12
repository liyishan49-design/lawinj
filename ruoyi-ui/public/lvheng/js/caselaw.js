/* ══════════════════════════════════════════════════════════
   caselaw.js — 类案检索（独立一级模块）

   定位：不抓取、不复制裁判文书，只做「检索前的三件事」——
   1. 把案情拆成可检索的要素（案由 / 争议焦点 / 关键事实词）；
   2. 按要素生成检索式，一键跳到官方库（中国裁判文书网、
      人民法院案例库）里检索，检索在官网完成；
   3. 同时给出本案由的裁判规则口径、相关法条与举证要点，
      用于判断「检索到的类案该往哪个方向比」。
   ══════════════════════════════════════════════════════════ */

(function (global) {
  'use strict';

  const WENSHU_HOME = 'https://wenshu.court.gov.cn/';
  const ALK_HOME = 'https://rmfyalk.court.gov.cn/';

  /* 各案由在官方库中的检索用词（比案由全称更容易命中文书） */
  const TYPE_QUERY = {
    sale: '买卖合同',
    service: '服务合同 承揽合同',
    loan: '民间借贷 借款合同',
    lease: '房屋租赁合同',
    construction: '建设工程施工合同',
    labor: '劳动争议',
    tort: '侵权责任 损害赔偿',
    guarantee: '保证合同',
    general: '合同纠纷',
  };

  const SAMPLE = [
    '2025 年 3 月，甲公司与乙公司签订《设备采购合同》，约定乙公司向甲公司供应生产线设备一套，',
    '总价 86 万元，2025 年 6 月 30 日前交付并完成安装调试，逾期交货按合同总价的 0.5%／日支付违约金。',
    '乙公司 2025 年 7 月 18 日才交付设备，安装调试后又出现质量问题、参数不达标，甲公司多次书面催告整改仍未解决，已付货款 60 万元。',
    '甲公司想起诉要求解除合同、返还货款并主张违约金；乙公司则主张违约金过高，设备问题是正常调试偏差。',
  ].join('');

  /** 裁判文书网全文检索链接（关键词走官网公开的 searchWord 参数） */
  function wenshuSearchUrl(q) {
    const kw = String(q || '').replace(/[《》〈〉\s]+/g, ' ').trim();
    return 'https://wenshu.court.gov.cn/website/wenshu/181217BMTKHNT2W0/index.html' +
      '?s8=02&sorttype=1&conditions=searchWord+QWJS+' + encodeURIComponent(kw);
  }

  /* ───────── 检索方案：把案情拆成要素 ───────── */

  /* 相关法条：该案由的请求权基础在前，本地库召回作补充；
     只保留民法典 / 劳动合同法 / 民诉法这几部真正会用到的法，
     否则「交付、质量」这种通用词会把慈善法、铁路法一并捞出来。 */
  const ARTICLE_LAWS = [
    '中华人民共和国民法典',
    '中华人民共和国劳动合同法',
    '中华人民共和国劳动争议调解仲裁法',
    '中华人民共和国民事诉讼法',
  ];

  function pickRelated(info, terms) {
    const out = [];
    const seen = new Set();
    const push = (law, no, label) => {
      if (!law || !no) return;
      const k = law + '|' + no;
      if (seen.has(k)) return;
      if (typeof getArticle === 'function' && !getArticle(law, no)) return;
      seen.add(k);
      out.push({ law, no, label: label || '' });
    };
    (info.basis || []).forEach(x => push(x.law, x.no));
    if (typeof relatedArticles === 'function') {
      for (const x of relatedArticles(terms, 40)) {
        if (out.length >= 10) break;
        if (ARTICLE_LAWS.indexOf(x.law) < 0) continue;
        push(x.law, x.no, x.label);
      }
    }
    return out.slice(0, 10);
  }

  function buildPlan(rawText, typeSel) {
    const text = String(rawText || '').trim();
    if (!text) return null;

    const detected = detectCaseType(text);
    const typeId = (typeSel && typeSel !== 'auto' && CASE_TYPES[typeSel])
      ? typeSel
      : (CASE_TYPES[detected.id] ? detected.id : 'general');
    const info = CASE_TYPES[typeId] || CASE_TYPES.general;

    const terms = (typeof matchedTerms === 'function') ? matchedTerms(text, typeId) : [];
    const focuses = (info.focuses || []).filter(f => f.re && f.re.test(text)).slice(0, 6);
    const related = pickRelated(info, terms);
    const amountObj = (typeof extractAmount === 'function') ? extractAmount(text) : null;
    const dates = (typeof extractDates === 'function') ? extractDates(text) : [];

    /* 要素：案由 → 争议焦点 → 关键事实词（后两类去重，焦点优先） */
    const facets = [];
    facets.push({
      key: 'type', kind: 'type', label: info.label,
      q: TYPE_QUERY[typeId] || '合同纠纷', note: '案由限定词，决定检索的裁判口径范围',
    });

    const focusWords = new Set();
    focuses.forEach((f, i) => {
      const q = (f.kw || '').trim();
      if (!q || focusWords.has(q)) return;
      focusWords.add(q);
      facets.push({ key: 'f' + i, kind: 'focus', label: f.name, q, note: f.note });
    });

    terms.slice(0, 8).forEach((t, i) => {
      if (focusWords.has(t.term)) return;
      focusWords.add(t.term);
      facets.push({ key: 't' + i, kind: 'term', label: t.term, q: t.term, note: '案情中出现的事实用词' });
    });

    const focusKeys = facets.filter(f => f.kind === 'focus').map(f => f.key);
    const termKeys = facets.filter(f => f.kind === 'term').map(f => f.key);

    /* 三套预设检索式：精确 / 宽松 / 跨案由争点 */
    const presets = [];
    if (focusKeys.length) {
      presets.push({
        key: 'strict', title: '精确式',
        note: '案由 + 前两个争议焦点，结果少但最贴近本案',
        parts: ['type', ...focusKeys.slice(0, 2)],
      });
    }
    presets.push({
      key: 'loose', title: '宽松式',
      note: '只限定案由，先看这类纠纷的主流裁判口径',
      parts: ['type'],
    });
    if (focusKeys.length >= 2) {
      presets.push({
        key: 'issue', title: '争点式',
        note: '不放案由、只放争点词，用于跨案由找同类争点',
        parts: focusKeys.slice(0, 3),
      });
    } else if (termKeys.length) {
      presets.push({
        key: 'issue', title: '事实式',
        note: '只放关键事实词，用于查找事实结构相似的案件',
        parts: termKeys.slice(0, 3),
      });
    }

    const plan = {
      text, typeId, info, detected, terms, focuses, related, amountObj, dates,
      facets, presets,
      selected: presets[0] ? presets[0].parts.slice() : ['type'],
    };
    plan.queries = presets.map(p => ({ ...p, q: queryOf(plan, p.parts) }));
    return plan;
  }

  function queryOf(plan, keys) {
    const byKey = new Map(plan.facets.map(f => [f.key, f]));
    const words = [];
    keys.forEach(k => {
      const f = byKey.get(k);
      if (f && f.q && words.indexOf(f.q) < 0) words.push(f.q);
    });
    return words.join(' ');
  }

  function currentQuery(plan) {
    return queryOf(plan, plan.selected);
  }

  /* ───────── 渲染 ───────── */

  function heroHtml(plan) {
    const amount = plan.amountObj && plan.amountObj.amt
      ? plan.amountObj.amt.toLocaleString('zh-CN') + ' 元'
      : '未识别';
    const stat = (label, value) => `<span class="cls-stat"><b>${escapeHtml(String(value))}</b>${escapeHtml(label)}</span>`;
    return `
      <div class="cls-hero">
        <div class="cls-hero-main">
          <div class="cls-hero-kicker">识别案由</div>
          <div class="cls-hero-title">${escapeHtml(plan.info.label)}</div>
          <div class="cls-hero-stats">
            ${stat(' 项要素', plan.facets.length)}
            ${stat(' 处争议焦点', plan.focuses.length)}
            ${stat(' 条相关法条', plan.related.length)}
            <span class="cls-stat"><b>${escapeHtml(amount)}</b>涉诉金额</span>
          </div>
        </div>
        <div class="cls-hero-actions">
          <button class="cls-btn" type="button" id="btnClsExport">导出检索报告</button>
        </div>
      </div>`;
  }

  function facetsHtml(plan) {
    const chips = plan.facets.map(f => `
      <button class="cls-facet${plan.selected.indexOf(f.key) >= 0 ? ' is-on' : ''}"
              type="button" data-facet="${f.key}" title="${escapeHtml(f.note || '')}">
        <i>${f.kind === 'type' ? '案由' : f.kind === 'focus' ? '焦点' : '事实'}</i>${escapeHtml(f.label)}
      </button>`).join('');
    return `
      <section class="panel cls-panel">
        <div class="panel-head">
          <div class="panel-title">
            <h3>一、检索要素</h3>
            <span class="hint">点选要素即可改写检索式；不知道该选什么，直接用下面的预设</span>
          </div>
        </div>
        <div class="cls-facets">${chips}</div>
      </section>`;
  }

  function queryHtml(plan) {
    const presets = plan.queries.map(p => `
      <div class="cls-preset">
        <div class="cls-preset-main">
          <div class="cls-preset-head"><b>${escapeHtml(p.title)}</b><span>${escapeHtml(p.note)}</span></div>
          <code class="cls-preset-q">${escapeHtml(p.q || '（无可用关键词）')}</code>
        </div>
        <button class="link-btn" type="button" data-preset="${p.key}">采用</button>
      </div>`).join('');
    return `
      <section class="panel cls-panel">
        <div class="panel-head">
          <div class="panel-title">
            <h3>二、检索式</h3>
            <span class="hint">检索在官方库完成；本工具只生成检索式，不代抓数据</span>
          </div>
        </div>
        <textarea id="clsQuery" class="cls-query" spellcheck="false" rows="3">${escapeHtml(currentQuery(plan))}</textarea>
        <div class="cls-actions">
          <button class="btn-primary" type="button" id="btnClsOpenWenshu">在裁判文书网检索</button>
          <button class="cls-btn" type="button" id="btnClsCopy">复制检索式</button>
          <button class="cls-btn" type="button" id="btnClsAlk">人民法院案例库</button>
        </div>
        <div class="cls-presets">${presets}</div>
        <p class="cls-note-tip">裁判文书网与人民法院案例库均需注册登录后检索，结果以官网为准。遇到检索结果为 0，多半是关键词太细，改用「宽松式」再试。</p>
      </section>`;
  }

  function rulesHtml(plan) {
    if (!plan.focuses.length) {
      return `
        <section class="panel cls-panel">
          <div class="panel-head"><div class="panel-title"><h3>三、裁判规则</h3></div></div>
          <p class="cls-empty">案情里没有命中该案由的常见争点词。可以补一句「争议是什么」，例如“对方主张违约金过高”“对方说质量不合格”，这里会给出对应口径。</p>
        </section>`;
    }
    const items = plan.focuses.map(f => `
      <div class="cls-rule">
        <div class="cls-rule-name">${escapeHtml(f.name)}</div>
        <div class="cls-rule-note">${escapeHtml(f.note)}</div>
        ${f.basis && f.basis.length ? `<div class="rc-basis"><span class="basis-label">依据</span>${f.basis.map(x => lawChipHtml(x.law, x.no)).join('')}</div>` : ''}
      </div>`).join('');
    return `
      <section class="panel cls-panel">
        <div class="panel-head">
          <div class="panel-title">
            <h3>三、裁判规则</h3>
            <span class="hint">这类争点在实务中的通常口径，用来判断检索到的类案该往哪比</span>
          </div>
        </div>
        <div class="cls-rules">${items}</div>
      </section>`;
  }

  function artsHtml(plan) {
    if (!plan.related.length) {
      return `
        <section class="panel cls-panel">
          <div class="panel-head"><div class="panel-title"><h3>四、相关法条</h3></div></div>
          <p class="cls-empty">没有从本地法条库召回到条文。可以在案情里补上具体的权利主张或抗辩理由再试。</p>
        </section>`;
    }
    const chips = plan.related.map(x =>
      lawChipHtml(x.law, x.no, `${lawShortName(x.law)} ${x.label || artLabel(x.no)}`)).join('');
    return `
      <section class="panel cls-panel">
        <div class="panel-head">
          <div class="panel-title">
            <h3>四、相关法条</h3>
            <span class="hint">本地库召回，点开可看条文原文；可作为裁判文书网「法条检索」的入口</span>
          </div>
        </div>
        <div class="cls-arts">${chips}</div>
      </section>`;
  }

  function evidenceHtml(plan) {
    const list = (plan.info.evidences || []);
    if (!list.length) return '';
    const rows = list.map((e, i) => `
      <div class="cls-evi">
        <span class="cls-evi-no">${i + 1}</span>
        <div>
          <div class="cls-evi-name">${escapeHtml(e.name)}</div>
          <div class="cls-evi-purpose">${escapeHtml(e.purpose)}</div>
        </div>
      </div>`).join('');
    return `
      <section class="panel cls-panel">
        <div class="panel-head">
          <div class="panel-title">
            <h3>五、比对要点</h3>
            <span class="hint">找到类案后，按这几项逐条比对事实结构是否真的相似</span>
          </div>
        </div>
        <div class="cls-evis">${rows}</div>
      </section>`;
  }

  function renderResult(plan) {
    const host = $('#clsResult');
    if (!host) return;
    host.classList.remove('hidden');
    host.innerHTML = heroHtml(plan) + facetsHtml(plan) + queryHtml(plan) +
      rulesHtml(plan) + artsHtml(plan) + evidenceHtml(plan);
    bindLawChips(host);
    bindResultEvents(plan);
  }

  function refreshFacets(plan) {
    $$('#clsResult .cls-facet').forEach(btn => {
      const on = plan.selected.indexOf(btn.dataset.facet) >= 0;
      btn.classList.toggle('is-on', on);
    });
    const ta = $('#clsQuery');
    if (ta) ta.value = currentQuery(plan);
  }

  function bindResultEvents(plan) {
    const host = $('#clsResult');
    if (!host) return;

    $$('.cls-facet', host).forEach(btn => {
      btn.addEventListener('click', () => {
        const key = btn.dataset.facet;
        const i = plan.selected.indexOf(key);
        if (i >= 0) plan.selected.splice(i, 1); else plan.selected.push(key);
        if (!plan.selected.length) plan.selected.push('type');
        refreshFacets(plan);
      });
    });

    $$('[data-preset]', host).forEach(btn => {
      btn.addEventListener('click', () => {
        const p = plan.queries.find(x => x.key === btn.dataset.preset);
        if (!p) return;
        plan.selected = p.parts.slice();
        refreshFacets(plan);
        toast('已采用「' + p.title + '」');
      });
    });

    const btnWenshu = $('#btnClsOpenWenshu');
    if (btnWenshu) btnWenshu.addEventListener('click', () => openWenshu(plan));
    const btnCopy = $('#btnClsCopy');
    if (btnCopy) btnCopy.addEventListener('click', () => copyQuery(plan));
    const btnAlk = $('#btnClsAlk');
    if (btnAlk) btnAlk.addEventListener('click', () => {
      window.open(ALK_HOME, '_blank', 'noopener');
      toast('已打开人民法院案例库，把检索式粘贴到搜索框即可');
    });
    const btnExport = $('#btnClsExport');
    if (btnExport) btnExport.addEventListener('click', () => exportReport(plan));
    const ta = $('#clsQuery');
    if (ta) ta.addEventListener('input', () => { /* 以输入框内容为准，不改动要素勾选 */ });
  }

  function queryText(plan) {
    const ta = $('#clsQuery');
    const v = ta ? String(ta.value || '').trim() : '';
    return v || currentQuery(plan);
  }

  function openWenshu(plan) {
    const q = queryText(plan);
    if (!q) { toast('检索式为空'); return; }
    window.open(wenshuSearchUrl(q), '_blank', 'noopener');
    toast('已打开裁判文书网检索（需登录后查看结果）');
  }

  function copyQuery(plan) {
    const q = queryText(plan);
    if (!q) { toast('检索式为空'); return; }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(q).then(() => toast('检索式已复制'), () => toast('复制失败，请手动选择'));
    } else {
      toast('当前浏览器不支持自动复制，请手动选择检索式');
    }
  }

  /* ───────── Word 报告 ───────── */

  function exportReport(plan) {
    let html = '';
    html += `<h2 class="doc-h2">一、检索要素</h2>`;
    html += wordTable(['项目', '内容'], [
      ['识别案由', plan.info.label],
      ['涉诉金额', plan.amountObj && plan.amountObj.amt
        ? plan.amountObj.amt.toLocaleString('zh-CN') + ' 元（原文：' + plan.amountObj.raw + '）'
        : '未识别'],
      ['命中的争议焦点', plan.focuses.length ? plan.focuses.map(f => f.name).join('；') : '未命中'],
      ['关键事实用词', plan.terms.length ? plan.terms.slice(0, 10).map(t => t.term).join('、') : '未命中'],
    ], ['22%', '78%']);

    html += `<h2 class="doc-h2">二、检索式（在官方库中检索）</h2>`;
    html += wordTable(['类型', '说明', '检索式'],
      plan.queries.map(p => [p.title, p.note, p.q || '—']),
      ['14%', '36%', '50%']);
    html += `<p class="doc-p">检索渠道：中国裁判文书网（${WENSHU_HOME}）、人民法院案例库（${ALK_HOME}）。两处均需注册登录后检索，本工具不代抓数据，结果以官网为准。</p>`;

    html += `<h2 class="doc-h2">三、该案由的裁判规则口径</h2>`;
    if (plan.focuses.length) {
      html += wordTable(['争点', '实务口径', '依据'],
        plan.focuses.map(f => [
          f.name, f.note,
          f.basis && f.basis.length ? f.basis.map(x => `《${lawShortName(x.law)}》${artLabel(x.no)}`).join('、') : '—',
        ]), ['18%', '62%', '20%']);
    } else {
      html += `<p class="doc-p">本案情未命中该案由的常见争点词。</p>`;
    }

    html += `<h2 class="doc-h2">四、相关法条</h2>`;
    if (plan.related.length) {
      html += wordTable(['法条', '原文'],
        plan.related.map(x => {
          const art = (typeof getArticle === 'function') ? getArticle(x.law, x.no) : null;
          return [`《${lawShortName(x.law)}》${artLabel(x.no)}`, (x.text || (art && art.text) || '')];
        }),
        ['20%', '80%']);
    } else {
      html += `<p class="doc-p">未从本地法条库召回到条文。</p>`;
    }

    const evis = plan.info.evidences || [];
    if (evis.length) {
      html += `<h2 class="doc-h2">五、类案比对要点</h2>`;
      html += wordTable(['序号', '比对项', '为什么重要'],
        evis.map((e, i) => [String(i + 1), e.name, e.purpose]),
        ['8%', '32%', '60%']);
    }

    downloadWordReport(`类案检索报告_${dateStamp()}.doc`, html,
      `识别案由：${plan.info.label} ｜ 生成于 ${today()}`, '类案检索报告');
    toast('类案检索报告已导出为 Word');
  }

  /* ───────── 历史记录 ───────── */

  function saveHistory(plan) {
    if (!window.HistoryStore || window.HISTORY_RESTORING) return;
    const firstLine = plan.text.split('\n').find(x => x.trim()) || '未命名检索';
    HistoryStore.add({
      module: 'caselaw',
      title: firstLine.trim().slice(0, 40),
      summary: plan.info.label + ' · 焦点 ' + plan.focuses.length +
        ' · 法条 ' + plan.related.length + ' · 检索式 ' + plan.queries.length,
      searchText: plan.text.slice(0, 3000),
      engine: APP_VERSION,
      extra: {
        type: plan.typeId,
        focuses: plan.focuses.length,
        related: plan.related.length,
        chars: countChars(plan.text),
        amount: plan.amountObj && plan.amountObj.amt ? plan.amountObj.amt : 0,
      },
      input: { text: plan.text, type: plan.typeId },
    }).then(function () {
      if (window.HistoryUI) HistoryUI.refreshIfOpen();
    }).catch(function () { /* 历史库不可用时不影响检索 */ });
  }

  /* ───────── 主流程 ───────── */

  let LAST_PLAN = null;

  function runSearch() {
    const ta = $('#clsText');
    const text = ta ? String(ta.value || '').trim() : '';
    if (!text) { toast('请先粘贴案情或输入关键词'); return; }
    const typeSel = $('#clsType') ? $('#clsType').value : 'auto';
    const plan = buildPlan(text, typeSel);
    if (!plan) { toast('案情太短，无法拆解要素'); return; }
    LAST_PLAN = plan;
    renderResult(plan);
    saveHistory(plan);
    const host = $('#clsResult');
    if (host && host.scrollIntoView) host.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  function initCaseLaw() {
    const ta = $('#clsText');
    if (!ta) return;

    const counter = $('#clsCount');
    const updateCount = () => { if (counter) counter.textContent = countChars(ta.value) + ' 字'; };
    ta.addEventListener('input', updateCount);
    updateCount();
    ta.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { e.preventDefault(); runSearch(); }
    });

    const btnRun = $('#btnClsRun');
    if (btnRun) btnRun.addEventListener('click', runSearch);

    const btnSample = $('#btnClsSample');
    if (btnSample) btnSample.addEventListener('click', () => {
      ta.value = SAMPLE;
      updateCount();
      if ($('#clsType')) $('#clsType').value = 'auto';
      runSearch();
    });

    /* 案例分析模块里的「带入类案检索」：切过来并直接出方案 */
    const btnCaseToCls = $('#btnCaseToCls');
    if (btnCaseToCls) btnCaseToCls.addEventListener('click', () => {
      const caseTa = $('#caseText');
      const v = caseTa ? String(caseTa.value || '').trim() : '';
      if (!v) { toast('案例分析里还没有案情，先在那里粘贴或载入示例'); return; }
      if (typeof switchModule === 'function') switchModule('caselaw');
      ta.value = v;
      updateCount();
      if ($('#clsType')) $('#clsType').value = 'auto';
      runSearch();
    });

    const btnFromCase = $('#btnClsFromCase');
    if (btnFromCase) btnFromCase.addEventListener('click', () => {
      const caseTa = $('#caseText');
      const v = caseTa ? String(caseTa.value || '').trim() : '';
      if (!v) { toast('案例分析里还没有案情，先在那里粘贴或载入示例'); return; }
      ta.value = v;
      updateCount();
      if ($('#clsType')) $('#clsType').value = 'auto';
      toast('已带入案例分析中的案情');
      runSearch();
    });

    const btnClear = $('#btnClsClear');
    if (btnClear) btnClear.addEventListener('click', () => {
      ta.value = '';
      updateCount();
      LAST_PLAN = null;
      const host = $('#clsResult');
      if (host) { host.classList.add('hidden'); host.innerHTML = ''; }
      ta.focus();
    });
  }

  global.initCaseLaw = initCaseLaw;
})(window);
