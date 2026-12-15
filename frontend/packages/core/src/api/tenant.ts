import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/**
 * 机构（租户）接口。机构即多租户概念的落点，后端在阶段二A 已把 Institution 从
 * organization 包迁回底座 tenant 包，前端同步归属到底座，业务模块只引用这里的类型。
 * 路由前缀仍是 /organizations/*（后端接口路径未变）。
 */

/** 机构摘要（列表/下拉用；完整组织资料在「组织架构」页维护） */
export interface InstitutionSummary {
  id: string
  orgCode?: string | null
  orgName?: string | null
  shortName?: string | null
  status?: string | null
}

/** 组织下拉选项（只含下拉与回显需要的字段，对应数据源编码 organizations） */
export interface InstitutionOption {
  id: string
  orgCode?: string | null
  orgName?: string | null
}

/** 组织架构树节点；children 为空数组表示叶子 */
export interface InstitutionTreeNode {
  id: string
  parentId?: string | null
  orgCode?: string | null
  orgName?: string | null
  shortName?: string | null
  orgType?: string | null
  orgLevel?: number | null
  sortNo?: number | null
  status?: string | null
  contactName?: string | null
  contactPhone?: string | null
  address?: string | null
  remark?: string | null
  children?: InstitutionTreeNode[]
}

export interface InstitutionCreatePayload {
  orgCode?: string
  orgName: string
  shortName?: string
  contactName?: string
  contactPhone?: string
  provinceCode?: string
  cityCode?: string
  districtCode?: string
  address?: string
  timezone?: string
  status?: string
  openedAt?: string
  remark?: string
  parentId?: string | null
  orgType?: string
  sortNo?: number
}

export interface InstitutionUpdatePayload {
  orgName: string
  shortName?: string
  parentId?: string | null
  orgType?: string
  sortNo?: number
  status?: string
  contactName?: string
  contactPhone?: string
  address?: string
  remark?: string
}

export function fetchInstitutions() {
  return requestGet<InstitutionSummary[]>('/organizations/institutions')
}

/**
 * 组织下拉选项（登录即可）：平台管理员返回全量、其他账号只返回本机构。
 * 后端同一接口已登记为数据源 organizations，可在列表配置里直接引用。
 */
export function fetchInstitutionOptions(keyword?: string) {
  return requestGet<InstitutionOption[]>('/organizations/institutions/options', {
    keyword: keyword || undefined,
  })
}

export function fetchInstitutionTree(keyword?: string) {
  return requestGet<InstitutionTreeNode[]>('/organizations/institutions/tree', {
    keyword: keyword || undefined,
  })
}

export function createInstitution(payload: InstitutionCreatePayload) {
  return requestPost<InstitutionTreeNode>('/organizations/institutions', payload)
}

export function updateInstitution(id: string, payload: InstitutionUpdatePayload) {
  return requestPut<InstitutionTreeNode>(`/organizations/institutions/${id}`, payload)
}

/** 删除组织节点：存在下级、部门、用户或业务数据引用时后端会拒绝 */
export function deleteInstitution(id: string) {
  return requestDelete<null>(`/organizations/institutions/${id}`)
}

/** 部门树节点；children 为空数组表示叶子 */
export interface DepartmentTreeNode {
  id: string
  institutionId: string
  parentId?: string | null
  deptCode: string
  deptName: string
  deptPath?: string | null
  deptLevel?: number | null
  leaderUserId?: string | null
  /** 负责人展示名（服务端按 displayName → username 补齐；查不到账号时是「用户 #{id}」） */
  leaderName?: string | null
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  children?: DepartmentTreeNode[]
}

export interface DepartmentCreatePayload {
  institutionId?: string | null
  parentId?: string | null
  deptCode: string
  deptName: string
  leaderUserId?: string | null
  sortNo?: number
  status?: string
  remark?: string
}

export interface DepartmentUpdatePayload {
  /** 为空表示不换所属组织；显式传别的组织即把部门移到该组织（仅空部门可移动） */
  institutionId?: string | null
  deptName: string
  parentId?: string | null
  leaderUserId?: string | null
  sortNo?: number
  status?: string
  remark?: string
}

export function fetchDepartmentTree(institutionId?: string | null) {
  return requestGet<DepartmentTreeNode[]>('/organizations/departments/tree', {
    institutionId: institutionId || undefined,
  })
}

export function createDepartment(payload: DepartmentCreatePayload) {
  return requestPost<DepartmentTreeNode>('/organizations/departments', payload)
}

export function updateDepartment(id: string, payload: DepartmentUpdatePayload) {
  return requestPut<DepartmentTreeNode>(`/organizations/departments/${id}`, payload)
}

export function deleteDepartment(id: string) {
  return requestDelete<null>(`/organizations/departments/${id}`)
}
