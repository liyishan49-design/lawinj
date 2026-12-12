/**
 * 律衡前端通用工具（无依赖，纯函数）
 * 存放：中文条号 → 阿拉伯数字、检索命中高亮、复制、状态文案
 */

const CN_DIGITS = {
  '零': 0, '〇': 0, '一': 1, '壹': 1, '二': 2, '贰': 2, '两': 2, '三': 3, '叁': 3,
  '四': 4, '肆': 4, '五': 5, '伍': 5, '六': 6, '陆': 6, '七': 7, '柒': 7,
  '八': 8, '捌': 8, '九': 9, '玖': 9
}

const CN_UNITS = {
  '十': 10, '拾': 10, '百': 100, '佰': 100, '千': 1000, '仟': 1000
}

/**
 * 中文条号转阿拉伯数字
 * 「第一百五十一条」→ 151；「151」→ 151；「第五百零九条」→ 509
 * 无法解析时返回 null
 * 背景：后端 /lv/law/check 的 no 参数只认阿拉伯数字，
 *       传中文会返回 no_such_article（已实测）
 * @param {String} input
 * @returns {Number|null}
 */
export function cnNumberToArabic(input) {
  if (input === null || input === undefined) return null
  let s = String(input).replace(/\s+/g, '')
  if (!s) return null

  // 已经是阿拉伯数字（可能带「第…条」外壳或「条之N」）
  const digitsOnly = s.replace(/^第/, '').replace(/条.*$/, '')
  if (/^\d+$/.test(digitsOnly)) return parseInt(digitsOnly, 10)
  if (/^\d+$/.test(s)) return parseInt(s, 10)

  // 去掉中文条号外壳
  s = s.replace(/^第/, '').replace(/条.*$/, '')
  if (!s) return null

  let total = 0
  let section = 0
  let cur = 0
  let matched = false

  for (let i = 0; i < s.length; i++) {
    const ch = s[i]
    if (Object.prototype.hasOwnProperty.call(CN_DIGITS, ch)) {
      cur = CN_DIGITS[ch]
      matched = true
    } else if (Object.prototype.hasOwnProperty.call(CN_UNITS, ch)) {
      const unit = CN_UNITS[ch]
      section += (cur || 1) * unit
      cur = 0
      matched = true
    } else if (ch === '万') {
      section = (section + cur) * 10000
      total += section
      section = 0
      cur = 0
      matched = true
    } else if (ch === '亿') {
      total = (total + section + cur) * 100000000
      section = 0
      cur = 0
      matched = true
    } else {
      // 出现无法识别的字符，视为非法条号
      return null
    }
  }

  const value = total + section + cur
  if (!matched || !value) return null
  return value
}

const ESCAPE_MAP = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;'
}

/**
 * HTML 转义（高亮渲染前必须先转义，避免法条正文里的尖括号破坏结构）
 */
export function escapeHtml(text) {
  return String(text === null || text === undefined ? '' : text).replace(/[&<>"']/g, function (c) {
    return ESCAPE_MAP[c]
  })
}

/**
 * 关键词高亮：返回已转义的 HTML 片段（供 v-html 使用）
 * 用 indexOf 而非正则，避免用户输入里的正则元字符
 */
export function highlight(text, keyword) {
  const raw = String(text === null || text === undefined ? '' : text)
  const kw = String(keyword === null || keyword === undefined ? '' : keyword).trim()
  if (!kw) return escapeHtml(raw)

  const lowerRaw = raw.toLowerCase()
  const lowerKw = kw.toLowerCase()
  let out = ''
  let from = 0
  let guard = 0

  while (guard++ < 5000) {
    const idx = lowerRaw.indexOf(lowerKw, from)
    if (idx === -1) {
      out += escapeHtml(raw.slice(from))
      break
    }
    out += escapeHtml(raw.slice(from, idx))
    out += '<mark class="lv-hl">' + escapeHtml(raw.substr(idx, kw.length)) + '</mark>'
    from = idx + kw.length
  }
  return out
}

/**
 * 复制文本到剪贴板（优先 Clipboard API，降级 execCommand）
 * @returns {Promise<Boolean>}
 */
export function copyText(text) {
  const value = String(text === null || text === undefined ? '' : text)
  if (!value) return Promise.resolve(false)

  if (navigator.clipboard && window.isSecureContext) {
    return navigator.clipboard.writeText(value).then(function () {
      return true
    }).catch(function () {
      return fallbackCopy(value)
    })
  }
  return Promise.resolve(fallbackCopy(value))
}

function fallbackCopy(value) {
  try {
    const el = document.createElement('textarea')
    el.value = value
    el.setAttribute('readonly', 'readonly')
    el.style.position = 'fixed'
    el.style.top = '-9999px'
    document.body.appendChild(el)
    el.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(el)
    return ok
  } catch (e) {
    return false
  }
}

/**
 * 法律效力状态 → 中文文案
 */
export function lawStatusLabel(status) {
  const map = {
    in_force: '现行有效',
    retired: '已废止',
    amended: '已修订',
    pending: '尚未生效'
  }
  return map[status] || status || '—'
}

/**
 * 法律效力状态 → Element tag 类型
 */
export function lawStatusTagType(status) {
  if (status === 'in_force') return 'success'
  if (status === 'retired') return 'info'
  if (status === 'amended') return 'warning'
  return 'info'
}
