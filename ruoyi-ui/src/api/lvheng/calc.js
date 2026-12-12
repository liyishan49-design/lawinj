import request from '@/utils/request'

/**
 * 律诚精算迁入 Java · 劳动/工伤档案 + 精算结果
 * 后端前缀：/lv/labor、/lv/calc（阶段 1 新增 9 个端点）
 */

/* ---------------------------- 劳动/工伤档案 ---------------------------- */

/** 地区规则 GET /lv/labor/regions -> [{ key, name, socialAvgWage, minWage, effectiveYear, verified }] */
export function listRegions() {
  return request({ url: '/lv/labor/regions', method: 'get' })
}

/** 案件档案 GET /lv/labor/{caseId}（无档案时 exists=false + 骨架 + regionMeta） */
export function getLaborProfile(caseId) {
  return request({ url: '/lv/labor/' + caseId, method: 'get' })
}

/** 保存档案（upsert） POST /lv/labor */
export function saveLaborProfile(data) {
  return request({ url: '/lv/labor', method: 'post', data: data })
}

/* ------------------------------ 精算结果 ------------------------------ */

/** 试算（不落库） POST /lv/calc/preview { caseId, module, ...档案字段覆盖 } */
export function previewCalc(data) {
  return request({ url: '/lv/calc/preview', method: 'post', data: data })
}

/** 保存精算 POST /lv/calc/save */
export function saveCalc(data) {
  return request({ url: '/lv/calc/save', method: 'post', data: data })
}

/** 精算记录 GET /lv/calc/list?caseId=&module= */
export function listCalc(query) {
  return request({ url: '/lv/calc/list', method: 'get', params: query })
}

/** 精算详情 GET /lv/calc/{id} */
export function getCalc(id) {
  return request({ url: '/lv/calc/' + id, method: 'get' })
}

/** 删除精算 DELETE /lv/calc/{ids} */
export function delCalc(ids) {
  return request({ url: '/lv/calc/' + ids, method: 'delete' })
}

/** 精算转文书 POST /lv/calc/{id}/to-document -> { docId } */
export function calcToDocument(id) {
  return request({ url: '/lv/calc/' + id + '/to-document', method: 'post' })
}
