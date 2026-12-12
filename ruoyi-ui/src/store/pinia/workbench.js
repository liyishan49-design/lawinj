import { defineStore } from 'pinia'

/**
 * 工作台壳子状态（Pinia）
 *  - 右侧全局口径抽屉：契约式开关，任何页面用 useWorkbenchStore().openKb(...) 呼出
 *  - 插入通道：文书/审查编辑器挂载时 registerInsertHandler(fn)，
 *    抽屉「一键引用」调用 insertAtCursor(text) → 落到该编辑器原生光标处（阶段 3 完成实现）
 */

// 当前编辑器注册的插入函数（非响应式，模块级持有，避免塞进 state 触发无谓渲染）
let insertHandler = null

export const useWorkbenchStore = defineStore({
  id: 'workbench',

  state: () => ({
    kbDrawerOpen: false,
    /** 抽屉检索词：选中文本或案由 */
    kbQuery: '',
    /** 抽屉上下文说明，例如「来源：文书撰写 · 选中 32 字」 */
    kbOrigin: '',
    /** 是否有可插入的编辑器（决定「一键引用」按钮是否可用） */
    insertReady: false,
    /** 触发检索的防抖时间戳，用于外部监听 */
    kbStamp: 0,
    /** 编辑器里当前选中的文字（选区即检索；Ctrl+J 优先取它） */
    selectionText: '',
    /** 左侧导航希望自动展开的一级分组路径（跳转时用来定位当前分组） */
    navFocus: ''
  }),

  actions: {
    openKb(payload) {
      const p = payload || {}
      this.kbQuery = p.keyword || this.kbQuery || ''
      this.kbOrigin = p.origin || ''
      this.kbDrawerOpen = true
      this.kbStamp = Date.now()
    },

    closeKb() {
      this.kbDrawerOpen = false
    },

    toggleKb() {
      this.kbDrawerOpen = !this.kbDrawerOpen
    },

    setQuery(keyword) {
      this.kbQuery = keyword || ''
      this.kbStamp = Date.now()
    },

    // ---------------------------------------------------------------- 左侧导航

    /** 记录希望展开的一级分组（供导航定位当前路由） */
    openNav(focusPath) {
      if (typeof focusPath === 'string') this.navFocus = focusPath
    },

    /** 记下编辑器里选中的文字（空串表示收起） */
    setSelection(text) {
      this.selectionText = (text || '').trim()
    },

    /** 编辑器挂载时注册；卸载时传 null 注销 */
    registerInsertHandler(fn) {
      insertHandler = typeof fn === 'function' ? fn : null
      this.insertReady = !!insertHandler
    },

    /**
     * 把文本插入当前编辑器原生光标处
     * @returns {boolean} 是否插入成功（false 表示当前页面没有可插入编辑器）
     */
    insertAtCursor(text) {
      if (!insertHandler || !text) return false
      try {
        const ok = insertHandler(text)
        return ok !== false
      } catch (e) {
        return false
      }
    }
  }
})
