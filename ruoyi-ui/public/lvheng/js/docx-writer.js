/* 律衡 · 真 Word 修订稿生成器（浏览器 / Node 通用）
 *
 * 生成标准 .docx（OOXML，ZIP 包），用 <w:ins> / <w:del> 表达修订痕迹，
 * 不是把 HTML 改个 .doc 后缀。合同正文只在浏览器内存里处理，不上传。
 *
 * 浏览器：window.LvDocx.buildRevisionDocx(payload) -> Blob
 * Node  ：require('./docx-writer.js').buildRevisionDocx(payload) -> Blob
 *
 * payload = {
 *   title: '合同审查修订稿',
 *   text: 合同全文,
 *   author: '律衡 AI 审查',
 *   findings: [{ name, clauseLabel, level, excerpt, advice, why }]
 * }
 */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.LvDocx = factory();
  }
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var LEVEL_TEXT = { high: '高危', mid: '中危', low: '提示' };

  /* ───────── ZIP（store，无压缩） ───────── */
  var CRC_TABLE = (function () {
    var t = new Uint32Array(256);
    for (var n = 0; n < 256; n++) {
      var c = n;
      for (var k = 0; k < 8; k++) c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
      t[n] = c >>> 0;
    }
    return t;
  })();

  function crc32(bytes) {
    var c = 0xFFFFFFFF;
    for (var i = 0; i < bytes.length; i++) c = CRC_TABLE[(c ^ bytes[i]) & 0xFF] ^ (c >>> 8);
    return (c ^ 0xFFFFFFFF) >>> 0;
  }

  function utf8(s) {
    if (typeof TextEncoder !== 'undefined') return new TextEncoder().encode(s);
    var b = unescape(encodeURIComponent(s));
    var out = new Uint8Array(b.length);
    for (var i = 0; i < b.length; i++) out[i] = b.charCodeAt(i);
    return out;
  }

  function zip(files, mime) {
    var chunks = [];
    var central = [];
    var offset = 0;
    var now = new Date();
    var dosTime = ((now.getHours() << 11) | (now.getMinutes() << 5) | (now.getSeconds() >> 1)) & 0xFFFF;
    var dosDate = (((now.getFullYear() - 1980) << 9) | ((now.getMonth() + 1) << 5) | now.getDate()) & 0xFFFF;

    files.forEach(function (f) {
      var name = utf8(f.name);
      var data = typeof f.data === 'string' ? utf8(f.data) : f.data;
      var crc = crc32(data);
      var lh = new Uint8Array(30 + name.length);
      var dv = new DataView(lh.buffer);
      dv.setUint32(0, 0x04034B50, true);
      dv.setUint16(4, 20, true);
      dv.setUint16(6, 0x0800, true);   // UTF-8 文件名
      dv.setUint16(8, 0, true);        // store
      dv.setUint16(10, dosTime, true);
      dv.setUint16(12, dosDate, true);
      dv.setUint32(14, crc, true);
      dv.setUint32(18, data.length, true);
      dv.setUint32(22, data.length, true);
      dv.setUint16(26, name.length, true);
      dv.setUint16(28, 0, true);
      lh.set(name, 30);
      chunks.push(lh, data);
      central.push({ name: name, crc: crc, size: data.length, offset: offset });
      offset += lh.length + data.length;
    });

    var cdStart = offset;
    var cdSize = 0;
    central.forEach(function (c) {
      var ch = new Uint8Array(46 + c.name.length);
      var dv = new DataView(ch.buffer);
      dv.setUint32(0, 0x02014B50, true);
      dv.setUint16(4, 20, true);
      dv.setUint16(6, 20, true);
      dv.setUint16(8, 0x0800, true);
      dv.setUint16(10, 0, true);
      dv.setUint16(12, dosTime, true);
      dv.setUint16(14, dosDate, true);
      dv.setUint32(16, c.crc, true);
      dv.setUint32(20, c.size, true);
      dv.setUint32(24, c.size, true);
      dv.setUint16(28, c.name.length, true);
      dv.setUint16(30, 0, true);
      dv.setUint16(32, 0, true);
      dv.setUint16(34, 0, true);
      dv.setUint16(36, 0, true);
      dv.setUint32(38, 0, true);
      dv.setUint32(42, c.offset, true);
      ch.set(c.name, 46);
      chunks.push(ch);
      cdSize += ch.length;
    });

    var eocd = new Uint8Array(22);
    var ev = new DataView(eocd.buffer);
    ev.setUint32(0, 0x06054B50, true);
    ev.setUint16(8, central.length, true);
    ev.setUint16(10, central.length, true);
    ev.setUint32(12, cdSize, true);
    ev.setUint32(16, cdStart, true);
    chunks.push(eocd);

    return new Blob(chunks, { type: mime || 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' });
  }

  /* ───────── WordprocessingML ───────── */
  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&apos;');
  }

  function rPr(opts) {
    opts = opts || {};
    var x = '<w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:eastAsia="宋体"/>';
    if (opts.bold) x += '<w:b/>';
    if (opts.color) x += '<w:color w:val="' + opts.color + '"/>';
    if (opts.underline) x += '<w:u w:val="single"/>';
    if (opts.strike) x += '<w:strike/>';
    if (opts.size) x += '<w:sz w:val="' + opts.size + '"/><w:szCs w:val="' + opts.size + '"/>';
    return x + '</w:rPr>';
  }

  function run(text, opts) {
    return '<w:r>' + rPr(opts) + '<w:t xml:space="preserve">' + esc(text) + '</w:t></w:r>';
  }

  function ins(text, author, date, id) {
    return '<w:ins w:id="' + id + '" w:author="' + esc(author) + '" w:date="' + date + '">' +
      '<w:r>' + rPr({ color: '1F6FEB', underline: true }) +
      '<w:t xml:space="preserve">' + esc(text) + '</w:t></w:r></w:ins>';
  }

  function del(text, author, date, id) {
    return '<w:del w:id="' + id + '" w:author="' + esc(author) + '" w:date="' + date + '">' +
      '<w:r>' + rPr({ color: 'C00000', strike: true }) +
      '<w:delText xml:space="preserve">' + esc(text) + '</w:delText></w:r></w:del>';
  }

  function para(content, opts) {
    opts = opts || {};
    var pPr = '<w:pPr><w:spacing w:before="' + (opts.before || 0) + '" w:after="' + (opts.after == null ? 120 : opts.after) +
      '" w:line="360" w:lineRule="auto"/>';
    if (opts.align) pPr += '<w:jc w:val="' + opts.align + '"/>';
    pPr += '</w:pPr>';
    return '<w:p>' + pPr + content + '</w:p>';
  }

  function heading(text, level) {
    var size = level === 1 ? 30 : 26;
    return para(run(text, { bold: true, size: size, color: '1F3864' }), { before: 240, after: 120 });
  }

  function adviceOf(f) {
    var s = String(f.advice == null ? '' : f.advice).replace(/\s+/g, ' ').trim();
    return s || '【请人工复核该条】';
  }

  function excerptOf(f) {
    return String(f.excerpt == null ? '' : f.excerpt).replace(/\r/g, '').trim();
  }

  function buildDocumentXml(payload) {
    payload = payload || {};
    var author = payload.author || 'LawinJ';
    var date = (payload.date || new Date().toISOString()).replace(/\.\d+Z$/, 'Z');
    var findings = Array.isArray(payload.findings) ? payload.findings : [];
    var text = String(payload.text == null ? '' : payload.text).replace(/\r\n?/g, '\n');
    var nextId = 100;

    var used = findings.map(function () { return false; });
    var body = [];

    body.push(para(run(payload.title || '合同审查修订稿', { bold: true, size: 36, color: '1F3864' }), { align: 'center', after: 80 }));
    body.push(para(run('LawinJ · 合同审查 · 真实修订痕迹（w:ins / w:del）', { color: '666666', size: 20 }), { align: 'center', after: 240 }));
    body.push(para(run('说明：蓝色下划线为建议新增，红色删除线为建议删除；Word「审阅 → 修订」中可逐条接受或拒绝。修订共 ' +
      findings.length + ' 条，由规则引擎生成，最终以律师判断为准。', { size: 21, color: '555555' }), { after: 240 }));

    body.push(heading('一、修订稿正文', 1));
    var lines = text.split('\n');
    if (!text.trim()) {
      body.push(para(run('（未提供合同正文，以下仅列修改清单。）', { color: '888888' })));
    } else {
      lines.forEach(function (line) {
        if (!line.trim()) { body.push(para('', { after: 60 })); return; }
        var rest = line;
        var pieces = '';
        var guard = 0;
        while (guard++ < 80) {
          var hit = -1;
          var hitIdx = -1;
          var hitLen = 0;
          for (var i = 0; i < findings.length; i++) {
            if (used[i]) continue;
            var ex = excerptOf(findings[i]);
            if (ex.length < 4 || ex.indexOf('\n') >= 0) continue;
            var p = rest.indexOf(ex);
            if (p >= 0) { hit = i; hitIdx = p; hitLen = ex.length; break; }
          }
          if (hit < 0) break;
          used[hit] = true;
          pieces += run(rest.slice(0, hitIdx));
          pieces += del(rest.slice(hitIdx, hitIdx + hitLen), author, date, nextId++);
          pieces += ins(adviceOf(findings[hit]), author, date, nextId++);
          rest = rest.slice(hitIdx + hitLen);
        }
        pieces += run(rest);
        body.push(para(pieces));
      });
    }

    body.push(heading('二、修改清单（共 ' + findings.length + ' 条）', 1));
    if (!findings.length) {
      body.push(para(run('规则引擎未命中风险点。', { color: '888888' })));
    }
    findings.forEach(function (f, i) {
      var lv = LEVEL_TEXT[f.level] || '提示';
      var label = String(f.clauseLabel || '全文');
      var name = String(f.name || '审查建议');
      body.push(para(run((i + 1) + '. 【' + lv + '】' + label + ' · ' + name, { bold: true, size: 24 }), { before: 160, after: 60 }));
      var origin = excerptOf(f);
      var change = '';
      change += del(origin || '（本条原文未在正文中定位）', author, date, nextId++);
      change += run('  →  ', { color: '888888' });
      change += ins(adviceOf(f), author, date, nextId++);
      body.push(para(change));
      if (f.why) body.push(para(run('理由：' + String(f.why), { size: 21, color: '666666' }), { after: 80 }));
    });

    body.push(para(run('本文件由 LawinJ 生成，修订痕迹可被 Word 识别；导出后请人工复核再对外发送。', { size: 19, color: '999999' }), { before: 360 }));

    return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" ' +
      'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">' +
      '<w:body>' + body.join('') +
      '<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>' +
      '<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="851" w:footer="992" w:gutter="0"/>' +
      '</w:sectPr></w:body></w:document>';
  }

  function buildRevisionDocx(payload) {
    var docXml = buildDocumentXml(payload);
    var title = esc((payload && payload.title) || '合同审查修订稿');
    var now = (payload && payload.date) || new Date().toISOString();

    var contentTypes = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
      '<Default Extension="xml" ContentType="application/xml"/>' +
      '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>' +
      '<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>' +
      '<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>' +
      '<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>' +
      '</Types>';

    var rootRels = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>' +
      '<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>' +
      '</Relationships>';

    var docRels = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>' +
      '<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>' +
      '</Relationships>';

    var styles = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">' +
      '<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:eastAsia="宋体"/>' +
      '<w:sz w:val="24"/><w:szCs w:val="24"/></w:rPr></w:rPrDefault>' +
      '<w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="360" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>' +
      '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>' +
      '</w:styles>';

    var settings = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">' +
      '<w:trackRevisions/><w:defaultTabStop w:val="420"/></w:settings>';

    var core = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" ' +
      'xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" ' +
      'xmlns:dcmitype="http://purl.org/dc/dcmitype/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">' +
      '<dc:title>' + title + '</dc:title><dc:creator>LawinJ</dc:creator><cp:lastModifiedBy>LawinJ</cp:lastModifiedBy>' +
      '<dcterms:created xsi:type="dcterms:W3CDTF">' + now + '</dcterms:created>' +
      '<dcterms:modified xsi:type="dcterms:W3CDTF">' + now + '</dcterms:modified>' +
      '</cp:coreProperties>';

    return zip([
      { name: '[Content_Types].xml', data: contentTypes },
      { name: '_rels/.rels', data: rootRels },
      { name: 'docProps/core.xml', data: core },
      { name: 'word/document.xml', data: docXml },
      { name: 'word/_rels/document.xml.rels', data: docRels },
      { name: 'word/styles.xml', data: styles },
      { name: 'word/settings.xml', data: settings }
    ]);
  }

  return {
    buildRevisionDocx: buildRevisionDocx,
    buildDocumentXml: buildDocumentXml
  };
});
