#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
律衡 · 标准条款 Word 批注修订版导出（本地侧车，零第三方依赖）

用法一（HTTP 侧车调用）：由 ocr_server.py 的 /api/docx/annotate 调用
    build_annotated_docx(title, contract_text, items, author) -> bytes

用法二（命令行）：
    python export_annotated_docx.py --in req.json --out out.docx
    req.json = {"title": "...", "contractText": "...", "author": "律师",
                "items": [{"clauseTitle": "...", "clauseContent": "...",
                           "comment": "...", "level": "medium",
                           "suggestion": "(可选) 建议替换文本"}]}

产物是真正的 .docx（Word 原生批注 + 修订），不含宏、不联网、不落临时文件。
"""

import argparse
import io
import json
import sys
import zipfile
from datetime import datetime, timezone

NS = (
    'xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
    'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
)

CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
<Override PartName="/word/comments.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.comments+xml"/>
<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>
</Types>"""

ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments" Target="comments.xml"/>
<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>
</Relationships>"""

STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles {ns}>
<w:docDefaults>
  <w:rPrDefault><w:rPr>
    <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:eastAsia="\u4eff\u5b8b_GB2312"/>
    <w:sz w:val="24"/><w:szCs w:val="24"/>
  </w:rPr></w:rPrDefault>
  <w:pPrDefault><w:pPr><w:spacing w:line="360" w:lineRule="auto"/></w:pPr></w:pPrDefault>
</w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>
<w:style w:type="paragraph" w:styleId="LvTitle"><w:name w:val="Lv Title"/><w:basedOn w:val="Normal"/>
  <w:pPr><w:jc w:val="center"/><w:spacing w:after="240"/></w:pPr>
  <w:rPr><w:rFonts w:eastAsia="\u9ed1\u4f53"/><w:b/><w:sz w:val="40"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="LvSub"><w:name w:val="Lv Sub"/><w:basedOn w:val="Normal"/>
  <w:pPr><w:jc w:val="center"/><w:spacing w:after="360"/></w:pPr>
  <w:rPr><w:color w:val="6B5B45"/><w:sz w:val="21"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="LvH2"><w:name w:val="Lv H2"/><w:basedOn w:val="Normal"/>
  <w:pPr><w:spacing w:before="240" w:after="120"/></w:pPr>
  <w:rPr><w:rFonts w:eastAsia="\u9ed1\u4f53"/><w:b/><w:sz w:val="28"/></w:rPr></w:style>
<w:style w:type="character" w:styleId="CommentReference"><w:name w:val="annotation reference"/><w:rPr><w:sz w:val="16"/></w:rPr></w:style>
</w:styles>"""

SETTINGS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings {ns}><w:zoom w:percent="100"/><w:defaultTabStop w:val="420"/></w:settings>"""


def esc(text):
    if text is None:
        return ""
    return (str(text).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace('"', "&quot;"))


def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def para(text, style=None, bold=False, color=None):
    ppr = '<w:pPr><w:pStyle w:val="%s"/></w:pPr>' % style if style else ""
    rpr = ""
    if bold or color:
        rpr = "<w:rPr>%s%s</w:rPr>" % ("<w:b/>" if bold else "",
                                       ('<w:color w:val="%s"/>' % color) if color else "")
    return '<w:p>%s<w:r>%s<w:t xml:space="preserve">%s</w:t></w:r></w:p>' % (ppr, rpr, esc(text))


def commented_para(text, comment_id, style=None):
    """带原生批注锚点的段落：commentRangeStart → 正文 → commentRangeEnd → 引用标记"""
    ppr = '<w:pPr><w:pStyle w:val="%s"/></w:pPr>' % style if style else ""
    return (
        '<w:p>%s'
        '<w:commentRangeStart w:id="%d"/>'
        '<w:r><w:t xml:space="preserve">%s</w:t></w:r>'
        '<w:commentRangeEnd w:id="%d"/>'
        '<w:r><w:rPr><w:rStyle w:val="CommentReference"/></w:rPr><w:commentReference w:id="%d"/></w:r>'
        "</w:p>"
    ) % (ppr, comment_id, esc(text), comment_id, comment_id)


def revision_para(insert_text, delete_text="", author="\u5f8b\u8861", date=None):
    """修订：先删除旧文本（w:del）再插入新文本（w:ins），Word 中显示为修订痕迹"""
    date = date or now_iso()
    parts = ['<w:p>']
    if delete_text:
        parts.append(
            '<w:del w:id="%d" w:author="%s" w:date="%s"><w:r><w:delText xml:space="preserve">%s</w:delText></w:r></w:del>'
            % (_next_id(), esc(author), date, esc(delete_text)))
    if insert_text:
        parts.append(
            '<w:ins w:id="%d" w:author="%s" w:date="%s"><w:r><w:rPr><w:color w:val="A3231F"/></w:rPr>'
            '<w:t xml:space="preserve">%s</w:t></w:r></w:ins>'
            % (_next_id(), esc(author), date, esc(insert_text)))
    parts.append("</w:p>")
    return "".join(parts)


_COUNTER = [1000]


def _next_id():
    _COUNTER[0] += 1
    return _COUNTER[0]


def comment_xml(comment_id, author, text, date=None):
    date = date or now_iso()
    lines = str(text or "").split("\n")
    body = "".join('<w:p><w:r><w:t xml:space="preserve">%s</w:t></w:r></w:p>' % esc(line) for line in lines)
    return ('<w:comment w:id="%d" w:author="%s" w:initials="LV" w:date="%s">%s</w:comment>'
            % (comment_id, esc(author), date, body))


LEVEL_LABEL = {"high": "\u9ad8\u98ce\u9669", "medium": "\u4e2d\u98ce\u9669", "low": "\u4f4e\u98ce\u9669"}


def _keywords(text):
    """从条款标题/正文里抽取可用于正文匹配的关键词（≥2 字）"""
    text = (text or "").strip()
    if not text:
        return []
    keys = [text]
    for sep in ["\uff08", "\uff09", "(", ")", "\u3001", "\uff0c", ",", "\u4e0e", "\u548c", "\u53ca", "\uff1a", ":", " "]:
        text = text.replace(sep, "|")
    for seg in text.split("|"):
        seg = seg.strip()
        if len(seg) >= 2:
            keys.append(seg)
    for n in (6, 4):
        if len(text) >= n:
            keys.append(text[:n])
    seen = []
    for k in keys:
        if k not in seen:
            seen.append(k)
    return seen


def _line_matches(line, item):
    title = (item.get("clauseTitle") or "").strip()
    if title and title in line:
        return True
    for kw in _keywords(title):
        if len(kw) >= 2 and kw in line:
            return True
    body = (item.get("clauseContent") or "").strip()
    for kw in _keywords(body)[:4]:
        if len(kw) >= 4 and kw in line:
            return True
    return False


def build_annotated_docx(title, contract_text, items, author="\u5f8b\u8861\u5ba1\u67e5\u5f15\u64ce"):
    """生成带原生批注与修订的 .docx 字节流"""
    items = items or []
    body = []
    body.append(para(title or "\u5408\u540c\u6761\u6b3e\u5ba1\u67e5\u610f\u89c1\uff08\u6279\u6ce8\u4fee\u8ba2\u7248\uff09", style="LvTitle"))
    body.append(para("\u5ba1\u67e5\u65e5\u671f\uff1a%s\u3000\u3000\u5ba1\u67e5\u4eba\uff1a%s\u3000\u3000\u5171 %d \u6761\u5ba1\u67e5\u610f\u89c1"
                     % (datetime.now().strftime("%Y-%m-%d"), author, len(items)), style="LvSub"))

    body.append(para("\u4e00\u3001\u5408\u540c\u6b63\u6587\u53ca\u6279\u6ce8", style="LvH2"))
    comments = []
    cid = 0
    matched = set()
    if contract_text and contract_text.strip():
        for line in contract_text.split("\n"):
            line = line.rstrip()
            if not line:
                body.append("<w:p/>")
                continue
            hit = None
            for idx_it, it in enumerate(items):
                if idx_it in matched:
                    continue
                if _line_matches(line, it):
                    hit = it
                    matched.add(idx_it)
                    break
            if hit is None:
                body.append(para(line))
                continue
            cid += 1
            level = LEVEL_LABEL.get(str(hit.get("level") or "medium").lower(), "\u4e2d\u98ce\u9669")
            note = "\u3010%s\u3011%s" % (level, hit.get("comment") or "")
            suggestion = (hit.get("suggestion") or "").strip()
            if suggestion:
                note += "\n\u5efa\u8bae\u4fee\u6539\u4e3a\uff1a" + suggestion
            comments.append(comment_xml(cid, author, note))
            body.append(commented_para(line, cid))
            if suggestion:
                body.append(revision_para("", suggestion, author=author))
    else:
        body.append(para("\uff08\u672a\u63d0\u4f9b\u5408\u540c\u6b63\u6587\uff0c\u4ee5\u4e0b\u4e3a\u6761\u6b3e\u6e05\u5355\uff09"))

    rest = [it for i, it in enumerate(items) if i not in matched]
    if rest:
        body.append(para("\u9644\u3001\u672a\u5728\u5408\u540c\u6b63\u6587\u4e2d\u5b9a\u4f4d\u5230\u7684\u5ba1\u67e5\u610f\u89c1", style="LvH2"))
        body.append(para("\u4e0b\u5217\u6761\u6b3e\u672a\u5728\u6b63\u6587\u5339\u914d\u5230\u5bf9\u5e94\u6807\u9898\uff0c\u6b64\u5904\u9010\u6761\u7ed9\u51fa\u6279\u6ce8\u4e0e\u4fee\u8ba2\u5efa\u8bae\uff0c\u8bf7\u5bf9\u7167\u5408\u540c\u5b9e\u9645\u6761\u6b3e\u5b9a\u4f4d\u3002", style="LvSub"))
        for it in rest:
            cid += 1
            level = LEVEL_LABEL.get(str(it.get("level") or "medium").lower(), "\u4e2d\u98ce\u9669")
            note = "\u3010%s\u3011%s" % (level, it.get("comment") or "")
            suggestion = (it.get("suggestion") or "").strip()
            if suggestion:
                note += "\n\u5efa\u8bae\u4fee\u6539\u4e3a\uff1a" + suggestion
            comments.append(comment_xml(cid, author, note))
            body.append(commented_para("%s\uff1a%s" % (it.get("clauseTitle") or "\u5ba1\u67e5\u610f\u89c1", (it.get("clauseContent") or it.get("comment") or "")[:120]), cid))

    body.append(para("\u4e8c\u3001\u5ba1\u67e5\u610f\u89c1\u6e05\u5355", style="LvH2"))
    for idx, it in enumerate(items, 1):
        level = LEVEL_LABEL.get(str(it.get("level") or "medium").lower(), "\u4e2d\u98ce\u9669")
        body.append(para("%d. %s\uff08%s\uff09" % (idx, it.get("clauseTitle") or "\u672a\u547d\u540d\u6761\u6b3e", level), bold=True))
        body.append(para("\u98ce\u9669\u8bf4\u660e\uff1a" + (it.get("comment") or "")))
        if (it.get("suggestion") or "").strip():
            body.append(para("\u4fee\u6539\u5efa\u8bae\uff1a" + it["suggestion"], color="A3231F"))
        if (it.get("basis") or "").strip():
            body.append(para("\u4f9d\u636e\uff1a" + it["basis"], color="6B5B45"))

    body.append(para(""))
    body.append(para("\u4e09\u3001\u58f0\u660e", style="LvH2"))
    body.append(para("\u672c\u610f\u89c1\u7531\u5f8b\u8861\u5408\u540c\u5ba1\u67e5\u5f15\u64ce\u81ea\u52a8\u751f\u6210\uff0c\u4ec5\u4f9b\u5185\u90e8\u53c2\u8003\uff0c\u4e0d\u6784\u6210\u6b63\u5f0f\u6cd5\u5f8b\u610f\u89c1\u3002\u5b9a\u7a3f\u524d\u8bf7\u7531\u627f\u529e\u5f8b\u5e08\u590d\u6838\u3002"))

    document = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
        '<w:document %s><w:body>%s<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>'
        '<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="851" w:footer="992" w:gutter="0"/>'
        "</w:sectPr></w:body></w:document>"
    ) % (NS, "".join(body))

    comments_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
        "<w:comments %s>%s</w:comments>"
    ) % (NS, "".join(comments) if comments else "")

    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("[Content_Types].xml", CONTENT_TYPES)
        z.writestr("_rels/.rels", ROOT_RELS)
        z.writestr("word/document.xml", document)
        z.writestr("word/_rels/document.xml.rels", DOC_RELS)
        z.writestr("word/styles.xml", STYLES % {"ns": NS})
        z.writestr("word/settings.xml", SETTINGS % {"ns": NS})
        z.writestr("word/comments.xml", comments_xml)
    return buf.getvalue()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--in", dest="infile", required=True, help="JSON 请求文件")
    ap.add_argument("--out", dest="outfile", required=True, help="输出 .docx 路径")
    args = ap.parse_args()
    with io.open(args.infile, "r", encoding="utf-8") as f:
        req = json.load(f)
    data = build_annotated_docx(
        req.get("title") or "\u5408\u540c\u6761\u6b3e\u5ba1\u67e5\u610f\u89c1",
        req.get("contractText") or "",
        req.get("items") or [],
        req.get("author") or "\u5f8b\u8861\u5ba1\u67e5\u5f15\u64ce",
    )
    with io.open(args.outfile, "wb") as f:
        f.write(data)
    sys.stdout.write(json.dumps({"ok": True, "bytes": len(data), "comments": len(req.get("items") or [])}, ensure_ascii=False))


if __name__ == "__main__":
    main()
