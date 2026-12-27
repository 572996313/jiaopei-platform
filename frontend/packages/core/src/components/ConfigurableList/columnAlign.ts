import type { ListColumnConfig } from './types'

/** 数据单元格对齐方式（表头全站固定居中，不受此项影响） */
export type ColumnAlign = 'left' | 'center' | 'right'

/** 自动居中的列类型：枚举、布尔、标签、时间这类短值居中便于扫视 */
const CENTER_TYPES = new Set(['dict', 'map', 'boolean', 'tags', 'datetime'])

/** 自动右对齐的数值类渲染器：金额、文件大小等可比较/可求和的量值 */
const RIGHT_RENDERERS = new Set(['amountCurrency', 'fileSize'])

/**
 * 解析列的数据对齐方式：显式 align 优先；缺省按列语义自动推导——
 * 枚举/布尔/标签/时间居中，金额/大小等数值右对齐，其余文本左对齐。
 * 纯文本数值列（如层级、排序号）无法从类型推导，需在 columns_json 显式写 align=right。
 */
export function resolveColumnAlign(column: ListColumnConfig): ColumnAlign {
  if (column.align === 'left' || column.align === 'center' || column.align === 'right') {
    return column.align
  }
  if (column.renderer && RIGHT_RENDERERS.has(column.renderer)) {
    return 'right'
  }
  if (column.type && CENTER_TYPES.has(column.type)) {
    return 'center'
  }
  return 'left'
}
