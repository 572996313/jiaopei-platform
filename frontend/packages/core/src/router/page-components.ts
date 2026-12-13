import { defineAsyncComponent } from 'vue'
import type { Component } from 'vue'

/**
 * 菜单驱动的页面组件注册表。
 *
 * 菜单管理里「前端组件」存的是这里的 key（不是文件路径）。只有登记在这里的组件
 * 才能通过菜单配置出来；运营选组件、填参数，不再为每个页面改路由文件。
 *
 * 为什么不扫 `import.meta.glob('views/**')`：
 * 1) 构建期无法按数据库里的任意字符串动态 import；
 * 2) 会把需要复杂宿主 props 的内部页面全部暴露给运营改绑，改错就是白屏。
 *
 * 新增一种页面模板时在这里加一项（key 建后不改），并在 `props` 里声明所需参数；
 * 菜单管理会按 `props` 动态渲染输入项。
 */

export interface PageComponentPropDefinition {
  /** 传给组件的 prop 名 */
  name: string
  /** 菜单管理里显示的中文标签 */
  label: string
  required?: boolean
  /** 选项来源：list-config = 启用中的列表配置下拉；缺省为普通文本输入 */
  source?: 'list-config'
  placeholder?: string
}

export interface PageComponentDefinition {
  key: string
  label: string
  description: string
  component: Component
  props?: PageComponentPropDefinition[]
}

export const pageComponentRegistry: Record<string, PageComponentDefinition> = {
  'configurable-list': {
    key: 'configurable-list',
    label: '通用配置化列表页',
    description: '列 / 筛选 / 按钮 / 表单 / 接口全部由「列表配置」驱动，零代码',
    component: defineAsyncComponent(
      () => import('@cornerstone/core/views/ConfigurableListPage.vue')
    ),
    props: [
      {
        name: 'resourceCode',
        label: '列表配置',
        required: true,
        source: 'list-config',
        placeholder: '选择启用中的列表配置',
      },
    ],
  },
  'org-tree-list': {
    key: 'org-tree-list',
    label: '组织树 + 配置化列表',
    description:
      '左侧组织树选择范围，右侧列表由「列表配置」驱动；部门管理这类按组织隔离的树表用这个模板',
    component: defineAsyncComponent(
      () => import('@cornerstone/core/views/system/DepartmentManagementPage.vue')
    ),
    props: [
      {
        name: 'resourceCode',
        label: '列表配置',
        required: true,
        source: 'list-config',
        placeholder: '选择启用中的列表配置',
      },
    ],
  },
}

export function findPageComponentDefinition(key?: string | null) {
  const normalized = key?.trim()
  return normalized ? pageComponentRegistry[normalized] : undefined
}

/** 菜单管理「前端组件」下拉项 */
export function listPageComponentOptions() {
  return Object.values(pageComponentRegistry).map(({ key, label, description }) => ({
    key,
    label,
    description,
  }))
}
