import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/** 数据源配置项(管理视图) */
export interface DataSourceSummary {
  id: string
  sourceCode: string
  sourceName: string
  endpoint?: string | null
  method?: string | null
  valueKey?: string | null
  labelKey?: string | null
  paramDefs?: string | null
  sourceType: string
  dictType?: string | null
  description?: string | null
  status?: string | null
  remark?: string | null
}

/** 数据源定义(消费者视图:前端按编码取定义后,调 endpoint 并组装 {value,label}) */
export interface DataSourceDefinition {
  sourceCode: string
  sourceName: string
  endpoint?: string | null
  method?: string | null
  valueKey?: string | null
  labelKey?: string | null
  paramDefs?: string | null
  sourceType: string
  dictType?: string | null
}

export interface DataSourceCreatePayload {
  sourceCode: string
  sourceName: string
  endpoint?: string
  method?: string
  valueKey?: string
  labelKey?: string
  paramDefs?: string
  sourceType: string
  dictType?: string
  description?: string
  status: string
  remark?: string
}

export interface DataSourceUpdatePayload {
  sourceName: string
  endpoint?: string
  method?: string
  valueKey?: string
  labelKey?: string
  paramDefs?: string
  sourceType: string
  dictType?: string
  description?: string
  status: string
  remark?: string
}

function normalizeDataSource(item: DataSourceSummary): DataSourceSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchDataSources() {
  return requestGet<DataSourceSummary[]>('/system/data-sources').then((items) =>
    items.map(normalizeDataSource)
  )
}

export function createDataSource(payload: DataSourceCreatePayload) {
  return requestPost<DataSourceSummary>('/system/data-sources', payload).then(normalizeDataSource)
}

export function updateDataSource(id: string, payload: DataSourceUpdatePayload) {
  return requestPut<DataSourceSummary>(`/system/data-sources/${id}`, payload).then(
    normalizeDataSource
  )
}

export function deleteDataSource(id: string) {
  return requestDelete<void>(`/system/data-sources/${id}`)
}

/** 按编码批量取启用的数据源定义(通用组件消费,仅需登录) */
export function fetchDataSourceDefinitions(codes: string[]) {
  const unique = Array.from(new Set(codes.filter((code) => code && code.trim()))).join(',')
  if (!unique) {
    return Promise.resolve({} as Record<string, DataSourceDefinition>)
  }
  return requestGet<Record<string, DataSourceDefinition>>(`/system/data-sources/definitions`, {
    codes: unique,
  })
}
