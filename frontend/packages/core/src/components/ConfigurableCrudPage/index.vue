<template>
  <!--
    bare=true:不套页面壳(education-page + panel-card),两层包裹退化成 display:contents,
    列表直接成为宿主卡片的 flex 子项。供宿主把两张同类列表并排放进自己的卡片里
    (如校区与学期),避免卡片里再套一层留白。
  -->
  <section :class="bare ? 'configurable-crud-bare' : 'education-page'">
    <article :class="bare ? 'configurable-crud-bare' : 'panel-card education-panel'">
      <!--
        配置化列表服务的是"一屏一张表"的页面,页头 h1 已经取了菜单名,这里不再重复标题,
        也不显示条数(分页数由分页器承担,不分页的表体量小)。
        "怎么生效"这一类说明行由 ConfigurableList 并进它的主操作按钮行(同一行左按钮右说明),
        所以这里不再单独渲染一行。
      -->
      <ConfigurableList
        ref="listRef"
        :resource-code="resourceCode"
        :context="listContext"
        :actions="resolvedActions"
        :empty-text="config?.page.emptyText ?? '暂无数据'"
        :note="config?.page.description ?? ''"
        :query-conditions="activeCrud?.queryConditions"
        :fixed-params="activeCrud?.fixedParams ?? {}"
        :row-selectable="rowSelectable"
        :actions-width="activeCrud?.actionsWidth ?? 0"
        :row-key="activeCrud?.rowKey ?? 'id'"
        @loaded="emit('loaded', $event)"
      >
        <!-- 只转发宿主真正提供的行内扩展插槽。无条件声明 #row-extra 会让
             ConfigurableList 的 $slots['row-extra'] 恒为真,即使本页没有任何行内动作,
             也会渲染出一列空的「操作」列——行内按钮上移工具栏后尤其明显。 -->
        <template v-for="name in forwardRowSlots" :key="name" #[name]="slotProps">
          <slot :name="name" v-bind="slotProps ?? {}" />
        </template>
      </ConfigurableList>
    </article>

    <!-- 内置新增/编辑弹窗(由 dialog_json 驱动文案/宽度) -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" :width="dialogWidth">
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-alert
        v-if="dialogFormError"
        :title="dialogFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <div v-if="dialogFormLoading" class="dialog-form-loading">表单加载中…</div>

      <ConfigurableForm
        v-else-if="!dialogFormError"
        ref="formRef"
        :resource-code="dialogFormKey ? '' : resourceCode"
        :definition="dialogFormDefinition ?? undefined"
        :mode="mode"
        :initial="initialForForm"
        :context="formContext"
        :on-field-change="onFieldChange"
      >
        <!-- 转发宿主的字段级具名插槽(如 #field-permissionCodes)到 ConfigurableForm。
             forwardFieldSlots 是数组,数组 v-for 第二变量为下标,遍历须用单变量取插槽名 -->
        <template v-for="name in forwardFieldSlots" :key="name" #[name]="slotProps">
          <slot :name="name" v-bind="slotProps ?? {}" />
        </template>
      </ConfigurableForm>

      <template #footer>
        <el-button @click="cancel">{{ dialogSafe.cancelText }}</el-button>
        <el-button
          type="primary"
          :loading="submitting"
          :disabled="dialogFormLoading || Boolean(dialogFormError)"
          @click="submit"
        >
          {{ dialogSafe.submitText }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useSlots } from 'vue'
import { ElMessage } from 'element-plus'
import ConfigurableList from '@cornerstone/core/components/ConfigurableList/index.vue'
import ConfigurableForm from '@cornerstone/core/components/ConfigurableForm/index.vue'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { useFormSurfaceStore } from '@cornerstone/core/stores/formSurface'
import { useCrudModal } from '@cornerstone/core/composables/useCrudModal'
import { toMessage as defaultToMessage } from '@cornerstone/core/utils/error'
import {
  parseFormSurfaceConfig,
  toFormPageConfig,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type {
  ActionHandler,
  FormFieldConfig,
  FormPageConfig,
} from '@cornerstone/core/components/ConfigurableList/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import { buildBatchDeleteHandler, buildDeleteHandler, buildToggleStatusHandler } from './actions'
import { buildConfigCrud, compileRowRule } from './configCrud'
import { parsePageConfig } from './types'
import type { CrudActionConfigExt, CrudPageConfig, CrudPageOptions } from './types'

const props = defineProps<{
  /** 列表/表单配置资源编码,如 system-users */
  resourceCode: string
  /** 列表渲染上下文(机构名称映射、查询下拉数据源、业务数据目录) */
  listContext?: RenderContext
  /** 表单 optionsLoader 数据源上下文 */
  formContext?: RenderContext
  /** 表单字段联动回调(如机构变化刷新下级下拉),透传给 ConfigurableForm */
  onFieldChange?: Record<string, (form: Record<string, any>, field: FormFieldConfig) => void>
  /** 资源 CRUD 实现画像:api / payload 组装 / 内置动作(含 extraActions 覆盖) */
  crud?: CrudPageOptions
  /**
   * 裸模式:不套页面壳(education-page + panel-card),两层包裹退化成 display:contents,
   * 列表与弹窗直接成为宿主卡片的子项。用于把两张同类列表并排放进宿主自己的卡片(如校区与学期)。
   */
  bare?: boolean
}>()

const bare = computed(() => props.bare === true)

const listConfigStore = useListConfigStore()
const formConfigStore = useFormConfigStore()
const formSurface = useFormSurfaceStore()
const slots = useSlots()

/** 列表每次取数后转发给宿主(如把本页学员记进名称缓存) */
const emit = defineEmits<{
  loaded: [
    payload: {
      total: number
      records: Record<string, any>[]
      aggregates: Record<string, number | string | null> | null
    },
  ]
}>()

const listRef = ref<InstanceType<typeof ConfigurableList> | null>(null)
const formRef = ref<InstanceType<typeof ConfigurableForm> | null>(null)
const config = ref<CrudPageConfig | null>(null)

/** dialog_json.formKey 指向的弹窗字段定义；为空时回退旧的 form_json */
const dialogFormKey = computed(() => config.value?.dialog.formKey || '')
const dialogFormDefinition = ref<FormPageConfig | null>(null)
const dialogFormLoading = ref(false)
const dialogFormError = ref('')

/** crud_json 的通用实现;没有配置时返回 undefined,页面继续走宿主或默认行为 */
const configuredCrud = computed(() => (config.value ? buildConfigCrud(config.value) : undefined))

/**
 * 生效的 CRUD 实现:宿主 crud 逐字段覆盖配置化 CRUD。
 * 这样宿主只需补「配置装不下」的那几项(如 fixedParams),不用把 API/payload 再抄一遍。
 */
const activeCrud = computed<CrudPageOptions | undefined>(() => {
  if (!props.crud) {
    return configuredCrud.value
  }
  if (!configuredCrud.value) {
    return props.crud
  }
  return { ...configuredCrud.value, ...props.crud }
})

function toMessage(error: unknown, fallback: string): string {
  const custom = activeCrud.value?.toMessage
  return custom ? custom(error, fallback) : defaultToMessage(error, fallback)
}

async function reload() {
  await listRef.value?.reload()
}

/** 回到第一页重查:宿主切换机构等固定范围参数后调用,避免停在第 N 页看着像没数据 */
async function resetAndReload() {
  await listRef.value?.resetAndReload()
}

/** 当前生效的取数参数(固定参数/分页/排序/查询条件),供宿主"按当前筛选导出"等场景使用 */
function getQueryParams(): Record<string, unknown> {
  return listRef.value?.getQueryParams() ?? {}
}

function rowName(row?: Record<string, any>): string {
  if (!row) {
    return '该记录'
  }
  for (const key of [
    'name',
    'displayName',
    'roleName',
    'username',
    'configKey',
    'title',
    'label',
  ]) {
    const value = row[key]
    if (value !== null && value !== undefined && String(value).trim() !== '') {
      return String(value)
    }
  }
  return row.id != null ? `#${row.id}` : '该记录'
}

const resourceName = computed(
  () => activeCrud.value?.resourceName || config.value?.list.resourceName || props.resourceCode
)

/** 弹窗标题:create/edit 文案各自替换 {name} 占位符 */
const dialogTitle = computed(() => {
  const shell = config.value?.dialog
  const template = mode.value === 'create' ? shell?.createTitle : shell?.editTitle
  return (template || (mode.value === 'create' ? '新增{name}' : '编辑{name}')).replace(
    /\{name\}/g,
    resourceName.value
  )
})

/** 弹窗宽度:缺省 640px */
const dialogWidth = computed(() => config.value?.dialog?.width || '640px')

/** 弹窗壳(配置未加载完成时回退默认文案,保证底部按钮可用) */
const dialogSafe = computed(() => {
  const d = config.value?.dialog
  if (!d) {
    return { cancelText: '取消', submitText: '保存' }
  }
  return d
})

/** 字段级具名插槽转发名单(仅 field-*),避免把页面壳插槽误传进表单 */
const forwardFieldSlots = computed(() =>
  Object.keys(slots).filter((name) => name.startsWith('field-'))
)

/** 行内扩展插槽转发名单:宿主没提供就不声明,否则操作列会被空渲染出来 */
const forwardRowSlots = computed(() => Object.keys(slots).filter((name) => name === 'row-extra'))

/** 打开弹窗后重置表单(create 用默认值重建;edit 靠 initial watch 重建) */
async function resetForm() {
  await nextTick()
  formRef.value?.reset()
}

const modal = useCrudModal(() => ({
  resourceName: resourceName.value,
  onOpenReset: (mode, row) => {
    if (activeCrud.value?.onOpenReset) {
      return activeCrud.value.onOpenReset(mode, row)
    }
    // create 需显式 reset(触发字段联动钩子);edit 由 initial computed 变化触发表单重建
    if (mode === 'create') {
      return resetForm()
    }
    return undefined
  },
  beforeSubmit: (form, mode) => activeCrud.value?.beforeSubmit?.(form, mode) ?? null,
  buildCreatePayload: (form) => activeCrud.value?.buildCreatePayload?.(form) ?? form,
  buildUpdatePayload: (form, row) => activeCrud.value?.buildUpdatePayload?.(form, row) ?? form,
  create: activeCrud.value?.createApi,
  update: activeCrud.value?.updateApi,
  reload,
  toMessage,
  messages: {
    createSuccess: config.value?.dialog?.createMessage,
    updateSuccess: config.value?.dialog?.updateMessage,
  },
}))

/** 解构为顶层 ref,模板可直接使用并自动解包 */
const { dialogVisible, mode, submitting, formError } = modal

function cancel() {
  dialogVisible.value = false
}

/** 弹窗回填初值(create 由宿主给默认值,edit 回填选中行) */
const initialForForm = computed(() => {
  const row = modal.selectedRow.value
  return activeCrud.value?.buildInitial?.(modal.mode.value, row) ?? (row ? { ...row } : {})
})

async function submit() {
  await modal.submit(
    () => formRef.value?.validate() ?? Promise.resolve(false),
    () => formRef.value?.values() ?? {}
  )
}

/** 把 action 上的声明式行规则合并到 handler 的 visible/disabled 上 */
function applyRowRules(handler: ActionHandler, action: CrudActionConfigExt): ActionHandler {
  if (action.position !== 'row') {
    return handler
  }
  const visible = compileRowRule(action.visibleWhen)
  const disabled = compileRowRule(action.disabledWhen)
  if (!visible && !disabled) {
    return handler
  }
  return {
    ...handler,
    visible: (row) => (handler.visible?.(row) ?? true) && (visible?.(row) ?? true),
    disabled: (row) => (handler.disabled?.(row) ?? false) || (disabled?.(row) ?? false),
  }
}

/** 依据 actions_json 的 actionType 组装动作处理器;宿主 extraActions 优先覆盖 */
const resolvedActions = computed<Record<string, ActionHandler>>(() => {
  const result: Record<string, ActionHandler> = {}
  const actions = config.value?.actions ?? []
  const crud = activeCrud.value
  const rowKey = crud?.rowKey ?? 'id'
  const ctx = {
    reload,
    toMessage,
    resourceName: resourceName.value,
    formatRowName: crud?.formatRowName ?? rowName,
  }

  for (const action of actions) {
    const name = action.action
    const hostHandler = crud?.extraActions?.[name]
    if (hostHandler) {
      result[name] = applyRowRules(hostHandler, action)
      continue
    }
    switch (action.actionType) {
      case 'create':
        result[name] = { handler: () => void modal.openCreate() }
        break
      case 'edit':
        if (action.position === 'toolbar') {
          // 工具栏编辑:必须恰好勾选 1 行。0 行/多行置灰并说明原因,点击时再兜底提示。
          result[name] = {
            handler: (_row, rows) => {
              const selected = rows ?? []
              if (selected.length !== 1) {
                ElMessage.warning(
                  selected.length === 0 ? '请先勾选要编辑的记录' : '编辑仅支持单条记录，请只勾选一条'
                )
                return
              }
              void modal.openEdit(selected[0])
            },
            toolbarDisabled: (rows) => rows.length !== 1,
            toolbarDisabledTip: (rows) =>
              rows.length === 0 ? '请先勾选要编辑的记录' : '编辑仅支持单条记录，请只勾选一条',
          }
        } else {
          result[name] = { handler: (row) => void modal.openEdit(row ?? {}) }
        }
        break
      case 'delete': {
        const extras = crud?.actionExtras?.delete
        const deleteApi = crud?.deleteApi
        if (!deleteApi) {
          console.warn(`[ConfigurableCrudPage] 动作 "${name}" 需要 crud.deleteApi`)
          break
        }
        // 批量通道的跳过规则:优先 skipWhen,兼容把禁用规则写在 disabledWhen 上的旧配置
        const actionGuard = compileRowRule(action.skipWhen ?? action.disabledWhen)
        if (action.position === 'toolbar') {
          // 工具栏删除按勾选行走批量通道(一次确认);单行位置仍是行内确认删除
          result[name] = buildBatchDeleteHandler(ctx, {
            deleteApi,
            getSelectedRows: () => listRef.value?.getSelectedRows() ?? [],
            clearSelection: () => listRef.value?.clearSelection(),
            idOf: (row) => String(row?.[rowKey] ?? ''),
            confirmTitle: extras?.confirmTitle,
            // 行内单删的模板文案(如节次「被排课引用会被拒绝…」)在工具栏路径沿用,
            // 多选时把名称合成一段,不让批量确认丢掉这条关键提醒
            confirmMessage: extras?.confirmMessage
              ? (rows) => {
                  const names = rows
                    .slice(0, 3)
                    .map((row) => rowName(row))
                    .join('、')
                  const label = rows.length > 3 ? `${names} 等 ${rows.length} 条` : names
                  return extras.confirmMessage!
                    .replace('{name}', label)
                    .replace('{Resource}', resourceName.value)
                }
              : undefined,
            rowGuard: (row) => (extras?.disabled?.(row) ?? false) || (actionGuard?.(row) ?? false),
            skippedLabel: action.skippedLabel ?? (extras?.disabled ? '不可删除记录' : undefined),
          })
        } else {
          result[name] = buildDeleteHandler(ctx, {
            deleteApi,
            idOf: (row) => String(row?.[rowKey] ?? ''),
            disabled: extras?.disabled,
            confirmTitle: extras?.confirmTitle,
            confirmMessage: extras?.confirmMessage,
            successMessage: extras?.successMessage,
          })
        }
        break
      }
      case 'batch-delete': {
        const extras = crud?.actionExtras?.batchDelete
        const actionGuard = compileRowRule(action.skipWhen ?? action.disabledWhen)
        if (!crud?.deleteApi && !crud?.batchDeleteApi) {
          console.warn(
            `[ConfigurableCrudPage] 动作 "${name}" 需要 crud.deleteApi 或 crud.batchDeleteApi`
          )
          break
        }
        result[name] = buildBatchDeleteHandler(ctx, {
          deleteApi: crud?.deleteApi,
          batchDeleteApi: crud?.batchDeleteApi,
          getSelectedRows: () => listRef.value?.getSelectedRows() ?? [],
          clearSelection: () => listRef.value?.clearSelection(),
          idOf: (row) => String(row?.[rowKey] ?? ''),
          confirmTitle: extras?.confirmTitle,
          confirmMessage: extras?.confirmMessage,
          rowGuard: (row) => (extras?.disabled?.(row) ?? false) || (actionGuard?.(row) ?? false),
          skippedLabel: action.skippedLabel ?? extras?.skippedLabel,
        })
        break
      }
      case 'form': {
        const formKey = action.formKey
        if (!formKey) {
          console.warn(`[ConfigurableCrudPage] 动作 "${name}" 配置为 form，但缺少 formKey`)
          break
        }
        result[name] = {
          handler: (row, rows) => {
            // 行内动作直接用当前行；工具栏动作在恰好勾选 1 行时也带上该行，
            // 这样「工具栏详情/编辑」与行内点击拿到的是同一份 row.* 数据
            const targetRow = row ?? (rows?.length === 1 ? rows[0] : undefined)
            formSurface.open({
              formKey,
              row: targetRow,
              params: {
                ...(crud?.fixedParams ?? {}),
                ...(action.formParams ?? {}),
              },
              // 表单里的 optionsLoader 优先用宿主的表单上下文，缺省回落到列表上下文
              context: props.formContext ?? props.listContext,
              onSuccess: async () => {
                await reload()
              },
            })
          },
        }
        break
      }
      case 'toggle-status': {
        const extras = crud?.actionExtras?.toggleStatus
        const toggleStatusApi = crud?.toggleStatusApi
        if (!toggleStatusApi) {
          console.warn(`[ConfigurableCrudPage] 动作 "${name}" 需要 crud.toggleStatusApi`)
          break
        }
        result[name] = buildToggleStatusHandler(ctx, {
          toggleStatusApi,
          disabled: extras?.disabled,
          statusField: extras?.statusField,
          activeValue: extras?.activeValue,
          inactiveValue: extras?.inactiveValue,
          clearSelection: () => listRef.value?.clearSelection(),
          confirmMessage: extras?.confirmMessage,
          batchConfirmMessage: extras?.batchConfirmMessage,
          successMessage: extras?.successMessage,
        })
        break
      }
      default:
        console.warn(
          `[ConfigurableCrudPage] 动作 "${name}" 无内置 actionType,请通过 crud.extraActions 提供`
        )
    }
    const built = result[name]
    if (built) {
      result[name] = applyRowRules(built, action)
    }
  }
  // 宿主级工具栏显隐:内置处理器由引擎兜底生成,宿主拿不到,只能在这里统一套一层。
  // 只对工具栏按钮生效(行内按钮的显隐仍走 handler.visible(row)),且不覆盖宿主自定义的 toolbarVisible。
  const gate = crud?.toolbarVisible
  if (gate) {
    for (const action of actions) {
      if (action.position !== 'toolbar') {
        continue
      }
      const handler = result[action.action]
      if (!handler || handler.toolbarVisible) {
        continue
      }
      result[action.action] = { ...handler, toolbarVisible: () => gate(action.action) }
    }
  }
  return result
})

/**
 * 勾选框可用条件,优先级:
 *   1. 宿主 crud.rowSelectable(自定义动作的可用规则只有这里能表达清楚);
 *   2. 仍留在**行内**的单删动作 visible && !disabled;
 *   3. 都没有 → 全部可选。
 *
 * 不把工具栏 delete 也算进来:它已转为批量语义,disabled 在工具栏上无法逐行表达;
 * 且系统内置行需要可勾选以便工具栏编辑,禁删由批量删除的 rowGuard 兜底。
 */
const rowSelectable = computed<((row: Record<string, any>) => boolean) | undefined>(() => {
  if (activeCrud.value?.rowSelectable) {
    return activeCrud.value.rowSelectable
  }
  const deleteAction = config.value?.actions.find(
    (action) => action.actionType === 'delete' && action.position !== 'toolbar'
  )
  if (!deleteAction) {
    return undefined
  }
  const handler = resolvedActions.value[deleteAction.action]
  if (!handler) {
    return undefined
  }
  return (row: Record<string, any>) =>
    (handler.visible?.(row) ?? true) && !(handler.disabled?.(row) ?? false)
})

/**
 * 读取 dialog_json.formKey 指向的弹窗字段定义。
 * 提交仍由本组件的 useCrudModal + crud_json + 宿主 crud 完成，这里只换字段来源。
 */
async function loadDialogForm() {
  dialogFormDefinition.value = null
  dialogFormError.value = ''
  const formKey = dialogFormKey.value
  if (!formKey) {
    return
  }
  dialogFormLoading.value = true
  try {
    const definition = await formConfigStore.getDefinition(formKey)
    if (!definition) {
      dialogFormError.value = `弹窗表单「${formKey}」不存在或已停用，请到「表单配置」检查`
      return
    }
    if (definition.mode !== 'dialog') {
      dialogFormError.value = `表单「${formKey}」不是「列表弹窗」模式，请到「表单配置」检查`
      return
    }
    const parsed = parseFormSurfaceConfig(definition.configJson, definition.formName)
    dialogFormDefinition.value = toFormPageConfig(parsed)
  } catch (error) {
    dialogFormError.value = toMessage(error, '弹窗表单加载失败')
  } finally {
    dialogFormLoading.value = false
  }
}

async function loadShellConfig() {
  try {
    const summary = await listConfigStore.getOf(props.resourceCode)
    config.value = parsePageConfig(summary)
    await loadDialogForm()
  } catch {
    // 配置解析失败:页面壳/弹窗用默认值,ConfigurableList 自行展示配置错误
    config.value = null
  }
}

onMounted(() => {
  void loadShellConfig()
})

/** 当前勾选行 / 清空勾选:宿主 custom 动作复用批量语义时使用(如文件、公告、邀请) */
function getSelectedRows(): Record<string, any>[] {
  return listRef.value?.getSelectedRows() ?? []
}

function clearSelection() {
  listRef.value?.clearSelection()
}

defineExpose({
  reload,
  resetAndReload,
  getQueryParams,
  formRef,
  getSelectedRows,
  clearSelection,
})
</script>

<style scoped>
/*
 * 裸模式:两层包裹退化成 display:contents,自身不产生盒子,
 * 列表与弹窗直接成为宿主卡片(flex 列)的子项。不引入任何内边距/边框,
 * 否则会在宿主卡片里再套一层留白(校区与学期两张卡并排时尤其明显)。
 */
.configurable-crud-bare {
  display: contents;
}

.dialog-form-loading {
  padding: 24px 0;
  color: var(--el-text-color-secondary);
  text-align: center;
}
</style>
