import request from '@/utils/request'

/**
 * 律衡 · 工作记录（历史）接口
 * 后端前缀 /lv/history，由 LvHistoryController 提供
 * 记录结构：{ id, module, title, summary, content, input, createTime }
 */

/**
 * 记录列表（分页 + 模块筛选 + 关键字搜索）
 * GET /lv/history/list?module=&q=&pageNum=&pageSize=
 * -> { total, rows: [{ id, module, title, summary, content, input, createTime }] }
 */
export function listHistory(query) {
  return request({
    url: '/lv/history/list',
    method: 'get',
    params: query
  })
}

/**
 * 记录详情（额外附带 inputSnapshot：input 字段解析后的对象）
 * GET /lv/history/{id}
 * -> { data: {...history}, inputSnapshot: Object|Array|null }
 */
export function getHistory(id) {
  return request({
    url: '/lv/history/' + id,
    method: 'get'
  })
}

/**
 * 保存记录
 * POST /lv/history
 * body: { module, title, summary, content, input }
 * 注意：input 必须是字符串（后端按 JSON 文本存、按文本解析）
 */
export function addHistory(data) {
  return request({
    url: '/lv/history',
    method: 'post',
    data: data
  })
}

/**
 * 删除单条记录
 * DELETE /lv/history/{id}
 */
export function delHistory(id) {
  return request({
    url: '/lv/history/' + id,
    method: 'delete'
  })
}

/**
 * 清空记录：传 module 清该模块，不传（或空串）清空本人全部
 * DELETE /lv/history/clear?module=
 * -> { msg: '已清空 N 条记录' }
 */
export function clearHistory(module) {
  return request({
    url: '/lv/history/clear',
    method: 'delete',
    params: module ? { module: module } : {}
  })
}

/**
 * 批量导入（body 直接是 JSON 数组）
 * POST /lv/history/import
 * -> { msg: '成功导入 N 条记录' }
 */
export function importHistory(list) {
  return request({
    url: '/lv/history/import',
    method: 'post',
    data: list
  })
}

/**
 * 导出本人全部记录
 * GET /lv/history/export
 * -> 后端返回 AjaxResult.success(list)，即 { code, msg, data: [...] }
 *    这里统一在调用处做拆包（兼容裸数组），本函数原样返回响应体
 */
export function exportHistory() {
  return request({
    url: '/lv/history/export',
    method: 'get'
  })
}
