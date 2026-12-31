import { listRendererChoices } from '@cornerstone/core/extension/module-extensions'
import { ACTION_RESERVED_GROUPS } from '../ConfigurableList/actionGroups'

/**
 * 列表配置可视化编辑器 —— 类型定义与 JSON↔可视化状态双向转换。
 *
 * 可视化状态使用「行结构」描述配置(与后端校验的 JSON 结构一一对应):
 *  - tagTypeMap / valueMap / options 这类「对象/数组」在可视化里编辑为 key-value 行,
 *    序列化时再转回 JSON 对象,保证与后端 ListConfigServiceImpl 校验完全兼容。
 *  - 后端已知字段全覆盖;未知/高级字段请切到「JSON 模式」编辑(表单模式会忽略它们)。
 */

export interface KeyValuePair {
  key: string
  value: string
  /** 查询下拉选项可带选项级操作符(如「手工新增」→ isNull)，只读保留，编辑时不展示不丢失 */
  op?: string
}

/** 列配置(columnsJson 每项) */
export interface ColumnRow {
  prop: string
  label: string
  type: string
  width?: number | null
  minWidth?: number | null
  /** 固定列方向:left 钉在左侧、right 钉在右侧,缺省不固定 */
  fixed?: string
  /** 数据单元格对齐,缺省 left;表头不受影响(全站固定居中) */
  align?: string
  /** 该列可否点表头排序(服务端排序);后端接口未列入排序白名单的字段不要开 */
  sortable?: boolean
  showOverflowTooltip?: boolean
  dictType?: string
  tagTypeMap?: KeyValuePair[]
  trueLabel?: string
  falseLabel?: string
  valueMap?: KeyValuePair[]
  /** type=options 的静态选项:编辑为 key(行值)→value(文案),落盘为 [{label,value}] */
  options?: KeyValuePair[]
  /** type=options 的数据源编码(resolveOptionLoader 解析),如 department-leaders */
  optionsLoader?: string
  /** 空值(含空数组)展示文案,缺省 "-" */
  emptyText?: string
  renderer?: string
  /**
   * 表尾统计:sum(合计)/avg(平均值),缺省不统计。
   * 统计范围是当前筛选条件下的全部记录(后端另发聚合 SQL),与当前页无关;
   * 只有后端接口支持 aggregates 参数时才会返回结果。
   */
  aggregate?: string
  /** 敏感字段展示方式:留空按实体默认 / MASK 脱敏+小眼睛 / PLAIN 明文 / NEVER 不展示 */
  sensitiveDisplay?: string
}

/** 查询条件(queryJson 每项) */
export interface QueryRow {
  field: string
  /** 前端输入模型键,缺省等于 field;同一 field 配多条条件(如日期区间)时必须各给一个 */
  modelKey?: string
  label: string
  type: string
  /** 查询操作符,缺省 eq;非 eq 会并入 conditions JSON(后端须接入 QueryConditionSupport) */
  operator?: string
  /** keyword 输入框参与模糊匹配的字段子集,只能选后端声明 keyword=true 的字段 */
  keywordFields?: string[]
  placeholder?: string
  defaultValue?: string
  dictType?: string
  /** 区间结束参数名，仅 daterange/datetimerange */
  fieldEnd?: string
  /** 日期控件传值格式，仅 date/daterange/datetimerange */
  valueFormat?: string
  options?: KeyValuePair[]
  optionsLoader?: string
  /**
   * 选项来源模式（仅编辑器内存态，不落盘到 queryJson）：
   * 「手填选项」与「数据源」二选一不能靠 options 有没有数据推断——
   * 刚点「手填选项」还没填任何行时推断会跳回数据源，表现为点了没反应。
   */
  optionsMode?: 'options' | 'loader'
}

/** 声明式行规则(actions[].visibleWhen/disabledWhen/skipWhen) */
export interface ActionRuleRow {
  field: string
  op: string
  value?: unknown
}

/** 按钮配置(actionsJson 每项) */
export interface ActionRow {
  action: string
  label: string
  position: string
  /** 工具栏分区：primary 主操作 / inline 连体组(缺省) / 其他键为菜单分组；position=row 时忽略 */
  group?: string
  /** 自定义菜单分组的显示名，如 业务 / 教师 / 更多 */
  groupLabel?: string
  buttonType?: string
  /** 按钮显隐按页面功能授权：功能键属于本列表页面，空=跟随页面（公开） */
  featureKey?: string
  actionType?: string
  /**
   * 打开哪张表单:
   * - create/edit 选 mode=dialog 的列表弹窗表单;
   * - form 选其他模式的独立表单。
   */
  formKey?: string
  /** actionType=form 时附加给表单的静态参数，供 params.* 表达式使用 */
  formParams?: Record<string, unknown>
  /** create/edit 的动作级弹窗外壳覆盖:留空跟随页面默认 dialog_json */
  dialogTitle?: string
  dialogWidth?: string
  dialogSubmitText?: string
  dialogCancelText?: string
  dialogSuccessMessage?: string
  /** true=刷新、false=不刷新、undefined=跟随页面默认 */
  dialogReloadAfterSubmit?: boolean
  /** create/edit/delete/batch-delete 的动作级提交覆盖:留空走资源默认接口 */
  submitApi?: string
  /** edit 的动作级详情接口(GET):留空不查详情，用列表行回填(宿主 loadEditRow 兜底) */
  detailApi?: string
  submitMethod?: string
  submitFields?: string[]
  submitTrim?: string[]
  submitEmptyToNull?: string[]
  /** batch-delete 请求体里的 id 数组字段名 */
  submitIdsField?: string
  /** 行按钮显隐规则 */
  visibleWhen?: ActionRuleRow
  /** 行按钮禁用规则 */
  disabledWhen?: ActionRuleRow
  /** 批量删除跳过规则 */
  skipWhen?: ActionRuleRow
  /** 被跳过行的原因短语 */
  skippedLabel?: string
  /** 工具栏动作勾选数量:single=恰好一条;留空不限制 */
  selectionMode?: string
  /** 新增时从勾选行预填:表单字段 ← 行字段(如 parentId ← id) */
  seedFromSelection?: KeyValuePair[]
  /** delete/batch-delete/request 确认框标题;留空用默认「删除确认」/「批量删除确认」/「操作确认」 */
  confirmTitle?: string
  /** delete/batch-delete/request 确认正文模板,支持 {name} 与 {Resource} */
  confirmMessage?: string
  /** request 成功提示模板,支持 {result}、{name}、{Resource} */
  successMessage?: string
  /** download 保存文件名模板,支持 {name} 与 {Resource};留空取页面展示字段 */
  submitFileName?: string
  /** request 成功后是否刷新;true=刷新、false=不刷新、undefined=默认刷新 */
  submitReloadAfterSubmit?: boolean
}

/** 弹窗表单字段(formJson.fields 每项) */
export interface FormFieldRow {
  field: string
  label: string
  type: string
  placeholder?: string
  tip?: string
  gridSpan?: number
  showOn?: string[]
  disabledOn?: string[]
  options?: KeyValuePair[]
  optionsLoader?: string
  dictType?: string
  required?: boolean
  defaultValue?: string
  maxlength?: number
  min?: number
  max?: number
  clearable?: boolean
  rows?: number
  onChange?: string
}

/** 页面壳配置(pageJson):说明、空态、分页模式与默认排序——页头 h1 取菜单名,标题与计数已由界面承担,不再可配 */
export interface PageShellState {
  description: string
  emptyText: string
  /**
   * 是否分页取数,缺省 true。
   * false = 全量模式:接口直接返回数组(如 /education/class-types),不渲染分页器;
   * 表头排序仍走后端(sortField/sortOrder 或 sorts 随请求下发)。
   */
  paged: boolean
  /**
   * 树表模式:接口直接返回嵌套 children 的数组。
   * 开启后分页强制关闭、表头排序不可用;勾选仍可用,但 Shift 连选/整格点击不生效。
   */
  tree: boolean
  /** 子节点字段名,缺省 children */
  childrenField: string
  /** 是否默认展开全部节点,缺省 true */
  defaultExpandAll: boolean
  /**
   * 表格左侧是否渲染多选勾选框,缺省关闭。
   * 只负责"能勾选";真正删除由「按钮」里 actionType=batch-delete 的工具栏按钮触发。
   */
  selectable: boolean
  /**
   * 是否走 conditions 查询协议,缺省关闭。
   * 打开后所有筛选项(含 eq)并入 conditions JSON;后端接口必须已接入
   * QueryConditionSupport 或实体 @QueryField 注解,否则条件会被静默忽略。
   */
  queryConditions: boolean
  /**
   * 页面默认排序,可多列、按数组顺序生效(第一行是主排序)。空数组=不配,
   * 由后端实体注解/框架默认序兜底。只允许选 columns 里 sortable=true 的列,
   * 后端保存时交叉校验;最多 5 列。
   */
  sorts: PageSortRow[]
  /** 行主键字段名,缺省 id;主键不叫 id 的资源(如文件 fileId)在这里配 */
  rowKey: string
  /** 行展示名字段,缺省按 name/displayName/… 猜;如文件配 fileName */
  displayField: string
  /** 勾选框可用规则;空=全部可选,如文件 {field:'bizId',op:'empty'} */
  selectableWhen?: ActionRuleRow
}

/** 默认排序的一行:字段(列 prop)+ 方向 */
export interface PageSortRow {
  field: string
  order: 'asc' | 'desc'
}

/** 弹窗壳配置(dialogJson) */
export interface DialogShellState {
  /** 新增/编辑弹窗引用的 sys_form_config.form_key(mode=dialog)；为空时回退 form_json */
  formKey: string
  width: string
  createTitle: string
  editTitle: string
  submitText: string
  cancelText: string
  createMessage: string
  updateMessage: string
  reloadAfterSubmit: boolean
}

/** 通用 CRUD 的 payload 字段策略(payload.create / payload.update) */
export interface CrudPayloadRuleState {
  /** 只提交这些字段;空数组=不裁剪 */
  fields: string[]
  /** 提交前去首尾空格的字段 */
  trim: string[]
  /** 空串转 null 的字段 */
  emptyToNull: string[]
}

/** 启用/停用接口配置(crudJson.api.status);空串表示沿用默认值 */
export interface CrudStatusState {
  /** 相对 base 的路径,支持 {id};留空=/{id}/status */
  path: string
  /** 请求方法 PUT / POST;留空=PUT */
  method: string
  /** 请求体里的状态字段名;留空=status */
  field: string
  /** 启用时提交的值;留空=active */
  activeValue: string
  /** 停用时提交的值;留空=disabled */
  inactiveValue: string
}

/** 通用 CRUD 配置(crudJson):REST 接口与 payload 策略 */
export interface CrudState {
  /** 请求模式,目前仅 rest */
  mode: string
  /** 接口根路径;留空=分页接口去掉末尾 /page */
  base: string
  /** 行主键字段,缺省 id */
  idField: string
  /** 新增路径;留空=base */
  createPath: string
  /** 编辑路径,支持 {id};留空=base/{id} */
  updatePath: string
  /** 删除路径,支持 {id};留空=base/{id} */
  deletePath: string
  /** 批量删除路径;留空=/batch-delete */
  batchDeletePath: string
  /** 批量删除 body 里 id 数组的字段名;留空=ids */
  batchDeleteIdsField: string
  /** 启用/停用接口;全部留空表示未配置,启停动作不可用 */
  status: CrudStatusState
  create: CrudPayloadRuleState
  update: CrudPayloadRuleState
  /**
   * 解析时的原始 JSON。保存时在它上面覆盖已知键,用于保留本编辑器还不认识的
   * 高级键(避免可视化保存静默丢配置)。
   */
  raw?: Record<string, unknown> | null
}

/** 整份配置的可视化状态(供 ListConfigManagementView 持有) */
export interface ListConfigFormState {
  columns: ColumnRow[]
  query: QueryRow[]
  actions: ActionRow[]
  page: PageShellState
  dialog: DialogShellState
  crud: CrudState
}

/* ---------------- 可选项常量(与后端 ListConfigServiceImpl 校验集一一对齐) ---------------- */

/** 列渲染类型:表格里下拉较窄,中文在前、英文枚举值靠右由列头 type 说明 */
export const COLUMN_TYPE_OPTIONS = [
  { value: 'text', label: '文本(默认)' },
  { value: 'datetime', label: '日期时间' },
  { value: 'dict', label: '字典标签' },
  { value: 'boolean', label: '是/否' },
  { value: 'tags', label: '标签组' },
  { value: 'map', label: '值映射' },
  { value: 'options', label: '选项映射' },
]

/** 列固定方向:宽表横向滚动时把首列(名称/编码)钉住,避免读行错行 */
export const COLUMN_FIXED_OPTIONS = [
  { value: '', label: '不固定(默认)' },
  { value: 'left', label: '左固定' },
  { value: 'right', label: '右固定' },
]

/**
 * 数据单元格对齐:表头固定居中不受此项影响,所以这里只说数据格。
 * 默认「跟随类型（自动）」：dict/map/boolean/tags/datetime 居中，数值类 renderer 右对齐，其余左对齐；
 * 只有纯文本数值列（如层级、排序号）才需要显式选右对齐覆盖。
 */
export const COLUMN_ALIGN_OPTIONS = [
  { value: '', label: '跟随类型（自动）' },
  { value: 'left', label: '左对齐 left' },
  { value: 'center', label: '居中 center' },
  { value: 'right', label: '右对齐 right' },
]

/**
 * 表尾统计方式:统计范围是当前筛选条件下的全部记录,不是本页累加。
 * 只对数值列有意义(MySQL 对文本列求和/求平均会静默返回 0),配错由配置人员负责。
 */
export const COLUMN_AGGREGATE_OPTIONS = [
  { value: '', label: '不统计(默认)' },
  { value: 'sum', label: 'sum(合计)' },
  { value: 'avg', label: 'avg(平均值)' },
]

/** 敏感字段展示方式(与后端 ListConfigServiceImpl 校验集对齐) */
export const COLUMN_SENSITIVE_DISPLAY_OPTIONS = [
  { value: '', label: '按实体默认' },
  { value: 'MASK', label: 'MASK(脱敏) - 可点小眼睛查看明文' },
  { value: 'PLAIN', label: 'PLAIN(明文) - 仅查看能力用户生效' },
  { value: 'NEVER', label: 'NEVER(不展示)' },
]

/** 标签颜色候选（dict/map 列的 tagTypeMap 值） */
export const TAG_COLOR_OPTIONS = [
  { value: 'primary', label: 'primary(蓝色)' },
  { value: 'success', label: 'success(绿色)' },
  { value: 'warning', label: 'warning(橙色)' },
  { value: 'info', label: 'info(灰色)' },
  { value: 'danger', label: 'danger(红色)' },
]

export const QUERY_TYPE_OPTIONS = [
  { value: 'input', label: 'input(输入框,默认)' },
  { value: 'select', label: 'select(下拉选择)' },
  { value: 'dict-select', label: 'dict-select(字典下拉)' },
  { value: 'date', label: 'date(日期)' },
  { value: 'daterange', label: 'daterange(日期区间)' },
  { value: 'datetimerange', label: 'datetimerange(日期时间区间)' },
]

/** 查询操作符:缺省 eq；in 只能配下拉、contains 只能配输入框、gt/gte/lt/lte 只能配日期(后端同口径校验) */
export const QUERY_OPERATOR_OPTIONS = [
  { value: 'eq', label: 'eq(等于,默认)' },
  { value: 'ne', label: 'ne(不等于)' },
  { value: 'gt', label: 'gt(大于,仅日期)' },
  { value: 'gte', label: 'gte(大于等于,仅日期)' },
  { value: 'lt', label: 'lt(小于,仅日期)' },
  { value: 'lte', label: 'lte(小于等于,仅日期)' },
  { value: 'contains', label: 'contains(包含,仅输入框)' },
  { value: 'in', label: 'in(属于,仅下拉)' },
  { value: 'isNull', label: 'isNull(为空,不需要查询值)' },
  { value: 'isNotNull', label: 'isNotNull(不为空,不需要查询值)' },
]

/** 按钮位置:表格上方工具栏 / 表格行内操作列 */
export const ACTION_POSITION_OPTIONS = [
  { value: 'toolbar', label: '工具栏' },
  { value: 'row', label: '行内' },
]

/** 按钮样式:只管外观不管位置;中文在前、英文枚举值跟在后面 */
export const ACTION_BUTTON_TYPE_OPTIONS = [
  { value: 'primary', label: '主色 primary' },
  { value: 'default', label: '普通 default' },
  { value: 'text', label: '文字 text' },
  { value: 'danger', label: '危险 danger' },
]

/** 工具栏分区：primary 最左独立主操作 / inline 连体按钮组 / 自定义键=下拉菜单分组 */
// 分区键与菜单名的口径收在 ../ConfigurableList/actionGroups.ts（内置分区 + 字典 list_action_group），
// 自定义分组的下拉候选由 ActionEditor 按字典动态给出，不再写死业务选项。

/** 点击行为:分组说明只在文档/帮助里展开,表格下拉用短文案 */
export const ACTION_TYPE_OPTIONS = [
  { value: 'create', label: '标准新增' },
  { value: 'edit', label: '标准编辑' },
  { value: 'delete', label: '删除' },
  { value: 'batch-delete', label: '批量删除' },
  { value: 'toggle-status', label: '启用/停用' },
  { value: 'form', label: '打开表单' },
  { value: 'download', label: '下载/导出' },
  { value: 'request', label: '接口操作' },
  { value: 'custom', label: '自定义' },
]

/** 底座自身概念的渲染器(机构、权限、密码态、文件、注册凭证) */
const BASE_RENDERER_OPTIONS = [
  // 常规展示：不限业务，先放前面
  { value: 'amountCurrency', label: 'amountCurrency(金额,千分位 ¥)' },
  { value: 'phoneLink', label: 'phoneLink(手机号,可点击拨号)' },
  { value: 'institutionName', label: 'institutionName(机构名称)' },
  { value: 'passwordStatus', label: 'passwordStatus(密码状态标签)' },
  // 系统内置业务：字典管理
  { value: 'dictCategory', label: 'dictCategory(字典分类,空=未分类)' },
  { value: 'dictTypeName', label: 'dictTypeName(字典类型名+备注+命中摘要)' },
  // 系统内置业务：注册凭证
  { value: 'invitationCode', label: 'invitationCode(凭证码 + 复制)' },
  { value: 'invitationTarget', label: 'invitationTarget(角色 / 目标账号)' },
  { value: 'invitationUsage', label: 'invitationUsage(用量 已用/上限)' },
  { value: 'invitationAvailability', label: 'invitationAvailability(可用性标签)' },
  // 系统内置业务：文件
  { value: 'fileThumbnail', label: 'fileThumbnail(文件缩略图)' },
  { value: 'fileExtension', label: 'fileExtension(文件扩展名标签)' },
  { value: 'fileSize', label: 'fileSize(文件大小)' },
  { value: 'fileUploader', label: 'fileUploader(上传人)' },
]

/**
 * 渲染器候选 = 底座内置 + 已装配业务模块经 registerListRenderer 登记的名字。
 * 业务渲染器不在底座声明,模块没挂时编辑器也不会给出这个选项。
 */
export function rendererChoices() {
  const extra = listRendererChoices().filter(
    (item) => !BASE_RENDERER_OPTIONS.some((option) => option.value === item.value)
  )
  return [...BASE_RENDERER_OPTIONS, ...extra]
}

/**
 * optionsLoader 候选：编码本身来自 sys_data_source 配置（列全量编码需要 data-source:manage 权限，
 * 编辑器不满足前置），所以这里只是底座常用编码的便利清单。
 * 业务数据源编码（业务模块自己定义的取数编码）不进这张表：在「数据源管理」配好编码后，
 * 编辑器里直接输入即可（下拉支持 allow-create），运行期由 sys_data_source 定义取数。
 */
export const OPTIONS_LOADER_OPTIONS = [
  { value: 'organizations', label: 'organizations(组织列表)' },
  { value: 'institutions', label: 'institutions(机构列表)' },
  { value: 'roles', label: 'roles(角色列表)' },
  { value: 'status', label: 'status(启用/停用)' },
  { value: 'dict-categories', label: 'dict-categories(字典分类,不含未分类)' },
  { value: 'dict-category-filters', label: 'dict-category-filters(字典分类筛选,含未分类)' },
]

/* ---------------- JSON ↔ 可视化状态转换 ---------------- */

function isRecord(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value)
}

function readString(obj: Record<string, unknown>, key: string): string | undefined {
  const value = obj[key]
  return typeof value === 'string' && value ? value : undefined
}

/** 读取声明式行规则;结构不完整时按未配置处理,避免编辑器保存出空规则 */
function readActionRule(value: unknown): ActionRuleRow | undefined {
  if (!isRecord(value)) {
    return undefined
  }
  const field = typeof value.field === 'string' ? value.field.trim() : ''
  const op = typeof value.op === 'string' ? value.op.trim() : ''
  if (!field || !op) {
    return undefined
  }
  return { field, op, value: value.value }
}

function readNumber(obj: Record<string, unknown>, key: string): number | undefined {
  const value = obj[key]
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}

function readBool(obj: Record<string, unknown>, key: string): boolean | undefined {
  const value = obj[key]
  return typeof value === 'boolean' ? value : undefined
}

function readPairs(obj: Record<string, unknown>, key: string): KeyValuePair[] | undefined {
  const value = obj[key]
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    return undefined
  }
  return Object.entries(value as Record<string, unknown>).map(([k, v]) => ({
    key: k,
    value: String(v ?? ''),
  }))
}

function readStringArray(obj: Record<string, unknown>, key: string): string[] | undefined {
  const value = obj[key]
  if (!Array.isArray(value)) {
    return undefined
  }
  return value.filter((item): item is string => typeof item === 'string')
}

/** options 数组(查询/表单下拉的静态选项)→ 行结构；选项级操作符 op 原样保留 */
function readOptionPairs(value: unknown): KeyValuePair[] | undefined {
  if (!Array.isArray(value)) {
    return undefined
  }
  return value
    .map((item) => {
      if (!isRecord(item)) {
        return null
      }
      const pair: KeyValuePair = { key: String(item.value ?? ''), value: String(item.label ?? '') }
      if (typeof item.op === 'string' && item.op.trim()) {
        pair.op = item.op.trim()
      }
      return pair
    })
    .filter((item): item is KeyValuePair => item !== null)
}

/** key-value 行 → JSON 对象(过滤掉 key 为空的脏行) */
function pairsToRecord(pairs: KeyValuePair[] | undefined): Record<string, string> | undefined {
  const cleaned = (pairs ?? []).filter((item) => item.key.trim())
  if (cleaned.length === 0) {
    return undefined
  }
  return Object.fromEntries(cleaned.map((item) => [item.key.trim(), item.value]))
}

/** options 行 → JSON 数组 */
function optionPairsToJson(pairs: KeyValuePair[] | undefined) {
  const cleaned = (pairs ?? []).filter((item) => item.key.trim())
  if (cleaned.length === 0) {
    return undefined
  }
  return cleaned.map((item) => {
    const option: Record<string, unknown> = { label: item.value, value: item.key.trim() }
    if (item.op) {
      option.op = item.op
    }
    return option
  })
}

/* ----- 列配置 ----- */

export function parseColumns(json: string): ColumnRow[] {
  try {
    const list: unknown = JSON.parse(json)
    if (!Array.isArray(list)) {
      return []
    }
    return list.map((item) => {
      const obj = isRecord(item) ? item : {}
      return {
        prop: obj.prop ? String(obj.prop) : '',
        label: obj.label ? String(obj.label) : '',
        type: typeof obj.type === 'string' ? obj.type : 'text',
        width: readNumber(obj, 'width'),
        minWidth: readNumber(obj, 'minWidth'),
        fixed: readString(obj, 'fixed'),
        align: readString(obj, 'align'),
        sortable: readBool(obj, 'sortable'),
        showOverflowTooltip: readBool(obj, 'showOverflowTooltip'),
        dictType: readString(obj, 'dictType'),
        tagTypeMap: readPairs(obj, 'tagTypeMap'),
        trueLabel: readString(obj, 'trueLabel'),
        falseLabel: readString(obj, 'falseLabel'),
        valueMap: readPairs(obj, 'valueMap'),
        options: readOptionPairs(obj.options),
        optionsLoader: readString(obj, 'optionsLoader'),
        emptyText: readString(obj, 'emptyText'),
        renderer: readString(obj, 'renderer'),
        aggregate: readString(obj, 'aggregate'),
        sensitiveDisplay: readString(obj, 'sensitiveDisplay'),
      }
    })
  } catch {
    return []
  }
}

export function columnsToJson(rows: ColumnRow[]): string {
  const list = rows
    .filter((row) => row.prop.trim() || row.label.trim())
    .map((row) => {
      const item: Record<string, unknown> = {
        prop: row.prop.trim(),
        label: row.label.trim(),
      }
      if (row.type && row.type !== 'text') {
        item.type = row.type
      }
      if (row.width != null) {
        item.width = row.width
      }
      if (row.minWidth != null) {
        item.minWidth = row.minWidth
      }
      if (row.fixed && row.fixed.trim()) {
        item.fixed = row.fixed.trim()
      }
      if (row.align && row.align.trim()) {
        item.align = row.align.trim()
      }
      if (row.sortable === true) {
        item.sortable = true
      }
      if (row.showOverflowTooltip === true) {
        item.showOverflowTooltip = true
      }
      if (row.dictType && row.dictType.trim()) {
        item.dictType = row.dictType.trim()
      }
      const tagTypeMap = pairsToRecord(row.tagTypeMap)
      if (tagTypeMap) {
        item.tagTypeMap = tagTypeMap
      }
      if (row.trueLabel && row.trueLabel.trim()) {
        item.trueLabel = row.trueLabel.trim()
      }
      if (row.falseLabel && row.falseLabel.trim()) {
        item.falseLabel = row.falseLabel.trim()
      }
      const valueMap = pairsToRecord(row.valueMap)
      if (valueMap) {
        item.valueMap = valueMap
      }
      const options = optionPairsToJson(row.options)
      if (options) {
        item.options = options
      }
      if (row.optionsLoader && row.optionsLoader.trim()) {
        item.optionsLoader = row.optionsLoader.trim()
      }
      if (row.emptyText && row.emptyText.trim()) {
        item.emptyText = row.emptyText.trim()
      }
      if (row.renderer && row.renderer.trim()) {
        item.renderer = row.renderer.trim()
      }
      // 未选统计方式不落键,旧配置形状保持不变
      if (row.aggregate && row.aggregate.trim()) {
        item.aggregate = row.aggregate.trim()
      }
      if (row.sensitiveDisplay && row.sensitiveDisplay.trim()) {
        item.sensitiveDisplay = row.sensitiveDisplay.trim()
      }
      return item
    })
  return JSON.stringify(list)
}

/* ----- 查询条件 ----- */

export function parseQuery(json: string): QueryRow[] {
  try {
    const list: unknown = JSON.parse(json)
    if (!Array.isArray(list)) {
      return []
    }
    return list.map((item) => {
      const obj = isRecord(item) ? item : {}
      const options = readOptionPairs(obj.options)
      return {
        field: obj.field ? String(obj.field) : '',
        modelKey: readString(obj, 'modelKey'),
        label: obj.label ? String(obj.label) : '',
        type: typeof obj.type === 'string' ? obj.type : 'input',
        operator: readString(obj, 'operator'),
        keywordFields: readStringArray(obj, 'keywordFields'),
        placeholder: readString(obj, 'placeholder'),
        defaultValue: readString(obj, 'defaultValue'),
        dictType: readString(obj, 'dictType'),
        fieldEnd: readString(obj, 'fieldEnd'),
        valueFormat: readString(obj, 'valueFormat'),
        options,
        optionsLoader: readString(obj, 'optionsLoader'),
        // 存量配置按数据推断初始模式:已配手填选项的仍显示手填,其余等用户点选后再落显式标记
        optionsMode: options?.length ? 'options' : undefined,
      }
    })
  } catch {
    return []
  }
}

export function queryToJson(rows: QueryRow[]): string {
  const list = rows
    .filter((row) => row.field.trim() || row.label.trim())
    .map((row) => {
      const item: Record<string, unknown> = {
        field: row.field.trim(),
        label: row.label.trim(),
      }
      // modelKey 只在与 field 不同时落盘,未拆分的条件保持旧形状
      if (row.modelKey && row.modelKey.trim() && row.modelKey.trim() !== row.field.trim()) {
        item.modelKey = row.modelKey.trim()
      }
      if (row.type && row.type !== 'input') {
        item.type = row.type
      }
      // 缺省 eq 不落盘，旧配置形状保持不变
      if (row.operator && row.operator !== 'eq') {
        item.operator = row.operator
      }
      if (row.field.trim() === 'keyword') {
        const keywordFields = (row.keywordFields ?? [])
          .map((field) => field.trim())
          .filter((field, index, list) => field && list.indexOf(field) === index)
        if (keywordFields.length) {
          item.keywordFields = keywordFields
        }
      }
      if (row.placeholder && row.placeholder.trim()) {
        item.placeholder = row.placeholder.trim()
      }
      if (row.defaultValue && row.defaultValue.trim()) {
        item.defaultValue = row.defaultValue.trim()
      }
      if (row.dictType && row.dictType.trim()) {
        item.dictType = row.dictType.trim()
      }
      if (row.fieldEnd && row.fieldEnd.trim()) {
        item.fieldEnd = row.fieldEnd.trim()
      }
      if (row.valueFormat && row.valueFormat.trim()) {
        item.valueFormat = row.valueFormat.trim()
      }
      const options = optionPairsToJson(row.options)
      if (options) {
        item.options = options
      } else if (row.optionsLoader && row.optionsLoader.trim()) {
        item.optionsLoader = row.optionsLoader.trim()
      }
      return item
    })
  return JSON.stringify(list)
}

/* ----- 按钮 ----- */

/** 合法的 actionType 集合(以编辑器选项为准:单选组里没有的值一律落 custom) */
const ACTION_TYPE_VALUES = new Set(ACTION_TYPE_OPTIONS.map((option) => option.value))

function normalizeActionType(value: string | undefined): string {
  return value && ACTION_TYPE_VALUES.has(value) ? value : 'custom'
}

export function parseActions(json: string | null | undefined): ActionRow[] {
  if (!json || !json.trim()) {
    return []
  }
  try {
    const list: unknown = JSON.parse(json)
    if (!Array.isArray(list)) {
      return []
    }
    return list.map((item) => {
      const obj = isRecord(item) ? item : {}
      const dialog = isRecord(obj.dialog) ? obj.dialog : {}
      const submit = isRecord(obj.submit) ? obj.submit : {}
      const submitPayload = isRecord(submit.payload) ? submit.payload : {}
      const detail = isRecord(obj.detail) ? obj.detail : {}
      return {
        action: obj.action ? String(obj.action) : '',
        label: obj.label ? String(obj.label) : '',
        position: typeof obj.position === 'string' ? obj.position : 'toolbar',
        group: readString(obj, 'group'),
        groupLabel: readString(obj, 'groupLabel'),
        buttonType: readString(obj, 'buttonType'),
        featureKey: readString(obj, 'featureKey'),
        // 缺省即 custom：运行时不再按动作名推断，编辑区直接把缺省值显示成已选中，
        // 避免"看起来没选、实际按另一条规则跑"的歧义；已下线的旧枚举值(assign-roles 等)
        // 一并归到 custom，否则单选组没有对应项、保存还会被后端校验拒绝。
        actionType: normalizeActionType(readString(obj, 'actionType')),
        formKey: readString(obj, 'formKey'),
        formParams: isRecord(obj.formParams) ? { ...obj.formParams } : undefined,
        dialogTitle: readString(dialog, 'title'),
        dialogWidth: readString(dialog, 'width'),
        dialogSubmitText: readString(dialog, 'submitText'),
        dialogCancelText: readString(dialog, 'cancelText'),
        dialogSuccessMessage: readString(dialog, 'successMessage'),
        dialogReloadAfterSubmit: readBool(dialog, 'reloadAfterSubmit'),
        submitApi: readString(submit, 'api'),
        detailApi: readString(detail, 'api'),
        submitMethod: readString(submit, 'method'),
        submitFields: readStringArray(submitPayload, 'fields'),
        submitTrim: readStringArray(submitPayload, 'trim'),
        submitEmptyToNull: readStringArray(submitPayload, 'emptyToNull'),
        submitIdsField: readString(submit, 'idsField'),
        visibleWhen: readActionRule(obj.visibleWhen),
        disabledWhen: readActionRule(obj.disabledWhen),
        skipWhen: readActionRule(obj.skipWhen),
        skippedLabel: readString(obj, 'skippedLabel'),
        selectionMode: readString(obj, 'selectionMode'),
        seedFromSelection: readPairs(obj, 'seedFromSelection'),
        confirmTitle: readString(obj, 'confirmTitle'),
        confirmMessage: readString(obj, 'confirmMessage'),
        successMessage: readString(obj, 'successMessage'),
        submitFileName: readString(submit, 'fileName'),
        submitReloadAfterSubmit: readBool(submit, 'reloadAfterSubmit'),
      }
    })
  } catch {
    return []
  }
}

export function actionsToJson(rows: ActionRow[]): string | null {
  if (rows.length === 0) {
    return null // 未配置按钮,前端回退插槽模式(与后端语义一致:null=未配置
  }
  return JSON.stringify(
    rows
      .filter((row) => row.action.trim() || row.label.trim())
      .map((row) => {
        const item: Record<string, unknown> = {
          action: row.action.trim(),
          label: row.label.trim(),
          // position 是后端保存校验的必填字段(toolbar/row),toolbar 也不能省,
          // 省掉会被 ListConfigServiceImpl 的结构校验以"缺少必填字段 position"拒掉。
          position: row.position === 'row' ? 'row' : 'toolbar',
        }
        // 工具栏分区只对 toolbar 生效：行内忽略 group/groupLabel；内置分区不写 groupLabel
        const group = row.position === 'row' ? '' : row.group?.trim()
        if (group) {
          item.group = group
          if (!ACTION_RESERVED_GROUPS.includes(group) && row.groupLabel?.trim()) {
            item.groupLabel = row.groupLabel.trim()
          }
        }
        if (row.buttonType && row.buttonType.trim()) {
          item.buttonType = row.buttonType.trim()
        }
        if (row.featureKey && row.featureKey.trim()) {
          item.featureKey = row.featureKey.trim()
        }
        if (row.actionType && row.actionType.trim()) {
          item.actionType = row.actionType.trim()
        }
        if (row.formKey && row.formKey.trim()) {
          item.formKey = row.formKey.trim()
        }
        if (row.formParams && Object.keys(row.formParams).length > 0) {
          item.formParams = row.formParams
        }
        const dialog: Record<string, unknown> = {}
        assignOrDelete(dialog, 'title', row.dialogTitle)
        assignOrDelete(dialog, 'width', row.dialogWidth)
        assignOrDelete(dialog, 'submitText', row.dialogSubmitText)
        assignOrDelete(dialog, 'cancelText', row.dialogCancelText)
        assignOrDelete(dialog, 'successMessage', row.dialogSuccessMessage)
        if (row.dialogReloadAfterSubmit !== undefined) {
          dialog.reloadAfterSubmit = row.dialogReloadAfterSubmit
        }
        if (Object.keys(dialog).length) {
          item.dialog = dialog
        }
        const submit: Record<string, unknown> = {}
        assignOrDelete(submit, 'api', row.submitApi)
        assignOrDelete(submit, 'method', row.submitMethod)
        assignOrDelete(submit, 'idsField', row.submitIdsField)
        assignOrDelete(submit, 'fileName', row.submitFileName)
        if (row.submitReloadAfterSubmit !== undefined) {
          submit.reloadAfterSubmit = row.submitReloadAfterSubmit
        }
        const submitPayload: Record<string, unknown> = {}
        assignArrayOrDelete(submitPayload, 'fields', row.submitFields)
        assignArrayOrDelete(submitPayload, 'trim', row.submitTrim)
        assignArrayOrDelete(submitPayload, 'emptyToNull', row.submitEmptyToNull)
        if (Object.keys(submitPayload).length) {
          submit.payload = submitPayload
        }
        if (Object.keys(submit).length) {
          item.submit = submit
        }
        if (row.detailApi && row.detailApi.trim()) {
          item.detail = { api: row.detailApi.trim() }
        }
        if (row.visibleWhen) {
          item.visibleWhen = row.visibleWhen
        }
        if (row.disabledWhen) {
          item.disabledWhen = row.disabledWhen
        }
        if (row.skipWhen) {
          item.skipWhen = row.skipWhen
        }
        if (row.skippedLabel && row.skippedLabel.trim()) {
          item.skippedLabel = row.skippedLabel.trim()
        }
        if (row.selectionMode === 'single' || row.selectionMode === 'multi') {
          item.selectionMode = row.selectionMode
        }
        const seedFromSelection = pairsToRecord(row.seedFromSelection)
        if (seedFromSelection) {
          item.seedFromSelection = seedFromSelection
        }
        if (row.confirmTitle && row.confirmTitle.trim()) {
          item.confirmTitle = row.confirmTitle.trim()
        }
        if (row.confirmMessage && row.confirmMessage.trim()) {
          item.confirmMessage = row.confirmMessage.trim()
        }
        if (row.successMessage && row.successMessage.trim()) {
          item.successMessage = row.successMessage.trim()
        }
        return item
      })
  )
}

/* ----- 页面壳 / 弹窗壳 ----- */

export function parsePageShell(json: string | null | undefined): PageShellState {
  const fallback = {
    description: '',
    emptyText: '暂无数据',
    paged: true,
    tree: false,
    childrenField: 'children',
    defaultExpandAll: true,
    selectable: false,
    queryConditions: false,
    sorts: [] as PageSortRow[],
    rowKey: '',
    displayField: '',
    selectableWhen: undefined as ActionRuleRow | undefined,
  }
  if (!json || !json.trim()) {
    return { ...fallback, sorts: [] }
  }
  try {
    const parsed: unknown = JSON.parse(json)
    if (!isRecord(parsed)) {
      return { ...fallback, sorts: [] }
    }
    const rawSort = parsed.defaultSort
    // 旧配置是单个对象,新配置是数组;两种都读进来,保存时统一写成数组
    const rawItems = Array.isArray(rawSort) ? rawSort : rawSort ? [rawSort] : []
    const sorts: PageSortRow[] = []
    const seen = new Set<string>()
    for (const rawItem of rawItems) {
      if (!isRecord(rawItem) || typeof rawItem.field !== 'string') {
        continue
      }
      const field = rawItem.field.trim()
      if (!field || seen.has(field) || sorts.length >= 5) {
        continue
      }
      seen.add(field)
      // 方向大小写不敏感:手写 "DESC" 不能在编辑器里被静默改成 asc 再回存
      const order =
        typeof rawItem.order === 'string' && rawItem.order.trim().toLowerCase() === 'desc'
          ? 'desc'
          : 'asc'
      sorts.push({ field, order })
    }
    return {
      description: readString(parsed, 'description') ?? '',
      emptyText: readString(parsed, 'emptyText') ?? fallback.emptyText,
      paged: readBool(parsed, 'paged') ?? true,
      tree: readBool(parsed, 'tree') ?? false,
      childrenField: readString(parsed, 'childrenField') ?? 'children',
      defaultExpandAll: readBool(parsed, 'defaultExpandAll') ?? true,
      selectable: readBool(parsed, 'selectable') ?? false,
      queryConditions: readBool(parsed, 'queryConditions') ?? false,
      sorts,
      rowKey: readString(parsed, 'rowKey') ?? '',
      displayField: readString(parsed, 'displayField') ?? '',
      selectableWhen: readActionRule(parsed.selectableWhen),
    }
  } catch {
    return { ...fallback, sorts: [] }
  }
}

export function pageShellToJson(state: PageShellState): string | null {
  const item: Record<string, unknown> = {}
  if (state.description && state.description.trim()) {
    item.description = state.description.trim()
  }
  if (state.emptyText && state.emptyText !== '暂无数据') {
    item.emptyText = state.emptyText.trim()
  }
  // 只有显式关闭分页才写键:缺省分页保持旧配置原样、不增生 JSON
  if (state.paged === false) {
    item.paged = false
  }
  // 树表三键只在显式开启时写;childrenField 非默认、defaultExpandAll=false 才落键,避免给旧配置增生
  if (state.tree === true) {
    item.tree = true
    const childrenField = state.childrenField?.trim()
    if (childrenField && childrenField !== 'children') {
      item.childrenField = childrenField
    }
    if (state.defaultExpandAll === false) {
      item.defaultExpandAll = false
    }
  }
  // 同上:只有打开多选才写键,存量配置保存后不增生 selectable
  if (state.selectable === true) {
    item.selectable = true
  }
  // 查询协议同理:只有显式打开才写键,避免给平铺参数的旧配置增生 queryConditions
  if (state.queryConditions === true) {
    item.queryConditions = true
  }
  // 默认排序:没有有效行时不落键;有行就写数组(单列也写数组,前端与后端都兼容旧的对象形状)
  const sorts = (state.sorts ?? [])
    .filter((row) => row.field && row.field.trim())
    .slice(0, 5)
    .map((row) => ({
      field: row.field.trim(),
      order: row.order === 'desc' ? 'desc' : 'asc',
    }))
  if (sorts.length) {
    item.defaultSort = sorts
  }
  if (state.rowKey && state.rowKey.trim() && state.rowKey.trim() !== 'id') {
    item.rowKey = state.rowKey.trim()
  }
  if (state.displayField && state.displayField.trim()) {
    item.displayField = state.displayField.trim()
  }
  if (state.selectableWhen && state.selectableWhen.field.trim() && state.selectableWhen.op) {
    item.selectableWhen = state.selectableWhen
  }
  return Object.keys(item).length === 0 ? null : JSON.stringify(item)
}

export function parseDialogShell(json: string | null | undefined): DialogShellState {
  const fallback = {
    formKey: '',
    width: '640px',
    createTitle: '',
    editTitle: '',
    submitText: '保存',
    cancelText: '取消',
    createMessage: '',
    updateMessage: '',
    reloadAfterSubmit: true,
  }
  if (!json || !json.trim()) {
    return { ...fallback }
  }
  try {
    const parsed: unknown = JSON.parse(json)
    if (!isRecord(parsed)) {
      return { ...fallback }
    }
    return {
      formKey: readString(parsed, 'formKey') ?? '',
      width: readString(parsed, 'width') ?? fallback.width,
      createTitle: readString(parsed, 'createTitle') ?? '',
      editTitle: readString(parsed, 'editTitle') ?? '',
      submitText: readString(parsed, 'submitText') ?? fallback.submitText,
      cancelText: readString(parsed, 'cancelText') ?? fallback.cancelText,
      createMessage: readString(parsed, 'createMessage') ?? '',
      updateMessage: readString(parsed, 'updateMessage') ?? '',
      reloadAfterSubmit:
        typeof parsed.reloadAfterSubmit === 'boolean'
          ? parsed.reloadAfterSubmit
          : fallback.reloadAfterSubmit,
    }
  } catch {
    return { ...fallback }
  }
}

export function dialogShellToJson(state: DialogShellState): string | null {
  const item: Record<string, unknown> = {}
  if (state.formKey && state.formKey.trim()) {
    item.formKey = state.formKey.trim()
  }
  if (state.width && state.width !== '640px') {
    item.width = state.width.trim()
  }
  if (state.createTitle && state.createTitle.trim()) {
    item.createTitle = state.createTitle.trim()
  }
  if (state.editTitle && state.editTitle.trim()) {
    item.editTitle = state.editTitle.trim()
  }
  if (state.submitText && state.submitText !== '保存') {
    item.submitText = state.submitText.trim()
  }
  if (state.cancelText && state.cancelText !== '取消') {
    item.cancelText = state.cancelText.trim()
  }
  if (state.createMessage && state.createMessage.trim()) {
    item.createMessage = state.createMessage.trim()
  }
  if (state.updateMessage && state.updateMessage.trim()) {
    item.updateMessage = state.updateMessage.trim()
  }
  if (state.reloadAfterSubmit !== true) {
    item.reloadAfterSubmit = false
  }
  return Object.keys(item).length === 0 ? null : JSON.stringify(item)
}

/* ----- 通用 CRUD(crudJson) ----- */

/** 读取嵌套 JSON 对象;非对象返回 null,避免把数组/字符串当对象展开 */
function readNestedRecord(
  obj: Record<string, unknown>,
  key: string
): Record<string, unknown> | null {
  const value = obj[key]
  return isRecord(value) ? value : null
}

function parseCrudPayloadRule(raw: unknown): CrudPayloadRuleState {
  const obj = isRecord(raw) ? raw : {}
  return {
    fields: readStringArray(obj, 'fields') ?? [],
    trim: readStringArray(obj, 'trim') ?? [],
    emptyToNull: readStringArray(obj, 'emptyToNull') ?? [],
  }
}

export function createBlankCrudState(): CrudState {
  return {
    mode: 'rest',
    base: '',
    idField: 'id',
    createPath: '',
    updatePath: '',
    deletePath: '',
    batchDeletePath: '',
    batchDeleteIdsField: 'ids',
    status: { path: '', method: '', field: '', activeValue: '', inactiveValue: '' },
    create: { fields: [], trim: [], emptyToNull: [] },
    update: { fields: [], trim: [], emptyToNull: [] },
    raw: null,
  }
}

export function parseCrud(json: string | null | undefined): CrudState {
  const fallback = createBlankCrudState()
  if (!json || !json.trim()) {
    return fallback
  }
  try {
    const parsed: unknown = JSON.parse(json)
    if (!isRecord(parsed)) {
      return fallback
    }
    const api = readNestedRecord(parsed, 'api') ?? {}
    const payload = readNestedRecord(parsed, 'payload') ?? {}
    const createEndpoint = readNestedRecord(api, 'create') ?? {}
    const updateEndpoint = readNestedRecord(api, 'update') ?? {}
    const deleteEndpoint = readNestedRecord(api, 'delete') ?? {}
    const batchDelete = readNestedRecord(api, 'batchDelete') ?? {}
    const status = readNestedRecord(api, 'status') ?? {}
    return {
      mode: readString(api, 'mode') ?? 'rest',
      base: readString(api, 'base') ?? '',
      idField: readString(api, 'idField') ?? 'id',
      createPath: readString(createEndpoint, 'path') ?? '',
      updatePath: readString(updateEndpoint, 'path') ?? '',
      deletePath: readString(deleteEndpoint, 'path') ?? '',
      batchDeletePath: readString(batchDelete, 'path') ?? '',
      batchDeleteIdsField: readString(batchDelete, 'idsField') ?? 'ids',
      status: {
        path: readString(status, 'path') ?? '',
        method: readString(status, 'method') ?? '',
        field: readString(status, 'field') ?? '',
        activeValue: readString(status, 'activeValue') ?? '',
        inactiveValue: readString(status, 'inactiveValue') ?? '',
      },
      create: parseCrudPayloadRule(payload.create),
      update: parseCrudPayloadRule(payload.update),
      // 保留原始对象:保存时只覆盖已知键,未知高级键原样带回去
      raw: parsed,
    }
  } catch {
    return fallback
  }
}

/** 写入非空字符串;空值删除键,让缺省语义保持「不配置」 */
function assignOrDelete(target: Record<string, unknown>, key: string, value: string | undefined) {
  const trimmed = value?.trim()
  if (trimmed) {
    target[key] = trimmed
  } else {
    delete target[key]
  }
}

/** 写入非空字符串数组;空数组删除键,避免提交 [] 让后端误以为「裁剪到零字段」 */
function assignArrayOrDelete(
  target: Record<string, unknown>,
  key: string,
  values: string[] | undefined
) {
  const cleaned = (values ?? []).map((item) => item.trim()).filter(Boolean)
  if (cleaned.length) {
    target[key] = cleaned
  } else {
    delete target[key]
  }
}

/** 从原始对象克隆一层,保留编辑器不认识的键 */
function cloneRecord(source: Record<string, unknown>): Record<string, unknown> {
  return JSON.parse(JSON.stringify(source)) as Record<string, unknown>
}

export function crudToJson(state: CrudState): string | null {
  const root: Record<string, unknown> = state.raw ? cloneRecord(state.raw) : {}
  const api: Record<string, unknown> = isRecord(root.api) ? { ...root.api } : {}

  // mode 目前只支持 rest:不写默认值,保留原 JSON 里显式写的 mode
  if (state.mode && state.mode.trim() && state.mode.trim() !== 'rest') {
    api.mode = state.mode.trim()
  }
  assignOrDelete(api, 'base', state.base)
  const idField = state.idField.trim()
  if (idField && idField !== 'id') {
    api.idField = idField
  } else {
    delete api.idField
  }

  const endpoints: Array<[string, string]> = [
    ['create', state.createPath],
    ['update', state.updatePath],
    ['delete', state.deletePath],
  ]
  for (const [key, path] of endpoints) {
    const endpoint: Record<string, unknown> = isRecord(api[key])
      ? { ...(api[key] as Record<string, unknown>) }
      : {}
    assignOrDelete(endpoint, 'path', path)
    if (Object.keys(endpoint).length) {
      api[key] = endpoint
    } else {
      delete api[key]
    }
  }

  const batchDelete: Record<string, unknown> = isRecord(api.batchDelete)
    ? { ...(api.batchDelete as Record<string, unknown>) }
    : {}
  assignOrDelete(batchDelete, 'path', state.batchDeletePath)
  const idsField = state.batchDeleteIdsField.trim()
  if (idsField && idsField !== 'ids') {
    batchDelete.idsField = idsField
  } else {
    delete batchDelete.idsField
  }
  if (Object.keys(batchDelete).length) {
    api.batchDelete = batchDelete
  } else {
    delete api.batchDelete
  }

  const status: Record<string, unknown> = isRecord(api.status)
    ? { ...(api.status as Record<string, unknown>) }
    : {}
  assignOrDelete(status, 'path', state.status.path)
  const statusMethod = state.status.method.trim().toUpperCase()
  if (statusMethod) {
    status.method = statusMethod
  } else {
    delete status.method
  }
  assignOrDelete(status, 'field', state.status.field)
  assignOrDelete(status, 'activeValue', state.status.activeValue)
  assignOrDelete(status, 'inactiveValue', state.status.inactiveValue)
  if (Object.keys(status).length) {
    api.status = status
  } else {
    delete api.status
  }

  if (Object.keys(api).length) {
    root.api = api
  } else {
    delete root.api
  }

  const payload: Record<string, unknown> = isRecord(root.payload) ? { ...root.payload } : {}
  const payloadRules: Array<[string, CrudPayloadRuleState]> = [
    ['create', state.create],
    ['update', state.update],
  ]
  for (const [key, source] of payloadRules) {
    const rule: Record<string, unknown> = isRecord(payload[key])
      ? { ...(payload[key] as Record<string, unknown>) }
      : {}
    assignArrayOrDelete(rule, 'fields', source.fields)
    assignArrayOrDelete(rule, 'trim', source.trim)
    assignArrayOrDelete(rule, 'emptyToNull', source.emptyToNull)
    if (Object.keys(rule).length) {
      payload[key] = rule
    } else {
      delete payload[key]
    }
  }
  if (Object.keys(payload).length) {
    root.payload = payload
  } else {
    delete root.payload
  }

  return Object.keys(root).length ? JSON.stringify(root) : null
}

/** 新配置的默认示例(自带 1 列 + 1 查询 + 空按钮,让新手照着改) */
export function createBlankFormState(): ListConfigFormState {
  return {
    columns: [
      { prop: 'id', label: 'ID', type: 'text', width: 120 },
      { prop: 'name', label: '名称', type: 'text', minWidth: 160 },
    ],
    query: [{ field: 'keyword', label: '关键字', type: 'input', placeholder: '按名称搜索' }],
    actions: [],
    page: {
      description: '',
      emptyText: '暂无数据',
      paged: true,
      tree: false,
      childrenField: 'children',
      defaultExpandAll: true,
      selectable: false,
      queryConditions: false,
      sorts: [],
      rowKey: '',
      displayField: '',
    },
    dialog: {
      formKey: '',
      width: '640px',
      createTitle: '',
      editTitle: '',
      submitText: '保存',
      cancelText: '取消',
      createMessage: '',
      updateMessage: '',
      reloadAfterSubmit: true,
    },
    crud: createBlankCrudState(),
  }
}
