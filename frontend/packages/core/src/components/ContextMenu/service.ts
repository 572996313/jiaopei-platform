import { ref } from 'vue'
import type { ContextMenuItem, ContextMenuOptions } from './types'

/**
 * 全站右键/锚定菜单的统一入口。
 *
 * 分工模型：组件级 handler（表格行右键、页签右键等）自己调 openContextMenu，
 * service 内部 preventDefault；兜底拦截器挂在 document 冒泡阶段，看到
 * defaultPrevented 就跳过——两层零协调成本，未来 Element Plus 组件内部的
 * contextmenu 行为（el-tree node-contextmenu 等）也不会被误杀。
 *
 * 渲染由全局单例 ContextMenuPanel（AppLayout 挂载）完成，全站同时只有一个菜单。
 */

/** 打开中的菜单状态（全站单例），Panel 按它渲染 */
export interface CtxMenuState {
  items: ContextMenuItem[] | (() => ContextMenuItem[])
  /** 菜单身份标记，透传自 ContextMenuOptions.menuId */
  menuId?: string
  title?: string
  /** 初值坐标；渲染后 Panel 会按实测尺寸收边、贴边翻转 */
  x: number
  y: number
  /** 点击关闭监听的豁免范围（点击打开菜单的入口按钮），见 ContextMenuOptions */
  ignoreClickWithin?: HTMLElement
}

export const ctxMenuState = ref<CtxMenuState | null>(null)

const MENU_MARGIN = 8

function clamp(value: number, min: number, max: number) {
  return Math.max(min, Math.min(max, value))
}

export function openContextMenu(options: ContextMenuOptions) {
  options.event?.preventDefault()
  let x: number
  let y: number
  if (options.anchor) {
    const rect = options.anchor.getBoundingClientRect()
    x = options.placement === 'bottom-end' ? rect.right : rect.left
    y = rect.bottom + 6
  } else if (options.event) {
    x = options.event.clientX
    y = options.event.clientY
  } else {
    x = options.x ?? 0
    y = options.y ?? 0
  }
  ctxMenuState.value = {
    items: options.items,
    menuId: options.menuId,
    title: options.title,
    ignoreClickWithin: options.ignoreClickWithin,
    x: clamp(x, MENU_MARGIN, window.innerWidth - MENU_MARGIN),
    y: clamp(y, MENU_MARGIN, window.innerHeight - MENU_MARGIN),
  }
}

export function closeContextMenu() {
  ctxMenuState.value = null
}

/** 菜单开着时再触发 = 关闭（「最近查看」入口的二击 toggling） */
export function toggleContextMenu(options: ContextMenuOptions) {
  if (ctxMenuState.value) {
    closeContextMenu()
    return
  }
  openContextMenu(options)
}

/* ================= 拦截开关（用户级偏好，本机 localStorage） ================= */

/**
 * 全站拦截兜底开关：true（缺省）= 右键全站接管，未注册区域弹兜底菜单；
 * false = 只有注册区域弹自定义菜单（那是功能，不是拦截的副产品），其余放行原生。
 * 「界面偏好」弹窗维护，给不习惯自定义右键的人留退路。
 */
const CTX_INTERCEPT_STORAGE_KEY = 'cornerstone-ctx-menu'

function readStoredIntercept(): boolean {
  if (typeof window === 'undefined') {
    return true
  }
  return window.localStorage.getItem(CTX_INTERCEPT_STORAGE_KEY) !== 'native'
}

export const ctxInterceptEnabled = ref(readStoredIntercept())

export function setCtxInterceptEnabled(value: boolean) {
  ctxInterceptEnabled.value = value
  window.localStorage.setItem(CTX_INTERCEPT_STORAGE_KEY, value ? 'custom' : 'native')
}

/* ================= 声明式区域注册（v-ctx 指令的底层） ================= */

type ZoneGetter = () => ContextMenuItem[]

const zoneMap = new WeakMap<HTMLElement, ZoneGetter>()

export function registerCtxZone(el: HTMLElement, getItems: ZoneGetter) {
  zoneMap.set(el, getItems)
}

export function unregisterCtxZone(el: HTMLElement) {
  zoneMap.delete(el)
}

/* ================= 全局兜底拦截器（AppLayout 装卸） ================= */

const EDITABLE_SELECTOR = 'input, textarea, [contenteditable="true"], [contenteditable=""]'

let interceptorInstalled = false
let defaultItemsGetter: (() => ContextMenuItem[]) | null = null

function handleDocumentContextMenu(event: MouseEvent) {
  // 组件级 handler（表格行/页签等）已经接管的：preventDefault 已落，不再重复处理
  if (event.defaultPrevented) {
    return
  }
  const target = event.target as HTMLElement | null
  // 声明式注册的区域：开关关着也弹（那是功能，不是拦截的副产品）
  const zoneEl = target?.closest<HTMLElement>('[data-ctx]')
  if (zoneEl) {
    const getItems = zoneMap.get(zoneEl)
    if (getItems) {
      openContextMenu({ event, items: getItems() })
    }
    return
  }
  // 开关关着：放行原生前把还开着的菜单收掉，别让它和原生菜单并存
  if (!ctxInterceptEnabled.value) {
    closeContextMenu()
    return
  }
  // 输入框只拦不弹：复制粘贴/撤销是浏览器内部能力，自定义菜单做不了，键盘快捷键都在
  if (target?.closest(EDITABLE_SELECTOR)) {
    event.preventDefault()
    return
  }
  const items = defaultItemsGetter?.() ?? []
  if (!items.length) {
    return
  }
  openContextMenu({ event, items })
}

/** AppLayout onMounted 调用；getDefaultItems 返回空白处的兜底菜单项 */
export function installCtxInterceptor(getDefaultItems: () => ContextMenuItem[]) {
  defaultItemsGetter = getDefaultItems
  if (!interceptorInstalled) {
    document.addEventListener('contextmenu', handleDocumentContextMenu)
    interceptorInstalled = true
  }
}

export function uninstallCtxInterceptor() {
  if (interceptorInstalled) {
    document.removeEventListener('contextmenu', handleDocumentContextMenu)
    interceptorInstalled = false
  }
  defaultItemsGetter = null
}
