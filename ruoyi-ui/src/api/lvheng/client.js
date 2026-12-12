import request from '@/utils/request'

/**
 * 律衡 · 客户档案接口（后端 LvClientController，前缀 /lv/client）
 * status 用字符串 '0' 合作中 / '1' 已结束；客户为全所资源，列表不做数据权限隔离。
 */

/**
 * 客户列表（分页 + 关键词/类型/等级/状态/承办人筛选），后端固定按 level ASC, id DESC 排序
 * GET /lv/client/list?keyword=&clientType=&level=&status=&ownerId=&pageNum=&pageSize=
 * -> { total, rows: [客户全字段 + caseCount] }
 */
export function listClient(query) {
  return request({
    url: '/lv/client/list',
    method: 'get',
    params: query
  })
}

/**
 * 客户详情（含关联案件）：GET /lv/client/{id}
 * -> { data: { client: {...}, cases: [{ id, name, party, caseType, status, createTime }] } }
 */
export function getClient(id) {
  return request({
    url: '/lv/client/' + id,
    method: 'get'
  })
}

/**
 * 客户下拉选项（立案/建案件时选客户，后端只返回合作中客户）：GET /lv/client/options?keyword=
 * -> { data: [{ id, name, shortName, clientType }] }
 */
export function clientOptions(keyword) {
  return request({
    url: '/lv/client/options',
    method: 'get',
    params: { keyword: keyword || '' }
  })
}

/**
 * 客户统计（总数 / 按类型 / 按等级）：GET /lv/client/stats
 * -> { data: { total, byType: [{ clientType, total }], byLevel: [{ level, total }] } }
 */
export function clientStats() {
  return request({
    url: '/lv/client/stats',
    method: 'get'
  })
}

/**
 * 新建客户：POST /lv/client，body 为客户表单全字段
 * 重名时返回 code=400 + msg「已存在同名客户：…」
 */
export function addClient(data) {
  return request({
    url: '/lv/client',
    method: 'post',
    data: data
  })
}

/**
 * 更新客户（按 id 全量覆盖表单字段）：PUT /lv/client/{id}，body 同新建
 */
export function updateClient(id, data) {
  return request({
    url: '/lv/client/' + id,
    method: 'put',
    data: data
  })
}

/**
 * 删除客户（软删除 del_flag='2'，关联案件保留）：DELETE /lv/client/{id}
 */
export function deleteClient(id) {
  return request({
    url: '/lv/client/' + id,
    method: 'delete'
  })
}

/**
 * 客户关联案件（详情接口已带 cases，此接口用于单独刷新）：GET /lv/client/{id}/cases
 * -> { data: [{ id, name, party, caseType, status, createTime }] }
 */
export function clientCases(id) {
  return request({
    url: '/lv/client/' + id + '/cases',
    method: 'get'
  })
}
