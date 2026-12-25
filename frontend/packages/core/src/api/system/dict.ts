import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

export interface DictTypeSummary {
  id: string
  typeCode: string
  typeName: string
  /** 字典分类(展示文本,可空;管理页按业务域归类) */
  category?: string | null
  status?: string | null
  remark?: string | null
  /** 条目数量(列表接口一次带回,避免逐类型补查) */
  itemCount?: number
  /** 搜索时命中的条目;普通列表为空 */
  matchedItems?: DictItemSummary[]
}

export interface DictItemSummary {
  id: string
  typeId: string
  itemCode: string
  itemName: string
  itemValue: string
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  /** 标签颜色；空表示该条目默认不渲染成标签 */
  tagType?: DictTagType | null
}

/** 与 Element Plus 的 el-tag type 对齐；字典条目提供默认值，列表配置 tagTypeMap 可覆盖 */
export type DictTagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export interface DictOptionGroupSummary {
  typeCode: string
  typeName: string
  items: DictItemSummary[]
}

/** 字典引用位置：列表列/筛选、旧表单、通用表单字段或选项数据源 */
export interface DictUsageSummary {
  sourceType: string
  sourceTypeName: string
  configId?: string | null
  sourceCode?: string | null
  sourceName?: string | null
  menuCode?: string | null
  status?: string | null
  location?: string | null
}

export interface DictTypeCreatePayload {
  typeCode: string
  typeName: string
  category?: string
  status?: string
  remark?: string
}

export interface DictTypeUpdatePayload {
  typeName: string
  category?: string
  status: string
  remark?: string
}

export interface DictItemCreatePayload {
  typeId: string
  itemCode: string
  itemName: string
  itemValue: string
  sortNo?: number
  status?: string
  tagType?: DictTagType | null
  remark?: string
}

export interface DictItemUpdatePayload {
  itemName: string
  itemValue: string
  sortNo?: number
  status: string
  tagType?: DictTagType | null
  remark?: string
}

function normalizeDictType(item: DictTypeSummary): DictTypeSummary {
  return {
    ...item,
    id: String(item.id),
    itemCount: Number(item.itemCount ?? 0),
    matchedItems: (item.matchedItems || []).map(normalizeDictItem),
  }
}

function normalizeDictItem(item: DictItemSummary): DictItemSummary {
  return {
    ...item,
    id: String(item.id),
    typeId: String(item.typeId),
  }
}

export function fetchSystemDictTypes() {
  return requestGet<DictTypeSummary[]>('/system/dicts/types').then((items) =>
    items.map(normalizeDictType)
  )
}

/** 字典管理页搜索:同时匹配类型编码/名称/备注与条目编码/名称/值 */
export function searchSystemDictTypes(keyword: string) {
  return requestGet<DictTypeSummary[]>('/system/dicts/types/search', { keyword }).then((items) =>
    items.map(normalizeDictType)
  )
}

export function fetchSystemDictItems(typeCode: string) {
  return requestGet<DictItemSummary[]>(`/system/dicts/types/${typeCode}/items`).then((items) =>
    items.map(normalizeDictItem)
  )
}

/** 字典引用位置：字典管理页「查看引用」抽屉与删除守卫共用 */
export function fetchDictTypeUsages(typeCode: string) {
  return requestGet<DictUsageSummary[]>(
    `/system/dicts/types/${encodeURIComponent(typeCode)}/usages`
  ).then((items) =>
    items.map((item) => ({
      ...item,
      configId: item.configId != null ? String(item.configId) : null,
    }))
  )
}

export function fetchDictOptions(typeCodes?: string[]) {
  const query =
    typeCodes && typeCodes.length > 0
      ? `?typeCodes=${typeCodes.map((code) => encodeURIComponent(code)).join(',')}`
      : ''
  return requestGet<DictOptionGroupSummary[]>(`/system/dicts/options${query}`).then((groups) =>
    groups.map((group) => ({
      ...group,
      items: (group.items || []).map(normalizeDictItem),
    }))
  )
}

export function createSystemDictType(payload: DictTypeCreatePayload) {
  return requestPost<DictTypeSummary>('/system/dicts/types', payload).then(normalizeDictType)
}

export function updateSystemDictType(id: string, payload: DictTypeUpdatePayload) {
  return requestPut<DictTypeSummary>(`/system/dicts/types/${id}`, payload).then(normalizeDictType)
}

export function deleteSystemDictType(id: string) {
  return requestDelete<void>(`/system/dicts/types/${id}`)
}

export function createSystemDictItem(payload: DictItemCreatePayload) {
  return requestPost<DictItemSummary>('/system/dicts/items', payload).then(normalizeDictItem)
}

export function updateSystemDictItem(id: string, payload: DictItemUpdatePayload) {
  return requestPut<DictItemSummary>(`/system/dicts/items/${id}`, payload).then(normalizeDictItem)
}

export function deleteSystemDictItem(id: string) {
  return requestDelete<void>(`/system/dicts/items/${id}`)
}
