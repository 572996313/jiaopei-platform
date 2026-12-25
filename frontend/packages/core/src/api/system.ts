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

export interface SystemRoleSummary {
  id: string
  roleCode: string
  roleName: string
  permissionCodes: string[]
  status?: string | null
  remark?: string | null
}

export interface SystemMenuTreeNode {
  id: string
  parentId?: string | null
  menuCode: string
  menuName: string
  menuType: string
  path?: string | null
  component?: string | null
  /** 前端组件参数 JSON（键由前端组件注册表定义，如 {"resourceCode":"system-operlogs"}） */
  propsJson?: string | null
  permissionCode?: string | null
  icon?: string | null
  sortNo?: number | null
  visible?: boolean | null
  status?: string | null
  remark?: string | null
  children?: SystemMenuTreeNode[]
}

export interface SystemMenuCreatePayload {
  parentId?: string | null
  menuCode: string
  menuName: string
  menuType: string
  path?: string
  component?: string
  propsJson?: string
  permissionCode?: string
  icon?: string
  sortNo?: number
  visible?: boolean
  status?: string
  remark?: string
}

export interface SystemMenuUpdatePayload {
  parentId?: string | null
  menuName: string
  menuType: string
  path?: string
  component?: string
  propsJson?: string
  permissionCode?: string
  icon?: string
  sortNo?: number
  visible?: boolean
  status?: string
  remark?: string
}

export interface DictTypeSummary {
  id: string
  typeCode: string
  typeName: string
  /** 字典分类(展示文本,可空;管理页按业务域归类) */
  category?: string | null
  status?: string | null
  remark?: string | null
  /** 条目数量(列表接口一次带回,避免逐类型补查) */
  itemCount?: number
  /** 搜索时命中的条目;普通列表为空 */
  matchedItems?: DictItemSummary[]
}

export interface DictItemSummary {
  id: string
  typeId: string
  itemCode: string
  itemName: string
  itemValue: string
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  /** 标签颜色；空表示该条目默认不渲染成标签 */
  tagType?: DictTagType | null
}

/** 与 Element Plus 的 el-tag type 对齐；字典条目提供默认值，列表配置 tagTypeMap 可覆盖 */
export type DictTagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export interface DictOptionGroupSummary {
  typeCode: string
  typeName: string
  items: DictItemSummary[]
}

/** 字典引用位置：列表列/筛选、旧表单、通用表单字段或选项数据源 */
export interface DictUsageSummary {
  sourceType: string
  sourceTypeName: string
  configId?: string | null
  sourceCode?: string | null
  sourceName?: string | null
  menuCode?: string | null
  status?: string | null
  location?: string | null
}

export interface DictTypeCreatePayload {
  typeCode: string
  typeName: string
  category?: string
  status?: string
  remark?: string
}

export interface DictTypeUpdatePayload {
  typeName: string
  category?: string
  status: string
  remark?: string
}

export interface DictItemCreatePayload {
  typeId: string
  itemCode: string
  itemName: string
  itemValue: string
  sortNo?: number
  status?: string
  tagType?: DictTagType | null
  remark?: string
}

export interface DictItemUpdatePayload {
  itemName: string
  itemValue: string
  sortNo?: number
  status: string
  tagType?: DictTagType | null
  remark?: string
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

export interface SystemRoleCreatePayload {
  roleCode: string
  roleName: string
  permissionCodes: string[]
  status?: string
  remark?: string
}

export interface SystemRoleUpdatePayload {
  roleName: string
  permissionCodes: string[]
  status: string
  remark?: string
}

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

export interface SystemConfigSummary {
  id: string
  configKey: string
  configValue: string
  valueType?: string | null
  configGroup?: string | null
  displayName?: string | null
  description?: string | null
  defaultValue?: string | null
  isSystem?: boolean | null
  sortOrder?: number | null
  status?: string | null
}

export interface SystemConfigCreatePayload {
  configKey: string
  configValue: string
  valueType: string
  configGroup: string
  displayName: string
  description?: string
  defaultValue?: string
  isSystem: boolean
  sortOrder: number
  status: string
}

export interface SystemConfigUpdatePayload {
  configValue: string
  displayName: string
  description?: string
  sortOrder: number
  status: string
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

function normalizeMenu(node: SystemMenuTreeNode): SystemMenuTreeNode {
  return {
    ...node,
    id: String(node.id),
    parentId: node.parentId === null || node.parentId === undefined ? null : String(node.parentId),
    children: (node.children || []).map(normalizeMenu),
  }
}

function normalizeDictType(item: DictTypeSummary): DictTypeSummary {
  return {
    ...item,
    id: String(item.id),
    itemCount: Number(item.itemCount ?? 0),
    matchedItems: (item.matchedItems || []).map(normalizeDictItem),
  }
}

function normalizeDictItem(item: DictItemSummary): DictItemSummary {
  return {
    ...item,
    id: String(item.id),
    typeId: String(item.typeId),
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

export function fetchSystemRoles() {
  return requestGet<SystemRoleSummary[]>('/system/roles')
}

export interface SystemRolePageParams extends PageParams {
  keyword?: string
  status?: string
}

export function fetchSystemRolePage(params: SystemRolePageParams) {
  return requestGet<PageResult<SystemRoleSummary>>('/system/roles/page', { ...params })
}

export function createSystemRole(payload: SystemRoleCreatePayload) {
  return requestPost<SystemRoleSummary>('/system/roles', payload)
}

export function updateSystemRole(id: string, payload: SystemRoleUpdatePayload) {
  return requestPut<SystemRoleSummary>(`/system/roles/${id}`, payload)
}

/** 岗位模板里某个维度的数据范围档位（已翻译成中文） */
export interface JobTemplateScope {
  dimensionKey: string
  dimensionLabel: string
  scopeLevel: RoleDataScopeLevelCode
  scopeLabel: string
}

export interface JobTemplate {
  id: string
  templateCode: string
  templateName: string
  description?: string | null
  builtIn?: boolean | null
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  menuIds: string[]
  featureIds: string[]
  scopes: JobTemplateScope[]
}

export interface JobTemplateScopeOption {
  dimensionKey: string
  dimensionLabel: string
  levels: RoleDataScopeLevel[]
}

export interface JobTemplateScopeSavePayload {
  dimensionKey: string
  scopeLevel: RoleDataScopeLevelCode
}

export interface JobTemplateSavePayload {
  templateCode: string
  templateName: string
  description?: string
  sortNo?: number
  status?: string
  remark?: string
  menuIds: string[]
  featureIds: string[]
  scopes: JobTemplateScopeSavePayload[]
}

function normalizeJobTemplate(template: JobTemplate): JobTemplate {
  return {
    ...template,
    id: String(template.id),
    menuIds: (template.menuIds || []).map((item) => String(item)),
    featureIds: (template.featureIds || []).map((item) => String(item)),
    scopes: (template.scopes || []).map((scope) => ({
      ...scope,
      scopeLevel: scope.scopeLevel as RoleDataScopeLevelCode,
    })),
  }
}

export function fetchJobTemplates() {
  return requestGet<JobTemplate[]>('/system/job-templates').then((items) =>
    (items || []).map(normalizeJobTemplate)
  )
}

export function fetchJobTemplate(id: string) {
  return requestGet<JobTemplate>(`/system/job-templates/${id}`).then(normalizeJobTemplate)
}

export function fetchJobTemplateScopeOptions() {
  return requestGet<JobTemplateScopeOption[]>('/system/job-templates/scope-options').then((items) =>
    (items || []).map((option) => ({
      ...option,
      levels: (option.levels || []).map((level) => ({
        ...level,
        requiresValues: level.requiresValues === true,
      })),
    }))
  )
}

export function createJobTemplate(payload: JobTemplateSavePayload) {
  return requestPost<JobTemplate>('/system/job-templates', payload).then(normalizeJobTemplate)
}

export function updateJobTemplate(id: string, payload: JobTemplateSavePayload) {
  return requestPut<JobTemplate>(`/system/job-templates/${id}`, payload).then(normalizeJobTemplate)
}

export function deleteJobTemplate(id: string) {
  return requestDelete<void>(`/system/job-templates/${id}`)
}

/** 按岗位模板整组替换角色的页面、功能与数据范围档位 */
export function applyRoleTemplate(
  roleId: string,
  templateId: string,
  institutionId?: string | null
) {
  return requestPost<void>(
    `/system/roles/${roleId}/apply-template`,
    { templateId },
    institutionId ? { institutionId } : undefined
  )
}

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

export function fetchSystemMenusTree() {
  return requestGet<SystemMenuTreeNode[]>('/system/menus/tree').then((items) =>
    items.map(normalizeMenu)
  )
}

/** 父节点 id 是雪花 Long：必须以字符串下发，Number() 会截断 19 位精度（后端 FlexibleLongIdDeserializer 接收字符串） */
export function createSystemMenu(payload: SystemMenuCreatePayload) {
  return requestPost<SystemMenuTreeNode>('/system/menus', {
    ...payload,
    parentId: payload.parentId || null,
  }).then(normalizeMenu)
}

export function updateSystemMenu(id: string, payload: SystemMenuUpdatePayload) {
  return requestPut<SystemMenuTreeNode>(`/system/menus/${id}`, {
    ...payload,
    parentId: payload.parentId || null,
  }).then(normalizeMenu)
}

export function deleteSystemMenu(id: string) {
  return requestDelete<void>(`/system/menus/${id}`)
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

function normalizeSystemConfig(item: SystemConfigSummary): SystemConfigSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchSystemConfigs() {
  return requestGet<SystemConfigSummary[]>('/system/config').then((items) =>
    items.map(normalizeSystemConfig)
  )
}

export interface SystemConfigPageParams extends PageParams {
  keyword?: string
  configGroup?: string
  status?: string
}

export function fetchSystemConfigPage(params: SystemConfigPageParams) {
  return requestGet<PageResult<SystemConfigSummary>>('/system/config/page', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeSystemConfig),
    })
  )
}

export function createSystemConfig(payload: SystemConfigCreatePayload) {
  return requestPost<SystemConfigSummary>('/system/config', payload).then(normalizeSystemConfig)
}

export function updateSystemConfig(id: string, payload: SystemConfigUpdatePayload) {
  return requestPut<SystemConfigSummary>(`/system/config/${id}`, payload).then(
    normalizeSystemConfig
  )
}

export function deleteSystemConfig(id: string) {
  return requestDelete<void>(`/system/config/${id}`)
}

export function batchDeleteSystemConfigs(ids: string[]) {
  return requestPost<null>('/system/config/batch-delete', { ids })
}

export function fetchSystemDictTypes() {
  return requestGet<DictTypeSummary[]>('/system/dicts/types').then((items) =>
    items.map(normalizeDictType)
  )
}

/** 字典管理页搜索:同时匹配类型编码/名称/备注与条目编码/名称/值 */
export function searchSystemDictTypes(keyword: string) {
  return requestGet<DictTypeSummary[]>('/system/dicts/types/search', { keyword }).then((items) =>
    items.map(normalizeDictType)
  )
}

export function fetchSystemDictItems(typeCode: string) {
  return requestGet<DictItemSummary[]>(`/system/dicts/types/${typeCode}/items`).then((items) =>
    items.map(normalizeDictItem)
  )
}

/** 字典引用位置：字典管理页「查看引用」抽屉与删除守卫共用 */
export function fetchDictTypeUsages(typeCode: string) {
  return requestGet<DictUsageSummary[]>(
    `/system/dicts/types/${encodeURIComponent(typeCode)}/usages`
  ).then((items) =>
    items.map((item) => ({
      ...item,
      configId: item.configId != null ? String(item.configId) : null,
    }))
  )
}

export function fetchDictOptions(typeCodes?: string[]) {
  const query =
    typeCodes && typeCodes.length > 0
      ? `?typeCodes=${typeCodes.map((code) => encodeURIComponent(code)).join(',')}`
      : ''
  return requestGet<DictOptionGroupSummary[]>(`/system/dicts/options${query}`).then((groups) =>
    groups.map((group) => ({
      ...group,
      items: (group.items || []).map(normalizeDictItem),
    }))
  )
}

export function createSystemDictType(payload: DictTypeCreatePayload) {
  return requestPost<DictTypeSummary>('/system/dicts/types', payload).then(normalizeDictType)
}

export function updateSystemDictType(id: string, payload: DictTypeUpdatePayload) {
  return requestPut<DictTypeSummary>(`/system/dicts/types/${id}`, payload).then(normalizeDictType)
}

export function deleteSystemDictType(id: string) {
  return requestDelete<void>(`/system/dicts/types/${id}`)
}

export function createSystemDictItem(payload: DictItemCreatePayload) {
  return requestPost<DictItemSummary>('/system/dicts/items', payload).then(normalizeDictItem)
}

export function updateSystemDictItem(id: string, payload: DictItemUpdatePayload) {
  return requestPut<DictItemSummary>(`/system/dicts/items/${id}`, payload).then(normalizeDictItem)
}

export function deleteSystemDictItem(id: string) {
  return requestDelete<void>(`/system/dicts/items/${id}`)
}

/** 菜单编辑器「通用列表页」资源编码下拉项 */
export interface ListConfigOption {
  id: string
  resourceCode: string
  resourceName: string
  menuCode?: string | null
  status?: string | null
}

export interface ListConfigSummary {
  id: string
  resourceCode: string
  resourceName: string
  /** 关联菜单编码(对应 sys_menu.menu_code);为空表示未挂到任何菜单 */
  menuCode?: string | null
  endpoint: string
  /** 通用查询物理表名;为空表示不走通用查询 */
  queryTable?: string | null
  /** 数据范围资源键;为空表示不做数据范围收窄 */
  dataScopeResourceKey?: string | null
  /** 通用查询元数据 JSON(固定过滤/默认排序/前置校验 hook/旧接口路径) */
  queryMetaJson?: string | null
  pageSize: number
  columnsJson: string
  queryJson: string
  actionsJson?: string | null
  formJson?: string | null
  /** 页面壳配置 JSON(阶段 A 扩展:后端加列后返回,缺省为 null) */
  pageJson?: string | null
  /** 弹窗壳配置 JSON(阶段 A 扩展:后端加列后返回,缺省为 null) */
  dialogJson?: string | null
  /** 通用 CRUD 配置 JSON(api/payload),为空表示由宿主代码接管 */
  crudJson?: string | null
  status?: string | null
  remark?: string | null
}

export interface ListConfigSavePayload {
  resourceName: string
  /** 关联菜单编码;传 null 表示不归类到任何菜单 */
  menuCode?: string | null
  endpoint: string
  /**
   * 通用查询物理表名。注意与 menuCode 的 null 语义不同:
   * 不传(undefined)表示保持原值,空串 '' 才表示清空。三个通用查询字段同此口径。
   */
  queryTable?: string
  /** 数据范围资源键;空串表示清空 */
  dataScopeResourceKey?: string
  /** 通用查询元数据 JSON;空串表示清空 */
  queryMetaJson?: string
  pageSize: number
  columnsJson: string
  queryJson: string
  actionsJson?: string | null
  formJson?: string | null
  /** 页面壳配置 JSON(缺省 null=未配置,页面按默认壳渲染) */
  pageJson?: string | null
  /** 弹窗壳配置 JSON(缺省 null=未配置,弹窗按默认壳渲染) */
  dialogJson?: string | null
  /** 通用 CRUD 配置 JSON(缺省 null=未配置,由宿主代码接管) */
  crudJson?: string | null
  status: string
  remark?: string
}

export interface ListConfigPageParams extends PageParams {
  /** 关键字,模糊匹配资源编码/资源名称/备注 */
  keyword?: string
  /** 左树选中的菜单编码;目录节点由后端展开成其下所有页面节点 */
  menuCode?: string
  /** 只看未挂菜单的配置(未关联 + 关联的菜单已删除) */
  unlinked?: boolean
  status?: string
}

/**
 * 列表配置页左树:菜单目录 + 各菜单已配置条数。条数由后端统计,
 * 右表分页后不再能靠前端对全量记录 join 得出。
 */
export interface ListConfigMenuCatalog {
  menus: SystemMenuTreeNode[]
  configCounts: Record<string, number>
  total: number
  unlinkedTotal: number
}

function normalizeListConfig(item: ListConfigSummary): ListConfigSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchListConfigByCode(resourceCode: string) {
  return requestGet<ListConfigSummary>(
    `/system/list-configs/code/${encodeURIComponent(resourceCode)}`
  ).then(normalizeListConfig)
}

/**
 * 菜单编辑器里的列表配置下拉：登录即可读，只返回 id/编码/名称/归属/状态。
 * 菜单管理与列表配置管理的权限口径不同，不能复用需要 manage 权限的列表接口。
 * 列表配置页的「从现有配置复制」也用它，避免为了一个下拉拉全量 JSON。
 */
export function fetchListConfigOptions() {
  return requestGet<ListConfigOption[]>('/system/list-configs/options').then((items) =>
    items.map((item) => ({ ...item, id: String(item.id) }))
  )
}

/** 配置详情(含 JSON)：编辑/复制需要完整配置，列表分页只回当前页 */
export function fetchListConfigDetail(id: string) {
  return requestGet<ListConfigSummary>(`/system/list-configs/${encodeURIComponent(id)}`).then(
    normalizeListConfig
  )
}

/**
 * 列表配置管理页的分页查询。配置会持续增长,不再提供全量列表接口;
 * 左树范围(menuCode/unlinked)、关键字与排序都交给后端。
 */
export function fetchListConfigPage(params: ListConfigPageParams) {
  return requestGet<PageResult<ListConfigSummary>>('/system/list-configs/page', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeListConfig),
    })
  )
}

/**
 * 列表配置页的菜单目录(后台端目录+页面,不含按钮)及各菜单已配置条数。
 * 走列表配置自己的读接口,不要求 system:menu:manage——菜单管理接口的权限更宽,
 * 只有配置权限的角色也要能按菜单归类配置。
 */
export function fetchListConfigMenuCatalog() {
  return requestGet<ListConfigMenuCatalog>('/system/list-configs/menu-options').then((catalog) => ({
    ...catalog,
    menus: (catalog.menus || []).map(normalizeMenu),
  }))
}

export function createListConfig(payload: ListConfigSavePayload & { resourceCode: string }) {
  return requestPost<ListConfigSummary>('/system/list-configs', payload).then(normalizeListConfig)
}

export function updateListConfig(id: string, payload: ListConfigSavePayload) {
  return requestPut<ListConfigSummary>(`/system/list-configs/${id}`, payload).then(
    normalizeListConfig
  )
}

export function deleteListConfig(id: string) {
  return requestDelete<void>(`/system/list-configs/${id}`)
}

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

// ==================== 操作留痕日志 ====================

export interface OperLogSummary {
  id: string
  traceId?: string | null
  userId?: string | null
  username?: string | null
  orgId?: string | null
  portal?: string | null
  /** 登录渠道（password/wechat_miniapp/第三方渠道编码；非登录操作为空） */
  loginProvider?: string | null
  operation?: string | null
  actionType?: string | null
  method?: string | null
  path?: string | null
  clientIp?: string | null
  userAgent?: string | null
  params?: string | null
  errorMsg?: string | null
  success?: boolean | null
  durationMs?: number | null
  createdAt?: string | null
}

export interface OperLogPageParams extends PageParams {
  username?: string
  actionType?: string
  portal?: string
  /** 登录渠道精确匹配（password/wechat_miniapp/第三方渠道编码） */
  loginProvider?: string
  operation?: string
  success?: boolean
  beginTime?: string
  endTime?: string
}

function normalizeOperLog(item: OperLogSummary): OperLogSummary {
  return {
    ...item,
    id: String(item.id),
    userId: item.userId === null || item.userId === undefined ? null : String(item.userId),
    orgId: item.orgId === null || item.orgId === undefined ? null : String(item.orgId),
  }
}

export function fetchOperLogs(params: OperLogPageParams) {
  return requestGet<PageResult<OperLogSummary>>('/system/operlogs', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeOperLog),
    })
  )
}

// ==================== 数据源配置 ====================

/** 数据源配置项(管理视图) */
export interface DataSourceSummary {
  id: string
  sourceCode: string
  sourceName: string
  endpoint?: string | null
  method?: string | null
  valueKey?: string | null
  labelKey?: string | null
  paramDefs?: string | null
  sourceType: string
  dictType?: string | null
  description?: string | null
  status?: string | null
  remark?: string | null
}

/** 数据源定义(消费者视图:前端按编码取定义后,调 endpoint 并组装 {value,label}) */
export interface DataSourceDefinition {
  sourceCode: string
  sourceName: string
  endpoint?: string | null
  method?: string | null
  valueKey?: string | null
  labelKey?: string | null
  paramDefs?: string | null
  sourceType: string
  dictType?: string | null
}

export interface DataSourceCreatePayload {
  sourceCode: string
  sourceName: string
  endpoint?: string
  method?: string
  valueKey?: string
  labelKey?: string
  paramDefs?: string
  sourceType: string
  dictType?: string
  description?: string
  status: string
  remark?: string
}

export interface DataSourceUpdatePayload {
  sourceName: string
  endpoint?: string
  method?: string
  valueKey?: string
  labelKey?: string
  paramDefs?: string
  sourceType: string
  dictType?: string
  description?: string
  status: string
  remark?: string
}

function normalizeDataSource(item: DataSourceSummary): DataSourceSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchDataSources() {
  return requestGet<DataSourceSummary[]>('/system/data-sources').then((items) =>
    items.map(normalizeDataSource)
  )
}

export function createDataSource(payload: DataSourceCreatePayload) {
  return requestPost<DataSourceSummary>('/system/data-sources', payload).then(normalizeDataSource)
}

export function updateDataSource(id: string, payload: DataSourceUpdatePayload) {
  return requestPut<DataSourceSummary>(`/system/data-sources/${id}`, payload).then(
    normalizeDataSource
  )
}

export function deleteDataSource(id: string) {
  return requestDelete<void>(`/system/data-sources/${id}`)
}

/** 动态单表登记（sys_dynamic_table）：物理表登记后，通用单表接口才可按 tableCode 访问 */
export interface DynamicTableSummary {
  id: string
  tableCode: string
  physicalTable: string
  tableName: string
  status: string
  remark?: string | null
  /** 物理表字段数；结构异常时为 null */
  columnCount?: number | null
  /** 物理表结构校验错误；正常时为 null */
  schemaError?: string | null
  createdAt?: string | null
  updatedAt?: string | null
}

export interface DynamicTableAvailable {
  tableName: string
  tableComment?: string | null
  registered: boolean
}

export interface DynamicTableColumn {
  columnName: string
  prop: string
  label?: string | null
  dataType: string
  columnType?: string | null
  nullable: boolean
  primaryKey: boolean
  autoIncrement: boolean
  hasDefault: boolean
  maxLength?: number | null
  numericPrecision?: number | null
  numericScale?: number | null
  reserved: boolean
  supported: boolean
  searchable: boolean
  sortable: boolean
  filterable: boolean
  writable: boolean
}

export interface DynamicTableCreatePayload {
  tableCode: string
  physicalTable: string
  tableName: string
  remark?: string
}

export interface DynamicTableUpdatePayload {
  tableName: string
  remark?: string
}

function normalizeDynamicTable(item: DynamicTableSummary): DynamicTableSummary {
  return { ...item, id: String(item.id) }
}

export function fetchDynamicTables() {
  return requestGet<DynamicTableSummary[]>('/system/dynamic-tables').then((items) =>
    items.map(normalizeDynamicTable)
  )
}

/** 当前库可登记的物理表（含已登记标记，用于登记弹窗过滤） */
export function fetchAvailableDynamicTables() {
  return requestGet<DynamicTableAvailable[]>('/system/dynamic-tables/available')
}

/** 按 INFORMATION_SCHEMA 实时读取登记表的字段结构 */
export function fetchDynamicTableColumns(id: string) {
  return requestGet<DynamicTableColumn[]>(`/system/dynamic-tables/${id}/columns`)
}

export function createDynamicTable(payload: DynamicTableCreatePayload) {
  return requestPost<DynamicTableSummary>('/system/dynamic-tables', payload).then(
    normalizeDynamicTable
  )
}

export function updateDynamicTable(id: string, payload: DynamicTableUpdatePayload) {
  return requestPut<DynamicTableSummary>(`/system/dynamic-tables/${id}`, payload).then(
    normalizeDynamicTable
  )
}

export function updateDynamicTableStatus(id: string, status: string) {
  return requestPut<DynamicTableSummary>(`/system/dynamic-tables/${id}/status`, { status }).then(
    normalizeDynamicTable
  )
}

/** 只删登记，不删物理表和数据 */
export function deleteDynamicTable(id: string) {
  return requestDelete<void>(`/system/dynamic-tables/${id}`)
}

/** 数据范围资源收窄方式（与后端 DataScopeColumnMode 一致） */
export type DynamicDataScopeMode = 'DIRECT' | 'INCLUDING_NULL' | 'WITH_ALL_SENTINEL'

export interface DynamicDataScopeDimension {
  dimensionKey: string
  dimensionLabel: string
  supportedModes: DynamicDataScopeMode[]
}

export interface DynamicDataScopeBinding {
  dimensionKey: string
  column: string
  mode: DynamicDataScopeMode
  sentinelValue?: number | null
}

export interface DynamicDataScopeConfig {
  tableId: string
  tableCode: string
  physicalTable: string
  tableName: string
  resourceKey: string
  label: string
  configured: boolean
  dimensions: DynamicDataScopeDimension[]
  /** 物理表中可选的数字列 */
  columns: DynamicTableColumn[]
  bindings: DynamicDataScopeBinding[]
}

export interface DataScopeResourceSummary {
  resourceKey: string
  label: string
  dynamicTable: boolean
  configured: boolean
  effectiveBindings: DynamicDataScopeBinding[]
}

export interface DynamicDataScopeSavePayload {
  bindings: Array<{
    dimensionKey: string
    column: string
    mode: DynamicDataScopeMode
    sentinelValue?: number | null
  }>
}

function normalizeDynamicDataScope(config: DynamicDataScopeConfig): DynamicDataScopeConfig {
  return {
    ...config,
    tableId: config.tableId == null ? '' : String(config.tableId),
    bindings: config.bindings || [],
  }
}

/** 读取动态表的数据范围配置：维度目录、可选数字列与当前绑定 */
export function fetchDynamicTableDataScope(id: string) {
  return requestGet<DynamicDataScopeConfig>(`/system/dynamic-tables/${id}/data-scope`).then(
    normalizeDynamicDataScope
  )
}

/** 整体替换动态表的维度绑定；保存后通用单表接口立即按新配置过滤 */
export function saveDynamicTableDataScope(id: string, payload: DynamicDataScopeSavePayload) {
  return requestPut<DynamicDataScopeConfig>(
    `/system/dynamic-tables/${id}/data-scope`,
    payload
  ).then(normalizeDynamicDataScope)
}

/** 清除数据范围配置；清除后该表恢复不做行级过滤 */
export function clearDynamicTableDataScope(id: string) {
  return requestDelete<void>(`/system/dynamic-tables/${id}/data-scope`)
}

/** 全部可配置数据范围资源（业务表资源 + 已登记动态表） */
export function fetchDataScopeResources() {
  return requestGet<DataScopeResourceSummary[]>('/system/data-scope-resources')
}

/** 按资源键读取数据范围配置：可选维度、数字列与当前绑定 */
export function fetchDataScopeConfig(resourceKey: string) {
  return requestGet<DynamicDataScopeConfig>(
    `/system/data-scope-resources/${encodeURIComponent(resourceKey)}`
  ).then(normalizeDynamicDataScope)
}

/** 按资源键整体替换维度绑定；保存后立即生效 */
export function saveDataScopeConfig(resourceKey: string, payload: DynamicDataScopeSavePayload) {
  return requestPut<DynamicDataScopeConfig>(
    `/system/data-scope-resources/${encodeURIComponent(resourceKey)}`,
    payload
  ).then(normalizeDynamicDataScope)
}

/** 按资源键清除配置：仅动态表支持，清除后恢复不做行级过滤 */
export function clearDataScopeConfig(resourceKey: string) {
  return requestDelete<void>(`/system/data-scope-resources/${encodeURIComponent(resourceKey)}`)
}

/** 按编码批量取启用的数据源定义(通用组件消费,仅需登录) */
export function fetchDataSourceDefinitions(codes: string[]) {
  const unique = Array.from(new Set(codes.filter((code) => code && code.trim()))).join(',')
  if (!unique) {
    return Promise.resolve({} as Record<string, DataSourceDefinition>)
  }
  return requestGet<Record<string, DataSourceDefinition>>(`/system/data-sources/definitions`, {
    codes: unique,
  })
}

// ==================== 编号规则 ====================

/**
 * 编号规则清单的一行：一条代码里登记的资源 + 它当前的生效格式。
 *
 * 清单以代码登记为准（不是以表里的行为准），所以没配置过的资源也会出现：
 * `configured=false` 时展示的是登记默认值，`previewCode` 为空。
 */
export interface CodeRuleSummary {
  id?: string | null
  resourceCode: string
  label: string
  configured: boolean
  enabled: boolean
  prefix: string
  /** 段间分隔符,空串=各段直接相连(是有语义的取值,不是"未填") */
  separator: string
  /** 日期段格式,空串=不带日期段、序号全局累加 */
  datePattern: string
  serialLength: number
  defaultPrefix: string
  defaultSeparator: string
  defaultDatePattern: string
  defaultSerialLength: number
  previewCode?: string | null
  remark?: string | null
}

export interface CodeRuleUpdatePayload {
  enabled: boolean
  prefix: string
  separator: string
  datePattern: string
  serialLength: number
  remark?: string | null
}

export function fetchCodeRules() {
  return requestGet<CodeRuleSummary[]>('/system/code-rules')
}

/** 按资源码 upsert:没有新增/删除,资源清单由代码登记决定 */
export function updateCodeRule(resourceCode: string, payload: CodeRuleUpdatePayload) {
  return requestPut<CodeRuleSummary>(
    `/system/code-rules/${encodeURIComponent(resourceCode)}`,
    payload
  )
}

/** 新增页那颗「生成」按钮:只需登录、不拦权限码,只回一个建议号不落库 */
export function nextCodeNumber(resourceCode: string) {
  return requestGet<string>('/system/code-rules/next', { resource: resourceCode })
}

/** 已启用自动编号的资源码:各新增页据此决定编号输入框要不要显示「生成」 */
export function fetchEnabledCodeResources() {
  return requestGet<string[]>('/system/code-rules/enabled')
}

// ==================== 导航编排 ====================

/**
 * 导航编排页的一行：管理端可编排的目录与页面节点（按钮不进导航，接口不返回）。
 * 这五是本页唯一可改的列——组名、图标、顺序、所属分组、是否可见；
 * 路由/权限码/类型仍归「菜单管理」。
 */
export interface NavigationNode {
  id: string
  parentId: string | null
  menuCode: string
  menuName: string
  menuType: string
  path?: string | null
  permissionCode?: string | null
  icon?: string | null
  sortNo?: number | null
  visible?: boolean | null
  /** 底座「系统设置」子树为 true：这一段在本页只读，挪动会绕过"不给非平台角色开系统页"的约束 */
  locked: boolean
  /** 多少个在职角色勾到了这个节点；目录为 0 意味着这一组的入口整块不显示且不报错 */
  grantedRoleCount: number
}

export interface NavigationNodePayload {
  id: string
  menuName: string
  icon?: string | null
  sortNo: number
  parentId?: string | null
  visible: boolean
}

export interface NavigationCatalogCreatePayload {
  menuName: string
  icon?: string
  menuCode?: string
}

export interface NavigationCatalogResult {
  id: string
  grantedRoleIdCount: number
  nodes: NavigationNode[]
}

function normalizeNavigationNode(item: NavigationNode): NavigationNode {
  return {
    ...item,
    id: String(item.id),
    parentId: item.parentId === null || item.parentId === undefined ? null : String(item.parentId),
  }
}

export function fetchNavigation() {
  return requestGet<NavigationNode[]>('/system/navigation').then((items) =>
    items.map(normalizeNavigationNode)
  )
}

/** 批量保存：id 以字符串下发（雪花 19 位，禁止 Number()；后端 FlexibleLongIdDeserializer 接收字符串） */
export function saveNavigation(nodes: NavigationNodePayload[]) {
  return requestPut<NavigationNode[]>('/system/navigation', { nodes }).then((items) =>
    items.map(normalizeNavigationNode)
  )
}

/** 新建顶层分组并同批授权给所有在职角色，返回最新导航结构 */
export function createNavigationCatalog(payload: NavigationCatalogCreatePayload) {
  return requestPost<NavigationCatalogResult>('/system/navigation/catalogs', payload).then(
    (result) => ({
      ...result,
      id: String(result.id),
      nodes: (result.nodes || []).map(normalizeNavigationNode),
    })
  )
}

/* ------------------------------ 数据字典 ------------------------------ */

/** 维护入口：表 → 管理端页面 */
export interface SchemaMaintenanceEntry {
  tableName: string
  label: string
  path?: string | null
  remark?: string | null
}

export interface SchemaColumn {
  columnName: string
  columnType: string
  nullable: boolean
  defaultValue?: string | null
  comment: string
  primaryKey: boolean
  extra?: string | null
  javaField?: string | null
  javaType?: string | null
  schemaDescription?: string | null
  allowableValues: string[]
}

export interface SchemaTable {
  tableName: string
  tableComment: string
  moduleKey: string
  entityClass?: string | null
  columns: SchemaColumn[]
  maintenance?: SchemaMaintenanceEntry | null
}

export interface SchemaDictionary {
  database: string
  generatedAt: string
  tableCount: number
  columnCount: number
  missingCommentCount: number
  tables: SchemaTable[]
}

/** 数据字典：库结构 + 实体注解的只读聚合，服务端缓存 60 秒 */
export function fetchSchemaDictionary() {
  return requestGet<SchemaDictionary>('/system/schema-dictionary')
}

/* ------------------------------ 接口链路 ------------------------------ */

export interface EndpointChainAction {
  pageMenuCode: string
  actionKey: string
  label: string
  description?: string | null
  sensitive: boolean
}

export interface EndpointChainService {
  interfaceName: string
  className: string
  moduleKey: string
}

export interface EndpointChainTable {
  tableName: string
  tableComment: string
  moduleKey: string
  mapperClass: string
}

export interface EndpointChainEndpoint {
  method: string
  path: string
  summary?: string | null
  description?: string | null
  permissionCode?: string | null
  moduleKey: string
  controllerClass: string
  controllerMethod: string
  actions: EndpointChainAction[]
  services: EndpointChainService[]
  tables: EndpointChainTable[]
}

export interface EndpointChain {
  generatedAt: string
  note: string
  endpointCount: number
  permissionCount: number
  endpoints: EndpointChainEndpoint[]
}

/** 接口链路：声明依赖的静态链路，服务端缓存 60 秒 */
export function fetchEndpointChains() {
  return requestGet<EndpointChain>('/system/endpoint-chains')
}

/* ------------------------------ 业务单据链路 ------------------------------ */

export interface DocumentLineageNode {
  code: string
  name: string
  moduleKey: string
  primaryTable: string
  relatedTables: string[]
  pagePath?: string | null
  permissionCode?: string | null
  description?: string | null
  confirmed: boolean
  remark?: string | null
  /** true = 模块显式登记的单据；false = 按数据字典补的全表节点 */
  declared: boolean
  /** 业务分组，仅用于页面分列/预设；可能为空 */
  category?: string | null
}

export interface DocumentLineageEdge {
  from: string
  to: string
  relation: string
  linkFields: string[]
  triggerLabel?: string | null
  triggerEndpoint?: string | null
  description?: string | null
  confirmed: boolean
  /** true = 模块显式声明的业务关系；false = 数据库外键自动推导 */
  declared: boolean
}

export interface DocumentLineage {
  generatedAt: string
  note: string
  documentCount: number
  edgeCount: number
  pendingCount: number
  documents: DocumentLineageNode[]
  edges: DocumentLineageEdge[]
}

/** 业务单据链路：各模块在代码里声明的生成/汇总/核销关系，不是运行记录 */
export function fetchDocumentLineage() {
  return requestGet<DocumentLineage>('/system/document-lineage')
}

// ==================== 第三方登录渠道配置 ====================

export interface AuthProviderSummary {
  id: string
  providerCode: string
  providerName: string
  providerType: string
  icon?: string | null
  sortNo?: number | null
  status: string
  clientId?: string | null
  /** 只告诉界面"密钥已配置"，密文不下发 */
  hasClientSecret: boolean
  authorizeUrl?: string | null
  tokenUrl?: string | null
  userinfoUrl?: string | null
  scope?: string | null
  tokenAuthMethod?: string | null
  redirectUri?: string | null
  extraConfig?: string | null
  remark?: string | null
  createdAt?: string | null
  updatedAt?: string | null
}

export interface AuthProviderPayload {
  /** 仅新增时提交；编辑时后端忽略 */
  providerCode?: string
  providerName: string
  providerType: string
  icon?: string
  sortNo?: number
  status: string
  clientId?: string
  /** 留空表示保持原值 */
  clientSecret?: string
  authorizeUrl?: string
  tokenUrl?: string
  userinfoUrl?: string
  scope?: string
  tokenAuthMethod?: string
  redirectUri?: string
  extraConfig?: string
  remark?: string
}

function normalizeAuthProvider(item: AuthProviderSummary): AuthProviderSummary {
  return {
    ...item,
    id: String(item.id),
  }
}

export function fetchAuthProviders() {
  return requestGet<AuthProviderSummary[]>('/system/auth-providers').then((items) =>
    items.map(normalizeAuthProvider)
  )
}

/** 当前已装配协议实现的渠道类型，新增时只能选这些 */
export function fetchAuthProviderTypes() {
  return requestGet<string[]>('/system/auth-providers/types')
}

export function createAuthProvider(payload: AuthProviderPayload) {
  return requestPost<AuthProviderSummary>('/system/auth-providers', payload).then(
    normalizeAuthProvider
  )
}

export function updateAuthProvider(id: string, payload: AuthProviderPayload) {
  return requestPut<AuthProviderSummary>(`/system/auth-providers/${id}`, payload).then(
    normalizeAuthProvider
  )
}

export function deleteAuthProvider(id: string) {
  return requestDelete<void>(`/system/auth-providers/${id}`)
}

/** 通用表单模式：create 新增 / edit 编辑 / view 只读详情 / action 业务动作 / dialog 列表弹窗字段定义 */
export type FormConfigMode = 'create' | 'edit' | 'view' | 'action' | 'dialog'

/** 通用表单容器：dialog 弹窗 / drawer 抽屉 */
export type FormConfigContainer = 'dialog' | 'drawer'

export interface FormConfigSummary {
  id: string
  formKey: string
  formName: string
  groupName?: string | null
  resourceCode?: string | null
  /** 由 resourceCode 反查到的菜单编码，管理页左树按它归类；未挂菜单时为空 */
  menuCode?: string | null
  mode: FormConfigMode
  container: FormConfigContainer
  configJson: string
  submitPermission?: string | null
  /** 提交按钮所需页面功能键（逗号分隔，任一命中即可见） */
  submitFeatureKeys?: string | null
  status: string
  sortNo?: number | null
  version?: number | null
  remark?: string | null
  createdAt?: string | null
  updatedAt?: string | null
}

/** 运行时定义：只含渲染与提交需要的字段，管理页信息不进页面 */
export interface FormConfigDefinition {
  formKey: string
  formName: string
  mode: FormConfigMode
  container: FormConfigContainer
  configJson: string
  submitPermission?: string | null
  /** 提交按钮所需页面功能键（逗号分隔，任一命中即可见） */
  submitFeatureKeys?: string | null
}

export interface FormConfigPayload {
  formKey?: string
  formName: string
  groupName?: string | null
  resourceCode?: string | null
  mode: FormConfigMode
  container: FormConfigContainer
  configJson: string
  submitPermission?: string | null
  submitFeatureKeys?: string | null
  status: string
  sortNo?: number
  remark?: string | null
  version?: number
}

export interface FormConfigListParams {
  keyword?: string
  resourceCode?: string
  mode?: string
  status?: string
}

/** 启用中的表单选择项：列表配置编辑器做 formKey 下拉用，不含 configJson */
export interface FormConfigOption {
  formKey: string
  formName: string
  groupName?: string | null
  resourceCode?: string | null
  mode: FormConfigMode
  container: FormConfigContainer
}

/** 表单使用处：哪条列表配置的哪个按钮引用了它 */
export interface FormConfigUsage {
  listConfigId: string
  resourceCode?: string | null
  resourceName?: string | null
  menuCode?: string | null
  listStatus?: string | null
  action: string
  actionLabel: string
  position?: string | null
  actionType?: string | null
}

function normalizeFormConfig(item: FormConfigSummary): FormConfigSummary {
  return { ...item, id: String(item.id) }
}

export function fetchFormConfigs(params?: FormConfigListParams) {
  return requestGet<FormConfigSummary[]>(
    '/system/form-configs',
    params as Record<string, unknown> | undefined
  ).then((items) => items.map(normalizeFormConfig))
}

/**
 * 表单配置页的菜单目录(后台端目录+页面,不含按钮)。
 * 单独挂在 system:form-config:manage 权限下，不要求列表配置管理权限。
 */
export function fetchFormConfigMenuOptions() {
  return requestGet<SystemMenuTreeNode[]>('/system/form-configs/menu-options').then((items) =>
    items.map(normalizeMenu)
  )
}

/** 按表单键批量取启用定义；未启用/不存在的键不会出现在返回 Map 里 */
export function fetchFormConfigDefinitions(keys: string[]) {
  return requestGet<Record<string, FormConfigDefinition>>('/system/form-configs/definitions', {
    keys: keys.join(','),
  })
}

export function createFormConfig(payload: FormConfigPayload) {
  return requestPost<FormConfigSummary>('/system/form-configs', payload).then(normalizeFormConfig)
}

export function updateFormConfig(id: string, payload: FormConfigPayload) {
  return requestPut<FormConfigSummary>(`/system/form-configs/${id}`, payload).then(
    normalizeFormConfig
  )
}

export function deleteFormConfig(id: string) {
  return requestDelete<void>(`/system/form-configs/${id}`)
}

/** 启用中的表单下拉候选；仅需登录，列表配置编辑器也可调用 */
export function fetchFormConfigOptions(keyword?: string) {
  return requestGet<FormConfigOption[]>('/system/form-configs/options', {
    keyword: keyword?.trim() || undefined,
  })
}

/** 查询引用该表单的列表动作：删除守卫与「使用处」弹窗共用 */
export function fetchFormConfigUsages(id: string) {
  return requestGet<FormConfigUsage[]>(`/system/form-configs/${id}/usages`)
}

/** 只改启停状态，不重写表单配置内容 */
export function updateFormConfigStatus(id: string, status: string, version: number) {
  return requestPut<FormConfigSummary>(`/system/form-configs/${id}/status`, {
    status,
    version,
  }).then(normalizeFormConfig)
}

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
