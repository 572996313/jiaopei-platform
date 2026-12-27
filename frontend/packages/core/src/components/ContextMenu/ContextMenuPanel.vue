<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useZIndex } from 'element-plus'
import { ctxMenuState, closeContextMenu } from './service'
import type { ContextMenuItem } from './types'

/**
 * 全站右键/锚定菜单的全局单例（AppLayout 挂载，Teleport 到 body）。
 * 只负责渲染 service 的状态：定位、翻转、关闭监听、键盘导航。
 * 菜单内容来自各注册区域（service.openContextMenu 的调用方）。
 */
const route = useRoute()
const { nextZIndex } = useZIndex()

const state = ctxMenuState

/** getter 形式的 items 在开着期间每次渲染重新求值（keepOpen 连点后 disabled 跟着变） */
const items = computed<ContextMenuItem[]>(() => {
  const source = state.value?.items
  return typeof source === 'function' ? source() : (source ?? [])
})

const panelRef = ref<HTMLElement | null>(null)
/** 渲染后实测调整过的落点；初值取指针/锚点位置 */
const pos = ref({ x: 0, y: 0 })
const zIndex = ref(2000)

const MENU_MARGIN = 8

watch(
  state,
  async (next) => {
    if (!next) {
      return
    }
    pos.value = { x: next.x, y: next.y }
    zIndex.value = nextZIndex()
    await nextTick()
    const el = panelRef.value
    if (!el) {
      return
    }
    const { offsetWidth: w, offsetHeight: h } = el
    let { x, y } = pos.value
    // 右缘/下缘放不下：整体向左/向上翻（翻转后仍收边，极端窄口也能落在屏内）
    if (x + w > window.innerWidth - MENU_MARGIN) {
      x -= w
    }
    if (y + h > window.innerHeight - MENU_MARGIN) {
      y -= h
    }
    pos.value = {
      x: Math.max(MENU_MARGIN, Math.min(x, window.innerWidth - w - MENU_MARGIN)),
      y: Math.max(MENU_MARGIN, Math.min(y, window.innerHeight - h - MENU_MARGIN)),
    }
    // 键盘路径：打开即聚焦面板，Esc/方向键才有落点
    el.focus({ preventScroll: true })
  },
  { flush: 'post' }
)

function onDocumentClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  // 菜单内的点击交给菜单项自己的 onClick；点击打开菜单的入口按钮（ignoreClickWithin）
  // 那一击也豁免，否则「最近查看」这类点开的菜单会被同一次点击立即关掉
  if (target?.closest('.ctx-menu-panel')) {
    return
  }
  if (state.value?.ignoreClickWithin?.contains(target ?? null)) {
    return
  }
  closeContextMenu()
}

function onDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    closeContextMenu()
    return
  }
  // 方向键在可用项之间移动（基础版扁平列表，不做子菜单/首字母跳转）
  if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') {
    return
  }
  const buttons = [
    ...(panelRef.value?.querySelectorAll<HTMLButtonElement>('.ctx-menu-item:not(:disabled)') ?? []),
  ]
  if (!buttons.length) {
    return
  }
  event.preventDefault()
  const index = buttons.indexOf(document.activeElement as HTMLButtonElement)
  const step = event.key === 'ArrowDown' ? 1 : -1
  const next = Math.max(0, Math.min(buttons.length - 1, (index < 0 ? 0 : index) + step))
  buttons[next]?.focus()
}

function onDocumentScroll(event: Event) {
  // 菜单自身可滚（最近查看项多时定高滚动），那份滚动不该把菜单关掉
  if ((event.target as HTMLElement | null)?.closest?.('.ctx-menu-panel')) {
    return
  }
  closeContextMenu()
}

function addDocListeners() {
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onDocumentKeydown)
  document.addEventListener('scroll', onDocumentScroll, { capture: true, passive: true })
}

function removeDocListeners() {
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onDocumentKeydown)
  document.removeEventListener('scroll', onDocumentScroll, { capture: true })
}

watch(
  state,
  (next, prev) => {
    if (next && !prev) {
      addDocListeners()
    } else if (!next && prev) {
      removeDocListeners()
    }
  },
  { flush: 'post' }
)

// 页签/路由切换（AppLayout 是 KeepAlive 常驻，切页不卸载任何东西）主动关菜单，防悬空
watch(
  () => route.path,
  () => {
    if (state.value) {
      closeContextMenu()
    }
  }
)

onUnmounted(removeDocListeners)

/** 点击菜单项：先关再执行（keepOpen 除外），执行器同步抛错也不至于落到未处理 Promise */
function runItem(item: ContextMenuItem) {
  if (item.disabled) {
    return
  }
  if (!item.keepOpen) {
    closeContextMenu()
  }
  void Promise.resolve()
    .then(item.onClick)
    .catch((error) => {
      console.error('[ContextMenu] 菜单动作执行失败', error)
    })
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="state"
      ref="panelRef"
      class="ctx-menu-panel"
      role="menu"
      tabindex="-1"
      :style="{ left: `${pos.x}px`, top: `${pos.y}px`, zIndex }"
      @contextmenu.prevent
    >
      <div v-if="state.title" class="ctx-menu-title">{{ state.title }}</div>
      <template v-for="item in items" :key="item.key">
        <div v-if="item.divided" class="ctx-menu-divider" role="separator" />
        <button
          type="button"
          role="menuitem"
          class="ctx-menu-item"
          :class="{ 'is-danger': item.danger, 'is-marked': item.marked }"
          :disabled="item.disabled"
          :title="item.disabled ? item.disabledTip : undefined"
          @click="runItem(item)"
        >
          <el-icon v-if="item.icon" class="ctx-menu-icon">
            <component :is="item.icon" />
          </el-icon>
          <span class="ctx-menu-item-label">{{ item.label }}</span>
        </button>
      </template>
      <div v-if="!items.length" class="ctx-menu-empty">没有可用的动作</div>
    </div>
  </Teleport>
</template>
