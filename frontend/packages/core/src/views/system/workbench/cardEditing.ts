import {
  getWorkbenchCardType,
  getWorkbenchDataAdapter,
} from '@cornerstone/core/extension/module-extensions'
import type { WorkbenchDataAdapterDefinition } from '@cornerstone/core/extension/module-extensions'
import { buildCardConfig, rowsToObject } from './workbenchModel'
import type { CardEditItem, SettingItemFieldDefinition } from './workbenchModel'

/**
 * 工作台卡片的编辑辅助：settings 字段读写、取数器参数建议、卡片摘要与预览数据。
 *
 * <p>从 WorkbenchManagementView.vue 抽出，只操作传入的卡片草稿对象，不依赖页面响应式状态。</p>
 */

/* ---------------- 设置字段可视化辅助 ---------------- */

export function cardTypeFieldsOf(card: CardEditItem): any[] {
  return getWorkbenchCardType(card.cardType)?.fields || []
}

export function cardTypeDescriptionOf(card: CardEditItem): string {
  const definition = getWorkbenchCardType(card.cardType)
  if (!definition) {
    return '未登记的卡片类型；请确认业务模块是否已装配。'
  }
  return `${definition.label}：${definition.description || ''}`
}

export function cardTypeLabel(type: string): string {
  const definition = getWorkbenchCardType(type)
  return definition?.label || type || '未选择类型'
}

export function spanLabel(span: string): string {
  if (span === '2') {
    return '双列'
  }
  if (span === '3') {
    return '三列'
  }
  if (span === 'full') {
    return '整行'
  }
  return '单列'
}

export function dataModeLabel(mode: string): string {
  if (mode === 'adapter') {
    return '取数器'
  }
  if (mode === 'request') {
    return '接口请求'
  }
  return '静态'
}

export function settingTextOf(card: CardEditItem, key: string): string {
  const value = (card.settings || {})[key]
  return value === null || value === undefined ? '' : String(value)
}

export function settingNumberOf(card: CardEditItem, key: string): number {
  const value = Number((card.settings || {})[key] ?? 0)
  return Number.isFinite(value) ? value : 0
}

export function settingSwitchOf(card: CardEditItem, key: string): boolean {
  return (card.settings || {})[key] === true
}

export function setSettingValue(card: CardEditItem, key: string, value: unknown) {
  card.settings = { ...(card.settings || {}), [key]: value }
}

export function settingItemsOf(card: CardEditItem, key: string): Array<Record<string, any>> {
  const raw = (card.settings || {})[key]
  return Array.isArray(raw) ? (raw as Array<Record<string, any>>) : []
}

export function setSettingItems(card: CardEditItem, key: string, items: Array<Record<string, any>>) {
  card.settings = { ...(card.settings || {}), [key]: items }
}

export function itemFieldsOf(field: unknown): SettingItemFieldDefinition[] {
  const raw = (field as { itemFields?: SettingItemFieldDefinition[] })?.itemFields
  return Array.isArray(raw) ? (raw as SettingItemFieldDefinition[]) : []
}

export function settingItemFieldTextOf(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  fieldKey: string
): string {
  const item = settingItemsOf(card, key)[itemIndex] || {}
  const value = item[fieldKey]
  return value === null || value === undefined ? '' : String(value)
}

export function setSettingItemField(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  fieldKey: string,
  value: string
) {
  const items = settingItemsOf(card, key).map((item) => ({ ...item }))
  if (!items[itemIndex]) {
    return
  }
  items[itemIndex] = { ...items[itemIndex], [fieldKey]: value }
  setSettingItems(card, key, items)
}

export function addSettingItem(card: CardEditItem, field: unknown) {
  const definition = field as SettingItemFieldDefinition & {
    key: string
    itemFields?: SettingItemFieldDefinition[]
  }
  const empty: Record<string, any> = {}
  for (const itemField of itemFieldsOf(definition)) {
    empty[itemField.key] = ''
  }
  setSettingItems(card, definition.key, [...settingItemsOf(card, definition.key), empty])
}

export function removeSettingItem(card: CardEditItem, key: string, itemIndex: number) {
  const items = [...settingItemsOf(card, key)]
  items.splice(itemIndex, 1)
  setSettingItems(card, key, items)
}

export function moveSettingItem(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  offset: -1 | 1
) {
  const items = [...settingItemsOf(card, key)]
  const target = itemIndex + offset
  if (target < 0 || target >= items.length) {
    return
  }
  const [moved] = items.splice(itemIndex, 1)
  items.splice(target, 0, moved)
  setSettingItems(card, key, items)
}

export function changeCardType(card: CardEditItem, type: string) {
  if (!type || type === card.cardType) {
    return
  }
  const previous = card.settings || {}
  const definition = getWorkbenchCardType(type)
  const next: Record<string, any> = {}
  for (const field of definition?.fields || []) {
    if (field.key in previous) {
      next[field.key] = previous[field.key]
    }
  }
  const defaults = definition?.defaultSettings ? definition.defaultSettings() : {}
  card.cardType = type
  card.settings = { ...defaults, ...next }
}

/* ---------------- 取数配置可视化辅助 ---------------- */

export function setAdapterOf(card: CardEditItem, value: string) {
  card.adapter = value
  if (value && card.dataParams.length === 0) {
    fillAdapterParams(card)
  }
}

export function adapterDefinitionOf(card: CardEditItem): WorkbenchDataAdapterDefinition | null {
  if (!card.adapter) {
    return null
  }
  return getWorkbenchDataAdapter(card.adapter) || null
}

export function adapterParamsOf(
  card: CardEditItem
): Array<{ name: string; label: string; placeholder?: string; defaultValue?: string }> {
  return adapterDefinitionOf(card)?.params || []
}

export function adapterParamsLine(card: CardEditItem): string {
  return adapterParamsOf(card)
    .map((param) => `${param.name}（${param.label}）`)
    .join('、')
}

export function paramsSuggestionsOf(
  card: CardEditItem
): Array<{ name: string; label: string; placeholder?: string; defaultValue?: string }> {
  if (card.dataMode !== 'adapter') {
    return []
  }
  const existing = new Set(
    card.dataParams.map((row) => (row.key || '').trim()).filter((key) => Boolean(key))
  )
  return adapterParamsOf(card).filter((param) => !existing.has(param.name))
}

export function fillAdapterParams(card: CardEditItem) {
  const rows = [...card.dataParams]
  for (const param of adapterParamsOf(card)) {
    if (!rows.some((row) => (row.key || '').trim() === param.name)) {
      rows.push({
        key: param.name,
        value: param.defaultValue ?? param.placeholder ?? '',
      })
    }
  }
  card.dataParams = rows
}

export function addParamSuggestion(
  card: CardEditItem,
  suggestion: { name: string; label: string; placeholder?: string; defaultValue?: string }
) {
  if (card.dataParams.some((row) => (row.key || '').trim() === suggestion.name)) {
    return
  }
  card.dataParams = [
    ...card.dataParams,
    {
      key: suggestion.name,
      value: suggestion.defaultValue ?? suggestion.placeholder ?? '',
    },
  ]
}

export function addDataParam(card: CardEditItem) {
  card.dataParams = [...card.dataParams, { key: '', value: '' }]
}

export function removeDataParam(card: CardEditItem, index: number) {
  const next = [...card.dataParams]
  next.splice(index, 1)
  card.dataParams = next
}

export function addEntryQuery(card: CardEditItem) {
  card.entryQuery = [...card.entryQuery, { key: '', value: '' }]
}

export function removeEntryQuery(card: CardEditItem, index: number) {
  const next = [...card.entryQuery]
  next.splice(index, 1)
  card.entryQuery = next
}

/* ---------------- 摘要、预览 ---------------- */

function describeQuery(query?: Record<string, any> | null): string {
  if (!query || typeof query !== 'object') {
    return ''
  }
  const parts: string[] = []
  for (const [key, value] of Object.entries(query)) {
    parts.push(`${key}=${String(value ?? '')}`)
  }
  return parts.join('&')
}

export function cardSummary(card: CardEditItem): string {
  const parts: string[] = []
  const query = rowsToObject(card.entryQuery)
  const queryText = Object.keys(query).length > 0 ? `?${describeQuery(query)}` : ''
  if (card.dataMode === 'adapter') {
    const definition = adapterDefinitionOf(card)
    const parameters = rowsToObject(card.dataParams)
    const paramText =
      Object.keys(parameters).length > 0 ? ` · 参数 ${JSON.stringify(parameters)}` : ''
    parts.push(
      `取数：取数器 ${definition?.label || '未登记'}（${card.adapter || '未填'}）${paramText}`
    )
  } else if (card.dataMode === 'request') {
    const parameters = rowsToObject(card.dataParams)
    const paramText =
      Object.keys(parameters).length > 0 ? ` · 参数 ${JSON.stringify(parameters)}` : ''
    parts.push(
      `取数：请求 ${(card.method || 'GET').toUpperCase()} ${
        (card.endpointe || '').trim() || '未填'
      }${paramText}`
    )
  } else {
    parts.push('取数：静态（不请求接口）')
  }
  if ((card.entryTo || '').trim()) {
    const label = (card.entryLabel || '').trim()
    parts.push(`入口：${label ? `${label} → ` : ''}${card.entryTo.trim()}${queryText}`)
  } else {
    parts.push('入口：无页内跳转按钮')
  }
  return parts.join('　｜　')
}

export function previewComponentOf(card: CardEditItem): any {
  return getWorkbenchCardType(card.cardType)?.component || null
}

export function previewHintOf(card: CardEditItem): string {
  const description = (card.settings || {}).description
  return typeof description === 'string' ? description : ''
}

export function previewConfigOf(card: CardEditItem): Record<string, any> {
  return buildCardConfig(card)
}

export function previewEntryOf(card: CardEditItem): {
  label?: string
  to?: string
  query?: Record<string, any>
} {
  const entry: { label?: string; to?: string; query?: Record<string, any> } = {}
  if ((card.entryLabel || '').trim()) {
    entry.label = card.entryLabel.trim()
  }
  if ((card.entryTo || '').trim()) {
    entry.to = card.entryTo.trim()
  }
  const query = rowsToObject(card.entryQuery)
  if (Object.keys(query).length > 0) {
    entry.query = query
  }
  return entry
}

function sampleWithPath(path: string): Record<string, any> {
  const result: Record<string, any> = { hint: '示例说明（取数结果里的提示）' }
  const trimmed = (path || '').trim()
  if (!trimmed) {
    result.value = 12
    return result
  }
  const steps = trimmed.split('.')
  let current: Record<string, any> = result
  for (let i = 0; i < steps.length - 1; i++) {
    if (!current[steps[i]] || typeof current[steps[i]] !== 'object') {
      current[steps[i]] = {}
    }
    current = current[steps[i]] as Record<string, any>
  }
  current[steps[steps.length - 1]] = 12
  return result
}

export function previewDataOf(card: CardEditItem): unknown {
  if (card.cardType === 'stat') {
    const valueField = (card.settings || {}).valueField
    return sampleWithPath(typeof valueField === 'string' ? valueField : '')
  }
  if (card.cardType === 'list') {
    return [
      {
        key: 'sample-1',
        title: '示例条目一',
        text: '条目的说明或进度由取数结果填入',
        meta: '去处理',
      },
      {
        key: 'sample-2',
        title: '示例条目二',
        text: '列表卡逐条展示，每项可带 to / query',
        meta: '查看',
      },
    ]
  }
  if (card.cardType === 'timeline') {
    return [
      {
        key: 'sample-1',
        time: '09:00-10:30',
        title: '示例课次',
        tag: { label: '已排课', type: 'warning' },
        text: '示例教师 / 示例教室',
        progress: '已点 2 / 应到 4',
      },
      {
        key: 'sample-2',
        time: '10:45-12:15',
        title: '示例课次二',
        tag: { label: '已结课', type: 'success' },
        text: '示例教师 / 示例教室',
        progress: '已点 4 / 应到 4',
      },
    ]
  }
  if (card.cardType === 'kv') {
    return [
      { key: 'sample-1', label: '示例指标一', value: '示例值' },
      { key: 'sample-2', label: '示例指标二', value: 12 },
    ]
  }
  if (card.cardType === 'bar') {
    return [
      { label: '示例分类 A', value: 32 },
      { label: '示例分类 B', value: 24 },
      { label: '示例分类 C', value: 18 },
      { label: '示例分类 D', value: 9 },
    ]
  }
  if (card.cardType === 'line') {
    return {
      labels: ['周一', '周二', '周三', '周四', '周五', '周六', '周日'],
      series: [
        { name: '序列一', values: [12, 18, 15, 22, 26, 20, 28] },
        { name: '序列二', values: [8, 12, 14, 18, 20, 19, 24] },
      ],
    }
  }
  if (card.cardType === 'pie') {
    return [
      { label: '已排课', value: 42 },
      { label: '待点名', value: 18 },
      { label: '已结课', value: 26 },
      { label: '已取消', value: 6 },
    ]
  }
  return null
}
