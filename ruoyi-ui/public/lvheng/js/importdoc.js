/* ══════════════════════════════════════════════════════════
   importdoc.js — 本地文档导入与正文识别
   .docx（OOXML）→ 解压 + 解析 → 段落/表格
   .doc（HTML 封装，含本工具自己导出的文书）→ 去标签
   .txt / .md → 按编码识别（UTF-8 失败则退回 GBK）
   .doc（OLE 二进制）/ .pdf / .rtf → 给出明确的转换指引
   全程 FileReader + DecompressionStream，文件不出本机。
   ══════════════════════════════════════════════════════════ */

const IMPORT_MAX_BYTES = 30 * 1024 * 1024;

function importSizeLabel(n) {
  if (n >= 1048576) return `${(n / 1048576).toFixed(1)} MB`;
  if (n >= 1024) return `${Math.round(n / 1024)} KB`;
  return `${n} B`;
}

/* ───────── 格式判别：看文件头，不信扩展名 ───────── */

async function sniffDocKind(file) {
  const head = new Uint8Array(await file.slice(0, 1024).arrayBuffer());
  const hex = (n) => Array.from(head.slice(0, n)).map(b => b.toString(16).padStart(2, '0')).join('');
  const ascii = new TextDecoder('latin1').decode(head);
  const trimmed = ascii.replace(/^\ufeff|^\xef\xbb\xbf/, '').trimStart();

  if (hex(4) === '504b0304') return 'zip';          // docx / 其他 OOXML
  if (hex(4) === 'd0cf11e0') return 'ole';          // Word 97-2003 二进制
  if (trimmed.startsWith('%PDF')) return 'pdf';
  if (trimmed.startsWith('{\\rtf')) return 'rtf';
  if (/<html[\s>]/i.test(ascii) || /<!doctype/i.test(trimmed)) return 'html';
  if (/^<(p|div|table|body|head|meta)\b/i.test(trimmed)) return 'html';
  if (hex(4) === '52494646') return 'binary';       // RIFF 等
  return 'text';
}

/** UTF-8 严格解码，失败则按 GBK 再试（老 Windows 存的 txt 多是 GBK） */
function decodeDocText(buf) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(buf);
  } catch (e) {
    try { return new TextDecoder('gbk').decode(buf); }
    catch (e2) { return new TextDecoder('utf-8').decode(buf); }
  }
}

/** 通过本地服务用本机 Word 把文档转成正文（支持 doc/rtf/pdf/wps/wpt/odt 等） */
async function convertViaWord(file, ext) {
  const base = (/^https?:$/.test(location.protocol) && location.port === '8787')
    ? '' : 'http://127.0.0.1:8787';
  const resp = await fetch(base + '/api/doc/convert?ext=' + encodeURIComponent(ext), {
    method: 'POST',
    headers: { 'Content-Type': 'application/octet-stream', 'X-Lvheng': '1' },
    body: await file.arrayBuffer(),
  });
  let j;
  try { j = await resp.json(); } catch (e) { j = {}; }
  if (!resp.ok || !j.ok) {
    throw new Error((j && j.error) || '转换失败，请用 Word 打开后另存为 .docx 再导入。');
  }
  return j.text || '';
}

/* ───────── 最小 ZIP 读取器（只解 docx 需要的那几个条目） ───────── */

function zipFindEocd(dv) {
  const floor = Math.max(0, dv.byteLength - 66000);
  for (let i = dv.byteLength - 22; i >= floor; i--) {
    if (dv.getUint32(i, true) === 0x06054b50) return i;
  }
  return -1;
}

function zipEntries(buf) {
  const dv = new DataView(buf);
  const eocd = zipFindEocd(dv);
  if (eocd < 0) throw new Error('这个文件不是有效的 zip / docx 结构，可能已损坏或被加密');

  const count = dv.getUint16(eocd + 10, true);
  let ptr = dv.getUint32(eocd + 16, true);
  const entries = {};

  for (let i = 0; i < count; i++) {
    if (ptr + 46 > dv.byteLength || dv.getUint32(ptr, true) !== 0x02014b50) break;
    const method = dv.getUint16(ptr + 10, true);
    const compSize = dv.getUint32(ptr + 20, true);
    const nameLen = dv.getUint16(ptr + 28, true);
    const extraLen = dv.getUint16(ptr + 30, true);
    const commentLen = dv.getUint16(ptr + 32, true);
    const localOff = dv.getUint32(ptr + 42, true);
    const name = new TextDecoder('utf-8').decode(new Uint8Array(buf, ptr + 46, nameLen));
    entries[name] = { method, compSize, localOff };
    ptr += 46 + nameLen + extraLen + commentLen;
  }
  return entries;
}

async function zipReadText(buf, entry) {
  const dv = new DataView(buf);
  const off = entry.localOff;
  if (dv.getUint32(off, true) !== 0x04034b50) throw new Error('zip 局部头校验失败');
  const nameLen = dv.getUint16(off + 26, true);
  const extraLen = dv.getUint16(off + 28, true);
  const start = off + 30 + nameLen + extraLen;
  const data = new Uint8Array(buf, start, entry.compSize);

  if (entry.method === 0) return new TextDecoder('utf-8').decode(data);
  if (entry.method !== 8) throw new Error('不支持的压缩算法（method ' + entry.method + '）');
  if (typeof DecompressionStream === 'undefined') {
    throw new Error('当前浏览器不支持解压 .docx，请换用新版 Chrome / Edge，或把正文复制粘贴进来');
  }
  const stream = new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
  return new TextDecoder('utf-8').decode(await new Response(stream).arrayBuffer());
}

/* ───────── OOXML → 纯文本 ───────── */

function docxParagraphText(p) {
  let s = '';
  const walk = (node) => {
    for (let i = 0; i < node.childNodes.length; i++) {
      const c = node.childNodes[i];
      if (c.nodeType !== 1) continue;
      const tag = c.nodeName;
      if (tag === 'w:t') s += c.textContent;
      else if (tag === 'w:tab') s += '\t';
      else if (tag === 'w:br' || tag === 'w:cr') s += '\n';
      else if (tag === 'w:noBreakHyphen') s += '-';
      else if (tag === 'w:delText' || tag === 'w:instrText') { /* 修订删除 / 域代码，跳过 */ }
      else if (tag === 'w:pPr' || tag === 'w:rPr') { /* 属性节点，无正文 */ }
      else walk(c);
    }
  };
  walk(p);
  return s;
}

function docxTableLines(tbl) {
  const lines = [];
  const rows = tbl.getElementsByTagName('w:tr');
  for (let i = 0; i < rows.length; i++) {
    const cells = rows[i].getElementsByTagName('w:tc');
    const vals = [];
    for (let j = 0; j < cells.length; j++) {
      const ps = cells[j].getElementsByTagName('w:p');
      const cellText = Array.from(ps).map(docxParagraphText).join(' ').trim();
      if (cellText) vals.push(cellText);
    }
    if (vals.length) lines.push(vals.join(' | '));
  }
  return lines.join('\n');
}

function docxToText(xml) {
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length) throw new Error('docx 内部 XML 解析失败');

  const body = doc.getElementsByTagName('w:body')[0];
  if (!body) throw new Error('docx 里没有正文（w:body）');

  const out = [];
  let paragraphs = 0;
  let tables = 0;

  const emitParagraphs = (node) => {
    const ps = node.getElementsByTagName('w:p');
    for (let i = 0; i < ps.length; i++) {
      out.push(docxParagraphText(ps[i]));
      paragraphs++;
    }
  };

  const kids = body.childNodes;
  for (let i = 0; i < kids.length; i++) {
    const n = kids[i];
    if (n.nodeType !== 1) continue;
    if (n.nodeName === 'w:p') {
      out.push(docxParagraphText(n));
      paragraphs++;
    } else if (n.nodeName === 'w:tbl') {
      tables++;
      out.push(docxTableLines(n));
    } else if (n.nodeName === 'w:sdt' || n.nodeName === 'w:sdtContent') {
      // 内容控件：把里面的段落和表格按顺序摊平
      for (let k = 0; k < n.childNodes.length; k++) {
        const c = n.childNodes[k];
        if (c.nodeType !== 1) continue;
        if (c.nodeName === 'w:p') { out.push(docxParagraphText(c)); paragraphs++; }
        else if (c.nodeName === 'w:tbl') { tables++; out.push(docxTableLines(c)); }
        else if (c.nodeName === 'w:sdtContent') emitParagraphs(c);
      }
    }
  }

  return { text: out.join('\n'), paragraphs, tables };
}

/* ───────── HTML 封装（本工具导出的 .doc、网页另存的 .htm） ───────── */

function htmlToText(raw) {
  const cleaned = String(raw)
    .replace(/<!--[\s\S]*?-->/g, '')
    .replace(/<(script|style|head)[\s\S]*?<\/\1>/gi, '')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/(p|div|tr|li|h[1-6]|table|blockquote)>/gi, '\n')
    .replace(/<\/t[dh]>/gi, '\t');
  const doc = new DOMParser().parseFromString(cleaned, 'text/html');
  return doc.body ? doc.body.textContent : '';
}

/* ───────── 文本规整 ───────── */

function normalizeImportedText(input) {
  const lines = String(input)
    .replace(/\r\n?/g, '\n')
    .replace(/\u00a0/g, ' ')
    .replace(/[\u200b\u200c\u200d\ufeff]/g, '')
    .replace(/\t+/g, '\t')
    .split('\n')
    .map(line => line.replace(/[ \t]+$/g, ''));

  const kept = [];
  for (const raw of lines) {
    const line = raw.replace(/^[\s]+/, '');
    // 页眉页脚残留：第 3 页 共 12 页 / - 3 -
    if (/^第\s*\d+\s*页(\s*[，,]?\s*共\s*\d+\s*页)?$/.test(line)) continue;
    if (/^[-—–]\s*\d{1,3}\s*[-—–]$/.test(line)) continue;
    if (line.trim() === '' && kept.length && kept[kept.length - 1].trim() === '') continue;
    kept.push(line);
  }
  return kept.join('\n').replace(/\n{3,}/g, '\n\n').trim();
}

/* ───────── 文档识别（类型 / 条款结构） ───────── */

const DOC_KINDS = [
  {
    key: 'judgment', label: '裁判文书',
    test: t => /(民事判决书|民事裁定书|民初|民终|本院认为|审判长|书记员|本院查明)/.test(t),
    suggest: 'case', tip: '这份看起来是判决书或裁定书，用「案例分析」能拆出争议焦点与裁判要点。',
  },
  {
    key: 'complaint', label: '起诉状 / 答辩状',
    test: t => /(诉讼请求|事实与理由|此致|具状人|答辩人|原告[:：]|被告[:：])/.test(t),
    suggest: 'case', tip: '这份像是诉讼文书，用「案例分析」看要件与举证更直接。',
  },
  {
    key: 'contract', label: '合同 / 协议',
    test: t => /(甲方|乙方|本合同|协议书|第[一二三四五六七八九十]+条)/.test(t),
    suggest: 'review', tip: '这份看起来是合同，用「合同审查」可以逐条扫风险。',
  },
  {
    key: 'case', label: '案情描述',
    test: t => /(发生|纠纷|起诉|要求|赔偿|欠款|违约)/.test(t),
    suggest: 'case', tip: '这份更像案情陈述，用「案例分析」更合适。',
  },
];

function detectDocKind(text) {
  for (const k of DOC_KINDS) {
    if (k.test(text)) return k;
  }
  return { key: 'other', label: '未识别', suggest: '', tip: '未能判断文档类型，按正文原样填入，可自行切换模块。' };
}

function countClauses(text) {
  const re = /(^|\n)\s*(第[一二三四五六七八九十百千零〇\d]{1,6}条|[一二三四五六七八九十]{1,3}[、.．])/g;
  let n = 0;
  while (re.exec(text)) n++;
  return n;
}

/* ───────── 主入口：一个 File → 结构化结果 ───────── */

async function readDocumentFile(file) {
  if (!file) throw new Error('没有选择文件');
  if (file.size > IMPORT_MAX_BYTES) {
    throw new Error(`文件 ${importSizeLabel(file.size)}，超过 ${importSizeLabel(IMPORT_MAX_BYTES)} 上限`);
  }

  const kind = await sniffDocKind(file);
  const warnings = [];
  let text = '';
  let paragraphs = 0;
  let tables = 0;
  let format = kind;

  if (kind === 'zip') {
    const buf = await file.arrayBuffer();
    const entries = zipEntries(buf);
    const docEntry = entries['word/document.xml'];
    if (!docEntry) {
      // zip 但不是 docx：可能是 .odt（OpenDocument）或 xlsx/pptx
      // .odt 交给 Word 转换；xlsx/pptx 提示复制内容
      if (/\.odt$/i.test(file.name)) {
        text = await convertViaWord(file, 'odt');
        format = 'odt';
        warnings.push('已用本机 Word 将 OpenDocument(.odt) 转换为正文。');
      } else {
        throw new Error('这是 zip 包，但不是 Word 文档（找不到 word/document.xml）。如果是 .xlsx / .pptx，请先把内容复制过来');
      }
    } else {
      const xml = await zipReadText(buf, docEntry);
      const parsed = docxToText(xml);
      text = parsed.text;
      paragraphs = parsed.paragraphs;
      tables = parsed.tables;
      format = 'docx';
      if (!tables) { /* 无表格也正常 */ }
    }
  } else if (kind === 'html') {
    const raw = decodeDocText(await file.arrayBuffer());
    text = htmlToText(raw);
    format = 'doc(html)';
    warnings.push('这个 .doc 实际是 HTML 封装格式，已按网页正文提取；复杂排版（文本框、分栏）可能有顺序偏差。');
  } else if (kind === 'text') {
    text = decodeDocText(await file.arrayBuffer());
    format = /\.(md|markdown)$/i.test(file.name) ? 'markdown' : 'txt';
  } else if (kind === 'pdf') {
    // PDF：交给本机 Word 转换（Word 2013+ 可直接打开 PDF）
    text = await convertViaWord(file, 'pdf');
    format = 'pdf';
    warnings.push('已用本机 Word 将 PDF 转换为正文（若是扫描件/图片型 PDF，可能无法提取文字）。');
  } else if (kind === 'ole') {
    // Word 97-2003 二进制 .doc / .wps / .wpt：交给本地服务用 Word 转换
    const ext = /\.wps$/i.test(file.name) ? 'wps' : /\.wpt$/i.test(file.name) ? 'wpt' : 'doc';
    text = await convertViaWord(file, ext);
    format = ext === 'doc' ? 'doc' : ext;
    warnings.push(`已用本机 Word 将 ${ext.toUpperCase()} 转换为正文。`);
  } else if (kind === 'rtf') {
    text = await convertViaWord(file, 'rtf');
    format = 'rtf';
    warnings.push('已用本机 Word 将 RTF 转换为正文。');
  } else {
    throw new Error('无法识别的文件格式。支持 .docx、HTML 封装的 .doc、.txt、.md。');
  }

  text = normalizeImportedText(text);
  if (!text) throw new Error('文件里没有提取到文字（可能是扫描件、图片，或正文在文本框里）。');

  if (format === 'docx' && !countClauses(text)) {
    warnings.push('没识别到「第X条 / 一、」这类条款序号——原文可能用了 Word 自动编号，导入后序号会丢失，建议核对条款是否完整。');
  }
  if (format === 'docx' && tables) {
    warnings.push(`正文含 ${tables} 个表格，已按「单元格 | 单元格」逐行转成文本，可自行整理。`);
  }

  const docKind = detectDocKind(text);
  return {
    name: file.name,
    size: file.size,
    format,
    text,
    chars: countChars(text),
    lines: text.split('\n').filter(l => l.trim()).length,
    paragraphs,
    tables,
    clauses: countClauses(text),
    docKind,
    warnings,
  };
}

/* ───────── 导入对话框 ───────── */

const IMPORT_TARGETS = {
  review: { mod: 'review', ta: '#contractText', label: '合同审查', hint: '导入后可直接点「开始审查」' },
  case: { mod: 'case', ta: '#caseText', label: '案例分析', hint: '导入后可直接点「开始分析」' },
};

function fillModuleText(mod, text) {
  const cfg = IMPORT_TARGETS[mod] || IMPORT_TARGETS.review;
  const ta = $(cfg.ta);
  if (!ta) return false;
  ta.value = text;
  ta.dispatchEvent(new Event('input'));
  switchModule(cfg.mod);
  try { ta.focus(); } catch (e) { /* ignore */ }
  return true;
}

function importResultHtml(r, mod) {
  const kind = r.docKind;
  const other = kind.suggest && kind.suggest !== mod && IMPORT_TARGETS[kind.suggest];
  const preview = r.text.slice(0, 900);
  return `
    <div class="imp-res">
      <div class="imp-stats">
        <div class="imp-stat"><b>${r.chars.toLocaleString('en-US')}</b><span>字</span></div>
        <div class="imp-stat"><b>${r.lines.toLocaleString('en-US')}</b><span>段正文</span></div>
        <div class="imp-stat"><b>${r.clauses.toLocaleString('en-US')}</b><span>识别到条款</span></div>
        ${r.tables ? `<div class="imp-stat"><b>${r.tables}</b><span>个表格</span></div>` : ''}
      </div>
      <p class="imp-file">
        <span class="imp-tag">${escapeHtml(r.format)}</span>
        ${escapeHtml(r.name)} · ${importSizeLabel(r.size)}
      </p>
      ${other ? `<p class="imp-kind">文档类型判断：<b>${escapeHtml(kind.label)}</b> —— ${escapeHtml(kind.tip)}
        <button class="link-btn" id="impSwitch">改用「${IMPORT_TARGETS[kind.suggest].label}」</button></p>` : ''}
      ${r.warnings.map(w => `<p class="imp-warn">· ${escapeHtml(w)}</p>`).join('')}
      <details class="imp-more" ${r.warnings.length ? '' : 'open'}>
        <summary>正文预览（前 900 字）</summary>
        <pre class="imp-preview">${escapeHtml(preview)}${r.text.length > 900 ? '\n…' : ''}</pre>
      </details>
    </div>`;
}

function openImportDialog(targetMod) {
  const cfg = IMPORT_TARGETS[targetMod] || IMPORT_TARGETS.review;
  let current = null;

  showModal({
    title: `导入文档 · 自动提取正文`,
    body: `
      <div class="imp-drop" id="impDrop">
        <svg viewBox="0 0 24 24" width="26" height="26" aria-hidden="true">
          <path d="M12 16V4m0 0L7.5 8.5M12 4l4.5 4.5" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>
          <path d="M4 15v3.2c0 .9.7 1.6 1.6 1.6h12.8c.9 0 1.6-.7 1.6-1.6V15" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/>
        </svg>
        <p><b>把文件拖到这里</b>，或 <button class="link-btn" id="impPick">选择文件</button></p>
        <p class="imp-note">支持 .docx、.doc、.rtf、.pdf、.wps、.wpt、.odt、.txt、.md、.html｜单个文件 30 MB 以内｜正文在本机解析，不上传</p>
      </div>
      <input type="file" id="impFile" accept=".docx,.doc,.rtf,.pdf,.wps,.wpt,.odt,.txt,.md,.markdown,.htm,.html"
             style="position:absolute;left:-9999px;width:1px;height:1px;opacity:0">
      <div id="impBody"></div>`,
    footer: `<span id="impHint">文件解析在浏览器本地完成</span>
             <button class="btn-secondary hidden" id="impConfirm">填入${escapeHtml(cfg.label)}</button>`,
  });

  const drop = $('#impDrop');
  const input = $('#impFile');
  const body = $('#impBody');
  const confirm = $('#impConfirm');
  const hint = $('#impHint');

  const handle = async (file) => {
    drop.classList.remove('is-over');
    if (!file) return;
    body.innerHTML = `<p class="imp-loading">正在解析 ${escapeHtml(file.name)}…</p>`;
    confirm.classList.add('hidden');
    try {
      const r = await readDocumentFile(file);
      current = r;
      body.innerHTML = importResultHtml(r, cfg.mod);
      confirm.classList.remove('hidden');
      confirm.textContent = `填入${IMPORT_TARGETS[cfg.mod].label}`;
      hint.textContent = `已提取 ${r.chars.toLocaleString('en-US')} 字`;

      const sw = $('#impSwitch');
      if (sw) sw.addEventListener('click', () => {
        const to = r.docKind.suggest;
        closeModal();
        fillModuleText(to, r.text);
        toast(`已填入「${IMPORT_TARGETS[to].label}」：${r.chars.toLocaleString('en-US')} 字`);
      });
    } catch (err) {
      current = null;
      body.innerHTML = `<p class="imp-error">${escapeHtml(err.message || '解析失败')}</p>
        <p class="imp-note">也可以直接打开原文件，全选正文复制，粘贴到输入框——规则引擎对纯文本同样有效。</p>`;
      hint.textContent = '解析失败';
    }
  };

  drop.addEventListener('click', (e) => {
    if (e.target.closest('button')) return;
    input.click();
  });
  $('#impPick').addEventListener('click', (e) => { e.stopPropagation(); input.click(); });
  input.addEventListener('change', () => {
    const f = input.files && input.files[0];
    input.value = '';
    handle(f);
  });

  ['dragenter', 'dragover'].forEach(ev => drop.addEventListener(ev, (e) => {
    e.preventDefault(); e.stopPropagation(); drop.classList.add('is-over');
  }));
  ['dragleave', 'dragend'].forEach(ev => drop.addEventListener(ev, (e) => {
    e.preventDefault(); drop.classList.remove('is-over');
  }));
  drop.addEventListener('drop', (e) => {
    e.preventDefault();
    const f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
    handle(f);
  });

  confirm.addEventListener('click', () => {
    if (!current) return;
    const text = current.text;
    const label = IMPORT_TARGETS[cfg.mod].label;
    closeModal();
    if (!fillModuleText(cfg.mod, text)) { toast('没找到输入框'); return; }
    toast(`已填入${label}：${current.chars.toLocaleString('en-US')} 字${current.clauses ? ` · ${current.clauses} 个条款` : ''}`, 2600);
  });
}

/* ───────── 把文本框变成投放区 ───────── */

function bindDropImport(ta, mod) {
  if (!ta || ta.dataset.dropBound) return;
  ta.dataset.dropBound = '1';

  const over = (e) => { e.preventDefault(); e.stopPropagation(); ta.classList.add('is-dragover'); };
  const out = (e) => { e.preventDefault(); ta.classList.remove('is-dragover'); };

  ta.addEventListener('dragenter', over);
  ta.addEventListener('dragover', over);
  ta.addEventListener('dragleave', out);
  ta.addEventListener('drop', (e) => {
    out(e);
    const f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
    if (!f) return;
    // 拖动文件时直接解析并填入，不走对话框，少一步
    readDocumentFile(f).then(r => {
      ta.value = r.text;
      ta.dispatchEvent(new Event('input'));
      const tip = r.docKind.suggest && r.docKind.suggest !== mod
        ? `（像是${r.docKind.label}，可考虑用「${IMPORT_TARGETS[r.docKind.suggest].label}」）` : '';
      toast(`已导入 ${r.name}：${r.chars.toLocaleString('en-US')} 字${r.clauses ? ` · ${r.clauses} 个条款` : ''}${tip}`, 3200);
    }).catch(err => {
      toast(err.message || '解析失败', 3600);
    });
  });
}

/* ───────── 自绑定：两个模块各挂一个「导入文档」入口 ─────────
   放在这里而不是各自的 init 里，是为了让导入能力与具体模块解耦：
   哪个模块被重新实现，导入都不用跟着改。 */
document.addEventListener('DOMContentLoaded', () => {
  const pairs = [
    ['#btnImportDoc', '#contractText', 'review'],
    ['#btnCaseImport', '#caseText', 'case'],
  ];
  for (const [btnSel, taSel, mod] of pairs) {
    const btn = $(btnSel);
    const ta = $(taSel);
    if (btn && !btn.dataset.importBound) {
      btn.dataset.importBound = '1';
      btn.addEventListener('click', () => openImportDialog(mod));
    }
    if (ta) bindDropImport(ta, mod);
  }
});
