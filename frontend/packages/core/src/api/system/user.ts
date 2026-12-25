import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { PageParams, PageResult } from '@cornerstone/core/api/common'

export interface SystemUserSummary {
  id: string
  institutionId: string
  departmentId?: string | null
  departmentName?: string | null
  username: string
  displayName: string
  phone?: string | null
  status?: string | null
  passwordResetRequired?: boolean | null
  forceChangePassword?: boolean | null
  lastLoginAt?: string | null
  remark?: string | null
  roleIds: string[]
  roleCodes: string[]
  /** 角色名称，与 roleCodes 一一对应；列表页给业务人员看名字，编码只留给管理员 */
  roleNames: string[]
  /** 注册来源：ADMIN(后台创建) / WECHAT_MINIAPP(小程序自助注册) / INVITATION_CODE(邀请码注册) */
  registerSource?: string | null
}

export interface SystemUserCreatePayload {
  institutionId: string
  departmentId?: string | null
  username: string
  displayName: string
  phone?: string
  initialPassword?: string
  status?: string
  remark?: string
}

export interface SystemUserUpdatePayload {
  institutionId: string
  departmentId?: string | null
  displayName: string
  phone?: string
  status: string
  remark?: string
}

export interface ResetPasswordResponse {
  userId: string
  initialPassword: string
  passwordResetRequired?: boolean | null
}

export interface UserRoleUpdatePayload {
  roleIds: string[]
}

function normalizeUser(user: SystemUserSummary): SystemUserSummary {
  return {
    ...user,
    departmentId:
      user.departmentId === null || user.departmentId === undefined
        ? null
        : String(user.departmentId),
    roleIds: (user.roleIds || []).map((item) => String(item)),
    roleCodes: user.roleCodes || [],
    roleNames: user.roleNames || [],
  }
}

export function fetchSystemUsers() {
  return requestGet<SystemUserSummary[]>('/system/users').then((items) => items.map(normalizeUser))
}

export interface SystemUserPageParams extends PageParams {
  keyword?: string
  status?: string
  institutionId?: string
  /** 部门 ID，后端按 dept_path 展开下级部门 */
  departmentId?: string
  /** 只看未分配部门的账号；与 departmentId 互斥，优先级更高 */
  unassignedDepartment?: boolean
  /** 注册来源：小程序账号页固定传 WECHAT_MINIAPP */
  registerSource?: string
}

export function fetchSystemUserPage(params: SystemUserPageParams) {
  return requestGet<PageResult<SystemUserSummary>>('/system/users/page', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeUser),
    })
  )
}

export function createSystemUser(payload: SystemUserCreatePayload) {
  return requestPost<SystemUserSummary>('/system/users', payload).then(normalizeUser)
}

export function updateSystemUser(id: string, payload: SystemUserUpdatePayload) {
  return requestPut<SystemUserSummary>(`/system/users/${id}`, payload).then(normalizeUser)
}

export function resetSystemUserPassword(id: string) {
  return requestPost<ResetPasswordResponse>(`/system/users/${id}/reset-password`, {})
}

export function updateSystemUserRoles(id: string, payload: UserRoleUpdatePayload) {
  return requestPost<SystemUserSummary>(`/system/users/${id}/roles`, payload).then(normalizeUser)
}

/** 注销账号:物理删除账号行及其角色关联、注册凭证,业务档案解绑归属,不可恢复 */
export function deregisterSystemUser(id: string) {
  return requestDelete<null>(`/system/users/${id}`)
}
