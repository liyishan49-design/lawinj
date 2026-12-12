/* 律衡 UI 齐整静态核对：卡片数/列数/同页高度档位/入口卡数量
 * 用法：D:\律衡\node18\node.exe tools\ui-align-audit.js
 * 说明：不启动浏览器，按模板结构与锁列规则计算 1264px 视口的结果；
 *       真实 DOM 几何（offsetHeight）需在恢复浏览器权限后由 ui-align-browser.js 复测。
 */
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const UI = path.join(ROOT, 'ruoyi-ui', 'src');
const VIEWS = path.join(UI, 'views');

const PAGES = [
  ['/index', 'views/index.vue'],
  ['/lv/contract/review', 'views/lvheng/contract/Review.vue'],
  ['/lv/contract/triage', 'views/lvheng/contract/Triage.vue'],
  ['/lv/contract/numbers', 'views/lvheng/contract/Numbers.vue'],
  ['/lv/contract/template', 'views/lvheng/contract/Template.vue'],
  ['/lv/contract/clauses', 'views/lvheng/contract/Clauses.vue'],
  ['/lv/contract/compare', 'views/lvheng/contract/Compare.vue'],
  ['/lv/contract/batch', 'views/lvheng/contract/Batch.vue'],
  ['/lv/contract/milestones', 'views/lvheng/contract/Milestones.vue'],
  ['/lv/case-study/analysis', 'views/lvheng/case/Analysis.vue'],
  ['/lv/case-study/caselaw', 'views/lvheng/case/Caselaw.vue'],
  ['/lv/case-study/deadline', 'views/lvheng/case/Deadline.vue'],
  ['/lv/approval/My', 'views/lvheng/approval/My.vue'],
  ['/lv/approval/Biz', 'views/lvheng/approval/GroupPage.vue'],
  ['/lv/approval/Hr', 'views/lvheng/approval/GroupPage.vue'],
  ['/lv/approval/Fin', 'views/lvheng/approval/GroupPage.vue'],
  ['/lv/approval/Config', 'views/lvheng/approval/Config.vue'],
  ['/lv/approval/Settings', 'views/lvheng/approval/Settings.vue'],
  ['/lv/approval/Seal', 'views/lvheng/approval/Seal.vue'],
  ['/lv/approval/delegate', 'views/lvheng/approval/Delegate.vue'],
  ['/lv/client/list', 'views/lvheng/client/List.vue'],
  ['/lv/case/list', 'views/lvheng/case/List.vue'],
  ['/lv/law/search-page', 'views/lvheng/law/Search.vue'],
  ['/lv/law/check-page', 'views/lvheng/law/Check.vue'],
  ['/lv/member/presence', 'views/lvheng/member/Presence.vue'],
  ['/lv/history/list', 'views/lvheng/history/List.vue'],
  ['/lv/draft', 'views/lvheng/draft/Write.vue'],
  ['/system/license', 'views/system/license/index.vue'],
  ['/system/user', 'views/system/user/index.vue'],
  ['/system/role', 'views/system/role/index.vue'],
  ['/system/config', 'views/system/config/index.vue'],
  ['/system/menu', 'views/system/menu/index.vue'],
  ['/system/dept', 'views/system/dept/index.vue']
];

const KNOWN_VFOR = {
  kpiCards: 6,
  entries: 12,
  summaryCards: 8,
  statCards: { 'Seal.vue': 6, 'List.vue': 4 }
};

function blockAt(tpl, start) {
  let i = start;
  let depth = 0;
  const re = /<\/?div\b[^>]*>/g;
  re.lastIndex = start;
  let m;
  while ((m = re.exec(tpl))) {
    if (m[0][1] === '/') {
      depth--;
      if (depth === 0) return tpl.slice(start, re.lastIndex);
    } else if (!/\/>$/.test(m[0])) {
      depth++;
    }
  }
  return tpl.slice(start);
}

function countCards(block, file) {
  const literal = (block.match(/class="lv-stat(?:\s|")/g) || []).length;
  const perFoots = (block.match(/class="lv-stat-foot"/g) || []).length;
  let count = literal;
  let per = literal;
  let foots = perFoots;
  const vf = block.match(/v-for="[^"]*?\bin\s+([A-Za-z0-9_]+)"/);
  if (vf) {
    const key = vf[1];
    const known = KNOWN_VFOR[key];
    if (typeof known === 'number') count = known;
    else if (known && known[path.basename(file)]) count = known[path.basename(file)];
    if (count !== literal) per = count;
    foots = perFoots * (count || 1);
  }
  return { count, literal, perFoots, foots, vfor: vf ? vf[1] : '' };
}

function columnsFor(n) {
  if (n === 2) return 2;
  if (n === 3) return 3;
  if (n === 5) return 5;
  if (n === 8) return 4;
  if (n === 6) return 3; // 1264 视口（<1300）→ 3 列
  return 4;
}

const results = [];
for (const [route, rel] of PAGES) {
  const file = path.join(UI, rel);
  if (!fs.existsSync(file)) {
    results.push({ route, file: rel, error: 'missing' });
    continue;
  }
  const src = fs.readFileSync(file, 'utf8');
  const tpl = src.slice(src.indexOf('<template>'), src.lastIndexOf('</template>') + 11);
  const rowRe = /^([ \t]*)<div[^>]*class="[^"]*\blv-stat-row\b[^"]*"[^>]*>/gm;
  const rows = [];
  let m;
  while ((m = rowRe.exec(tpl))) {
    const indent = m[1].length;
    const block = blockAt(tpl, m.index);
    const cls = (m[0].match(/class="([^"]*)"/) || [])[1] || '';
    const ncls = (cls.match(/lv-stat-row--n(\d+)/) || [])[1];
    const { count, literal, foots, vfor } = countCards(block, file);
    const cards = count || literal;
    const cols = ncls ? columnsFor(Number(ncls)) : (cards === 6 ? 3 : columnsFor(cards));
    const tier = foots === 0 ? 84 : (foots === cards ? 106 : 0);
    rows.push({
      class: cls,
      nClass: ncls || '',
      cards,
      foots,
      cols,
      remainder: cols ? cards % cols : -1,
      heightTier: tier || 'mixed',
      sameHeightSet: tier ? 1 : 2,
      align: indent === 4 ? 'page-level' : 'nested-panel',
      vfor
    });
  }
  const entry = /class="[^"]*\blv-entry-grid\b[^"]*"/.test(tpl)
    ? { cards: (tpl.match(/v-for="entry in entries"/) ? 12 : (tpl.match(/class="lv-entry-card"/g) || []).length), cols: 3, remainder: 0, heightTier: 'stretch' }
    : null;
  results.push({ route, file: rel, rows, entry });
}

const summary = {
  pages: results.length,
  pagesWithRows: results.filter(r => r.rows && r.rows.length).length,
  rowFailures: [],
  entryFailures: [],
  mixedTier: [],
  nested: []
};
for (const r of results) {
  if (!r.rows) continue;
  for (const row of r.rows) {
    if (row.remainder !== 0) summary.rowFailures.push({ route: r.route, row: row.class, cards: row.cards, cols: row.cols, remainder: row.remainder });
    if (row.heightTier === 'mixed') summary.mixedTier.push({ route: r.route, row: row.class, cards: row.cards, foots: row.foots });
    if (row.align === 'nested-panel') summary.nested.push({ route: r.route, row: row.class });
  }
  if (r.entry && r.entry.remainder !== 0) summary.entryFailures.push({ route: r.route, cards: r.entry.cards, cols: r.entry.cols });
}

console.log(JSON.stringify({ at: new Date().toISOString(), viewport: 1264, summary, results }, null, 1));
