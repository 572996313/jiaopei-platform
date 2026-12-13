import type { DocumentLineageEdge, DocumentLineageNode } from '@cornerstone/core/api/system'

/** 业务分组的展示顺序；未登记的表统一落到「仅表」 */
export const CATEGORY_ORDER = ['主数据', '收费', '金额汇总', '教务执行']

const CATEGORY_KEYS: Record<string, string> = {
  主数据: 'master',
  收费: 'fee',
  金额汇总: 'amount',
  教务执行: 'teach',
}

export const CATEGORY_LABELS: Record<string, string> = {
  master: '主数据',
  fee: '收费',
  amount: '金额汇总',
  teach: '教务执行',
  table: '仅表',
  other: '其他',
}

/** 分组键用于节点配色和筛选器分组，避免把中文直接写进 class */
export function categoryKey(category?: string | null): string {
  if (!category) {
    return 'table'
  }
  return CATEGORY_KEYS[category] ?? 'other'
}

export function categoryLabel(category?: string | null): string {
  if (!category) {
    return '仅表'
  }
  return category
}

/** 展示方向上的关系：核销按阅读习惯画成「应收明细 → 收款流水」，自环不进入画布 */
export interface DisplayEdge extends DocumentLineageEdge {
  /** true = 展示方向与数据方向相反 */
  reversed: boolean
  /** 原始数据方向，详情里说明用 */
  sourceFrom: string
  sourceTo: string
}

export function edgeKey(edge: DocumentLineageEdge): string {
  return `${edge.from}->${edge.to}:${edge.relation}:${edge.declared ? 'declared' : 'fk'}`
}

/**
 * 把接口返回的关系转成画布方向。
 *
 * <p>「核销」的数据方向是 收款流水 → 应收明细（收款引用明细），
 * 但业务员读图时是「这条应收被哪笔收款核销了」，所以展示时反转。
 * 自引用（结转）不进画布，避免自环把分层布局挤乱，改在节点详情里说明。</p>
 *
 * <p>同一对单据已经有显式业务关系时，不再重复画反方向的外键：
 * 例如「台账 → 明细」已声明为「展开」，明细侧指回台账的外键只是同一件事的数据库实现，
 * 两条都画会让清单里同一对单据同时出现在上下游。</p>
 */
export function toDisplayEdges(edges: DocumentLineageEdge[]): DisplayEdge[] {
  const declaredPairs = new Set<string>()
  for (const edge of edges) {
    if (edge.declared) {
      declaredPairs.add(pairKey(edge.from, edge.to))
    }
  }

  const result: DisplayEdge[] = []
  for (const edge of edges) {
    if (edge.from === edge.to) {
      continue
    }
    if (!edge.declared && declaredPairs.has(pairKey(edge.from, edge.to))) {
      continue
    }
    const reversed = edge.relation === '核销'
    result.push({
      ...edge,
      from: reversed ? edge.to : edge.from,
      to: reversed ? edge.from : edge.to,
      sourceFrom: edge.from,
      sourceTo: edge.to,
      reversed,
    })
  }
  return result
}

/** 无序对键：A → B 与 B → A 视为同一对 */
function pairKey(left: string, right: string): string {
  return left < right ? `${left}\u0000${right}` : `${right}\u0000${left}`
}

/** 节点自身或相邻关系待确认，都算「待确认」，与清单视图口径一致 */
export function isPendingNode(node: DocumentLineageNode, edges: DocumentLineageEdge[]): boolean {
  if (!node.confirmed) {
    return true
  }
  return edges.some(
    (edge) => (edge.from === node.code || edge.to === node.code) && !edge.confirmed
  )
}

/** 从某个节点出发，沿上下游收集整条可达链路；只走画布上可见的关系 */
export function collectPath(
  code: string,
  edges: DisplayEdge[],
  visibleCodes: Set<string>
): { nodes: Set<string>; edges: Set<string> } {
  const nodes = new Set<string>([code])
  const edgeIds = new Set<string>()

  const walk = (direction: 'down' | 'up') => {
    const queue = [code]
    while (queue.length) {
      const current = queue.shift() as string
      for (const edge of edges) {
        if (!visibleCodes.has(edge.from) || !visibleCodes.has(edge.to)) {
          continue
        }
        const match = direction === 'down' ? edge.from === current : edge.to === current
        if (!match) {
          continue
        }
        edgeIds.add(edgeKey(edge))
        const next = direction === 'down' ? edge.to : edge.from
        if (!nodes.has(next)) {
          nodes.add(next)
          queue.push(next)
        }
      }
    }
  }

  walk('down')
  walk('up')
  return { nodes, edges: edgeIds }
}

/** 节点卡片上的副标题：取说明的第一句，太长时交给 CSS 截断 */
export function nodeHint(node: DocumentLineageNode): string {
  const text = node.description?.trim()
  if (!text) {
    return node.declared ? '未填写业务说明' : '数据字典里的表，尚未登记业务关系'
  }
  const first = text.split(/[。；;]/)[0]
  return first || text
}
