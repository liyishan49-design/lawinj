import request from '@/utils/request'

/**
 * 律衡 · 案件台账 / 期限接口
 * 后端前缀 /lv/case，由 LvCaseController 提供
 * 注意：deadline.date 序列化格式为 yyyy-MM-dd HH:mm:ss，
 *       页面展示前统一 slice(0, 10)，避免时区/时分秒干扰。
 */

/**
 * 案件列表（分页 + 名称/大类/进度/负责律师筛选）
 * GET /lv/case/list?name=&caseCategory=&status=&lawyerId=&pageNum=&pageSize=
 * -> { total, rows: [{ id, name, caseCategory, caseSubtype, caseTypeCustom, party, court, status, lawyerName, ... }] }
 * 注意：列表行的 deadlines 恒为 null，最近期限需按 id 再查详情
 */
export function listCase(query) {
  return request({
    url: '/lv/case/list',
    method: 'get',
    params: query
  })
}

/** 负责律师下拉。GET /lv/case/lawyers -> { data: [{ userId, nickName, userName }] } */
export function listLawyers() {
  return request({
    url: '/lv/case/lawyers',
    method: 'get'
  })
}

/**
 * 案件详情（含期限列表）
 * GET /lv/case/{id}
 * -> { data: { ...case, deadlines: [{ id, caseId, label, date, done, deadlineType, remark, reminderDays }] } }
 */
export function getCase(id) {
  return request({
    url: '/lv/case/' + id,
    method: 'get'
  })
}

/**
 * 新建案件（可同时提交 deadlines[]，后端事务落库）
 * POST /lv/case
 * body: { name, caseType, party, court, status, note, deadlines: [{ label, date }] }
 * -> { data: { id, name, deadlines: [...] } }
 */
export function addCase(data) {
  return request({
    url: '/lv/case',
    method: 'post',
    data: data
  })
}

/**
 * 更新案件（只更新案件本身字段，期限单独走 deadline 接口）
 * PUT /lv/case
 * body: { id, name, caseType, party, court, status, note }
 */
export function updateCase(data) {
  return request({
    url: '/lv/case',
    method: 'put',
    data: data
  })
}

/**
 * 删除案件（后端级联删除期限）
 * DELETE /lv/case/{id}
 */
export function delCase(id) {
  return request({
    url: '/lv/case/' + id,
    method: 'delete'
  })
}

/**
 * 未来 N 天到期期限（默认 30 天，后端只返回 done=0 且 date >= 今天的数据，按日期升序）
 * GET /lv/case/upcoming?days=30
 * -> { data: [{ id, caseId, caseName, caseType, label, date, done }] }
 */
export function getUpcomingDeadlines(days) {
  return request({
    url: '/lv/case/upcoming',
    method: 'get',
    params: { days: days || 30 }
  })
}

/**
 * 利益冲突检查：本人在办案件中案件名或当事人命中的记录
 * GET /lv/case/conflict?party=名称
 * -> { data: [案件] }
 */
export function checkConflict(party) {
  return request({
    url: '/lv/case/conflict',
    method: 'get',
    params: { party: party }
  })
}

/**
 * 新增单条期限
 * POST /lv/case/{id}/deadline
 * body: { label, date }
 * -> { data: { id, caseId, label, date, done } }
 */
export function addDeadline(caseId, data) {
  return request({
    url: '/lv/case/' + caseId + '/deadline',
    method: 'post',
    data: data
  })
}

/**
 * 修改期限（label / date / done，null 字段不更新）
 * PUT /lv/deadline
 * body: { id, label, date, done }
 */
export function updateDeadline(data) {
  return request({
    url: '/lv/deadline',
    method: 'put',
    data: data
  })
}

/**
 * 删除期限
 * DELETE /lv/deadline/{id}
 */
export function deleteDeadline(id) {
  return request({
    url: '/lv/deadline/' + id,
    method: 'delete'
  })
}
