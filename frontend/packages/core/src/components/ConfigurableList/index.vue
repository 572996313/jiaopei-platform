<script setup lang="ts">
import { computed, h, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, type MessageHandler } from 'element-plus'
import {
  ArrowDown,
  Download,
  Operation,
  Plus,
  QuestionFilled,
  Refresh,
  Search,
} from '@element-plus/icons-vue'
import DictSelect from '@cornerstone/core/components/DictSelect.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import DisabledActionTip from '@cornerstone/core/components/DisabledActionTip.vue'
import { openContextMenu } from '@cornerstone/core/components/ContextMenu/service'
import type { ContextMenuItem } from '@cornerstone/core/components/ContextMenu/types'
import { requestGet } from '@cornerstone/core/api/request'
import type { PageResult } from '@cornerstone/core/api/common'
import type { ListConfigSummary } from '@cornerstone/core/api/system'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { useTableSort } from '@cornerstone/core/composables/use-table-sort'
import { toMessage } from '@cornerstone/core/utils/error'
import { buildConditions } from '@cornerstone/core/utils/queryConditions'
import {
  ConfigurableCell,
  collectDictTypes,
  resolveOptionLoader,
  type RenderContext,
} from './renderers'
import { resolveColumnAlign } from './columnAlign'
import {
  ACTION_GROUP_DICT_TYPE,
  ACTION_RESERVED_GROUPS,
  defaultGroupLabel,
} from './actionGroups'
import type {
  ActionHandler,
  ListActionConfig,
  ListColumnConfig,
  ListDefaultSortConfig,
  ListPageConfig,
  QueryFieldConfig,
  QueryOption,
} from './types'
import {
  parseDefaultSort,
  parseListPaged,
  parseListQueryConditions,
  parseListSelectable,
  parseListTree,
} from './types'

const props = withDefaults(
  defineProps<{
    /** 列表配置资源编码,对应 sys_list_config.resource_code,如 system-users */
    resourceCode: string
    /** 渲染上下文:宿主页面注入的数据与映射函数(机构名称、下拉选项、业务数据目录等) */
    context?: RenderContext
    /** 代码侧按钮动作注册表:配置里 action 名对应的处理器(label/disabled 支持行级动态) */
    actions?: Record<string, ActionHandler>
    /** 操作列宽,不传时按行按钮 label 自动估算(仅行按钮存在时) */
    actionsWidth?: number
    /**
     * 行唯一键 prop 名,缺省 id。主键不叫 id 的资源(如文件行是 fileId)由宿主显式给,
     * 否则 el-table 的行身份会退化成下标,刷新/高亮时可能错位。
     */
    rowKey?: string
    /** 空态文案(表格无数据时展示),缺省 '暂无数据' */
    emptyText?: string
    /** 面板级说明(如 page_json.description):收进「帮助」弹窗,不再常驻按钮行 */
    note?: string
    /**
     * 是否把本次取数的所有筛选项（含 eq）并入 conditions JSON；区间控件拆成 gte/lte 两条。
     * 不传：读 page_json.queryConditions（缺省 false）；显式传 false：强制关闭，覆盖配置。
     * 只有后端接口接入了 QueryConditionSupport 或实体 @QueryField 注解才能打开，
     * 否则条件会被静默忽略（配了不生效）。关闭时保持原有平铺参数行为。
     */
    queryConditions?: boolean
    /**
     * 宿主强制附加的分页参数(如当前机构 institutionId)。每页都带上,且查询字段不得覆盖同名键。
     * 机构/校区这类范围参数不放 query_json:那属于安全边界,不是可配置的查询条件。
     */
    fixedParams?: Record<string, unknown>
    /**
     * 行能否被勾选(仅 page_json.selectable=true 时生效)。
     * 宿主用它复用单删动作的 visible/disabled,把「内置禁删、已绑定文件、非草稿公告」等
     * 不可删除的行直接禁用勾选框,而不是等批量删除时逐条报错。
     */
    rowSelectable?: (row: Record<string, any>) => boolean
    /**
     * 需要淡底高亮的行主键集合。搜索命中条目等"跨表定位"场景由宿主传入,
     * 引擎只按 rowKey 给行加样式,不参与取数。
     */
    highlightRowKeys?: Array<string | number>
    /**
     * 查询区初始值(键为 query_json 的 modelKey 或 field)。
     * 用于深链接把 ?classId= 这类外部条件种进查询栏;只在首次加载配置时合并,
     * 后续变更由宿主调 applyQuery()。未配置的键忽略。
     */
    initialQuery?: Record<string, unknown>
  }>(),
  {
    actionsWidth: 0,
    emptyText: '暂无数据',
    note: '',
    rowKey: 'id',
    fixedParams: () => ({}),
    initialQuery: () => ({}),
  }
)

const emit = defineEmits<{
  loaded: [
    payload: {
      total: number
      records: Record<string, any>[]
      /** 表尾统计(键为列 prop);接口未返回聚合时为 null */
      aggregates: Record<string, number | string | null> | null
    },
  ]
  /** 当前行变化(单击行/宿主 setCurrentRow 都会触发),供主从页面联动 */
  'current-change': [row: Record<string, any> | null]
}>()

const listConfigStore = useListConfigStore()
const dataSourceStore = useDataSourceStore()
const dictStore = useDictStore()
const auth = useAuthStore()

const config = ref<ListPageConfig | null>(null)
const configError = ref('')

const paged = computed(() => (config.value?.paged ?? true) && config.value?.tree !== true)
/** 树表模式:接口返回嵌套 children,强制全量取数、不渲染分页器/排序 */
const isTree = computed(() => config.value?.tree === true)
/** 是否渲染多选勾选框(page_json.selectable,缺省关闭) */
const selectable = computed(() => config.value?.selectable === true)
/**
 * 查询协议开关:宿主显式传入的 prop 优先(兼容仍有页面内写死的场景),
 * 否则读 page_json.queryConditions。必须在列表自己的配置加载后判断,避免首屏取数抢跑。
 */
const useQueryConditions = computed(
  () => props.queryConditions ?? config.value?.queryConditions ?? false
)

/** 帮助弹窗:把 page_json.description 这类常驻说明收进去 */
const helpVisible = ref(false)
const helpSections = computed(() => (props.note ? [{ title: '页面说明', text: props.note }] : []))
/** 帮助标题取资源名(如「文件管理说明」),配置未加载时退回通用文案 */
const helpTitle = computed(() =>
  props.note && config.value?.resourceName ? `${config.value.resourceName}说明` : '列表说明'
)
const loading = ref(false)
const rows = ref<Record<string, any>[]>([])

/** 列表取数版本号：每次取数后递增，通知单元格收起已展开的敏感明文 */
const revealEpoch = ref(0)
const total = ref(0)
/** 表尾统计结果(键为列 prop);null=本次未请求聚合或接口未返回,不画表尾 */
const aggregates = ref<Record<string, number | string | null> | null>(null)
const page = ref(1)
const pageSize = ref(20)
const queryModel = reactive<Record<string, string | string[] | null>>({})
/** 最近一次真正生效（点过查询/首次加载/宿主 applyQuery）的查询值快照，用于条件 chips 展示 */
const appliedQuery = ref<Record<string, string | string[] | null>>({})
/** 查询面板是否展开更多筛选（自适应展示条数放不下全部字段时才出现展开入口） */
const queryExpanded = ref(false)
/**
 * 查询面板的自适应展示：先量「方案入口 + 查询/重置按钮组」的实际占用，
 * 剩余宽度逐个累加字段宽（label 实测 + 控件定宽），放不下的收进「展开更多筛选」。
 * 控件统一宽度，关键字不再加宽；区间控件要放下两个日期才例外。
 */
const QUERY_CONTROL_WIDTH = 200
const QUERY_RANGE_WIDTH = 320
/** label 与控件的间距 / 字段之间的横向间距 / 取整安全余量，须与样式保持一致 */
const QUERY_LABEL_GAP = 8
const QUERY_FIELDS_GAP = 16
const QUERY_FIT_SLACK = 6
/** 量不到尺寸时的兜底展示条数 */
const QUERY_FALLBACK_COUNT = 4
const queryBodyRef = ref<HTMLElement | null>(null)
const querySchemeRef = ref<HTMLElement | null>(null)
const queryActionsRef = ref<HTMLElement | null>(null)
/** 当前一行能放下的字段数；随面板宽度实时重算 */
const queryVisibleCount = ref(QUERY_FALLBACK_COUNT)
/** 列设置里被隐藏的列 prop；名称列与状态列锁定不可隐藏 */
const hiddenColumns = ref<string[]>([])
const columnPopVisible = ref(false)
const tableRef = ref<{
  clearSort: () => void
  clearSelection?: () => void
  toggleRowSelection?: (row: Record<string, any>, selected?: boolean) => void
  sort?: (prop: string, order: 'ascending' | 'descending') => void
  setCurrentRow?: (row?: Record<string, any>) => void
} | null>(null)
/** 当前勾选行;翻页/查询/刷新时清空,避免删到当前不在屏上的记录 */
const selectedRows = ref<Record<string, any>[]>([])
/** 当前高亮行(主从页面联动用);表格 current-change 时同步,取数换页不清空由宿主决定 */
const currentRow = ref<Record<string, any> | null>(null)
/** Shift 连选的锚点(上一次点中行的 row-key);清空勾选/换页后失效 */
let selectionAnchorKey: unknown = null
/** 表头排序(单列、服务端):空 sortField 表示走接口默认排序 */
const sort = useTableSort({
  onSorted: () => {
    page.value = 1
    void fetchPage()
  },
  clearTableSort: () => tableRef.value?.clearSort(),
})

/** 页面配置的默认排序,可多列,按顺序生效;第一项同时用来画表头箭头 */
const configuredSorts = ref<ListDefaultSortConfig[]>([])
/** 是否由用户点了表头:用户排序是单列临时覆盖,清空后回到配置的基准排序 */
const userSorted = ref(false)

/** 页面配置的默认排序对应的表头箭头;表格在 config 到位后才挂载,挂载即带箭头 */
const tableDefaultSort = computed(() => {
  const field = sort.sortField.value
  if (!field) {
    return undefined
  }
  return {
    prop: field,
    order: sort.sortOrder.value === 'desc' ? 'descending' : 'ascending',
  }
})

/**
 * 应用 page_json.defaultSort:有配置就作为进页面/重置筛选后的基准排序显式下发,
 * 覆盖后端注解/框架默认序;没配置则清空,交给后端默认序。
 *
 * 多列时由 buildQueryParams 发 sorts JSON;表头箭头只能画一列,所以只同步第一项。
 */
function applyConfiguredSort(pageConfig: ListPageConfig | null = config.value) {
  const configured = pageConfig?.defaultSort ?? []
  configuredSorts.value = configured
  userSorted.value = false
  const first = configured[0]
  if (first) {
    sort.setSort(first.field, first.order)
    // 重置筛选等场景表格已挂载:同步表头箭头;同值的 sort-change 会被 onSortChange 吃掉
    tableRef.value?.sort?.(first.field, first.order === 'desc' ? 'descending' : 'ascending')
    return
  }
  sort.resetSort()
}

/** 排序列整列淡底:配置的多列基准排序在未点表头时都要标出来 */
function handleCellClass(payload: { column?: { property?: string } }) {
  if (isTree.value) {
    return ''
  }
  if (userSorted.value) {
    return sort.cellClass(payload)
  }
  const prop = payload.column?.property
  return prop && configuredSorts.value.some((item) => item.field === prop) ? 'col-sorted' : ''
}

/**
 * 表头排序事件:分页与全量数组模式都走服务端排序(sortField/sortOrder 或 sorts 随取数请求下发);
 * 树表行序即层级,不接排序。必须包成函数显式调用——模板里写
 * `@sort-change="isTree ? undefined : sort.onSortChange"` 会被 Vue 编译成 `$event => (三元表达式)`,
 * 只把函数返回出去、不调用,表头点了等于没点。
 */
function handleSortChange(payload: { prop?: string; order?: string | null }) {
  if (isTree.value) {
    return
  }
  const nextField = payload.order ? (payload.prop ?? '') : ''
  const nextOrder = payload.order ? (payload.order === 'descending' ? 'desc' : 'asc') : ''
  // 应用基准排序时 el-table.sort() 会回抛一次同值事件,此时不能当成用户排序
  const matchesBaseline =
    nextField === sort.sortField.value && nextOrder === sort.sortOrder.value
  if (!payload.order) {
    userSorted.value = false
  } else if (!matchesBaseline) {
    userSorted.value = true
  }
  sort.onSortChange(payload)
}

// 竞态守卫:快速切换查询/翻页时丢弃过期响应
let fetchToken = 0

function parseConfig(summary: ListConfigSummary): ListPageConfig {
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
  const tree = parseListTree(summary.pageJson)
  return {
    resourceCode: summary.resourceCode,
    resourceName: summary.resourceName,
    endpoint: summary.endpoint,
    pageSize: summary.pageSize,
    paged: parseListPaged(summary.pageJson),
    tree: tree.tree,
    childrenField: tree.childrenField,
    defaultExpandAll: tree.defaultExpandAll,
    selectable: parseListSelectable(summary.pageJson),
    // 查询协议开关也放在 page_json:列表自己的配置加载完成后再取数,不存在与壳配置的竞态
    queryConditions: parseListQueryConditions(summary.pageJson),
    // 页面默认排序只认 page_json.defaultSort;配了就在进页面时显式下发,
    // 优先级高于后端实体注解的默认序(前端维护的以前端为主)。
    defaultSort: parseDefaultSort(summary.pageJson),
    columns: columns as ListColumnConfig[],
    queryFields: Array.isArray(queryFields) ? (queryFields as QueryFieldConfig[]) : [],
    // undefined = 未配置按钮,回退 #actions 插槽;空数组 = 明确无按钮
    actions: Array.isArray(actions) ? (actions as ListActionConfig[]) : undefined,
  }
}

/** 查询字段的前端输入模型键:配了 modelKey 用它,否则用 field(两者都只在前端取值用) */
function modelKeyOf(field: QueryFieldConfig): string {
  return field.modelKey || field.field
}

/** 配了表尾统计的列(顺序即请求顺序);全量模式接口返回数组,不支持聚合 */
const aggregateColumns = computed<ListColumnConfig[]>(() =>
  paged.value
    ? (config.value?.columns ?? []).filter((column) => Boolean(column.aggregate))
    : []
)

/** 本次响应带回了聚合才画表尾;没请求或接口未接入(不返回 aggregates)时不画 */
const hasAggregates = computed(
  () => aggregates.value !== null && Object.keys(aggregates.value).length > 0
)

/** 统计值格式化:整数原样,小数(如平均值)保留两位;null 显示占位符 */
function formatAggregate(value: number | string | null | undefined): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  const num = Number(value)
  if (!Number.isFinite(num)) {
    return String(value)
  }
  return Number.isInteger(num) ? String(num) : num.toFixed(2)
}

/**
 * el-table 表尾:只为配了 aggregate 的列填值,其余列留空。
 * 值来自后端按当前筛选条件统计的全部记录,不是本页数据累加,所以表尾不随翻页变化。
 */
function summaryMethod({ columns }: { columns: { property?: string }[] }): string[] {
  return columns.map((column) => {
    const prop = column.property
    const config = aggregateColumns.value.find((item) => item.prop === prop)
    if (!prop || !config || !aggregates.value) {
      return ''
    }
    const label = config.aggregate === 'avg' ? '平均' : '合计'
    return `${label} ${formatAggregate(aggregates.value[prop])}`
  })
}

function initQueryModel(pageConfig: ListPageConfig) {
  Object.keys(queryModel).forEach((key) => delete queryModel[key])
  for (const field of pageConfig.queryFields ?? []) {
    if (isRangeField(field)) {
      // 区间控件未选时是空数组；给空串会被 Element Plus 当成非法起始值
      queryModel[modelKeyOf(field)] = null
      continue
    }
    // in 走多选，模型必须是数组；未打开 queryConditions 时按原样平铺，模型仍是字符串
    queryModel[modelKeyOf(field)] =
      useQueryConditions.value && field.operator === 'in' ? [] : (field.defaultValue ?? '')
  }
}

/** 日期/日期时间区间控件：两个值分别作为 field 与 fieldEnd 发出 */
function isRangeField(field?: QueryFieldConfig) {
  return field?.type === 'daterange' || field?.type === 'datetimerange'
}

/**
 * 外部写入的查询值统一收敛成「字符串 / 字符串数组 / 空串」：
 * conditions 组装会对单值做 trim，数字或对象直接写进模型会在取数时抛错。
 */
function normalizeQueryValue(value: unknown): string | string[] | null {
  if (Array.isArray(value)) {
    return value.map((item) => String(item))
  }
  if (value === null || value === undefined) {
    return ''
  }
  return String(value)
}

/** 把外部条件合并进查询模型：只认已配置的字段，未配置的键直接忽略 */
function applyQueryValues(values: Record<string, unknown>) {
  for (const [key, value] of Object.entries(values)) {
    if (key in queryModel) {
      queryModel[key] = normalizeQueryValue(value)
    }
  }
}

/** type=custom 查询控件写值入口（插槽里拿不到 reactive 对象，统一走这个函数） */
function setQueryValue(field: QueryFieldConfig, value: unknown) {
  queryModel[modelKeyOf(field)] = normalizeQueryValue(value)
}

/** 首次加载配置时并入宿主给的深链条件；resetQuery 不重复并入，重置就是全部清空 */
function applyInitialQuery() {
  applyQueryValues(props.initialQuery)
}

async function loadConfig() {
  configError.value = ''
  config.value = null
  rows.value = []
  total.value = 0
  aggregates.value = null
  try {
    const summary = await listConfigStore.getOf(props.resourceCode)
    const parsed = parseConfig(summary)
    config.value = parsed
    pageSize.value = parsed.pageSize && parsed.pageSize > 0 ? parsed.pageSize : 20
    page.value = 1
    applyConfiguredSort(parsed)
    initQueryModel(parsed)
    applyInitialQuery()
    appliedQuery.value = snapshotQueryModel()
    queryExpanded.value = false
    hiddenColumns.value = []
    columnPopVisible.value = false
    // 字段集变了，渲染后按新宽度重算一行能放几个（ResizeObserver 只在尺寸变化时触发）
    void nextTick(recomputeQueryVisibleCount)
    const dictTypes = collectDictTypes(parsed)
    // 工具栏配置了自定义菜单分组时,顺带加载分组字典(list_action_group)——
    // 菜单名缺省回退要用字典条目名,字典没有该键时仍回退 more→更多/键名
    const usesMenuGroups = (parsed.actions ?? []).some((action) => {
      const group = action.group?.trim()
      return (
        action.position !== 'row' &&
        group !== undefined &&
        group !== '' &&
        !ACTION_RESERVED_GROUPS.includes(group)
      )
    })
    if (usesMenuGroups && !dictTypes.includes(ACTION_GROUP_DICT_TYPE)) {
      dictTypes.push(ACTION_GROUP_DICT_TYPE)
    }
    if (dictTypes.length) {
      await dictStore.ensureLoaded(dictTypes)
    }
    // 预加载查询区 optionsLoader 引用的配置化数据源(宿主未注入的编码)
    const loaderCodes = (parsed.queryFields ?? [])
      .map((field) => field.optionsLoader)
      .filter((code): code is string => Boolean(code))
    if (loaderCodes.length) {
      await dataSourceStore.preloadCodes(loaderCodes)
    }
    await fetchPage()
  } catch (error) {
    configError.value = toMessage(error, '列表配置加载失败')
  }
}

function buildQueryParams(): Record<string, unknown> {
  // 宿主固定参数先铺底:机构/校区这类范围是安全边界,查询字段一律不得覆盖同名键
  const params: Record<string, unknown> = { ...props.fixedParams }
  // 排序协议分页与全量数组共用:非树表都下发 sortField/sortOrder 或 sorts,由后端按白名单排序;
  // 树表行序即层级,不带排序参数。
  if (!isTree.value) {
    // 单列仍用 sortField/sortOrder(兼容存量接口);多列才发 sorts JSON。
    // 用户点表头时是单列临时覆盖;未点表头时下发页面配置的基准排序。
    const activeField = sort.sortField.value
    if (userSorted.value && activeField) {
      params.sortField = activeField
      params.sortOrder = sort.sortOrder.value
    } else if (configuredSorts.value.length === 1) {
      params.sortField = configuredSorts.value[0].field
      params.sortOrder = configuredSorts.value[0].order
    } else if (configuredSorts.value.length > 1) {
      params.sorts = JSON.stringify(configuredSorts.value)
    }
  }
  // 分页参数与表尾统计只属于分页接口:全量数组接口直接返回数组,不认识 page/pageSize/aggregates
  if (paged.value) {
    params.page = page.value
    params.pageSize = pageSize.value
    // 表尾统计:只挑配了 aggregate 的列,按后端协议发 JSON 数组字符串。
    // 统计由后端按同一筛选条件对全部记录另算一条聚合 SQL,与当前页无关。
    const aggregateItems = aggregateColumns.value.map((column) => ({
      field: column.prop,
      op: column.aggregate,
    }))
    if (aggregateItems.length) {
      params.aggregates = JSON.stringify(aggregateItems)
    }
  }
  // 打开 queryConditions 后，本次取数的所有筛选项（含 eq）统一并入 conditions JSON：
  // 后端接入注解化查询后只认这一套协议，eq 再走平铺参数会静默失效。
  // 未打开的页面保持原有平铺参数行为，向后兼容。
  const useConditions = useQueryConditions.value
  const conditionEntries: Parameters<typeof buildConditions>[0] = []
  const fields = config.value?.queryFields ?? []
  for (const [key, value] of Object.entries(queryModel)) {
    const field = fields.find((item) => modelKeyOf(item) === key)
    if (field && key in props.fixedParams) {
      // 查询字段撞上固定参数名:丢弃,不放宽也不覆盖范围
      continue
    }
    // 区间条件：conditions 模式下拆成同一字段的 gte/lte 两条；旧模式下仍用 field/fieldEnd 平铺
    if (isRangeField(field)) {
      if (field && Array.isArray(value) && value[0] && value[1]) {
        if (useConditions) {
          conditionEntries.push({ field: field.field, op: 'gte', value: String(value[0]) })
          conditionEntries.push({ field: field.field, op: 'lte', value: String(value[1]) })
        } else {
          params[field.field] = value[0]
          if (field.fieldEnd) {
            params[field.fieldEnd] = value[1]
          }
        }
      }
      continue
    }
    // 发给后端的列名始终是 field,modelKey 只用于前端取值
    const backendField = field?.field ?? key
    // keyword 是多个字段的 OR 匹配组,不并入 conditions(conditions 是 AND);
    // 始终平铺发 keyword,配置了候选字段子集时再带 keywordFields。
    if (backendField === 'keyword') {
      const flatKeyword = Array.isArray(value) ? value.join(',') : value
      if (flatKeyword !== '' && flatKeyword !== null && flatKeyword !== undefined) {
        params.keyword = flatKeyword
        if (field?.keywordFields?.length) {
          params.keywordFields = JSON.stringify(field.keywordFields)
        }
      }
      continue
    }
    if (useConditions) {
      // 选项级操作符(如「手工新增」→ isNull)优先于字段级 operator，再缺省 eq
      const optionOp =
        typeof value === 'string'
          ? field?.options?.find((option) => option.value === value)?.op
          : undefined
      conditionEntries.push({
        field: backendField,
        op: optionOp ?? field?.operator ?? 'eq',
        value: Array.isArray(value) ? undefined : value,
        values: Array.isArray(value) ? value : undefined,
      })
      continue
    }
    const flat = Array.isArray(value) ? value.join(',') : value
    if (flat !== '' && flat !== null && flat !== undefined) {
      params[backendField] = flat
    }
  }
  const conditions = buildConditions(conditionEntries)
  if (conditions) {
    params.conditions = conditions
  }
  return params
}

/** 勾选变化:交给工具栏动作(如批量删除)读取当前选中行 */
function handleSelectionChange(selection: Record<string, any>[]) {
  selectedRows.value = selection
}

/**
 * 整行点击要忽略的元素:行内按钮/下拉/复制等有自身语义,
 * 操作列(含业务注入的 row-extra)整体不参与勾选,避免点「更多」也把行选上。
 */
const ROW_CLICK_IGNORE_SELECTOR =
  'input, textarea, select, label, button, a, .el-checkbox, .el-radio, .el-switch, .el-dropdown, .el-link, .system-operation-group, .el-table__expand-icon, [role="button"]'

/** 行身份键值:勾选、撤销、连选都按 row-key 比较,不依赖对象引用 */
function rowKeyOf(row: Record<string, any>) {
  return row?.[props.rowKey]
}

/** 当前行是否已勾选 */
function isRowSelected(row: Record<string, any>) {
  return selectedRows.value.some((item) => rowKeyOf(item) === rowKeyOf(row))
}

/**
 * 数据格点击 = 只选这一行(替换现有勾选):单行编辑/启停/删除不用再瞄准复选框。
 * 原来选了多行被替换掉时给一次撤销,防止点歪后要重新勾一遍。
 * 再点已唯一选中的这一行保持不动,取消勾选走复选框或「清空」。
 */
function selectOnly(row: Record<string, any>) {
  const previous = selectedRows.value.slice()
  if (previous.length === 1 && isRowSelected(row)) {
    selectionAnchorKey = rowKeyOf(row)
    return
  }
  clearSelection()
  tableRef.value?.toggleRowSelection?.(row, true)
  selectionAnchorKey = rowKeyOf(row)
  if (previous.length > 1 && !isTree.value) {
    showReplaceUndo(previous)
  }
}

/** 撤销"只选这一行":恢复替换前的勾选(只恢复仍在当前页且仍可勾选的行) */
function restoreSelection(snapshot: Record<string, any>[]) {
  const available = snapshot
    .map((old) => rows.value.find((row) => rowKeyOf(row) === rowKeyOf(old)))
    .filter((row): row is Record<string, any> => Boolean(row))
    .filter((row) => !props.rowSelectable || props.rowSelectable(row))
  if (!available.length) {
    ElMessage.info('原勾选的记录已不在当前页')
    return
  }
  clearSelection()
  for (const row of available) {
    tableRef.value?.toggleRowSelection?.(row, true)
  }
}

/** 多选被单击替换时给一条可撤销的提示(只关本条,不波及页面其它提示) */
function showReplaceUndo(previous: Record<string, any>[]) {
  let instance: MessageHandler | null = null
  const undo = () => {
    instance?.close()
    restoreSelection(previous)
  }
  instance = ElMessage({
    duration: 6000,
    showClose: true,
    message: h('span', { style: 'display:inline-flex;align-items:center;gap:8px' }, [
      h('span', `已只选中这一行，原 ${previous.length} 行勾选已取消`),
      h(
        'a',
        {
          role: 'button',
          tabindex: 0,
          style: 'color:var(--el-color-primary);cursor:pointer',
          onClick: undo,
          onKeydown: (event: KeyboardEvent) => {
            if (event.key === 'Enter' || event.key === ' ') {
              event.preventDefault()
              undo()
            }
          },
        },
        '撤销'
      ),
    ]),
  })
}

/**
 * Shift 连选:从锚点到当前行「整段替换」勾选(不是追加),区间内不可勾选的行跳过。
 * 两端行必须可勾选:不可勾的行点过来时已在调用方被挡下。
 */
function selectRangeTo(row: Record<string, any>) {
  // 树表的 tbody 行数与顶层 rows 不一致,不能按下标连选;退化成只选当前行
  if (isTree.value) {
    selectOnly(row)
    return
  }
  const start = rows.value.findIndex((item) => rowKeyOf(item) === selectionAnchorKey)
  const end = rows.value.findIndex((item) => rowKeyOf(item) === rowKeyOf(row))
  if (start < 0 || end < 0) {
    selectOnly(row)
    return
  }
  const [from, to] = start <= end ? [start, end] : [end, start]
  clearSelection()
  for (const item of rows.value.slice(from, to + 1)) {
    if (!props.rowSelectable || props.rowSelectable(item)) {
      tableRef.value?.toggleRowSelection?.(item, true)
    }
  }
  // 锚点保持不动,连续 Shift 点击可以继续扩/缩选同一段
  selectionAnchorKey = rowKeyOf(rows.value[start])
}

/**
 * 从单元格反查当前页的行对象。
 * 前提:当前表没有展开行与树形数据,tbody 的 tr 下标与 rows 一一对应;
 * 以后若给本组件加展开列/树表,这个映射要改用表格自身的行查找。
 */
function rowFromCell(cell: Element) {
  const tr = cell.closest('tr')
  const index = tr ? [...(tr.parentElement?.children ?? [])].indexOf(tr) : -1
  return index >= 0 ? rows.value[index] : undefined
}

/**
 * 勾选列整格(44px × 整行高)都是复选框的点击区:客户手快时很难瞄准 14px 的方框。
 * 复选框本体在 Element Plus 内部会 stopPropagation,所以统一在根节点捕获阶段处理:
 *   - 点方框:增删交给 el-checkbox,这里只记连选锚点;
 *   - 点格内空白:按复选框语义增删(不再走行点击的单选替换),并拦掉行点击;
 *   - Shift:从锚点整段连选,同时拦掉方框自身的本次增删。
 */
function handleSelectionCellCapture(event: MouseEvent) {
  if (!selectable.value || event.detail > 1) {
    return
  }
  // 树表的行对象不在顶层 rows 里,rowFromCell 的下标映射会选错行;
  // 树表只保留复选框本体的原生行为,整格点击/Shift 连选不启用
  if (isTree.value) {
    return
  }
  const target = event.target as HTMLElement | null
  const cell = target?.closest?.('td')
  if (!cell?.classList.contains('el-table-column--selection')) {
    return
  }
  const row = rowFromCell(cell)
  if (!row || (props.rowSelectable && !props.rowSelectable(row))) {
    return
  }
  if (event.shiftKey) {
    // 连选会整段替换勾选,方框自身的本次增删要拦掉,否则会少/多一行
    event.preventDefault()
    event.stopPropagation()
    selectRangeTo(row)
    return
  }
  // 点方框本体:增删由 el-checkbox 完成,只记锚点
  if (target?.closest?.('input, .el-checkbox')) {
    selectionAnchorKey = rowKeyOf(row)
    return
  }
  // 点格内空白:整格当成复选框点,增删这一行(多选语义),不触发行点击
  event.preventDefault()
  event.stopPropagation()
  tableRef.value?.toggleRowSelection?.(row, !isRowSelected(row))
  selectionAnchorKey = rowKeyOf(row)
}

/**
 * 数据格点击 = 只选这一行(替换现有勾选);Shift = 从锚点连选。
 * 复选框的增删由 el-checkbox 自己处理(见 handleSelectionCheckboxCapture),
 * 行内按钮/下拉/复制/操作列一律不参与勾选。
 */
function handleRowClick(
  row: Record<string, any>,
  _column: { type?: string } | undefined,
  event: MouseEvent
) {
  if (!selectable.value) {
    return
  }
  // 拖选单元格文本(mouseup 后补发 click)是想复制,不能顺手改掉勾选
  if (window.getSelection()?.toString()) {
    return
  }
  const target = event.target as HTMLElement | null
  if (target?.closest?.(ROW_CLICK_IGNORE_SELECTOR)) {
    return
  }
  if (props.rowSelectable && !props.rowSelectable(row)) {
    return
  }
  // 双击的第二次 click 不再处理,避免双击文本时连选两次
  if (event.detail > 1) {
    return
  }
  if (event.shiftKey) {
    selectRangeTo(row)
    return
  }
  selectOnly(row)
}

/** 命中高亮的行主键集合:统一转字符串,避免雪花 ID 数字/字符串形态不一致 */
const highlightKeySet = computed(
  () => new Set((props.highlightRowKeys ?? []).map((key) => String(key)))
)

/** 不可勾选的行不给手型光标,免得点了没反应像坏了;命中行叠加淡底样式 */
function rowClassName({ row }: { row: Record<string, any> }) {
  const classes: string[] = []
  if (selectable.value && props.rowSelectable && !props.rowSelectable(row)) {
    classes.push('configurable-list-row-static')
  }
  if (highlightKeySet.value.has(String(row[props.rowKey]))) {
    classes.push('configurable-list-row-highlight')
  }
  return classes.join(' ')
}

/** 当前行变化:表格单击与宿主 setCurrentRow 都转发给宿主,主从页面据此联动 */
function handleCurrentChange(row: Record<string, any> | null) {
  currentRow.value = row
  emit('current-change', row)
}

/** 清空勾选:翻页/查询/刷新、点「清空」与批量操作完成后调用 */
function clearSelection() {
  selectedRows.value = []
  selectionAnchorKey = null
  tableRef.value?.clearSelection?.()
}

/** 单元格渲染上下文：宿主上下文 + 列表级敏感字段查看明文所需信息 */
const cellContext = computed<RenderContext>(() => ({
  ...props.context,
  resourceCode: props.resourceCode,
  revealParams: props.fixedParams,
  rowKey: props.rowKey,
  revealEpoch: revealEpoch.value,
}))

async function fetchPage() {
  const current = config.value
  if (!current) {
    return
  }
  // 新的一次取数(翻页/查询/刷新/删除后 reload)可能整页换行,旧勾选必须作废
  clearSelection()
  const token = ++fetchToken
  loading.value = true
  try {
    // 全量模式接口直接返回数组,分页模式返回 PageResult;两种响应都在这里归一
    const result = await requestGet<PageResult<Record<string, any>> | Record<string, any>[]>(
      current.endpoint,
      buildQueryParams(),
      // 旧版列表接口多个资源可能共用同一 endpoint（如后台账号/小程序账号），
      // 带上资源编码让后端按当前列表配置决定敏感字段展示方式
      { 'X-List-Resource-Code': props.resourceCode }
    )
    if (token !== fetchToken) {
      return
    }
    if (Array.isArray(result)) {
      const flatRows = result as Record<string, any>[]
      rows.value = isTree.value ? normalizeTreeRows(flatRows, current.childrenField) : flatRows
      total.value = flatRows.length
      aggregates.value = null
    } else {
      rows.value = result.records || []
      total.value = result.total || 0
      aggregates.value = result.aggregates ?? null
    }
    revealEpoch.value += 1
    emit('loaded', { total: total.value, records: rows.value, aggregates: aggregates.value })
  } catch (error) {
    if (token !== fetchToken) {
      return
    }
    rows.value = []
    total.value = 0
    aggregates.value = null
    configError.value = toMessage(error, '列表数据加载失败')
  } finally {
    if (token === fetchToken) {
      loading.value = false
    }
  }
}

function search() {
  appliedQuery.value = snapshotQueryModel()
  page.value = 1
  void fetchPage()
}

/**
 * 树表行归一：接口返回嵌套 children 的（部门管理等旧树表端点）原样使用；
 * 返回平铺行的（通用列表 /list 端点，行带 id/parentId）按父子引用挂成嵌套结构。
 * 父节点不在集合内的行（关键字按行过滤掉祖先时）提升为根，保证搜索结果不丢行；
 * 行的相对顺序保持后端排序不变（defaultSorts 排好序再组树，各层内顺序一致）。
 * id/parentId 统一转字符串配对，兼容大小写混传的雪花/种子 id。
 */
function normalizeTreeRows(
  rows: Record<string, any>[],
  childrenField?: string
): Record<string, any>[] {
  if (!rows.length) {
    return rows
  }
  const childrenKey = childrenField || 'children'
  if (rows.some((row) => row && Array.isArray(row[childrenKey]))) {
    return rows
  }
  const nodes = new Map<string, Record<string, any>>()
  for (const row of rows) {
    row[childrenKey] = []
    nodes.set(String(row.id), row)
  }
  const roots: Record<string, any>[] = []
  for (const row of rows) {
    const parent = row.parentId == null ? undefined : nodes.get(String(row.parentId))
    if (!parent || parent === row) {
      roots.push(row)
    } else {
      parent[childrenKey].push(row)
    }
  }
  return roots
}

function resetQuery() {
  if (!config.value) {
    return
  }
  initQueryModel(config.value)
  appliedQuery.value = snapshotQueryModel()
  // 重置回到页面的基准排序(配置里有 defaultSort 就用它,否则清空走后端默认序)
  applyConfiguredSort(config.value)
  page.value = 1
  void fetchPage()
}

function onSizeChange() {
  page.value = 1
  void fetchPage()
}

function onPageChange() {
  void fetchPage()
}

function optionsFor(field: QueryFieldConfig): QueryOption[] {
  if (field.options?.length) {
    return field.options
  }
  if (field.optionsLoader) {
    return resolveOptionLoader(field.optionsLoader, props.context)
  }
  return []
}

/** DictSelect 只认 string|null，把查询模型里的字符串取出来（多选分支不经过它） */
function dictQueryValue(field: QueryFieldConfig): string {
  const value = queryModel[modelKeyOf(field)]
  return typeof value === 'string' ? value : ''
}

/** 当前查询模型的浅拷贝（数组也复制一份），用于 chips 展示最近一次生效的条件 */
function snapshotQueryModel(): Record<string, string | string[] | null> {
  const snapshot: Record<string, string | string[] | null> = {}
  for (const [key, value] of Object.entries(queryModel)) {
    snapshot[key] = Array.isArray(value) ? [...value] : value
  }
  return snapshot
}

/** keyword 条件带搜索图标（宽度已与其他控件统一，不再加宽） */
function isKeywordField(field: QueryFieldConfig): boolean {
  return field.field === 'keyword' || modelKeyOf(field) === 'keyword'
}

/** 查询字段是否折叠隐藏：超出「当前宽度能放下的条数」且用户未点展开 */
function isQueryFieldCollapsed(index: number): boolean {
  return index >= queryVisibleCount.value && !queryExpanded.value
}

const queryHasMore = computed(
  () => (config.value?.queryFields?.length ?? 0) > queryVisibleCount.value
)
const queryExtraCount = computed(() =>
  Math.max((config.value?.queryFields?.length ?? 0) - queryVisibleCount.value, 0)
)

let labelFontCache = ''
/** 用 canvas 量 label 文本宽（与样式同字号），字段宽 = label + 间距 + 控件定宽 */
function measureLabelWidth(text: string): number {
  const ctx = document.createElement('canvas').getContext('2d')
  if (!ctx) {
    return text.length * 13
  }
  if (!labelFontCache) {
    const label = queryBodyRef.value?.querySelector('.configurable-list-q-label')
    labelFontCache = label ? getComputedStyle(label).font : ''
  }
  ctx.font = labelFontCache || '13px sans-serif'
  return ctx.measureText(text).width
}

function queryFieldWidth(field: QueryFieldConfig): number {
  const control = isRangeField(field) ? QUERY_RANGE_WIDTH : QUERY_CONTROL_WIDTH
  return Math.ceil(measureLabelWidth(field.label)) + QUERY_LABEL_GAP + control
}

/** 量「方案入口 + 按钮组(含展开入口)」实占，剩余宽度逐个累加字段宽，得出本行能放几个 */
function recomputeQueryVisibleCount() {
  const body = queryBodyRef.value
  const scheme = querySchemeRef.value
  const actions = queryActionsRef.value
  const fields = config.value?.queryFields ?? []
  if (!body || !scheme || !actions || fields.length === 0) {
    return
  }
  // 字段区可用宽 = 一行总宽 - 按钮组实宽 - 与按钮组的间距(12)；再扣方案入口及其右间距(4)
  const fieldsAreaWidth = body.clientWidth - actions.offsetWidth - 12
  let remaining = fieldsAreaWidth - scheme.offsetWidth - 4 - QUERY_FIT_SLACK
  let count = 0
  for (const field of fields) {
    const cost = queryFieldWidth(field) + (count > 0 ? QUERY_FIELDS_GAP : 0)
    if (count > 0 && remaining - cost < 0) {
      break
    }
    remaining -= cost
    count += 1
  }
  queryVisibleCount.value = Math.max(count, 1)
}

/** 面板宽度变化（窗口/侧栏/分栏拖动）时实时重算展示条数 */
let queryResizeObserver: ResizeObserver | null = null
watch(queryBodyRef, (el) => {
  queryResizeObserver?.disconnect()
  queryResizeObserver = null
  if (!el || typeof ResizeObserver === 'undefined') {
    return
  }
  queryResizeObserver = new ResizeObserver(() => recomputeQueryVisibleCount())
  queryResizeObserver.observe(el)
  recomputeQueryVisibleCount()
})

/** 展开/收起后展开入口文字宽度变化，按钮组实占随之变化，再算一次 */
function toggleQueryExpanded() {
  queryExpanded.value = !queryExpanded.value
  void nextTick(recomputeQueryVisibleCount)
}

/** 展开更多筛选（N） */

/** 查询值展示文案：下拉/字典把值翻译成选项名，其余原样 */
function optionLabelOf(field: QueryFieldConfig, value: string): string {
  if (field.type === 'dict-select') {
    const hit = dictStore
      .optionsOf(field.dictType || '')
      .find((item) => item.itemValue === value)
    return hit?.itemName ?? value
  }
  const hit = optionsFor(field).find((option) => option.value === value)
  return hit?.label ?? value
}

interface AppliedQueryChip {
  key: string
  label: string
  value: string
}

/** 已生效查询条件 chips：只展示真正参与本次取数的非空条件 */
const appliedChips = computed<AppliedQueryChip[]>(() => {
  const chips: AppliedQueryChip[] = []
  for (const field of config.value?.queryFields ?? []) {
    const key = modelKeyOf(field)
    const value = appliedQuery.value[key]
    if (isRangeField(field)) {
      if (Array.isArray(value) && value[0] && value[1]) {
        chips.push({ key, label: field.label, value: `${value[0]} ~ ${value[1]}` })
      }
      continue
    }
    if (Array.isArray(value)) {
      if (value.length) {
        chips.push({
          key,
          label: field.label,
          value: value.map((item) => optionLabelOf(field, String(item))).join('、'),
        })
      }
      continue
    }
    if (typeof value === 'string' && value.trim()) {
      const display =
        field.type === 'select' || field.type === 'dict-select'
          ? optionLabelOf(field, value)
          : value
      chips.push({ key, label: field.label, value: display })
    }
  }
  return chips
})

const hasActiveQuery = computed(() => appliedChips.value.length > 0)

/** 移除单个已生效条件：清掉对应模型值后重新查询，chips 同步刷新 */
function removeQueryChip(key: string) {
  const field = (config.value?.queryFields ?? []).find((item) => modelKeyOf(item) === key)
  if (!field) {
    return
  }
  if (isRangeField(field)) {
    queryModel[key] = null
  } else if (Array.isArray(queryModel[key])) {
    queryModel[key] = []
  } else {
    queryModel[key] = ''
  }
  search()
}

/** 查询方案入口：后端自定义方案尚未接入，先保留交互入口与规划提示 */
function onSchemeCommand(command: string) {
  if (command === '默认方案') {
    return
  }
  ElMessage.info(`「${command}」功能规划中，敬请期待`)
}

/* ===== 列设置与数据对齐 ===== */

/** 按当前隐藏配置过滤后的可见列；列设置只影响本页展示，不改配置 */
const visibleColumns = computed<ListColumnConfig[]>(() => {
  const columns = config.value?.columns ?? []
  if (!hiddenColumns.value.length) {
    return columns
  }
  return columns.filter((column) => !hiddenColumns.value.includes(column.prop))
})

/** 首列（名称列）在表格里略加粗，读行时先看到「这行是谁」 */
const firstVisibleColumnProp = computed(() => visibleColumns.value[0]?.prop)

/** 锁定列：首列与状态列不可隐藏，保证至少留下识别行与状态 */
function isColumnLocked(column: ListColumnConfig): boolean {
  const first = config.value?.columns?.[0]
  return first?.prop === column.prop || column.prop === 'status'
}

function isColumnHidden(prop: string): boolean {
  return hiddenColumns.value.includes(prop)
}

function setColumnVisible(prop: string, visible: boolean) {
  const column = config.value?.columns?.find((item) => item.prop === prop)
  if (column && isColumnLocked(column) && !visible) {
    return
  }
  if (visible) {
    hiddenColumns.value = hiddenColumns.value.filter((item) => item !== prop)
  } else if (!hiddenColumns.value.includes(prop)) {
    hiddenColumns.value = [...hiddenColumns.value, prop]
  }
}

/* ===== 按钮配置化渲染 ===== */

/** 配置了按钮(即使空数组)即进入配置模式,忽略 #actions 插槽 */
const hasActionsConfig = computed(() => config.value?.actions !== undefined)

/**
 * 按功能键过滤后的按钮配置;未配置视为公开。
 * featureKey 是唯一口径(auth.hasFeature),没配功能键的按钮对所有人可见。
 */
const actionConfigs = computed<ListActionConfig[]>(() => {
  const configured = config.value?.actions ?? []
  return configured.filter((action) => {
    if (!action.featureKey) {
      return true
    }
    return auth.hasFeature(action.featureKey)
  })
})

/**
 * 工具栏按钮:权限过滤之后再按 handler.toolbarVisible 过滤。
 * 不能复用行级 actionVisible(action, undefined)——行谓词(如公告草稿可编辑)读行状态,
 * 传入 undefined 会把工具栏按钮全部藏掉。工具栏只看自己的 toolbarVisible。
 */
const toolbarActions = computed(() =>
  actionConfigs.value.filter(
    (action) =>
      action.position === 'toolbar' && (props.actions?.[action.action]?.toolbarVisible?.() ?? true)
  )
)
const rowActions = computed(() => actionConfigs.value.filter((action) => action.position === 'row'))

/** 工具栏分区：缺省 inline；primary 单独主操作；其余任意键为下拉菜单分组 */
function toolbarGroupOf(action: ListActionConfig): string {
  return action.group?.trim() || 'inline'
}

const toolbarPrimaryActions = computed(() =>
  toolbarActions.value.filter((action) => toolbarGroupOf(action) === 'primary')
)
const toolbarInlineActions = computed(() =>
  toolbarActions.value.filter((action) => toolbarGroupOf(action) === 'inline')
)

interface ToolbarMenuGroup {
  key: string
  label: string
  actions: ListActionConfig[]
}

/** 自定义菜单分组：按首次出现顺序排；菜单名 = 按钮显式 groupLabel > 字典条目名 > more→更多 > 键名 */
const toolbarMenuGroups = computed<ToolbarMenuGroup[]>(() => {
  const groupDictLabels: Record<string, string> = Object.fromEntries(
    dictStore.optionsOf(ACTION_GROUP_DICT_TYPE).map((item) => [item.itemValue, item.itemName])
  )
  const groups: ToolbarMenuGroup[] = []
  for (const action of toolbarActions.value) {
    const key = toolbarGroupOf(action)
    if (ACTION_RESERVED_GROUPS.includes(key)) {
      continue
    }
    let group = groups.find((item) => item.key === key)
    if (!group) {
      group = { key, label: defaultGroupLabel(key, groupDictLabels), actions: [] }
      groups.push(group)
    }
    group.actions.push(action)
    const label = action.groupLabel?.trim()
    if (label) {
      group.label = label
    }
  }
  return groups
})

/** 自定义菜单项 command 分发：兼容带 toolbarMenu 子项的动作（action::subKey） */
function fireToolbarMenuCommand(group: ToolbarMenuGroup, command: string) {
  const separator = command.indexOf('::')
  const actionName = separator >= 0 ? command.slice(0, separator) : command
  const subCommand = separator >= 0 ? command.slice(separator + 2) : undefined
  const action = group.actions.find((item) => item.action === actionName)
  if (action) {
    fireAction(action, undefined, subCommand)
  }
}

/** 行级显隐:handler.visible 返回 false 时该行不渲染这个按钮(缺省显示) */
function actionVisible(action: ListActionConfig, row?: Record<string, any>) {
  const handler = props.actions?.[action.action]
  return handler?.visible?.(row) ?? true
}

/** 当前行实际要渲染的行内按钮(权限过滤之后再按行状态过滤) */
function rowActionsFor(row?: Record<string, any>): ListActionConfig[] {
  return rowActions.value.filter((action) => actionVisible(action, row))
}

/** 行内最多直接平铺 3 个按钮,多余的收进「更多」下拉,保证不换行 */
const MAX_INLINE_ROW_ACTIONS = 3
/** 每行按自身可见动作切分:状态不同、可见按钮数也不同(如草稿 4 个、已发布 2 个) */
function inlineActionsFor(row?: Record<string, any>): ListActionConfig[] {
  return rowActionsFor(row).slice(0, MAX_INLINE_ROW_ACTIONS)
}
function overflowActionsFor(row?: Record<string, any>): ListActionConfig[] {
  return rowActionsFor(row).slice(MAX_INLINE_ROW_ACTIONS)
}

/** 配置模式且未显式传宽时,按行按钮文案估算操作列宽(中文约 14px/字 + 内边距余量) */
const actionColumnWidth = computed(() => {
  if (props.actionsWidth) {
    return props.actionsWidth
  }
  if (!hasActionsConfig.value || rowActions.value.length === 0) {
    return undefined
  }
  // 按最宽的一行估算:平铺 3 个 + 可能出现的「更多」
  const inline = rowActions.value.slice(0, MAX_INLINE_ROW_ACTIONS)
  const contentWidth = inline.reduce((sum, action) => sum + action.label.length * 14 + 40, 0)
  const moreWidth = rowActions.value.length > MAX_INLINE_ROW_ACTIONS ? '更多'.length * 14 + 56 : 0
  return Math.round(contentWidth + moreWidth + 24)
})

/** primary 独立按钮：primary 实心蓝 / danger 实心红 / text 文字，其余白底描边 */
function toolbarPrimaryButtonType(action: ListActionConfig): 'primary' | 'default' | 'danger' {
  if (action.buttonType === 'primary' || action.buttonType === 'danger') {
    return action.buttonType
  }
  return 'default'
}

/** inline 连体组：danger 走危险幽灵样式（白底红字、悬停红底），其余按普通/主色描边 */
function toolbarInlineButtonType(action: ListActionConfig): 'primary' | 'default' {
  return action.buttonType === 'primary' ? 'primary' : 'default'
}

function toolbarIsTextButton(action: ListActionConfig): boolean {
  return action.buttonType === 'text'
}

function toolbarIsDangerGhost(action: ListActionConfig): boolean {
  return action.buttonType === 'danger'
}

/** primary 分区的主操作自动带图标：新增配加号、下载/导出配下载箭头 */
function toolbarPrimaryIcon(action: ListActionConfig) {
  if (toolbarGroupOf(action) !== 'primary') {
    return undefined
  }
  if (action.actionType === 'create') {
    return Plus
  }
  if (action.actionType === 'download') {
    return Download
  }
  return undefined
}


/** row 缺省 text 样式;el-button text 模式只有 primary/默认/danger 语义,归一到这些 */
function rowButtonType(action: ListActionConfig): 'primary' | 'default' | 'danger' | undefined {
  if (action.buttonType === 'danger') {
    return 'danger'
  }
  if (action.buttonType === 'primary') {
    return 'primary'
  }
  return undefined
}

function actionLabel(action: ListActionConfig, row?: Record<string, any>) {
  const handler = props.actions?.[action.action]
  const dynamic = handler?.label?.(row)
  return dynamic ?? action.label
}

function actionDisabled(action: ListActionConfig, row?: Record<string, any>) {
  const handler = props.actions?.[action.action]
  return handler?.disabled?.(row) ?? false
}

/** 按钮禁用原因;无原因返回空串,不渲染 tooltip */
function actionDisabledTip(action: ListActionConfig, row?: Record<string, any>) {
  const handler = props.actions?.[action.action]
  return handler?.disabledTip?.(row) ?? ''
}

/** 工具栏置灰:在渲染期读取 selectedRows,勾选变化会自然触发重渲染 */
function toolbarDisabledOf(action: ListActionConfig) {
  return props.actions?.[action.action]?.toolbarDisabled?.(selectedRows.value) ?? false
}

/** 工具栏禁用原因;无原因返回空串,不渲染 tooltip */
function toolbarDisabledTipOf(action: ListActionConfig) {
  return props.actions?.[action.action]?.toolbarDisabledTip?.(selectedRows.value) ?? ''
}

/** 工具栏下拉项;非空的按钮渲染成「启用/停用」这类下拉 */
function toolbarMenuItemsOf(action: ListActionConfig) {
  return props.actions?.[action.action]?.toolbarMenu?.() ?? []
}

function fireAction(action: ListActionConfig, row?: Record<string, any>, command?: string) {
  const handler = props.actions?.[action.action]
  if (!handler) {
    console.warn(`[ConfigurableList] 按钮动作 "${action.action}" 未在宿主 actions 注册表中找到`)
    return
  }
  // 工具栏没有行:把当前勾选行作为第二参传下去;行内点击仍传 row。
  // 第四个参数是运行上下文,让自定义动作不持有页面 ref 也能刷新/清空勾选。
  // 用 then 包一层,handler 同步抛错也能落到 catch。
  void Promise.resolve()
    .then(() =>
      handler.handler(row, row ? undefined : selectedRows.value, command, {
        reload: () => fetchPage(),
        clearSelection,
        getSelectedRows: () => selectedRows.value,
      })
    )
    .catch((error) => {
      console.error(`[ConfigurableList] 按钮动作 "${action.action}" 执行失败`, error)
    })
}

/** 「更多」下拉 command 分发:按动作名找回配置再触发 */
function fireActionByName(name: string, row?: Record<string, any>) {
  const action = rowActions.value.find((item) => item.action === name)
  if (action) {
    fireAction(action, row)
  }
}

/** 危险动作(删除/下线一类)在右键菜单里标红,并在第一组危险项前断一道线 */
function isDangerRowAction(action: ListActionConfig): boolean {
  return action.buttonType === 'danger' || action.actionType === 'delete'
}

/**
 * 行右键菜单:镜像操作列的动作全集(featureKey、行谓词同一套口径),只是不受
 * 「最多平铺 3 个」的宽度约束——右键没有宽度压力,折叠进「更多」的动作在这里全铺开。
 * 右键是瞬时意图,不改勾选与 current-row;行上没有可见动作时放行原生菜单。
 */
function handleRowContextMenu(row: Record<string, any>, _column: unknown, event: MouseEvent) {
  const actions = rowActionsFor(row)
  if (!actions.length) {
    return
  }
  let dangerStarted = false
  openContextMenu({
    event,
    items: actions.map((action): ContextMenuItem => {
      const danger = isDangerRowAction(action)
      const divided = danger && !dangerStarted
      if (danger) {
        dangerStarted = true
      }
      const tip = actionDisabledTip(action, row)
      return {
        key: action.action,
        label: actionLabel(action, row),
        disabled: actionDisabled(action, row),
        disabledTip: tip || undefined,
        danger,
        divided,
        onClick: () => fireAction(action, row),
      }
    }),
  })
}

watch(
  () => props.resourceCode,
  () => {
    void loadConfig()
  }
)

onMounted(() => {
  void loadConfig()
})

defineExpose({
  /** 重新拉取当前页(新增/编辑/删除后由宿主调用) */
  reload: () => fetchPage(),
  /**
   * 回到第一页重查(宿主切换机构等固定范围参数时用):只 reload 会停在第 N 页,
   * 新范围数据不足时表格会空着,看起来像"切换后没数据"。
   */
  resetAndReload: () => {
    page.value = 1
    return fetchPage()
  },
  /** 清空全部查询条件并重查(切换机构后清掉上一个机构的班级/学员等筛选) */
  resetQuery: () => {
    resetQuery()
  },
  /** 读取当前查询模型(键为 query_json 的 modelKey / field)，宿主按当前筛选预填时用 */
  getQueryValues: () => ({ ...queryModel }),
  /** 写入查询条件并回到第一页重查；只认已配置的字段，未配置的键忽略 */
  applyQuery: (values: Record<string, unknown>) => {
    applyQueryValues(values)
    appliedQuery.value = snapshotQueryModel()
    page.value = 1
    return fetchPage()
  },
  /**
   * 当前生效的取数参数(含固定参数、分页、排序与查询条件)。
   * 宿主做"按当前筛选导出"时读它,避免自己再维护一份筛选状态。
   */
  getQueryParams: () => buildQueryParams(),
  /** 当前勾选行(批量删除等工具栏动作用) */
  getSelectedRows: () => selectedRows.value,
  /** 清空勾选(批量操作完成后由宿主调用) */
  clearSelection,
  /** 设置当前高亮行(主从页面在取数后恢复/定位选中行) */
  setCurrentRow: (row: Record<string, any> | null) => {
    tableRef.value?.setCurrentRow?.(row ?? undefined)
    currentRow.value = row
  },
  /** 当前高亮行 */
  getCurrentRow: () => currentRow.value,
})
</script>

<template>
  <!-- 捕获阶段接管整个勾选列:复选框只有 14px,整格都当点击区(含 Shift 连选) -->
  <div class="configurable-list" @click.capture="handleSelectionCellCapture">
    <el-alert
      v-if="configError"
      :title="configError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <template v-else-if="config">
      <!--
        主操作按钮:放查询条件上方,条件与表格贴着看(与其余列表页同口径)。
        页面说明(note)收进「帮助」弹窗,按钮行只留在本页的动作。
        按钮行的刷新圆圈靠右,帮助入口挨着它在左侧。
      -->
      <div class="table-toolbar configurable-list-toolbar">
        <div class="configurable-list-toolbar-main">
          <!-- primary 分区：页面级主操作，排最左，独立按钮（可多个，不合并） -->
          <template v-for="action in toolbarPrimaryActions" :key="action.action">
            <el-dropdown
              v-if="toolbarMenuItemsOf(action).length"
              trigger="click"
              :disabled="toolbarDisabledOf(action)"
              @command="(key: string) => fireAction(action, undefined, key)"
            >
              <DisabledActionTip
                v-if="toolbarDisabledOf(action) && toolbarDisabledTipOf(action)"
                :disabled="true"
                :tip="toolbarDisabledTipOf(action)"
              >
                <el-button
                  :type="toolbarPrimaryButtonType(action)"
                  :text="toolbarIsTextButton(action)"
                  disabled
                >
                  {{ actionLabel(action) }}
                  <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                </el-button>
              </DisabledActionTip>
              <el-button
                v-else
                :type="toolbarPrimaryButtonType(action)"
                :text="toolbarIsTextButton(action)"
                :disabled="toolbarDisabledOf(action)"
              >
                {{ actionLabel(action) }}
                <el-icon class="el-icon--right"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-for="item in toolbarMenuItemsOf(action)"
                    :key="item.key"
                    :command="item.key"
                  >
                    {{ item.label }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <DisabledActionTip
              v-else-if="toolbarDisabledOf(action) && toolbarDisabledTipOf(action)"
              :disabled="true"
              :tip="toolbarDisabledTipOf(action)"
            >
              <el-button
                :type="toolbarPrimaryButtonType(action)"
                :text="toolbarIsTextButton(action)"
                disabled
              >
                <el-icon v-if="toolbarPrimaryIcon(action)">
                  <component :is="toolbarPrimaryIcon(action)" />
                </el-icon>
                {{ actionLabel(action) }}
              </el-button>
            </DisabledActionTip>
            <el-button
              v-else
              :type="toolbarPrimaryButtonType(action)"
              :text="toolbarIsTextButton(action)"
              :disabled="toolbarDisabledOf(action)"
              @click="fireAction(action)"
            >
              <el-icon v-if="toolbarPrimaryIcon(action)">
                <component :is="toolbarPrimaryIcon(action)" />
              </el-icon>
              {{ actionLabel(action) }}
            </el-button>
          </template>

          <!-- inline 分区：缺省分区，连续动作合并成连体按钮组（1px 分隔，各自独立禁用） -->
          <div
            v-if="toolbarInlineActions.length"
            class="configurable-list-btn-group"
            role="group"
            aria-label="常规操作"
          >
            <span
              v-for="action in toolbarInlineActions"
              :key="action.action"
              class="configurable-list-btn-group-item"
            >
              <el-dropdown
                v-if="toolbarMenuItemsOf(action).length"
                trigger="click"
                :disabled="toolbarDisabledOf(action)"
                @command="(key: string) => fireAction(action, undefined, key)"
              >
                <DisabledActionTip
                  v-if="toolbarDisabledOf(action) && toolbarDisabledTipOf(action)"
                  :disabled="true"
                  :tip="toolbarDisabledTipOf(action)"
                >
                  <el-button
                    :type="toolbarInlineButtonType(action)"
                    :text="toolbarIsTextButton(action)"
                    :class="{ 'is-danger-ghost': toolbarIsDangerGhost(action) }"
                    disabled
                  >
                    {{ actionLabel(action) }}
                    <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                </DisabledActionTip>
                <el-button
                  v-else
                  :type="toolbarInlineButtonType(action)"
                  :text="toolbarIsTextButton(action)"
                  :class="{ 'is-danger-ghost': toolbarIsDangerGhost(action) }"
                  :disabled="toolbarDisabledOf(action)"
                >
                  {{ actionLabel(action) }}
                  <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item
                      v-for="item in toolbarMenuItemsOf(action)"
                      :key="item.key"
                      :command="item.key"
                    >
                      {{ item.label }}
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <DisabledActionTip
                v-else-if="toolbarDisabledOf(action) && toolbarDisabledTipOf(action)"
                :disabled="true"
                :tip="toolbarDisabledTipOf(action)"
              >
                <el-button
                  :type="toolbarInlineButtonType(action)"
                  :text="toolbarIsTextButton(action)"
                  :class="{ 'is-danger-ghost': toolbarIsDangerGhost(action) }"
                  disabled
                >
                  {{ actionLabel(action) }}
                </el-button>
              </DisabledActionTip>
              <el-button
                v-else
                :type="toolbarInlineButtonType(action)"
                :text="toolbarIsTextButton(action)"
                :class="{ 'is-danger-ghost': toolbarIsDangerGhost(action) }"
                :disabled="toolbarDisabledOf(action)"
                @click="fireAction(action)"
              >
                {{ actionLabel(action) }}
              </el-button>
            </span>
          </div>

          <!-- 自定义菜单分组：group 任意键 + groupLabel 显示名（业务 / 教师 / 更多…） -->
          <el-dropdown
            v-for="group in toolbarMenuGroups"
            :key="group.key"
            trigger="click"
            @command="(command: string) => fireToolbarMenuCommand(group, command)"
          >
            <el-button class="configurable-list-menu-trigger">
              {{ group.label }}
              <el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <template v-for="action in group.actions" :key="action.action">
                  <template v-if="toolbarMenuItemsOf(action).length">
                    <el-dropdown-item
                      v-for="item in toolbarMenuItemsOf(action)"
                      :key="`${action.action}-${item.key}`"
                      :command="`${action.action}::${item.key}`"
                      :disabled="toolbarDisabledOf(action)"
                      :title="toolbarDisabledOf(action) ? toolbarDisabledTipOf(action) : undefined"
                      :style="
                        action.buttonType === 'danger'
                          ? { color: 'var(--soft-danger-ink)' }
                          : undefined
                      "
                    >
                      {{ actionLabel(action) }} · {{ item.label }}
                    </el-dropdown-item>
                  </template>
                  <el-dropdown-item
                    v-else
                    :command="action.action"
                    :disabled="toolbarDisabledOf(action)"
                    :title="toolbarDisabledOf(action) ? toolbarDisabledTipOf(action) : undefined"
                    :style="
                      action.buttonType === 'danger'
                        ? { color: 'var(--soft-danger-ink)' }
                        : action.buttonType === 'primary'
                          ? { color: 'var(--tint-ink)' }
                          : undefined
                    "
                  >
                    {{ actionLabel(action) }}
                  </el-dropdown-item>
                </template>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>

        <!-- 工具栏右侧工具区：勾选回显、列设置、帮助、刷新 -->
        <div class="configurable-list-toolbar-util">
          <span v-if="selectedRows.length" class="configurable-list-selection-pill">
            已选 <b>{{ selectedRows.length }}</b> 行
            <el-link type="primary" underline="never" @click="clearSelection">清空</el-link>
          </span>
          <span v-if="selectedRows.length" class="configurable-list-util-divider" />
          <el-popover
            v-model:visible="columnPopVisible"
            placement="bottom-end"
            :width="200"
            trigger="click"
          >
            <template #reference>
              <el-button
                class="configurable-list-icon-btn"
                text
                :icon="Operation"
                title="列设置"
                aria-label="列设置"
              />
            </template>
            <div class="configurable-list-col-pop">
              <div class="configurable-list-col-pop-title">显示列</div>
              <el-checkbox
                v-for="column in config.columns"
                :key="column.prop"
                :model-value="!isColumnHidden(column.prop)"
                :disabled="isColumnLocked(column)"
                @change="
                  (checked: string | number | boolean) =>
                    setColumnVisible(column.prop, Boolean(checked))
                "
              >
                {{ column.label }}
              </el-checkbox>
            </div>
          </el-popover>
          <el-button
            v-if="note"
            class="configurable-list-icon-btn"
            text
            :icon="QuestionFilled"
            title="页面帮助"
            aria-label="页面帮助"
            @click="helpVisible = true"
          />
          <el-button
            class="configurable-list-refresh-btn"
            :icon="Refresh"
            circle
            :loading="loading"
            title="刷新"
            aria-label="刷新"
            @click="fetchPage"
          />
        </div>
      </div>

      <!--
        查询面板：单行过滤条——「查询方案」入口、字段（label 与控件同行）、查询/重置
        依次排在同一行，放不下自动换行；超过 4 个条件可展开更多，条件 chips 可移除。
      -->
      <div v-if="config.queryFields && config.queryFields.length" class="configurable-list-query">
        <div ref="queryBodyRef" class="configurable-list-query-body">
          <div class="configurable-list-query-fields">
            <div ref="querySchemeRef" class="configurable-list-scheme-wrap">
              <span class="configurable-list-scheme-label">查询方案</span>
              <el-dropdown trigger="click" @command="onSchemeCommand">
                <el-button class="configurable-list-scheme-trigger" text>
                  默认方案
                  <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="默认方案">
                      默认方案
                      <span class="configurable-list-scheme-current">当前</span>
                    </el-dropdown-item>
                    <el-dropdown-item command="我的常用方案">
                      我的常用方案
                      <span class="configurable-list-scheme-plan">规划中</span>
                    </el-dropdown-item>
                    <el-dropdown-item divided command="保存当前条件为方案…">
                      保存当前条件为方案…
                      <span class="configurable-list-scheme-plan">规划中</span>
                    </el-dropdown-item>
                    <el-dropdown-item command="管理我的方案…">
                      管理我的方案…
                      <span class="configurable-list-scheme-plan">规划中</span>
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
            <div
              v-for="(field, index) in config.queryFields"
              v-show="!isQueryFieldCollapsed(index)"
              :key="modelKeyOf(field)"
              class="configurable-list-q-field"
              :class="{
                'is-keyword': isKeywordField(field),
                'is-range': isRangeField(field),
                'is-custom': field.type === 'custom',
              }"
            >
              <label class="configurable-list-q-label" :title="field.label">
                {{ field.label }}
              </label>
              <el-input
                v-if="!field.type || field.type === 'input'"
                v-model="queryModel[modelKeyOf(field)]"
                class="configurable-list-q-control"
                :placeholder="field.placeholder || `请输入${field.label}`"
                :prefix-icon="isKeywordField(field) ? Search : undefined"
                clearable
                @keyup.enter="search"
              />
              <el-select
                v-else-if="field.type === 'select'"
                v-model="queryModel[modelKeyOf(field)]"
                class="configurable-list-q-control"
                :multiple="useQueryConditions && field.operator === 'in'"
                :placeholder="field.placeholder || '请选择'"
                clearable
              >
                <el-option
                  v-for="option in optionsFor(field)"
                  :key="option.value"
                  :label="option.label"
                  :value="option.value"
                />
              </el-select>
              <!-- 字典多选走页面内 el-select：共享 DictSelect 只支持单选，不改它的模型以免波及其它页面 -->
              <el-select
                v-else-if="
                  field.type === 'dict-select' && useQueryConditions && field.operator === 'in'
                "
                v-model="queryModel[modelKeyOf(field)]"
                class="configurable-list-q-control"
                multiple
                collapse-tags
                collapse-tags-tooltip
                :placeholder="field.placeholder || '请选择'"
                clearable
              >
                <el-option
                  v-for="item in dictStore.optionsOf(field.dictType || '')"
                  :key="item.itemValue"
                  :label="item.itemName"
                  :value="item.itemValue"
                />
              </el-select>
              <DictSelect
                v-else-if="field.type === 'dict-select'"
                :model-value="dictQueryValue(field)"
                class="configurable-list-q-control"
                :type-code="field.dictType || ''"
                :placeholder="field.placeholder || '请选择'"
                @update:model-value="
                  (value: string | null | undefined) => {
                    queryModel[modelKeyOf(field)] = value ?? ''
                  }
                "
              />
              <!-- 日期/日期时间区间：模型是 [开始, 结束]，分别发 field 与 fieldEnd -->
              <el-date-picker
                v-else-if="field.type === 'daterange' || field.type === 'datetimerange'"
                v-model="queryModel[modelKeyOf(field)]"
                :type="field.type"
                :value-format="
                  field.valueFormat ||
                  (field.type === 'daterange' ? 'YYYY-MM-DD' : 'YYYY-MM-DD HH:mm:ss')
                "
                range-separator="至"
                :start-placeholder="
                  field.placeholder || (field.type === 'daterange' ? '开始日期' : '开始时间')
                "
                :end-placeholder="field.type === 'daterange' ? '结束日期' : '结束时间'"
                class="configurable-list-q-control"
              />
              <el-date-picker
                v-else-if="field.type === 'date'"
                v-model="queryModel[modelKeyOf(field)]"
                type="date"
                value-format="YYYY-MM-DD"
                class="configurable-list-q-control"
                :placeholder="field.placeholder || '选择日期'"
              />
              <!-- type=custom:宿主按 modelKey 提供 #query-<modelKey> 插槽(远程搜索下拉等) -->
              <slot
                v-else
                :name="`query-${modelKeyOf(field)}`"
                :field="field"
                :value="queryModel[modelKeyOf(field)]"
                :set-value="(value: unknown) => setQueryValue(field, value)"
              />
            </div>
          </div>
          <!-- 查询/重置：纯图标按钮（图标通用认知），固定 32px 方形，title 提示含义 -->
          <div ref="queryActionsRef" class="configurable-list-q-actions">
            <el-button
              type="primary"
              :icon="Search"
              :loading="loading"
              title="查询"
              aria-label="查询"
              @click="search"
            />
            <el-button
              :icon="Refresh"
              :disabled="loading"
              title="重置"
              aria-label="重置"
              @click="resetQuery"
            />
            <template v-if="queryHasMore">
              <span class="configurable-list-q-actions-divider" aria-hidden="true" />
              <el-button
                link
                type="primary"
                class="configurable-list-expand-trigger"
                @click="toggleQueryExpanded"
              >
                {{ queryExpanded ? '收起筛选' : `展开更多筛选（${queryExtraCount}）` }}
                <el-icon
                  class="configurable-list-expand-icon"
                  :class="{ 'is-up': queryExpanded }"
                >
                  <ArrowDown />
                </el-icon>
              </el-button>
            </template>
          </div>
        </div>

        <div v-if="appliedChips.length" class="configurable-list-query-chips">
          <span class="configurable-list-chips-label">已选条件</span>
          <span v-for="chip in appliedChips" :key="chip.key" class="configurable-list-chip">
            <span class="configurable-list-chip-text">{{ chip.label }}：{{ chip.value }}</span>
            <button
              type="button"
              class="configurable-list-chip-close"
              :aria-label="`移除${chip.label}条件`"
              @click="removeQueryChip(chip.key)"
            >
              ×
            </button>
          </span>
          <el-button link type="primary" class="configurable-list-chips-clear" @click="resetQuery">
            清空全部
          </el-button>
        </div>
      </div>

      <TableFillBox v-slot="{ height }">
        <el-table
          ref="tableRef"
          :data="rows"
          border
          :row-key="rowKey"
          :tree-props="
            isTree
              ? { children: config?.childrenField || 'children', checkStrictly: true }
              : undefined
          "
          :default-expand-all="isTree && Boolean(config?.defaultExpandAll)"
          highlight-current-row
          :class="{ 'configurable-list-selectable': selectable }"
          :row-class-name="rowClassName"
          v-loading="loading"
          :height="height"
          :default-sort="tableDefaultSort"
          :cell-class-name="isTree ? undefined : handleCellClass"
          :show-summary="hasAggregates"
          :summary-method="summaryMethod"
          @sort-change="handleSortChange"
          @selection-change="handleSelectionChange"
          @current-change="handleCurrentChange"
          @row-click="handleRowClick"
          @row-contextmenu="handleRowContextMenu"
        >
          <template #empty>
            <el-empty
              :description="hasActiveQuery ? '没有符合条件的数据' : props.emptyText"
              :image-size="70"
            >
              <el-button v-if="hasActiveQuery" @click="resetQuery">清空筛选条件</el-button>
            </el-empty>
          </template>
          <!-- 多选勾选框:page_json.selectable=true 才渲染;行能否勾选由宿主给出(复用单删的 visible/disabled) -->
          <el-table-column
            v-if="selectable"
            type="selection"
            width="44"
            fixed="left"
            :selectable="rowSelectable"
          />
          <el-table-column
            v-for="column in visibleColumns"
            :key="column.prop"
            :prop="column.prop"
            :label="column.label"
            :width="column.width"
            :min-width="column.minWidth"
            :fixed="column.fixed"
            :align="resolveColumnAlign(column)"
            :class-name="
              column.prop === firstVisibleColumnProp ? 'configurable-list-primary-col' : ''
            "
            :sortable="column.sortable && !isTree ? 'custom' : false"
            :show-overflow-tooltip="column.showOverflowTooltip !== false"
          >
            <template #default="{ row }">
              <ConfigurableCell :column="column" :row="row" :context="cellContext" />
            </template>
          </el-table-column>
          <!-- 配置模式:按 actions 渲染行按钮(超过 3 个收进「更多」);未配置时回退 #actions 插槽。
               宿主还可经 #row-extra 注入业务组件(如底座不认识的端能力按钮),与配置按钮同列渲染 -->
          <el-table-column
            v-if="rowActions.length > 0 || $slots['row-extra']"
            label="操作"
            :width="actionColumnWidth"
            fixed="right"
            align="center"
          >
            <template #default="{ row }">
              <div class="system-operation-group">
                <template v-for="action in inlineActionsFor(row)" :key="action.action">
                  <!-- 禁用时由 DisabledActionTip 延迟悬停提示,点击立即说明原因;启用时保持裸按钮 -->
                  <DisabledActionTip
                    v-if="actionDisabled(action, row) && actionDisabledTip(action, row)"
                    :disabled="true"
                    :tip="actionDisabledTip(action, row)"
                  >
                    <el-button text :type="rowButtonType(action)" disabled>
                      {{ actionLabel(action, row) }}
                    </el-button>
                  </DisabledActionTip>
                  <el-button
                    v-else
                    text
                    :type="rowButtonType(action)"
                    :disabled="actionDisabled(action, row)"
                    @click="fireAction(action, row)"
                  >
                    {{ actionLabel(action, row) }}
                  </el-button>
                </template>
                <el-dropdown
                  v-if="overflowActionsFor(row).length"
                  trigger="click"
                  @command="(name: string) => fireActionByName(name, row)"
                >
                  <el-button text>
                    更多 <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item
                        v-for="action in overflowActionsFor(row)"
                        :key="action.action"
                        :command="action.action"
                        :disabled="actionDisabled(action, row)"
                        :title="
                          actionDisabled(action, row) ? actionDisabledTip(action, row) : undefined
                        "
                      >
                        {{ actionLabel(action, row) }}
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
                <!-- 业务扩展点注入的行内组件(自管按钮/弹窗),排在配置按钮之后 -->
                <slot name="row-extra" :row="row" />
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-else-if="$slots.actions"
            label="操作"
            :width="actionsWidth"
            fixed="right"
            align="center"
          >
            <template #default="{ row }">
              <div class="system-operation-group">
                <slot name="actions" :row="row" />
              </div>
            </template>
          </el-table-column>
        </el-table>
      </TableFillBox>

      <el-pagination
        v-if="paged"
        v-model:current-page="page"
        v-model:page-size="pageSize"
        class="configurable-list-pagination"
        :total="total"
        :page-sizes="[20, 50, 100, 200, 500, 1000]"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </template>

    <PageHelpDialog v-model="helpVisible" :title="helpTitle" :sections="helpSections" />
  </div>
</template>

<style scoped>
/* 视口填充:列表占满宿主卡片剩余高度,表格内部滚动 */
.configurable-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1 1 auto;
  min-height: 0;
}

/* ---------- 工具栏：左侧主操作/连体组/菜单分组，右侧勾选回显与工具图标 ---------- */
.configurable-list-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 0;
  flex-shrink: 0;
}

.configurable-list-toolbar-main {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.configurable-list-toolbar-util {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
}

/* 工具栏与查询面板统一 32px 控件高度（高于全局 .table-toolbar 的 28px 紧凑档） */
.configurable-list-toolbar :deep(.el-button),
.configurable-list-query :deep(.el-button) {
  height: 32px;
  padding: 0 12px;
}

.configurable-list-toolbar :deep(.el-button.is-circle) {
  width: 32px;
  padding: 0;
}

.configurable-list-toolbar :deep(.el-button.configurable-list-icon-btn) {
  width: 32px;
  height: 32px;
  padding: 0;
  font-size: 16px;
  color: var(--text-secondary);
}

.configurable-list-toolbar :deep(.el-button.configurable-list-icon-btn:hover) {
  color: var(--tint-ink);
  background: var(--tint-bg);
}

/* inline 连体按钮组：相邻按钮只隔 1px，首尾保留圆角 */
.configurable-list-btn-group {
  display: inline-flex;
  align-items: center;
}

.configurable-list-btn-group-item {
  display: inline-flex;
}

.configurable-list-btn-group-item + .configurable-list-btn-group-item {
  margin-left: -1px;
}

.configurable-list-btn-group-item :deep(.el-button) {
  position: relative;
  border-radius: 0;
}

.configurable-list-btn-group-item:first-child :deep(.el-button) {
  border-radius: 8px 0 0 8px;
}

.configurable-list-btn-group-item:last-child :deep(.el-button) {
  border-radius: 0 8px 8px 0;
}

/* 只有一个 inline 按钮时首尾是同一条，四个角都保留圆角 */
.configurable-list-btn-group-item:first-child:last-child :deep(.el-button) {
  border-radius: 8px;
}

.configurable-list-btn-group-item :deep(.el-button:hover:not(.is-disabled)) {
  z-index: 1;
}

/* danger 在连体组里自适应成危险幽灵按钮：白底红字、悬停红底红描边 */
.configurable-list-btn-group-item :deep(.el-button.is-danger-ghost:not(.is-disabled)) {
  color: var(--soft-danger-ink);
}

.configurable-list-btn-group-item :deep(.el-button.is-danger-ghost:not(.is-disabled):hover),
.configurable-list-btn-group-item :deep(.el-button.is-danger-ghost:not(.is-disabled):focus-visible) {
  color: var(--soft-danger-ink);
  background-color: var(--soft-danger-bg);
  border-color: var(--soft-danger-ink);
}

.configurable-list-toolbar :deep(.el-button.configurable-list-menu-trigger) {
  color: var(--text-strong);
}

/* 勾选状态回显：胶囊展示当前批量作用范围，并提供一键清空 */
.configurable-list-selection-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 10px;
  font-size: 12.5px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 999px;
  white-space: nowrap;
}

.configurable-list-selection-pill b {
  font-variant-numeric: tabular-nums;
}

.configurable-list-selection-pill :deep(.el-link) {
  font-size: 12.5px;
}

.configurable-list-util-divider {
  width: 1px;
  height: 18px;
  margin: 0 2px;
  background: var(--border);
}

/* 列设置浮层 */
.configurable-list-col-pop {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.configurable-list-col-pop-title {
  padding: 2px 6px 6px;
  font-size: 11.5px;
  font-weight: 500;
  color: var(--text-faint);
}

.configurable-list-col-pop :deep(.el-checkbox) {
  height: 30px;
  margin-right: 0;
  padding: 0 6px;
  border-radius: 6px;
}

.configurable-list-col-pop :deep(.el-checkbox:hover) {
  background: var(--hover-bg);
}

/* ---------- 查询面板：单行过滤条，label 与控件同行、放不下自动换行 ---------- */
.configurable-list-query {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 10px 12px;
  background: var(--subtle-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  flex-shrink: 0;
}

.configurable-list-query-body {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 12px;
}

/* 「查询方案」入口：过滤条最左，与字段区留一段呼吸空隙（不用竖线，字段换行时不留孤立的分隔线） */
.configurable-list-scheme-wrap {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
  margin-right: 4px;
}

.configurable-list-scheme-label {
  font-size: 12px;
  color: var(--text-faint);
}

.configurable-list-query :deep(.el-button.configurable-list-scheme-trigger) {
  height: 28px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--text-strong);
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--card-bg);
}

.configurable-list-query :deep(.el-button.configurable-list-scheme-trigger:hover) {
  color: var(--tint-ink);
  border-color: var(--hover-line);
  background: var(--card-bg);
}

.configurable-list-scheme-current,
.configurable-list-scheme-plan {
  margin-left: 8px;
  font-size: 11px;
  color: var(--text-faint);
}

.configurable-list-query :deep(.el-button.configurable-list-chips-clear) {
  height: 24px;
  padding: 0 4px;
  font-size: 12px;
}

.configurable-list-expand-icon {
  margin-left: 2px;
  transition: transform 0.2s;
}

.configurable-list-expand-icon.is-up {
  transform: rotate(180deg);
}

.configurable-list-query-fields {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 16px;
  flex: 1 1 auto;
  min-width: 0;
}

.configurable-list-q-field {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 0 0 auto;
  min-width: 0;
}

.configurable-list-q-label {
  font-size: 13px;
  line-height: 1;
  color: var(--text-secondary);
  white-space: nowrap;
  flex-shrink: 0;
}

/* 控件统一 200px（关键字不再加宽）；区间控件要放下两个日期才放宽到 320 */
.configurable-list-q-control {
  width: 200px;
}

.configurable-list-q-field.is-range .configurable-list-q-control {
  width: 320px;
}

/* 自定义查询控件（档案选择器等）：插槽内容来自宿主组件、不带本组件样式类，
   用 :deep 直接约束字段内非 label 子项宽度，压过宿主自带的 width（如 .archive-select 的 100%） */
.configurable-list-q-field.is-custom > :deep(*:not(.configurable-list-q-label)) {
  width: 200px;
}

.configurable-list-q-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 0 0 auto;
  /* 同行时贴右；字段放不下、按钮换行独占一行时也保持右对齐 */
  margin-left: auto;
}

/* 查询/重置为 32px 方形图标按钮（非 link 的才收方块），radius 与工具栏一致 */
.configurable-list-q-actions :deep(.el-button:not(.is-link)) {
  width: 32px;
  padding: 0;
  border-radius: 6px;
}

.configurable-list-q-actions-divider {
  width: 1px;
  height: 16px;
  background: var(--border);
  margin: 0 4px;
  flex-shrink: 0;
}

.configurable-list-query :deep(.el-button.configurable-list-expand-trigger) {
  padding: 0 4px;
  font-size: 12px;
}

.configurable-list-query :deep(.el-input),
.configurable-list-query :deep(.el-select) {
  --el-input-height: 32px;
}

.configurable-list-query :deep(.el-input__wrapper) {
  min-height: 32px;
  padding: 1px 10px;
}

.configurable-list-query :deep(.el-select__wrapper) {
  min-height: 32px;
  padding: 2px 10px;
  font-size: 13px;
}

.configurable-list-query :deep(.el-date-editor) {
  width: 100%;
  --el-input-height: 32px;
}

.configurable-list-query :deep(.el-date-editor .el-input__wrapper) {
  min-height: 32px;
}

.configurable-list-query-chips {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--border);
  font-size: 12px;
  color: var(--text-secondary);
}

.configurable-list-chips-label {
  color: var(--text-faint);
}

.configurable-list-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 24px;
  padding: 0 8px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 999px;
}

.configurable-list-chip-text {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.configurable-list-chip-close {
  padding: 0;
  font-size: 14px;
  line-height: 1;
  color: inherit;
  background: none;
  border: 0;
  cursor: pointer;
}

.configurable-list-chip-close:hover {
  opacity: 0.75;
}

/* ---------- 表格：舒适行高 44px / 表头 40px，首列略加粗，圆角描边 ---------- */
.configurable-list :deep(.el-table) {
  border-radius: var(--radius-block);
}

.configurable-list :deep(.el-table th.el-table__cell) {
  height: 40px;
  padding: 0;
}

.configurable-list :deep(.el-table td.el-table__cell) {
  height: 44px;
  padding: 0;
}

.configurable-list :deep(.el-table .cell) {
  padding: 0 12px;
  line-height: 22px;
}

.configurable-list :deep(.el-table .el-table-column--selection .cell) {
  padding: 0;
}

.configurable-list :deep(.el-table td.configurable-list-primary-col .cell) {
  font-weight: 500;
}

.configurable-list :deep(.el-table__empty-text) {
  line-height: 1.5;
}

.configurable-list :deep(.el-empty) {
  padding: 16px 0;
}

/* 开了多选后整行可点:给手型光标;禁选行保持默认,避免点了没反应像坏了 */
.configurable-list-selectable :deep(.el-table__row) {
  cursor: pointer;
}

/* 搜索命中等跨表定位的行淡底标出;优先级低于悬停/当前行,鼠标经过仍能看清 */
:deep(.configurable-list-row-highlight) > td.el-table__cell {
  background-color: var(--tint-bg);
}

.configurable-list-selectable :deep(.el-table__row.configurable-list-row-static) {
  cursor: default;
}

.configurable-list-pagination {
  margin-top: 14px;
  justify-content: flex-end;
  flex-shrink: 0;
}
</style>
