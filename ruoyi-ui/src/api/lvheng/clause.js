import request from '@/utils/request'

// 标准条款库与 Word 批注修订版导出（模块四 / LvClauseController）

export function clauseList(query) {
  return request({ url: '/lv/clause/list', method: 'get', params: query })
}

export function clauseCategories() {
  return request({ url: '/lv/clause/categories', method: 'get' })
}

export function clauseDetail(id) {
  return request({ url: '/lv/clause/' + id, method: 'get' })
}

export function saveClause(data) {
  return request({ url: '/lv/clause', method: 'post', data: data })
}

export function delClause(ids) {
  return request({ url: '/lv/clause/' + ids, method: 'delete' })
}

/** 把选中条款转成审查意见清单 */
export function applyClausePreview(ids) {
  return request({ url: '/lv/clause/apply-preview', method: 'post', data: { ids: ids } })
}

/**
 * 导出原生 Word 批注修订版（blob）
 * data: { title, contractText, ids:[条款id] | items:[...], author }
 */
export function exportAnnotatedDocx(data) {
  return request({
    url: '/lv/clause/export-annotated',
    method: 'post',
    data: data,
    responseType: 'blob',
    timeout: 180000
  })
}
