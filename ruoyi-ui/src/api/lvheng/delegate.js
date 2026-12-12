import request from '@/utils/request'

// 代理审批：出差/开庭期间把「待我审批」临时托付给同事
export function listDelegate () {
  return request({ url: '/lv/approval/delegate/list', method: 'get' })
}

export function listDelegateUsers () {
  return request({ url: '/lv/approval/delegate/users', method: 'get' })
}

export function saveDelegate (data) {
  return request({ url: '/lv/approval/delegate', method: 'post', data })
}

export function removeDelegate (id) {
  return request({ url: '/lv/approval/delegate/' + id, method: 'delete' })
}

export function acceptDelegate (id) {
  return request({ url: '/lv/approval/delegate/' + id + '/accept', method: 'post' })
}

export function rejectDelegate (id) {
  return request({ url: '/lv/approval/delegate/' + id + '/reject', method: 'post' })
}
