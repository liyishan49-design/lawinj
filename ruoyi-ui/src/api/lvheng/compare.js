import request from '@/utils/request'

/**
 * 律衡 · 版本对比留档接口
 * 后端前缀 /lv/compare（页面在 8080，后端在 127.0.0.1:18080）
 */

/**
 * 保存一次版本对比记录
 * POST /lv/compare
 * body: { contractId, oldContent, newContent, scoreOld, scoreNew, diff, remark }
 * 说明：newContent 必填；给了 contractId 且 oldContent 为空时，后端会自己从合同库里取原稿
 * -> { code: 200, msg: '保存成功', data: { id, ... } }
 */
export function saveCompare(data) {
  return request({
    url: '/lv/compare',
    method: 'post',
    data: data
  })
}

/**
 * 对比记录列表（分页）
 * GET /lv/compare/list?pageNum=1&pageSize=20&contractId=1
 */
export function listCompare(query) {
  return request({
    url: '/lv/compare/list',
    method: 'get',
    params: query
  })
}

/**
 * 删除一条本人的留档
 * DELETE /lv/compare/{id}
 */
export function delCompare(id) {
  return request({
    url: '/lv/compare/' + id,
    method: 'delete'
  })
}
