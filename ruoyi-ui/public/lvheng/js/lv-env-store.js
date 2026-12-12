/* ══════════════════════════════════════════════════════════
   lv-env-store.js — 旧引擎的「历史记录」写入层，改成走后端 /lv/history
   ------------------------------------------------------------
   旧版 case.js / caselaw.js / draft.js 在结果出来后会调用
     HistoryStore.add({module,title,summary,content,input})
     HistoryUI.refreshIfOpen()
   新部署这些记录存 MySQL（lv_history），页面刷新由各 Vue 页自己负责，
   所以这里只保留最小可用的同名全局，避免旧脚本抛错。
   ══════════════════════════════════════════════════════════ */

(function () {
  function token() {
    try { return localStorage.getItem('lv_token') || ''; } catch (e) { return ''; }
  }

  function api(method, path, body) {
    return fetch('/dev-api' + path, {
      method: method,
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer ' + token()
      },
      body: body == null ? undefined : JSON.stringify(body)
    }).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.json();
    });
  }

  window.HistoryStore = {
    available: function () { return !!token(); },
    add: function (rec) {
      if (!rec) return Promise.resolve(null);
      var payload = {
        module: rec.module || 'unknown',
        title: rec.title || '',
        summary: rec.summary || '',
        content: typeof rec.content === 'string' ? rec.content : JSON.stringify(rec.content || ''),
        input: rec.input == null ? null : (typeof rec.input === 'string' ? rec.input : JSON.stringify(rec.input))
      };
      return api('POST', '/lv/history', payload).catch(function (e) {
        if (window.console) console.warn('[lv] 历史记录写入失败：', e.message);
        return null;
      });
    },
    list: function (params) {
      var q = params ? Object.keys(params).map(function (k) {
        return encodeURIComponent(k) + '=' + encodeURIComponent(params[k]);
      }).join('&') : '';
      return api('GET', '/lv/history/list' + (q ? '?' + q : ''));
    },
    remove: function (id) { return api('DELETE', '/lv/history/' + id); },
    clear: function (module) {
      return api('DELETE', '/lv/history/clear' + (module ? '?module=' + encodeURIComponent(module) : ''));
    }
  };

  /* 新前端的历史记录页由 Vue 自己刷新，这里保持空实现 */
  window.HistoryUI = {
    refresh: function () { },
    refreshIfOpen: function () { },
    refreshCounts: function () { },
    open: function () { },
    init: function () { }
  };
})();
