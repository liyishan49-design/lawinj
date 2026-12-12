/* ══════════════════════════════════════════════════════════
   review_plus.js — 「合同」分组下的七个二级工具
   · 谈判清单：把命中项分成「必须改 / 争取改 / 可接受」，附让步策略
   · 数字校验：金额大小写、单价×数量、比例合计、日期顺序等一致性核对
   · 模板比对：拿该类型标准骨架逐条对照，找出缺失与被改写的条款
   · 条款库：九类常见条款的备选表述，一键复制或追加到合同末尾
   · 版本对比：原稿 vs 对方回稿，逐条比出改了什么、风险升了还是降了
   · 批量审查：一次拖多份，出一张风险汇总表
   · 写入台账：把交付、验收、付款等节点连日期写进案件台账
   另外给「合同审查」的两个标签页挂增强按钮（缺失条款补写、修订对照稿）

   依赖：core.js（$ $$ escapeHtml showModal toast copyText wordTable downloadWordReport）、
        review.js（splitClauses runReview renderReview bindCopyButtons bindLawChips）、
        importdoc.js（readDocumentFile bindDropImport）、
        contractplus.js（auditNumbers triageOf CLAUSE_* scaffoldFor extractMilestones）、
        diff.js（diffClauses）、casebook.js（Casebook.add）
   ══════════════════════════════════════════════════════════ */

(function () {
  'use strict';

  const h = (s) => escapeHtml(String(s == null ? '' : s));

  const TYPE_LABELS = {
    general: '通用合同', sale: '买卖 / 采购', lease: '租赁',
    service: '服务 / 承揽', labor: '劳动 / 劳务', loan: '借款',
  };
  const STANCE_LABELS = { neutral: '中立审查', partyA: '站在甲方', partyB: '站在乙方' };

  /* 合同正文、类型、立场在「合同审查」与各二级工具之间共用一个状态，
     这样粘贴一次就能在几个工具之间来回切，不用重复输入。 */
  const STORE = { text: '', type: 'sale', stance: 'neutral' };
  const DRAFT_KEY = 'lvheng.review.text';
  const TEXT_SELECTORS = ['#contractText', '#triageText', '#numbersText', '#templateText', '#milestonesText'];

  const MODULE_KEYS = ['triage', 'numbers', 'template', 'clauses', 'compare', 'batch', 'milestones'];

  /* ───────── 共享输入区 ───────── */

  function typeOptions() {
    return Object.keys(TYPE_LABELS)
      .map((k) => `<option value="${k}"${k === STORE.type ? ' selected' : ''}>${TYPE_LABELS[k]}</option>`)
      .join('');
  }

  function stanceOptions() {
    return Object.keys(STANCE_LABELS)
      .map((k) => `<option value="${k}"${k === STORE.stance ? ' selected' : ''}>${STANCE_LABELS[k]}</option>`)
      .join('');
  }

  function countLabel(text) {
    const n = countChars(text);
    return n ? `${n} 字` : '0 字';
  }

  const persistDraft = debounce(() => {
    try { sessionStorage.setItem(DRAFT_KEY, STORE.text); } catch (e) { /* 隐私模式忽略 */ }
  }, 400);

  function syncTextareas(except) {
    TEXT_SELECTORS.forEach((sel) => {
      const el = $(sel);
      if (!el || el === except) return;
      if (el.value !== STORE.text) el.value = STORE.text;
    });
    updateCounts();
  }

  function updateCounts() {
    $$('[data-cd-count]').forEach((el) => {
      const ta = $(el.dataset.cdCount);
      el.textContent = countLabel(ta ? ta.value : STORE.text);
    });
    // 「合同审查」的字数条是 review.js 自己维护的，程序写入时补一下
    const main = $('#contractCount');
    if (main) main.textContent = countLabel(STORE.text);
  }

  function syncTypeStance() {
    $$('select[data-cd="type"]').forEach((el) => { if (el.value !== STORE.type) el.value = STORE.type; });
    $$('select[data-cd="stance"]').forEach((el) => { if (el.value !== STORE.stance) el.value = STORE.stance; });
  }

  function inputCard(key, opts) {
    opts = opts || {};
    const taId = `${key}Text`;
    return `
      <div class="panel cd-input">
        <div class="panel-head">
          <div class="panel-title">
            <h3>${h(opts.title || '合同原文')}</h3>
            <span class="char-count" data-cd-count="#${taId}">0 字</span>
          </div>
          <div class="panel-tools">
            <label class="field-inline"><span>类型</span>
              <select data-cd="type">${typeOptions()}</select></label>
            <label class="field-inline"><span>立场</span>
              <select data-cd="stance">${stanceOptions()}</select></label>
            <button class="link-btn" data-a="collapse">收起原文</button>
          </div>
        </div>
        <textarea id="${taId}" class="doc-input" spellcheck="false"
          placeholder="${h(opts.placeholder || '在此粘贴合同全文，或点「导入文档」上传 .docx / .txt（也可以把文件直接拖进这个框）。')}"></textarea>
        <div class="panel-foot">
          <div class="foot-left">
            <button class="link-btn" data-a="import">导入文档</button>
            <button class="link-btn" data-a="sample">载入示例合同</button>
            <button class="link-btn" data-a="paste">读取剪贴板</button>
            <button class="link-btn" data-a="clear">清空</button>
          </div>
          <button class="btn-primary" data-a="run">${h(opts.runLabel || '开始分析')}</button>
        </div>
      </div>
      <input type="file" id="${key}File" class="hidden"
             accept=".docx,.doc,.rtf,.pdf,.txt,.md,.markdown,.htm,.html">`;
  }

  function loadSample() {
    STORE.text = SAMPLE_CONTRACT;
    syncTextareas();
    persistDraft();
  }

  function clearContract() {
    STORE.text = '';
    syncTextareas();
    persistDraft();
    $$('[id^="cdOut-"]').forEach((el) => {
      el.classList.add('hidden');
      el.innerHTML = '';
    });
  }

  function requireText() {
    const t = (STORE.text || '').trim();
    if (!t) { toast('请先粘贴合同全文'); return false; }
    if (countChars(t) < 60) { toast('文本过短，至少需要一段完整条款'); return false; }
    if (countChars(t) > MAX_INPUT_CHARS) {
      toast(`文本 ${countChars(t).toLocaleString('en-US')} 字，超过单次上限 ${MAX_INPUT_CHARS.toLocaleString('en-US')} 字，请分段处理`);
      return false;
    }
    return true;
  }

  function bindInputCard(host, key, opts) {
    const ta = $(`#${key}Text`);
    if (!ta) return;

    ta.addEventListener('input', () => {
      STORE.text = ta.value;
      syncTextareas(ta);
      persistDraft();
    });
    if (typeof bindDropImport === 'function') bindDropImport(ta, 'review');

    host.querySelectorAll('select[data-cd="type"]').forEach((s) => {
      s.addEventListener('change', () => { STORE.type = s.value; syncTypeStance(); });
    });
    host.querySelectorAll('select[data-cd="stance"]').forEach((s) => {
      s.addEventListener('change', () => { STORE.stance = s.value; syncTypeStance(); });
    });

    const run = () => runPrimary(key);
    host.querySelector('[data-a="run"]').addEventListener('click', run);
    ta.addEventListener('keydown', (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { e.preventDefault(); run(); }
    });

    host.querySelector('[data-a="sample"]').addEventListener('click', () => {
      loadSample();
      toast('已载入示例合同，可直接' + (opts && opts.runLabel ? opts.runLabel : '分析'));
    });

    host.querySelector('[data-a="clear"]').addEventListener('click', () => {
      clearContract();
      const out = outOf(key);
      if (out) { out.classList.add('hidden'); out.innerHTML = ''; }
      toast('已清空合同正文');
    });

    host.querySelector('[data-a="collapse"]').addEventListener('click', (e) => {
      const hidden = ta.classList.toggle('hidden');
      e.currentTarget.textContent = hidden ? '展开原文' : '收起原文';
    });

    host.querySelector('[data-a="paste"]').addEventListener('click', async () => {
      try {
        const t = await navigator.clipboard.readText();
        if (!t.trim()) { toast('剪贴板是空的'); return; }
        STORE.text = t;
        syncTextareas();
        persistDraft();
        toast(`已粘贴 ${countChars(t)} 字`);
      } catch (err) {
        toast('浏览器未授权读取剪贴板，请手动 Ctrl+V');
      }
    });

    const fileInput = $(`#${key}File`);
    host.querySelector('[data-a="import"]').addEventListener('click', () => {
      if (fileInput) fileInput.click();
    });
    if (fileInput) {
      fileInput.addEventListener('change', async () => {
        const f = fileInput.files && fileInput.files[0];
        fileInput.value = '';
        if (!f) return;
        try {
          const r = await readDocumentFile(f);
          STORE.text = r.text || '';
          syncTextareas();
          persistDraft();
          toast(`已导入 ${r.name}：${r.chars.toLocaleString('en-US')} 字${r.clauses ? ` · ${r.clauses} 个条款` : ''}`, 3000);
        } catch (err) {
          toast((err && err.message) || '解析失败', 3600);
        }
      });
    }
  }

  function outOf(key) { return $(`#cdOut-${key}`); }

  function showOut(key, html) {
    const out = outOf(key);
    if (!out) return null;
    out.innerHTML = html;
    out.classList.remove('hidden');
    bindLawChips(out);
    bindCopyButtons(out);
    return out;
  }

  /* ───────── 结果页顶部的一行小结 ───────── */

  function summaryHtml(r, label) {
    const c = r.counts || {};
    const levelText = r.level === 'high' ? '高风险' : r.level === 'mid' ? '中风险' : '风险较低';
    return `
      <div class="cd-sum">
        <div class="cd-sum-score">
          <b>${r.score}</b><small>/100</small><i>${levelText}</i>
        </div>
        <div class="cd-sum-body">
          <div class="cd-sum-title">${h(label)} · 共 ${r.clauses.length} 个条款，命中 ${r.findings.length} 处</div>
          <div class="cd-sum-stats">
            <span class="s-high">高危 ${c.high || 0}</span>
            <span class="s-mid">中危 ${c.mid || 0}</span>
            <span class="s-low">提示 ${c.low || 0}</span>
            <span class="s-miss">缺失 ${c.missing || 0}</span>
            <span class="cd-sum-meta">${h(TYPE_LABELS[r.type] || '通用合同')} · ${h(STANCE_LABELS[r.stance] || '中立审查')}</span>
          </div>
        </div>
        <button class="link-btn" data-a="full">看完整审查报告</button>
      </div>`;
  }

  function bindSummary(out, r) {
    const btn = out.querySelector('[data-a="full"]');
    if (!btn) return;
    btn.addEventListener('click', () => {
      switchModule('review');
      if (typeof renderReview === 'function') renderReview(r);
    });
  }

  function padPanel(inner) {
    return `<div class="panel cd-panel"><div class="cd-pad">${inner}</div></div>`;
  }

  /* ══════════ 一、谈判清单 ══════════ */

  const BUCKET_ORDER = ['must', 'nego', 'accept'];

  function triageTab(r) {
    const groups = { must: [], nego: [], accept: [] };
    (r.findings || []).forEach((f) => {
      const b = f.bucket || (typeof triageOf === 'function' ? triageOf(f).bucket : 'nego');
      (groups[b] || groups.nego).push(f);
    });

    const meta = (b) => (typeof BUCKET_META !== 'undefined' && BUCKET_META[b]) || { text: b, hint: '' };

    const chips = `
      <div class="cp-filter" id="cpTriageFilter">
        <button class="cp-chip-btn is-on" data-bucket="all">全部 <b>${r.findings.length}</b></button>
        ${BUCKET_ORDER.map((b) => `<button class="cp-chip-btn" data-bucket="${b}">${h(meta(b).text)} <b>${groups[b].length}</b></button>`).join('')}
      </div>`;

    const secs = BUCKET_ORDER.map((b) => {
      const items = groups[b];
      const body = items.length
        ? items.map((f) => {
          const nego = f.nego || (typeof triageOf === 'function' ? triageOf(f).nego : '');
          return `
            <div class="cp-tri" data-bucket="${b}">
              <div class="cp-tri-head">
                <span class="lv ${f.level}">${f.level === 'high' ? '高危' : f.level === 'mid' ? '中危' : '提示'}</span>
                <b>${h(f.name)}</b>
                <span class="cp-tri-where">${h(f.clauseLabel || '')}</span>
              </div>
              ${f.excerpt ? `<div class="cp-tri-ex">${h(f.excerpt)}</div>` : ''}
              ${nego ? `<div class="cp-tri-nego"><i>让步策略</i>${h(nego)}</div>` : ''}
              ${f.advice ? `<div class="cp-tri-adv">${h(f.advice)}</div>` : ''}
            </div>`;
        }).join('')
        : `<p class="empty-tip">这一类没有命中项。</p>`;
      return `
        <section class="cp-sec" data-bucket="${b}">
          <div class="cp-sec-head"><span class="cp-dot ${b}"></span><b>${h(meta(b).text)}</b>
            <span class="cp-sec-hint">${h(meta(b).hint || '')}</span><em>${items.length}</em></div>
          ${body}
        </section>`;
    }).join('');

    const intro = `<p class="empty-tip" style="margin-bottom:12px">分档只回答一件事：<b>哪一条不改会出事，哪一条可以用来交换</b>。具体让步幅度仍要结合客户的商业目标判断。</p>`;
    return intro + chips + secs;
  }

  function bindTriage(root) {
    const bar = root.querySelector('#cpTriageFilter');
    if (!bar) return;
    bar.addEventListener('click', (e) => {
      const btn = e.target.closest('.cp-chip-btn');
      if (!btn) return;
      const bucket = btn.dataset.bucket;
      bar.querySelectorAll('.cp-chip-btn').forEach((b) => b.classList.toggle('is-on', b === btn));
      root.querySelectorAll('.cp-sec, .cp-tri').forEach((el) => {
        el.classList.toggle('hidden', bucket !== 'all' && el.dataset.bucket !== bucket);
      });
    });
  }

  /* ══════════ 二、数字与日期校验 ══════════ */

  function crossCheck(r) {
    if (!r.__cross) {
      r.__cross = typeof auditNumbers === 'function' ? (auditNumbers(r.text) || []) : [];
    }
    return r.__cross;
  }

  function numbersTab(r) {
    if (typeof auditNumbers !== 'function') {
      return `<p class="empty-tip">数字校验模块未加载，请确认 assets/js/contractplus.js 已引入。</p>`;
    }
    const items = crossCheck(r);
    if (!items.length) {
      return `<p class="empty-tip">金额、比例、日期没有发现明显的前后矛盾。仍建议人工核对付款节点与验收节点是否对得上。</p>`;
    }
    const rows = items.map((it) => `
      <div class="cp-num">
        <div class="cp-num-head"><span class="lv ${it.level || 'mid'}">${it.level === 'high' ? '高危' : it.level === 'low' ? '提示' : '中危'}</span>
          <b>${h(it.name)}</b></div>
        ${it.excerpt ? `<div class="cp-num-ex">${h(it.excerpt)}</div>` : ''}
        <div class="cp-num-why">${h(it.why)}</div>
        ${it.advice ? `<div class="cp-num-adv"><i>怎么改</i>${h(it.advice)}</div>` : ''}
      </div>`).join('');
    return `<p class="empty-tip" style="margin-bottom:12px">共 ${items.length} 处数字或日期问题。这类错误一旦写进合同，解释成本远高于改一次。</p>${rows}`;
  }

  /* ══════════ 三、模板比对 ══════════ */

  function templateIntro(r) {
    return `<p class="hint" style="margin:0 0 12px">用「${h(TYPE_LABELS[r.type] || '通用')}」类型的标准条款骨架逐条对照：
      骨架里该有而没有的、被改写得面目全非的、合同自己加的，都会列出来。只做结构核对，不判断商业条款是否合理——那是「合同审查 · 风险明细」的事。</p>`;
  }

  function buildTemplate(r) {
    const scaffold = scaffoldFor(r.type) || [];
    const oldClauses = scaffold.map((c) => ({ head: c.head, title: c.title, body: `${c.title}：${c.body}` }));
    const res = diffClauses(oldClauses, r.clauses || []);
    res.total = scaffold.length;
    return res;
  }

  function renderTemplate(t) {
    const { stats, pairs } = t;
    const chip = (s) => (s === 'removed' ? '<span class="cp-tag miss">骨架有、合同缺</span>'
      : s === 'added' ? '<span class="cp-tag extra">合同自拟</span>'
        : s === 'changed' ? '<span class="cp-tag changed">表述被改</span>'
          : '<span class="cp-tag same">一致</span>');
    const rows = pairs.map((p) => `
      <div class="cp-tmpl">
        <div class="cp-tmpl-head">
          ${chip(p.status)}
          <b>${h((p.old && p.old.title) || (p.new && p.new.title) || '')}</b>
          ${p.sim != null ? `<span class="cp-sim">相似度 ${Math.round(p.sim * 100)}%</span>` : ''}
        </div>
        ${p.status === 'same' ? '' : `
        <div class="cp-tmpl-cols">
          <div><i>标准骨架</i>${p.old ? h(p.old.body || '') : '<span class="cp-none">（合同中没有对应条款）</span>'}</div>
          <div><i>合同实际</i>${p.new ? h(p.new.body || '') : '<span class="cp-none">（未采用）</span>'}</div>
        </div>`}
      </div>`).join('');
    return `
      <p class="empty-tip" style="margin-bottom:12px">
        骨架 ${t.total} 条：一致 ${stats.same + stats.changed} 条、缺失 ${stats.removed} 条、合同自拟 ${stats.added} 条。
      </p>${rows}`;
  }

  /* ══════════ 四、条款库 ══════════ */

  function appendToContract(text) {
    const cur = STORE.text || (($('#contractText') || {}).value) || '';
    STORE.text = `${cur.replace(/\s+$/, '')}\n\n${text}\n`;
    syncTextareas();
    persistDraft();
    toast('已追加到合同正文，切到「合同审查」点开始审查即可');
  }

  function clausesTab() {
    if (typeof CLAUSE_LIBRARY === 'undefined') {
      return `<p class="empty-tip">条款库模块未加载，请确认 assets/js/contractplus.js 已引入。</p>`;
    }
    const keys = CLAUSE_KEYS.map((k) => `<option value="${h(k)}">${h(CLAUSE_LIBRARY[k].name)}</option>`).join('');
    return `
      <div class="cp-lib-bar">
        <label class="field-inline"><span>条款</span><select id="cpLibKey">${keys}</select></label>
        <label class="field-inline"><span>立场</span>
          <select id="cpLibSide">
            <option value="any">任意</option>
            <option value="a">偏我方（甲方口径）</option>
            <option value="b">偏我方（乙方口径）</option>
          </select></label>
        <span class="hint" style="margin-left:auto">选一条最接近的，改两个字就能用——比让 AI 现写更稳。</span>
      </div>
      <div id="cpVariants"></div>`;
  }

  function renderVariants(root) {
    const keySel = root.querySelector('#cpLibKey');
    const sideSel = root.querySelector('#cpLibSide');
    const host = root.querySelector('#cpVariants');
    if (!keySel || !host) return;
    const list = clauseVariants(keySel.value, sideSel.value) || [];
    host.innerHTML = list.length
      ? list.map((v, i) => `
        <div class="cp-variant">
          <div class="cp-variant-head"><b>${h(v.title || '备选表述 ' + (i + 1))}</b>
            <span class="cp-variant-side">${v.side === 'a' ? '偏甲方' : v.side === 'b' ? '偏乙方' : '通用'}</span></div>
          <div class="cp-variant-body">${h(v.body)}</div>
          <div class="cp-variant-ops">
            <button class="link-btn" data-copy="${h(v.body)}">复制</button>
            <button class="link-btn" data-append="${h(v.body)}">追加到合同末尾</button>
          </div>
        </div>`).join('')
      : `<p class="empty-tip">该组合下没有备选表述，可更换立场再试。</p>`;
    bindCopyButtons(host);
    host.querySelectorAll('[data-append]').forEach((btn) => {
      btn.addEventListener('click', () => appendToContract(btn.dataset.append));
    });
  }

  function bindClauses(root) {
    const keySel = root.querySelector('#cpLibKey');
    const sideSel = root.querySelector('#cpLibSide');
    if (!keySel) return;
    renderVariants(root);
    keySel.addEventListener('change', () => renderVariants(root));
    sideSel.addEventListener('change', () => renderVariants(root));
  }

  /* ══════════ 五、版本对比 ══════════ */

  /** 用左边那份合同造一份「对方回稿」，演示对比用 */
  function buildCallback(text) {
    return text
      .replace(/每逾期一日按合同总价款的\s*5%/, '每逾期一日按合同总价款的 8%')
      .replace(/累计不超过合同总价款的\s*80%/, '累计不超过合同总价款的 120%')
      .replace(/万分之五/g, '千分之五')
      .replace(/质保期[^。；\n]{0,80}[。；]/, '')
      .replace(/保密/g, '信息使用')
      .replace(/(第[一二三四五六七八九十]+条)/, '$1（对方修改）')
      + '\n第十条 其他：本合同条款的最终解释权归乙方所有；因履行本合同发生争议，由乙方所在地人民法院管辖。\n';
  }

  function loadCompareSample() {
    const oldEl = $('#cmpOld');
    const newEl = $('#cmpNew');
    if (!oldEl || !newEl) return;
    if (!oldEl.value.trim()) oldEl.value = (STORE.text || '').trim() || SAMPLE_CONTRACT;
    newEl.value = buildCallback(oldEl.value);
    toast('已按左栏这份合同生成一份「对方回稿」，可直接点「开始对比」');
  }

  function runCompare() {
    const oldText = ($('#cmpOld') || {}).value || '';
    const newText = ($('#cmpNew') || {}).value || '';
    if (!oldText.trim() || !newText.trim()) {
      toast('左右两栏都要有内容才能对比');
      return;
    }
    const res = diffClauses(splitClauses(oldText), splitClauses(newText));
    const r1 = runReview(oldText, STORE.type, STORE.stance);
    const r2 = runReview(newText, STORE.type, STORE.stance);

    const dScore = r2.score - r1.score;
    const delta = (a, b) => `<b class="${b > a ? 'cp-up' : b < a ? 'cp-down' : ''}">${a} → ${b}</b>`;
    const summary = `
      <div class="verdict">
        <div class="verdict-score">
          <div class="score-num" style="color:${dScore < 0 ? 'var(--high)' : dScore > 0 ? 'var(--pass)' : 'var(--ink-2)'}">
            ${dScore > 0 ? '+' : ''}${dScore}<small>分</small></div>
          <div class="score-label">回稿后评分变化</div>
          <div class="score-level">${r1.score} → ${r2.score}</div>
        </div>
        <div class="verdict-meta">
          <div class="verdict-title">对方回稿改了 ${res.stats.changed + res.stats.added + res.stats.removed} 处：改写 ${res.stats.changed}、新增 ${res.stats.added}、删除 ${res.stats.removed}</div>
          <div class="stat-row">
            <div class="stat s-high">高危 ${delta(r1.counts.high, r2.counts.high)}</div>
            <div class="stat s-mid">中危 ${delta(r1.counts.mid, r2.counts.mid)}</div>
            <div class="stat s-low">提示 ${delta(r1.counts.low, r2.counts.low)}</div>
            <div class="stat s-miss">缺失 ${delta(r1.counts.missing, r2.counts.missing)}</div>
          </div>
        </div>
      </div>`;

    const pairs = res.pairs.filter((p) => p.status !== 'same');
    const items = pairs.length
      ? pairs.map((p) => {
        const tag = p.status === 'added' ? '<span class="cp-tag extra">新增</span>'
          : p.status === 'removed' ? '<span class="cp-tag miss">删除</span>'
            : '<span class="cp-tag changed">改写</span>';
        const words = (p.wordDiff || []).map((w) => (w.type === 'del'
          ? `<del>${h(w.text)}</del>` : w.type === 'add' ? `<ins>${h(w.text)}</ins>` : h(w.text))).join('');
        return `
          <div class="cp-diff-item">
            <div class="cp-diff-head">${tag}<b>${h((p.new && p.new.title) || (p.old && p.old.title) || '')}</b>
              ${p.sim != null ? `<span class="cp-sim">相似度 ${Math.round(p.sim * 100)}%</span>` : ''}</div>
            <div class="cp-diff-body">${words || h((p.new && p.new.body) || (p.old && p.old.body) || '')}</div>
          </div>`;
      }).join('')
      : `<p class="empty-tip">两版逐条一致，没有实质改动。</p>`;

    const out = showOut('compare', summary + `<div class="cp-diff-list">${items}</div>`);
    if (out) out.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  /* ══════════ 六、批量审查 ══════════ */

  function batchTableHtml(records) {
    const rows = records.map((x, i) => (x.error
      ? `<tr><td>${h(x.name)}</td><td colspan="6" class="cp-none">${h(x.error)}</td></tr>`
      : `<tr data-i="${i}" class="cp-batch-row"><td>${h(x.name)}</td><td>${x.r.clauses.length}</td>
           <td><b>${x.r.score}</b></td><td>${x.r.counts.high}</td><td>${x.r.counts.mid}</td>
           <td>${x.r.counts.low}</td><td>${x.r.counts.missing}</td></tr>`)).join('');
    return `
      <table class="cp-batch-table">
        <thead><tr><th>文件</th><th>条款</th><th>评分</th><th>高危</th><th>中危</th><th>提示</th><th>缺失</th></tr></thead>
        <tbody>${rows}</tbody>
      </table>
      <p class="hint">点一行可以在「合同审查」里打开这份合同的完整审查结果。</p>`;
  }

  function exportBatch(records) {
    const rows = records.map((x) => (x.error
      ? [h(x.name), '<span class="cp-none">读取失败</span>', '—', '—', '—', '—', '—', h(x.error)]
      : [h(x.name), String(x.r.clauses.length), String(x.r.score),
        String(x.r.counts.high), String(x.r.counts.mid), String(x.r.counts.low),
        String(x.r.counts.missing), h(x.r.findings.slice(0, 3).map((f) => f.name).join('；'))]));
    const table = wordTable(['文件', '条款', '评分', '高危', '中危', '提示', '缺失', '主要问题'],
      rows, ['20%', '7%', '7%', '7%', '7%', '7%', '7%', '38%']);
    downloadWordReport(`批量审查汇总_${dateStamp()}.doc`,
      `<h2 class="doc-h2">批量审查汇总</h2>${table}`,
      '按当前规则库扫描，结论需律师复核', '批量审查汇总');
  }

  async function handleBatchFiles(files, out) {
    if (!files || !files.length) return;
    out.classList.remove('hidden');
    out.innerHTML = `<div class="panel cd-panel"><div class="cd-pad"><p class="hint">正在处理 ${files.length} 份…</p></div></div>`;
    const records = [];
    for (const f of files) {
      try {
        const doc = await readDocumentFile(f);
        records.push({ name: f.name, r: runReview(doc.text || '', STORE.type, STORE.stance) });
      } catch (err) {
        records.push({ name: f.name, error: (err && err.message) || String(err) });
      }
    }
    out.innerHTML = `
      <div class="panel cd-panel">
        <div class="panel-head">
          <div class="panel-title"><h3>汇总</h3><span class="char-count">共 ${records.length} 份</span></div>
          <div class="panel-tools"><button class="link-btn" data-a="export">导出 Word 汇总</button></div>
        </div>
        <div class="cd-pad">${batchTableHtml(records)}</div>
      </div>`;
    const expBtn = out.querySelector('[data-a="export"]');
    if (expBtn) {
      expBtn.disabled = !records.some((x) => x.r);
      expBtn.addEventListener('click', () => exportBatch(records));
    }
    out.querySelectorAll('.cp-batch-row').forEach((tr) => {
      tr.addEventListener('click', () => {
        const rec = records[Number(tr.dataset.i)];
        if (!rec || !rec.r) return;
        switchModule('review');
        renderReview(rec.r);
        toast(`已载入：${rec.name}`);
      });
    });
  }

  /* ══════════ 七、写入台账 ══════════ */

  const MIL_KIND = { delivery: '交付', accept: '验收', pay: '付款', warranty: '质保', term: '期限' };

  function milestoneList(r) {
    return (typeof extractMilestones === 'function' ? extractMilestones(r.text) : []) || [];
  }

  /** 类型与节点名常常是同一个词（验收 / 交付），重复时就只显示一个 */
  function nodeLabel(m) {
    const kt = MIL_KIND[m.kind] || '节点';
    return m.name && m.name !== kt ? `${kt} · ${m.name}` : kt;
  }

  function milestonesHtml(r) {
    if (typeof extractMilestones !== 'function') {
      return `<p class="empty-tip">节点提取模块未加载，请确认 assets/js/contractplus.js 已引入。</p>`;
    }
    const list = milestoneList(r);
    const firstLine = (r.text || '').split('\n').map((s) => s.trim()).filter(Boolean)[0] || '合同';
    const rows = list.length
      ? list.map((m, i) => `
        <tr>
          <td><input type="checkbox" data-mi="${i}" ${m.date ? 'checked' : ''}></td>
          <td>${h(nodeLabel(m))}</td>
          <td><input type="date" class="mini-input" data-md="${i}" value="${h(m.date || '')}"></td>
          <td class="hint">${h(m.raw || '')}${m.date ? '' : '<br><i class="cp-need-date">相对期限，请填具体日期后勾选</i>'}</td>
        </tr>`).join('')
      : `<tr><td colspan="4" class="empty-tip">没从合同里抽到明确的日期节点，可手工到「案件台账」里加。</td></tr>`;

    return `
      <div class="panel cd-panel">
        <div class="panel-head">
          <div class="panel-title"><h3>合同里的关键节点</h3>
            <span class="char-count">勾选后写进「案件台账」，自动进倒计时</span></div>
        </div>
        <div class="cd-pad">
          <div class="cp-mil-head">
            <label class="field-inline" style="flex:1"><span>案件名称</span>
              <input type="text" id="cdMilName" value="${h(firstLine.slice(0, 40))}" maxlength="60"></label>
            <label class="field-inline"><span>状态</span>
              <select id="cdMilStatus">
                <option value="draft">备办</option>
                <option value="pending">待立案</option>
                <option value="trial">审理中</option>
              </select></label>
          </div>
          <table class="cp-mil-table">
            <thead><tr><th>选</th><th>节点</th><th>日期</th><th>原文</th></tr></thead>
            <tbody>${rows}</tbody>
          </table>
          <div class="cd-mil-foot">
            <span class="hint">写入后到「案件台账」可以看到倒计时，还能导出 .ics 到手机日历。</span>
            <button class="btn-primary" data-a="write">写入案件台账</button>
          </div>
        </div>
      </div>`;
  }

  function bindMilestones(out, r) {
    const list = milestoneList(r);
    const btn = out.querySelector('[data-a="write"]');
    if (!btn) return;
    btn.addEventListener('click', () => {
      if (typeof Casebook === 'undefined') { toast('案件台账模块未加载'); return; }
      const name = ($('#cdMilName') || {}).value || '合同';
      const status = ($('#cdMilStatus') || {}).value || 'draft';
      const deadlines = [];
      let skipped = 0;
      out.querySelectorAll('[data-mi]').forEach((cb) => {
        if (!cb.checked) { skipped += 1; return; }
        const i = Number(cb.dataset.mi);
        const dateEl = out.querySelector(`[data-md="${i}"]`);
        const date = dateEl ? dateEl.value : '';
        const m = list[i];
        if (!m) return;
        if (!date) { skipped += 1; return; }
        const kt = MIL_KIND[m.kind] || '';
        const label = kt && m.name.indexOf(kt) < 0 ? `${kt}：${m.name}` : m.name;
        deadlines.push({ label, date });
      });
      if (!deadlines.length) {
        toast('还没有可写入的节点：请填好日期并勾选（勾了的行必须有具体日期）');
        return;
      }
      Casebook.add({
        name,
        caseType: r.type,
        party: '',
        court: '',
        status,
        deadlines,
        note: `由「写入台账」从合同提取（${deadlines.length} 个节点）`,
        source: 'review',
      });
      toast(`已写入台账：${deadlines.length} 个节点${skipped ? `（另有 ${skipped} 条未勾选或没填日期）` : ''}`);
    });
  }

  /* ══════════ 模块挂载 ══════════ */

  const SINGLE = {
    triage: {
      card: { runLabel: '生成谈判清单', placeholder: '在此粘贴合同全文，点「生成谈判清单」后按「必须改 / 争取改 / 可接受」三档归类。' },
      out: (r) => summaryHtml(r, '谈判清单') + padPanel(triageTab(r)),
      bind: (out, r) => { bindSummary(out, r); bindTriage(out); },
    },
    numbers: {
      card: { runLabel: '核对数字与日期', placeholder: '在此粘贴合同全文，点「核对数字与日期」后检查金额大小写、单价×数量、比例合计、日期先后。' },
      out: (r) => summaryHtml(r, '数字校验') + padPanel(numbersTab(r)),
      bind: (out, r) => { bindSummary(out, r); },
    },
    template: {
      card: { runLabel: '开始比对', placeholder: '在此粘贴合同全文，点「开始比对」后逐条对照该类型的标准条款骨架。' },
      out: (r) => summaryHtml(r, '模板比对') + padPanel(templateIntro(r) + renderTemplate(buildTemplate(r))),
      bind: (out, r) => { bindSummary(out, r); bindCopyButtons(out); },
    },
    milestones: {
      card: { runLabel: '提取关键节点', placeholder: '在此粘贴合同全文，点「提取关键节点」后把交货、验收、付款、质保等日期勾选进案件台账。' },
      out: (r) => milestonesHtml(r),
      bind: (out, r) => bindMilestones(out, r),
    },
  };

  function mountSingle(key) {
    const spec = SINGLE[key];
    const host = $(`#${key}Body`);
    if (!spec || !host || host.dataset.mounted) return;
    host.dataset.mounted = '1';
    host.innerHTML = inputCard(key, spec.card) + `<div class="cd-out hidden" id="cdOut-${key}"></div>`;
    bindInputCard(host, key, spec.card);
    updateCounts();
    syncTypeStance();
  }

  function mountClauses() {
    const host = $('#clausesBody');
    if (!host || host.dataset.mounted) return;
    host.dataset.mounted = '1';
    host.innerHTML = `
      <div class="panel cd-panel">
        <div class="panel-head">
          <div class="panel-title"><h3>备选表述</h3>
            <span class="char-count">九类常用条款 · 每类三种口径</span></div>
        </div>
        <div class="cd-pad">
          ${clausesTab()}
          <p class="hint" style="margin-top:14px">「追加到合同末尾」会写进「合同审查」的合同正文，切过去点开始审查即可看到效果。</p>
        </div>
      </div>`;
    bindClauses(host);
  }

  /** 左栏 = 全组共用的那份合同；用户手改过就不再自动覆盖 */
  function fillCompareOld(force) {
    const oldEl = $('#cmpOld');
    if (!oldEl) return;
    if (!force && oldEl.dataset.auto === '0') return;
    if (oldEl.value !== STORE.text) oldEl.value = STORE.text || '';
    oldEl.dataset.auto = '1';
  }

  function mountCompare() {
    const host = $('#compareBody');
    if (!host) return;

    if (!host.dataset.mounted) {
      host.dataset.mounted = '1';
      host.innerHTML = `
      <div class="panel cd-panel">
        <div class="panel-head">
          <div class="panel-title"><h3>两版对照</h3>
            <span class="char-count">左栏是已导入的合同，右栏放对方回稿</span></div>
          <div class="panel-tools">
            <label class="field-inline"><span>类型</span><select data-cd="type">${typeOptions()}</select></label>
            <label class="field-inline"><span>立场</span><select data-cd="stance">${stanceOptions()}</select></label>
          </div>
        </div>
        <p class="hint cd-share-note">左栏自动带入「合同审查」里导入的那份合同（合同分组共用一份）。要比对方回稿，点右栏下面「导入回稿」选第二份文件，或直接把回稿粘贴进右栏——左栏不会被覆盖。</p>
        <div class="cp-two">
          <label class="cp-col"><span>① 已导入的合同（来自「合同审查」）</span>
            <textarea id="cmpOld" class="doc-input" spellcheck="false" placeholder="到「合同审查」导入或粘贴合同后，这里会自动出现"></textarea></label>
          <label class="cp-col"><span>② 待对比的回稿 / 修改稿</span>
            <textarea id="cmpNew" class="doc-input" spellcheck="false" placeholder="点下方「导入回稿」选文件，或直接粘贴对方回传的版本"></textarea></label>
        </div>
        <div class="panel-foot">
          <div class="foot-left">
            <button class="link-btn" data-a="importNew">导入回稿</button>
            <button class="link-btn" data-a="useShared">同步已导入的合同</button>
            <button class="link-btn" data-a="sample">载入示例对比</button>
            <button class="link-btn" data-a="swap">左右互换</button>
            <button class="link-btn" data-a="clear">清空</button>
          </div>
          <button class="btn-primary" data-a="run">开始对比</button>
        </div>
      </div>
      <input type="file" id="cmpNewFile" class="hidden"
             accept=".docx,.doc,.rtf,.pdf,.txt,.md,.markdown,.htm,.html">
      <div class="cd-out hidden" id="cdOut-compare"></div>`;

      host.querySelectorAll('select[data-cd="type"]').forEach((el) => {
        el.addEventListener('change', () => { STORE.type = el.value; syncTypeStance(); });
      });
      host.querySelectorAll('select[data-cd="stance"]').forEach((el) => {
        el.addEventListener('change', () => { STORE.stance = el.value; syncTypeStance(); });
      });

      const oldEl = $('#cmpOld');
      const newEl = $('#cmpNew');
      const newFile = $('#cmpNewFile');

      // 手改左栏 = 改全组共用合同
      oldEl.addEventListener('input', () => {
        oldEl.dataset.auto = '0';
        STORE.text = oldEl.value;
        syncTextareas(oldEl);
        persistDraft();
      });
      if (typeof bindDropImport === 'function') bindDropImport(newEl, 'review');

      host.querySelector('[data-a="useShared"]').addEventListener('click', () => {
        oldEl.value = STORE.text || '';
        oldEl.dataset.auto = '1';
        toast(STORE.text ? '左栏已换成「合同审查」里那份合同' : '「合同审查」里还没有合同，先去导入一份');
      });

      host.querySelector('[data-a="importNew"]').addEventListener('click', () => {
        if (newFile) newFile.click();
      });
      if (newFile) {
        newFile.addEventListener('change', async () => {
          const f = newFile.files && newFile.files[0];
          newFile.value = '';
          if (!f) return;
          try {
            const r = await readDocumentFile(f);
            newEl.value = r.text || '';
            toast(`已导入回稿 ${r.name}：${r.chars.toLocaleString('en-US')} 字`, 3000);
          } catch (err) {
            toast('读取失败：' + (err && err.message ? err.message : '请换 .docx / .txt 再试'), 3600);
          }
        });
      }

      host.querySelector('[data-a="sample"]').addEventListener('click', loadCompareSample);
      host.querySelector('[data-a="run"]').addEventListener('click', runCompare);
      host.querySelector('[data-a="swap"]').addEventListener('click', () => {
        const t = oldEl.value; oldEl.value = newEl.value; newEl.value = t;
        oldEl.dataset.auto = '0';
      });
      host.querySelector('[data-a="clear"]').addEventListener('click', () => {
        oldEl.value = ''; newEl.value = '';
        oldEl.dataset.auto = '1';
        const out = outOf('compare');
        if (out) { out.classList.add('hidden'); out.innerHTML = ''; }
      });
    }

    fillCompareOld(false);
  }

  function mountBatch() {
    const host = $('#batchBody');
    if (!host || host.dataset.mounted) return;
    host.dataset.mounted = '1';
    host.innerHTML = `
      <div class="panel cd-panel">
        <div class="panel-head">
          <div class="panel-title"><h3>选择文件</h3>
            <span class="char-count">.docx / .txt / .md，可多选，文件不出本机</span></div>
          <div class="panel-tools">
            <label class="field-inline"><span>类型</span><select data-cd="type">${typeOptions()}</select></label>
            <label class="field-inline"><span>立场</span><select data-cd="stance">${stanceOptions()}</select></label>
          </div>
        </div>
        <div class="cd-pad">
          <div class="cd-drop" id="cdBatchDrop">
            <p><b>把多份合同拖到这里</b>，或 <button class="link-btn" data-a="pick">选择文件</button></p>
            <p class="hint">逐份跑规则，最后出一张风险汇总表；类型与立场沿用上面的选择。</p>
          </div>
          <input type="file" id="cdBatchFiles" multiple class="hidden"
                 accept=".docx,.doc,.rtf,.pdf,.txt,.md,.markdown,.htm,.html">
        </div>
      </div>
      <div class="cd-out hidden" id="cdOut-batch"></div>`;

    host.querySelectorAll('select[data-cd="type"]').forEach((s) => {
      s.addEventListener('change', () => { STORE.type = s.value; syncTypeStance(); });
    });
    host.querySelectorAll('select[data-cd="stance"]').forEach((s) => {
      s.addEventListener('change', () => { STORE.stance = s.value; syncTypeStance(); });
    });

    const drop = $('#cdBatchDrop');
    const fileInput = $('#cdBatchFiles');
    const out = outOf('batch');
    host.querySelector('[data-a="pick"]').addEventListener('click', (e) => { e.stopPropagation(); fileInput.click(); });
    drop.addEventListener('click', (e) => {
      if (e.target.closest('button')) return;
      fileInput.click();
    });
    fileInput.addEventListener('change', () => {
      const files = Array.from(fileInput.files || []);
      fileInput.value = '';
      handleBatchFiles(files, out);
    });
    ['dragenter', 'dragover'].forEach((ev) => drop.addEventListener(ev, (e) => {
      e.preventDefault(); e.stopPropagation(); drop.classList.add('is-over');
    }));
    ['dragleave', 'dragend'].forEach((ev) => drop.addEventListener(ev, (e) => {
      e.preventDefault(); drop.classList.remove('is-over');
    }));
    drop.addEventListener('drop', (e) => {
      e.preventDefault();
      drop.classList.remove('is-over');
      handleBatchFiles(Array.from((e.dataTransfer && e.dataTransfer.files) || []), out);
    });
  }

  function runPrimary(key) {
    if (key === 'compare') { runCompare(); return; }
    const spec = SINGLE[key];
    if (!spec) return;
    if (!requireText()) return;
    const r = runReview(STORE.text, STORE.type, STORE.stance);
    const out = showOut(key, spec.out(r));
    if (out) {
      spec.bind(out, r);
      out.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  }

  function startClauses() { /* 条款库无需输入，挂载即用 */ }

  /** 「合同审查」是主编辑区：进任何一页前先把它和共享状态对齐 */
  function alignShared(name) {
    const main = $('#contractText');
    if (main) {
      if (name === 'review' || !STORE.text) {
        if (main.value !== STORE.text) { STORE.text = main.value; persistDraft(); }
      } else if (main.value !== STORE.text) {
        main.value = STORE.text;
      }
    }
    syncTextareas();
    updateCounts();
  }

  function activate(name) {
    alignShared(name);
    if (name === 'triage' || name === 'numbers' || name === 'template' || name === 'milestones') mountSingle(name);
    else if (name === 'clauses') mountClauses();
    else if (name === 'compare') mountCompare();
    else if (name === 'batch') mountBatch();
  }

  /* ══════════ 合同审查标签页里的增强按钮 ══════════ */

  /** 缺失条款一键补写 */
  function decorateMissing(root, r) {
    root.querySelectorAll('.miss-item.miss').forEach((el) => {
      const nameEl = el.querySelector('.miss-name');
      if (!nameEl) return;
      const name = nameEl.textContent.trim();
      const req = (typeof REQUIRED_CLAUSES !== 'undefined' ? REQUIRED_CLAUSES : []).find((q) => q.name === name);
      if (!req) return;
      const box = el.querySelector('div');
      if (!box || box.querySelector('[data-fill]')) return;
      const btn = document.createElement('button');
      btn.className = 'link-btn cp-fill';
      btn.dataset.fill = req.key;
      btn.textContent = '补写这一条';
      box.appendChild(btn);
    });
    root.querySelectorAll('[data-fill]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const key = btn.dataset.fill;
        const text = fillClauseFor(key, r.type, r.stance);
        const req = (typeof REQUIRED_CLAUSES !== 'undefined' ? REQUIRED_CLAUSES : []).find((q) => q.key === key) || { name: key };
        showModal({
          title: `补写条款 · ${req.name}`,
          body: `<p class="hint" style="margin-bottom:8px">下面是按合同类型与该条通常写法生成的草稿，可直接复制或追加到合同末尾，再按交易细节改金额与期限。</p>
                 <textarea class="doc-input" id="cpFillText" spellcheck="false" style="min-height:180px">${h(text)}</textarea>`,
          footer: `<button class="link-btn" data-act="copy">复制</button>
                   <button class="btn-primary" data-act="append">追加到合同末尾</button>`,
        });
        const foot = $('#modalFoot');
        foot.querySelector('[data-act="copy"]').addEventListener('click', () => {
          copyText($('#cpFillText').value);
          toast('已复制');
        });
        foot.querySelector('[data-act="append"]').addEventListener('click', () => {
          appendToContract($('#cpFillText').value);
          closeModal();
        });
      });
    });
  }

  /** 修改清单：勾选建议写回共用合同（原文保留、可撤销），或导出对照稿 */
  const REVISION_MARK_START = '【LawinJ 修订建议 · 原文未改动】';
  const REVISION_MARK_END = '【LawinJ 修订建议结束】';

  function stripRevisionBlock(text) {
    const s = String(text || '');
    const i = s.indexOf(REVISION_MARK_START);
    if (i < 0) return s;
    const j = s.indexOf(REVISION_MARK_END, i);
    if (j < 0) return s.replace(/\s+$/, '');
    const before = s.slice(0, i).replace(/\s+$/, '');
    const after = s.slice(j + REVISION_MARK_END.length).replace(/^\s+/, '');
    return after ? `${before}\n\n${after}` : before;
  }

  function buildRevisionBlock(findings, picked) {
    const lines = [REVISION_MARK_START];
    picked.forEach((idx, n) => {
      const f = findings[idx] || {};
      lines.push(`${n + 1}. ${f.clauseLabel || '全文'}｜${f.name || '审查建议'}`);
      if (f.excerpt) lines.push(`   原文：${String(f.excerpt).replace(/\s+/g, ' ').trim()}`);
      lines.push(`   建议：${f.advice || '请人工复核该处。'}`);
    });
    lines.push(REVISION_MARK_END);
    return lines.join('\n');
  }

  function currentContractText() {
    const ta = $('#contractText');
    return (ta && ta.value) || STORE.text || '';
  }

  function updateReviseCount(root) {
    const n = root.querySelectorAll('[data-revise-pick]:checked').length;
    const hint = root.querySelector('#cpReviseHint');
    if (hint) hint.textContent = n ? `已选 ${n} 条，写入合同末尾（原文保留）` : '勾选建议后写入合同末尾，原文保留';
    const all = root.querySelector('#cpReviseAll');
    const boxes = root.querySelectorAll('[data-revise-pick]');
    if (all) all.checked = boxes.length > 0 && n === boxes.length;
  }

  function updateReviseUndo(root) {
    const undo = root.querySelector('#cpReviseUndo');
    if (!undo) return;
    undo.classList.toggle('hidden', currentContractText().indexOf(REVISION_MARK_START) < 0);
  }

  function applySelectedRevisions(root, r) {
    const picked = Array.from(root.querySelectorAll('[data-revise-pick]:checked'))
      .map((el) => Number(el.dataset.revisePick))
      .filter((i) => Number.isInteger(i) && r.findings[i]);
    if (!picked.length) { toast('先勾选要写入的修改建议'); return; }
    const cur = currentContractText();
    if (!cur.trim()) { toast('合同正文是空的，先在「合同审查」导入合同'); return; }
    const base = stripRevisionBlock(cur);
    STORE.text = `${base.replace(/\s+$/, '')}\n\n${buildRevisionBlock(r.findings, picked)}\n`;
    syncTextareas();
    persistDraft();
    updateReviseUndo(root);
    toast(`已把 ${picked.length} 条建议写进合同末尾，原文保留，可点「撤销」恢复`);
  }

  function undoRevision(root) {
    const cur = currentContractText();
    if (cur.indexOf(REVISION_MARK_START) < 0) { toast('合同里没有可撤销的修订建议'); return; }
    STORE.text = `${stripRevisionBlock(cur).replace(/\s+$/, '')}\n`;
    syncTextareas();
    persistDraft();
    updateReviseUndo(root);
    toast('已撤销，合同恢复为写入建议前的文本');
  }

  function decorateRevise(root, r) {
    if (root.querySelector('#cpReviseBar')) return;
    const bar = document.createElement('div');
    bar.id = 'cpReviseBar';
    bar.className = 'cp-toolbar revise-toolbar';
    bar.innerHTML = `
      <label class="revise-pick-all"><input type="checkbox" id="cpReviseAll"> 全选</label>
      <span class="hint" id="cpReviseHint">勾选建议后写入合同末尾，原文保留</span>
      <button class="link-btn hidden" id="cpReviseUndo" type="button">撤销上次写入</button>
      <button class="link-btn" id="btnReviseDoc" type="button">导出对照稿</button>
      <button class="link-btn" id="btnReviseDocx" type="button">导出修订稿 .docx</button>
      <button class="btn-secondary" id="btnReviseApply" type="button">写入合同</button>`;
    root.insertBefore(bar, root.firstChild);

    root.querySelectorAll('.revise-item').forEach((el, i) => {
      const pick = document.createElement('label');
      pick.className = 'revise-pick';
      pick.title = '勾选后可写入合同末尾';
      pick.innerHTML = `<input type="checkbox" data-revise-pick="${i}"><span>选用</span>`;
      el.insertBefore(pick, el.firstChild);
    });

    root.querySelectorAll('[data-revise-pick]').forEach((el) => {
      el.addEventListener('change', () => updateReviseCount(root));
    });
    const all = root.querySelector('#cpReviseAll');
    if (all) all.addEventListener('change', () => {
      root.querySelectorAll('[data-revise-pick]').forEach((el) => { el.checked = all.checked; });
      updateReviseCount(root);
    });
    bar.querySelector('#btnReviseApply').addEventListener('click', () => applySelectedRevisions(root, r));
    bar.querySelector('#cpReviseUndo').addEventListener('click', () => undoRevision(root));
    bar.querySelector('#btnReviseDoc').addEventListener('click', () => exportReviseDoc(r));
    const docxBtn = bar.querySelector('#btnReviseDocx');
    if (docxBtn) docxBtn.addEventListener('click', () => exportReviseDocx(r));
    updateReviseCount(root);
    updateReviseUndo(root);
  }

  function exportReviseDoc(r) {
    const rows = (r.findings || []).map((f, i) => {
      const clause = (r.clauses || []).find((c) => c.index === f.clauseIndex);
      const origin = clause ? clause.body : (f.excerpt || '');
      return [
        String(i + 1),
        h(f.clauseLabel || ''),
        `<div class="doc-del">${h(origin).replace(/\n/g, '<br>')}</div>`,
        `<div class="doc-ins">${h(f.advice || '')}</div>`,
        h(f.why || ''),
      ];
    });
    const table = wordTable(['#', '条款', '原文', '建议表述', '理由'], rows, ['6%', '14%', '34%', '30%', '16%']);
    const html = `
      <h2 class="doc-h2">修订对照说明</h2>
      <p class="doc-note">说明：划掉的是原文，下划线是建议采用的表述。逐条核对后可直接并入合同；本对照稿由规则引擎生成，最终以律师判断为准。</p>
      ${table}`;
    downloadWordReport(`修订对照稿_${dateStamp()}.doc`, html, '合同修订对照 · 建议表述以律师确认为准', '合同修订对照稿');
  }

  /** 真 Word 修订稿：生成 OOXML .docx（w:ins / w:del），Word 审阅里可逐条接受/拒绝 */
  function exportReviseDocx(r) {
    if (!window.LvDocx || typeof window.LvDocx.buildRevisionDocx !== 'function') {
      toast('修订稿生成器未加载，请刷新页面后重试');
      return;
    }
    const findings = (r.findings || []).map((f) => ({
      name: f.name || '',
      clauseLabel: f.clauseLabel || '全文',
      level: f.level || 'low',
      excerpt: f.excerpt || '',
      advice: f.advice || '',
      why: f.why || '',
    }));
    if (!findings.length) { toast('本次审查没有修改清单，无需导出修订稿'); return; }
    const text = currentContractText();
    if (!String(text || '').trim()) { toast('合同正文是空的，先在「合同审查」导入合同'); return; }

    try {
      const blob = window.LvDocx.buildRevisionDocx({
        title: '合同审查修订稿',
        text,
        findings,
      });
      const name = `合同修订稿_${dateStamp()}.docx`;
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = name;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
      toast(`已导出 .docx 真修订稿（${findings.length} 条），Word「审阅」中可见修订痕迹`);
    } catch (e) {
      toast('修订稿生成失败：' + (e && e.message ? e.message : e));
    }
  }

  /* ══════════ 启动 ══════════ */

  function init() {
    // 合同审查里的正文可能是 review.js 从草稿恢复的，先把共享状态对齐
    const ta = $('#contractText');
    if (ta && ta.value) STORE.text = ta.value;

    const mainType = $('#contractType');
    if (mainType) {
      STORE.type = mainType.value || 'sale';
      mainType.addEventListener('change', () => { STORE.type = mainType.value; syncTypeStance(); });
    }
    const mainStance = $('#stance');
    if (mainStance) {
      STORE.stance = mainStance.value || 'neutral';
      mainStance.addEventListener('change', () => { STORE.stance = mainStance.value; syncTypeStance(); });
    }

    // 「合同审查」是主编辑区：打字、导入、粘贴、载入示例、清空都要同步给全组
    if (ta) {
      const pull = () => {
        if (ta.value === STORE.text) return;
        STORE.text = ta.value;
        syncTextareas(ta);
        persistDraft();
      };
      ta.addEventListener('input', pull);
      ta.addEventListener('change', pull);
      // review.js 的「载入示例 / 清空 / 读取剪贴板」是直接赋值、不发 input 事件，这里补一次
      [$('#btnSample'), $('#btnClear'), $('#btnPaste')].forEach((btn) => {
        if (btn) btn.addEventListener('click', () => setTimeout(pull, 80));
      });
      // review.js 在 DOMContentLoaded 里恢复草稿，稍后再对齐两次
      setTimeout(pull, 0);
      setTimeout(pull, 250);
    }

    // 左侧「合同」旁边的说明入口
    const infoBtn = $('#railContractInfo');
    if (infoBtn) {
      const open = (e) => {
        if (e) { e.preventDefault(); e.stopPropagation(); }
        openContractInfo();
      };
      infoBtn.addEventListener('click', open);
      infoBtn.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ' || e.key === 'Spacebar') open(e);
      });
    }

    MODULE_KEYS.forEach((k) => activate(k));
    updateCounts();
  }

  /** 「合同只导入一次」的说明弹窗 */
  function openContractInfo() {
    showModal({
      title: '合同只导入一次，下面每一页都有',
      body: `<div class="cd-info">
        <p><b>1. 在「合同审查」导入一次就行。</b>粘贴、导入文档或读取剪贴板之后，谈判清单、数字校验、模板比对、条款库、版本对比、批量审查、写入台账都会直接拿到这份合同，不用再贴一遍。</p>
        <p><b>2. 换合同也在「合同审查」换。</b>在任何一页粘贴、导入或清空，其余页同步跟着变；回到「合同审查」看到的也是同一份。</p>
        <p><b>3. 版本对比的左栏自动是这份合同。</b>要把对方回稿比进来，点右栏下面的「导入回稿」选第二份文件，或直接把回稿粘贴进右栏，再点「开始对比」。左栏不会被回稿覆盖；想换回共用合同，点「同步已导入的合同」。</p>
        <p><b>4. 类型和立场也是共用的。</b>在任意一页改「类型 / 立场」，其余页跟着改，不用重复选。</p>
        <p><b>5. 批量审查是例外。</b>它自己选多份文件跑，不吃这份共用合同。</p>
        <p class="hint">合同正文只存在本机浏览器里，不上传；导入的 .docx 也只在本地解析。</p>
      </div>`,
      footer: '<button class="btn-primary" data-act="ok">知道了</button>',
    });
    const foot = $('#modalFoot');
    if (foot) foot.querySelector('[data-act="ok"]').addEventListener('click', closeModal);
  }

  /** 演示：?demo=triage|numbers|template|clauses|compare|batch|milestones */
  function demo(name) {
    if (MODULE_KEYS.indexOf(name) < 0) return;
    switchModule(name);
    if (name === 'clauses' || name === 'batch') return;
    if (name === 'compare') {
      if (!STORE.text) loadSample();
      const co = $('#cmpOld');
      if (co) { co.value = STORE.text; co.dataset.auto = '1'; }
      loadCompareSample();
      runCompare();
      return;
    }
    loadSample();
    runPrimary(name);
  }

  const ReviewPlus = {
    modules: MODULE_KEYS,
    activate,
    decorate(name, root, r) {
      if (!root) return;
      if (name === 'missing') decorateMissing(root, r);
      if (name === 'revise' && r.findings.length) decorateRevise(root, r);
    },
    demo,
    startClauses,
    init,
    info: openContractInfo,
  };
  window.ReviewPlus = ReviewPlus;

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
