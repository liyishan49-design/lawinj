#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""律衡 LawDesk · OCR 侧车（PyMuPDF + RapidOCR）

为什么是独立进程：
    RapidOCR 依赖 onnxruntime + opencv（约 200MB），塞进 Spring Boot 的 jar 里既打不快也
    不好降级；拆成只监听 127.0.0.1 的小 HTTP 服务，后端用 HttpClient 调它，坏了也不影响主流程。

接口（全部只允许本机回环）：
    GET  /health                  → {"ok":true,"ocr":true,"pymupdf":"1.24.14",...}
    POST /api/ocr/pdf             → 逐页文字 + 词框（先取文字层，扫不出再上 OCR）
    POST /api/ocr/image           → 单图 OCR
    POST /api/pdf/split           → 逐页渲染 PNG 落盘，返回路径（案卷预览用）
    POST /shutdown                → 优雅退出（仅 127.0.0.1）

请求体：`application/octet-stream` 直传文件字节（后端这样调用最省事），
也兼容 `multipart/form-data`（浏览器/curl -F 调试用）。
查询参数：dpi=150、mode=auto|text|ocr、maxPages=100、minChars=30。

启动：python ocr_server.py --port 18083 --data-dir <app>\\data\\ocr
"""

import argparse
import io
import json
import os
import re
import signal
import sys
import threading
import time
import traceback
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

VERSION = "1.0.0"
DEFAULT_PORT = 18083

# ---------------------------------------------------------------------------
# 依赖目录注入（必须放在任何第三方 import 之前）
# 随包的 Python 是嵌入式发行版：它旁边的 python312._pth 一旦存在，解释器会忽略
# PYTHONPATH、也不执行 site，所以「用环境变量塞 sys.path」这条路在打包环境里不通。
# 这里自己按 __file__ 找 site 目录并插到 sys.path 最前面。
# ---------------------------------------------------------------------------
SITE_DIR = None


def _bootstrap_site():
    here = os.path.dirname(os.path.abspath(__file__))
    # 嵌入式发行版带 python312._pth 时，解释器不会把脚本目录放进 sys.path，
    # 这里显式补上，保证同目录的 export_annotated_docx 等本地模块可被 import。
    if here not in sys.path:
        sys.path.insert(0, here)
    cands = []
    env = os.environ.get("LVHENG_OCR_SITE")
    if env:
        cands.append(env)
    cands += [
        os.path.join(here, "site"),
        os.path.join(os.path.dirname(os.path.dirname(here)), "build", "out", "sidecar", "site"),
    ]
    for c in cands:
        if c and os.path.isdir(os.path.join(c, "rapidocr_onnxruntime")):
            if c not in sys.path:
                sys.path.insert(0, c)
            return c
    return None


SITE_DIR = _bootstrap_site()

_ocr_engine = None
_ocr_lock = threading.Lock()
_ocr_error = None
_pymupdf_version = None


def log(msg):
    sys.stdout.write("[%s] %s\n" % (time.strftime("%H:%M:%S"), msg))
    sys.stdout.flush()


def load_pymupdf():
    global _pymupdf_version
    import fitz  # PyMuPDF
    if _pymupdf_version is None:
        _pymupdf_version = getattr(fitz, "__doc__", "") and getattr(fitz, "version", None)
        try:
            _pymupdf_version = fitz.VersionBind
        except Exception:
            _pymupdf_version = "unknown"
    return fitz


def get_ocr():
    """懒加载：健康检查要能在模型还没加载时先返回，避免启动脚本死等。"""
    global _ocr_engine, _ocr_error
    if _ocr_engine is not None:
        return _ocr_engine
    with _ocr_lock:
        if _ocr_engine is not None:
            return _ocr_engine
        try:
            from rapidocr_onnxruntime import RapidOCR
            t0 = time.time()
            _ocr_engine = RapidOCR()
            _ocr_error = None
            log("RapidOCR 已加载，用时 %.1fs" % (time.time() - t0))
        except Exception as exc:  # pragma: no cover - 环境相关
            _ocr_error = "%s: %s" % (type(exc).__name__, exc)
            log("RapidOCR 加载失败：%s" % _ocr_error)
            raise
    return _ocr_engine


def ocr_image_bytes(data, min_score=0.0):
    engine = get_ocr()
    result, _elapse = engine(data)
    words = []
    for item in result or []:
        try:
            box, text, score = item[0], item[1], item[2]
        except Exception:
            continue
        if not text:
            continue
        if score is not None and score < min_score:
            continue
        xs = [p[0] for p in box] or [0]
        ys = [p[1] for p in box] or [0]
        words.append({
            "text": text,
            "score": round(float(score), 4) if score is not None else None,
            "box": [round(min(xs), 1), round(min(ys), 1), round(max(xs), 1), round(max(ys), 1)],
        })
    text = "\n".join(w["text"] for w in words)
    return text, words


def parse_pdf(data, dpi=150, mode="auto", max_pages=100, min_chars=30):
    fitz = load_pymupdf()
    doc = fitz.open(stream=data, filetype="pdf")
    pages = []
    try:
        total = doc.page_count
        limit = min(total, max_pages)
        for idx in range(limit):
            page = doc.load_page(idx)
            rect = page.rect
            text = ""
            words = []
            used_ocr = False
            if mode in ("auto", "text"):
                try:
                    text = page.get_text("text") or ""
                except Exception:
                    text = ""
            if mode == "ocr" or len(re.sub(r"\s+", "", text)) < min_chars:
                used_ocr = True
                zoom = float(dpi) / 72.0
                pix = page.get_pixmap(matrix=fitz.Matrix(zoom, zoom), alpha=False)
                text, words = ocr_image_bytes(pix.tobytes("png"))
            pages.append({
                "pageNo": idx + 1,
                "width": round(rect.width, 1),
                "height": round(rect.height, 1),
                "ocr": used_ocr,
                "text": text.strip(),
                "words": words,
            })
        return {
            "ok": True,
            "pageCount": total,
            "parsedPages": len(pages),
            "truncated": total > limit,
            "pages": pages,
        }
    finally:
        doc.close()


def split_pdf(data, out_dir, dpi=150, max_pages=100):
    fitz = load_pymupdf()
    os.makedirs(out_dir, exist_ok=True)
    doc = fitz.open(stream=data, filetype="pdf")
    try:
        zoom = float(dpi) / 72.0
        total = doc.page_count
        limit = min(total, max_pages)
        pages = []
        for idx in range(limit):
            page = doc.load_page(idx)
            pix = page.get_pixmap(matrix=fitz.Matrix(zoom, zoom), alpha=False)
            name = "%s-p%03d.png" % (uuid.uuid4().hex[:12], idx + 1)
            path = os.path.join(out_dir, name)
            pix.save(path)
            pages.append({
                "pageNo": idx + 1,
                "path": path,
                "width": pix.width,
                "height": pix.height,
            })
        return {"ok": True, "pageCount": total, "pages": pages}
    finally:
        doc.close()


def _extract_file(body, content_type):
    """直传字节优先；否则按 multipart 粗略切出第一个文件段。

    注意 body 一定是 bytes：早期版本这里写了 `if "/" not in body`（str 探测 bytes），
    结果每个 octet-stream 请求都在服务端抛 TypeError，前端只会看到 500。
    """
    ctype = (content_type or "").lower()
    if "multipart/form-data" not in ctype:
        return body
    m = re.search(r"boundary=([^;]+)", content_type or "", re.I)
    if not m:
        return body
    boundary = m.group(1).strip().strip('"').encode("ascii", "ignore")
    parts = body.split(b"--" + boundary)
    for part in parts:
        if b"\r\n\r\n" not in part:
            continue
        head, _, payload = part.partition(b"\r\n\r\n")
        if b"filename=" not in head:
            continue
        return payload.rstrip(b"\r\n-")
    return body


class Handler(BaseHTTPRequestHandler):
    server_version = "LawDeskOCR/" + VERSION
    protocol_version = "HTTP/1.1"

    def _send(self, code, payload, ctype="application/json; charset=utf-8"):
        if not isinstance(payload, (bytes, bytearray)):
            payload = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(payload)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        try:
            self.wfile.write(payload)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _read_body(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return b""
        chunks = []
        remain = length
        while remain > 0:
            buf = self.rfile.read(min(remain, 1 << 20))
            if not buf:
                break
            chunks.append(buf)
            remain -= len(buf)
        return b"".join(chunks)

    def log_message(self, fmt, *args):
        sys.stdout.write("[%s] %s %s\n" % (time.strftime("%H:%M:%S"), self.address_string(), fmt % args))
        sys.stdout.flush()

    # ---------- routes ----------
    def do_GET(self):
        path = urlparse(self.path).path
        if path in ("/health", "/", "/api/health"):
            ocr_ok = _ocr_engine is not None
            return self._send(200, {
                "ok": True,
                "service": "lawdesk-ocr",
                "version": VERSION,
                "pid": os.getpid(),
                "port": self.server.server_address[1],
                "ocr": ocr_ok,
                "ocrError": _ocr_error,
                "pymupdf": _pymupdf_version,
                "site": SITE_DIR,
                "startedAt": self.server.started_at,
            })
        return self._send(404, {"ok": False, "msg": "not found"})

    def do_POST(self):
        parsed = urlparse(self.path)
        path = parsed.path
        qs = parse_qs(parsed.query)
        try:
            if path == "/shutdown":
                if self.client_address[0] not in ("127.0.0.1", "::1"):
                    return self._send(403, {"ok": False, "msg": "local only"})
                self._send(200, {"ok": True, "msg": "shutting down"})
                threading.Thread(target=self.server.shutdown, daemon=True).start()
                return
            body = self._read_body()
            if not body:
                return self._send(400, {"ok": False, "msg": "empty body"})

            # 标准条款 Word 批注修订版：入参是 JSON（不是文件字节），必须在 _extract_file 之前处理
            if path == "/api/docx/annotate":
                try:
                    req = json.loads(body.decode("utf-8", "ignore") or "{}")
                except ValueError as exc:
                    return self._send(400, {"ok": False, "msg": "invalid json: %s" % exc})
                import export_annotated_docx as _annotator
                t0 = time.time()
                docx = _annotator.build_annotated_docx(
                    req.get("title"),
                    req.get("contractText") or "",
                    req.get("items") or [],
                    req.get("author") or "\u5f8b\u8861\u5ba1\u67e5\u5f15\u64ce",
                )
                log("生成批注版 Word：%d 字节，%d 条意见，%dms"
                    % (len(docx), len(req.get("items") or []), int((time.time() - t0) * 1000)))
                return self._send(
                    200,
                    docx,
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                )

            data = _extract_file(body, self.headers.get("Content-Type"))

            if path == "/api/ocr/pdf":
                dpi = int(qs.get("dpi", ["150"])[0])
                mode = qs.get("mode", ["auto"])[0]
                max_pages = int(qs.get("maxPages", ["100"])[0])
                min_chars = int(qs.get("minChars", ["30"])[0])
                t0 = time.time()
                res = parse_pdf(data, dpi=dpi, mode=mode, max_pages=max_pages, min_chars=min_chars)
                res["elapsedMs"] = int((time.time() - t0) * 1000)
                return self._send(200, res)

            if path == "/api/ocr/image":
                t0 = time.time()
                text, words = ocr_image_bytes(data)
                return self._send(200, {
                    "ok": True, "text": text, "words": words,
                    "elapsedMs": int((time.time() - t0) * 1000),
                })

            if path == "/api/pdf/split":
                dpi = int(qs.get("dpi", ["150"])[0])
                max_pages = int(qs.get("maxPages", ["100"])[0])
                out_dir = os.path.join(self.server.data_dir, "pages")
                res = split_pdf(data, out_dir, dpi=dpi, max_pages=max_pages)
                return self._send(200, res)

            return self._send(404, {"ok": False, "msg": "not found"})
        except Exception as exc:
            detail = traceback.format_exc(limit=4)
            log("处理 %s 失败：%s" % (path, exc))
            return self._send(500, {
                "ok": False,
                "msg": "%s: %s" % (type(exc).__name__, exc),
                "detail": detail if os.environ.get("LVHENG_OCR_DEBUG") else None,
            })


def main(argv=None):
    ap = argparse.ArgumentParser(description="LawDesk OCR sidecar")
    ap.add_argument("--port", type=int, default=int(os.environ.get("LVHENG_OCR_PORT") or DEFAULT_PORT))
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--data-dir", default=os.environ.get("LVHENG_OCR_DATA") or os.path.join(os.getcwd(), "data", "ocr"))
    ap.add_argument("--warmup", action="store_true", help="启动时预加载 OCR 模型")
    args = ap.parse_args(argv)

    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass

    load_pymupdf()
    os.makedirs(args.data_dir, exist_ok=True)

    httpd = ThreadingHTTPServer((args.host, args.port), Handler)
    httpd.data_dir = args.data_dir
    httpd.started_at = time.strftime("%Y-%m-%dT%H:%M:%S")
    httpd.daemon_threads = True

    def _term(signum, frame):
        log("收到信号 %s，准备退出" % signum)
        threading.Thread(target=httpd.shutdown, daemon=True).start()

    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            signal.signal(sig, _term)
        except Exception:
            pass

    log("LawDesk OCR 侧车 v%s 监听 http://%s:%d（数据目录 %s）" % (VERSION, args.host, args.port, args.data_dir))
    if args.warmup:
        try:
            get_ocr()
        except Exception:
            pass
    try:
        httpd.serve_forever(poll_interval=0.5)
    finally:
        httpd.server_close()
        log("已退出")


if __name__ == "__main__":
    main()
