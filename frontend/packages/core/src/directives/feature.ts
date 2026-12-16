import type { Directive, DirectiveBinding } from 'vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'

/**
 * 按钮按页面功能显隐：`v-feature="'system_users-user-create'"`。
 *
 * <p>业务在「页面功能」里维护功能键后，前端按钮直接引用功能键，不再依赖权限码。
 * 与 v-permission 一样只负责隐藏，不是安全边界；接口仍由后端按功能绑定拦截。</p>
 */
function resolveFeatureKeys(value: unknown): string[] {
  if (typeof value === 'string') {
    return value
      .split(/[,\s]+/)
      .map((key) => key.trim())
      .filter(Boolean)
  }
  if (Array.isArray(value)) {
    return value
      .filter((key): key is string => typeof key === 'string')
      .map((key) => key.trim())
      .filter(Boolean)
  }
  return []
}

function applyFeature(el: HTMLElement, binding: DirectiveBinding) {
  const keys = resolveFeatureKeys(binding.value)
  const allowed = keys.length === 0 || keys.some((key) => useAuthStore().hasFeature(key))
  if (allowed) {
    el.style.display = el.dataset.featureDisplay ?? ''
    delete el.dataset.featureDisplay
    return
  }
  if (el.dataset.featureDisplay === undefined) {
    el.dataset.featureDisplay = el.style.display
  }
  el.style.display = 'none'
}

export const featureDirective: Directive<HTMLElement, unknown> = {
  mounted: applyFeature,
  updated: applyFeature,
}