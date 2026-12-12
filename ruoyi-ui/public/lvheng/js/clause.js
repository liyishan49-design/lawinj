/* ══════════════════════════════════════════════════════════
   clause.js — 合同条款批注 / 留痕对比
   在合同审查结果里追加一个「条款留痕」标签页：
   1. 按条款逐条列出，每条标注风险级别、问题与修改建议；
   2. 生成红字对比稿（原文 + 修订标记），可复制或导出 Word。
   依赖 review.js 的 splitClauses / runReview / LEVEL_META。
   ══════════════════════════════════════════════════════════ */

(function (global) {
  'use strict';

  const ClauseMark = {
    /** 把审查结果里分散的 findings 按条款归拢，得到「每条款 → 问题列表」 */
    groupByClause(result) {
      const groups = {};
      (result.clauses || []).forEach(c => { groups[c.index] = { clause: c, items: [] }; });
      (result.findings || []).forEach(f => {
        const g = groups[f.clauseIndex] || (groups[f.clauseIndex] = { clause: null, items: [] });
        g.items.push(f);
      });
      return groups;
    },

    /** 生成某一条款的「修订后文本」：把命中的 advice 拼进原文做对照。
        这里不是真的 diff，而是给出「原表述 → 建议表述」的对照块。 */
    buildClauseList(result) {
      const groups = this.groupByClause(result);
      const order = { high: 0, mid: 1, low: 2 };
      return Object.values(groups).map(g => {
        const c = g.clause;
        const items = (g.items || []).slice().sort((a, b) =>
          (order[a.level] - order[b.level]) || (a.name < b.name ? -1 : 1));
        const worst = items.length
          ? items.reduce((w, i) => (order[i.level] < order[w.level] ? i : w), items[0]).level
          : 'none';
        return {
          clause: c,
          label: c ? c.label : '（未定位条款）',
          title: c ? c.title : '（未定位条款）',
          body: c ? c.body : '',
          items,
          worst,
        };
      });
    },

    /** 红字对比稿：原文 + 行内批注（[原→改]） */
    buildRedline(result) {
      const list = this.buildClauseList(result);
      const lines = [];
      lines.push('合同审查·红字对比稿');
      lines.push('生成于 ' + today() + ' ｜ LawinJ');
      lines.push('');
      list.forEach(({ label, title, items, worst }) => {
        const lv = worst === 'high' ? '【高危】' : worst === 'mid' ? '【中危】' : worst === 'low' ? '【提示】' : '';
        lines.push((title ? title : label) + (lv ? '  ' + lv : ''));
        if (!items.length) {
          lines.push('  （本条未命中风险规则）');
        } else {
          items.forEach(it => {
            const why = (it.why || '').replace(/\s+/g, ' ').trim();
            const advice = (it.advice || '').replace(/\s+/g, ' ').trim();
            lines.push('  · ' + it.name + (why ? '：' + why : ''));
            if (advice) lines.push('    建议改为：' + advice);
          });
        }
        lines.push('');
      });
      lines.push('说明：以上为规则初筛结论，红字部分请结合交易背景人工复核后落笔。');
      return lines.join('\n');
    },

    /** 渲染标签页内容（注入到 reviewTabBody） */
    render(result) {
      const list = this.buildClauseList(result);
      const total = list.length;
      const withRisk = list.filter(x => x.items.length).length;
      const high = list.filter(x => x.worst === 'high').length;

      const cards = list.map((x) => {
        const lvBadge = x.worst === 'high'
          ? '<span class="rc-badge">高危</span>'
          : x.worst === 'mid' ? '<span class="rc-badge mid">中危</span>'
          : x.worst === 'low' ? '<span class="rc-badge low">提示</span>'
          : '<span class="rc-badge ok">正常</span>';

        const itemsHtml = x.items.length
          ? x.items.map(it => `
              <div class="cl-item ${it.level}">
                <div class="cl-item-name">${escapeHtml(it.name)}</div>
                ${it.why ? `<div class="cl-item-why">${escapeHtml(it.why)}</div>` : ''}
                ${it.advice ? `<div class="cl-item-advice"><span>改</span>${escapeHtml(it.advice)}
                  <button class="copy-mini" data-copy="${escapeHtml(it.advice)}">复制</button></div>` : ''}
              </div>`).join('')
          : '<div class="cl-none">本条未命中风险规则</div>';

        return `
          <div class="cl-card">
            <div class="cl-card-head">
              <div class="cl-card-label">${escapeHtml(x.label)}</div>
              ${lvBadge}
              ${x.items.length ? `<span class="cl-count">${x.items.length} 处</span>` : ''}
            </div>
            ${x.body ? `<div class="cl-card-body">${escapeHtml(x.body.trim())}</div>` : ''}
            <div class="cl-items">${itemsHtml}</div>
          </div>`;
      }).join('');

      const redline = this.buildRedline(result);

      return `
        <div class="cl-summary">
          <span>共 <b>${total}</b> 条</span>
          <span>有风险 <b>${withRisk}</b> 条</span>
          <span>高危 <b class="c-high">${high}</b> 条</span>
          <span class="cl-spacer"></span>
          <button class="btn-secondary" id="btnClauseCopyRedline">复制红字对比稿</button>
          <button class="btn-secondary" id="btnClauseDoc">导出 Word</button>
        </div>
        <div class="cl-list">${cards}</div>
        <div class="cl-redline-preview hidden" id="clRedlinePreview">
          <div class="cl-redline-head">红字对比稿预览</div>
          <pre>${escapeHtml(redline)}</pre>
        </div>`;
    },

    bind(result, root) {
      const redline = this.buildRedline(result);
      const copyBtn = root.querySelector('#btnClauseCopyRedline');
      const docBtn = root.querySelector('#btnClauseDoc');
      const preview = root.querySelector('#clRedlinePreview');
      if (copyBtn) copyBtn.addEventListener('click', () => copyText(redline));
      if (docBtn) docBtn.addEventListener('click', () => {
        downloadDoc('合同审查-红字对比稿_' + dateStamp() + '.doc', redline);
      });
    },
  };

  global.ClauseMark = ClauseMark;
})(window);
