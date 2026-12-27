import { computed, defineComponent, h, ref, watch, type PropType, type VNode } from 'vue'
import { ElButton, ElIcon, ElMessage, ElTag, ElTooltip } from 'element-plus'
import { Document, Hide, InfoFilled, View } from '@element-plus/icons-vue'
import FileImage from '@cornerstone/core/components/FileImage.vue'
import { requestPost } from '@cornerstone/core/api/request'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { toMessage } from '@cornerstone/core/utils/error'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'
import { getListRenderer } from '@cornerstone/core/extension/module-extensions'
import { formatFileSize, isImageFile } from '@cornerstone/core/utils/file'
import type { ListColumnConfig, QueryOption } from './types'

/**
 * 通用列表的渲染上下文:由宿主页面注入的数据与映射函数,
 * 代码侧渲染器按名字引用配置(context 提供运行时数据)。
 */
export interface RenderContext {
  /** 机构 ID → 名称 */
  formatInstitution?: (id?: string | null) => string
  /** 机构下拉选项(查询条件 optionsLoader=institutions 使用) */
  institutionOptions?: QueryOption[]
  /** 角色下拉选项(表单 optionsLoader=roles) */
  roleOptions?: QueryOption[]
  /** 状态选项(optionsLoader=status,通常来自 common_status 字典) */
  statusOptions?: QueryOption[]
  /** 部门下拉选项(optionsLoader=departments,按当前表单机构由宿主刷新) */
  departmentOptions?: QueryOption[]
  /** 当前列表资源编码(敏感字段查看明文时用于定位列表接口) */
  resourceCode?: string
  /** 列表页固定请求参数(查看明文时随请求透传,用于复算列表固定范围) */
  revealParams?: Record<string, unknown>
  /** 行主键属性名(缺省 id,查看明文时取行主键) */
  rowKey?: string
  /** 列表取数版本号:每次刷新/翻页递增,用于收起已展开的敏感明文 */
  revealEpoch?: number
}

type ElTagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

type CustomRenderer = (
  row: Record<string, any>,
  column: ListColumnConfig,
  context?: RenderContext
) => VNode

function renderTag(type: string, label: string): VNode {
  return h(ElTag, { type: type as ElTagType, size: 'small' }, { default: () => label })
}

/**
 * 代码侧预置渲染器注册表:配置通过 renderer 名字引用。
 * 只放「通用列类型表达不了」的单元格:多字段合成、需要组件(缩略图/复制)、需要运行时上下文(机构名)。
 * 值→中文的翻译用 type=map + valueMap,枚举用 type=dict,空值文案用列级配置,
 * 不要为它们新增渲染器。业务模块自己的渲染器经 registerListRenderer 登记,
 * renderCell 在本表查不到时回退到模块注册表。
 */
const customRenderers: Record<string, CustomRenderer> = {
  institutionName: (row, _column, context) =>
    h('span', context?.formatInstitution?.(row.institutionId) ?? '-'),
  /** 字典分类:空值语义是「未分类」,与字典管理页筛选口径一致 */
  dictCategory: (row, column) =>
    row[column.prop]
      ? h(ElTag, { size: 'small', effect: 'plain' }, () => String(row[column.prop]))
      : h('span', { style: 'color:var(--text-muted);font-size:12px' }, '未分类'),
  /** 字典类型名称:名称 + 备注悬浮说明 + 搜索命中条目摘要(复刻原字典管理页的信息密度) */
  dictTypeName: (row) => {
    const name = String(row.typeName ?? '')
    const remark = row.remark ? String(row.remark) : ''
    const title = h('div', { style: 'display:flex;align-items:center;gap:4px;min-width:0' }, [
      h(
        'span',
        { style: 'overflow:hidden;text-overflow:ellipsis;white-space:nowrap' },
        name || '-'
      ),
      remark
        ? h(
            ElTooltip,
            { content: remark, placement: 'top' },
            {
              default: () =>
                h(ElIcon, { style: 'flex:0 0 auto;color:var(--text-muted);cursor:help' }, () =>
                  h(InfoFilled)
                ),
            }
          )
        : null,
    ])
    const items = Array.isArray(row.matchedItems) ? row.matchedItems : []
    if (!items.length) {
      return title
    }
    const names = items
      .slice(0, 3)
      .map((item: Record<string, any>) => item.itemName || item.itemCode)
      .join('、')
    const summary = names + (items.length > 3 ? ` 等 ${items.length} 条` : '')
    return h('div', [
      title,
      h(
        ElTooltip,
        {
          content: items
            .map((item: Record<string, any>) => item.itemName || item.itemCode)
            .join('、'),
          placement: 'top',
        },
        {
          default: () =>
            h(
              'div',
              {
                style:
                  'margin-top:2px;overflow:hidden;color:var(--text-muted);font-size:12px;line-height:1.2;text-overflow:ellipsis;white-space:nowrap',
              },
              `条目命中：${summary}`
            ),
        }
      ),
    ])
  },
  passwordStatus: (row) => {
    const needChange = Boolean(row.forceChangePassword || row.passwordResetRequired)
    return renderTag(needChange ? 'warning' : 'success', needChange ? '需强制改密' : '正常')
  },
  /** 金额:千分位 + 两位小数,空值显示占位;与表尾统计搭配可直接看出合计口径 */
  amountCurrency: (row, column) => {
    const raw = row[column.prop]
    if (raw === null || raw === undefined || raw === '') {
      return h('span', { style: 'color:var(--el-text-color-placeholder)' }, '-')
    }
    const value = Number(raw)
    if (!Number.isFinite(value)) {
      return h('span', String(raw))
    }
    return h(
      'span',
      `¥ ${value.toLocaleString('zh-CN', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
      })}`
    )
  },
  /** 手机号:渲染成可点击拨号的链接,空值显示占位 */
  phoneLink: (row, column) => {
    const raw = row[column.prop]
    if (raw === null || raw === undefined || raw === '') {
      return h('span', { style: 'color:var(--el-text-color-placeholder)' }, '-')
    }
    const phone = String(raw)
    return h(
      'a',
      {
        href: `tel:${phone}`,
        style: 'color:var(--el-color-primary);text-decoration:none',
      },
      phone
    )
  },
  /** 注册凭证码 + 复制按钮(凭证页专用;放底座是因为凭证本身是底座概念) */
  invitationCode: (row) => {
    const code = String(row.code ?? '')
    return h('span', { style: 'display:inline-flex;align-items:center;gap:4px' }, [
      h(
        'code',
        {
          style:
            'font-family:var(--el-font-family-mono,monospace);font-size:13px;padding:1px 6px;border-radius:4px;background:var(--tint-bg);color:var(--tint-ink)',
        },
        code || '-'
      ),
      code
        ? h(
            ElButton,
            {
              text: true,
              type: 'primary',
              size: 'small',
              onClick: () => copyText(code),
            },
            () => '复制'
          )
        : null,
    ])
  },
  /** 角色 / 目标账号:邀请码看注册后角色,激活码看待激活账号 */
  invitationTarget: (row) =>
    h(
      'span',
      row.kind === 'INVITE'
        ? row.roleName || row.roleCode || '-'
        : row.username || row.userId || '-'
    ),
  /** 用量的「已用 / 上限」合成展示,上限为空即不限 */
  invitationUsage: (row) => h('span', `${row.usedCount ?? 0} / ${row.maxUses ?? '不限'}`),
  /** 可用性:比原始 status 更贴近使用者视角(已停用/已过期/已用尽/可用) */
  invitationAvailability: (row) => {
    const active = row.status === 'active'
    // 接口给的是 ISO（2026-11-29T23:41:58），先换成 Safari 也能解析的 2026/11/29 23:41:58
    const expiresText = row.expiresAt
      ? String(row.expiresAt).replace(/-/g, '/').replace('T', ' ')
      : ''
    const expired = Boolean(expiresText && new Date(expiresText) < new Date())
    const usedUp = row.maxUses != null && Number(row.usedCount ?? 0) >= Number(row.maxUses)
    if (!active) {
      return renderTag('info', '已停用')
    }
    if (expired) {
      return renderTag('info', '已过期')
    }
    if (usedUp) {
      return renderTag('info', '已用尽')
    }
    return renderTag('success', '可用')
  },
  /** 文件缩略图:图片文件取带鉴权的 Blob 预览,其它类型给文档图标(文件管理页专用) */
  fileThumbnail: (row) =>
    h(
      'span',
      {
        style:
          'display:inline-flex;align-items:center;justify-content:center;width:40px;height:40px;overflow:hidden;border-radius:4px;background:var(--el-fill-color-light)',
      },
      [
        isImageFile(row.extension, row.contentType)
          ? h(FileImage, { fileId: row.fileId })
          : h(ElIcon, { style: 'font-size:20px;color:var(--el-text-color-secondary)' }, () =>
              h(Document)
            ),
      ]
    ),
  /** 文件类型:扩展名标签,没有扩展名显示浅色占位 */
  fileExtension: (row) =>
    row.extension
      ? renderTag('info', String(row.extension))
      : h('span', { style: 'color:var(--el-text-color-placeholder)' }, '-'),
  /** 文件大小:统一按 B/KB/MB 折算,不把字节数直接摊给使用者 */
  fileSize: (row) => h('span', formatFileSize(row.sizeBytes)),
  /** 上传人:接口只给用户 id,按原来的「用户 {id}」展示 */
  fileUploader: (row) => h('span', row.uploadedBy ? `用户 ${row.uploadedBy}` : '-'),
  /** 编号规则-状态:已启用(绿) / 未启用(灰) / 未配置(灰,展示的是代码登记默认值) */  /** 编号规则-状态:已启用(绿) / 未启用(灰) / 未配置(灰,展示的是代码登记默认值) */
  codeRuleStatus: (row) =>
    row.enabled
      ? renderTag('success', '已启用')
      : renderTag('info', row.configured ? '未启用' : '未配置'),
}

/** 复制到剪贴板:浏览器不支持时提示手动复制,不把失败抛给调用方 */
async function copyText(value: string) {
  try {
    await navigator.clipboard.writeText(value)
    ElMessage.success('凭证码已复制')
  } catch {
    ElMessage.warning('浏览器不支持自动复制,请手动选中复制')
  }
}

/**
 * 统一解析 optionsLoader 编码 → 下拉选项:
 * 1. 静态 options(调用方 field.options 已优先返回,此处不处理);
 * 2. 宿主注入的 context 数据(底座三编码 institutions/roles/status);
 * 3. 配置化的数据源(useDataSourceStore.optionsFor,读取已预加载的缓存)。
 *
 * 业务数据源编码不进底座:在「数据源管理」配一行 sys_data_source 即可,
 * 编码命中不了 2 时自动走 3,新增编码不用改这里。
 */
export function resolveOptionLoader(name: string, context?: RenderContext): QueryOption[] {
  const contextOptions = injectedContextOptions(name, context)
  if (contextOptions.length) {
    return contextOptions
  }
  return useDataSourceStore().optionsFor(name)
}

/** 宿主注入的底座选项,未注入返回空数组 */
function injectedContextOptions(name: string, context?: RenderContext): QueryOption[] {
  if (!context) {
    return []
  }
  switch (name) {
    case 'institutions':
      return context.institutionOptions ?? []
    case 'roles':
      return context.roleOptions ?? []
    case 'status':
      return context.statusOptions ?? []
    case 'departments':
      return context.departmentOptions ?? []
    default:
      return []
  }
}

function renderTagList(items: Array<{ key: string; label: string; tooltip?: string }>): VNode {
  if (!items.length) {
    return h('span', '-')
  }
  const tags = items.map((item) =>
    h(
      ElTag,
      { key: item.key, size: 'small' },
      {
        default: () =>
          item.tooltip
            ? h(
                ElTooltip,
                { content: item.tooltip, placement: 'top' },
                { default: () => h('span', item.label) }
              )
            : item.label,
      }
    )
  )
  return h('div', { class: 'system-chip-list' }, tags)
}

/** 时间值统一渲染成 yyyy-MM-dd HH:mm:ss;解析失败原样返回(供 datetime 列与业务页共用) */
export function formatDateTime(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  const date = new Date(String(value))
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  const pad = (input: number) => String(input).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function text(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  return String(value)
}

/**
 * 按渲染器名字取实现:先查底座内置表,再回退到业务模块经 registerListRenderer 登记的渲染器。
 * 列表单元格与只读详情共用同一份解析规则,避免两处各维护一张名字表。
 */
export function resolveListRenderer(name: string): CustomRenderer | undefined {
  return customRenderers[name] ?? getListRenderer(name)
}

/**
 * 按列配置渲染单元格:renderer 优先,其次按 type 分派,缺省纯文本。
 * renderer 先查底座内置表,再回退到业务模块经 registerListRenderer 登记的渲染器;
 * 模块未装配时名字查不到,该列按原始值走通用渲染,不报错。
 */
export function renderCell(
  column: ListColumnConfig,
  row: Record<string, any>,
  context?: RenderContext
): VNode {
  if (column.renderer) {
    const renderer = resolveListRenderer(column.renderer)
    if (renderer) {
      return renderer(row, column, context)
    }
  }

  const value = row[column.prop]
  // 空值文案统一在类型分派前兜底:配了 emptyText 优先用它,没配仍走各类型原有的 "-"
  if (column.emptyText != null && isBlankValue(value)) {
    return h('span', column.emptyText)
  }
  switch (column.type) {
    case 'datetime':
      return h('span', formatDateTime(value))
    case 'dict': {
      const dictStore = useDictStore()
      const raw = value === null || value === undefined || value === '' ? null : String(value)
      const label = raw === null ? '-' : (dictStore.labelOf(column.dictType ?? '', raw) ?? raw)
      // 列级 tagTypeMap 是页面自定义覆盖；没配时用字典条目自带的默认颜色
      const tagType =
        raw === null
          ? undefined
          : (column.tagTypeMap?.[raw] ?? dictStore.tagTypeOf(column.dictType ?? '', raw))
      if (!tagType) {
        return h('span', label)
      }
      return renderTag(tagType, label)
    }
    case 'boolean':
      return h('span', value ? (column.trueLabel ?? '是') : (column.falseLabel ?? '否'))
    case 'tags': {
      const items = Array.isArray(value) ? value : []
      return renderTagList(items.map((item) => ({ key: String(item), label: String(item) })))
    }
    case 'map': {
      const key = String(value)
      const label = column.valueMap?.[key] ?? text(value)
      const tagType = column.tagTypeMap?.[key]
      return tagType ? renderTag(tagType, label) : h('span', label)
    }
    case 'options': {
      // 静态选项优先,其次数据源(resolveOptionLoader 读预加载缓存,未命中返回空)
      const list = column.options?.length
        ? column.options
        : resolveOptionLoader(column.optionsLoader || '', context)
      const key = value === null || value === undefined || value === '' ? null : String(value)
      const hit = key === null ? undefined : list.find((option) => option.value === key)
      // 选项里没有(数据源加载失败/刚指派未刷新):显示原始值不吞行
      return h('span', hit ? hit.label : text(value))
    }
    default:
      return h('span', text(value))
  }
}

/** 空值口径:null/undefined/空串/空数组;0 和 false 不算空 */
function isBlankValue(value: unknown): boolean {
  return (
    value === null ||
    value === undefined ||
    value === '' ||
    (Array.isArray(value) && value.length === 0)
  )
}

/**
 * 单元格渲染组件:稳定的组件身份,供表格列的 #default 插槽使用,
 * 避免在模板里用内联函数式 :is 导致每次渲染都重挂载(tooltip 闪烁)。
 */
export const ConfigurableCell = defineComponent({
  name: 'ConfigurableCell',
  props: {
    column: { type: Object as PropType<ListColumnConfig>, required: true },
    row: { type: Object as PropType<Record<string, any>>, required: true },
    context: { type: Object as PropType<RenderContext | undefined>, default: undefined },
  },
  setup(cellProps) {
    const auth = useAuthStore()
    const revealed = ref<string | null>(null)
    const revealing = ref(false)
    /** 列配置为脱敏展示且当前用户有查看明文能力时才出现小眼睛 */
    const canReveal = computed(
      () =>
        auth.hasFeature('sensitive-reveal') ||
        (auth.currentUser?.roles ?? []).includes('PLATFORM_ADMIN')
    )
    // 换行、刷新、翻页、换列表后收起已展开的明文，避免旧明文残留到新数据上
    watch(
      () => [
        cellProps.row?.[cellProps.context?.rowKey || 'id'],
        cellProps.row?.[cellProps.column.prop],
        cellProps.context?.resourceCode,
        cellProps.context?.revealEpoch,
      ],
      () => {
        revealed.value = null
      }
    )
    async function toggleReveal() {
      if (revealing.value) {
        return
      }
      if (revealed.value !== null) {
        revealed.value = null
        return
      }
      const resourceCode = cellProps.context?.resourceCode
      if (!resourceCode || !canReveal.value) {
        return
      }
      const params: Record<string, string> = {}
      for (const [key, value] of Object.entries(cellProps.context?.revealParams ?? {})) {
        if (value !== null && value !== undefined) {
          params[key] = String(value)
        }
      }
      // 固定参数没带机构/状态时用行上的值兜底，保证查看接口与列表行范围一致
      const rowInstitutionId = cellProps.row?.institutionId
      if (!params.institutionId && rowInstitutionId !== null && rowInstitutionId !== undefined) {
        params.institutionId = String(rowInstitutionId)
      }
      const rowStatus = cellProps.row?.status
      if (!params.status && rowStatus !== null && rowStatus !== undefined) {
        params.status = String(rowStatus)
      }
      const rowKey = cellProps.context?.rowKey || 'id'
      revealing.value = true
      try {
        const result = await requestPost<{ field: string; value: string | null }>(
          `/system/lists/${encodeURIComponent(resourceCode)}/reveal`,
          {
            id: String(cellProps.row[rowKey] ?? ''),
            field: cellProps.column.prop,
            institutionId: params.institutionId,
            status: params.status,
            params,
          }
        )
        revealed.value = result?.value ?? ''
      } catch (error) {
        ElMessage.error(toMessage(error, '查看明文失败'))
      } finally {
        revealing.value = false
      }
    }
    return () => {
      const rendered = renderCell(cellProps.column, cellProps.row, cellProps.context)
      if (cellProps.column.sensitiveDisplay !== 'MASK') {
        return rendered
      }
      const raw = cellProps.row?.[cellProps.column.prop]
      if (isBlankValue(raw)) {
        return rendered
      }
      const content: VNode[] = [
        h('span', { class: 'sensitive-cell-text' }, revealed.value !== null ? revealed.value || '-' : String(raw)),
      ]
      if (canReveal.value) {
        content.push(
          h(
            ElTooltip,
            { content: revealed.value !== null ? '隐藏明文' : '查看明文', placement: 'top' },
            {
              default: () =>
                h(
                  ElButton,
                  {
                    link: true,
                    type: 'primary',
                    size: 'small',
                    loading: revealing.value,
                    class: 'sensitive-reveal-btn',
                    'aria-label': revealed.value !== null ? '隐藏明文' : '查看明文',
                    onClick: toggleReveal,
                  },
                  {
                    default: () =>
                      h(ElIcon, null, () => h(revealed.value !== null ? Hide : View)),
                  }
                ),
            }
          )
        )
      }
      return h(
        'span',
        { class: 'sensitive-cell', style: 'display:inline-flex;align-items:center;gap:4px;min-width:0' },
        content
      )
    }
  },
})

/**
 * 列/查询条件里引用的全部字典类型,组件加载配置后批量预热字典缓存。
 */
export function collectDictTypes(config: {
  columns: ListColumnConfig[]
  queryFields?: Array<{ type?: string; dictType?: string }>
}): string[] {
  const codes = new Set<string>()
  for (const column of config.columns) {
    if (column.type === 'dict' && column.dictType) {
      codes.add(column.dictType)
    }
  }
  for (const field of config.queryFields ?? []) {
    if (field.type === 'dict-select' && field.dictType) {
      codes.add(field.dictType)
    }
  }
  return Array.from(codes)
}
