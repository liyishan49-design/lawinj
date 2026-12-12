/**
 * 全编辑器原生光标插入 · 通用注册器
 *
 * 任何页面只要在可编辑容器上加 `data-lv-editable`，并在组件里混入本 mixin，
 * 焦点进入该容器时就会把「插入到光标处」的处理函数注册到 workbenchStore。
 * 覆盖：contenteditable 正文、textarea、el-input 的 textarea、弹窗内编辑框。
 */
import { insertIntoElement, rememberEditor } from './nativeInsert'
import { useWorkbenchStore } from '@/store/pinia/workbench'

export default {
  mounted() {
    this._lvEditableFocus = (e) => {
      const el = e.target
      if (!el || !el.closest) return
      const host = el.closest('[data-lv-editable]')
      if (!host) return
      if (el.tagName !== 'TEXTAREA' && el.tagName !== 'INPUT' && !el.isContentEditable) return
      rememberEditor(el)
      useWorkbenchStore().registerInsertHandler((text) => insertIntoElement(el, text))
    }
    document.addEventListener('focusin', this._lvEditableFocus)
  },
  beforeDestroy() {
    if (this._lvEditableFocus) {
      document.removeEventListener('focusin', this._lvEditableFocus)
      this._lvEditableFocus = null
    }
  }
}
