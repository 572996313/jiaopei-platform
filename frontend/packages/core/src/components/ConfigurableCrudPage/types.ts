/**
 * ConfigurableCrudPage 页面级配置 schema。
 * 与后端 sys_list_config 的 columns_json / query_json / actions_json / form_json 对应,
 * 新增的 page_json / dialog_json 与 actions[].actionType 为「阶段 A」扩展字段:
 * 后端尚未加列时前端读取缺省 → 走当前默认行为,向后兼容。
 * parsePageConfig 将四段配置解析收敛为单一配置对象,供组件与插件消费(向 usePageConfig 打底)。
 */

import type { ListConfigSummary } from '@cornerstone/core/api/system'
import type {
  ActionHandler,
  FormFieldConfig,
  FormMode,
  FormPageConfig,
  ListActionConfig,
  ListColumnConfig,
  ListDefaultSortConfig,
  QueryFieldConfig,
} from '../ConfigurableList/types'
import {
  parseDefaultSort,
  parseListPaged,
  parseListQueryConditions,
} from '../ConfigurableList/types'

/** 页面壳配置(存 page_json):空态等描述性文案(页头 h1 已取菜单名,卡片不再渲染标题/计数) */
export interface PageShellConfig {
  /** 标题下方的描述性文案(说明"怎么生效"这一类),缺省不显示 */
  description?: string
  /** 表格空态文案,缺省 '暂无数据' */
  emptyText?: string
  /**
   * 是否分页取数,缺省 true。
   * false = 全量模式:接口直接返回数组,隐藏分页器;表头排序仍走后端(班型/教室这类小档案)。
   */
  paged?: boolean
  /**
   * 树表模式(读 page_json.tree),缺省 false。
   * 开启后接口返回嵌套 children 的数组,前端强制全量取数、不渲染分页器与表头排序。
   */
  tree?: boolean
  /** 树表子节点字段名,缺省 children */
  childrenField?: string
  /** 树表是否默认展开全部节点,缺省 true */
  defaultExpandAll?: boolean
  /**
   * 是否走 conditions 查询协议(读 page_json.queryConditions),缺省 false。
   * 只有后端分页接口接入 QueryConditionSupport 或实体 @QueryField 注解才可打开。
   */
  queryConditions?: boolean
  /**
   * 页面默认排序(读 page_json.defaultSort),可多列、按数组顺序生效。
   * 前端显式下发(single 用 sortField/sortOrder,多列用 sorts),优先级高于后端实体注解的默认序;
   * 空表示由后端默认序兜底。
   */
  defaultSort?: ListDefaultSortConfig[] | null
  /**
   * 行主键字段名,缺省 id。主键不叫 id 的资源(如文件是 fileId)在这里配,
   * 勾选、行内动作、批量删除都按它取行标识。
   */
  rowKey?: string
  /**
   * 行展示名字段,缺省按 name/displayName/username/… 猜。
   * 资源主展示字段不在猜测名单里时(如文件是 fileName)在这里配,
   * 删除/启停确认框里的「{name}」会取这个字段。
   */
  displayField?: string
  /**
   * 勾选框可用规则,缺省全部可选。返回 false 的行不渲染勾选框,
   * 因此也不会被工具栏的编辑/删除/启停选中。
   * 例:文件「已绑定业务数据不可勾选」→ {field:'bizId',op:'empty'}。
   */
  selectableWhen?: CrudRowRule | null
}

/** 弹窗壳配置(存 dialog_json):表单引用 / 宽度 / 标题 / 按钮文案 / 提交后行为 */
export interface DialogShellConfig {
  /**
   * 新增/编辑弹窗引用的 sys_form_config.form_key(mode=dialog)。
   * 配置后字段与布局从「表单配置」读取；为空时回退旧的 form_json。
   */
  formKey?: string
  /** 弹窗宽度,缺省 '640px' */
  width?: string
  /** 新增标题,缺省 '新增' */
  createTitle?: string
  /** 编辑标题,缺省 '编辑' */
  editTitle?: string
  /** 提交按钮文案,缺省 '保存' */
  submitText?: string
  /** 取消按钮文案,缺省 '取消' */
  cancelText?: string
  /** 新增成功提示,占位符 {name}={resourceName},缺省 '{name}已创建' */
  createMessage?: string
  /** 编辑成功提示,缺省 '{name}已更新' */
  updateMessage?: string
  /** 提交成功后是否重新拉取列表,缺省 true */
  reloadAfterSubmit?: boolean
}

/** 通用 CRUD 配置(存 crud_json):REST 接口约定与 payload 字段策略 */
export interface CrudApiEndpointConfig {
  /** 相对 base 的路径,可含 {id} 占位符;缺省见各端点 */
  path?: string
}

export interface CrudApiConfig {
  /** 目前只支持 rest;缺省按 rest 处理 */
  mode?: 'rest'
  /** 资源基路径,缺省取 endpoint 去掉末尾 /page;必须是以 / 开头的站内相对路径 */
  base?: string
  /** 行主键字段名,缺省 id;批量删除按此取值 */
  idField?: string
  create?: CrudApiEndpointConfig
  update?: CrudApiEndpointConfig
  delete?: CrudApiEndpointConfig
  batchDelete?: CrudApiEndpointConfig & {
    /** 批量删除请求体里的 id 数组字段名,缺省 ids */
    idsField?: string
  }
  /**
   * 启停接口配置。提供后 `toggle-status` 动作由引擎直接调接口,
   * 不再需要宿主在 CrudPageOptions.toggleStatusApi 里手写。
   */
  status?: {
    /** 相对 base 的路径,可含 {id} 占位符;缺省 /{id}/status */
    path?: string
    /** 请求方法,缺省 PUT */
    method?: 'PUT' | 'POST'
    /** 状态字段名,缺省 status */
    field?: string
    /** 启用值,缺省 active */
    activeValue?: string
    /** 停用值,缺省 disabled */
    inactiveValue?: string
  }
}

/** payload 字段策略:先按 fields 裁剪,再 trim,最后空串转 null */
export interface CrudPayloadRuleConfig {
  /** 只提交这些字段;缺省提交全部表单字段 */
  fields?: string[]
  /** 需要 trim 的字符串字段 */
  trim?: string[]
  /** trim 后为空串则转 null 的字段;非空值也会 trim */
  emptyToNull?: string[]
}

export interface CrudPayloadConfig {
  create?: CrudPayloadRuleConfig
  update?: CrudPayloadRuleConfig
}

export interface CrudConfig {
  api?: CrudApiConfig
  payload?: CrudPayloadConfig
}

/** 声明式行规则算子:只做白名单比较,不执行任意表达式 */
export type CrudRowRuleOp = 'eq' | 'ne' | 'in' | 'notIn' | 'empty' | 'notEmpty' | 'truthy' | 'falsy'

export interface CrudRowRule {
  /** 行数据字段名 */
  field: string
  op: CrudRowRuleOp
  /** eq/ne 必填;in/notIn 必须是数组;其余算子忽略 */
  value?: unknown
}

/** 按钮的内置动作类型:引擎据此选择默认处理;custom 表示完全由宿主覆写 */
export type CrudActionType =
  | 'create'
  | 'edit'
  | 'delete'
  | 'batch-delete'
  | 'toggle-status'
  | 'form'
  | 'download'
  | 'request'
  | 'custom'

/**
 * 动作级弹窗外壳:create/edit 可单独覆盖页面级 dialog_json。
 * 未配置的键回落到 dialog_json,实现「同一页面不同按钮用不同标题/宽度/文案」。
 */
export interface ActionDialogConfig {
  /** 动作级标题,支持 {name} 占位符 */
  title?: string
  /** 动作级弹窗宽度,如 720px */
  width?: string
  /** 提交按钮文案 */
  submitText?: string
  /** 取消按钮文案 */
  cancelText?: string
  /** 成功提示,支持 {name} 占位符;新增/编辑共用 */
  successMessage?: string
  /** 提交成功后是否刷新列表;缺省沿用 dialog_json */
  reloadAfterSubmit?: boolean
}

/**
 * 动作级提交覆盖:显式声明该按钮调哪个接口、用什么方法、提交哪些字段。
 * 未配置时回落到宿主 crud 与 crud_json 的默认约定;配置后以动作级为准。
 */
export interface ActionSubmitConfig {
  /** 完整站内相对路径,如 /system/config 或 /system/config/{id};必须已经含接口前缀 */
  api?: string
  /**
   * HTTP 方法;缺省按动作类型:create=POST、edit=PUT、delete=DELETE、
   * batch-delete=POST、download=GET、request=POST。
   */
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  /** 请求体字段策略,仅 create/edit 使用 */
  payload?: CrudPayloadRuleConfig
  /** 批量删除请求体里 id 数组字段名,仅 batch-delete 使用;缺省 ids */
  idsField?: string
  /**
   * download 的保存文件名模板,支持 {name}(行展示名)与 {Resource}(资源名)。
   * 缺省取 page_json.displayField 对应的行字段,再退化为行展示名。
   */
  fileName?: string
  /** request 成功后是否刷新列表,缺省 true */
  reloadAfterSubmit?: boolean
}

/**
 * 动作级详情配置:该按钮打开编辑弹窗前先按这个接口取详情(GET),与选中行合并回填。
 * 详情按按钮声明,不做资源级默认:同一页面有的按钮读列表行、有的按钮查详情,互不影响。
 * 未配置时回落到宿主 loadEditRow;宿主也没配则直接用列表行数据回填。
 */
export interface ActionDetailConfig {
  /** 完整站内相对路径,如 /system/users/{id};支持 {id} 占位(选中行主键) */
  api: string
}

/** 动作配置:列表按钮配置原样 + 阶段 A 扩展 actionType */
export interface CrudActionConfigExt extends ListActionConfig {
  /** 内置动作类型,缺省 custom;引擎按类型给默认 handler,宿主可覆写 */
  actionType?: CrudActionType
  /**
   * 打开哪张表单:
   * - create/edit: sys_form_config 中 mode=dialog 的表单;
   * - form: 其他模式的独立表单。
   * 为空时 create/edit 回落到 dialog_json.formKey。
   */
  formKey?: string
  /** actionType=form 时附加给表单的静态参数(供 params.* 表达式使用) */
  formParams?: Record<string, unknown>
  /** create/edit 的动作级弹窗外壳覆盖 */
  dialog?: ActionDialogConfig
  /** create/edit/delete/batch-delete 的动作级提交覆盖 */
  submit?: ActionSubmitConfig
  /** edit 的动作级详情接口:打开弹窗前取详情回填;不配则走宿主 loadEditRow / 列表行 */
  detail?: ActionDetailConfig
  /** delete/batch-delete/request 的确认框标题,缺省「删除确认」/「批量删除确认」/「操作确认」 */
  confirmTitle?: string
  /**
   * delete/batch-delete/request 的确认正文模板,支持 {name}(行展示名)与 {Resource}(资源名)。
   * delete 缺省自动写「确定删除选中的 N 条…吗?」并附前 3 个名称;
   * request 配了标题或正文才弹确认,都没配则直接执行。
   */
  confirmMessage?: string
  /**
   * request 的成功提示模板,支持 {result}(响应 data)、{name}(行展示名)、{Resource}(资源名)。
   * 缺省「{按钮文案}成功」。
   */
  successMessage?: string
  /** 行按钮显隐规则;返回 false 时不渲染该行按钮 */
  visibleWhen?: CrudRowRule
  /** 行按钮禁用规则;返回 true 时该行按钮置灰 */
  disabledWhen?: CrudRowRule
  /** 批量删除跳过规则;返回 true 的行不会进入请求体 */
  skipWhen?: CrudRowRule
  /** 被跳过行的原因短语,如「系统内置参数」 */
  skippedLabel?: string
  /**
   * 工具栏动作的勾选数量要求,缺省不限制。
   * single = 必须恰好勾选 1 行,未选/多选时按钮置灰并提示。
   */
  selectionMode?: 'single' | 'multi'
  /**
   * 新增动作从勾选行预填表单字段:键是表单字段,值是勾选行的字段。
   * 如「新增下级」配 {"parentId":"id","orgType":"orgType"}。
   * 配了它,内置 create 会要求先恰好勾选 1 行,并把字段值作为 seed 传给弹窗。
   */
  seedFromSelection?: Record<string, string>
}

/** 解析后的列表配置(与 ConfigurableList 内部 parseConfig 一致的结构) */
export interface ParsedListConfig {
  resourceCode: string
  resourceName?: string
  /** 分页查询接口路径(相对 /api),如 /system/users/page */
  endpoint: string
  pageSize?: number
  columns: ListColumnConfig[]
  queryFields?: QueryFieldConfig[]
}

/** 页面级完整配置:四段基础配置 + 阶段 A 扩展(page/dialog/actionType) */
export interface CrudPageConfig {
  resourceCode: string
  /** 列表配置(columns/query/endpoint/pageSize) */
  list: ParsedListConfig
  /** 表单配置(编辑/新增弹窗),未配置时为空 */
  form: FormPageConfig | null
  /** 页面壳配置(读 page_json,缺省默认值) */
  page: Required<PageShellConfig>
  /** 弹窗壳配置(读 dialog_json,缺省默认值) */
  dialog: Required<DialogShellConfig>
  /** 动作配置(actions_json 原样 + actionType 扩展) */
  actions: CrudActionConfigExt[]
  /** 通用 CRUD 配置(读 crud_json),为空表示由宿主代码接管 */
  crud: CrudConfig | null
  /** 原始 ListConfigSummary,保留供插件读取未解析字段 */
  raw: ListConfigSummary
}

/** 页面删除/启停动作的定制项(其余动作的多选校验/联动等走宿主函数) */
export interface CrudActionExtras {
  delete?: {
    disabled?: (row?: Record<string, any>) => boolean
    confirmTitle?: string
    /** {name} 为行展示名 */
    confirmMessage?: string
    successMessage?: (row?: Record<string, any>) => string
  }
  toggleStatus?: {
    disabled?: (row?: Record<string, any>) => boolean
    /** 状态字段名,缺省 status */
    statusField?: string
    /** 启用值,缺省 active */
    activeValue?: string
    /** 停用值,缺省 disabled */
    inactiveValue?: string
    /** 行内确认文案;缺省「确定{启用/停用}「{name}」吗?」 */
    confirmMessage?: (row?: Record<string, any>) => string
    /** 工具栏批量确认文案;word 为「启用」或「停用」 */
    batchConfirmMessage?: (rows: Record<string, any>[], word: string) => string
    successMessage?: (row?: Record<string, any>) => string
  }
  batchDelete?: {
    confirmTitle?: string
    /** 确认正文;缺省自动写「确定删除选中的 N 条…吗?」并附前 3 个名称 */
    confirmMessage?: (rows: Record<string, any>[]) => string
    /** 返回 true 表示该行不可删除:会从批次中剔除,绝不发给后端 */
    disabled?: (row: Record<string, any>) => boolean
    /** 被剔除行的原因短语,如「系统内置参数」 */
    skippedLabel?: string
  }
}

/**
 * 宿主页面注入 ConfigurableCrudPage 的资源 CRUD 实现画像。
 * 引擎据此组装内置动作(create/edit 打开表单调起 useCrudModal;delete/toggle-status 走确认样板)
 * 与提交流程;分配角色 / 授权页面 / 重置密码这类业务强相关动作没有内置实现,
 * 一律 actionType=custom,由宿主 extraActions 手写。
 */
export interface CrudPageOptions {
  /** 资源显示名,用于默认 toast 文案与占位符 */
  resourceName?: string
  /**
   * 是否启用可配置查询条件(query_json 的 operator)。默认关闭:
   * 打开后本次取数的所有筛选项(含 eq)统一走 conditions 协议,区间控件拆成 gte/lte 两条;
   * 只有该资源的后端分页接口接入了 QueryConditionSupport 或实体 @QueryField 注解才可打开,
   * 否则条件会被后端忽略,表现为「配了不生效」。
   */
  queryConditions?: boolean
  /**
   * 每页固定附加的分页参数(如当前机构 institutionId)。查询字段不得覆盖同名键。
   * 机构/校区这类范围参数属于安全边界,不放 query_json;宿主切换机构后自行调用 reload。
   */
  fixedParams?: Record<string, unknown>
  /**
   * 操作列宽。缺省按配置的行按钮文案估算;宿主经 #row-extra 注入额外组件时,
   * 估算不到那部分宽度,应显式给一个够用的值(如 220)。
   */
  actionsWidth?: number
  /** 行唯一键 prop 名,缺省 id;主键不叫 id 的列表(如文件是 fileId)需显式给 */
  rowKey?: string
  /** 打开弹窗后、表单渲染前,宿主重置表单与联动缓存(create: row=null;edit: row=选中行) */
  onOpenReset?: (mode: FormMode, row: Record<string, any> | null) => void | Promise<void>
  /**
   * 编辑弹窗回填前的详情补全钩子(可选)。返回的字段覆盖选中行上的同名字段;
   * 不提供时直接用选中行回填(零请求)。按钮动作配了 detail.api 时以动作为准。
   * 加载失败会回退列表行数据继续打开弹窗,不阻塞编辑。
   */
  loadEditRow?: (row: Record<string, any>) => Promise<Record<string, any> | null | undefined>
  /** 提交前自检(如“至少勾选一个权限码”),返回非空字符串则中止并展示 */
  beforeSubmit?: (form: Record<string, any>, mode: FormMode) => string | null
  /** 组装弹窗回填初值(create 也走此函数,宿主给默认值);缺省原样返回选中行/null */
  buildInitial?: (mode: FormMode, row: Record<string, any> | null) => Record<string, any>
  /** 组装新增 payload */
  buildCreatePayload?: (form: Record<string, any>) => Record<string, any>
  /** 组装编辑 payload(id 由选中行提供) */
  buildUpdatePayload?: (form: Record<string, any>, row: Record<string, any>) => Record<string, any>
  /** 新增接口调用 */
  createApi?: (payload: any) => Promise<unknown>
  /** 编辑接口调用 */
  updateApi?: (id: string, payload: any) => Promise<unknown>
  /**
   * 提交成功后回调（create/update 共用，payload 为组装后的请求体）。
   * 接口声明在哪一层（动作级 submit.api / crud_json / 宿主 createApi）都会走到这里，
   * 供宿主做行外联动（如左树页把选中节点跳到 payload 里的归属节点）。
   */
  afterSubmit?: (mode: FormMode, payload: Record<string, any>) => void
  /** 删除接口调用(内置 delete 动作使用) */
  deleteApi?: (id: string) => Promise<unknown>
  /**
   * 批量删除接口(可选)。提供时「批量删除」一次请求交给后端(由后端保证原子性);
   * 不提供则引擎按 rowKey 逐条调 deleteApi,并逐条回报成功/失败。
   * 行内删除完全手写、没有 deleteApi 的页面要开多选时须提供它。
   */
  batchDeleteApi?: (rows: Record<string, any>[]) => Promise<unknown>
  /**
   * 启停接口调用(内置 toggle-status 动作使用)。
   * 工具栏下拉会传 targetStatus(启用=activeValue、停用=inactiveValue),
   * 宿主应优先使用它;行内点击不传,宿主按当前状态翻转。
   */
  toggleStatusApi?: (row: Record<string, any>, targetStatus?: string) => Promise<unknown>
  /** 业务强相关动作(分配角色 / 授权页面 / 重置密码等),actionType=custom,完全宿主实现 */
  extraActions?: Record<string, ActionHandler>
  /**
   * 内置工具栏按钮的显隐钩子:动作名 → 是否显示。
   * 内置 create/edit/delete 的处理器由引擎兜底生成,宿主拿不到;给同名动作塞 extraActions
   * 又会整体替换内置处理器(拿不到 openCreate),所以工具栏显隐单独走这里。
   * 返回 false 的动作在工具栏不渲染;未列出的动作按显示处理。
   * 例:新增校区按角色校区范围显隐 → toolbarVisible: (action) => action !== 'campus-create' || !campusRestricted
   */
  toolbarVisible?: (action: string) => boolean
  /** 内置 delete/toggle-status 的定制(确认文案/禁用条件/成功文案) */
  actionExtras?: CrudActionExtras
  /**
   * 勾选框可用谓词,优先级最高。返回 false 的行不渲染勾选框,因此也不会被
   * 工具栏编辑/删除/启停选中。缺省从仍留在行内的 delete 动作推导(visible && !disabled);
   * 没有行内 delete 时全部可选。自定义动作的可用规则(如仅草稿可删、已绑定文件不可删)
   * 只有这里才能表达清楚,宿主应显式给。
   */
  rowSelectable?: (row: Record<string, any>) => boolean
  /**
   * 行数据 → 展示名(删除/启停确认框里的「{name}」)。
   * 缺省按 name/displayName/username/… 猜;资源主展示字段不在猜的名单里时由宿主显式给
   * (如学员的 studentName),否则确认框只会显示 #id。
   */
  formatRowName?: (row?: Record<string, any>) => string
  /** 错误→中文展示,缺省用 Error.message 或 fallback */
  toMessage?: (error: unknown, fallback: string) => string
}

/** page_json / dialog_json / actionType 的默认值,后端未配置时按此回退,行为与现状一致 */
export const DEFAULT_PAGE_SHELL: Required<PageShellConfig> = {
  description: '',
  emptyText: '暂无数据',
  paged: true,
  tree: false,
  childrenField: 'children',
  defaultExpandAll: true,
  queryConditions: false,
  defaultSort: null,
  rowKey: '',
  displayField: '',
  selectableWhen: null,
}

export const DEFAULT_DIALOG: Required<DialogShellConfig> = {
  formKey: '',
  width: '640px',
  createTitle: '新增{name}',
  editTitle: '编辑{name}',
  submitText: '保存',
  cancelText: '取消',
  createMessage: '{name}已创建',
  updateMessage: '{name}已更新',
  reloadAfterSubmit: true,
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value)
}

function readString(obj: Record<string, unknown>, key: string, fallback: string): string {
  const value = obj[key]
  return typeof value === 'string' && value ? value : fallback
}

function readBool(obj: Record<string, unknown>, key: string, fallback: boolean): boolean {
  const value = obj[key]
  return typeof value === 'boolean' ? value : fallback
}

/** 解析声明式行规则;结构不完整时按未配置处理(不抛错) */
function parseRowRule(value: unknown): CrudRowRule | null {
  if (!isPlainObject(value)) {
    return null
  }
  const field = typeof value.field === 'string' ? value.field.trim() : ''
  const op = typeof value.op === 'string' ? value.op.trim() : ''
  if (!field || !op) {
    return null
  }
  return { field, op: op as CrudRowRuleOp, value: value.value }
}

/** 解析 page_json(页面壳),结构非法时回退默认值,绝不抛错打断页面 */
export function parsePageShell(raw: string | null | undefined): Required<PageShellConfig> {
  const page: PageShellConfig = {}
  if (raw && raw.trim()) {
    try {
      const obj: unknown = JSON.parse(raw)
      if (isPlainObject(obj)) {
        page.description = readString(obj, 'description', '')
        page.emptyText = readString(obj, 'emptyText', DEFAULT_PAGE_SHELL.emptyText)
        page.rowKey = readString(obj, 'rowKey', '')
        page.displayField = readString(obj, 'displayField', '')
        page.tree = readBool(obj, 'tree', false)
        page.childrenField = readString(obj, 'childrenField', 'children')
        page.defaultExpandAll = readBool(obj, 'defaultExpandAll', true)
        page.selectableWhen = parseRowRule(obj.selectableWhen)
      }
    } catch {
      // page_json 非法:按默认值渲染,配置管理页会提示修正
    }
  }
  return {
    description: page.description || '',
    emptyText: page.emptyText || DEFAULT_PAGE_SHELL.emptyText,
    paged: parseListPaged(raw),
    tree: page.tree === true,
    childrenField: page.childrenField || 'children',
    defaultExpandAll: page.defaultExpandAll !== false,
    queryConditions: parseListQueryConditions(raw),
    defaultSort: parseDefaultSort(raw),
    rowKey: page.rowKey || '',
    displayField: page.displayField || '',
    selectableWhen: page.selectableWhen ?? null,
  }
}

/** 解析 dialog_json(弹窗壳),结构非法时回退默认值 */
export function parseDialogShell(raw: string | null | undefined): Required<DialogShellConfig> {
  const dialog: DialogShellConfig = {}
  if (raw && raw.trim()) {
    try {
      const obj: unknown = JSON.parse(raw)
      if (isPlainObject(obj)) {
        dialog.formKey = readString(obj, 'formKey', '')
        dialog.width = readString(obj, 'width', '')
        dialog.createTitle = readString(obj, 'createTitle', '')
        dialog.editTitle = readString(obj, 'editTitle', '')
        dialog.submitText = readString(obj, 'submitText', '')
        dialog.cancelText = readString(obj, 'cancelText', '')
        dialog.createMessage = readString(obj, 'createMessage', '')
        dialog.updateMessage = readString(obj, 'updateMessage', '')
        dialog.reloadAfterSubmit = readBool(
          obj,
          'reloadAfterSubmit',
          DEFAULT_DIALOG.reloadAfterSubmit
        )
      }
    } catch {
      // dialog_json 非法:按默认值渲染
    }
  }
  return {
    formKey: dialog.formKey || DEFAULT_DIALOG.formKey,
    width: dialog.width || DEFAULT_DIALOG.width,
    createTitle: dialog.createTitle || DEFAULT_DIALOG.createTitle,
    editTitle: dialog.editTitle || DEFAULT_DIALOG.editTitle,
    submitText: dialog.submitText || DEFAULT_DIALOG.submitText,
    cancelText: dialog.cancelText || DEFAULT_DIALOG.cancelText,
    createMessage: dialog.createMessage || DEFAULT_DIALOG.createMessage,
    updateMessage: dialog.updateMessage || DEFAULT_DIALOG.updateMessage,
    reloadAfterSubmit: dialog.reloadAfterSubmit ?? DEFAULT_DIALOG.reloadAfterSubmit,
  }
}

/** 解析 crud_json:结构非法时按未配置处理,页面继续走宿主代码或默认行为 */
export function parseCrudConfig(raw: string | null | undefined): CrudConfig | null {
  if (!raw || !raw.trim()) {
    return null
  }
  try {
    const parsed: unknown = JSON.parse(raw)
    if (isPlainObject(parsed)) {
      return parsed as CrudConfig
    }
  } catch {
    // crud_json 非法:按未配置处理,配置管理页会提示修正
  }
  return null
}

/**
 * 解析 actions_json:给每个动作补 actionType,缺省按 custom(宿主实现)处理。
 * 不再按动作名猜测:名字里出现 create/delete/role 之类的词并不代表行为,
 * 猜错会把按钮接到错误的内置实现上,所以只认配置里写明的值。
 */
export function parseActions(actions: ListActionConfig[] | undefined): CrudActionConfigExt[] {
  if (!Array.isArray(actions)) {
    return []
  }
  return actions.map((action) => ({
    ...action,
    actionType: (action as CrudActionConfigExt).actionType ?? 'custom',
  }))
}

/** 统一解析入口:把 ListConfigSummary 解析成前端消费的单一配置对象(阶段 A 收拢点) */
export function parsePageConfig(summary: ListConfigSummary): CrudPageConfig {
  let columns: unknown
  let queryFields: unknown
  let actions: unknown
  try {
    columns = JSON.parse(summary.columnsJson)
    queryFields = summary.queryJson ? JSON.parse(summary.queryJson) : []
    actions = summary.actionsJson ? JSON.parse(summary.actionsJson) : undefined
  } catch {
    throw new Error(`列表配置 ${summary.resourceCode} 的 JSON 解析失败,请在列表配置中修正`)
  }
  if (!Array.isArray(columns) || columns.length === 0) {
    throw new Error(`列表配置 ${summary.resourceCode} 的列定义为空`)
  }

  let form: FormPageConfig | null = null
  if (summary.formJson && summary.formJson.trim()) {
    try {
      const parsed: unknown = JSON.parse(summary.formJson)
      if (isPlainObject(parsed) && Array.isArray(parsed.fields) && parsed.fields.length > 0) {
        form = {
          resourceCode: summary.resourceCode,
          labelWidth:
            typeof parsed.labelWidth === 'string' || typeof parsed.labelWidth === 'number'
              ? (parsed.labelWidth as string | number)
              : undefined,
          gridColumns: typeof parsed.gridColumns === 'number' ? parsed.gridColumns : undefined,
          fields: parsed.fields as FormFieldConfig[],
        }
      }
    } catch {
      // form_json 非法:按未配置处理,ConfigurableForm 内部会重新解析并报错提示
    }
  }

  return {
    resourceCode: summary.resourceCode,
    list: {
      resourceCode: summary.resourceCode,
      resourceName: summary.resourceName,
      endpoint: summary.endpoint,
      pageSize: summary.pageSize,
      columns: columns as ListColumnConfig[],
      queryFields: Array.isArray(queryFields) ? (queryFields as QueryFieldConfig[]) : [],
    },
    form,
    page: parsePageShell(summary.pageJson),
    dialog: parseDialogShell(summary.dialogJson),
    actions: parseActions(Array.isArray(actions) ? (actions as ListActionConfig[]) : undefined),
    crud: parseCrudConfig(summary.crudJson),
    raw: summary,
  }
}
