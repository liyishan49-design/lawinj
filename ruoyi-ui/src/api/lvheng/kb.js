import request from '@/utils/request'

/**
 * 最高法实务答复库（原最高法静态页迁入）· 检索 / 分面 / 演进 / 书签 / 巡检
 * 后端前缀 /lv/kb（阶段 1 新增 8 个端点）
 */

/** 检索 GET /lv/kb/search?keyword=&category=&docCategory=&validity=&authority=&sourceChannel=&year=&onlyBookmarked=&pageNum=&pageSize= */
export function searchKb(query) {
  return request({ url: '/lv/kb/search', method: 'get', params: query })
}

/** 单条口径 GET /lv/kb/doc/{id} */
export function getKbDoc(id) {
  return request({ url: '/lv/kb/doc/' + id, method: 'get' })
}

/** 分面计数 GET /lv/kb/facets -> { data: { total, category, year, validity, authority, source, docCategory } } */
export function kbFacets() {
  return request({ url: '/lv/kb/facets', method: 'get' })
}

/** 答复演进 GET /lv/kb/evolution/list?keyword= */
export function listKbEvolution(keyword) {
  return request({
    url: '/lv/kb/evolution/list',
    method: 'get',
    params: { keyword: keyword }
  })
}

/** 答复收藏（书签） GET /lv/kb/bookmark/list?caseId= */
export function listKbBookmarks(caseId) {
  return request({
    url: '/lv/kb/bookmark/list',
    method: 'get',
    params: { caseId: caseId }
  })
}

/** 收藏 POST /lv/kb/bookmark { docId, caseId, note } */
export function addKbBookmark(data) {
  return request({ url: '/lv/kb/bookmark', method: 'post', data: data })
}

/** 取消收藏 DELETE /lv/kb/bookmark/{docId} */
export function delKbBookmark(docId) {
  return request({ url: '/lv/kb/bookmark/' + docId, method: 'delete' })
}

/** 触发巡检 POST /lv/kb/sync（真实抓取列表页+详情页正文，指纹增量入库） */
export function syncKbSources() {
  return request({ url: '/lv/kb/sync', method: 'post', timeout: 300000 })
}

/** 信源全量列表（含停用） GET /lv/kb/sources */
export function listKbSources() {
  return request({ url: '/lv/kb/sources', method: 'get' })
}

/** 启用 / 停用信源 POST /lv/kb/source/{id}/enable?enabled=1|0 */
export function enableKbSource(id, enabled) {
  return request({
    url: '/lv/kb/source/' + id + '/enable',
    method: 'post',
    params: { enabled: enabled ? 1 : 0 }
  })
}

/** 单信源立即重测 POST /lv/kb/source/{id}/retest（真实抓取一次） */
export function retestKbSource(id) {
  return request({ url: '/lv/kb/source/' + id + '/retest', method: 'post', timeout: 300000 })
}

/** 自动更新设置 GET /lv/kb/settings */
export function getKbSettings() {
  return request({ url: '/lv/kb/settings', method: 'get' })
}

/** 保存自动更新设置 POST /lv/kb/settings { auto_enabled, interval_hours, boot_check } */
export function saveKbSettings(data) {
  return request({ url: '/lv/kb/settings', method: 'post', data: data })
}

// 巡检日志（最近 50 条）
export function listKbLogs() {
  return request({
    url: '/lv/kb/logs',
    method: 'get'
  })
}
