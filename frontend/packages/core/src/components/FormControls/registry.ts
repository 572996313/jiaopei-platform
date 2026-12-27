import type { Component } from 'vue'
import type { FormFieldConfig, FormMode } from '@cornerstone/core/components/ConfigurableList/types'
import DepartmentParentSelect from './DepartmentParentSelect.vue'
import DepartmentLeaderSelect from './DepartmentLeaderSelect.vue'

/**
 * 表单自定义控件注册表（type=custom 字段的渲染出口）。
 *
 * `type: 'custom'` 原来只能由宿主页面用 #field-<field> 具名插槽提供控件，
 * 这类页面因此甩不掉宿主代码。注册表让控件可以按名字进配置：
 * 表单字段声明 `"control": "departmentParentTree"` 后，任何宿主（包括零代码的
 * tree-list 左树模板）都能渲染出同一份控件，页面不再需要插槽转发。
 *
 * - core 内置控件在文件尾部静态注册（部门是底座能力）；
 * - 业务模块的控件在模块入口 import 副作用里调 registerFormControl 登记
 *   （与 registerListRenderer 同一套路），模块未装配时命中不了、回落插槽。
 *
 * 渲染优先级见 ConfigurableForm：先查本注册表，命中不了再回落宿主插槽，
 * 两级都没有就渲染空（配置错误会在控制台告警）。
 */

/** 注册表控件的 props 契约，与 #field-<field> 插槽作用域一致 */
export interface FormControlProps {
  field: FormFieldConfig
  model: Record<string, any>
  disabled?: boolean
  mode?: FormMode
  /** 弹窗初值：编辑态是整行数据（控件取行上冗余字段做回显兜底，如 leaderName） */
  initial?: Record<string, any>
}

const registry = new Map<string, Component>()

/** 按稳定 key 注册控件；同名重复注册以最后一次为准并告警（启动期就该暴露的配置错误） */
export function registerFormControl(key: string, component: Component) {
  const normalized = key.trim()
  if (!normalized) {
    throw new Error('表单控件注册 key 不能为空')
  }
  if (registry.has(normalized)) {
    console.warn(`[FormControls] 表单控件「${normalized}」重复注册，后者覆盖前者`)
  }
  registry.set(normalized, component)
}

export function getFormControl(key?: string | null): Component | undefined {
  const normalized = key?.trim()
  return normalized ? registry.get(normalized) : undefined
}

/* ---------------- core 内置控件（底座能力，静态注册） ---------------- */

/** 部门上级树选：候选跟所属组织走，编辑时剪掉自身子树 */
registerFormControl('departmentParentTree', DepartmentParentSelect)
/** 部门负责人选：候选是所属组织下的账号，行上 leaderName 兜底回显 */
registerFormControl('departmentLeaderSelect', DepartmentLeaderSelect)
