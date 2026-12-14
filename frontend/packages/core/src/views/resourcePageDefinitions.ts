/**
 * 通用配置化列表页（ConfigurableListPage.vue）的宿主扩展表。
 *
 * 常规 CRUD 页面（列表/查询/按钮/表单/接口/payload/行规则/页面壳/弹窗壳）
 * 全部由 sys_list_config 的 JSON 列驱动，不需要在这里登记。
 * 文件管理的下载与孤儿文件清理也已收敛为内置 actionType
 * （download / request），底座页面（操作日志、系统参数、文件管理）
 * 都是零宿主业务代码。
 *
 * 只有「配置装不下」的能力才登记到这里：
 *   - fixedParams 这类机构/校区安全范围（必须按当前登录上下文计算）；
 *   - 跨字段校验、自定义多表/工作区弹窗、复杂业务动作处理器；
 *   - 表单 optionsLoader 需要的业务数据源上下文。
 *
 * 两类来源：
 *   1) 底座自己的页面（如组织架构）直接写在本文件的 builtinResourcePageDefinitions；
 *   2) 业务模块的页面（班型/教室等）经 extension/resource-pages.ts 的
 *      registerResourcePageDefinition 登记——底座不能反向 import 业务包，
 *      所以模块在入口处登记，这里按 resourceCode 合并查表。
 */
import { deleteInstitution } from '@cornerstone/core/api/tenant'
import { updateCodeRule, type CodeRuleUpdatePayload } from '@cornerstone/core/api/system'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { invalidateEnabledCodeResources } from '@cornerstone/core/composables/use-code-rules'
import { getContributedResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
import type { ResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
import OrganizationParentSelect from './system/OrganizationParentSelect.vue'
import CodeRulePreviewField from './system/CodeRulePreviewField.vue'

export type { ResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'

/** 底座自带的页面定义（业务模块的页面走 registerResourcePageDefinition 登记） */
const builtinResourcePageDefinitions: Record<string, ResourcePageDefinition> = {
  'system-organizations': {
    /** 上级组织需要树形下拉 + 编辑时剪自身子树，普通 select 装不下 */
    fieldSlots: { parentId: OrganizationParentSelect },
    crud: () => {
      const institutionStore = useInstitutionStore()
      return {
        // 组织架构页的提示沿用旧页口径：「组织已删除」
        resourceName: '组织',
        deleteApi: async (id) => {
          await deleteInstitution(String(id))
          // 删的是当前机构：loadInstitutions 在 loaded 为真时直接返回，必须先 reset 才能重新拉取，
          // 否则顶栏机构芯片会指向一个已经删掉的机构
          if (String(institutionStore.currentInstitutionId ?? '') === String(id)) {
            institutionStore.reset()
            await institutionStore.loadInstitutions()
          }
        },
      }
    },
  },
  'system-code-rules': {
    /** 「编号形态」预览：按当前表单值实时拼出，配置装不下 */
    fieldSlots: { preview: CodeRulePreviewField },
    crud: () => ({
      resourceName: '编号规则',
      // 接口按资源码 upsert（id 可能为空），行标识一律取 resourceCode
      rowKey: 'resourceCode',
      formatRowName: (row) => String(row?.label || row?.resourceCode || '该规则'),
      /**
       * 表单预填：配置过的用生效值，没配置过的用代码登记的默认值。
       * 生效值与默认值是两份数据，不能拿「空串」当「没配」的哨兵——分隔符与日期段的空串本身合法。
       */
      buildInitial: (_mode, row) => {
        const r = row ?? {}
        const configured = Boolean(r.configured)
        return {
          enabled: configured ? Boolean(r.enabled) : false,
          prefix: configured ? (r.prefix ?? '') : (r.defaultPrefix ?? ''),
          separator: configured ? (r.separator ?? '') : (r.defaultSeparator ?? ''),
          datePattern: configured ? (r.datePattern ?? '') : (r.defaultDatePattern ?? ''),
          serialLength: configured
            ? Number(r.serialLength ?? 3)
            : Number(r.defaultSerialLength ?? 3),
          remark: r.remark ?? '',
        }
      },
      buildUpdatePayload: (form) => ({
        enabled: Boolean(form.enabled),
        prefix: String(form.prefix ?? '').trim(),
        separator: form.separator ?? '',
        datePattern: form.datePattern ?? '',
        serialLength: Number(form.serialLength ?? 3),
        remark: String(form.remark ?? '').trim() || null,
      }),
      updateApi: async (id, payload) => {
        await updateCodeRule(id, payload as CodeRuleUpdatePayload)
        // 各新增页「生成」按钮的显隐读的是模块级缓存，改完规则要让它失效
        invalidateEnabledCodeResources()
      },
    }),
  },
}

/**
 * 资源编码 → 宿主扩展；未登记的页面按「配置即可用」处理。
 * 先查底座内置，再查业务模块登记；模块未装配时自然查不到，按零宿主处理。
 */
export function resolveResourcePageDefinition(
  resourceCode: string
): ResourcePageDefinition | undefined {
  return builtinResourcePageDefinitions[resourceCode] ?? getContributedResourcePageDefinition(resourceCode)
}

/** 兼容旧引用：底座内置部分（业务模块贡献的在运行期经 resolver 合并） */
export const resourcePageDefinitions = builtinResourcePageDefinitions
