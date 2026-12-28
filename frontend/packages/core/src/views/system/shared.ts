import { ElMessage, ElMessageBox } from 'element-plus'
import { computed, ref } from 'vue'
import type { Ref } from 'vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { deregisterSystemUser, fetchSystemDictItems } from '@cornerstone/core/api/system'
import type { DictItemSummary, DictTagType, SystemUserSummary } from '@cornerstone/core/api/system'
import { toMessage } from '@cornerstone/core/utils/error'

/**
 * 系统设置各模块页的共享工具与状态字典。
 * 原 SystemManagementView 单页内 7 个 tab 共用同一份状态字典数据(common_status),
 * 拆分后改为模块级缓存:同一会话内多个页面实例共享一次加载结果,
 * 页面卸载不清空,避免在菜单/字典/角色/用户页之间切换时反复请求。
 */

// 错误文案与文本归一都收口在 core 公共工具，本文件只转出，不再各写一份
export { toMessage }
export { trimToUndefined } from '@cornerstone/core/utils/text'

/** 状态字典加载失败或尚未加载时的兜底选项(与后端 common_status 一致) */
export const fallbackStatusOptions = [
  { value: 'active', label: '启用' },
  { value: 'disabled', label: '停用' },
]

let statusRef: Ref<DictItemSummary[]> | null = null
let statusLoaded = false
let loadPromise: Promise<void> | null = null

function ensureStatusDictState() {
  if (!statusRef) {
    statusRef = ref<DictItemSummary[]>([])
  }
}

async function fetchCommonStatusOnce() {
  if (loadPromise) {
    return loadPromise
  }
  loadPromise = fetchSystemDictItems('common_status')
    .then((items) => {
      ensureStatusDictState()
      statusRef!.value = items
      statusLoaded = true
    })
    .catch((error) => {
      // 加载失败保留空数组,由兜底选项渲染;下次进入页面可重试
      ensureStatusDictState()
      statusRef!.value = []
      throw error
    })
    .finally(() => {
      loadPromise = null
    })
  return loadPromise
}

/**
 * 业务状态字典:启用/停用。缓存一次加载结果(即使为空也不再重复请求),
 * 失败时抛错由调用方决定展示方式。
 */
export async function ensureStatusDictLoaded() {
  ensureStatusDictState()
  if (!statusLoaded) {
    await fetchCommonStatusOnce()
  }
}

/** 字典管理页在维护 common_status 类型(增删改条目)后调用,保持其他页面状态选项一致 */
export function refreshStatusDictCache(items: DictItemSummary[]) {
  ensureStatusDictState()
  statusRef!.value = items
  statusLoaded = true
}

function localizedDictLabel(value?: string | null, fallback?: string | null) {
  if (value === 'active') {
    return '启用'
  }
  if (value === 'disabled') {
    return '停用'
  }
  return fallback || value || '-'
}

/** 启用/停用下拉选项:优先 common_status 字典,加载前/失败后用兜底选项 */
export function useStatusOptions() {
  ensureStatusDictState()
  return computed(() => {
    const items = statusRef!.value
    if (items.length === 0) {
      return fallbackStatusOptions
    }
    return items
      .filter((item) => item.status !== 'disabled')
      .map((item) => ({
        value: item.itemValue,
        label: localizedDictLabel(item.itemValue, item.itemName),
      }))
  })
}

/** 状态值 → 显示文案(含兜底) */
export function useStatusLabelMap() {
  const statusOptions = useStatusOptions()
  return computed(() => new Map(statusOptions.value.map((item) => [item.value, item.label])))
}

export function statusLabel(status: string | null | undefined, map: Map<string, string>) {
  if (!status) {
    return '未设置'
  }
  return map.get(status) || localizedDictLabel(status, status)
}

/**
 * 新建表单的状态默认值:优先取字典里的 active,不要依赖数组第一个。
 * common_status 曾经把 sort_no=5 的 pending_activation 排在最前,导致新建角色/账号
 * 默认落到「待激活」;显式找 active 可以避免字典顺序变化再次引发同类问题。
 */
export function defaultStatusValue(options: Array<{ value: string }>): string {
  return options.find((item) => item.value === 'active')?.value || options[0]?.value || 'active'
}

/** 状态标签颜色:优先用 common_status 字典条目配置的 tagType,兜底沿用原有绿/灰 */
export function statusTagType(status?: string | null): DictTagType {
  if (!status) {
    return 'info'
  }
  const tagType = useDictStore().tagTypeOf('common_status', status)
  if (tagType) {
    return tagType
  }
  return status === 'active' ? 'success' : 'info'
}

export function menuTypeLabel(type?: string | null) {
  if (type === 'catalog') {
    return '目录'
  }
  return '页面'
}

/**
 * 系统各模块页的写操作开关（从原 SystemManagementView 拆分）。
 * 判定按页面功能键（sys_feature.feature_key）：任一命中即视为可维护，与按钮/表单配置同源。
 */
export function useSystemPermissions() {
  const auth = useAuthStore()
  const anyFeature = (keys: string[]) => keys.some((key) => auth.hasFeature(key))
  return computed(() => ({
    canManageMenus: anyFeature(['menu-create', 'menu-edit', 'menu-delete']),
    canManageListConfigs: anyFeature([
      'list-config-create',
      'list-config-edit',
      'list-config-copy',
      'list-config-delete',
    ]),
    canManageFormConfigs: anyFeature([
      'form-config-create',
      'form-config-edit',
      'form-config-delete',
    ]),
    canManageWorkbenches: auth.hasFeature('system_workbenches_manage'),
    canManageDataSources: anyFeature([
      'data-source-create',
      'data-source-edit',
      'data-source-delete',
    ]),
    canManageDynamicTables: auth.hasFeature('system_dynamic_tables'),
    canManageDataScopes: auth.hasFeature('system_dynamic_tables'),
    canManageAuthProviders: anyFeature([
      'auth-provider-create',
      'auth-provider-edit',
      'auth-provider-delete',
    ]),
    canManageNavigation: anyFeature(['nav-save', 'nav-create-group']),
  }))
}

/** 数据范围收窄方式中文名（与后端 DataScopeColumnMode 一致） */
export function dataScopeModeLabel(mode: string) {
  if (mode === 'DIRECT') {
    return '仅本范围'
  }
  if (mode === 'INCLUDING_NULL') {
    return '含空值（NULL 通用）'
  }
  if (mode === 'WITH_ALL_SENTINEL') {
    return '含哨兵值（全量可见）'
  }
  return mode
}

/** 机构名称回显与格式化(用户列表 institutionName 渲染用) */
export function useInstitutionDisplay() {
  const institutionMap = new Map<string, string>()

  function formatInstitution(id?: string | null) {
    if (!id) {
      return '未设置'
    }
    return institutionMap.get(id) || `机构 #${id}`
  }

  return { institutionMap, formatInstitution }
}

/**
 * 注销账号(用户管理页与小程序账号页共用):启用中的账号先停用才能注销,
 * 确认文案交代不可恢复与连带后果。成功后由调用方刷新列表。
 */
export async function deregisterUserWithConfirm(user: SystemUserSummary, reload: () => void) {
  if (user.status === 'active') {
    ElMessage.warning('该账号仍在启用中，请先停用再注销')
    return
  }

  const name = user.displayName || user.username
  try {
    await ElMessageBox.confirm(
      `确定注销账号「${name}（${user.username}）」吗?账号、角色分配与注册凭证会被删除且不可恢复;` +
        '该账号绑定的教师/学员档案保留,但会解除归属,微信绑定需重新注册。',
      '注销确认',
      { type: 'warning', confirmButtonText: '确认注销', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await deregisterSystemUser(user.id)
    ElMessage.success('账号已注销')
    reload()
  } catch (error) {
    ElMessage.error(toMessage(error, '注销失败'))
  }
}
