/**
 * 通用配置化列表页（ConfigurableListPage.vue）的资源定义表。
 *
 * 零宿主逻辑的页面（如操作日志）不需要在这里登记，路由直接传 resourceCode 即可；
 * 有业务实现的页面把 crud / 上下文 / 预加载收敛到这里，路由仍然只指向同一个模板，
 * 不再为每个页面维护一层只做转发的 .vue。
 *
 * 只放「配置装不下」的宿主能力：API 调用、payload 组装、内置动作守卫。
 * fixedParams 这类安全边界仍应由定义表按当前机构/校区计算。
 *
 * 当前只有底座页面，先集中在一个文件；接入业务模块后按模块拆成
 * 「模块 index.ts 导出 definitions、模板合并」的形式，避免本文件膨胀成 god file。
 */
import {
  batchDeleteSystemConfigs,
  createSystemConfig,
  deleteSystemConfig,
  updateSystemConfig,
} from '@cornerstone/core/api/system'
import type { SystemConfigSummary } from '@cornerstone/core/api/system'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import { ensureStatusDictLoaded, trimToUndefined, useStatusOptions } from './system/shared'

/** 状态字典加载完成前也先给兜底选项，避免弹窗首次打开时下拉为空 */
const statusOptions = useStatusOptions()

const configCrud: CrudPageOptions = {
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      const config = row as SystemConfigSummary
      return {
        configKey: config.configKey,
        configValue: config.configValue,
        valueType: config.valueType || 'string',
        configGroup: config.configGroup || '',
        displayName: config.displayName || '',
        description: config.description || '',
        defaultValue: config.defaultValue || '',
        isSystem: config.isSystem === true,
        sortOrder: config.sortOrder ?? 0,
        status: config.status || 'active',
      }
    }
    return {
      configKey: '',
      configValue: '',
      valueType: 'string',
      configGroup: '',
      displayName: '',
      description: '',
      defaultValue: '',
      isSystem: false,
      sortOrder: 0,
      // 固定启用:状态字典的首项可能是 pending_activation 等其它状态,不能拿首项兜底
      status: 'active',
    }
  },
  buildCreatePayload: (form) => ({
    configKey: String(form.configKey ?? '').trim(),
    configValue: form.configValue ?? '',
    valueType: form.valueType || 'string',
    configGroup: String(form.configGroup ?? '').trim(),
    displayName: String(form.displayName ?? '').trim(),
    description: trimToUndefined(form.description),
    defaultValue: trimToUndefined(form.defaultValue),
    isSystem: Boolean(form.isSystem),
    sortOrder: typeof form.sortOrder === 'number' ? form.sortOrder : 0,
    status: form.status || 'active',
  }),
  buildUpdatePayload: (form) => ({
    configValue: form.configValue ?? '',
    displayName: String(form.displayName ?? '').trim(),
    description: trimToUndefined(form.description),
    sortOrder: typeof form.sortOrder === 'number' ? form.sortOrder : 0,
    status: form.status || 'active',
  }),
  createApi: (payload) => createSystemConfig(payload),
  updateApi: (id, payload) => updateSystemConfig(id, payload),
  deleteApi: (id) => deleteSystemConfig(id),
  batchDeleteApi: (rows) => batchDeleteSystemConfigs(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      // 系统内置参数禁删(配置无法表达的动态禁用)
      disabled: (row) => row?.isSystem === true,
    },
    batchDelete: {
      // 内置行仍可勾选(用于工具栏编辑),但发请求前必须剔除:
      // 后端批量删除是全有或全无,混入一条内置参数会让整批 400。
      disabled: (row) => row?.isSystem === true,
      skippedLabel: '系统内置参数',
    },
  },
}

export interface ResourcePageDefinition {
  /** 宿主侧 CRUD 实现；静态对象或读取响应式范围参数的工厂函数 */
  crud?: CrudPageOptions | (() => CrudPageOptions)
  /** 表单 optionsLoader 数据源 */
  formContext?: () => RenderContext
  /** 列表渲染上下文（机构名称映射、查询下拉数据源等） */
  listContext?: () => RenderContext
  /** 页面挂载后的预热（如状态字典加载） */
  onMounted?: () => void | Promise<void>
}

/** 资源编码 → 页面定义;未登记的页面按零宿主逻辑处理 */
export const resourcePageDefinitions: Record<string, ResourcePageDefinition> = {
  'system-configs': {
    crud: configCrud,
    formContext: (): RenderContext => ({ statusOptions: statusOptions.value }),
    onMounted: () => ensureStatusDictLoaded(),
  },
}
