import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import type { FormExpressionMap } from './types'

/** 表达式求值上下文：白名单里的 row/params/context/form/data 五个根 */
export interface FormExpressionScope {
  row?: Record<string, any>
  params?: Record<string, any>
  context?: RenderContext
  form?: Record<string, any>
  data?: Record<string, any>
}

/** 按点号读取嵌套值（row.student.parent.name） */
export function readPath(root: unknown, path: string): unknown {
  let value: unknown = root
  for (const part of path.split('.')) {
    if (value === null || value === undefined || typeof value !== 'object') {
      return undefined
    }
    value = (value as Record<string, unknown>)[part]
  }
  return value
}

/** const: 后面的字面量：布尔/空/数字走类型化解析，其余保持字符串 */
function parseConst(raw: string): unknown {
  const text = raw.trim()
  if (text === 'true') {
    return true
  }
  if (text === 'false') {
    return false
  }
  if (text === 'null') {
    return null
  }
  if (/^-?\d+(\.\d+)?$/.test(text)) {
    return Number(text)
  }
  if ((text.startsWith('{') && text.endsWith('}')) || (text.startsWith('[') && text.endsWith(']'))) {
    try {
      return JSON.parse(text)
    } catch {
      return text
    }
  }
  return raw
}

/**
 * 求值单个表达式。只认白名单前缀，未知写法返回 undefined，
 * 绝不落到 eval / new Function，避免配置被当成任意代码执行。
 */
export function resolveExpression(expression: unknown, scope: FormExpressionScope): unknown {
  if (expression === null || expression === undefined) {
    return null
  }
  if (typeof expression === 'number' || typeof expression === 'boolean') {
    return expression
  }
  if (typeof expression === 'object') {
    const value = expression as { const?: unknown }
    return Object.prototype.hasOwnProperty.call(value, 'const') ? value.const : undefined
  }
  if (typeof expression !== 'string') {
    return undefined
  }
  if (expression.startsWith('const:')) {
    return parseConst(expression.slice('const:'.length))
  }
  const dot = expression.indexOf('.')
  const root = dot >= 0 ? expression.slice(0, dot) : expression
  const path = dot >= 0 ? expression.slice(dot + 1) : ''
  const roots: Record<string, unknown> = {
    row: scope.row,
    params: scope.params,
    context: scope.context,
    form: scope.form,
    data: scope.data,
  }
  if (!(root in roots)) {
    console.warn(`[FormSurface] 不支持的表达式根：${expression}`)
    return undefined
  }
  return path ? readPath(roots[root], path) : roots[root]
}

/** 映射表逐项求值；undefined 视为未取到值，直接省略该键 */
export function resolveExpressionMap(
  map: FormExpressionMap | undefined,
  scope: FormExpressionScope
): Record<string, unknown> | undefined {
  if (!map) {
    return undefined
  }
  const result: Record<string, unknown> = {}
  for (const [key, expression] of Object.entries(map)) {
    const value = resolveExpression(expression, scope)
    if (value !== undefined) {
      result[key] = value
    }
  }
  return result
}

/** 站内相对路径校验：拒绝外链、协议相对地址、路径穿越与反斜杠 */
export function assertSafeApi(api: string): string {
  if (
    !api ||
    !api.startsWith('/') ||
    api.startsWith('//') ||
    api.includes('://') ||
    api.includes('..') ||
    api.includes('\\') ||
    api.includes(' ')
  ) {
    throw new Error(`接口路径必须是站内相对路径，且不能包含 ..、反斜杠或空格：${api}`)
  }
  return api
}

/** 替换路径模板里的 {key}，值做 URL 编码；缺参数时直接报错，不发出半截请求 */
export function resolvePathTemplate(template: string, values?: Record<string, unknown>): string {
  const resolved = template.replace(/\{([^}]+)\}/g, (_match, name: string) => {
    const value = values?.[name]
    if (value === null || value === undefined || value === '') {
      throw new Error(`接口路径缺少参数「${name}」：${template}`)
    }
    return encodeURIComponent(String(value))
  })
  return assertSafeApi(resolved)
}
