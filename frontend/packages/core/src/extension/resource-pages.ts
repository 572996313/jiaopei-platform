import type { Component } from 'vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'

/**
 * 通用配置化列表页（ConfigurableListPage.vue）的「资源页定义」扩展点。
 *
 * <p>零宿主逻辑的页面（列/查询/按钮/表单/接口全部落在 sys_list_config 与 sys_form_config）
 * 不需要登记任何定义，菜单节点选「通用配置化列表页」、填 resourceCode 即可。</p>
 *
 * <p>但有些页面「配置装不下」：机构/校区范围参数（fixedParams 必须按登录上下文算）、
 * 跨字段校验、payload 里要补安全范围、动态下拉控件等。这类页面仍用同一个
 * ConfigurableListPage 模板渲染，只是由业务模块在入口处调用本函数登记一份定义，
 * 由模板按 resourceCode 查表补齐——底座不认识具体业务，业务模块也不必再写一个薄 .vue。</p>
 *
 * <p>登记发生在模块入口被 import 时（壳工程 modules.ts 的装配副作用），与其它扩展点一致。</p>
 */
export interface ResourcePageDefinition {
  /** 宿主侧 CRUD 实现；静态对象或读取响应式范围参数的工厂函数 */
  crud?: CrudPageOptions | (() => CrudPageOptions)
  /** 表单 optionsLoader 数据源 */
  formContext?: () => RenderContext
  /** 列表渲染上下文（机构名称映射、查询下拉数据源等） */
  listContext?: () => RenderContext
  /** 页面挂载后的预热（如机构/校区清单加载） */
  onMounted?: () => void | Promise<void>
  /**
   * 字段级自定义控件：键为表单 field，组件渲染到 ConfigurableForm 的 #field-<field>。
   * 用于自定义控件（type=custom）这类配置表达不了、但只服务单个字段的交互。
   */
  fieldSlots?: Record<string, Component>
  /**
   * 页面就绪闸门：返回 false 时不挂载列表、只显示 notReadyText。
   * 用于「机构未落定就取数会跨机构」的页面（如班型：接口 institutionId 为空会返回全部机构）。
   * 返回 true 或缺省即直接挂载。读取的必须是登录态/范围 store，不能是路由查询参数。
   */
  ready?: () => boolean
  /** ready 为 false 时的空态文案，缺省「请先选择机构范围」 */
  notReadyText?: string
}

const contributedDefinitions = new Map<string, ResourcePageDefinition>()

/** 业务模块登记一份资源页定义（按 resourceCode 覆盖同键） */
export function registerResourcePageDefinition(
  resourceCode: string,
  definition: ResourcePageDefinition
) {
  contributedDefinitions.set(resourceCode, definition)
}

/** 读取业务模块贡献的定义；未登记返回 undefined */
export function getContributedResourcePageDefinition(
  resourceCode: string
): ResourcePageDefinition | undefined {
  return contributedDefinitions.get(resourceCode)
}
