/**
 * 可配置查询条件（后端 PageQuery.conditions）的前端组装与展示口径。
 *
 * 协议：conditions 是 GET 单参数，值是 JSON 数组字符串。**必须 JSON.stringify 后整体传**——
 * 传数组会被 axios 序列化成 `conditions[0][field]`，Spring 绑不进 String，条件会静默失效。
 * 操作符词表与后端 QueryConditionSupport、消息事件条件同一套：eq/ne/gt/gte/lt/lte/contains/in。
 */

/** 查询操作符，与后端白名单同词表 */
export type Operator = 'eq' | 'ne' | 'gt' | 'gte' | 'lt' | 'lte' | 'contains' | 'in'

/** 操作符中文标签，配置编辑器与页面提示共用 */
export const OPERATOR_LABELS: Record<Operator, string> = {
  eq: '等于',
  ne: '不等于',
  gt: '大于',
  gte: '大于等于',
  lt: '小于',
  lte: '小于等于',
  contains: '包含',
  in: '属于（多选）',
}

/** 配置编辑器下拉选项（带英文值，便于对照 JSON） */
export const OPERATOR_OPTIONS = (Object.keys(OPERATOR_LABELS) as Operator[]).map((value) => ({
  value,
  label: `${OPERATOR_LABELS[value]}（${value}）`,
}))

/** 一条待组装的查询条件：单值用 value，in 用 values */
export interface ConditionEntry {
  field: string
  op: Operator
  value?: string | null
  values?: string[] | null
}

/** 后端协议里的单条条件（落库/传输形状） */
export interface ConditionPayload {
  field: string
  op: Operator
  value?: string
  values?: string[]
}

/** 空值判定：null/undefined/空白字符串都视为「用户没填」 */
function isBlank(value: string | null | undefined): boolean {
  return value === null || value === undefined || value.trim() === ''
}

/** 把草稿条件压成后端协议数组，空值条件直接丢弃；in 的空数组也丢弃 */
export function buildConditionPayload(entries: ConditionEntry[]): ConditionPayload[] {
  const payload: ConditionPayload[] = []
  for (const entry of entries) {
    if (!entry.field) {
      continue
    }
    if (entry.op === 'in') {
      const values = (entry.values ?? []).map((item) => item.trim()).filter((item) => item !== '')
      if (values.length === 0) {
        continue
      }
      payload.push({ field: entry.field, op: entry.op, values })
      continue
    }
    if (isBlank(entry.value)) {
      continue
    }
    payload.push({ field: entry.field, op: entry.op, value: (entry.value as string).trim() })
  }
  return payload
}

/**
 * 组装 conditions 参数字符串：无有效条件时返回 undefined（不传该参数），
 * 避免给接口塞一个空数组字符串。
 */
export function buildConditions(entries: ConditionEntry[]): string | undefined {
  const payload = buildConditionPayload(entries)
  return payload.length > 0 ? JSON.stringify(payload) : undefined
}
