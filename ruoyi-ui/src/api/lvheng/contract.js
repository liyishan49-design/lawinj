import request from '@/utils/request'

/**
 * 律衡 · 合同审查相关接口
 * 后端前缀 /lv/contract（页面在 8080，后端在 127.0.0.1:18080）
 */

/**
 * 新建合同（先落库，拿到 id 再存审查结果）
 * POST /lv/contract
 * body: { title, contractType, stance, content, status }
 * -> { code: 200, msg: '新建成功', data: { id, title, ... } }
 */
export function addContract(data) {
  return request({
    url: '/lv/contract',
    method: 'post',
    data: data
  })
}

/**
 * 保存一次审查结果
 * POST /lv/contract/{id}/review
 * body: { score, level, totalClauses, hitCount, highCount, midCount, lowCount,
 *         missingCount, contractType, stance, result }
 * 说明：后端优先把 result 整体序列化进 detail 字段
 * -> { code: 200, data: { id, contractId, score, level, ... } }
 */
export function saveContractReview(id, data) {
  return request({
    url: '/lv/contract/' + id + '/review',
    method: 'post',
    data: data
  })
}

/**
 * 合同详情
 * GET /lv/contract/{id}
 */
export function getContract(id) {
  return request({
    url: '/lv/contract/' + id,
    method: 'get'
  })
}

/**
 * 某合同的审查结果
 * GET /lv/review/result/{contractId}
 */
export function getReviewResult(contractId) {
  return request({
    url: '/lv/review/result/' + contractId,
    method: 'get'
  })
}

/**
 * 合同列表（分页）
 * GET /lv/contract/list?pageNum=1&pageSize=20&title=xx
 */
export function listContract(query) {
  return request({
    url: '/lv/contract/list',
    method: 'get',
    params: query
  })
}

/**
 * 合同版本列表
 * GET /lv/contract/{id}/versions
 */
export function listContractVersions(id) {
  return request({
    url: '/lv/contract/' + id + '/versions',
    method: 'get'
  })
}

/**
 * 彻底删除合同（软删除，连同其审查结果）
 * DELETE /lv/contract/{id}
 * -> { code: 200, msg: "删除成功" }
 */
export function delContract(id) {
  return request({
    url: "/lv/contract/" + id,
    method: "delete"
  })
}
