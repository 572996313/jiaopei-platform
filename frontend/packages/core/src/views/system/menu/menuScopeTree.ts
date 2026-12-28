import type { SystemMenuTreeNode } from '@cornerstone/core/api/system'

/**
 * 菜单管理页左树（作用范围树）的纯逻辑：目录/页面两层结构、页面计数与节点查找。
 *
 * <p>从 MenuManagementView.vue 抽出。2026-12 起菜单不再有按钮节点：
 * 按钮在列表配置里维护，授权粒度由页面功能承载，菜单树只剩「分组 → 页面」两层。</p>
 */

export interface MenuScopeNode {
  key: string
  name: string
  menuId?: string
  nodeType?: 'catalog' | 'menu'
  /** 后代页面数（不含自身），目录节点显示 */
  pageCount: number
  synthetic?: boolean
  children?: MenuScopeNode[]
}

/** 合成的「全部菜单」节点 key，选中它时右侧展示整棵树 */
export const ALL_SCOPE_KEY = '@@all'

/** 统计一棵菜单子树里的页面数量 */
export function countMenuPages(nodes: SystemMenuTreeNode[]): number {
  let pages = 0
  const walk = (list: SystemMenuTreeNode[]) => {
    for (const node of list) {
      if (node.menuType === 'menu') {
        pages += 1
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(nodes)
  return pages
}

/** 统计一个节点下的页面数量（左树行尾的提示） */
function countDescendants(node: SystemMenuTreeNode): number {
  return countMenuPages(node.children ?? [])
}

/** 左树数据：只保留目录与页面，头部挂一个合成的「全部菜单」节点 */
export function buildMenuScopeTree(tree: SystemMenuTreeNode[]): MenuScopeNode[] {
  const build = (nodes: SystemMenuTreeNode[]): MenuScopeNode[] =>
    nodes
      .filter((node) => node.menuType !== 'button')
      .map((node) => ({
        key: `menu:${node.id}`,
        name: node.menuName,
        menuId: node.id,
        nodeType: node.menuType === 'menu' ? 'menu' : 'catalog',
        pageCount: countDescendants(node),
        children: node.children?.length ? build(node.children) : undefined,
      }))

  return [
    {
      key: ALL_SCOPE_KEY,
      name: '全部菜单',
      pageCount: countMenuPages(tree),
      synthetic: true,
    },
    ...build(tree),
  ]
}

/** 父节点候选只剩目录：菜单树只有「分组 → 页面」两层，页面下不再允许挂节点 */
export function buildParentTreeData(tree: SystemMenuTreeNode[]): SystemMenuTreeNode[] {
  const prune = (nodes: SystemMenuTreeNode[]): SystemMenuTreeNode[] =>
    nodes
      .filter((node) => node.menuType !== 'menu')
      .map((node) => ({
        ...node,
        children: node.children?.length ? prune(node.children) : undefined,
      }))
  return prune(tree)
}

/** 菜单 id → 菜单名，右表「上级菜单」列与左树共用 */
export function buildMenuNameById(tree: SystemMenuTreeNode[]): Map<string, string> {
  const names = new Map<string, string>()
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      names.set(node.id, node.menuName)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(tree)
  return names
}

/** 菜单树异步加载，default-expand-all 只在挂载时生效，用响应式展开键才能在数据晚到时展开 */
export function buildExpandedScopeKeys(tree: SystemMenuTreeNode[]): string[] {
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'button') {
        continue
      }
      keys.push(`menu:${node.id}`)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(tree)
  return keys
}

export function findScopeNode(nodes: MenuScopeNode[], key: string): MenuScopeNode | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node
    }
    const hit = node.children ? findScopeNode(node.children, key) : null
    if (hit) {
      return hit
    }
  }
  return null
}

export function findMenuNodeById(
  nodes: SystemMenuTreeNode[],
  id: string
): SystemMenuTreeNode | null {
  for (const node of nodes) {
    if (node.id === id) {
      return node
    }
    const hit = node.children ? findMenuNodeById(node.children, id) : null
    if (hit) {
      return hit
    }
  }
  return null
}

/** 选中节点被删除时退回父节点；父节点也不在了就回「全部菜单」 */
export function resolveFallbackScopeKey(
  scopeTree: MenuScopeNode[],
  parentId?: string | null
): string {
  if (parentId && findScopeNode(scopeTree, `menu:${parentId}`)) {
    return `menu:${parentId}`
  }
  return ALL_SCOPE_KEY
}
