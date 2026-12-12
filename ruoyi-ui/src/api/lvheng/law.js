import request from '@/utils/request'

/**
 * 律衡 · 法条相关接口
 * 后端前缀 /lv/law（页面在 8080，后端在 127.0.0.1:18080）
 * 所有接口均由 LvLawController 提供，返回 RuoYi AjaxResult
 */

/**
 * 法条库统计：现行法律数 / 已废止数 / 条文总数
 * GET /lv/law/stats -> { data: { laws, retired, articles } }
 */
export function getLawStats() {
  return request({
    url: '/lv/law/stats',
    method: 'get'
  })
}

/**
 * 法律列表（分页、可按名称关键字过滤）
 * GET /lv/law/list?pageNum=1&pageSize=20&q=民法典
 * -> { total, rows: [{ id, name, shortName, lawType, status, articleCount, effectiveDate, retiredLaw, replaceBy, remark }] }
 */
export function listLaw(query) {
  return request({
    url: '/lv/law/list',
    method: 'get',
    params: query
  })
}

/**
 * 全文检索：一次返回条文命中 + 法律名称命中
 * GET /lv/law/search?q=合同&limit=50
 * -> { data: { q, total, articles: [{ id, lawId, lawName, lawShort, no, content }], laws: [...] } }
 * 说明：该接口无分页参数，仅 limit（上限由后端约束）
 */
export function searchLaw(q, limit) {
  return request({
    url: '/lv/law/search',
    method: 'get',
    params: { q: q, limit: limit || 50 }
  })
}

/**
 * 法条核对：校验某法第 N 条是否收录
 * GET /lv/law/check?law=民法典&no=151
 * -> { data: { law, no, lawName, lawStatus, found, article, reason, msg, candidates } }
 * reason: not_collected（本库未收录该法）/ no_such_article（该法无此条号）
 * 注意：no 必须是阿拉伯数字，前端需先转换中文条号
 */
export function checkLawArticle(law, no) {
  return request({
    url: '/lv/law/check',
    method: 'get',
    params: { law: law, no: no }
  })
}

/**
 * 某部法律的条文分页
 * GET /lv/law/{lawId}/articles?pageNum=1&pageSize=20&no=151
 * -> { total, rows: [{ id, lawId, lawName, lawShort, no, content }] }
 */
export function listLawArticles(lawId, query) {
  return request({
    url: '/lv/law/' + lawId + '/articles',
    method: 'get',
    params: query
  })
}
