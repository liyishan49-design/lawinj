import request from '@/utils/request'

// 常顾工时月报 + 结案电子卷宗（模块五 / LvArchiveReportController）

export function retainerList(query) {
  return request({ url: '/lv/archive/retainer/list', method: 'get', params: query })
}

export function saveRetainer(data) {
  return request({ url: '/lv/archive/retainer', method: 'post', data: data })
}

export function delRetainer(ids) {
  return request({ url: '/lv/archive/retainer/' + ids, method: 'delete' })
}

export function retainerSummary(month) {
  return request({ url: '/lv/archive/retainer/summary', method: 'get', params: { month: month } })
}

/** 常顾工时月报 Word（blob） */
export function monthlyWord(month) {
  return request({
    url: '/lv/archive/retainer/monthly-word',
    method: 'get',
    params: { month: month },
    responseType: 'blob',
    timeout: 60000
  })
}

export function volumeList(caseId) {
  return request({ url: '/lv/archive/volume/list', method: 'get', params: { caseId: caseId } })
}

export function saveVolume(data) {
  return request({ url: '/lv/archive/volume', method: 'post', data: data })
}

export function delVolume(ids) {
  return request({ url: '/lv/archive/volume/' + ids, method: 'delete' })
}

/** 自动归类：{ caseId, replace } */
export function autoClassify(data) {
  return request({ url: '/lv/archive/volume/auto', method: 'post', data: data })
}

/** 结案电子卷宗 zip（blob） */
export function volumeZip(caseId) {
  return request({
    url: '/lv/archive/volume/zip',
    method: 'get',
    params: { caseId: caseId },
    responseType: 'blob',
    timeout: 180000
  })
}
