/**
 * crud_json 的通用适配层。
 *
 * 只把「常规 CRUD」翻译成 CrudPageOptions：
 *   - REST 接口：默认从 endpoint 去掉 /page 推导 base，按 POST/PUT/DELETE/POST batch-delete 约定拼路径；
 *   - payload 策略：fields 裁剪、trim、空串转 null；
 *   - 行规则：独立导出 compileRowRule，供 action 处理器组合 visibleWhen/disabledWhen/skipWhen。
 *
 * 这里不执行任意表达式、不读取页面业务状态；机构/校区等安全范围仍由宿主 crud.fixedParams 提供。
 */
import { requestDelete, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { CrudPageConfig, CrudPageOptions, CrudPayloadRuleConfig, CrudRowRule } from './types'

/** 路径必须是站内相对路径：拒绝协议、上跳、查询串、锚点与反斜杠 */
export function safePath(path: string): string | null {
  const trimmed = path.trim()
  if (!trimmed.startsWith('/')) {
    return null
  }
  if (
    trimmed.includes('://') ||
    trimmed.includes('..') ||
    trimmed.includes('?') ||
    trimmed.includes('#') ||
    trimmed.includes('\\')
  ) {
    return null
  }
  return trimmed
}

/** 从 endpoint 去掉末尾 /page 推导资源 base */
function deriveBase(endpoint: string): string | null {
  return safePath(endpoint.replace(/\/page\/?$/, ''))
}

function joinUrl(base: string, path: string): string {
  if (!path || path === '/') {
    return base
  }
  return `${base.replace(/\/+$/, '')}/${path.replace(/^\/+/, '')}`
}

/** 端点 path 支持 {id} 占位符；空串表示直接落在 base 上，非法返回 null */
function endpointPath(raw: string | undefined, fallback: string): string | null {
  const value = raw === undefined ? fallback : raw
  if (value.trim() === '') {
    return ''
  }
  return safePath(value)
}

/** 按字段策略生成 payload：先裁剪，再 trim，最后空串转 null */
export function buildPayloadByRule(
  form: Record<string, any>,
  rule: CrudPayloadRuleConfig
): Record<string, any> {
  const result: Record<string, any> = {}
  const fields = rule.fields?.filter((field) => typeof field === 'string' && field.trim())
  if (fields?.length) {
    for (const field of fields) {
      if (field in form) {
        result[field] = form[field]
      }
    }
  } else {
    Object.assign(result, form)
  }

  for (const field of rule.trim ?? []) {
    if (typeof result[field] === 'string') {
      result[field] = result[field].trim()
    }
  }
  for (const field of rule.emptyToNull ?? []) {
    if (typeof result[field] === 'string') {
      const trimmed = result[field].trim()
      result[field] = trimmed === '' ? null : trimmed
    }
  }
  return result
}

function isEmptyValue(value: unknown): boolean {
  if (value === null || value === undefined) {
    return true
  }
  if (typeof value === 'string') {
    return value.trim() === ''
  }
  if (Array.isArray(value)) {
    return value.length === 0
  }
  return false
}

/**
 * 显式真值口径：只有 true / 1 / "true" / "1" / "yes" 算真，
 * 避免后端把布尔序列化成 "0"、"false" 时被 JS 原生 truthy 误判。
 */
function isTruthyValue(value: unknown): boolean {
  if (value === true || value === 1) {
    return true
  }
  if (typeof value === 'string') {
    const normalized = value.trim().toLowerCase()
    return normalized === 'true' || normalized === '1' || normalized === 'yes'
  }
  return false
}

/** 编译声明式行规则；非法规则返回 undefined，等同于未配置 */
export function compileRowRule(
  rule: CrudRowRule | null | undefined
): ((row?: Record<string, any>) => boolean) | undefined {
  if (!rule || typeof rule.field !== 'string' || !rule.field.trim()) {
    return undefined
  }
  const field = rule.field.trim()
  switch (rule.op) {
    case 'eq':
      return (row) => row?.[field] === rule.value
    case 'ne':
      return (row) => row?.[field] !== rule.value
    case 'in':
      return (row) => Array.isArray(rule.value) && rule.value.includes(row?.[field])
    case 'notIn':
      return (row) => !Array.isArray(rule.value) || !rule.value.includes(row?.[field])
    case 'empty':
      return (row) => isEmptyValue(row?.[field])
    case 'notEmpty':
      return (row) => !isEmptyValue(row?.[field])
    case 'truthy':
      return (row) => isTruthyValue(row?.[field])
    case 'falsy':
      return (row) => !isTruthyValue(row?.[field])
    default:
      return undefined
  }
}

/**
 * 把 crud_json 翻译成 CrudPageOptions。
 * 没有 api 或路径非法时返回 undefined：宁可不接管，也不猜测错误接口。
 */
export function buildConfigCrud(page: CrudPageConfig): CrudPageOptions | undefined {
  const crud = page.crud
  const api = crud?.api
  if (!crud || !api) {
    return undefined
  }
  if ((api.mode ?? 'rest') !== 'rest') {
    return undefined
  }

  const base = api.base ? safePath(api.base) : deriveBase(page.list.endpoint)
  if (!base) {
    console.warn(
      `[ConfigurableCrudPage] 资源 ${page.resourceCode} 的 crud_json.api.base 不是合法的站内路径，已跳过配置化 CRUD`
    )
    return undefined
  }

  const createPath = endpointPath(api.create?.path, '')
  const updatePath = endpointPath(api.update?.path, '/{id}')
  const deletePath = endpointPath(api.delete?.path, '/{id}')
  const batchDeletePath = endpointPath(api.batchDelete?.path, '/batch-delete')
  if (
    createPath === null ||
    updatePath === null ||
    deletePath === null ||
    batchDeletePath === null
  ) {
    console.warn(
      `[ConfigurableCrudPage] 资源 ${page.resourceCode} 的 crud_json.api 端点路径非法，已跳过配置化 CRUD`
    )
    return undefined
  }

  const idField = typeof api.idField === 'string' && api.idField.trim() ? api.idField.trim() : 'id'
  const idsField =
    typeof api.batchDelete?.idsField === 'string' && api.batchDelete.idsField.trim()
      ? api.batchDelete.idsField.trim()
      : 'ids'

  const options: CrudPageOptions = {
    rowKey: idField,
    createApi: (payload) => requestPost(joinUrl(base, createPath), payload as object),
    updateApi: (id, payload) =>
      requestPut(
        joinUrl(base, updatePath.replace('{id}', encodeURIComponent(id))),
        payload as object
      ),
    deleteApi: (id) =>
      requestDelete(joinUrl(base, deletePath.replace('{id}', encodeURIComponent(id)))),
    batchDeleteApi: (rows) =>
      requestPost(joinUrl(base, batchDeletePath), {
        [idsField]: rows.map((row) => String(row?.[idField] ?? '')),
      }),
  }

  const status = api.status
  if (status) {
    const statusPath = endpointPath(status.path, '/{id}/status')
    if (statusPath === null) {
      console.warn(
        `[ConfigurableCrudPage] 资源 ${page.resourceCode} 的 crud_json.api.status.path 不是合法的站内路径，已忽略启停配置`
      )
    } else {
      const statusField =
        typeof status.field === 'string' && status.field.trim() ? status.field.trim() : 'status'
      const activeValue =
        typeof status.activeValue === 'string' ? status.activeValue : 'active'
      const inactiveValue =
        typeof status.inactiveValue === 'string' ? status.inactiveValue : 'disabled'
      const statusMethod =
        typeof status.method === 'string' && status.method.toUpperCase() === 'POST' ? 'POST' : 'PUT'
      options.toggleStatusApi = (row, targetStatus) => {
        const id = row?.[idField]
        const next =
          targetStatus ??
          (row?.[statusField] === activeValue ? inactiveValue : activeValue)
        const url = joinUrl(
          base,
          statusPath.replace('{id}', encodeURIComponent(String(id ?? '')))
        )
        const body = { [statusField]: next }
        return statusMethod === 'POST' ? requestPost(url, body) : requestPut(url, body)
      }
      options.actionExtras = {
        ...(options.actionExtras ?? {}),
        toggleStatus: {
          ...(options.actionExtras?.toggleStatus ?? {}),
          statusField,
          activeValue,
          inactiveValue,
        },
      }
    }
  }

  if (crud.payload?.create) {
    options.buildCreatePayload = (form) => buildPayloadByRule(form, crud.payload!.create!)
  }
  if (crud.payload?.update) {
    options.buildUpdatePayload = (form) => buildPayloadByRule(form, crud.payload!.update!)
  }

  return options
}
