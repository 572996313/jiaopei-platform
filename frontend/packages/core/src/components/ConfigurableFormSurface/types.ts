import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import type {
  FormFieldConfig,
  FormMode,
  FormPageConfig,
} from '@cornerstone/core/components/ConfigurableList/types'

/**
 * 通用表单配置协议（存 sys_form_config.config_json）。
 *
 * 表达式白名单（不做 JS eval）：
 *   row.*      列表行数据
 *   params.*   打开表单时传入的参数
 *   context.*  宿主注入的渲染上下文
 *   form.*     当前表单值（提交时可用）
 *   data.*     数据来源接口返回的数据
 *   const:xxx  常量；false/true/null/数字按字面量解析
 *   { "const": 任意值 }
 */
export type FormExpressionValue = string | number | boolean | null | { const: unknown }
export type FormExpressionMap = Record<string, FormExpressionValue>

/** 数据来源：none 不取数 / row 直接用列表行 / api 按 id 拉取详情或关联资源 */
export interface FormDataSourceConfig {
  type: 'none' | 'row' | 'api'
  /** type=api 时的站内相对路径，支持 {id} 占位 */
  api?: string
  /** 路径占位参数，值按表达式解析 */
  path?: FormExpressionMap
  /** 查询参数，值按表达式解析 */
  query?: FormExpressionMap
  /** 接口返回数据 → 表单字段的映射；不配时把返回对象整体作为初始值 */
  map?: FormExpressionMap
}

export type FormSubmitMethod = 'POST' | 'PUT' | 'DELETE' | 'GET'

/** 一个提交分支：create 新增 / update 编辑 / action 业务动作 */
export interface FormSubmitBranch {
  api: string
  method?: FormSubmitMethod
  path?: FormExpressionMap
  query?: FormExpressionMap
  /** 提交体映射；不配时直接提交当前表单值 */
  payload?: FormExpressionMap
}

export interface FormSubmitConfig {
  create?: FormSubmitBranch
  update?: FormSubmitBranch
  action?: FormSubmitBranch
  /** 成功提示；缺省「已保存」 */
  successMessage?: string
  /** 提交前二次确认正文；不配则直接提交 */
  confirm?: string
  /** 提交成功后是否关闭当前表单，缺省 true */
  closeOnSuccess?: boolean
  /** 提交成功后是否通知宿主刷新列表，缺省 auto（刷新） */
  reload?: 'auto' | 'none'
}

/**
 * 列表弹窗（dialog 模式）的提交字段策略，对应 config_json.submit.payload。
 * 与 crud_json / 动作级 submit.payload 同构：先按 fields 裁剪，再 trim，
 * 最后 emptyToNull；create / update 分别对应新增与编辑。
 */
export interface FormSubmitPayloadRule {
  /** 只提交这些字段；缺省提交全部表单字段 */
  fields?: string[]
  /** 提交前去首尾空格的字段 */
  trim?: string[]
  /** 空串转 null 的字段；空串会先 trim */
  emptyToNull?: string[]
}

export interface FormSubmitPayloadConfig {
  create?: FormSubmitPayloadRule
  update?: FormSubmitPayloadRule
}

/** 只读详情的字段类型，与后端 VIEW_FIELD_TYPES 对齐 */
export type DetailFieldType =
  | 'text'
  | 'pre'
  | 'json'
  | 'datetime'
  | 'date'
  | 'number'
  | 'boolean'
  | 'tags'
  | 'map'
  | 'dict'
  | 'renderer'
  | 'custom'

export interface FormDetailFieldConfig {
  field: string
  label: string
  type: DetailFieldType
  /** 描述列表跨列：2 = 整行 */
  gridSpan?: number
  /** 文本后缀，如 耗时字段的 " ms" */
  suffix?: string
  /** type=dict 的字典类型编码 */
  dictType?: string
  /** type=map 的静态值映射；配了按标量翻译，不配仍按对象逐键展开 */
  valueMap?: Record<string, string>
  /** type=map 时 value → el-tag type 的映射；配了渲染彩色标签 */
  tagTypeMap?: Record<string, string>
  /** type=renderer 时复用列表渲染器名字，如 operLogSuccess */
  renderer?: string
  /** type=boolean 的文案，缺省 是/否 */
  trueText?: string
  falseText?: string
  /** 空值文案，缺省 "-" */
  emptyText?: string
  placeholder?: string
  tip?: string
}

export interface FormSurfaceConfig {
  /** 表单标题；缺省取 sys_form_config.form_name */
  title?: string
  /** dialog 宽度 / drawer 尺寸，缺省 dialog 640px、drawer 520px */
  width?: string
  labelWidth?: string | number
  labelPosition?: 'top' | 'right' | 'left'
  gridColumns?: number
  /** 表单顶部黄色提示条正文（告知风险/操作边界），不配则不显示 */
  description?: string
  /** 提交按钮文案；缺省按模式显示「提交」/「保存」 */
  submitText?: string
  dataSource: FormDataSourceConfig
  /** 打开表单时的初始值（在数据来源结果之上覆盖） */
  initial?: FormExpressionMap
  submit?: FormSubmitConfig
  /**
   * dialog 模式的提交字段策略（submit.payload）。只对列表新增/编辑弹窗生效，
   * 由列表引擎读取；独立表单仍走 submit 分支里的表达式映射。
   */
  submitPayload?: FormSubmitPayloadConfig
  fields: Array<FormFieldConfig | FormDetailFieldConfig>
}

/** 打开一张表单的请求；mode 由表单定义自身决定 */
export interface FormSurfaceRequest {
  formKey: string
  /** 列表行数据，供 row.* 表达式与 view 详情使用 */
  row?: Record<string, any>
  /** 打开方附加参数，供 params.* 表达式使用 */
  params?: Record<string, any>
  /** 宿主渲染上下文（optionsLoader 数据源等） */
  context?: RenderContext
  /** 提交成功后回调，通常用于刷新列表 */
  onSuccess?: (result: unknown) => void | Promise<void>
}

/** 运行时栈里的一条表单记录 */
export interface FormSurfaceEntry extends FormSurfaceRequest {
  id: number
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value)
}

function asExpressionMap(value: unknown): FormExpressionMap | undefined {
  return isPlainObject(value) ? (value as FormExpressionMap) : undefined
}

function asDataSource(value: unknown): FormDataSourceConfig {
  if (!isPlainObject(value)) {
    return { type: 'none' }
  }
  const type =
    value.type === 'row' || value.type === 'api' || value.type === 'none' ? value.type : 'none'
  return {
    type,
    api: typeof value.api === 'string' ? value.api : undefined,
    path: asExpressionMap(value.path),
    query: asExpressionMap(value.query),
    map: asExpressionMap(value.map),
  }
}

function asSubmit(value: unknown): FormSubmitConfig | undefined {
  if (!isPlainObject(value)) {
    return undefined
  }
  const branch = (raw: unknown): FormSubmitBranch | undefined => {
    if (!isPlainObject(raw) || typeof raw.api !== 'string') {
      return undefined
    }
    const method = ['POST', 'PUT', 'DELETE', 'GET'].includes(String(raw.method).toUpperCase())
      ? (String(raw.method).toUpperCase() as FormSubmitMethod)
      : undefined
    return {
      api: raw.api,
      method,
      path: asExpressionMap(raw.path),
      query: asExpressionMap(raw.query),
      payload: asExpressionMap(raw.payload),
    }
  }
  return {
    create: branch(value.create),
    update: branch(value.update),
    action: branch(value.action),
    successMessage: typeof value.successMessage === 'string' ? value.successMessage : undefined,
    confirm: typeof value.confirm === 'string' ? value.confirm : undefined,
    closeOnSuccess: typeof value.closeOnSuccess === 'boolean' ? value.closeOnSuccess : undefined,
    reload: value.reload === 'none' ? 'none' : value.reload === 'auto' ? 'auto' : undefined,
  }
}

/** 读取字符串数组；只保留非空字符串，空数组按未配置处理 */
function asStringList(value: unknown): string[] | undefined {
  if (!Array.isArray(value)) {
    return undefined
  }
  const list = value
    .filter((item): item is string => typeof item === 'string' && item.trim() !== '')
    .map((item) => item.trim())
  return list.length ? list : undefined
}

/**
 * 读取 dialog 表单的 submit.payload。
 * 只认 {fields,trim,emptyToNull} 字段策略，不认 submit 分支里的表达式映射；
 * payload 对象存在即表示「本表单接管提交字段」，即使三个数组都没配。
 */
function asSubmitPayload(value: unknown): FormSubmitPayloadConfig | undefined {
  if (!isPlainObject(value)) {
    return undefined
  }
  const rule = (raw: unknown): FormSubmitPayloadRule | undefined => {
    if (!isPlainObject(raw)) {
      return undefined
    }
    return {
      fields: asStringList(raw.fields),
      trim: asStringList(raw.trim),
      emptyToNull: asStringList(raw.emptyToNull),
    }
  }
  // payload 对象存在即视为接管：create/update 都缺省时按「提交全部」处理
  return { create: rule(value.create), update: rule(value.update) }
}

/** 解析 config_json；结构非法时抛错，由 FormSurface 展示给配置维护者 */
export function parseFormSurfaceConfig(raw: string, formName: string): FormSurfaceConfig {
  let parsed: unknown
  try {
    parsed = JSON.parse(raw)
  } catch {
    throw new Error(`表单「${formName}」的 config_json 解析失败，请到「表单配置」中修正`)
  }
  if (!isPlainObject(parsed)) {
    throw new Error(`表单「${formName}」的 config_json 必须是 JSON 对象`)
  }
  if (!Array.isArray(parsed.fields) || parsed.fields.length === 0) {
    throw new Error(`表单「${formName}」的 config_json 缺少非空的 fields 数组`)
  }
  const labelPosition =
    parsed.labelPosition === 'top' ||
    parsed.labelPosition === 'left' ||
    parsed.labelPosition === 'right'
      ? parsed.labelPosition
      : undefined
  return {
    title: typeof parsed.title === 'string' ? parsed.title : undefined,
    width: typeof parsed.width === 'string' ? parsed.width : undefined,
    labelWidth:
      typeof parsed.labelWidth === 'string' || typeof parsed.labelWidth === 'number'
        ? parsed.labelWidth
        : undefined,
    labelPosition,
    gridColumns: typeof parsed.gridColumns === 'number' ? parsed.gridColumns : undefined,
    description: typeof parsed.description === 'string' ? parsed.description : undefined,
    submitText: typeof parsed.submitText === 'string' ? parsed.submitText : undefined,
    dataSource: asDataSource(parsed.dataSource),
    initial: asExpressionMap(parsed.initial),
    submit: asSubmit(parsed.submit),
    // dialog 的提交字段策略藏在 submit.payload 里，与 submit 分支的表达式映射分开解析
    submitPayload: isPlainObject(parsed.submit)
      ? asSubmitPayload(parsed.submit.payload)
      : undefined,
    fields: parsed.fields as Array<FormFieldConfig | FormDetailFieldConfig>,
  }
}

/** 把通用表单配置转成 ConfigurableForm 认识的 definition */
export function toFormPageConfig(config: FormSurfaceConfig, resourceCode = ''): FormPageConfig {
  return {
    resourceCode,
    labelWidth: config.labelWidth,
    labelPosition: config.labelPosition,
    gridColumns: config.gridColumns,
    // 调用方已按 mode 区分：可编辑表单的字段结构与 FormFieldConfig 一致
    fields: config.fields as FormFieldConfig[],
  }
}

/** 判断表单模式是否可提交（view 只读） */
export function isEditableMode(mode: FormMode): boolean {
  return mode !== 'view'
}
