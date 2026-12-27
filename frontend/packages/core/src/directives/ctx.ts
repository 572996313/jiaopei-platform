import type { Directive } from 'vue'
import { registerCtxZone, unregisterCtxZone } from '@cornerstone/core/components/ContextMenu/service'
import type { ContextMenuItem } from '@cornerstone/core/components/ContextMenu/types'

/**
 * 声明式右键菜单区域：`v-ctx="{ items: () => [...] }"`。
 *
 * 元素挂 data-ctx 标记并注册 items 源，全局拦截器按 closest 从内向外解析——
 * 嵌套区域（表格行在页面里）内层完全替换外层，不做合并。适合页签、侧栏项这类
 * 静态挂点；数据驱动的动态区域（表格行）直接调 openContextMenu 更直接。
 * 菜单项的求值时机在右键打开那一刻，getter 里读到的就是当下状态。
 */
interface CtxBinding {
  items: () => ContextMenuItem[]
}

export const ctxDirective: Directive<HTMLElement, CtxBinding> = {
  mounted(el, binding) {
    el.setAttribute('data-ctx', '')
    registerCtxZone(el, binding.value.items)
  },
  unmounted(el) {
    unregisterCtxZone(el)
    el.removeAttribute('data-ctx')
  },
}
