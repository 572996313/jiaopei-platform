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
  /**
   * list-config 下拉只列全量列表（显式 paged=false）的配置。
   * 左树这类必须全量取数的参数用它，把「选了分页配置」这类组合在选的时候就排除掉；
   * 仍允许手输（allow-create），运行时 TreeListPage 的维护提示是同一契约的兜底。
   */
  fullListOnly?: boolean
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
  /**
   * `org-tree-list`（组织树 + 配置化列表，部门管理旧宿主）已于 2026-12-27 退役：
   * 部门管理随迁移（app V227 / core V194）切到 tree-list + 表单控件注册表，
   * 这里不再保留条目——残留引用它的菜单行会落到 MenuDrivenPage 的
   * 「前端组件未注册」兜底提示，按提示改绑 tree-list 即可。
   */
  'tree-list': {
    key: 'tree-list',
    label: '左树 + 配置化列表',
    description:
      '左侧树选择范围节点，右侧列表由「列表配置」驱动，零宿主代码。左树数据也来自一个全量列表配置（行带 id/parentId），组织树、部门树等都能当左树；选中节点经参数名下发给右侧列表',
    component: defineAsyncComponent(() => import('@cornerstone/core/views/TreeListPage.vue')),
    props: [
      {
        name: 'resourceCode',
        label: '列表配置',
        required: true,
        source: 'list-config',
        placeholder: '选择启用中的列表配置',
      },
      {
        name: 'treeResourceCode',
        label: '左树列表配置',
        required: true,
        source: 'list-config',
        fullListOnly: true,
        placeholder: '选择作为左树的全量列表配置（行带 id/parentId）',
      },
      {
        name: 'treeParamKey',
        label: '选中节点参数名',
        required: true,
        placeholder: '如 institutionId，右侧接口必须消费该参数',
      },
      {
        name: 'treeTitle',
        label: '左树标题',
        placeholder: '缺省取左树资源的资源名',
      },
      {
        name: 'treeFollowInstitution',
        label: '跟随机构芯片',
        placeholder: '填 true 开启（仅左树是组织树时有意义）',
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
