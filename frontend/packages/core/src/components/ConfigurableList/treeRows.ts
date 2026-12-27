/**
 * 平铺行 → 嵌套树的通用组树逻辑，供两处共用：
 * - ConfigurableList 的树表模式（右侧列表按 id/parentId 组树）；
 * - TreeListPage 的左树面板（左树数据来自一个全量列表配置，同样平铺组树）。
 */

/**
 * 树表行归一：接口返回嵌套 children 的（部门管理等旧树表端点）原样使用；
 * 返回平铺行的（通用列表 /list 端点，行带 id/parentId）按父子引用挂成嵌套结构。
 * 父节点不在集合内的行（关键字按行过滤掉祖先时）提升为根，保证搜索结果不丢行；
 * 行的相对顺序保持后端排序不变（defaultSorts 排好序再组树，各层内顺序一致）。
 * id/parentId 统一转字符串配对，兼容大小写混传的雪花/种子 id。
 */
export function normalizeTreeRows(
  rows: Record<string, any>[],
  childrenField?: string
): Record<string, any>[] {
  if (!rows.length) {
    return rows
  }
  const childrenKey = childrenField || 'children'
  if (rows.some((row) => row && Array.isArray(row[childrenKey]))) {
    return rows
  }
  const nodes = new Map<string, Record<string, any>>()
  for (const row of rows) {
    row[childrenKey] = []
    nodes.set(String(row.id), row)
  }
  const roots: Record<string, any>[] = []
  for (const row of rows) {
    const parent = row.parentId == null ? undefined : nodes.get(String(row.parentId))
    if (!parent || parent === row) {
      roots.push(row)
    } else {
      parent[childrenKey].push(row)
    }
  }
  return roots
}

/**
 * 树节点 id/parentId 递归转字符串：el-tree 的 node-key 按严格相等匹配，
 * 种子库 id 是数字、生产是雪花字符串，不归一就会出现"点了选中不了"。
 */
export function normalizeTreeNodeIds(
  nodes: Record<string, any>[],
  childrenField?: string
): Record<string, any>[] {
  const childrenKey = childrenField || 'children'
  return nodes.map((node) => ({
    ...node,
    id: String(node.id),
    parentId: node.parentId === null || node.parentId === undefined ? null : String(node.parentId),
    [childrenKey]: Array.isArray(node[childrenKey])
      ? normalizeTreeNodeIds(node[childrenKey], childrenKey)
      : [],
  }))
}

/** 在嵌套树里按 id 找节点（按字符串比较），找不到返回 null */
export function findTreeNodeById(
  nodes: Record<string, any>[],
  id: string,
  childrenField?: string
): Record<string, any> | null {
  const childrenKey = childrenField || 'children'
  for (const node of nodes) {
    if (String(node?.id) === id) {
      return node
    }
    const children = Array.isArray(node?.[childrenKey]) ? node[childrenKey] : []
    const found = children.length ? findTreeNodeById(children, id, childrenKey) : null
    if (found) {
      return found
    }
  }
  return null
}
