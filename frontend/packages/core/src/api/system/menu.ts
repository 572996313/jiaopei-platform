import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { PageParams, PageResult } from '@cornerstone/core/api/common'

/** 后台菜单树节点（管理端目录/页面统一结构；按钮不进前端导航） */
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
  /** 历史权限码（sys_menu.permission_code，菜单表字段本轮仍在，仅展示不参与判权） */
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
  /** 历史权限码；本轮保留透传能力，菜单编辑界面已冻结不再提供输入框 */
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
  /** 历史权限码；本轮保留透传能力，菜单编辑界面已冻结不再提供输入框 */
  permissionCode?: string
  icon?: string
  sortNo?: number
  visible?: boolean
  status?: string
  remark?: string
}

/** 菜单 id/parentId 是雪花 Long：统一转字符串，防 19 位精度截断 */
export function normalizeMenu(node: SystemMenuTreeNode): SystemMenuTreeNode {
  return {
    ...node,
    id: String(node.id),
    parentId: node.parentId === null || node.parentId === undefined ? null : String(node.parentId),
    children: (node.children || []).map(normalizeMenu),
  }
}

export function fetchSystemMenusTree() {
  return requestGet<SystemMenuTreeNode[]>('/system/menus/tree').then((items) =>
    items.map(normalizeMenu)
  )
}

export interface SystemMenuPageParams extends PageParams {
  /** 左树选中的节点 id；目录节点包含其下所有后代节点，页面节点只匹配自身 */
  menuId?: string
}

/** 菜单管理页右表分页：平铺返回，默认按排序号、菜单编码升序 */
export function fetchSystemMenuPage(params: SystemMenuPageParams) {
  return requestGet<PageResult<SystemMenuTreeNode>>('/system/menus/page', { ...params }).then(
    (result) => ({
      ...result,
      records: (result.records || []).map(normalizeMenu),
    })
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
