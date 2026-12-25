import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

// ==================== 工作台配置 ====================

/** 卡片的配置结构：settings 是类型专属设置，data 是取数方式，entry 是卡面跳转入口（开发看这里就知道点去哪） */
export interface WorkbenchCardConfig {
  settings?: Record<string, unknown>
  data?: {
    mode: WorkbenchDataMode
    adapter?: string
    /** 站内接口路径（mode=request 时必填，相对 /api）；后端兼容 endpoint 与旧拼写 endpointe */
    endpoint?: string
    endpointe?: string
    method?: 'GET' | 'POST' | string
    params?: Record<string, unknown>
  }
  entry?: {
    label?: string
    to?: string
    query?: Record<string, unknown>
  }
}

export type WorkbenchDataMode = 'none' | 'request' | 'adapter'

export interface WorkbenchCardSummary {
  id: string
  workbenchId: string
  cardKey: string
  cardName: string
  cardType: string
  /** 宽度档：1 单列 / 2 双列 / full 整行 */
  span: string
  configJson: string
  sortNo?: number | null
  status?: string | null
  remark?: string | null
}

export interface WorkbenchSummary {
  id: string
  workbenchCode: string
  workbenchName: string
  description?: string | null
  isDefault?: boolean | null
  status?: string | null
  sortNo?: number | null
  remark?: string | null
  cards: WorkbenchCardSummary[]
  roleIds: string[]
}

/** 运行侧视图：当前用户可用的工作台 + 本人布局 */
export interface WorkbenchMine {
  id: string
  workbenchCode: string
  workbenchName: string
  description?: string | null
  isDefault?: boolean | null
  sortNo?: number | null
  cards: WorkbenchCardSummary[]
  layoutJson?: string | null
}

export interface WorkbenchCardPayload {
  cardKey: string
  cardName: string
  cardType: string
  span: string
  configJson: string
  sortNo?: number
  status?: string
  remark?: string
}

export interface WorkbenchCreatePayload {
  workbenchCode: string
  workbenchName: string
  description?: string
  isDefault?: boolean
  status?: string
  sortNo?: number
  remark?: string
  cards: WorkbenchCardPayload[]
  roleIds: string[]
}

export interface WorkbenchUpdatePayload {
  workbenchName: string
  description?: string
  isDefault?: boolean
  status?: string
  sortNo?: number
  remark?: string
  /** 传 null/undefined 表示不替换卡片（后端按原样保留） */
  cards?: WorkbenchCardPayload[] | null
  roleIds?: string[] | null
}

function normalizeWorkbenchCard(item: WorkbenchCardSummary): WorkbenchCardSummary {
  return {
    ...item,
    id: String(item.id),
    workbenchId: String(item.workbenchId),
    span: item.span == null ? '1' : String(item.span),
    configJson: item.configJson || '{}',
  }
}

function normalizeWorkbench(item: WorkbenchSummary): WorkbenchSummary {
  return {
    ...item,
    id: String(item.id),
    isDefault: item.isDefault === true,
    cards: (item.cards || []).map(normalizeWorkbenchCard),
    roleIds: (item.roleIds || []).map((id) => String(id)),
  }
}

function normalizeWorkbenchMine(item: WorkbenchMine): WorkbenchMine {
  return {
    ...item,
    id: String(item.id),
    isDefault: item.isDefault === true,
    cards: (item.cards || []).map(normalizeWorkbenchCard),
    layoutJson: item.layoutJson ?? null,
  }
}

/** 当前用户可用工作台（按角色请求期解析、去重按优先级排序），附带卡片与本人布局 */
export function fetchMyWorkbenches() {
  return requestGet<WorkbenchMine[]>('/system/workbenches/mine').then((items) =>
    (items || []).map(normalizeWorkbenchMine)
  )
}

/** 按编码取当前用户可访问的工作台完整定义 */
export function fetchWorkbenchByCode(workbenchCode: string) {
  return requestGet<WorkbenchSummary>(
    `/system/workbenches/code/${encodeURIComponent(workbenchCode)}`
  ).then(normalizeWorkbench)
}

/** 管理页：全部工作台配置（含卡片与角色绑定） */
export function fetchWorkbenches() {
  return requestGet<WorkbenchSummary[]>('/system/workbenches').then((items) =>
    (items || []).map(normalizeWorkbench)
  )
}

export function fetchWorkbenchDetail(id: string) {
  return requestGet<WorkbenchSummary>(`/system/workbenches/${encodeURIComponent(id)}`).then(
    normalizeWorkbench
  )
}

export function createWorkbench(payload: WorkbenchCreatePayload) {
  return requestPost<WorkbenchSummary>('/system/workbenches', payload).then(normalizeWorkbench)
}

export function updateWorkbench(id: string, payload: WorkbenchUpdatePayload) {
  return requestPut<WorkbenchSummary>(
    `/system/workbenches/${encodeURIComponent(id)}`,
    payload
  ).then(normalizeWorkbench)
}

/** 默认工作台不允许删除；删除时连同卡片与角色绑定一起清掉 */
export function deleteWorkbench(id: string) {
  return requestDelete<void>(`/system/workbenches/${encodeURIComponent(id)}`)
}

/** 保存当前用户在某个工作台上的个人布局（order/hidden 卡片键数组） */
export function saveMyWorkbenchLayout(workbenchCode: string, layoutJson: string) {
  return requestPut<string>(`/auth/workbench/code/${encodeURIComponent(workbenchCode)}/my-layout`, {
    layoutJson,
  })
}
