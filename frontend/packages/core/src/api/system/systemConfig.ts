import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { PageParams, PageResult } from '@cornerstone/core/api/common'

export interface SystemConfigSummary {
  id: string
  configKey: string
  configValue: string
  valueType?: string | null
  configGroup?: string | null
  displayName?: string | null
  description?: string | null
  defaultValue?: string | null
  isSystem?: boolean | null
  sortOrder?: number | null
  status?: string | null
}

export interface SystemConfigCreatePayload {
  configKey: string
  configValue: string
  valueType: string
  configGroup: string
  displayName: string
  description?: string
  defaultValue?: string
  isSystem: boolean
  sortOrder: number
  status: string
}

export interface SystemConfigUpdatePayload {
  configValue: string
  displayName: string
  description?: string
  sortOrder: number
  status: string
}

function normalizeSystemConfig(item: SystemConfigSummary): SystemConfigSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchSystemConfigs() {
  return requestGet<SystemConfigSummary[]>('/system/config').then((items) =>
    items.map(normalizeSystemConfig)
  )
}

export interface SystemConfigPageParams extends PageParams {
  keyword?: string
  configGroup?: string
  status?: string
}

export function fetchSystemConfigPage(params: SystemConfigPageParams) {
  return requestGet<PageResult<SystemConfigSummary>>('/system/config/page', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeSystemConfig),
    })
  )
}

export function createSystemConfig(payload: SystemConfigCreatePayload) {
  return requestPost<SystemConfigSummary>('/system/config', payload).then(normalizeSystemConfig)
}

export function updateSystemConfig(id: string, payload: SystemConfigUpdatePayload) {
  return requestPut<SystemConfigSummary>(`/system/config/${id}`, payload).then(
    normalizeSystemConfig
  )
}

export function deleteSystemConfig(id: string) {
  return requestDelete<void>(`/system/config/${id}`)
}

export function batchDeleteSystemConfigs(ids: string[]) {
  return requestPost<null>('/system/config/batch-delete', { ids })
}
