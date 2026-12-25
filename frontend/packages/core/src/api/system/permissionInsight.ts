import { requestGet } from '@cornerstone/core/api/request'

// ---- 权限洞察（页面权限档案 + 权限解释器） ----

export interface PageFeatureSummary {
  featureKey: string
  featureName: string
  description?: string | null
  status?: string | null
  builtIn?: boolean | null
  apiCount?: number | null
}

export interface PageDataScopeBinding {
  dimensionKey: string
  column: string
  mode: string
  sentinelValue?: string | null
}

export interface PageDataScopeResource {
  resourceKey: string
  label: string
  modes: string[]
  bindings: PageDataScopeBinding[]
}

export interface PageProfile {
  menuId: string
  menuCode: string
  menuName: string
  path?: string | null
  groupName?: string | null
  systemGroup?: boolean | null
  visible?: boolean | null
  roleNames: string[]
  features: PageFeatureSummary[]
  guardRegistered?: boolean | null
  dimensionKeys: string[]
  guardNote?: string | null
  dataScopeResources: PageDataScopeResource[]
}

export interface RoleDimensionLevel {
  roleId: string
  roleCode: string
  roleName: string
  /** null=未配置（参与维度但没配会让整体变成不限制） */
  level?: string | null
  levelLabel?: string | null
}

export interface DimensionConfigSummary {
  dimensionKey: string
  dimensionLabel: string
  roleLevels: RoleDimensionLevel[]
}

export interface UnboundApiView {
  httpMethod: string
  path?: string | null
  summary?: string | null
  moduleLabel?: string | null
}

export interface PermissionProfile {
  pages: PageProfile[]
  dimensions: DimensionConfigSummary[]
  unboundReadApis: UnboundApiView[]
  unboundReadApiCount?: number | null
}

export interface ExplainUser {
  userId: string
  username: string
  displayName?: string | null
  orgId?: string | null
  orgName?: string | null
  roleNames: string[]
  roleCodes: string[]
}

export interface ExplainPage {
  menuId: string
  menuCode: string
  menuName: string
  path?: string | null
}

export interface ExplainEntry {
  accessible?: boolean | null
  grantedByRoleNames: string[]
  deniedReason?: string | null
}

export interface ExplainFeature {
  featureName: string
  description?: string | null
  granted?: boolean | null
  status?: string | null
}

export interface ExplainValue {
  value: string
  name?: string | null
}

export interface ExplainDimension {
  dimensionKey: string
  dimensionLabel: string
  declared?: boolean | null
  restricted?: boolean | null
  level?: string | null
  levelLabel?: string | null
  levelHint?: string | null
  values: ExplainValue[]
  participatingRoleNames: string[]
  configuredRoleNames: string[]
  unconfiguredRoleNames: string[]
  dynamicRelated?: boolean | null
  visibleRowCount?: number | null
  rowLabel?: string | null
  note?: string | null
}

export interface PermissionExplain {
  user: ExplainUser
  platformAdmin?: boolean | null
  page: ExplainPage
  entry: ExplainEntry
  features: ExplainFeature[]
  dimensions: ExplainDimension[]
  otherRestrictedDimensions: string[]
  warnings: string[]
}

/** 页面权限档案：整站页面逐个列出三层权限（入口 / 功能 / 数据范围守卫）的覆盖情况 */
export function fetchPermissionProfile() {
  return requestGet<PermissionProfile>('/system/permission-insight/profile').then((result) => ({
    ...result,
    pages: (result.pages || []).map((page) => ({
      ...page,
      menuId: String(page.menuId),
      roleNames: page.roleNames || [],
      features: page.features || [],
      dimensionKeys: page.dimensionKeys || [],
      dataScopeResources: (page.dataScopeResources || []).map((resource) => ({
        ...resource,
        modes: resource.modes || [],
        bindings: resource.bindings || [],
      })),
    })),
    dimensions: (result.dimensions || []).map((dimension) => ({
      ...dimension,
      roleLevels: (dimension.roleLevels || []).map((item) => ({
        ...item,
        roleId: String(item.roleId),
      })),
    })),
    unboundReadApis: result.unboundReadApis || [],
  }))
}

/** 权限解释器：某账号在某页面的完整决策链（入口/功能/各维度生效范围/预计可见行数） */
export function explainPermission(userId: string, menuCode: string) {
  return requestGet<PermissionExplain>('/system/permission-insight/explain', {
    userId,
    menuCode,
  }).then((result) => ({
    ...result,
    user: {
      ...result.user,
      userId: String(result.user.userId),
      orgId: result.user.orgId == null ? null : String(result.user.orgId),
    },
    page: { ...result.page, menuId: String(result.page.menuId) },
    dimensions: (result.dimensions || []).map((dimension) => ({
      ...dimension,
      values: (dimension.values || []).map((item) => ({
        ...item,
        value: String(item.value),
      })),
    })),
  }))
}
