import request from '@/utils/request'

/**
 * 案件材料智能提取（AI 识别建档 / 回填台账）。
 * 后端：LvCaseExtractController（/lv/case/extract）
 */

// 上传文件抽取（multipart）
export function extractCaseMaterials(formData) {
  return request({
    url: '/lv/case/extract',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 300000
  })
}

// 已归档案卷文件抽取
export function extractCaseFiles(data) {
  return request({
    url: '/lv/case/extract/files',
    method: 'post',
    data,
    timeout: 300000
  })
}

// 确认写入案件台账（新建或回填）
export function applyCaseExtract(data) {
  return request({
    url: '/lv/case/extract/apply',
    method: 'post',
    data,
    timeout: 120000
  })
}

// 读取/保存大模型抽取配置
export function getExtractSettings() {
  return request({ url: '/lv/case/extract/settings', method: 'get' })
}

export function saveExtractSettings(data) {
  return request({ url: '/lv/case/extract/settings', method: 'post', data })
}
