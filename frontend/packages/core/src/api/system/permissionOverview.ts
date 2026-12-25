import { requestGet } from '@cornerstone/core/api/request'

export interface PermissionEndpointInfo {
  method: string
  path: string
  summary?: string | null
}

export interface PermissionRoleRef {
  roleId: string
  roleCode: string
  roleName: string
  /** 该角色在「预设权限」里直接勾了这个码(sys_role.permission_codes CSV) */
  fromPreset: boolean
  /** 该角色通过勾选携带此码的菜单节点获得授权 */
  fromMenuNode: boolean
  /** 该角色通过页面功能获得授权（功能携带同一旧权限码） */
  fromFeature: boolean
}

export interface PermissionMenuNodeRef {
  menuId: string
  menuName: string
  menuCode: string
}

export interface PermissionConfigButtonRef {
  resourceCode: string
  resourceName: string
  action: string
  label: string
  position: string
}

export interface PermissionUsage {
  code: string
  endpoints: PermissionEndpointInfo[]
  roles: PermissionRoleRef[]
  menuNodes: PermissionMenuNodeRef[]
  configButtons: PermissionConfigButtonRef[]
}

export interface UnregisteredPermission {
  code: string
  roles: PermissionRoleRef[]
  menuNodes: PermissionMenuNodeRef[]
  configButtons: PermissionConfigButtonRef[]
}

export interface PermissionOverview {
  permissions: PermissionUsage[]
  unregistered: UnregisteredPermission[]
}

export function fetchPermissionOverview() {
  return requestGet<PermissionOverview>('/system/permission-overview')
}

/** 功能绑定的接口（通用列表资源按 resource:{资源编码} 计一条） */
export interface FeatureBoundApi {
  handlerKey: string
  httpMethod: string | null
  path: string | null
  summary: string | null
  write: boolean | null
  moduleLabel: string | null
  resourceCode: string | null
}

export interface FeatureRoleRef {
  roleId: string | number
  roleCode: string
  roleName: string
}

export interface FeatureOverviewItem {
  pageMenuId: string | number | null
  menuCode: string | null
  menuName: string | null
  groupName: string | null
  pageVisible: boolean | null
  featureId: string | number
  featureKey: string
  featureName: string
  description: string | null
  builtIn: boolean | null
  sensitive: boolean | null
  status: string | null
  legacyPermissionCode: string | null
  apiCount: number
  apis: FeatureBoundApi[]
  roles: FeatureRoleRef[]
}

export interface UnboundWriteApi {
  handlerKey: string
  httpMethod: string | null
  path: string | null
  summary: string | null
  moduleLabel: string | null
  legacyPermissionCode: string | null
}

export interface FeatureOverview {
  pageCount: number
  featureCount: number
  boundApiCount: number
  unboundWriteCount: number
  roleGrantCount: number
  features: FeatureOverviewItem[]
  unboundWriteApis: UnboundWriteApi[]
}

export function fetchFeatureOverview() {
  return requestGet<FeatureOverview>('/system/permission-overview/features')
}

/** 权限码下拉选项(角色弹窗「预设权限」/菜单节点权限码下拉/列表权限标签回显的公共数据源) */
export interface PermissionOption {
  /** 权限码,如 system:user:manage */
  code: string
  /** 中文名:前端会先用权限码登记表覆盖,此处为挂载节点名(按钮优先、页面其次),无节点则等于权限码 */
  label: string
  /** 挂载该权限码的启用菜单节点中文名列表(可空) */
  menuNames: string[]
}

export function fetchPermissionOptions() {
  return requestGet<PermissionOption[]>('/system/permission-options')
}
