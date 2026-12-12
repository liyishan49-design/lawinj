#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""律衡 LawDesk · 静态服务（纯标准库）

对外只监听一个端口（部署时是 8080）：托管前端 dist，并把 `/prod-api/*`、
`/dev-api/*` 和 `/health` 转到只绑在本机回环地址上的后端。
Vue 页面走 `/lv/...`，接口走 `/prod-api/lv/...`，两边不会抢同一条路径。

用法：
  python tools/serve-dist.py [--port 8080] [--backend http://127.0.0.1:18080]

要点：
  · SPA 回退：路径不存在时返回 index.html（Vue history 路由需要）
  · 代理：/prod-api/lv/law/stats → http://127.0.0.1:18080/lv/law/stats
  · 原样转发 Authorization / Content-Type / Accept，透传状态码与响应体
  · 静态资源带 Cache-Control（index.html 强制 no-cache，避免改版后浏览器用旧壳）
"""
import argparse
import http.server
import os
import posixpath
import socket
import sys
import urllib.error
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
# 默认托管仓库里的构建产物。部署脚本把运行副本放在状态目录时设置 LVHENG_DIST。
DIST = os.environ.get('LVHENG_DIST') or os.path.join(ROOT, 'ruoyi-ui', 'dist')
if not os.path.isabs(DIST):
    DIST = os.path.abspath(DIST)

MIME = {
    '.html': 'text/html; charset=utf-8',
    '.js': 'application/javascript; charset=utf-8',
    '.css': 'text/css; charset=utf-8',
    '.json': 'application/json; charset=utf-8',
    '.svg': 'image/svg+xml',
    '.png': 'image/png',
    '.jpg': 'image/jpeg',
    '.jpeg': 'image/jpeg',
    '.gif': 'image/gif',
    '.ico': 'image/x-icon',
    '.woff': 'font/woff',
    '.woff2': 'font/woff2',
    '.ttf': 'font/ttf',
    '.eot': 'application/vnd.ms-fontobject',
    '.map': 'application/json; charset=utf-8',
    '.txt': 'text/plain; charset=utf-8',
    '.doc': 'application/msword',
}

HOP = {'connection', 'keep-alive', 'proxy-authenticate', 'proxy-authorization',
       'te', 'trailers', 'transfer-encoding', 'upgrade', 'host', 'content-length'}


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    backend = 'http://127.0.0.1:18080'

    def log_message(self, fmt, *args):
        sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))

    # ---------- 工具 ----------
    def _send(self, code, body, ctype, cache='no-cache', extra=None):
        if isinstance(body, str):
            body = body.encode('utf-8')
        self.send_response(code)
        self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', cache)
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(body)

    API_PREFIXES = ('/prod-api', '/dev-api')

    def _proxy(self, method):
        path = self.path
        # /prod-api/xxx 或 /dev-api/xxx  →  /xxx
        # 为什么两个都接：引擎脚本（public/lvheng/js）里写死了 /dev-api，
        # 生产构建用 /prod-api；这里都转发到后端，两种模式共用一套前端代码。
        sub = path
        for pre in self.API_PREFIXES:
            idx = path.find(pre)
            if idx >= 0:
                sub = path[idx + len(pre):]
                break
        if not sub.startswith('/'):
            sub = '/' + sub
        url = self.backend + sub
        length = int(self.headers.get('Content-Length') or 0)
        body = self.rfile.read(length) if length else None

        req = urllib.request.Request(url, data=body, method=method)
        for k, v in self.headers.items():
            if k.lower() in HOP:
                continue
            req.add_header(k, v)
        try:
            with urllib.request.urlopen(req, timeout=300) as resp:
                data = resp.read()
                ctype = resp.headers.get('Content-Type', 'application/json; charset=utf-8')
                self._send(resp.status, data, ctype, cache='no-store')
        except urllib.error.HTTPError as e:
            data = e.read()
            ctype = e.headers.get('Content-Type', 'application/json; charset=utf-8') if e.headers else 'application/json'
            self._send(e.code, data, ctype, cache='no-store')
        except Exception as e:  # 后端没起 / 超时
            msg = '{"code":502,"msg":"后端未响应：%s"}' % str(e).replace('"', "'")
            self._send(502, msg, 'application/json; charset=utf-8', cache='no-store')

    # ---------- 静态 ----------
    def _static(self):
        parsed = urllib.parse.urlparse(self.path)
        rel = urllib.parse.unquote(parsed.path)
        if rel in ('', '/'):
            rel = '/index.html'
        safe = posixpath.normpath(rel).lstrip('/')
        full = os.path.join(DIST, safe.replace('/', os.sep))
        if not os.path.abspath(full).startswith(os.path.abspath(DIST)):
            self._send(403, 'forbidden', 'text/plain; charset=utf-8')
            return
        if not os.path.isfile(full):
            full = os.path.join(DIST, 'index.html')   # SPA 回退
            safe = 'index.html'
        ext = os.path.splitext(full)[1].lower()
        ctype = MIME.get(ext, 'application/octet-stream')
        cache = 'no-cache' if safe == 'index.html' else 'public, max-age=604800'
        try:
            with open(full, 'rb') as f:
                self._send(200, f.read(), ctype, cache=cache)
        except OSError as e:
            self._send(500, 'read error: %s' % e, 'text/plain; charset=utf-8')

    # ---------- 入口 ----------
    def _should_proxy_get(self):
        path = urllib.parse.urlparse(self.path).path
        if path == '/health':
            return True
        return any(p in self.path for p in self.API_PREFIXES)

    def do_GET(self):
        if self._should_proxy_get():
            self._proxy('GET')
        else:
            self._static()

    def do_HEAD(self):
        self.do_GET()

    def do_POST(self):
        self._proxy('POST')

    def do_PUT(self):
        self._proxy('PUT')

    def do_DELETE(self):
        self._proxy('DELETE')

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header('Allow', 'GET,POST,PUT,DELETE,HEAD,OPTIONS')
        self.send_header('Content-Length', '0')
        self.end_headers()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--port', type=int, default=8080)
    ap.add_argument('--backend', default='http://127.0.0.1:18080')
    args = ap.parse_args()

    if not os.path.isdir(DIST):
        print('找不到前端构建产物：%s' % DIST)
        print('请先执行：cd ruoyi-ui && npm run build:prod')
        return 2
    Handler.backend = args.backend.rstrip('/')
    httpd = http.server.ThreadingHTTPServer(('0.0.0.0', args.port), Handler)
    httpd.daemon_threads = True
    print('律衡演示服务已启动')
    print('  前端： http://localhost:%d' % args.port)
    print('  API ： %s/prod-api → %s' % (('http://localhost:%d' % args.port), Handler.backend))
    print('  目录： %s' % DIST)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print('\n已停止')
    return 0


if __name__ == '__main__':
    sys.exit(main())
