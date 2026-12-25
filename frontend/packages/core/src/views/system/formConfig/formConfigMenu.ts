import type { FormConfigSummary, SystemMenuTreeNode } from '@cornerstone/core/api/system'

/**
 * 表单配置页左侧菜单归类树的构建与过滤。
 *
 * <p>从 FormConfigManagementView.vue 抽出，全部是无副作用纯函数；页面只把响应式数据
 * 传进来再包一层 computed。</p>
 */

/**
 * 左树节点。key 用 menu:<menuCode> 与 @@all/@@unlinked 前缀；
 * 同一个菜单下可以挂多张表单，节点只需要一个键。
 */
export interface FormConfigMenuNode {
  key: string
  name: string
  menuCode?: string
  nodeType?: 'catalog' | 'menu'
  configCount: number
  synthetic?: boolean
  children?: FormConfigMenuNode[]
}

/** 菜单编码 → 该菜单下的表单数（只统计挂了菜单的表单） */
export function countConfigsByMenuCode(records: FormConfigSummary[]): Map<string, number> {
  const counts = new Map<string, number>()
  for (const row of records) {
    const code = row.menuCode?.trim()
    if (code) {
      counts.set(code, (counts.get(code) ?? 0) + 1)
    }
  }
  return counts
}

/** 菜单编码 → 菜单名，表格「所属菜单」列与左树共用 */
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

/** 未挂菜单（或挂到已删除菜单）的表单：单独成一类，保证任何表单都不会在树里消失 */
export function filterUnlinkedConfigs(
  records: FormConfigSummary[],
  menuLabelByCode: Map<string, string>
): FormConfigSummary[] {
  return records.filter((row) => {
    const code = row.menuCode?.trim()
    return !code || !menuLabelByCode.has(code)
  })
}

/** 目录节点选择时展开到其下所有页面：返回 menuCode → 后代页面编码 */
export function buildDescendantCodesByMenu(
  catalog: SystemMenuTreeNode[]
): Map<string, string[]> {
  const map = new Map<string, string[]>()
  const walk = (node: SystemMenuTreeNode): string[] => {
    const codes: string[] = []
    if (node.menuType === 'menu') {
      codes.push(node.menuCode)
    }
    for (const child of node.children ?? []) {
      codes.push(...walk(child))
    }
    map.set(node.menuCode, codes)
    return codes
  }
  for (const node of catalog) {
    walk(node)
  }
  return map
}

export function buildFormConfigMenuTree(
  catalog: SystemMenuTreeNode[],
  records: FormConfigSummary[],
  configCountByMenuCode: Map<string, number>,
  unlinkedCount: number
): FormConfigMenuNode[] {
  const build = (nodes: SystemMenuTreeNode[]): FormConfigMenuNode[] =>
    nodes.map((node) => {
      const children = node.children?.length ? build(node.children) : undefined
      const own = node.menuType === 'menu' ? (configCountByMenuCode.get(node.menuCode) ?? 0) : 0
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
      name: '全部表单',
      configCount: records.length,
      synthetic: true,
    },
    ...build(catalog),
    {
      key: '@@unlinked',
      name: '未关联资源的表单',
      configCount: unlinkedCount,
      synthetic: true,
    },
  ]
}

export function findMenuNode(
  nodes: FormConfigMenuNode[],
  key: string
): FormConfigMenuNode | null {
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

/** 左树选中的节点下的表单；「全部」直接返回整张列表 */
export function scopeRecordsByMenu(
  records: FormConfigSummary[],
  selectedMenuCode: string,
  selectedMenuNode: FormConfigMenuNode | null,
  descendantCodesByMenu: Map<string, string[]>,
  unlinkedConfigs: FormConfigSummary[]
): FormConfigSummary[] {
  if (selectedMenuCode === '@@all') {
    return records
  }
  if (selectedMenuCode === '@@unlinked') {
    return unlinkedConfigs
  }
  const menuCode = selectedMenuNode?.menuCode
  const codes = menuCode ? descendantCodesByMenu.get(menuCode) : undefined
  if (!codes?.length) {
    return []
  }
  const matched = new Set(codes)
  return records.filter((row) => {
    const code = row.menuCode?.trim()
    return code ? matched.has(code) : false
  })
}

/** 合成节点（全部/未关联）始终保留，避免筛选后看不到全局入口 */
export function filterFormConfigMenuNode(value: string, data: FormConfigMenuNode): boolean {
  return !value || Boolean(data.synthetic) || data.name.includes(value)
}
