/* 律衡 UI 齐整 · 真实 DOM 几何复测（33 页，1264 视口）
 *
 * 前置：
 *   1. 页面 8080 可访问；后端 127.0.0.1:18080 可登录
 *   2. Chrome 以调试端口启动：
 *      chrome --headless=new --remote-debugging-port=9222 --user-data-dir=<可写临时目录>
 *
 * 用法：
 *   node tools\ui-align-browser.js
 *   node tools\ui-align-browser.js --base http://127.0.0.1:8080 --cdp http://127.0.0.1:9222
 *
 * 退出码：0 = 全部通过；1 = 有页面不满足（卡片数%列数、同行等高、同页高度唯一、横向溢出、卡行与面板对齐）。
 */
const http = require('http');
const path = require('path');
const WebSocket = require(path.join(__dirname, '..', 'ruoyi-ui', 'node_modules', 'ws'));

function arg(name, def) {
  const i = process.argv.indexOf('--' + name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : def;
}

const BASE = arg('base', 'http://127.0.0.1:8080').replace(/\/$/, '');
const CDP = arg('cdp', 'http://127.0.0.1:9222').replace(/\/$/, '');
const BACKEND = arg('backend', 'http://127.0.0.1:8080').replace(/\/$/, '');
const USER = arg('user', 'admin');
const PASS = arg('pass', process.env.LVHENG_UI_PASSWORD || '');
if (!PASS) {
  console.error('需要 --pass 或环境变量 LVHENG_UI_PASSWORD。不要把口令写进这个脚本。');
  process.exit(2);
}

const ROUTES = [
  '/index',
  '/lv/contract/review', '/lv/contract/triage', '/lv/contract/numbers', '/lv/contract/template',
  '/lv/contract/clauses', '/lv/contract/compare', '/lv/contract/batch', '/lv/contract/milestones',
  '/lv/case-study/analysis', '/lv/case-study/caselaw', '/lv/case-study/deadline',
  '/lv/approval/My', '/lv/approval/Biz', '/lv/approval/Hr', '/lv/approval/Fin',
  '/lv/approval/Config', '/lv/approval/Settings', '/lv/approval/Seal', '/lv/approval/delegate',
  '/lv/client/list', '/lv/case/list', '/lv/law/search-page', '/lv/law/check-page',
  '/lv/member/presence', '/lv/history/list', '/lv/draft',
  '/system/license', '/system/user', '/system/role', '/system/config', '/system/menu', '/system/dept'
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function requestJSON(method, url, body, headers) {
  return new Promise((resolve, reject) => {
    const data = body ? JSON.stringify(body) : null;
    const req = http.request(url, {
      method,
      headers: Object.assign(data ? { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) } : {}, headers || {})
    }, (res) => {
      let buf = '';
      res.on('data', (c) => (buf += c));
      res.on('end', () => { try { resolve(JSON.parse(buf)); } catch (e) { reject(new Error(buf.slice(0, 200))); } });
    });
    req.on('error', reject);
    if (data) req.write(data);
    req.end();
  });
}

const MEASURE = `
(function () {
  function rect(el) { const b = el.getBoundingClientRect(); return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(b.width), h: Math.round(b.height), right: Math.round(b.right) }; }
  function visible(el) { const s = getComputedStyle(el); const b = el.getBoundingClientRect(); return s.display !== 'none' && s.visibility !== 'hidden' && b.width > 0 && b.height > 0; }
  const grids = [];
  document.querySelectorAll('.lv-stat-row,.lv-entry-grid').forEach(function (g) {
    if (!visible(g)) return;
    const cols = (getComputedStyle(g).gridTemplateColumns || '').split(' ').filter(Boolean).length;
    const items = Array.from(g.children).filter(function (el) { return visible(el) && (el.classList.contains('lv-stat') || el.classList.contains('lv-entry-card')); });
    const rows = {};
    items.forEach(function (el) { const b = el.getBoundingClientRect(); const key = Math.round(b.top); (rows[key] = rows[key] || []).push(Math.round(b.height)); });
    const rowList = Object.keys(rows).map(Number).sort(function (a, b) { return a - b; }).map(function (top) {
      const hs = rows[top]; return { top: top, count: hs.length, heights: hs, uniqueHeights: Array.from(new Set(hs)).length };
    });
    let align = null;
    let sib = g.nextElementSibling;
    while (sib && !visible(sib)) sib = sib.nextElementSibling;
    if (sib) { const a = rect(g); const b = rect(sib); align = { next: String(sib.className || '').slice(0, 50), leftDiff: b.x - a.x, rightDiff: b.right - a.right }; }
    grids.push({ cls: String(g.className || ''), cols: cols, cardCount: items.length, remainder: cols ? items.length % cols : -1, rowList: rowList, align: align, rect: rect(g) });
  });
  const statH = [];
  document.querySelectorAll('.lv-stat').forEach(function (el) { if (visible(el)) statH.push(Math.round(el.getBoundingClientRect().height)); });
  return JSON.stringify({
    route: location.pathname,
    title: (document.querySelector('.lv-page-title') || {}).innerText || '',
    vw: window.innerWidth,
    overflowX: document.documentElement.scrollWidth > window.innerWidth + 1,
    page: document.querySelector('.lv-page') ? rect(document.querySelector('.lv-page')) : null,
    grids: grids,
    statHeights: Array.from(new Set(statH)).sort(function (a, b) { return a - b; }),
    statCount: statH.length
  });
})()
`;

async function main() {
  const login = await requestJSON('POST', BACKEND + '/login', { username: USER, password: PASS });
  if (!login.token) throw new Error('登录失败：' + JSON.stringify(login).slice(0, 200));

  const targets = await requestJSON('GET', CDP + '/json/list');
  const page = targets.find((t) => t.type === 'page');
  if (!page) throw new Error('Chrome 没有可用的 page target');

  const ws = new WebSocket(page.webSocketDebuggerUrl, { perMessageDeflate: false });
  await new Promise((resolve, reject) => { ws.once('open', resolve); ws.once('error', reject); });

  let seq = 0;
  const pending = new Map();
  ws.on('message', (raw) => {
    let msg; try { msg = JSON.parse(raw); } catch (e) { return; }
    if (msg.id && pending.has(msg.id)) {
      const p = pending.get(msg.id); pending.delete(msg.id);
      msg.error ? p.reject(new Error(JSON.stringify(msg.error))) : p.resolve(msg.result);
    }
  });
  const send = (method, params) => new Promise((resolve, reject) => {
    const id = ++seq; pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params: params || {} }));
  });

  await send('Page.enable');
  await send('Runtime.enable');
  await send('Network.enable');
  await send('Emulation.setDeviceMetricsOverride', { width: 1264, height: 900, deviceScaleFactor: 1, mobile: false });
  await send('Network.setCookie', { name: 'Admin-Token', value: login.token, url: BASE + '/', path: '/' });
  await send('Page.navigate', { url: BASE + '/index' });
  await sleep(2500);
  await send('Runtime.evaluate', { expression: `localStorage.setItem('Admin-Token', ${JSON.stringify(login.token)}); localStorage.setItem('lv_token', ${JSON.stringify(login.token)});` });

  const results = [];
  for (const route of ROUTES) {
    await send('Page.navigate', { url: BASE + route });
    const deadline = Date.now() + 9000;
    let ready = false;
    while (Date.now() < deadline) {
      await sleep(350);
      const r = await send('Runtime.evaluate', { expression: `!!document.querySelector('.lv-page')`, returnByValue: true });
      if (r && r.result && r.result.value) { ready = true; break; }
    }
    await sleep(700);
    try {
      const r = await send('Runtime.evaluate', { expression: MEASURE, returnByValue: true });
      const obj = JSON.parse(r.result.value);
      obj.requested = route;
      obj.rendered = ready;
      obj.failures = [];
      obj.grids.forEach((g) => {
        if (g.remainder !== 0) obj.failures.push('列不整除 ' + g.cardCount + '/' + g.cols);
        g.rowList.forEach((row) => { if (row.uniqueHeights !== 1) obj.failures.push('同行不等高 ' + row.heights.join(',')); });
        if (g.align && (Math.abs(g.align.leftDiff) > 1 || Math.abs(g.align.rightDiff) > 1)) obj.failures.push('与下方面板不对齐 ' + g.align.leftDiff + '/' + g.align.rightDiff);
      });
      if (!ready) obj.failures.push('页面未渲染');
      if (obj.overflowX) obj.failures.push('横向溢出');
      results.push(obj);
    } catch (e) {
      results.push({ requested: route, error: String(e).slice(0, 300), failures: ['测量异常'] });
    }
    process.stderr.write('.');
  }
  ws.close();

  const failed = results.filter((r) => r.failures && r.failures.length);
  console.log(JSON.stringify({ at: new Date().toISOString(), base: BASE, viewport: 1264, pages: results.length, failed: failed.length, results: results }, null, 1));
  process.exit(failed.length ? 1 : 0);
}

main().catch((e) => { console.error(e); process.exit(1); });
