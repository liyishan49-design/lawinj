import request from '@/utils/request'

// 软件授权（License）：状态 / 机器码 / 导入 / 移除
// 后端：LvLicenseController，前缀 /lv/license

export function getLicense () {
  return request({
    url: '/lv/license',
    method: 'get'
  })
}

export function getMachine () {
  return request({
    url: '/lv/license/machine',
    method: 'get'
  })
}

// text = .lic 授权文件全文（仅 admin）
export function importLicense (text) {
  return request({
    url: '/lv/license/import',
    method: 'post',
    data: { text: text }
  })
}

// 清空授权、退回试用（仅 admin）
export function removeLicense () {
  return request({
    url: '/lv/license',
    method: 'delete'
  })
}
