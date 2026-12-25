import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'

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
