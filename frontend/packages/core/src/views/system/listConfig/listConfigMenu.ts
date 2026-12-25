import type { SystemMenuTreeNode } from '@cornerstone/core/api/system'

/**
 * 列表配置页左侧菜单归类树的构建、查找与过滤。
 *
 * <p>从 ListConfigManagementView.vue 抽出，全部是无副作用纯函数；页面只把响应式数据
 * 传进来再包一层 computed。</p>
 */

/**
 * 左树节点。key 用 menu:<menuCode> 与 @@all/@@unlinked 前缀，
 * 不用 menuCode 直接当 key：同一个菜单下可能挂多条配置，但节点只需一个键。
 */
export interface ListConfigMenuNode {
  key: string
  name: string
  menuCode?: string
  nodeType?: 'catalog' | 'menu'
  configCount: number
  synthetic?: boolean
  children?: ListConfigMenuNode[]
}

/** 菜单编码 → 菜单名，列表「所属菜单」列与左树共用 */
export function buildMenuLabelByCode(catalog: SystemMenuTreeNode[]): Map<string, string> {
  const labels = new Map<string, string>()
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      labels.set(node.menuCode, node.menuName)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(catalog)
  return labels
}

/** 后台页面节点总数：左树头部徽标 */
export function countMenuPages(catalog: SystemMenuTreeNode[]): number {
  let count = 0
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'menu') {
        count += 1
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(catalog)
  return count
}

/**
 * 默认展开的节点键。菜单目录是异步加载的，default-expand-all 只在初始挂载时生效，
 * 数据晚到就只剩折叠状态；用响应式的 default-expanded-keys 才能在加载后自动展开。
 */
export function collectExpandedMenuKeys(catalog: SystemMenuTreeNode[]): string[] {
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      keys.push(`menu:${node.menuCode}`)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(catalog)
  return keys
}

/** 后端统计的菜单编码 → 该菜单直接关联的配置条数，展开为树节点上的累计徽标 */
export function buildMenuTree(
  catalog: SystemMenuTreeNode[],
  configCountByMenuCode: Record<string, number>,
  configTotalAll: number,
  configUnlinkedTotal: number
): ListConfigMenuNode[] {
  const build = (nodes: SystemMenuTreeNode[]): ListConfigMenuNode[] =>
    nodes.map((node) => {
      const children = node.children?.length ? build(node.children) : undefined
      const own = node.menuType === 'menu' ? (configCountByMenuCode[node.menuCode] ?? 0) : 0
      const childCount = children?.reduce((sum, child) => sum + child.configCount, 0) ?? 0
      return {
        key: `menu:${node.menuCode}`,
        name: node.menuName,
        menuCode: node.menuCode,
        nodeType: node.menuType === 'menu' ? 'menu' : 'catalog',
        configCount: own + childCount,
        children,
      }
    })
  return [
    {
      key: '@@all',
      name: '全部列表配置',
      configCount: configTotalAll,
      synthetic: true,
    },
    ...build(catalog),
    {
      key: '@@unlinked',
      name: '未挂菜单的配置',
      configCount: configUnlinkedTotal,
      synthetic: true,
    },
  ]
}

/** 编辑弹窗「所属菜单」下拉：只有页面节点可选，目录置灰但仍可展开定位 */
export function buildMenuSelectTreeData(
  catalog: SystemMenuTreeNode[]
): Array<Record<string, unknown>> {
  const build = (nodes: SystemMenuTreeNode[]): Array<Record<string, unknown>> =>
    nodes.map((node) => ({
      value: node.menuCode,
      label: node.menuName,
      disabled: node.menuType !== 'menu',
      children: node.children?.length ? build(node.children) : undefined,
    }))
  return build(catalog)
}

export function findMenuNode(
  nodes: ListConfigMenuNode[],
  key: string
): ListConfigMenuNode | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node
    }
    const hit = node.children ? findMenuNode(node.children, key) : null
    if (hit) {
      return hit
    }
  }
  return null
}

/** 当前左树范围 → 分页接口参数：目录节点的后代页面展开由后端完成，前端不再持有全量编码表 */
export function scopeParamsOf(
  selectedMenuCode: string,
  selectedMenuNode: ListConfigMenuNode | null
): { menuCode?: string; unlinked?: boolean } {
  if (selectedMenuCode === '@@all') {
    return {}
  }
  if (selectedMenuCode === '@@unlinked') {
    return { unlinked: true }
  }
  const menuCode = selectedMenuNode?.menuCode
  return menuCode ? { menuCode } : {}
}

/** 合成节点（全部/未挂菜单）始终保留，避免筛选后看不到全局入口 */
export function filterMenuNode(value: string, data: ListConfigMenuNode): boolean {
  return !value || Boolean(data.synthetic) || data.name.includes(value)
}
