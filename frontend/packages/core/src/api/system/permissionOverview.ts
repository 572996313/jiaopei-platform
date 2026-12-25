import { requestGet } from '@cornerstone/core/api/request'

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
  /** 接口声明但库中不存在的功能键；无声明时为空 */
  declaredFeatureKeys: string | null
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
