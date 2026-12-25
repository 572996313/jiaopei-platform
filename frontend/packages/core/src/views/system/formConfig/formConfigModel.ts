import { templateForMode } from '@cornerstone/core/components/FormConfigDesigner/types'
import type {
  FeaturePage,
  FormConfigContainer,
  FormConfigMode,
  FormConfigSummary,
  ListConfigOption,
} from '@cornerstone/core/api/system'

/**
 * 表单配置页的纯模型逻辑：模式选项、表单初始值、功能键拆分、复制建议键与功能键候选。
 *
 * <p>从 FormConfigManagementView.vue 抽出，不依赖页面响应式状态。</p>
 */

export const MODE_OPTIONS: Array<{ value: FormConfigMode; label: string }> = [
  { value: 'view', label: '只读详情' },
  { value: 'create', label: '新增' },
  { value: 'edit', label: '编辑' },
  { value: 'action', label: '业务动作' },
  { value: 'dialog', label: '列表弹窗' },
]

const MODE_LABELS = new Map(MODE_OPTIONS.map((item) => [item.value, item.label]))

export interface FormState {
  formKey: string
  formName: string
  groupName: string
  resourceCode: string
  mode: FormConfigMode
  container: FormConfigContainer
  configJson: string
  submitPermission: string
  submitFeatureKeys: string[]
  status: string
  sortNo: number
  remark: string
}

export function splitFeatureKeys(raw?: string | null): string[] {
  return (raw || '')
    .split(',')
    .map((key) => key.trim())
    .filter(Boolean)
}

export function emptyForm(mode: FormConfigMode): FormState {
  return {
    formKey: '',
    formName: '',
    groupName: '',
    resourceCode: '',
    mode,
    container: 'dialog',
    configJson: templateForMode(mode),
    submitPermission: '',
    submitFeatureKeys: [],
    status: 'active',
    sortNo: 0,
    remark: '',
  }
}

export function modeLabel(mode: string) {
  return MODE_LABELS.get(mode as FormConfigMode) ?? mode
}

export function modeTagType(mode: string): 'info' | 'warning' | 'primary' {
  if (mode === 'view') {
    return 'info'
  }
  if (mode === 'action') {
    return 'warning'
  }
  return 'primary'
}

export function fieldCount(row: FormConfigSummary) {
  try {
    const parsed = JSON.parse(row.configJson)
    return Array.isArray(parsed?.fields) ? parsed.fields.length : 0
  } catch {
    return 0
  }
}

/** 复制到新增弹窗：表单键给一个建议值，仍要求用户确认后再保存 */
export function suggestCopyKey(formKey: string): string {
  const suffix = '-copy'
  const base = formKey.slice(0, Math.max(0, 80 - suffix.length))
  return `${base}${suffix}`
}

/** 切换模式时，若 JSON 还是未改动的示例，就返回新模式对应的模板；已手动改过返回 null */
export function templateForUntouchedMode(configJson: string, mode: FormConfigMode): string | null {
  const current = configJson.trim()
  const untouched =
    !current || MODE_OPTIONS.some((item) => templateForMode(item.value).trim() === current)
  return untouched ? templateForMode(mode) : null
}

/** 提交按钮功能键可选项：按表单所属资源反查页面，再取该页启用功能；找不到页面时给全量兜底 */
export function buildSubmitFeatureOptions(
  featurePages: FeaturePage[],
  listConfigOptions: ListConfigOption[],
  resourceCode: string
): Array<{ key: string; name: string }> {
  const code = resourceCode.trim()
  const menuCode = code
    ? listConfigOptions.find((item) => item.resourceCode === code)?.menuCode
    : null
  const page = menuCode ? featurePages.find((item) => item.menuCode === menuCode) : null
  const source = page
    ? page.features.map((feature) => ({ ...feature, pageName: page.menuName }))
    : featurePages.flatMap((item) =>
        item.features.map((feature) => ({ ...feature, pageName: item.menuName }))
      )
  const seen = new Set<string>()
  return source
    .filter((feature) => feature.status === 'active' && feature.featureKey)
    .filter((feature) => (seen.has(feature.featureKey) ? false : seen.add(feature.featureKey)))
    .map((feature) => ({
      key: feature.featureKey,
      name: page ? feature.featureName : `${feature.pageName}·${feature.featureName}`,
    }))
}
