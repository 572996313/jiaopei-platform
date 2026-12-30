import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/**
 * 升级治理接口：二期项目台账、项目偏差登记、升级工单（状态机 + 核对清单签核）；
 * 三期监督看板、巡检、检查规则与种子表清单维护。大 ID 统一归一为字符串（雪花 ID 跨端精度规范）。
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

// ---------------------------------------------------------------- 监督看板与巡检（三期）

export type UpgradeFindingLevel = 'WARN' | 'INFO'

export interface UpgradeFinding {
  code: string
  level: UpgradeFindingLevel
  title: string
  detail: string
  projectId?: string | null
  orderId?: string | null
}

export interface UpgradeProjectLag {
  projectId: string
  projectCode: string
  projectName: string
  appVersion: number
  coreVersion: number
  appLagCount: number
  coreLagCount: number
  lastUpgradeAt?: string | null
}

export interface UpgradeOpenOrder {
  orderId: string
  projectId: string
  projectName: string
  status: UpgradeOrderStatus
  targetAppVersion: number
  targetCoreVersion: number
  itemTotal: number
  itemPending: number
  itemRisky: number
  ageDays: number
  overdue: boolean
  createdAt?: string | null
}

export interface UpgradeViolationMigration {
  archiveId: string
  track: string
  version: number
  fileName: string
  title?: string | null
  category?: string | null
  violations: number
  violationDetail?: string | null
  destructive: boolean
}

export interface UpgradeInspection {
  id: string
  runAt?: string | null
  triggerType: 'MANUAL' | 'SCHEDULED' | string
  findingCount: number
  warnCount: number
  summary?: string | null
  findings: UpgradeFinding[]
}

export interface UpgradeDashboard {
  archiveTotal: number
  archiveViolationCount: number
  archiveDestructiveCount: number
  latestAppVersion: number
  latestCoreVersion: number
  projectTotal: number
  activeProjectCount: number
  laggingProjectCount: number
  openOrderCount: number
  overdueOrderCount: number
  ruleTotal: number
  ruleDisabledCount: number
  seedTableCount: number
  latestInspection?: UpgradeInspection | null
  findings: UpgradeFinding[]
  laggingProjects: UpgradeProjectLag[]
  openOrders: UpgradeOpenOrder[]
  violationMigrations: UpgradeViolationMigration[]
}

function normalizeFinding(finding: UpgradeFinding): UpgradeFinding {
  return {
    ...finding,
    projectId: finding.projectId == null ? null : String(finding.projectId),
    orderId: finding.orderId == null ? null : String(finding.orderId),
  }
}

function normalizeInspection(inspection: UpgradeInspection): UpgradeInspection {
  return {
    ...inspection,
    id: String(inspection.id),
    findingCount: inspection.findingCount ?? 0,
    warnCount: inspection.warnCount ?? 0,
    findings: (inspection.findings || []).map(normalizeFinding),
  }
}

function normalizeDashboard(dashboard: UpgradeDashboard): UpgradeDashboard {
  return {
    ...dashboard,
    latestInspection: dashboard.latestInspection
      ? normalizeInspection(dashboard.latestInspection)
      : null,
    findings: (dashboard.findings || []).map(normalizeFinding),
    laggingProjects: (dashboard.laggingProjects || []).map((row) => ({
      ...row,
      projectId: String(row.projectId),
    })),
    openOrders: (dashboard.openOrders || []).map((row) => ({
      ...row,
      orderId: String(row.orderId),
      projectId: String(row.projectId),
      itemTotal: row.itemTotal ?? 0,
      itemPending: row.itemPending ?? 0,
      itemRisky: row.itemRisky ?? 0,
      ageDays: row.ageDays ?? 0,
      overdue: row.overdue === true,
    })),
    violationMigrations: (dashboard.violationMigrations || []).map((row) => ({
      ...row,
      archiveId: String(row.archiveId),
      violations: row.violations ?? 0,
      destructive: row.destructive === true,
    })),
  }
}

export function fetchUpgradeDashboard() {
  return requestGet<UpgradeDashboard>('/system/upgrade-dashboard').then(normalizeDashboard)
}

export function runUpgradeInspection() {
  return requestPost<UpgradeInspection>('/system/upgrade-dashboard/inspections', {}).then(
    normalizeInspection
  )
}

export function fetchUpgradeInspections(limit = 20) {
  return requestGet<UpgradeInspection[]>('/system/upgrade-dashboard/inspections', { limit }).then(
    (items) => (items || []).map(normalizeInspection)
  )
}

// ---------------------------------------------------------------- 检查规则与种子表清单（三期）

export type UpgradeRuleSeverity = 'BLOCK' | 'WARN'

export interface UpgradeRule {
  id: string
  ruleKey: string
  ruleName: string
  description?: string | null
  severity: UpgradeRuleSeverity
  enabled: boolean
  sortNo: number
  remark?: string | null
  updatedAt?: string | null
}

export interface UpgradeRuleSavePayload {
  ruleName: string
  description?: string
  severity?: UpgradeRuleSeverity
  enabled?: boolean
  sortNo?: number
  remark?: string
}

export interface UpgradeSeedTable {
  id: string
  tableName: string
  description?: string | null
  createdAt?: string | null
}

export interface UpgradeSeedTableSavePayload {
  tableName: string
  description?: string
}

function normalizeRule(rule: UpgradeRule): UpgradeRule {
  return {
    ...rule,
    id: String(rule.id),
    enabled: rule.enabled === true,
    sortNo: rule.sortNo ?? 0,
  }
}

function normalizeSeedTable(row: UpgradeSeedTable): UpgradeSeedTable {
  return { ...row, id: String(row.id) }
}

export function fetchUpgradeRules() {
  return requestGet<UpgradeRule[]>('/system/upgrade-rules').then((items) =>
    (items || []).map(normalizeRule)
  )
}

export function updateUpgradeRule(id: string, payload: UpgradeRuleSavePayload) {
  return requestPut<UpgradeRule>(`/system/upgrade-rules/${id}`, payload).then(normalizeRule)
}

export function fetchUpgradeSeedTables() {
  return requestGet<UpgradeSeedTable[]>('/system/upgrade-rules/seed-tables').then((items) =>
    (items || []).map(normalizeSeedTable)
  )
}

export function createUpgradeSeedTable(payload: UpgradeSeedTableSavePayload) {
  return requestPost<UpgradeSeedTable>('/system/upgrade-rules/seed-tables', payload).then(
    normalizeSeedTable
  )
}

export function deleteUpgradeSeedTable(id: string) {
  return requestDelete<void>(`/system/upgrade-rules/seed-tables/${id}`)
}
