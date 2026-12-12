<template>
  <transition name="lv-pill-fade">
    <div
      v-if="visible"
      class="lv-kb-pill"
      :style="pillStyle"
      @mousedown.prevent="openDrawer"
    >
      <i class="el-icon-search"></i>
      <span class="lv-kb-pill__text">查最高法答复「{{ preview }}」</span>
    </div>
  </transition>
</template>

<script>
/**
 * 选区即检索（阶段 3 联动流 ②）
 *
 * 文书正文或合同正文里选中一段文字后，选区上方浮出「查最高法答复」小条；
 * 点它就把选中的词带进右侧最高法口径抽屉并立即检索。
 * 也可以用 Ctrl/Cmd+J：Navbar 会优先取 currentSelectionText()。
 *
 * 位置固定用 position:fixed，跟着选区矩形走，不做 DOM 内联，避免污染编辑器节点。
 */
import { setSelectionObserver, currentSelectionText } from './nativeInsert'
import { useWorkbenchStore } from '@/store/pinia/workbench'

export default {
  name: 'LvKbSelectionPill',
  data() {
    return {
      visible: false,
      text: '',
      x: 0,
      y: 0
    }
  },
  computed: {
    preview() {
      const t = this.text || ''
      return t.length > 14 ? t.slice(0, 14) + '…' : t
    },
    pillStyle() {
      // 贴选区上方，避免盖住字；越界时贴回视口内
      const w = window.innerWidth || 1200
      const left = Math.max(8, Math.min(this.x - 70, w - 240))
      const top = Math.max(8, this.y - 42)
      return { left: left + 'px', top: top + 'px' }
    }
  },
  mounted() {
    setSelectionObserver(payload => {
      if (!payload || !payload.text) {
        this.visible = false
        this.text = ''
        return
      }
      this.text = payload.text
      if (payload.rect) {
        this.x = payload.rect.x
        this.y = payload.rect.y
      }
      this.visible = true
    })
    document.addEventListener('mousedown', this.onDocMouseDown, true)
    window.addEventListener('scroll', this.hide, true)
    window.addEventListener('resize', this.hide)
  },
  beforeDestroy() {
    setSelectionObserver(null)
    document.removeEventListener('mousedown', this.onDocMouseDown, true)
    window.removeEventListener('scroll', this.hide, true)
    window.removeEventListener('resize', this.hide)
  },
  methods: {
    onDocMouseDown(e) {
      if (this.$el && this.$el.contains(e.target)) return
      // 点在浮条外就收起（选新词时编辑器会再抛一次事件）
      this.visible = false
    },
    hide() {
      this.visible = false
    },
    openDrawer() {
      const text = this.text || currentSelectionText()
      if (!text) return
      this.visible = false
      const wb = useWorkbenchStore()
      wb.setSelection(text)
      wb.openKb({ keyword: text, origin: '选区检索：' + text })
    }
  }
}
</script>
