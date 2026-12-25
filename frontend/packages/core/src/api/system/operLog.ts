import { requestGet } from '@cornerstone/core/api/request'
import type { PageParams, PageResult } from '@cornerstone/core/api/common'

// ==================== 操作留痕日志 ====================

export interface OperLogSummary {
  id: string
  traceId?: string | null
  userId?: string | null
  username?: string | null
  orgId?: string | null
  portal?: string | null
  /** 登录渠道（password/wechat_miniapp/第三方渠道编码；非登录操作为空） */
  loginProvider?: string | null
  operation?: string | null
  actionType?: string | null
  method?: string | null
  path?: string | null
  clientIp?: string | null
  userAgent?: string | null
  params?: string | null
  errorMsg?: string | null
  success?: boolean | null
  durationMs?: number | null
  createdAt?: string | null
}

export interface OperLogPageParams extends PageParams {
  username?: string
  actionType?: string
  portal?: string
  /** 登录渠道精确匹配（password/wechat_miniapp/第三方渠道编码） */
  loginProvider?: string
  operation?: string
  success?: boolean
  beginTime?: string
  endTime?: string
}

function normalizeOperLog(item: OperLogSummary): OperLogSummary {
  return {
    ...item,
    id: String(item.id),
    userId: item.userId === null || item.userId === undefined ? null : String(item.userId),
    orgId: item.orgId === null || item.orgId === undefined ? null : String(item.orgId),
  }
}

export function fetchOperLogs(params: OperLogPageParams) {
  return requestGet<PageResult<OperLogSummary>>('/system/operlogs', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeOperLog),
    })
  )
}
