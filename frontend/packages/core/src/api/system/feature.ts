import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/** 功能可访问的接口；接口已不存在时 exists=false，path 为空 */
export interface FeatureApiView {
  handlerKey: string
  httpMethod: string
  path?: string | null
  summary: string
  controllerName?: string | null
  exists: boolean
  /** 通用列表资源编码；普通接口为空 */
  resourceCode?: string | null
  /** 通用列表资源名称；普通接口为空 */
  resourceName?: string | null
}

/** 页面功能（角色授权与页面功能维护共用） */
export interface FeatureView {
  id: string
  pageMenuId: string
  pageMenuCode?: string | null
  pageMenuName?: string | null
  featureKey: string
  featureName: string
  description?: string | null
  sensitive?: boolean | null
  builtIn?: boolean | null
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  apis: FeatureApiView[]
  updatedAt?: string | null
}

/** 按侧边栏分组返回的页面与功能 */
export interface FeaturePage {
  menuId: string
  menuCode: string
  menuName: string
  path?: string | null
  groupId?: string | null
  groupName?: string | null
  features: FeatureView[]
}

/** 接口选择器中的一项；boundFeatureNames 仅包含启用功能 */
export interface FeatureEndpointView {
  handlerKey: string
  httpMethod: string
  path: string
  summary: string
  controllerName?: string | null
  moduleLabel?: string | null
  write?: boolean | null
  boundFeatureNames: string[]
}

/** 可绑定到页面功能的通用列表资源 */
export interface FeatureListResourceView {
  resourceCode: string
  resourceName: string
  menuCode?: string | null
  endpoint?: string | null
  queryTable?: string | null
  boundFeatureNames: string[]
}

export interface FeatureEndpointCatalog {
  endpoints: FeatureEndpointView[]
  unboundWriteCount: number
  listResources: FeatureListResourceView[]
}

export interface FeatureSavePayload {
  pageMenuId: string
  featureName: string
  description?: string
  sensitive?: boolean
  sortNo?: number
  status?: string
  remark?: string
  handlerKeys: string[]
  /** 可访问通用列表资源编码；不传表示保持原值，空数组表示清空 */
  listResourceCodes?: string[]
}

function normalizeFeature(feature: FeatureView): FeatureView {
  return {
    ...feature,
    id: String(feature.id),
    pageMenuId: String(feature.pageMenuId),
    apis: (feature.apis || []).map((api) => ({ ...api })),
  }
}

function normalizeFeaturePage(page: FeaturePage): FeaturePage {
  return {
    ...page,
    menuId: String(page.menuId),
    groupId: page.groupId == null ? null : String(page.groupId),
    features: (page.features || []).map(normalizeFeature),
  }
}

/** 页面功能清单：按侧边栏分组，角色授权与页面功能维护共用 */
export function fetchFeaturePages() {
  return requestGet<FeaturePage[]>('/system/features/pages').then((pages) =>
    (pages || []).map(normalizeFeaturePage)
  )
}

export function fetchFeatureDetail(id: string) {
  return requestGet<FeatureView>(`/system/features/${id}`).then(normalizeFeature)
}

/** 运行时接口目录：绑定到功能时按 handlerKey，不按 URL 通配 */
export function fetchFeatureEndpointCatalog() {
  return requestGet<FeatureEndpointCatalog>('/system/features/endpoint-catalog').then(
    (catalog) => ({
      endpoints: (catalog.endpoints || []).map((endpoint) => ({
        ...endpoint,
        boundFeatureNames: endpoint.boundFeatureNames || [],
      })),
      unboundWriteCount: catalog.unboundWriteCount || 0,
      listResources: (catalog.listResources || []).map((resource) => ({
        ...resource,
        boundFeatureNames: resource.boundFeatureNames || [],
      })),
    })
  )
}

export function createSystemFeature(payload: FeatureSavePayload) {
  return requestPost<FeatureView>('/system/features', payload).then(normalizeFeature)
}

export function updateSystemFeature(id: string, payload: FeatureSavePayload) {
  return requestPut<FeatureView>(`/system/features/${id}`, payload).then(normalizeFeature)
}

export function deleteSystemFeature(id: string) {
  return requestDelete<void>(`/system/features/${id}`)
}
