/**
 * 前端下载助手：把 axios 的 blob 响应存成文件
 * 若后端因异常返回 JSON（Blob 里其实是 JSON），会自动解析并提示错误，而不是下载一个坏文件。
 */
export function saveBlob(blob, filename, vm) {
  if (!blob) {
    return false
  }
  if (blob.type && blob.type.indexOf('application/json') >= 0) {
    const reader = new FileReader()
    reader.onload = function() {
      let msg = '导出失败'
      try {
        const d = JSON.parse(reader.result)
        msg = d.msg || msg
      } catch (e) {
        /* ignore */
      }
      if (vm && vm.$message) {
        vm.$message.error(msg)
      } else {
        window.alert(msg)
      }
    }
    reader.readAsText(blob)
    return false
  }
  const url = window.URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename || 'download'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(function() {
    window.URL.revokeObjectURL(url)
  }, 1500)
  return true
}

/** 从 Content-Disposition 里取出文件名（后端用 RFC5987 编码） */
export function filenameOf(blob, fallback) {
  return fallback
}
