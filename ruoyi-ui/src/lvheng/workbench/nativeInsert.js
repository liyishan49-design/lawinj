/**
 * 原生光标插入 · 公用实现（阶段 2 联动流 ②）
 *
 * 为什么不用富文本引擎：
 * 需求硬性要求「文本交互区必须保留系统原生光标」。contenteditable 与 textarea
 * 都有浏览器自带的插入光标与 Selection/Range 语义，只要不自己造一个假光标层，
 * 撤销栈、输入法、双击选词、快捷键全都保持系统行为。
 *
 * 两个场景分别处理：
 *  1. contenteditable（文书预览 #docPreview）：优先 document.execCommand('insertText')，
 *     它能进入浏览器的撤销栈（Ctrl+Z 可撤回引用插入）；失败再退回 Range.insertNode。
 *  2. textarea（合同审查意见框）：selectionStart/selectionEnd + setRangeText，
 *     然后派发 input 事件，让 v-model 与引擎同步拿到新值。
 *
 * 光标记忆（为什么记「文字偏移」而不是 Range 对象）：
 * 用户点顶栏「口径」按钮或抽屉里的结果时，焦点会离开编辑器；浏览器会把光标重置到
 * 内容开头，而且 Vue 重新渲染预览区时 DOM 文本节点会被替换 —— 存下来的 Range 会变成
 * 游离节点，还原时静默失效（表现为「插到了文档最前面」）。所以这里记录的是
 * **相对编辑器正文的文字偏移**（start/end），插入时再按当前 DOM 重建 Range。
 */

/* ------------------------------------------------------------------ */
/* 光标记忆：文字偏移                                                  */
/* ------------------------------------------------------------------ */

let trackedEl = null
let savedSel = null // { start, end }，单位是正文纯文字偏移
let tracking = false

/* 选区观察者：编辑器里选中文字后，浮动条要能把「选中的词」交给口径抽屉 */
let selectionObserver = null

export function setSelectionObserver(fn) {
  selectionObserver = fn
}

function emitSelection(text, rect) {
  if (!selectionObserver) return
  const t = (text || '').trim()
  if (t.length < 2) {
    selectionObserver({ text: '', rect: null })
    return
  }
  selectionObserver({ text: t, rect: rect || null })
}

/** 当前 Selection 落在 el 内时，换算成正文文字偏移 */
function offsetIn(el, node, offset) {
  try {
    const pre = document.createRange()
    pre.selectNodeContents(el)
    pre.setEnd(node, offset)
    return pre.toString().length
  } catch (e) {
    return -1
  }
}

function captureSelection() {
  if (!trackedEl || !document.body.contains(trackedEl)) return
  const sel = window.getSelection()
  if (!sel || sel.rangeCount === 0) return
  const range = sel.getRangeAt(0)
  if (!trackedEl.contains(range.startContainer)) return
  const start = offsetIn(trackedEl, range.startContainer, range.startOffset)
  const end = trackedEl.contains(range.endContainer)
    ? offsetIn(trackedEl, range.endContainer, range.endOffset)
    : start
  if (start < 0) return
  savedSel = { start, end: end < start ? start : end }

  // 选中（而非仅落点）时，把选中的词与位置抛给浮动检索条
  if (savedSel.end > savedSel.start) {
    let rect = null
    try {
      const r = range.getBoundingClientRect()
      if (r && (r.width || r.height)) rect = { x: r.left + r.width / 2, y: r.top }
    } catch (e) {
      rect = null
    }
    emitSelection((trackedEl.textContent || '').slice(savedSel.start, savedSel.end), rect)
  }
}

/** 按文字偏移在当前 DOM 里重建 Range（文本变了也不会失配） */
export function rangeFromOffsets(el, start, end) {
  if (!el) return null
  const max = (el.textContent || '').length
  let s = Math.max(0, Math.min(start, max))
  let e = Math.max(s, Math.min(end === undefined ? s : end, max))
  const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT, null)
  const range = document.createRange()
  let acc = 0
  let startSet = false
  let node
  while ((node = walker.nextNode())) {
    const len = node.nodeValue.length
    if (!startSet && acc + len >= s) {
      range.setStart(node, s - acc)
      startSet = true
    }
    if (startSet && acc + len >= e) {
      range.setEnd(node, e - acc)
      return range
    }
    acc += len
  }
  if (startSet) {
    range.collapse(true)
    return range
  }
  // 编辑器还是空的时候也要能给出一个合法 Range
  range.selectNodeContents(el)
  range.collapse(false)
  return range
}

/** 开始跟踪某个 contenteditable 元素内的光标位置 */
export function trackCaret(el) {
  // 同一个元素重复 track（每次 focus 都会触发一次）时不要清掉已记忆的光标，
  // 否则「点回编辑器」这一动作会把用户刚才的落点丢掉。
  if (trackedEl !== el) savedSel = null
  trackedEl = el || null
  if (tracking) return
  document.addEventListener('selectionchange', captureSelection)
  tracking = true
}

/** 停止跟踪（离页时调用，避免监听器泄漏到其它页面） */
export function untrackCaret(el) {
  if (el && trackedEl && el !== trackedEl) return
  trackedEl = null
  savedSel = null
  if (tracking) {
    document.removeEventListener('selectionchange', captureSelection)
    tracking = false
  }
}

function hasSelectionInside(el) {
  const sel = window.getSelection()
  return !!(sel && sel.rangeCount > 0 && el.contains(sel.getRangeAt(0).startContainer))
}

/** 把记忆的光标贴回元素内；没有记忆则返回 false */
function restoreSavedCaret(el) {
  if (!savedSel) return false
  const sel = window.getSelection()
  if (!sel) return false
  const range = rangeFromOffsets(el, savedSel.start, savedSel.end)
  if (!range) return false
  sel.removeAllRanges()
  sel.addRange(range)
  return true
}

/* ------------------------------------------------------------------ */
/* 插入                                                                */
/* ------------------------------------------------------------------ */

/** 在 contenteditable 元素的原生光标处插入纯文本 */
export function insertIntoContentEditable(el, text) {
  if (!el || !text) return false
  el.focus()

  // 顺序很重要：focus() 会把失去活选区的内容区光标重置到开头，
  // 所以先按记忆偏移把光标贴回去，再看是否真的没有可用光标。
  // 1) 有记忆光标 —— 按文字偏移还原（用户刚点过编辑器里的某个位置）
  // 2) 光标本就在编辑器内 —— 直接用
  // 3) 都没有 —— 落到正文末尾（而不是拒绝插入）
  if (!restoreSavedCaret(el) && !hasSelectionInside(el)) {
    const selection = window.getSelection()
    const range = document.createRange()
    range.selectNodeContents(el)
    range.collapse(false)
    if (selection) {
      selection.removeAllRanges()
      selection.addRange(range)
    }
  }

  try {
    // execCommand 已废弃但仍是唯一能进撤销栈的原生插入通道，此处是受控用法
    const ok = document.execCommand('insertText', false, text)
    if (ok) {
      captureSelection()
      return true
    }
  } catch (e) {
    /* 落到下面的 Range 方案 */
  }

  const sel = window.getSelection()
  if (!sel || sel.rangeCount === 0) return false
  const range = sel.getRangeAt(0)
  range.deleteContents()
  const node = document.createTextNode(text)
  range.insertNode(node)
  range.setStartAfter(node)
  range.collapse(true)
  sel.removeAllRanges()
  sel.addRange(range)
  captureSelection()
  return true
}

/** 在 textarea / input 的原生光标处插入纯文本，并触发 input 让 v-model 同步 */
export function insertIntoTextarea(el, text) {
  if (!el || !text) return false
  el.focus()
  const start = typeof el.selectionStart === 'number' ? el.selectionStart : el.value.length
  const end = typeof el.selectionEnd === 'number' ? el.selectionEnd : el.value.length

  if (typeof el.setRangeText === 'function') {
    el.setRangeText(text, start, end, 'end')
  } else {
    el.value = el.value.slice(0, start) + text + el.value.slice(end)
    el.selectionStart = el.selectionEnd = start + text.length
  }

  el.dispatchEvent(new Event('input', { bubbles: true }))
  el.dispatchEvent(new Event('change', { bubbles: true }))
  return true
}

/**
 * 找当前页面「最后获得焦点」的可插入编辑器。
 * 记录焦点的做法比猜 DOM 结构可靠：用户点到哪儿，就插到哪儿。
 */
let lastEditor = null

export function rememberEditor(el) {
  if (el) lastEditor = el
}

export function lastEditorElement() {
  if (lastEditor && document.body.contains(lastEditor)) return lastEditor
  return null
}

export function clearEditor(el) {
  if (!el || lastEditor === el) lastEditor = null
  if (!el || trackedEl === el) untrackCaret(el)
}

/** 按元素类型分派插入 */
export function insertIntoElement(el, text) {
  if (!el) return false
  if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
    return insertIntoTextarea(el, text)
  }
  return insertIntoContentEditable(el, text)
}

/* ------------------------------------------------------------------ */
/* textarea / input 选区观察（合同审查正文）                            */
/* ------------------------------------------------------------------ */

let selEl = null
let selHandler = null

function readPlainSelection() {
  if (!selEl || !document.body.contains(selEl)) return
  const value = selEl.value || ''
  const s = typeof selEl.selectionStart === 'number' ? selEl.selectionStart : 0
  const e = typeof selEl.selectionEnd === 'number' ? selEl.selectionEnd : 0
  const r = selEl.getBoundingClientRect()
  // textarea 取不到选区矩形，浮条贴在输入框右上角，够用且不挡字
  emitSelection(value.slice(s, e), { x: r.right - 60, y: r.top + 6 })
}

/** 开始观察 textarea/input 的选区 */
export function trackSelection(el) {
  if (!el || selEl === el) return
  untrackSelection()
  selEl = el
  selHandler = () => readPlainSelection()
  el.addEventListener('select', selHandler)
  el.addEventListener('mouseup', selHandler)
  el.addEventListener('keyup', selHandler)
}

/** 停止观察 */
export function untrackSelection(el) {
  if (el && selEl && el !== selEl) return
  if (selEl && selHandler) {
    selEl.removeEventListener('select', selHandler)
    selEl.removeEventListener('mouseup', selHandler)
    selEl.removeEventListener('keyup', selHandler)
  }
  selEl = null
  selHandler = null
  emitSelection('', null)
}

/** 读当前编辑器 / 输入框里选中的文字（Ctrl+J 带词用） */
export function currentSelectionText() {
  if (trackedEl && document.body.contains(trackedEl)) {
    const sel = window.getSelection()
    if (sel && sel.rangeCount > 0 && trackedEl.contains(sel.getRangeAt(0).startContainer)) {
      const t = sel.toString()
      if (t && t.trim().length >= 2) return t.trim()
    }
  }
  if (selEl && document.body.contains(selEl)) {
    const v = selEl.value || ''
    const s = selEl.selectionStart || 0
    const e = selEl.selectionEnd || 0
    const t = v.slice(s, e)
    if (t && t.trim().length >= 2) return t.trim()
  }
  return ''
}
