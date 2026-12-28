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
  /** 左树复合节点键(inst:{id}/dept:{id}/unassigned:{id})，与平铺参数并存、有值时优先 */
  scopeKey?: string
  /** 注册来源：小程序账号页固定传 WECHAT_MINIAPP */
  registerSource?: string
}

/** 用户范围树节点：机构+部门后端一次合成，id 是复合键兼 scopeKey 回传值 */
export interface UserScopeTreeNode {
  id: string
  parentId: string | null
  label: string
  nodeType: 'institution' | 'department' | 'unassigned'
  /** 节点所属机构 ID；新建用户的默认归属取它 */
  institutionId: string
}

/** 左树数据一次取全；组树由前端按 id/parentId 完成，虚拟「未分配部门」节点后端已合成 */
export function fetchUserScopeTree() {
  return requestGet<UserScopeTreeNode[]>('/system/users/scope-tree')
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
