import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/**
 * 升级治理二期接口：项目台账、项目偏差登记、升级工单（状态机 + 核对清单签核）。
 * 大 ID 统一归一为字符串（雪花 ID 跨端精度规范）。
 */

export interface UpgradeProject {
  id: string
  projectCode: string
  projectName: string
  appVersion: number
  coreVersion: number
  lastUpgradeAt?: string | null
  status: string
  remark?: string | null
  deviationCount: number
  createdAt?: string | null
}

export interface UpgradeProjectSavePayload {
  projectCode: string
  projectName: string
  appVersion: number
  coreVersion: number
  status?: string
  remark?: string
}

export type UpgradeDeviationType = 'SCHEMA' | 'CONFIG' | 'CODE'

export interface UpgradeDeviation {
  id: string
  projectId: string
  deviationType: UpgradeDeviationType
  targetName: string
  description?: string | null
  createdAt?: string | null
}

export interface UpgradeDeviationSavePayload {
  deviationType: UpgradeDeviationType
  targetName: string
  description?: string
}

export type UpgradeOrderStatus =
  | 'CHECKLIST_PENDING'
  | 'CHECKLIST_DONE'
  | 'REPLAY_VERIFIED'
  | 'EXECUTED'
  | 'ACCEPTED'
  | 'CANCELLED'

export type UpgradeItemCheckResult = 'PENDING' | 'CONFIRMED' | 'RISKY' | 'WAIVED'

export interface UpgradeOrder {
  id: string
  projectId: string
  projectName: string
  fromAppVersion: number
  fromCoreVersion: number
  targetAppVersion: number
  targetCoreVersion: number
  status: UpgradeOrderStatus
  checklistDoneAt?: string | null
  replayVerifiedAt?: string | null
  executedAt?: string | null
  acceptedAt?: string | null
  cancelledAt?: string | null
  remark?: string | null
  itemTotal: number
  itemPending: number
  itemRisky: number
  createdAt?: string | null
}

export interface UpgradeOrderItem {
  id: string
  orderId: string
  track: string
  version: number
  title?: string | null
  category?: string | null
  seedTables?: string | null
  violations: number
  destructive: boolean
  checkResult: UpgradeItemCheckResult
  checkNote?: string | null
  checkedBy?: string | null
  checkedAt?: string | null
}

export interface UpgradeOrderDetail {
  order: UpgradeOrder
  items: UpgradeOrderItem[]
  deviations: UpgradeDeviation[]
}

export interface UpgradeOrderCreatePayload {
  projectId: string
  targetAppVersion: number
  targetCoreVersion: number
  remark?: string
}

export interface UpgradeOrderItemCheckPayload {
  checkResult: Exclude<UpgradeItemCheckResult, 'PENDING'>
  checkNote?: string
}

function normalizeProject(project: UpgradeProject): UpgradeProject {
  return {
    ...project,
    id: String(project.id),
    appVersion: project.appVersion ?? 0,
    coreVersion: project.coreVersion ?? 0,
    deviationCount: project.deviationCount ?? 0,
  }
}

function normalizeDeviation(deviation: UpgradeDeviation): UpgradeDeviation {
  return {
    ...deviation,
    id: String(deviation.id),
    projectId: String(deviation.projectId),
  }
}

function normalizeOrder(order: UpgradeOrder): UpgradeOrder {
  return {
    ...order,
    id: String(order.id),
    projectId: String(order.projectId),
    fromAppVersion: order.fromAppVersion ?? 0,
    fromCoreVersion: order.fromCoreVersion ?? 0,
    targetAppVersion: order.targetAppVersion ?? 0,
    targetCoreVersion: order.targetCoreVersion ?? 0,
    itemTotal: order.itemTotal ?? 0,
    itemPending: order.itemPending ?? 0,
    itemRisky: order.itemRisky ?? 0,
  }
}

function normalizeItem(item: UpgradeOrderItem): UpgradeOrderItem {
  return {
    ...item,
    id: String(item.id),
    orderId: String(item.orderId),
    violations: item.violations ?? 0,
    destructive: item.destructive === true,
    checkedBy: item.checkedBy == null ? null : String(item.checkedBy),
  }
}

function normalizeDetail(detail: UpgradeOrderDetail): UpgradeOrderDetail {
  return {
    order: normalizeOrder(detail.order),
    items: (detail.items || []).map(normalizeItem),
    deviations: (detail.deviations || []).map(normalizeDeviation),
  }
}

// ---------------------------------------------------------------- 项目台账

export function fetchUpgradeProjects(params?: { keyword?: string; status?: string }) {
  return requestGet<UpgradeProject[]>('/system/upgrade-projects', params).then((items) =>
    (items || []).map(normalizeProject)
  )
}

export function createUpgradeProject(payload: UpgradeProjectSavePayload) {
  return requestPost<UpgradeProject>('/system/upgrade-projects', payload).then(normalizeProject)
}

export function updateUpgradeProject(id: string, payload: UpgradeProjectSavePayload) {
  return requestPut<UpgradeProject>(`/system/upgrade-projects/${id}`, payload).then(normalizeProject)
}

export function deleteUpgradeProject(id: string) {
  return requestDelete<void>(`/system/upgrade-projects/${id}`)
}

// ---------------------------------------------------------------- 项目偏差登记

export function fetchUpgradeDeviations(projectId: string) {
  return requestGet<UpgradeDeviation[]>(`/system/upgrade-projects/${projectId}/deviations`).then(
    (items) => (items || []).map(normalizeDeviation)
  )
}

export function createUpgradeDeviation(projectId: string, payload: UpgradeDeviationSavePayload) {
  return requestPost<UpgradeDeviation>(
    `/system/upgrade-projects/${projectId}/deviations`,
    payload
  ).then(normalizeDeviation)
}

export function deleteUpgradeDeviation(projectId: string, deviationId: string) {
  return requestDelete<void>(`/system/upgrade-projects/${projectId}/deviations/${deviationId}`)
}

// ---------------------------------------------------------------- 升级工单

export function fetchUpgradeOrders(params?: { projectId?: string; status?: string }) {
  return requestGet<UpgradeOrder[]>('/system/upgrade-orders', params).then((items) =>
    (items || []).map(normalizeOrder)
  )
}

export function fetchUpgradeOrder(id: string) {
  return requestGet<UpgradeOrderDetail>(`/system/upgrade-orders/${id}`).then(normalizeDetail)
}

export function createUpgradeOrder(payload: UpgradeOrderCreatePayload) {
  return requestPost<UpgradeOrderDetail>('/system/upgrade-orders', payload).then(normalizeDetail)
}

export function checkUpgradeOrderItem(
  orderId: string,
  itemId: string,
  payload: UpgradeOrderItemCheckPayload
) {
  return requestPost<UpgradeOrderDetail>(
    `/system/upgrade-orders/${orderId}/items/${itemId}/check`,
    payload
  ).then(normalizeDetail)
}

export function advanceUpgradeOrder(orderId: string) {
  return requestPost<UpgradeOrderDetail>(`/system/upgrade-orders/${orderId}/advance`, {}).then(
    normalizeDetail
  )
}

export function cancelUpgradeOrder(orderId: string) {
  return requestPost<UpgradeOrderDetail>(`/system/upgrade-orders/${orderId}/cancel`, {}).then(
    normalizeDetail
  )
}
