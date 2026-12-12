import request from '@/utils/request'

/**
 * 文书生成 · 模板渲染 / 证据目录 / docx 导出
 * 后端前缀 /lv/docgen（阶段 1 新增 8 个端点）
 */

/** 模板清单 GET /lv/docgen/templates?category= -> { data: { categories, templates: [{key,name,category,caseType}] } } */
export function listDocTemplates(category) {
  return request({
    url: '/lv/docgen/templates',
    method: 'get',
    params: { category: category }
  })
}

/** 生成文书 POST /lv/docgen/generate { caseId, templateKey, title, vars, calcId, save } */
export function generateDocument(data) {
  return request({ url: '/lv/docgen/generate', method: 'post', data: data })
}

/** 文书列表 GET /lv/docgen/list?caseId=&keyword= */
export function listDocuments(query) {
  return request({ url: '/lv/docgen/list', method: 'get', params: query })
}

/** 文书详情 GET /lv/docgen/{id} */
export function getDocument(id) {
  return request({ url: '/lv/docgen/' + id, method: 'get' })
}

/** 重新渲染（占位符替换） POST /lv/docgen/{id}/render */
export function renderDocument(id, force) {
  return request({
    url: '/lv/docgen/' + id + '/render',
    method: 'post',
    params: { force: force }
  })
}

/** 导出国标 docx GET /lv/docgen/{id}/download */
export function downloadDocument(id) {
  return request({
    url: '/lv/docgen/' + id + '/download',
    method: 'get',
    responseType: 'blob',
    timeout: 60000
  })
}

/** 一键生成证据目录 POST /lv/docgen/evidence-catalog { caseId, side, title } */
export function generateEvidenceCatalog(data) {
  return request({ url: '/lv/docgen/evidence-catalog', method: 'post', data: data })
}

/** 删除文书 DELETE /lv/docgen/{ids} */
export function delDocument(ids) {
  return request({ url: '/lv/docgen/' + ids, method: 'delete' })
}
