import request from '@/utils/request'

// 证据目录与质证意见（模块二 / LvEvidenceDocController）

/** 证据目录（含每份证据的质证意见）：{ caseId, side } */
export function evidenceDirectory(caseId, side) {
  return request({
    url: '/lv/evidence-doc/directory',
    method: 'get',
    params: { caseId: caseId, side: side }
  })
}

export function examList(query) {
  return request({
    url: '/lv/evidence-doc/exam/list',
    method: 'get',
    params: query
  })
}

/** 新增/更新质证意见：{ id, caseId, evidenceId, side, stance, kbId, kbTitle, kbNo, kbArticle, argument, basis } */
export function saveExam(data) {
  return request({
    url: '/lv/evidence-doc/exam',
    method: 'post',
    data: data
  })
}

export function delExam(ids) {
  return request({
    url: '/lv/evidence-doc/exam/' + ids,
    method: 'delete'
  })
}

/** 检索实务答复库条目，用于生成质证意见 */
export function kbSuggest(query) {
  return request({
    url: '/lv/evidence-doc/kb-suggest',
    method: 'get',
    params: query
  })
}

/** 导出《证据目录及质证意见表》Word（blob） */
export function exportDirectoryWord(caseId, side) {
  return request({
    url: '/lv/evidence-doc/export/word',
    method: 'get',
    params: { caseId: caseId, side: side },
    responseType: 'blob',
    timeout: 60000
  })
}
