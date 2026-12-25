import type {
  WorkbenchCardPayload,
  WorkbenchCardSummary,
  WorkbenchSummary,
} from '@cornerstone/core/api/system'
import {
  getWorkbenchCardType,
  workbenchCardTypeDefinitions,
} from '@cornerstone/core/extension/module-extensions'
import type { WorkbenchCardTypeDefinition } from '@cornerstone/core/extension/module-extensions'
import { trimToUndefined } from '@cornerstone/core/utils/text'

/**
 * 工作台搭建器的数据模型与纯逻辑：表单草稿、configJson 互转、校验与提交载荷。
 *
 * <p>从 WorkbenchManagementView.vue 抽出，不持有响应式状态，页面只保留 ref/computed
 * 与事件编排，便于单独阅读与测试转换规则。</p>
 */

export interface KeyValueRow {
  key: string
  value: string
}

export interface CardEditItem {
  cardKey: string
  cardName: string
  cardType: string
  span: string
  sortNo: number
  status: string
  remark: string
  /** 可视化编辑中的 settings 草稿（含原配置未识别字段，保存时保留） */
  settings: Record<string, any>
  dataMode: string
  adapter: string
  endpointe: string
  method: string
  dataParams: KeyValueRow[]
  entryLabel: string
  entryTo: string
  entryQuery: KeyValueRow[]
  /** 原配置对象：保留未知的顶层/data/entry 字段，避免可视化编辑丢配置 */
  originalConfig: Record<string, any>
  originalData: Record<string, any>
  originalEntry: Record<string, any>
  /** 原 configJson 解析失败时的提示（打开旧坏配置时显示，保存会按表单重建） */
  configError: string
}

export interface WorkbenchForm {
  id: string
  workbenchCode: string
  workbenchName: string
  description: string
  isDefault: boolean
  status: string
  sortNo: number
  remark: string
  roleIds: string[]
  cards: CardEditItem[]
}

export interface SettingItemFieldDefinition {
  key: string
  label: string
  kind: string
  options?: Array<{ label: string; value: string }>
  placeholder?: string
}

export interface PaletteItem {
  type: string
  name: string
  label: string
  group: string
  description?: string
  icon?: any
}

export interface PaletteGroup {
  label: string
  items: PaletteItem[]
}

export type BuilderDragPayload =
  | { source: 'palette'; cardType: string }
  | { source: 'card'; index: number }

export const DRAG_PAYLOAD_MIME = 'application/x-workbench-card'
const PALETTE_GROUP_ORDER = ['图表组件', '功能组件']

/** 未选中卡片时的兜底对象：模板统一按非空字段取，避免每处都写空值分支 */
export const EMPTY_CARD: CardEditItem = {
  cardKey: '',
  cardName: '',
  cardType: '',
  span: '1',
  sortNo: 0,
  status: 'active',
  remark: '',
  settings: {},
  dataMode: 'none',
  adapter: '',
  endpointe: '',
  method: 'GET',
  dataParams: [],
  entryLabel: '',
  entryTo: '',
  entryQuery: [],
  originalConfig: {},
  originalData: {},
  originalEntry: {},
  configError: '',
}

export function createEmptyWorkbenchForm(): WorkbenchForm {
  return {
    id: '',
    workbenchCode: '',
    workbenchName: '',
    description: '',
    isDefault: false,
    status: 'active',
    sortNo: 10,
    remark: '',
    roleIds: [],
    cards: [],
  }
}

/** 编辑态：把列表摘要（含 configJson）展开为搭建器草稿 */
export function workbenchFormFromSummary(row: WorkbenchSummary): WorkbenchForm {
  return {
    id: row.id,
    workbenchCode: row.workbenchCode,
    workbenchName: row.workbenchName,
    description: row.description || '',
    isDefault: row.isDefault === true,
    status: row.status || 'active',
    sortNo: Number(row.sortNo ?? 0),
    remark: row.remark || '',
    roleIds: (row.roleIds || []).map((id) => String(id)),
    cards: (row.cards || []).map(cardDraftFromSummary),
  }
}

/** 组件面板展示名：去掉 label 里的英文类型后缀（如「指标卡 stat」→「指标卡」） */
function paletteNameOf(definition: WorkbenchCardTypeDefinition): string {
  const raw = (definition.label || definition.type || '').trim()
  const first = raw.split(/\s+/)[0]
  return first || raw
}

/** 按卡片类型注册表生成左侧组件面板分组，关键字命中标签/类型/描述/分组名 */
export function buildPaletteGroups(keywordInput: string): PaletteGroup[] {
  const keyword = keywordInput.trim().toLowerCase()
  const groups = new Map<string, PaletteItem[]>()
  for (const definition of workbenchCardTypeDefinitions()) {
    const group = (definition.group || '通用卡片').trim() || '通用卡片'
    const text = [definition.label, definition.type, definition.description, group]
      .filter(Boolean)
      .join(' ')
      .toLowerCase()
    if (keyword && !text.includes(keyword)) {
      continue
    }
    const items = groups.get(group) || []
    items.push({
      type: definition.type,
      name: paletteNameOf(definition),
      label: definition.label,
      group,
      description: definition.description,
      icon: definition.icon,
    })
    groups.set(group, items)
  }
  const groupOrderOf = (label: string) => {
    const index = PALETTE_GROUP_ORDER.indexOf(label)
    return index < 0 ? 100 : index
  }
  return Array.from(groups.entries())
    .sort((a, b) => groupOrderOf(a[0]) - groupOrderOf(b[0]))
    .map(([label, items]) => ({ label, items }))
}

/* ---------------- 配置对象与草稿互转 ---------------- */

function asObject(value: unknown): Record<string, any> {
  return value && typeof value === 'object' && !Array.isArray(value)
    ? (value as Record<string, any>)
    : {}
}

function parseConfigText(text?: string | null): {
  config: Record<string, any> | null
  error: string
} {
  if (!text || !text.trim()) {
    return { config: {}, error: '' }
  }
  try {
    const parsed = JSON.parse(text)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return { config: parsed as Record<string, any>, error: '' }
    }
  } catch {
    /* 下方统一返回错误 */
  }
  return { config: null, error: '不是合法的 JSON 对象' }
}

export function toKeyValueRows(value: unknown): KeyValueRow[] {
  const rows: KeyValueRow[] = []
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    return rows
  }
  for (const [key, item] of Object.entries(value as Record<string, unknown>)) {
    const text =
      item === null || item === undefined
        ? ''
        : typeof item === 'object'
          ? JSON.stringify(item)
          : String(item)
    rows.push({ key, value: text })
  }
  return rows
}

export function rowsToObject(rows: KeyValueRow[]): Record<string, any> {
  const result: Record<string, any> = {}
  for (const row of rows || []) {
    const key = (row.key || '').trim()
    if (key) {
      result[key] = row.value ?? ''
    }
  }
  return result
}

export function cardDraftFromSummary(card: WorkbenchCardSummary): CardEditItem {
  const parsed = parseConfigText(card.configJson)
  const originalConfig = parsed.config || {}
  const definition = getWorkbenchCardType(card.cardType)
  const defaults = definition?.defaultSettings ? definition.defaultSettings() : {}
  const settings = { ...defaults, ...asObject(originalConfig.settings) }
  const data = asObject(originalConfig.data)
  const entry = asObject(originalConfig.entry)
  const rawMode = typeof data.mode === 'string' && data.mode ? data.mode : 'none'
  const dataMode = ['none', 'adapter', 'request'].includes(rawMode) ? rawMode : 'none'
  const rawEndpoint =
    typeof data.endpointe === 'string'
      ? data.endpointe
      : typeof data.endpoint === 'string'
        ? data.endpoint
        : ''
  return {
    cardKey: card.cardKey,
    cardName: card.cardName,
    cardType: card.cardType,
    span: card.span || '1',
    sortNo: Number(card.sortNo ?? 0),
    status: card.status || 'active',
    remark: card.remark || '',
    settings,
    dataMode,
    adapter: typeof data.adapter === 'string' ? data.adapter : '',
    endpointe: rawEndpoint,
    method:
      typeof data.method === 'string' && data.method ? data.method.toUpperCase() : 'GET',
    dataParams: toKeyValueRows(data.params),
    entryLabel: typeof entry.label === 'string' ? entry.label : '',
    entryTo: typeof entry.to === 'string' ? entry.to : '',
    entryQuery: toKeyValueRows(entry.query),
    originalConfig,
    originalData: data,
    originalEntry: entry,
    configError: parsed.error,
  }
}

/** 生成同工作台内不重复的卡片键 */
export function nextCardKey(cards: CardEditItem[]): string {
  let index = cards.length + 1
  while (cards.some((card) => card.cardKey === `card-${index}`)) {
    index++
  }
  return `card-${index}`
}

export function newCardDraft(type = 'stat', cards: CardEditItem[] = []): CardEditItem {
  const definition = getWorkbenchCardType(type)
  const settings = definition?.defaultSettings ? definition.defaultSettings() : {}
  const sameTypeCount = cards.filter((card) => card.cardType === type).length
  const cardName = definition ? `${paletteNameOf(definition)} ${sameTypeCount + 1}` : '新卡片'
  const defaultSpan =
    type === 'bar' || type === 'line' || type === 'pie' || type === 'timeline' ? '2' : '1'
  return {
    cardKey: nextCardKey(cards),
    cardName,
    cardType: type,
    span: defaultSpan,
    sortNo: 10,
    status: 'active',
    remark: '',
    settings,
    dataMode: 'none',
    adapter: '',
    endpointe: '',
    method: 'GET',
    dataParams: [],
    entryLabel: '',
    entryTo: '',
    entryQuery: [],
    originalConfig: {},
    originalData: {},
    originalEntry: {},
    configError: '',
  }
}

export function cleanedSettings(card: CardEditItem): Record<string, any> {
  const result: Record<string, any> = {}
  for (const [key, value] of Object.entries(card.settings || {})) {
    if (value === null || value === undefined) {
      continue
    }
    if (typeof value === 'string') {
      if (value.trim()) {
        result[key] = value.trim()
      }
      continue
    }
    if (Array.isArray(value)) {
      const items: Array<Record<string, any>> = []
      for (const rawItem of value as unknown[]) {
        if (!rawItem || typeof rawItem !== 'object' || Array.isArray(rawItem)) {
          continue
        }
        const item: Record<string, any> = {}
        for (const [itemKey, itemValue] of Object.entries(rawItem as Record<string, any>)) {
          if (itemValue === null || itemValue === undefined) {
            continue
          }
          if (typeof itemValue === 'string') {
            if (itemValue.trim()) {
              item[itemKey] = itemValue.trim()
            }
            continue
          }
          item[itemKey] = itemValue
        }
        if (Object.keys(item).length > 0) {
          items.push(item)
        }
      }
      result[key] = items
      continue
    }
    result[key] = value
  }
  return result
}

/** 把可视化表单重新组装成 configJson 对应的对象；保留原配置未知的字段 */
export function buildCardConfig(card: CardEditItem): Record<string, any> {
  const settings = cleanedSettings(card)

  const data: Record<string, any> = { ...(card.originalData || {}) }
  delete data.endpointe
  delete data.endpoint
  delete data.adapter
  delete data.method
  delete data.params
  data.mode = card.dataMode || 'none'
  if (card.dataMode === 'adapter') {
    data.adapter = (card.adapter || '').trim()
    const parameters = rowsToObject(card.dataParams)
    if (Object.keys(parameters).length > 0) {
      data.params = parameters
    }
  } else if (card.dataMode === 'request') {
    data.endpointe = (card.endpointe || '').trim()
    data.method = (card.method || 'GET').toUpperCase()
    const parameters = rowsToObject(card.dataParams)
    if (Object.keys(parameters).length > 0) {
      data.params = parameters
    }
  }

  const entry: Record<string, any> = { ...(card.originalEntry || {}) }
  delete entry.label
  delete entry.to
  delete entry.query
  const label = (card.entryLabel || '').trim()
  const to = (card.entryTo || '').trim()
  const query = rowsToObject(card.entryQuery)
  if (label) {
    entry.label = label
  }
  if (to) {
    entry.to = to
  }
  if (Object.keys(query).length > 0) {
    entry.query = query
  }

  const config: Record<string, any> = {
    ...(card.originalConfig || {}),
    settings,
    data,
  }
  if (Object.keys(entry).length > 0) {
    config.entry = entry
  } else {
    delete config.entry
  }
  return config
}

export function cardConfigJson(card: CardEditItem): string {
  return JSON.stringify(buildCardConfig(card))
}

/* ---------------- 校验与提交载荷 ---------------- */

const CODE_PATTERN = /^[a-z0-9][a-z0-9-]{0,62}$/

export function validateWorkbenchForm(
  form: WorkbenchForm,
  mode: 'create' | 'edit'
): string | null {
  const code = form.workbenchCode.trim()
  if (mode === 'create') {
    if (!code) {
      return '请填写工作台编码'
    }
    if (!CODE_PATTERN.test(code)) {
      return '工作台编码仅支持小写字母、数字和中划线，且以字母或数字开头'
    }
  }
  if (!form.workbenchName.trim()) {
    return '请填写工作台名称'
  }
  const keys = new Set<string>()
  for (let i = 0; i < form.cards.length; i++) {
    const card = form.cards[i]
    const key = (card.cardKey || '').trim()
    if (!key) {
      return `第 ${i + 1} 张卡片的卡片键不能为空`
    }
    if (!CODE_PATTERN.test(key)) {
      return `第 ${i + 1} 张卡片的卡片键不合法：${key}（仅支持小写字母、数字和中划线）`
    }
    if (keys.has(key)) {
      return `卡片键在同一工作台内不能重复：${key}`
    }
    keys.add(key)
    if (!(card.cardName || '').trim()) {
      return `第 ${i + 1} 张卡片的名称不能为空`
    }
    if (!(card.cardType || '').trim()) {
      return `第 ${i + 1} 张卡片的类型不能为空`
    }
    if (card.dataMode === 'adapter' && !(card.adapter || '').trim()) {
      return `第 ${i + 1} 张卡片选了取数器模式，必须选择取数器 data.adapter`
    }
    if (card.dataMode === 'request') {
      const endpointe = (card.endpointe || '').trim()
      if (!endpointe) {
        return `第 ${i + 1} 张卡片选了接口请求模式，接口路径不能为空`
      }
      if (!endpointe.startsWith('/') || endpointe.startsWith('//')) {
        return `第 ${i + 1} 张卡片的接口路径必须是以 / 开头的站内相对路径`
      }
      const method = (card.method || 'GET').toUpperCase()
      if (method !== 'GET' && method !== 'POST') {
        return `第 ${i + 1} 张卡片的请求方法只支持 GET / POST`
      }
    }
    const entryTo = (card.entryTo || '').trim()
    if (entryTo && !entryTo.startsWith('/')) {
      return `第 ${i + 1} 张卡片的跳转路径必须是以 / 开头的站内路径`
    }
  }
  return null
}

export function cardPayload(card: CardEditItem): WorkbenchCardPayload {
  return {
    cardKey: card.cardKey.trim(),
    cardName: card.cardName.trim(),
    cardType: card.cardType.trim(),
    span: card.span || '1',
    configJson: cardConfigJson(card),
    sortNo: Number(card.sortNo ?? 0) || 0,
    status: card.status || 'active',
    remark: trimToUndefined(card.remark),
  }
}
