import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import { normalizeMenu } from '@cornerstone/core/api/system/menu'
import type { SystemMenuTreeNode } from '@cornerstone/core/api/system/menu'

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
