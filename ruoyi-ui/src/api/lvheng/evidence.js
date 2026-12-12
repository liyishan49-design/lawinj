import request from '@/utils/request'

/**
 * 律诚能力迁入 · 证据链 / 时间轴 / 案卷文件
 * 后端前缀：/lv/evidence、/lv/timeline、/lv/file（阶段 1 新增 18 个端点）
 */

/* ------------------------------- 证据清单 ------------------------------- */

/** 证据列表 GET /lv/evidence/list?caseId=&side=&keyword=&verified= */
export function listEvidence(query) {
  return request({ url: '/lv/evidence/list', method: 'get', params: query })
}

/** 单条证据 GET /lv/evidence/{id} */
export function getEvidence(id) {
  return request({ url: '/lv/evidence/' + id, method: 'get' })
}

/** 新增证据 POST /lv/evidence */
export function addEvidence(data) {
  return request({ url: '/lv/evidence', method: 'post', data: data })
}

/** 修改证据 PUT /lv/evidence */
export function updateEvidence(data) {
  return request({ url: '/lv/evidence', method: 'put', data: data })
}

/** 删除证据 DELETE /lv/evidence/{ids} */
export function delEvidence(ids) {
  return request({ url: '/lv/evidence/' + ids, method: 'delete' })
}

/** 重排顺序 POST /lv/evidence/reorder { caseId, ids: [证据id, ...] }（按数组顺序写 seq） */
export function reorderEvidence(data) {
  return request({ url: '/lv/evidence/reorder', method: 'post', data: data })
}

/** 核实/取消核实 POST /lv/evidence/{id}/verify（body 传 { verified: 1|0 }，不传则切换） */
export function verifyEvidence(id, verified) {
  return request({
    url: '/lv/evidence/' + id + '/verify',
    method: 'post',
    data: verified === undefined || verified === null ? {} : { verified: verified }
  })
}

/** 证据链缺口诊断 GET /lv/evidence/gaps?caseId=（含 score/missing/issues/orphanEvents/stats） */
export function evidenceGaps(caseId) {
  return request({ url: '/lv/evidence/gaps', method: 'get', params: { caseId: caseId } })
}

/** 证据目录文本 GET /lv/evidence/catalog?caseId=&side= */
export function evidenceCatalog(caseId, side) {
  return request({
    url: '/lv/evidence/catalog',
    method: 'get',
    params: { caseId: caseId, side: side || 'our' }
  })
}

/* -------------------------------- 时间轴 -------------------------------- */

/** 时间轴列表 GET /lv/timeline/list?caseId=&kind=&keyword= */
export function listTimeline(query) {
  return request({ url: '/lv/timeline/list', method: 'get', params: query })
}

export function addTimeline(data) {
  return request({ url: '/lv/timeline', method: 'post', data: data })
}

export function updateTimeline(data) {
  return request({ url: '/lv/timeline', method: 'put', data: data })
}

export function delTimeline(ids) {
  return request({ url: '/lv/timeline/' + ids, method: 'delete' })
}

export function verifyTimeline(id, verified) {
  return request({
    url: '/lv/timeline/' + id + '/verify',
    method: 'post',
    data: verified === undefined || verified === null ? {} : { verified: verified }
  })
}

/* ------------------------------ 案卷文件 ------------------------------- */

/** 文件列表 GET /lv/file/list?caseId=&keyword= */
export function listCaseFiles(query) {
  return request({ url: '/lv/file/list', method: 'get', params: query })
}

/** 上传 POST /lv/file/upload（multipart：file、caseId、kind、note） */
export function uploadCaseFile(formData) {
  return request({
    url: '/lv/file/upload',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120000
  })
}

/** 删除（仅逻辑删除，原件保留） DELETE /lv/file/{ids} */
export function delCaseFile(ids) {
  return request({ url: '/lv/file/' + ids, method: 'delete' })
}

/** 文件分页与 OCR 文本 GET /lv/file/{id}/pages */
export function caseFilePages(id) {
  return request({ url: '/lv/file/' + id + '/pages', method: 'get' })
}

// POST /lv/file/{id}/ocr —— 调 Python 侧车解析 PDF/图片，逐页文本入库
export function ocrCaseFile(id) {
  return request({ url: '/lv/file/' + id + '/ocr', method: 'post' })
}

// GET /lv/file/ocr/status —— 侧车是否在线（不可达时后端返回 available:false，不报错）
export function caseFileOcrStatus() {
  return request({ url: '/lv/file/ocr/status', method: 'get' })
}
