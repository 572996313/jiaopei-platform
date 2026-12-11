import { defineComponent, h, type PropType, type VNode } from 'vue'
import { ElButton, ElIcon, ElMessage, ElTag, ElTooltip } from 'element-plus'
import { Document, InfoFilled } from '@element-plus/icons-vue'
import FileImage from '@cornerstone/core/components/FileImage.vue'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'
import { permissionOptionLabel } from '@cornerstone/core/stores/permissionOptions'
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

/** 操作日志端口 → 中文名;未知端口原样返回(空值返回空串,由调用方决定兜底文案) */
export function operLogPortalLabel(value?: string | null): string {
  const labels: Record<string, string> = {
    admin: '管理后台',
    student: '学生端',
    parent: '家长端',
  }
  return value ? (labels[value] ?? value) : ''
}

/** 操作日志端口 → 标签色;未知端口不给颜色(渲染成纯文本) */
const OPER_LOG_PORTAL_TAG: Record<string, ElTagType> = {
  admin: 'primary',
  student: 'warning',
  parent: 'success',
}

/** 操作日志类型 → 中文名;未知类型原样返回,空值显示「-」 */
export function operLogActionTypeLabel(value?: string | null): string {
  const labels: Record<string, string> = {
    CREATE: '新增',
    UPDATE: '修改',
    DELETE: '删除',
    LOGIN: '登录',
    LOGOUT: '登出',
    OTHER: '其他',
  }
  return value ? (labels[value] ?? value) : '-'
}

/**
 * 代码侧预置渲染器注册表:配置通过 renderer 名字引用。
 * 用于无法用通用类型描述的自定义单元格(如多字段合成、带 tooltip 的标签组)。
 * 只保留底座自身概念(机构、权限、密码态);业务渲染器由模块经 registerListRenderer 登记,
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
                h(
                  ElIcon,
                  { style: 'flex:0 0 auto;color:var(--text-muted);cursor:help' },
                  () => h(InfoFilled)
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
  /** 字典搜索命中的条目摘要:最多展示 3 个名称,悬停看全量,空值显示占位 */
  dictMatchedItems: (row) => {
    const items = Array.isArray(row.matchedItems) ? row.matchedItems : []
    if (!items.length) {
      return h('span', { style: 'color:var(--el-text-color-placeholder)' }, '-')
    }
    const names = items
      .slice(0, 3)
      .map((item: Record<string, any>) => item.itemName || item.itemCode)
      .join('、')
    const text = names + (items.length > 3 ? ` 等 ${items.length} 条` : '')
    return h(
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
            'span',
            { style: 'color:var(--text-muted);font-size:12px' },
            text
          ),
      }
    )
  },
  permissionTags: (row) =>
    renderTagList(
      (Array.isArray(row.permissionCodes) ? row.permissionCodes : []).map((code: string) => ({
        key: code,
        label: permissionOptionLabel(code),
        tooltip: code,
      }))
    ),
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
  /** 凭证类型:邀请码/激活码标签 */
  invitationKind: (row) =>
    row.kind === 'INVITE' ? renderTag('primary', '邀请码') : renderTag('warning', '激活码'),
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
  /** 有效期:空值语义是长期有效,不能按 datetime 渲染成「-」 */
  invitationExpires: (row) => h('span', row.expiresAt ? formatDateTime(row.expiresAt) : '长期'),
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
  /** 业务绑定:空值语义是"未绑定",与页面原来的灰字口径一致 */
  fileBizType: (row) =>
    row.bizType
      ? h('span', String(row.bizType))
      : h('span', { style: 'color:var(--el-text-color-placeholder)' }, '未绑定'),
  /** 上传人:接口只给用户 id,按原来的「用户 {id}」展示 */
  fileUploader: (row) => h('span', row.uploadedBy ? `用户 ${row.uploadedBy}` : '-'),
  /** 操作日志-端口:管理后台/学生端/家长端用不同颜色区分,未知端口原样展示 */
  operLogPortal: (row) => {
    const value = String(row.portal ?? '')
    const type = OPER_LOG_PORTAL_TAG[value]
    return type ? renderTag(type, operLogPortalLabel(value)) : h('span', value || '未知')
  },
  /** 操作日志-类型:后端存英文枚举,列表里换成中文 */
  operLogActionType: (row) => h('span', operLogActionTypeLabel(row.actionType)),
  /** 操作日志-操作人:空值语义是匿名/未知,与页面原来的「未知」口径一致 */
  operLogOperator: (row) => h('span', row.username || '未知'),
  /** 操作日志-成败:成功绿、失败红 */
  operLogSuccess: (row) =>
    renderTag(row.success ? 'success' : 'danger', row.success ? '成功' : '失败'),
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
  switch (column.type) {
    case 'datetime':
      return h('span', formatDateTime(value))
    case 'dict': {
      const dictStore = useDictStore()
      const raw = value === null || value === undefined || value === '' ? null : String(value)
      const label = raw === null ? '-' : (dictStore.labelOf(column.dictType ?? '', raw) ?? raw)
      const tagType = raw === null ? undefined : column.tagTypeMap?.[raw]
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
      const mapped = column.valueMap?.[String(value)]
      return h('span', mapped ?? text(value))
    }
    default:
      return h('span', text(value))
  }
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
    return () => renderCell(cellProps.column, cellProps.row, cellProps.context)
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
