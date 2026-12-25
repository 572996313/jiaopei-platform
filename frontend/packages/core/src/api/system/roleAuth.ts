import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

/**
 * 角色的页面授权 + 页面功能授权 + 数据范围：
 * 授权读取/保存、数据范围档位与方案、页面动作目录都归这里。
 */

/** 数据范围档位码：ALL=企业级；ORG_AND_BELOW=企业及以下级；DEPT=部门级；
 *  DEPT_AND_BELOW=部门及以下级；SELF=个人级；RELATED=本人关联（按业务关系动态计算）；CUSTOM=自定义 */
export type RoleDataScopeLevelCode =
  'ALL' | 'ORG_AND_BELOW' | 'DEPT' | 'DEPT_AND_BELOW' | 'SELF' | 'RELATED' | 'CUSTOM'

export interface RoleDataScopeUpdatePayload {
  dimensionKey: string
  scopeLevel: RoleDataScopeLevelCode
  /** 仅 CUSTOM 需要；其余档位传空数组 */
  values: string[]
}

export interface RoleMenuUpdatePayload {
  menuIds: string[]
  /** 不传=不改动页面功能授权；传了=整组替换 */
  featureIds?: string[]
  /** 不传=不改动数据范围；传了=按维度整组替换 */
  dataScopes?: RoleDataScopeUpdatePayload[]
  /** 不传=不改动方案；空串=清空（跟随端默认方案）；非空=挂到指定方案 */
  dataScopeScheme?: string
}

/** 数据范围的独立保存请求（与页面/功能授权分开维护） */
export interface RoleDataScopeSavePayload {
  dataScopes: RoleDataScopeUpdatePayload[]
  /** 空串=清空（跟随端默认方案）；不传=不改动方案 */
  dataScopeScheme?: string
}

/** 数据范围方案：声明某个端默认参与哪些维度；不提供「不限制」，平台管理员不受限仍由代码判定 */
export interface RoleDataScopeScheme {
  id: string
  schemeCode: string
  schemeName: string
  /** 适用端；null=其他端的兜底方案 */
  appliesPortal?: string | null
  schemeHint?: string | null
  isDefault?: boolean | null
  /** 系统内置方案，不允许删除 */
  isSystem?: boolean | null
  status: string
  sortOrder?: number | null
  dimensionKeys: string[]
}

export interface RoleDataScopeDimensionInfo {
  dimensionKey: string
  dimensionLabel: string
  order: number
}

export interface RoleDataScopeSchemePayload {
  schemeCode: string
  schemeName: string
  appliesPortal?: string | null
  schemeHint?: string | null
  isDefault?: boolean
  status?: string
  sortOrder?: number | null
  dimensionKeys: string[]
}

/** 维度开放的一个档位；label 由后端给出（如校区维度的「全部校区」） */
export interface RoleDataScopeLevel {
  code: RoleDataScopeLevelCode
  label: string
  /** 选中后是否必须再选节点（只有自定义档为 true） */
  requiresValues: boolean
  /** 档位补充说明（业务口径提示），可为空 */
  hint?: string | null
}

export interface RoleDataScopeOption {
  value: string
  code?: string | null
  name: string
  status?: string | null
  selectable?: boolean | null
  /** 上级节点ID；null=顶层。组织/部门维度用它渲染树形选择 */
  parentValue?: string | null
}

export interface RoleDataScopeView {
  dimensionKey: string
  dimensionLabel: string
  /** 该维度开放的档位，按界面展示顺序 */
  levels: RoleDataScopeLevel[]
  /** 当前档位；未配置时为企业级 */
  scopeLevel: RoleDataScopeLevelCode
  configured: boolean
  /** 自定义档的节点ID列表；其余档位为空 */
  values: string[]
  options: RoleDataScopeOption[]
}

/** 页面动作目录中的一个操作项（代码侧登记，只读；菜单已无按钮节点） */
export interface ActionCatalogAction {
  actionKey: string
  label: string
  description?: string | null
  permissionCode?: string | null
  sensitive?: boolean | null
  sortNo?: number | null
  /** 权限来自角色历史预设权限码 CSV：普通视图锁定，需去高级视图清理 */
  grantedByCsv?: boolean | null
  /** 配置缺口说明（所属页面不存在等） */
  gap?: string | null
}

export interface ActionCatalogPage {
  menuId: string
  menuCode: string
  menuName: string
  path?: string | null
  readPermissionCode?: string | null
  /** 所属顶层分组（与侧边栏第一层一致）；顶层散页取自身 menuId */
  groupId?: string | null
  groupName?: string | null
  actions: ActionCatalogAction[]
}

export interface ActionCatalogGap {
  actionKey?: string | null
  pageMenuCode?: string | null
  message: string
}

export interface ActionCatalog {
  pages: ActionCatalogPage[]
  gaps: ActionCatalogGap[]
}

export interface RoleAuthorization {
  roleId: string
  menuIds: string[]
  presetPermissionCodes: string[]
  /** 角色已授权的页面功能ID（第二阶段前的旧码派生仍以上 permissions 为准） */
  featureIds: string[]
  dataScopes: RoleDataScopeView[]
  /** 角色显式挂载的方案编码；null=跟随端默认方案 */
  dataScopeScheme?: string | null
  /** 当前生效/预览方案的名称 */
  dataScopeSchemeLabel?: string | null
  /** 方案说明，原样展示给管理员（如「家长/学生端按绑定关系维护」） */
  dataScopeSchemeHint?: string | null
  /** true=当前展示的是端默认方案，未在角色上显式指定 */
  dataScopeSchemeInherited?: boolean | null
}

export function fetchSystemRoleMenuIds(roleId: string) {
  return requestGet<Array<string | number>>(`/system/roles/${roleId}/menus`).then((items) =>
    items.map((item) => String(item))
  )
}

export function updateSystemRoleMenus(roleId: string, payload: RoleMenuUpdatePayload) {
  return requestPut<Array<string | number>>(`/system/roles/${roleId}/menus`, payload).then(
    (items) => items.map((item) => String(item))
  )
}

function normalizeActionCatalogPage(page: ActionCatalogPage): ActionCatalogPage {
  return {
    ...page,
    menuId: String(page.menuId),
    groupId: page.groupId === null || page.groupId === undefined ? null : String(page.groupId),
    actions: page.actions || [],
  }
}

/** 页面动作目录：按页面分组的操作项；传 roleId 时附带该角色旧权限码的持有状态 */
export function fetchActionCatalog(roleId?: string) {
  return requestGet<ActionCatalog>('/system/action-catalog', roleId ? { roleId } : undefined).then(
    (catalog) => ({
      pages: (catalog.pages || []).map(normalizeActionCatalogPage),
      gaps: catalog.gaps || [],
    })
  )
}

function normalizeRoleDataScope(scope: RoleDataScopeView): RoleDataScopeView {
  return {
    ...scope,
    levels: (scope.levels || []).map((level) => ({
      ...level,
      requiresValues: level.requiresValues === true,
    })),
    values: (scope.values || []).map((item) => String(item)),
    options: (scope.options || []).map((option) => ({
      ...option,
      value: String(option.value),
      parentValue: option.parentValue == null ? null : String(option.parentValue),
    })),
  }
}

function normalizeRoleAuthorization(result: RoleAuthorization): RoleAuthorization {
  return {
    ...result,
    roleId: String(result.roleId),
    menuIds: (result.menuIds || []).map((item) => String(item)),
    featureIds: (result.featureIds || []).map((item) => String(item)),
    presetPermissionCodes: result.presetPermissionCodes || [],
    dataScopes: (result.dataScopes || []).map(normalizeRoleDataScope),
  }
}

export function fetchRoleAuthorization(
  roleId: string,
  institutionId?: string | null,
  schemeCode?: string | null
) {
  const params: Record<string, string> = {}
  if (institutionId) {
    params.institutionId = institutionId
  }
  // 传空串表示预览「跟随端默认」；不传表示按角色当前生效方案
  if (schemeCode !== undefined && schemeCode !== null) {
    params.schemeCode = schemeCode
  }
  return requestGet<RoleAuthorization>(
    `/system/roles/${roleId}/authorizations`,
    Object.keys(params).length > 0 ? params : undefined
  ).then(normalizeRoleAuthorization)
}

/** 「跟随端默认」的预览占位符，与后端 DEFAULT_PREVIEW_CODE 对应（空串会被请求参数清洗掉） */
export const ROLE_DATA_SCOPE_DEFAULT_PREVIEW = '@default'

function normalizeRoleDataScopeScheme(scheme: RoleDataScopeScheme): RoleDataScopeScheme {
  return {
    ...scheme,
    id: String(scheme.id),
    schemeCode: scheme.schemeCode || '',
    dimensionKeys: scheme.dimensionKeys || [],
  }
}

export function fetchRoleDataScopeSchemes() {
  return requestGet<RoleDataScopeScheme[]>('/system/role-data-scope-schemes').then((items) =>
    (items || []).map(normalizeRoleDataScopeScheme)
  )
}

export function fetchRoleDataScopeDimensions() {
  return requestGet<RoleDataScopeDimensionInfo[]>('/system/role-data-scope-schemes/dimensions')
}

export function createRoleDataScopeScheme(payload: RoleDataScopeSchemePayload) {
  return requestPost<RoleDataScopeScheme>('/system/role-data-scope-schemes', payload).then(
    normalizeRoleDataScopeScheme
  )
}

export function updateRoleDataScopeScheme(id: string, payload: RoleDataScopeSchemePayload) {
  return requestPut<RoleDataScopeScheme>(`/system/role-data-scope-schemes/${id}`, payload).then(
    normalizeRoleDataScopeScheme
  )
}

export function deleteRoleDataScopeScheme(id: string) {
  return requestDelete<void>(`/system/role-data-scope-schemes/${id}`)
}

/**
 * 保存角色授权：只提交页面节点（目录祖先由后端补齐），页面功能另走功能授权接口。
 * 注意：本接口不接收 permissionCodes，历史 CSV 不会被它改动。
 */
export function updateRoleAuthorization(
  roleId: string,
  payload: RoleMenuUpdatePayload,
  institutionId?: string | null
) {
  return requestPut<RoleAuthorization>(
    `/system/roles/${roleId}/authorizations`,
    payload,
    institutionId ? { institutionId } : undefined
  ).then(normalizeRoleAuthorization)
}

/**
 * 保存角色数据范围：只提交方案与各维度节点，不触碰页面/功能授权。
 * 数据范围在查询侧按库实时收窄，不会踢在线用户。
 */
export function updateRoleDataScope(
  roleId: string,
  payload: RoleDataScopeSavePayload,
  institutionId?: string | null
) {
  return requestPut<RoleAuthorization>(
    `/system/roles/${roleId}/data-scopes`,
    payload,
    institutionId ? { institutionId } : undefined
  ).then(normalizeRoleAuthorization)
}
