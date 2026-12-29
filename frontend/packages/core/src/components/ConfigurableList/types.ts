/**
 * 可配置列表的配置结构(与后端 sys_list_config 的 columns_json / query_json 对应)。
 * 配置只声明"渲染什么",具体渲染实现由 ConfigurableList 内置渲染器承担;
 * 业务模块的渲染器经 registerListRenderer 登记,底座按名字回退查表。
 */

import type { Operator } from '@cornerstone/core/utils/queryConditions'

export type ListColumnType =
  | 'text'
  | 'datetime'
  | 'dict'
  | 'boolean'
  | 'tags'
  | 'map'
  /** 选项映射:行值是外键 ID/编码,经 options/optionsLoader 把值映射成展示名 */
  | 'options'

export interface ListColumnConfig {
  /** 行数据字段名 */
  prop: string
  /** 列标题 */
  label: string
  width?: number
  minWidth?: number
  /** 固定列:宽表横向滚动时把"这行是谁"钉在视野里,首列推荐 left */
  fixed?: 'left' | 'right'
  /**
   * 数据单元格对齐(表头不受影响,全站固定居中)。量值列(人数/时长/容量/排序号/金额)
   * 用 right,让位数对齐可比可加;标识符(id/手机号/编码)保持默认 left。
   */
  align?: 'left' | 'center' | 'right'
  /** 该列可否点表头排序(服务端排序);接口未列入排序白名单的字段不要开 */
  sortable?: boolean
  showOverflowTooltip?: boolean
  /** 渲染类型,缺省 text */
  type?: ListColumnType
  /** type=dict 时的字典类型编码 */
  dictType?: string
  /**
   * type=dict/map 时 value → el-tag type 的映射,如 {"active":"success"};
   * type=dict 未配置时回退到字典条目自带的 tagType,两边都没有则渲染纯文本
   */
  tagTypeMap?: Record<string, string>
  /** type=boolean 时的展示文案 */
  trueLabel?: string
  falseLabel?: string
  /** type=map 时的静态值映射,如 {"auth":"认证"} */
  valueMap?: Record<string, string>
  /**
   * type=options 时的静态选项(value→label 映射);复杂来源配 optionsLoader 走数据源。
   * 选项里没有的值(已删账号等)按「用户 #{id}」风格兜底展示原始值,不吞行。
   */
  options?: Array<{ label: string; value: string }>
  /** type=options 时的数据源编码(resolveOptionLoader 解析),如 department-leaders */
  optionsLoader?: string
  /** 空值(含空数组)展示文案,缺省 "-";如有效期列的「长期」、业务类型列的「未绑定」 */
  emptyText?: string
  /** 自定义渲染器名称(底座内置或业务模块注册),优先于 type */
  renderer?: string
  /**
   * 表尾统计方式,缺省不统计。sum=合计、avg=平均值;
   * 统计范围是当前筛选条件下的全部记录(后端另发一条聚合 SQL),与当前页无关。
   * 字段必须是后端实体属性,配错时接口返回中文 400;只有支持 aggregates 的接口生效。
   */
  aggregate?: 'sum' | 'avg'
  /**
   * 敏感字段展示方式(字段须在后端实体标 @SensitiveField):
   * 留空=按实体默认;MASK=脱敏展示并显示小眼睛(需 sensitive-reveal 能力);
   * PLAIN=明文(无查看能力时后端仍退回脱敏);NEVER=不展示(输出 null)。
   */
  sensitiveDisplay?: 'MASK' | 'PLAIN' | 'NEVER'
}

export type ListQueryFieldType =
  | 'input'
  | 'select'
  | 'dict-select'
  | 'date'
  /** 日期区间：模型是两个日期字符串；conditions 模式下拆成 gte/lte 两条，否则用 field/fieldEnd 平铺发出 */
  | 'daterange'
  /** 日期时间区间：同 daterange，传值格式由 valueFormat 决定（如 ISO 的 yyyy-MM-ddTHH:mm:ss） */
  | 'datetimerange'
  /**
   * 自定义控件：按 modelKey 渲染宿主提供的 #query-<modelKey> 插槽。
   * 用于配置表达不了、但只服务单个查询条件的交互（远程搜索下拉、带范围收窄的档案选择器）。
   * 插槽收到 { field, value, setValue }，写入 setValue 后点「查询」即按 field/operator 发出。
   */
  | 'custom'

/** 按钮位置:表格上方工具栏 / 行内操作列 */
export type ListActionPosition = 'toolbar' | 'row'

/** 按钮样式,与 Element Plus button type 对齐 */
export type ListButtonType = 'primary' | 'default' | 'text' | 'danger'

export interface ListActionConfig {
  /** 代码侧动作名,宿主页面通过 actions prop 注册同名处理器 */
  action: string
  /** 静态文案兜底;行内动作可在注册表里用 label(row) 覆盖(如 停用/启用) */
  label: string
  /** 渲染位置,每个按钮独立配置,toolbar=表格上方工具栏,row=行内操作列 */
  position: ListActionPosition
  /**
   * 工具栏分区(仅 position=toolbar 生效,行内忽略):
   * - primary:工具栏最左侧独立主操作按钮,可多个,不合并;
   * - inline(缺省):连续动作合并成连体按钮组;
   * - 其他任意键:下拉菜单分组,菜单名取 groupLabel,缺省 more→更多、其余回退键名。
   */
  group?: string
  /** 自定义菜单分组的显示名(如「业务」「教师」「更多」);primary/inline 不使用 */
  groupLabel?: string
  /** 点击行为类型(create/edit/delete/...);配置化按钮渲染图标与宿主动作分发时使用 */
  actionType?: string
  /** 按钮样式,只管外观不管位置;toolbar 缺省 default,row 缺省 text */
  buttonType?: ListButtonType
  /** 按钮可见所需页面功能键，当前用户无该功能时按钮隐藏（不渲染）；留空=公开按钮 */
  featureKey?: string
}

/**
 * 工具栏下拉项。command 会作为第三个参数回传给 handler,
 * 用于「启用/停用」这类同一个动作、两个明确目标的操作。
 */
export interface ToolbarMenuItem {
  key: string
  label: string
}

/**
 * 自定义动作运行上下文:由 ConfigurableList 在触发时注入。
 * 宿主 handler 不再需要持有页面 ref,也能在写操作后刷新列表/清空勾选。
 */
export interface ActionContext {
  /** 重新拉取当前页(删除/清理等写操作后调用) */
  reload: () => Promise<void>
  /** 清空勾选(批量操作完成后调用) */
  clearSelection: () => void
  /** 当前勾选行(工具栏动作已通过 rows 传入,这里保留给需要二次读取的场景) */
  getSelectedRows: () => Record<string, any>[]
}

/**
 * 按钮动作处理器(宿主注入):handler 触发点击行为,label/disabled 可选,
 * 用于静态配置无法表达的动态文案(如 停用/启用)与禁用条件(如系统内置禁删)。
 *
 * 工具栏点击时 row 为 undefined、rows 为当前勾选行(可能为空),command 为下拉项 key;
 * 行内点击时 row 为当前行、rows 为 undefined。新增参数均为可选,宿主原有 `(row) => …` 写法不受影响。
 */
export interface ActionHandler {
  handler: (
    row?: Record<string, any>,
    rows?: Record<string, any>[],
    command?: string,
    /** 运行上下文:reload/clearSelection;老写法可忽略 */
    ctx?: ActionContext
  ) => void | Promise<void>
  label?: (row?: Record<string, any>) => string
  /**
   * 行级显隐:返回 false 时该行不渲染这个按钮(缺省 true)。
   * 用于「状态不同、可做的动作也不同」的列表(如公告草稿可编辑/发布,已发布只能撤回),
   * 比 disabled 更贴近原页面口径——不可用的动作不出现,而不是灰着占位。
   */
  visible?: (row?: Record<string, any>) => boolean
  /**
   * 工具栏按钮显隐:返回 false 时该工具栏按钮不渲染(缺省 true)。
   * 与行级 visible 分开是因为两者语义不同:行级谓词读的是行状态,工具栏按钮没有行,
   * 若共用 visible 会让 `visible: (row) => row?.status === 'draft'` 这类行谓词把工具栏按钮全藏掉。
   * 行级显隐/禁用可由 actions_json 的 visibleWhen/disabledWhen 声明;
   * 工具栏显隐仍只放代码侧(宿主 ActionHandler),因为它读的不是行状态。
   */
  toolbarVisible?: () => boolean
  disabled?: (row?: Record<string, any>) => boolean
  /** 按钮禁用时的悬浮说明(说明"为什么不能点");不返回文字则不显示 */
  disabledTip?: (row?: Record<string, any>) => string
  /**
   * 工具栏置灰:由 ConfigurableList 在自己的渲染期以当前勾选行实参调用,
   * selectedRows 变化会自然触发重渲染。行内按钮不使用该字段。
   */
  toolbarDisabled?: (rows: Record<string, any>[]) => boolean
  /** 工具栏禁用原因;不返回文字则不显示 tooltip */
  toolbarDisabledTip?: (rows: Record<string, any>[]) => string
  /**
   * 非空时该工具栏动作渲染为下拉菜单(如「启用/停用」)。
   * 点击菜单项会把 key 作为 command 回传给 handler,由处理器决定目标状态。
   */
  toolbarMenu?: () => ToolbarMenuItem[]
}

export interface QueryOption {
  label: string
  value: string
  /**
   * 选中该选项时使用的查询操作符，缺省沿用字段级 operator（再缺省 eq）。
   * 用于下拉里混排「为空/不为空」这类不带值的选项（如「手工新增」→ isNull），
   * 只有打开 queryConditions 走 conditions 协议时生效。
   */
  op?: Operator
}

export interface QueryFieldConfig {
  /** 后端分页接口支持的查询参数名(后端按白名单校验) */
  field: string
  /**
   * 前端输入模型键,缺省等于 field。同一个 field 要配多条条件时(如日期区间拆 gte + lte)
   * 必须显式给不同的 modelKey,否则两条控件会共用一个模型值、互相覆盖。
   * 只影响前端取值,发给后端的列名始终是 field。
   */
  modelKey?: string
  /** 控件标签 */
  label: string
  /** 控件类型,缺省 input */
  type?: ListQueryFieldType
  /**
   * 区间结束参数名,仅 daterange / datetimerange 使用，且仅平铺模式生效。
   * conditions 模式下开始/结束都落在 field 上（gte + lte），不使用 fieldEnd。
   */
  fieldEnd?: string
  /**
   * 日期控件的传值格式（Element Plus value-format 语法）。
   * 缺省：daterange=YYYY-MM-DD，datetimerange=YYYY-MM-DD HH:mm:ss。
   * 后端要求 ISO 时间时配 YYYY-MM-DDTHH:mm:ss（文件管理的 createdFrom/createdTo）。
   */
  valueFormat?: string
  /**
   * 查询操作符,缺省 eq。非 eq 时不走同名平铺参数,而是并入 conditions JSON,
   * 且只有宿主打开 ConfigurableList 的 queryConditions 才生效(后端须接入 QueryConditionSupport)。
   */
  operator?: Operator
  /**
   * keyword 输入框参与模糊匹配的字段,如 ["configKey","displayName"]。
   * 配置即事实源:写了什么就匹配什么,未配置则关键字不生效;
   * 字段合法性由后端按禁止清单校验(列不存在/非字符串列/加密未开模糊搜索/不开放列 400)。
   * 与其他字段不同,keyword 始终走平铺参数 keyword,不并入 conditions(OR 组);
   * 匹配字段由后端从配置自取,请求不再传 keywordFields。
   */
  keywordFields?: string[]
  /** type=dict-select 时的字典类型编码 */
  dictType?: string
  placeholder?: string
  defaultValue?: string
  /** type=select 时的静态选项 */
  options?: QueryOption[]
  /** type=select 时走代码侧选项加载器(renderers.ts 注册表),如 institutions */
  optionsLoader?: string
}

/** 排序方向:与分页接口的 sortOrder 取值一致 */
export type ListSortOrder = 'asc' | 'desc'

/** 页面默认排序的一项:存 page_json.defaultSort,前端显式下发,优先级高于后端注解默认序 */
export interface ListDefaultSortConfig {
  /** 排序列的列 prop(必须是后端接口排序白名单内的字段) */
  field: string
  /** 排序方向,缺省 asc(与 PageSortSupport 缺省一致) */
  order: ListSortOrder
}

/** 树表模式配置(读 page_json 的 tree/childrenField/defaultExpandAll) */
export interface ListTreeConfig {
  /** 是否按嵌套 children 渲染树表;树表强制全量取数、不渲染分页器/排序 */
  tree: boolean
  /** 子节点字段名,缺省 children */
  childrenField: string
  /** 是否默认展开全部节点,缺省 true */
  defaultExpandAll: boolean
}

export interface ListPageConfig {
  resourceCode: string
  resourceName?: string
  /** 分页查询接口路径(相对 /api),如 /system/users/page */
  endpoint: string
  pageSize?: number
  /**
   * 是否分页取数,缺省 true。
   * false = 全量模式:接口直接返回数组,不带 page/pageSize/aggregates,但表头排序仍走服务端
   * (随请求下发 sortField/sortOrder 或 sorts),不渲染分页器。
   * 班型、教室这类「一次性全量加载的小档案」用全量模式;接口必须是数组响应且支持排序参数。
   */
  paged: boolean
  /** 是否树表模式(读 page_json.tree),缺省 false;树表强制全量取数 */
  tree: boolean
  /** 树表子节点字段名,缺省 children */
  childrenField: string
  /** 树表是否默认展开全部节点,缺省 true */
  defaultExpandAll: boolean
  /**
   * 表格左侧是否渲染多选勾选框(读 page_json.selectable),缺省 false。
   * 只是"能勾选";真正删除由 actions_json 里 actionType=batch-delete 的工具栏按钮触发。
   * 翻页/查询/刷新都会清空已勾选行,避免删到当前不在屏上的记录。
   */
  selectable: boolean
  /**
   * 是否走 conditions 查询协议(读 page_json.queryConditions),缺省 false。
   * 打开后本次取数的所有筛选项(含 eq)统一并入 conditions JSON,区间控件拆成 gte/lte 两条;
   * 后端必须已接入 QueryConditionSupport 或实体 @QueryField 注解,否则条件会被静默忽略。
   */
  queryConditions: boolean
  /**
   * 页面默认排序(读 page_json.defaultSort),按数组顺序生效,第一项是主排序。
   * 空表示交给后端注解/框架默认序。
   */
  defaultSort?: ListDefaultSortConfig[] | null
  columns: ListColumnConfig[]
  queryFields?: QueryFieldConfig[]
  /** 按钮配置;未配置(空)时组件回退 #actions 插槽模式 */
  actions?: ListActionConfig[]
}

/**
 * 解析 page_json 的分页开关:缺省 true(分页)。
 * 只有显式配成 false 才走全量模式——配置里写错类型/JSON 非法都退回分页,不改变现有页面行为。
 */
export function parseListPaged(pageJson: string | null | undefined): boolean {
  if (!pageJson || !pageJson.trim()) {
    return true
  }
  try {
    const parsed: unknown = JSON.parse(pageJson)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return (parsed as { paged?: unknown }).paged !== false
    }
  } catch {
    // page_json 非法:按分页处理,配置管理页会提示修正
  }
  return true
}

/**
 * 解析 page_json 的多选开关:缺省 false(不渲染勾选框)。
 * 只有显式配成 true 才开启——类型写错/JSON 非法一律按关闭处理,不影响现有页面。
 */
export function parseListSelectable(pageJson: string | null | undefined): boolean {
  if (!pageJson || !pageJson.trim()) {
    return false
  }
  try {
    const parsed: unknown = JSON.parse(pageJson)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return (parsed as { selectable?: unknown }).selectable === true
    }
  } catch {
    // page_json 非法:按关闭处理,配置管理页会提示修正
  }
  return false
}

/**
 * 解析 page_json 的树表配置:tree 缺省 false,childrenField 缺省 children,
 * defaultExpandAll 缺省 true。类型写错/JSON 非法一律按非树表处理,不影响现有页面。
 */
export function parseListTree(pageJson: string | null | undefined): ListTreeConfig {
  const fallback: ListTreeConfig = {
    tree: false,
    childrenField: 'children',
    defaultExpandAll: true,
  }
  if (!pageJson || !pageJson.trim()) {
    return fallback
  }
  try {
    const parsed: unknown = JSON.parse(pageJson)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      const obj = parsed as {
        tree?: unknown
        childrenField?: unknown
        defaultExpandAll?: unknown
      }
      return {
        tree: obj.tree === true,
        childrenField:
          typeof obj.childrenField === 'string' && obj.childrenField.trim()
            ? obj.childrenField.trim()
            : 'children',
        defaultExpandAll: obj.defaultExpandAll !== false,
      }
    }
  } catch {
    // page_json 非法:按非树表处理,配置管理页会提示修正
  }
  return fallback
}

/**
 * 解析 page_json 的查询协议开关:缺省 false(平铺参数)。
 * 只有显式配成 true 才走 conditions——类型写错/JSON 非法一律按关闭处理,
 * 避免后端未接入时把条件静默吞掉。
 */
export function parseListQueryConditions(pageJson: string | null | undefined): boolean {
  if (!pageJson || !pageJson.trim()) {
    return false
  }
  try {
    const parsed: unknown = JSON.parse(pageJson)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return (parsed as { queryConditions?: unknown }).queryConditions === true
    }
  } catch {
    // page_json 非法:按关闭处理,配置管理页会提示修正
  }
  return false
}

/**
 * 解析 page_json 的页面默认排序。两种形状都认,便于旧配置平滑升级:
 *  - 单个对象 {@code {"defaultSort":{"field":"createdAt","order":"desc"}}}(旧)
 *  - 数组 {@code {"defaultSort":[{"field":"status","order":"asc"},{"field":"createdAt","order":"desc"}]}(新)
 *
 * 结构非法的项直接丢弃,全无效返回 null,由后端注解默认序兜底;order 缺省 asc,
 * 与 PageSortSupport「有 sortField、无 sortOrder 时按 asc」的语义一致。
 * 这里不校验字段是否真的可排序——最终由后端白名单决定,配错时取数返回中文 400。
 */
export function parseDefaultSort(
  pageJson: string | null | undefined
): ListDefaultSortConfig[] | null {
  if (!pageJson || !pageJson.trim()) {
    return null
  }
  try {
    const parsed: unknown = JSON.parse(pageJson)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return null
    }
    const rawSort = (parsed as { defaultSort?: unknown }).defaultSort
    const rawItems = Array.isArray(rawSort) ? rawSort : rawSort ? [rawSort] : []
    const sorts: ListDefaultSortConfig[] = []
    const seen = new Set<string>()
    for (const rawItem of rawItems) {
      if (!rawItem || typeof rawItem !== 'object' || Array.isArray(rawItem)) {
        continue
      }
      const raw = rawItem as { field?: unknown; order?: unknown }
      const field = typeof raw.field === 'string' ? raw.field.trim() : ''
      if (!field || seen.has(field)) {
        continue
      }
      seen.add(field)
      // 方向大小写不敏感,与后端 PageSortSupport 一致;手写 "DESC" 不能静默变成 asc
      sorts.push({
        field,
        order:
          typeof raw.order === 'string' && raw.order.trim().toLowerCase() === 'desc'
            ? 'desc'
            : 'asc',
      })
    }
    return sorts.length ? sorts : null
  } catch {
    // page_json 非法:不配默认排序,配置管理页会提示修正
    return null
  }
}

/** 弹窗表单控件类型(与后端 ListConfigServiceImpl.FORM_FIELD_TYPES 对齐) */
export type FormFieldType =
  | 'input'
  | 'password'
  | 'textarea'
  | 'number'
  | 'select'
  | 'dict-select'
  | 'switch'
  | 'checkbox-group'
  | 'radio'
  | 'permission-groups'
  | 'date'
  /** 标签组:回车添加,值以数组提交(对应列表列 type=tags 的数据口径) */
  | 'tags'
  /**
   * 编码清单:文本域录入,值以字符串数组提交;
   * 逗号/中文逗号/分号/换行分隔,自动去空去重(便于批量粘贴权限码一类清单)。
   */
  | 'code-list'
  /**
   * 复合控件:引擎不内置渲染,按 field.control 查表单控件注册表(FormControls/registry.ts),
   * 未命中回落 v-else 的 #field-<name> 具名插槽,由宿主提供控件
   * (如学员学号要用带编号规则建议号的 CodeInput)。
   */
  | 'custom'

/**
 * 表单模式:新增 / 编辑 / 只读 / 业务动作。
 * view 只用于通用详情的字段显隐判断；ConfigurableForm 只消费 create/edit/action。
 */
export type FormMode = 'create' | 'edit' | 'view' | 'action'

/** 弹窗表单中单个字段的配置(结构进配置,联动/复杂渲染走代码钩子/注册表) */
export interface FormFieldConfig {
  /** 表单字段名(与后端 DTO 字段一一对应) */
  field: string
  label: string
  type: FormFieldType
  placeholder?: string
  /** 控件提示/辅助文案 */
  tip?: string
  /** 栅格占位:1=半行(默认),2=整行 */
  gridSpan?: number
  /** 仅这些模式显示(缺省两个模式都显示) */
  showOn?: FormMode[]
  /** 这些模式下禁用(如账号编辑时禁用) */
  disabledOn?: FormMode[]
  /** 静态选项(type=select/radio/checkbox-group) */
  options?: QueryOption[]
  /** 数据源编码(resolveOptionLoader 解析),如 institutions/roles/status 或 sys_data_source 里配置的编码 */
  optionsLoader?: string
  /** type=dict-select 时的字典类型编码 */
  dictType?: string
  /** 是否必填 */
  required?: boolean
  /** 自定义校验规则(轻量,复杂校验走 validate 钩子) */
  rules?: Array<{ required?: boolean; message?: string }>
  /** 默认值(新增模式;下拉/勾选等按控件类型给初始值) */
  defaultValue?: unknown
  maxlength?: number
  min?: number
  max?: number
  clearable?: boolean
  rows?: number
  /** 组件间联动:值变化时通知宿主(如机构变化刷新下级下拉),宿主导入 onChangeHandlers */
  onChange?: string
  /**
   * type=custom 时指定注册表控件 key(FormControls/registry.ts,如 departmentParentTree)。
   * 注册表命中不了时回落宿主 #field-<field> 具名插槽——两级都没有渲染为空。
   */
  control?: string
  /**
   * 联动清空:列出的字段值变化时清空本字段(如换「所属组织」后原上级部门/负责人
   * 不再属于新组织)。在 ConfigurableForm 的 change 流程里统一执行,
   * 零宿主页也能表达「换范围后重选」这类联动,弹窗重开回填不触发。
   */
  clearsOn?: string[]
}

/** 弹窗表单整页配置(与后端 sys_list_config.form_json 对应) */
export interface FormPageConfig {
  resourceCode: string
  labelWidth?: string | number
  /** 标签位置,缺省 right(与 Element Plus 默认一致);单列长表单常用 top */
  labelPosition?: 'top' | 'right' | 'left'
  /** 栅格列数,缺省 2 */
  gridColumns?: number
  fields: FormFieldConfig[]
}

/** 是否在指定模式下显示该字段 */
export function isFieldVisible(field: FormFieldConfig, mode: FormMode): boolean {
  return !field.showOn || field.showOn.includes(mode)
}

/** 是否在指定模式下禁用该字段 */
export function isFieldDisabled(field: FormFieldConfig, mode: FormMode): boolean {
  return Boolean(field.disabledOn?.includes(mode))
}
