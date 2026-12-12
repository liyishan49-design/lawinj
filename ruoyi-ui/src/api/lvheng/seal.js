import request from '@/utils/request'

// 用印台账（审批通过后自动写入，只读 + 作废）
export function listSeal (query) {
  return request({
    url: '/lv/seal/list',
    method: 'get',
    params: query
  })
}

export function getSealStats () {
  return request({
    url: '/lv/seal/stats',
    method: 'get'
  })
}

export function getSeal (id) {
  return request({
    url: '/lv/seal/' + id,
    method: 'get'
  })
}

export function voidSeal (id) {
  return request({
    url: '/lv/seal/' + id + '/void',
    method: 'put'
  })
}
