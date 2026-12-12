import request from '@/utils/request'

/** 提交批量任务（只有清单与结果留档，合同原文不上传） */
export function submitBatch(data) {
  return request({
    url: '/lv/batch',
    method: 'post',
    data
  })
}

/** 回写进度 / 结果（逐份处理时调用） */
export function updateBatch(id, data) {
  return request({
    url: '/lv/batch/' + id,
    method: 'put',
    data
  })
}

/** 查询单个任务进度 */
export function getBatch(id) {
  return request({
    url: '/lv/batch/' + id,
    method: 'get'
  })
}

/** 我最近的批量任务 */
export function listBatch(limit) {
  return request({
    url: '/lv/batch/list',
    method: 'get',
    params: { limit: limit || 10 }
  })
}

/** 删除（取消）任务 */
export function deleteBatch(id) {
  return request({
    url: '/lv/batch/' + id,
    method: 'delete'
  })
}
