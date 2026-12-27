import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { PageParams, PageResult } from '@cornerstone/core/api/common'
import { normalizeMenu } from '@cornerstone/core/api/system/menu'
import type { SystemMenuTreeNode } from '@cornerstone/core/api/system/menu'

/** 菜单编辑器「通用列表页」资源编码下拉项 */
export interface ListConfigOption {
  id: string
  resourceCode: string
  resourceName: string
  menuCode?: string | null
  status?: string | null
  /**
   * 页面壳的 paged 标记：显式 paged=false（全量列表）才允许当左树；
   * true=显式分页，null=未配置（按默认分页渲染）或 page_json 非法。
   */
  paged?: boolean | null
}

/** 列表配置被菜单引用的一条记录（引用关系从菜单 props_json 现场派生，后端不维护登记表） */
export interface ListConfigReference {
  menuId: string
  menuCode: string
  menuName: string
  path?: string | null
  /** 前端组件注册键（如 tree-list） */
  component?: string | null
  /** 引用本配置的组件参数键：resourceCode=主列表 / treeResourceCode=左树列表 */
  propKeys: string[]
}

/**
 * 参数键 → 维护提示里的角色文案。只翻译当前注册表在用的两个键，
 * 未来模板新增引用键时这里会原样显示键名——宁可不翻译也别维护一份会漂移的键表。
 */
export function describeListConfigReferenceRole(propKeys: string[]): string {
  const labels = propKeys.map((key) => {
    if (key === 'resourceCode') {
      return '主列表'
    }
    if (key === 'treeResourceCode') {
      return '左树列表'
    }
    return key
  })
  return labels.join('、')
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
  /** 通用查询元数据 JSON(固定过滤/默认排序/前置校验 hook) */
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

/**
 * 查询一份列表配置被哪些菜单引用（主列表/左树等）。配置维护页用它展示影响面，
 * 并在保存前向维护者确认「这次改动会影响谁」。
 */
export function fetchListConfigReferences(resourceCode: string) {
  return requestGet<ListConfigReference[]>(
    `/system/list-configs/${encodeURIComponent(resourceCode)}/references`
  ).then((items) => items.map((item) => ({ ...item, menuId: String(item.menuId) })))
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
