/**
 * 通用配置化列表页（ConfigurableListPage.vue）的宿主扩展表。
 *
 * 常规 CRUD 页面（列表/查询/按钮/表单/接口/payload/行规则/页面壳/弹窗壳）
 * 全部由 sys_list_config 的 JSON 列驱动，不需要在这里登记。
 * 文件管理的下载与孤儿文件清理也已收敛为内置 actionType
 * （download / request），当前底座页面（操作日志、系统参数、文件管理）
 * 都是零宿主业务代码。
 *
 * 只有「配置装不下」的能力才登记到这里：
 *   - fixedParams 这类机构/校区安全范围（必须按当前登录上下文计算）；
 *   - 跨字段校验、自定义多表/工作区弹窗、复杂业务动作处理器；
 *   - 表单 optionsLoader 需要的业务数据源上下文。
 *
 * 接入业务模块后建议按模块拆成「模块 index.ts 导出 definitions、模板合并」，
 * 避免本文件膨胀成 god file。
 */
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'

export interface ResourcePageDefinition {
  /** 宿主侧 CRUD 实现；静态对象或读取响应式范围参数的工厂函数 */
  crud?: CrudPageOptions | (() => CrudPageOptions)
  /** 表单 optionsLoader 数据源 */
  formContext?: () => RenderContext
  /** 列表渲染上下文（机构名称映射、查询下拉数据源等） */
  listContext?: () => RenderContext
  /** 页面挂载后的预热（如状态字典加载） */
  onMounted?: () => void | Promise<void>
}

/** 资源编码 → 宿主扩展；未登记的页面按「配置即可用」处理 */
export const resourcePageDefinitions: Record<string, ResourcePageDefinition> = {}
