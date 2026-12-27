import type { Component } from 'vue'

/**
 * 右键/锚定菜单项（全站统一，ContextMenuPanel 渲染）。
 * onClick 在点击时刻执行，执行后菜单默认关闭（keepOpen 除外）。
 */
export interface ContextMenuItem {
  key: string
  label: string
  icon?: Component
  /** 危险动作（删除/下线一类）：红色文字 */
  danger?: boolean
  disabled?: boolean
  /** 禁用原因悬浮说明 */
  disabledTip?: string
  /** 该项上方加一条分隔线 */
  divided?: boolean
  /** 点击后不关菜单（如收藏排序的上移/下移，连点可以一格一格挪） */
  keepOpen?: boolean
  /** 已打开标记（最近查看里点它是切过去，不是新开一页——前面点个圆点区分） */
  marked?: boolean
  onClick?: () => void | Promise<void>
}

/**
 * items 支持静态数组或 getter：getter 形式在菜单开着期间每次渲染重新求值，
 * keepOpen 连点（上移/下移挪动收藏）后 disabled 状态跟着实时变。
 */
export type ContextMenuItemsSource = ContextMenuItem[] | (() => ContextMenuItem[])

/** 锚定元素的弹出方位（「最近查看」菜单右对齐挂在入口下方） */
export type ContextMenuPlacement = 'bottom-start' | 'bottom-end'

export interface ContextMenuOptions {
  /** 菜单项（静态数组或 getter，见 ContextMenuItemsSource） */
  items: ContextMenuItemsSource
  /** 菜单身份标记：调用方（如入口按钮的高亮态）按它判断"开着的是不是我的菜单" */
  menuId?: string
  /** 标题行（只读，如窄栏右键菜单顶部的页面名） */
  title?: string
  /** 右键事件：坐标取鼠标位置，并 preventDefault 拦掉原生菜单 */
  event?: MouseEvent
  /** 直接给坐标（不经事件），与 anchor 互斥 */
  x?: number
  y?: number
  /** 锚定元素：不跟鼠标，挂在元素指定方位下（最近查看入口） */
  anchor?: HTMLElement
  placement?: ContextMenuPlacement
  /**
   * 点击打开菜单的场景（如「最近查看」入口）：入口按钮自身那一击在冒泡到 document
   * 时会撞上"点菜单外关闭"的监听，把它传进来即可豁免——否则菜单开了立即被关。
   */
  ignoreClickWithin?: HTMLElement
}
