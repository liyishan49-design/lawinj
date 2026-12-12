import request from '@/utils/request'

// 诉讼费用与期限工具箱（模块三 / LvJudicialController）

export function litigationFee(data) {
  return request({ url: '/lv/judicial/litigation-fee', method: 'post', data: data })
}

export function preservationFee(data) {
  return request({ url: '/lv/judicial/preservation-fee', method: 'post', data: data })
}

export function executionFee(data) {
  return request({ url: '/lv/judicial/execution-fee', method: 'post', data: data })
}

/** 逾期利息：{ principal, startDate, endDate, rateType: LPR|LPR4X|fixed, fixedRate } */
export function interestCalc(data) {
  return request({ url: '/lv/judicial/interest', method: 'post', data: data })
}

export function lprRates(term) {
  return request({ url: '/lv/judicial/lpr-rates', method: 'get', params: { term: term || '1Y' } })
}

export function saveLprRate(data) {
  return request({ url: '/lv/judicial/lpr-rate', method: 'post', data: data })
}

export function deadlineKinds() {
  return request({ url: '/lv/judicial/deadline-kinds', method: 'get' })
}

export function deadlineCalc(data) {
  return request({ url: '/lv/judicial/deadline', method: 'post', data: data })
}
