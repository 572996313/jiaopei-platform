import type {
  FeatureApiView,
  FeatureEndpointView,
  FeaturePage,
  FeatureView,
} from '@cornerstone/core/api/system'

/**
 * 页面功能维护页的纯模型逻辑：左侧页面分组、接口目录分组过滤、失效接口合并与表单初始值。
 *
 * <p>从 FeatureManagementView.vue 抽出，全部是无副作用纯函数；页面/弹窗只把响应式
 * 数据传进来再包一层 computed。</p>
 */

export interface FeaturePageGroup {
  id: string
  name: string
  pages: FeaturePage[]
}

export interface EndpointGroup {
  key: string
  label: string
  endpoints: FeatureEndpointView[]
}

export interface FeatureForm {
  featureName: string
  description: string
  sensitive: boolean
  sortNo: number
  status: string
  remark: string
}

export function emptyFeatureForm(): FeatureForm {
  return {
    featureName: '',
    description: '',
    sensitive: false,
    sortNo: 0,
    status: 'active',
    remark: '',
  }
}

/** 左侧页面清单：后端按分组顺序返回，这里把连续同组的页面聚成一簇并按关键词过滤 */
export function buildFeaturePageGroups(
  pages: FeaturePage[],
  keyword: string
): FeaturePageGroup[] {
  const word = keyword.trim().toLowerCase()
  const groups: FeaturePageGroup[] = []
  for (const page of pages) {
    if (
      word &&
      !page.menuName.toLowerCase().includes(word) &&
      !page.menuCode.toLowerCase().includes(word)
    ) {
      continue
    }
    const groupId = page.groupId || page.menuId
    const current = groups[groups.length - 1]
    if (current && current.id === groupId) {
      current.pages.push(page)
      continue
    }
    groups.push({
      id: groupId,
      name: page.groupName || page.menuName,
      pages: [page],
    })
  }
  return groups
}

/** 单页成组（无分组名）时不渲染分组标题、行也不缩进 */
export function isStandaloneGroup(group: FeaturePageGroup) {
  return group.pages.length === 1 && group.pages[0].menuId === group.id
}

/** 编辑时把已失效的历史接口补进列表，避免它悄悄占着授权却无法取消 */
export function mergeStaleEndpoints(
  endpoints: FeatureEndpointView[],
  feature: FeatureView | null
): FeatureEndpointView[] {
  const known = new Set(endpoints.map((endpoint) => endpoint.handlerKey))
  const stale: FeatureEndpointView[] = (feature?.apis ?? [])
    .filter((api) => !api.resourceCode && !known.has(api.handlerKey))
    .map((api: FeatureApiView) => ({
      handlerKey: api.handlerKey,
      httpMethod: api.httpMethod,
      path: api.path || '（接口已不存在）',
      summary: api.summary,
      controllerName: api.controllerName || '已失效接口',
      moduleLabel: '已失效接口',
      write: null,
      boundFeatureNames: [],
    }))
  return [...stale, ...endpoints]
}

export function matchMethod(endpoint: FeatureEndpointView, filter: string) {
  if (!filter) {
    return true
  }
  if (filter === 'WRITE') {
    return endpoint.write === true
  }
  return endpoint.httpMethod === filter
}

export function matchEndpointKeyword(endpoint: FeatureEndpointView, keyword: string) {
  if (!keyword) {
    return true
  }
  return [endpoint.path, endpoint.summary, endpoint.controllerName, endpoint.moduleLabel]
    .filter(Boolean)
    .some((value) => String(value).toLowerCase().includes(keyword))
}

/** 接口目录按「模块 · 控制器」聚簇；只看已选与关键词/方法过滤在这里统一处理 */
export function buildEndpointGroups(
  allEndpoints: FeatureEndpointView[],
  options: {
    selectedHandlerKeys: string[]
    selectedOnly: boolean
    keyword: string
    methodFilter: string
  }
): EndpointGroup[] {
  const keyword = options.keyword.trim().toLowerCase()
  const groups: EndpointGroup[] = []
  for (const endpoint of allEndpoints) {
    if (
      options.selectedOnly &&
      !options.selectedHandlerKeys.includes(endpoint.handlerKey)
    ) {
      continue
    }
    if (!matchMethod(endpoint, options.methodFilter) || !matchEndpointKeyword(endpoint, keyword)) {
      continue
    }
    const label = [endpoint.moduleLabel, endpoint.controllerName].filter(Boolean).join(' · ')
    const key = label || '其他接口'
    const current = groups[groups.length - 1]
    if (current && current.key === key) {
      current.endpoints.push(endpoint)
      continue
    }
    groups.push({ key, label: key, endpoints: [endpoint] })
  }
  return groups
}

/** 接口行左侧方法徽标的配色 class */
export function methodClass(method: string) {
  const value = (method || '').toUpperCase()
  if (value.includes('DELETE')) {
    return 'danger'
  }
  if (value.includes('POST')) {
    return 'primary'
  }
  if (value.includes('PUT') || value.includes('PATCH')) {
    return 'warning'
  }
  if (value.includes('GET')) {
    return 'success'
  }
  return 'info'
}

/** 已选清单里 el-tag 的 type（与 methodClass 同口径，但取值是 el-tag 类型） */
export function methodTagType(
  method: string
): 'success' | 'primary' | 'warning' | 'danger' | 'info' {
  return methodClass(method) as 'success' | 'primary' | 'warning' | 'danger' | 'info'
}
