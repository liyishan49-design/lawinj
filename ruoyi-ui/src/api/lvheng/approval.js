import request from '@/utils/request'

/**
 * 律衡 · 审批中心接口
 * 后端前缀 /lv/approval，由 LvApprovalController 提供。
 *
 * 统一约定（重要）：
 *   HTTP 状态码恒为 200，业务成败看 body.code：
 *     200 成功；403 无权限（如「你不是当前节点的审批人，或该节点已处理」）；
 *     500 业务报错（后端 ServiceException）。
 *   `@/utils/request` 的响应拦截器已经对 code!=200 弹提示并 reject，
 *   所以页面里 catch 之后只需要恢复 loading / 展示兜底文案，**不要重复弹错**。
 *
 * list 的 box 取值：todo 待我审批 / mine 我发起的 / cc 抄送我的 / done 我处理过的。
 * list 后端签名只有 box / typeCode / status 三个过滤参数，**没有 keyword**：
 * 页面如需关键词检索，只能在前端过滤当前页（见 ApprovalTable 的提示）。
 *
 * 返回结构备忘（与文档的差异已按真实代码校正）：
 *   /types            -> { total, groups:[{groupCode,groupName,count,types:[...]}] }
 *                        每个 type：code,name,groupCode,formSchema,flowSchema,enabled,builtin,remark
 *   /types/{code}     -> { type, groupName, formSchema(已解析), flowSchema(已解析) }
 *   /{id}             -> { approval:{...,nodes,ccUsers}, canAct, formSchema, flowSchema, groupName }
 *   /stats            -> { todo, mineRunning, monthApproved, monthRejected, ccUnread }
 */

const PREFIX = '/lv/approval'

/** 审批类型（含分组）GET /lv/approval/types */
export function listApprovalTypes () {
  return request({
    url: PREFIX + '/types',
    method: 'get'
  })
}

/** 单个类型详情（表单 + 流程 schema）GET /lv/approval/types/{code} */
export function getApprovalType (code) {
  return request({
    url: PREFIX + '/types/' + encodeURIComponent(code),
    method: 'get'
  })
}

/**
 * 发起审批 POST /lv/approval/apply
 * body: { typeCode, title, formData:{...}, urgent?:0|1, ccUserIds?:[] }
 */
export function applyApproval (data) {
  return request({
    url: PREFIX + '/apply',
    method: 'post',
    data: data
  })
}

/**
 * 我的审批列表 GET /lv/approval/list
 * params: { box, pageNum, pageSize, typeCode, status }
 * -> TableDataInfo { code, msg, rows, total }
 */
export function listApprovals (params) {
  return request({
    url: PREFIX + '/list',
    method: 'get',
    params: params
  })
}

/** 我的审批统计 GET /lv/approval/stats */
export function getApprovalStats () {
  return request({
    url: PREFIX + '/stats',
    method: 'get'
  })
}

/** 审批单详情 GET /lv/approval/{id} */
export function getApprovalDetail (id) {
  return request({
    url: PREFIX + '/' + id,
    method: 'get'
  })
}

/**
 * 通过 POST /lv/approval/{id}/approve
 * body: { opinion, nodeId? }（nodeId 可省，后端自己找我的待处理节点）
 */
export function approveApproval (id, data) {
  return request({
    url: PREFIX + '/' + id + '/approve',
    method: 'post',
    data: data || {}
  })
}

/**
 * 驳回 POST /lv/approval/{id}/reject
 * 后端读的是 opinion 字段（不是 reason）；这里两个都带上，兼容文档与实现。
 * body: { opinion, reason, nodeId? }
 */
export function rejectApproval (id, data) {
  return request({
    url: PREFIX + '/' + id + '/reject',
    method: 'post',
    data: data || {}
  })
}

/**
 * 转审 POST /lv/approval/{id}/transfer
 * 后端读 toUserId + opinion；同样把 reason 一起带上。
 * body: { toUserId, opinion, reason, nodeId? }
 */
export function transferApproval (id, data) {
  return request({
    url: PREFIX + '/' + id + '/transfer',
    method: 'post',
    data: data || {}
  })
}

/** 撤回 POST /lv/approval/{id}/cancel（仅发起人，且尚无人处理） */
export function cancelApproval (id) {
  return request({
    url: PREFIX + '/' + id + '/cancel',
    method: 'post'
  })
}

/**
 * 抄送已读 POST /lv/approval/cc/{id}/read
 * id 可以是抄送行 id，也可以直接传审批单 id（后端两种都兼容）。
 */
export function readApprovalCc (id) {
  return request({
    url: PREFIX + '/cc/' + id + '/read',
    method: 'post'
  })
}

/**
 * 成员列表 GET /lv/presence/board
 * 审批中心没有独立的「选人」接口，转审对象与代理审批人复用成员在岗看板的数据
 * （返回 userId / userName / deptName）。调用方必须做失败兜底。
 */
export function listMemberOptions () {
  return request({
    url: '/lv/presence/board',
    method: 'get'
  })
}
