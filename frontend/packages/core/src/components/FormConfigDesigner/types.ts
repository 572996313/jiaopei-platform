import type { FormConfigMode } from '@cornerstone/core/api/system'

/**
 * 通用表单可视化编辑器的类型与校验。
 *
 * 关键约定：可视化编辑只改「它认识的键」，其余键原样保留在解析出来的对象里，
 * 序列化时整体写回——不做从零重建，避免高级配置（rules/showOn/options 等）被静默丢掉。
 */

export interface SelectOption {
  value: string
  label: string
}

export const MODE_LABELS: Record<FormConfigMode, string> = {
  view: '只读详情',
  create: '新增',
  edit: '编辑',
  action: '业务动作',
  dialog: '列表弹窗',
}

/** 可编辑表单字段类型，与后端 EDIT_FIELD_TYPES 对齐 */
export const EDIT_FIELD_TYPE_OPTIONS: SelectOption[] = [
  { value: 'input', label: 'input（单行输入）' },
  { value: 'password', label: 'password（密码输入）' },
  { value: 'textarea', label: 'textarea（多行文本）' },
  { value: 'number', label: 'number（数字）' },
  { value: 'select', label: 'select（下拉选择）' },
  { value: 'dict-select', label: 'dict-select（字典下拉）' },
  { value: 'switch', label: 'switch（开关）' },
  { value: 'checkbox-group', label: 'checkbox-group（多选）' },
  { value: 'radio', label: 'radio（单选）' },
  { value: 'permission-groups', label: 'permission-groups（权限树）' },
  { value: 'date', label: 'date（日期）' },
  { value: 'tags', label: 'tags（标签组，回车添加）' },
  { value: 'code-list', label: 'code-list（编码清单，逗号/换行分隔）' },
  { value: 'custom', label: 'custom（注册表控件/页面插槽）' },
]

/** 只读详情字段类型，与后端 VIEW_FIELD_TYPES 对齐 */
export const DETAIL_FIELD_TYPE_OPTIONS: SelectOption[] = [
  { value: 'text', label: 'text（文本）' },
  { value: 'pre', label: 'pre（长文本/预格式）' },
  { value: 'json', label: 'json（JSON 美化）' },
  { value: 'datetime', label: 'datetime（日期时间）' },
  { value: 'date', label: 'date（日期）' },
  { value: 'number', label: 'number（数字）' },
  { value: 'boolean', label: 'boolean（是/否）' },
  { value: 'tags', label: 'tags（标签组）' },
  { value: 'map', label: 'map（键值映射）' },
  { value: 'dict', label: 'dict（字典翻译）' },
  { value: 'renderer', label: 'renderer（列表渲染器）' },
  { value: 'custom', label: 'custom（自定义）' },
]

export const SUBMIT_METHOD_OPTIONS: SelectOption[] = [
  { value: 'POST', label: 'POST' },
  { value: 'PUT', label: 'PUT' },
  { value: 'DELETE', label: 'DELETE' },
  { value: 'GET', label: 'GET' },
]

export const SUBMIT_BRANCHES: Array<{ key: 'create' | 'update' | 'action'; label: string }> = [
  { key: 'create', label: '新增 create' },
  { key: 'update', label: '编辑 update' },
  { key: 'action', label: '业务动作 action' },
]

const TOP_LEVEL_KEYS = new Set([
  'title',
  'width',
  'labelWidth',
  'labelPosition',
  'gridColumns',
  'description',
  'submitText',
  'dataSource',
  'initial',
  'submit',
  'fields',
])

const EDIT_FIELD_KEYS = new Set([
  'field',
  'label',
  'type',
  'placeholder',
  'tip',
  'gridSpan',
  'showOn',
  'disabledOn',
  'options',
  'optionsLoader',
  'dictType',
  'required',
  'rules',
  'defaultValue',
  'maxlength',
  'min',
  'max',
  'clearable',
  'rows',
  'onChange',
  'control',
  'clearsOn',
])

const DETAIL_FIELD_KEYS = new Set([
  'field',
  'label',
  'type',
  'gridSpan',
  'suffix',
  'dictType',
  'valueMap',
  'tagTypeMap',
  'renderer',
  'trueText',
  'falseText',
  'emptyText',
  'placeholder',
  'tip',
])

export function isRecord(value: unknown): value is Record<string, any> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value)
}

export function fieldTypeOptions(mode: FormConfigMode): SelectOption[] {
  return mode === 'view' ? DETAIL_FIELD_TYPE_OPTIONS : EDIT_FIELD_TYPE_OPTIONS
}

/** 当前模式对应的提交分支；view/dialog 不需要提交 */
export function branchKeyForMode(mode: FormConfigMode): 'create' | 'update' | 'action' | null {
  if (mode === 'view' || mode === 'dialog') {
    return null
  }
  return mode === 'create' ? 'create' : mode === 'edit' ? 'update' : 'action'
}

/** 仅提示、不阻断保存：这些键只能到 JSON 模式编辑，可视化保存会原样保留 */
export function unknownTopLevelKeys(draft: Record<string, any>): string[] {
  return Object.keys(draft).filter((key) => !TOP_LEVEL_KEYS.has(key))
}

export function unknownFieldKeys(field: Record<string, any>, mode: FormConfigMode): string[] {
  const known = mode === 'view' ? DETAIL_FIELD_KEYS : EDIT_FIELD_KEYS
  return Object.keys(field).filter((key) => !known.has(key))
}

/** 新建字段行：按当前模式给一个能直接保存的默认控件 */
export function createFieldRow(mode: FormConfigMode): Record<string, any> {
  return mode === 'view'
    ? { field: '', label: '', type: 'text', gridSpan: 1 }
    : { field: '', label: '', type: 'input', gridSpan: 1, required: false }
}

/** 管理页与编辑器共用的空白模板 */
export function templateForMode(mode: FormConfigMode): string {
  if (mode === 'view') {
    return JSON.stringify(
      {
        title: '详情',
        width: '560px',
        labelWidth: '96px',
        dataSource: { type: 'row' },
        fields: [
          { field: 'name', label: '名称', type: 'text', gridSpan: 1 },
          { field: 'remark', label: '备注', type: 'pre', gridSpan: 2 },
        ],
      },
      null,
      2
    )
  }
  if (mode === 'dialog') {
    return JSON.stringify(
      {
        labelWidth: 'auto',
        labelPosition: 'right',
        gridColumns: 2,
        fields: [
          { field: 'name', label: '名称', type: 'input', required: true, gridSpan: 1 },
          { field: 'remark', label: '备注', type: 'textarea', gridSpan: 2 },
        ],
      },
      null,
      2
    )
  }
  const branchKey = branchKeyForMode(mode) ?? 'create'
  const branch: Record<string, unknown> = {
    api: '/replace/with/your/api',
    method: mode === 'create' ? 'POST' : 'PUT',
    payload: { name: 'form.name' },
  }
  if (mode !== 'create') {
    branch.path = { id: 'row.id' }
  }
  return JSON.stringify(
    {
      title: '表单',
      width: '640px',
      labelWidth: '96px',
      gridColumns: 2,
      dataSource: { type: mode === 'create' ? 'none' : 'row' },
      initial: {},
      submit: {
        [branchKey]: branch,
        successMessage: '已保存',
      },
      fields: [{ field: 'name', label: '名称', type: 'input', gridSpan: 2 }],
    },
    null,
    2
  )
}

/** 解析 config_json；失败返回 null，由编辑器展示错误 */
export function parseConfigJson(raw: string): Record<string, any> | null {
  try {
    const parsed: unknown = JSON.parse(raw)
    return isRecord(parsed) ? parsed : null
  } catch {
    return null
  }
}

/** 补齐可视化编辑依赖的顶层结构；顶层未知键保持不动 */
export function normalizeDraft(parsed: Record<string, any>): Record<string, any> {
  if (!Array.isArray(parsed.fields)) {
    parsed.fields = []
  }
  if (!isRecord(parsed.dataSource)) {
    parsed.dataSource = { type: 'none' }
  }
  if (!isRecord(parsed.initial)) {
    parsed.initial = {}
  }
  if (!isRecord(parsed.submit)) {
    parsed.submit = {}
  }
  return parsed
}

/**
 * 保存前的本地校验：与后端口径对齐，提前指出“保存必失败”的配置。
 * 返回中文错误，null 表示通过。
 */
export function validateConfigDraft(
  draft: Record<string, any>,
  mode: FormConfigMode
): string | null {
  const fields = draft.fields
  if (!Array.isArray(fields) || fields.length === 0) {
    return '至少配置一个字段'
  }
  const allowed = new Set(fieldTypeOptions(mode).map((item) => item.value))
  const seen = new Set<string>()
  for (let index = 0; index < fields.length; index++) {
    const field = fields[index]
    const position = `第 ${index + 1} 个字段`
    if (!isRecord(field)) {
      return `${position}不是 JSON 对象`
    }
    const name = typeof field.field === 'string' ? field.field.trim() : ''
    const label = typeof field.label === 'string' ? field.label.trim() : ''
    const type = typeof field.type === 'string' ? field.type : ''
    if (!name || !label || !type) {
      return `${position}的字段名、标签、控件类型均为必填`
    }
    if (!allowed.has(type)) {
      return `字段「${label}」的控件类型 ${type} 不适用于「${MODE_LABELS[mode]}」模式，请切换类型或改用 JSON 模式`
    }
    if (seen.has(name)) {
      return `字段名「${name}」重复，运行时会互相覆盖`
    }
    seen.add(name)
  }

  const dataSource = draft.dataSource
  if (dataSource !== undefined && !isRecord(dataSource)) {
    return 'dataSource 必须是 JSON 对象'
  }
  if (isRecord(dataSource)) {
    const type = dataSource.type ?? 'none'
    if (!['none', 'row', 'api'].includes(String(type))) {
      return `dataSource.type 不支持：${type}`
    }
    if (type === 'api' && !(typeof dataSource.api === 'string' && dataSource.api.trim())) {
      return 'dataSource.type=api 时必须填写接口地址'
    }
  }

  const branchKey = branchKeyForMode(mode)
  if (branchKey) {
    const branch = isRecord(draft.submit) ? draft.submit[branchKey] : undefined
    if (!isRecord(branch)) {
      return `当前模式需要在「提交」里配置 ${branchKey} 分支`
    }
    if (!(typeof branch.api === 'string' && branch.api.trim())) {
      return `提交分支 ${branchKey} 缺少接口地址`
    }
  }
  if (mode === 'dialog') {
    const payloadError = validateDialogSubmitPayload(draft.submit, seen)
    if (payloadError) {
      return payloadError
    }
  }
  return null
}

/** dialog 的 submit 只允许 payload（提交字段策略）；接口与提交分支属于列表操作卡片 */
function validateDialogSubmitPayload(submit: unknown, fieldNames: Set<string>): string | null {
  if (submit === undefined || submit === null) {
    return null
  }
  if (!isRecord(submit)) {
    return 'submit 必须是 JSON 对象'
  }
  const extraKeys = Object.keys(submit).filter((key) => key !== 'payload')
  if (extraKeys.length) {
    return `列表弹窗表单的 submit 只支持 payload（提交字段策略），不支持 ${extraKeys.join(
      '、'
    )}；接口请在「列表配置 → 操作」卡片里配置`
  }
  const payload = submit.payload
  if (payload === undefined || payload === null) {
    return null
  }
  if (!isRecord(payload)) {
    return 'submit.payload 必须是 JSON 对象'
  }
  for (const modeKey of ['create', 'update']) {
    const rule = payload[modeKey]
    if (rule === undefined || rule === null) {
      continue
    }
    if (!isRecord(rule)) {
      return `submit.payload.${modeKey} 必须是 JSON 对象`
    }
    for (const listKey of ['fields', 'trim', 'emptyToNull']) {
      const error = validatePayloadFieldList(
        rule[listKey],
        `submit.payload.${modeKey}.${listKey}`,
        fieldNames
      )
      if (error) {
        return error
      }
    }
  }
  return null
}

/** 提交字段数组里的每个名字都必须是本表单已定义的字段，杜绝拼写错误静默丢字段 */
function validatePayloadFieldList(
  value: unknown,
  label: string,
  fieldNames: Set<string>
): string | null {
  if (value === undefined || value === null) {
    return null
  }
  if (!Array.isArray(value)) {
    return `${label} 必须是字符串数组`
  }
  for (const item of value) {
    if (typeof item !== 'string' || !item.trim()) {
      return `${label} 只能包含非空字段名`
    }
    if (!fieldNames.has(item.trim())) {
      return `${label} 含本表单不存在的字段「${item.trim()}」`
    }
  }
  return null
}

/** 字段「高级」弹窗保存时校验：必须仍是带 field/label/type 的对象 */
export function validateFieldObject(value: unknown): string | null {
  if (!isRecord(value)) {
    return '字段配置必须是 JSON 对象'
  }
  if (!value.field || !value.label || !value.type) {
    return '字段配置的 field/label/type 均为必填'
  }
  return null
}

/** 预览用示例数据：按字段类型造一份“看起来像真数据”的 row */
export function sampleDataForFields(fields: Array<Record<string, any>>): Record<string, unknown> {
  const result: Record<string, unknown> = {}
  for (const field of fields) {
    if (!isRecord(field) || typeof field.field !== 'string' || !field.field) {
      continue
    }
    result[field.field] = field.defaultValue !== undefined ? field.defaultValue : sampleValue(field)
  }
  return result
}

function sampleValue(field: Record<string, any>): unknown {
  switch (field.type) {
    case 'number':
      return 1
    case 'switch':
    case 'boolean':
      return true
    case 'checkbox-group':
    case 'permission-groups':
      return []
    case 'date':
      return '2026-01-01'
    case 'datetime':
      return '2026-01-01 12:00:00'
    case 'tags':
      return ['标签A', '标签B']
    case 'code-list':
      return ['CODE_A', 'CODE_B']
    case 'map':
      return { 键: '值' }
    case 'json':
      return { 示例: true }
    case 'pre':
      return '示例长文本，用于预览换行与滚动效果。\n第二行。'
    case 'dict':
    case 'dict-select':
      return '1'
    case 'select':
    case 'radio':
      return Array.isArray(field.options) && field.options.length > 0
        ? (field.options[0]?.value ?? '')
        : '选项1'
    case 'renderer':
      return '示例'
    case 'custom':
      return ''
    default:
      return `示例${field.label ?? '值'}`
  }
}
