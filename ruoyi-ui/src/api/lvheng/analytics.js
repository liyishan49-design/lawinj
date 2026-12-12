import request from '@/utils/request'

/**
 * 律衡 · 案例研判接口（案例分析 / 类案检索）
 * 后端前缀 /lv/case-analysis 与 /lv/caselaw-query，分别由
 * LvCaseAnalysisController / LvCaselawQueryController 提供。
 *
 * 字段（DESC 实测）：
 *   lv_case_analysis  id, user_id, title, case_type, input_text, result(json),
 *                     create_by, create_time, remark
 *   lv_caselaw_query  id, user_id, case_type, keywords, facets(json), result(json),
 *                     create_by, create_time, remark
 * user_id / create_by / create_time 由后端从当前登录用户与当前时间填充，前端不要传。
 */

/* ───────── 案例分析 ───────── */

/**
 * 保存分析
 * POST /lv/case-analysis
 * body: { title, caseType, inputText, result, remark }
 *   title 必填（后端校验「分析标题不能为空」），result 传对象，后端 LvJson 序列化
 * -> { data: { id, title, ... } }
 */
export function addCaseAnalysis(data) {
  return request({
    url: '/lv/case-analysis',
    method: 'post',
    data: data
  })
}

/**
 * 分析记录列表
 * GET /lv/case-analysis/list?caseType=&title=
 * -> { total, rows: [{ id, title, caseType, createTime, remark }] }
 */
export function listCaseAnalyses(query) {
  return request({
    url: '/lv/case-analysis/list',
    method: 'get',
    params: query
  })
}

/** 分析记录详情（result 为 JSON 字符串，回看时再 parse） GET /lv/case-analysis/{id} */
export function getCaseAnalysis(id) {
  return request({
    url: '/lv/case-analysis/' + id,
    method: 'get'
  })
}

/** 删除分析记录 DELETE /lv/case-analysis/{id} */
export function delCaseAnalysis(id) {
  return request({
    url: '/lv/case-analysis/' + id,
    method: 'delete'
  })
}

/* ───────── 类案检索 ───────── */

/**
 * 保存检索
 * POST /lv/caselaw-query
 * body: { caseType, keywords, facets, result }
 *   keywords 必填（后端校验「检索关键词不能为空」），facets / result 传对象
 */
export function addCaselawQuery(data) {
  return request({
    url: '/lv/caselaw-query',
    method: 'post',
    data: data
  })
}

/**
 * 检索记录列表
 * GET /lv/caselaw-query/list?caseType=&keywords=
 */
export function listCaselawQueries(query) {
  return request({
    url: '/lv/caselaw-query/list',
    method: 'get',
    params: query
  })
}
