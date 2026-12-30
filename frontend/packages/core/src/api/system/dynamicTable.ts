import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/** 动态单表登记（sys_dynamic_table）：物理表/只读视图登记后才能进对应通用通道 */
export interface DynamicTableSummary {
  id: string
  tableCode: string
  physicalTable: string
  tableName: string
  /** 对象类型：TABLE=物理表（动态数据接口），VIEW_READONLY=只读视图（通用列表零代码查询） */
  tableKind?: string | null
  status: string
  remark?: string | null
  /** 表/视图字段数；结构异常时为 null */
  columnCount?: number | null
  /** 表/视图结构校验错误；正常时为 null */
  schemaError?: string | null
  createdAt?: string | null
  updatedAt?: string | null
}

export interface DynamicTableAvailable {
  tableName: string
  tableComment?: string | null
  registered: boolean
  /** 是否是视图：true 只能按只读视图登记（VIEW_READONLY） */
  view?: boolean
}

export interface DynamicTableColumn {
  columnName: string
  prop: string
  label?: string | null
  dataType: string
  columnType?: string | null
  nullable: boolean
  primaryKey: boolean
  autoIncrement: boolean
  hasDefault: boolean
  maxLength?: number | null
  numericPrecision?: number | null
  numericScale?: number | null
  reserved: boolean
  supported: boolean
  searchable: boolean
  sortable: boolean
  filterable: boolean
  writable: boolean
}

export interface DynamicTableCreatePayload {
  tableCode: string
  physicalTable: string
  tableName: string
  /** 对象类型；缺省 TABLE */
  tableKind?: string
  remark?: string
}

export interface DynamicTableUpdatePayload {
  tableName: string
  remark?: string
}

function normalizeDynamicTable(item: DynamicTableSummary): DynamicTableSummary {
  return { ...item, id: String(item.id) }
}

export function fetchDynamicTables() {
  return requestGet<DynamicTableSummary[]>('/system/dynamic-tables').then((items) =>
    items.map(normalizeDynamicTable)
  )
}

/** 当前库可登记的物理表（含已登记标记，用于登记弹窗过滤） */
export function fetchAvailableDynamicTables() {
  return requestGet<DynamicTableAvailable[]>('/system/dynamic-tables/available')
}

/** 按 INFORMATION_SCHEMA 实时读取登记表的字段结构 */
export function fetchDynamicTableColumns(id: string) {
  return requestGet<DynamicTableColumn[]>(`/system/dynamic-tables/${id}/columns`)
}

export function createDynamicTable(payload: DynamicTableCreatePayload) {
  return requestPost<DynamicTableSummary>('/system/dynamic-tables', payload).then(
    normalizeDynamicTable
  )
}

export function updateDynamicTable(id: string, payload: DynamicTableUpdatePayload) {
  return requestPut<DynamicTableSummary>(`/system/dynamic-tables/${id}`, payload).then(
    normalizeDynamicTable
  )
}

export function updateDynamicTableStatus(id: string, status: string) {
  return requestPut<DynamicTableSummary>(`/system/dynamic-tables/${id}/status`, { status }).then(
    normalizeDynamicTable
  )
}

/** 只删登记，不删物理表和数据 */
export function deleteDynamicTable(id: string) {
  return requestDelete<void>(`/system/dynamic-tables/${id}`)
}

/** 数据范围资源收窄方式（与后端 DataScopeColumnMode 一致） */
export type DynamicDataScopeMode = 'DIRECT' | 'INCLUDING_NULL' | 'WITH_ALL_SENTINEL'

export interface DynamicDataScopeDimension {
  dimensionKey: string
  dimensionLabel: string
  supportedModes: DynamicDataScopeMode[]
}

export interface DynamicDataScopeBinding {
  dimensionKey: string
  column: string
  mode: DynamicDataScopeMode
  sentinelValue?: number | null
}

export interface DynamicDataScopeConfig {
  tableId: string
  tableCode: string
  physicalTable: string
  tableName: string
  resourceKey: string
  label: string
  configured: boolean
  dimensions: DynamicDataScopeDimension[]
  /** 物理表中可选的数字列 */
  columns: DynamicTableColumn[]
  bindings: DynamicDataScopeBinding[]
}

export interface DataScopeResourceSummary {
  resourceKey: string
  label: string
  dynamicTable: boolean
  configured: boolean
  effectiveBindings: DynamicDataScopeBinding[]
}

export interface DynamicDataScopeSavePayload {
  bindings: Array<{
    dimensionKey: string
    column: string
    mode: DynamicDataScopeMode
    sentinelValue?: number | null
  }>
}

function normalizeDynamicDataScope(config: DynamicDataScopeConfig): DynamicDataScopeConfig {
  return {
    ...config,
    tableId: config.tableId == null ? '' : String(config.tableId),
    bindings: config.bindings || [],
  }
}

/** 读取动态表的数据范围配置：维度目录、可选数字列与当前绑定 */
export function fetchDynamicTableDataScope(id: string) {
  return requestGet<DynamicDataScopeConfig>(`/system/dynamic-tables/${id}/data-scope`).then(
    normalizeDynamicDataScope
  )
}

/** 整体替换动态表的维度绑定；保存后通用单表接口立即按新配置过滤 */
export function saveDynamicTableDataScope(id: string, payload: DynamicDataScopeSavePayload) {
  return requestPut<DynamicDataScopeConfig>(
    `/system/dynamic-tables/${id}/data-scope`,
    payload
  ).then(normalizeDynamicDataScope)
}

/** 清除数据范围配置；清除后该表恢复不做行级过滤 */
export function clearDynamicTableDataScope(id: string) {
  return requestDelete<void>(`/system/dynamic-tables/${id}/data-scope`)
}

/** 全部可配置数据范围资源（业务表资源 + 已登记动态表） */
export function fetchDataScopeResources() {
  return requestGet<DataScopeResourceSummary[]>('/system/data-scope-resources')
}

/** 按资源键读取数据范围配置：可选维度、数字列与当前绑定 */
export function fetchDataScopeConfig(resourceKey: string) {
  return requestGet<DynamicDataScopeConfig>(
    `/system/data-scope-resources/${encodeURIComponent(resourceKey)}`
  ).then(normalizeDynamicDataScope)
}

/** 按资源键整体替换维度绑定；保存后立即生效 */
export function saveDataScopeConfig(resourceKey: string, payload: DynamicDataScopeSavePayload) {
  return requestPut<DynamicDataScopeConfig>(
    `/system/data-scope-resources/${encodeURIComponent(resourceKey)}`,
    payload
  ).then(normalizeDynamicDataScope)
}

/** 按资源键清除配置：仅动态表支持，清除后恢复不做行级过滤 */
export function clearDataScopeConfig(resourceKey: string) {
  return requestDelete<void>(`/system/data-scope-resources/${encodeURIComponent(resourceKey)}`)
}
