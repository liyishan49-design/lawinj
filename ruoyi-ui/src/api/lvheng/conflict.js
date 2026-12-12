import request from '@/utils/request'

// 利益冲突检索与核查单（模块一 / LvConflictController）

/** 执行一次冲突核查：{ ourParties, oppParties, thirdParties } */
export function conflictCheck(data) {
  return request({
    url: '/lv/conflict/check',
    method: 'post',
    data: data
  })
}

/** 核查历史（分页）：{ pageNum, pageSize, keyword, riskLevel } */
export function conflictList(query) {
  return request({
    url: '/lv/conflict/list',
    method: 'get',
    params: query
  })
}

export function conflictDetail(id) {
  return request({
    url: '/lv/conflict/detail/' + id,
    method: 'get'
  })
}

export function delConflict(ids) {
  return request({
    url: '/lv/conflict/' + ids,
    method: 'delete'
  })
}

/** 导出核查单 Word（blob） */
export function exportConflictDoc(id) {
  return request({
    url: '/lv/conflict/export/' + id,
    method: 'get',
    responseType: 'blob',
    timeout: 60000
  })
}
