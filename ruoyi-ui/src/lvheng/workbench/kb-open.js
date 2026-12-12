/**
 * 最高法实务答复库 · 统一呼出入口
 *
 * 三条联动（阶段 3）与阶段 4 收口后的统一策略：
 *   1. 编辑器里有选中文字 → 用选中文字检索（最精准，用户意图明确）；
 *   2. 抽屉里已输入过关键词 → 沿用（避免覆盖用户正在看的检索）；
 *   3. 都没有 → 用当前案件的案由检索词（currentCaseStore.kbSeed）；
 *   4. 连案件都没有 → 空关键词，抽屉打开后按全库浏览。
 *
 * 所有入口（顶栏按钮 / 右侧悬浮标签 / 各页面「查最高法实务答复」按钮 /
 * 划词浮条 / Ctrl+J）都走这里，保证行为一致。
 */
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { currentSelectionText } from './nativeInsert'

export function resolveKbKeyword() {
  let selected = ''
  try {
    selected = (currentSelectionText() || '').trim()
  } catch (e) {
    selected = ''
  }
  if (selected.length >= 2) {
    return { keyword: selected, origin: '选区检索：' + selected }
  }

  const wb = useWorkbenchStore()
  const existing = (wb.kbQuery || '').trim()
  if (existing) {
    return { keyword: existing, origin: '沿用上次检索' }
  }

  const caseStore = useCurrentCaseStore()
  const seed = (caseStore.kbSeed || caseStore.caseName || '').trim()
  return { keyword: seed, origin: seed ? '当前案件：' + (caseStore.caseName || seed) : '全库浏览' }
}

/** 打开抽屉并带回上下文关键词 */
export function openKbWithContext(reason) {
  const wb = useWorkbenchStore()
  const picked = resolveKbKeyword()
  const origin = reason ? reason + ' · ' + picked.origin : picked.origin
  if (picked.keyword) {
    wb.setSelection(picked.keyword)
  }
  wb.openKb({ keyword: picked.keyword, origin })
}
