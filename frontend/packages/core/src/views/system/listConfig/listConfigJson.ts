import type { ListConfigSummary } from '@cornerstone/core/api/system'
import {
  actionsToJson,
  columnsToJson,
  crudToJson,
  dialogShellToJson,
  pageShellToJson,
  parseActions,
  parseColumns,
  parseCrud,
  parseDialogShell,
  parsePageShell,
  parseQuery,
  queryToJson,
  type ListConfigFormState,
} from '@cornerstone/core/components/ListConfigEditor/types'
import { toMessage } from '@cornerstone/core/utils/error'

/**
 * 列表配置页的 JSON 文本工具：可视化状态 ↔ JSON 文本、分区校验、通用查询校验与引用数据源扫描。
 *
 * <p>从 ListConfigManagementView.vue 抽出，全部是无副作用纯函数，页面只负责把结果写回自己的
 * 响应式状态，便于单独核对校验口径。</p>
 */

/** 弹窗里六个分区的 JSON 文本 */
export interface ListConfigJsonTexts {
  columns: string
  query: string
  actions: string
  page: string
  dialog: string
  crud: string
}

/** 提交接口需要的六个 JSON 字段（未启用的分区为 null） */
export interface ListConfigJsonPayload {
  columnsJson: string
  queryJson: string
  actionsJson: string | null
  pageJson: string | null
  dialogJson: string | null
  crudJson: string | null
}

export function prettyJson(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

function validateJsonArray(raw: string, name: string) {
  const trimmed = raw.trim()
  try {
    const parsed: unknown = JSON.parse(trimmed)
    if (!Array.isArray(parsed)) {
      throw new Error(`${name} 必须是 JSON 数组`)
    }
  } catch (error) {
    throw new Error(toMessage(error, `${name} 不是合法的 JSON`))
  }
  return trimmed
}

/** page_json / dialog_json 校验:JSON 对象(拒绝数组),结构权威校验在后端,此处只挡明显错误 */
function validateJsonObject(raw: string, name: string) {
  const trimmed = raw.trim()
  let parsed: unknown
  try {
    parsed = JSON.parse(trimmed)
  } catch (error) {
    throw new Error(toMessage(error, `${name} 不是合法的 JSON`))
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error(`${name} 必须是 JSON 对象,如 {"title":"系统参数"}`)
  }
  return trimmed
}

/** 由可视化状态生成全部 JSON 文本(表单模式提交/切 JSON 模式前调用) */
export function formStateToJsonTexts(state: ListConfigFormState): ListConfigJsonTexts {
  return {
    columns: columnsToJson(state.columns),
    query: queryToJson(state.query),
    actions: actionsToJson(state.actions) ?? '',
    page: pageShellToJson(state.page) ?? '',
    dialog: dialogShellToJson(state.dialog) ?? '',
    crud: crudToJson(state.crud) ?? '',
  }
}

/** 由 JSON 文本解析为可视化状态(切表单模式前调用,调用方需确保 JSON 合法) */
export function parseJsonTextsToFormState(texts: ListConfigJsonTexts): ListConfigFormState {
  return {
    columns: parseColumns(texts.columns),
    query: parseQuery(texts.query),
    actions: parseActions(texts.actions),
    page: parsePageShell(texts.page),
    dialog: parseDialogShell(texts.dialog),
    crud: parseCrud(texts.crud),
  }
}

/** 按列表行里存的六段原始 JSON 生成本地编辑用的美化文本 */
export function jsonTextsFromKeys(
  columnsJson: string,
  queryJson: string,
  actionsJson: string | null,
  pageJson: string | null,
  dialogJson: string | null,
  crudJson: string | null
): ListConfigJsonTexts {
  return {
    columns: prettyJson(columnsJson),
    query: prettyJson(queryJson),
    actions: actionsJson ? prettyJson(actionsJson) : '',
    page: pageJson ? prettyJson(pageJson) : '',
    dialog: dialogJson ? prettyJson(dialogJson) : '',
    crud: crudJson ? prettyJson(crudJson) : '',
  }
}

/** 校验 jsonText 全部字段合法,返回 JSON 内容;非法则抛错 */
export function validateJsonTexts(texts: ListConfigJsonTexts): ListConfigJsonPayload {
  const columnsJson = validateJsonArray(texts.columns, '列配置 columnsJson')
  const queryJson = validateJsonArray(texts.query, '查询条件 queryJson')
  const actionsJson = texts.actions.trim() || null
  if (actionsJson) {
    validateJsonArray(actionsJson, '按钮配置 actionsJson')
  }
  const pageJson = texts.page.trim() || null
  if (pageJson) {
    validateJsonObject(pageJson, '页面壳配置 pageJson')
  }
  const dialogJson = texts.dialog.trim() || null
  if (dialogJson) {
    validateJsonObject(dialogJson, '弹窗壳配置 dialogJson')
  }
  const crudJson = texts.crud.trim() || null
  if (crudJson) {
    validateJsonObject(crudJson, '通用 CRUD 配置 crudJson')
  }
  return { columnsJson, queryJson, actionsJson, pageJson, dialogJson, crudJson }
}

export interface GenericQueryValidationInput {
  resourceCode: string
  endpoint: string
  queryTable: string
  dataScopeResourceKey: string
  queryMetaJson: string
}

/**
 * 通用查询三项的保存前校验,口径对齐后端 ListConfigServiceImpl.validateGenericQuery:
 * 标识符规则 ^[a-z][a-z0-9_]{0,63}$;填了查询表后接口路径必须走 /system/lists/{资源编码}/;
 * 数据范围资源键依赖查询表;查询元数据必须是 JSON 对象。返回空串表示通过。
 */
export function validateGenericQueryInput(input: GenericQueryValidationInput): string {
  const resourceCode = input.resourceCode.trim()
  const table = input.queryTable.trim()
  const dataScopeResourceKey = input.dataScopeResourceKey.trim()
  const queryMetaJson = input.queryMetaJson.trim()
  const identifier = /^[a-z][a-z0-9_]{0,63}$/
  if (table && !identifier.test(table)) {
    return '查询表名仅支持小写字母、数字和下划线,且以字母开头,最长 64 个字符'
  }
  if (dataScopeResourceKey && !identifier.test(dataScopeResourceKey)) {
    return '数据范围资源键仅支持小写字母、数字和下划线,且以字母开头,最长 64 个字符'
  }
  if (table) {
    const prefix = `/system/lists/${resourceCode}/`
    if (!input.endpoint.trim().startsWith(prefix)) {
      return `填写了查询表「${table}」后,分页接口路径必须是 ${prefix}page 或 ${prefix}list`
    }
  }
  if (dataScopeResourceKey && !table) {
    return '填写了数据范围资源键时必须同时填写查询表名'
  }
  if (queryMetaJson) {
    try {
      const parsed: unknown = JSON.parse(queryMetaJson)
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        return '查询元数据必须是 JSON 对象'
      }
    } catch {
      return '查询元数据不是合法 JSON,请检查格式'
    }
  }
  return ''
}

/**
 * 提取某条列表配置引用的全部 optionsLoader 数据源编码(列渲染/查询条件/弹窗表单)。
 * 用于「关联数据源」列:让用户看清这个页面用到了哪些下拉数据接口。
 */
export function referencedLoaders(row: ListConfigSummary): string[] {
  const codes = new Set<string>()
  const scan = (raw: string | null | undefined) => {
    if (!raw || !raw.trim()) {
      return
    }
    try {
      const parsed: unknown = JSON.parse(raw)
      if (!Array.isArray(parsed)) {
        return
      }
      for (const item of parsed) {
        if (item && typeof item === 'object') {
          const loader = (item as Record<string, unknown>).optionsLoader
          if (typeof loader === 'string' && loader.trim()) {
            codes.add(loader.trim())
          }
        }
      }
    } catch {
      // 忽略单条 JSON 解析失败,不阻断整页
    }
  }
  scan(row.columnsJson)
  scan(row.queryJson)
  try {
    const form = row.formJson ? JSON.parse(row.formJson) : null
    const fields =
      form && Array.isArray((form as { fields?: unknown }).fields)
        ? (form as { fields: unknown[] }).fields
        : []
    for (const field of fields) {
      if (field && typeof field === 'object') {
        const loader = (field as Record<string, unknown>).optionsLoader
        if (typeof loader === 'string' && loader.trim()) {
          codes.add(loader.trim())
        }
      }
    }
  } catch {
    // 表单 JSON 解析失败忽略
  }
  return Array.from(codes).sort()
}
