import Vue from 'vue'
import VueCompositionAPI from '@vue/composition-api'
import { PiniaPlugin, createPinia, setActivePinia } from 'pinia'

/**
 * Pinia（Vue 2 兼容线）
 * 说明：pinia 官方没有 1.x 版本线，Vue 2.6 宿主可用的最后一条是 0.5.4，
 * 因此在 0.5.4 里插件导出名是 PiniaPlugin（2.x 起改名 PiniaVuePlugin）。
 * 必须先装 @vue/composition-api，pinia 内部通过它做 inject。
 */
Vue.use(VueCompositionAPI)
Vue.use(PiniaPlugin)

export const pinia = createPinia()

/**
 * 关键：Options API（computed / methods / 生命周期）里调用 useXxxStore() 时，
 * @vue/composition-api 的 getCurrentInstance() 可能为空，pinia 会回落到 activePinia。
 * 不显式设置就会抛 “getActivePinia was called with no active Pinia”，
 * 表现为「点按钮没反应、下拉没有选项」且不报红。
 */
setActivePinia(pinia)

export default pinia
