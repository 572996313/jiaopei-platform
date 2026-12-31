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
        :highlight-row-keys="highlightRowKeys"
        :actions-width="activeCrud?.actionsWidth ?? 0"
        :row-key="effectiveRowKey"
        :initial-query="initialQuery"
        @loaded="emit('loaded', $event)"
        @current-change="emit('current-change', $event)"
      >
        <!-- 查询区自定义控件（query_json 的 type=custom）：按 modelKey 转发 #query-<modelKey> -->
        <template v-for="name in forwardQuerySlots" :key="name" #[name]="slotProps">
          <slot :name="name" v-bind="slotProps ?? {}" />
        </template>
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
        :key="resolvedDialogFormKey || `legacy:${resourceCode}`"
        ref="formRef"
        :resource-code="resolvedDialogFormKey ? '' : resourceCode"
        :definition="dialogFormDefinition ?? undefined"
        :mode="mode"
        :initial="initialForForm"
        :context="formContext"
        :on-field-change="onFieldChange"
      >
        <!-- 转发宿主的字段级具名插槽(如 #field-roleCode)到 ConfigurableForm。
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
import { computed, nextTick, onMounted, ref, useSlots, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ConfigurableList from '@cornerstone/core/components/ConfigurableList/index.vue'
import ConfigurableForm from '@cornerstone/core/components/ConfigurableForm/index.vue'
import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { useFormSurfaceStore } from '@cornerstone/core/stores/formSurface'
import { useCrudModal } from '@cornerstone/core/composables/useCrudModal'
import { toMessage as defaultToMessage } from '@cornerstone/core/utils/error'
import {
  parseFormSurfaceConfig,
  toFormPageConfig,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type { FormSubmitPayloadConfig } from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type {
  ActionHandler,
  FormFieldConfig,
  FormPageConfig,
} from '@cornerstone/core/components/ConfigurableList/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import {
  buildBatchDeleteHandler,
  buildDeleteHandler,
  buildDownloadHandler,
  buildRequestHandler,
  buildToggleStatusHandler,
} from './actions'
import { buildConfigCrud, buildPayloadByRule, compileRowRule, safePath } from './configCrud'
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
  /** 需要淡底高亮的行主键集合(主从页面把搜索命中条目传给明细列表) */
  highlightRowKeys?: Array<string | number>
  /** 查询区初始值(键为 query_json 的 modelKey),深链接入口把外部条件种进筛选栏 */
  initialQuery?: Record<string, unknown>
}>()

const bare = computed(() => props.bare === true)
/** 查询区初始值：宿主未传时给空对象，避免把 undefined 透传给列表 */
const initialQuery = computed<Record<string, unknown>>(() => props.initialQuery ?? {})

const listConfigStore = useListConfigStore()
const authStore = useAuthStore()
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
  /** 当前行变化,供宿主做主从联动 */
  'current-change': [row: Record<string, any> | null]
}>()

const listRef = ref<InstanceType<typeof ConfigurableList> | null>(null)
const formRef = ref<InstanceType<typeof ConfigurableForm> | null>(null)
const config = ref<CrudPageConfig | null>(null)

/**
 * 当前打开弹窗的按钮动作。
 * create/edit 动作可各自指定 formKey / 弹窗外壳 / 提交接口；为空表示直接由宿主调用 modal。
 */
const activeOperation = ref<CrudActionConfigExt | null>(null)

/** 已加载的弹窗表单定义,按 formKey 缓存;同一页面新增/编辑可用不同表单 */
const dialogFormDefinitions = ref<Record<string, FormPageConfig>>({})
/** 表单加载中的 formKey 集合 */
const dialogFormLoadingKeys = ref<Set<string>>(new Set())
/** 表单加载失败的 formKey → 中文错误 */
const dialogFormErrors = ref<Record<string, string>>({})
/** dialog 表单声明的提交字段策略（config_json.submit.payload），按 formKey 缓存 */
const dialogFormPayloads = ref<Record<string, FormSubmitPayloadConfig>>({})

/** 当前生效的弹窗表单键:动作级 formKey 优先,缺省回落 dialog_json.formKey */
const resolvedDialogFormKey = computed(
  () => activeOperation.value?.formKey?.trim() || config.value?.dialog.formKey || ''
)

const dialogFormDefinition = computed<FormPageConfig | null>(
  () => dialogFormDefinitions.value[resolvedDialogFormKey.value] ?? null
)
/** 当前弹窗表单声明的提交字段策略；未配置返回 undefined，继续沿用旧规则 */
const activeFormPayload = computed<FormSubmitPayloadConfig | undefined>(
  () => dialogFormPayloads.value[resolvedDialogFormKey.value]
)
const dialogFormLoading = computed(() =>
  dialogFormLoadingKeys.value.has(resolvedDialogFormKey.value)
)
const dialogFormError = computed(
  () =>
    dialogFormErrors.value[resolvedDialogFormKey.value] ||
    (resolvedDialogFormKey.value && !dialogFormLoading.value && !dialogFormDefinition.value
      ? `弹窗表单「${resolvedDialogFormKey.value}」尚未加载，请到「表单配置」检查`
      : '')
)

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

/**
 * 行主键字段:宿主 crud 优先,其次 page_json.rowKey,最后 id。
 * 勾选、行内动作、批量删除、弹窗编辑都按它取行标识。
 */
const effectiveRowKey = computed(
  () => activeCrud.value?.rowKey || config.value?.page.rowKey || 'id'
)

function toMessage(error: unknown, fallback: string): string {
  const custom = activeCrud.value?.toMessage
  return custom ? custom(error, fallback) : defaultToMessage(error, fallback)
}

async function reload() {
  await listRef.value?.reload()
}

/**
 * 回到第一页重查:宿主切换机构等固定范围参数后调用,避免停在第 N 页看着像没数据。
 *
 * 必须先等一拍:fixedParams 是宿主算出来经 props 下发的,宿主在 watch 回调（pre 阶段）
 * 或事件里改完范围立刻调用本方法时,本次渲染还没结束,ConfigurableList 手里的
 * props.fixedParams 仍是旧值,会按上一个机构取数,表现就是"点一次慢一拍、下次才出上次的数据"。
 */
async function resetAndReload() {
  await nextTick()
  await listRef.value?.resetAndReload()
}

/** 清空查询条件并重查:切换机构后上一个机构的班级/学员等筛选要一起清掉 */
async function resetQuery() {
  await listRef.value?.resetQuery()
}

/** 当前生效的取数参数(固定参数/分页/排序/查询条件),供宿主"按当前筛选导出"等场景使用 */
function getQueryParams(): Record<string, unknown> {
  return listRef.value?.getQueryParams() ?? {}
}

/** 当前查询模型(键为 query_json 的 modelKey),宿主按当前筛选预填表单时用 */
function getQueryValues(): Record<string, string | string[] | null> {
  return listRef.value?.getQueryValues() ?? {}
}

/** 写入查询条件并回到第一页重查(深链接 ?classId= 这类入口用) */
async function applyQuery(values: Record<string, unknown>) {
  await listRef.value?.applyQuery(values)
}

function rowName(row?: Record<string, any>): string {
  if (!row) {
    return '该记录'
  }
  // 宿主自定义的展示名(如名册页的「学员 · 班级」)优先：
  // 单行删除走 ctx.formatRowName，工具栏勾选删除走这里的批量正文，两条路径必须显示同一个名字
  const custom = activeCrud.value?.formatRowName?.(row)
  if (custom !== null && custom !== undefined && String(custom).trim() !== '') {
    return String(custom)
  }
  // 页面壳可显式指定展示字段(如文件的 fileName),优先于下面的通用猜测
  const displayField = config.value?.page.displayField?.trim()
  if (displayField) {
    const value = row[displayField]
    if (value !== null && value !== undefined && String(value).trim() !== '') {
      return String(value)
    }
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

/** 批量确认正文:把 {name} 换成前 3 个名称,{Resource} 换成资源名 */
function batchConfirmText(template: string, rows: Record<string, any>[]): string {
  const names = rows
    .slice(0, 3)
    .map((row) => rowName(row))
    .join('、')
  const label = rows.length > 3 ? `${names} 等 ${rows.length} 条` : names
  return template.replace('{name}', label).replace('{Resource}', resourceName.value)
}

/** 动作级弹窗外壳:只把显式配置的键覆盖到页面默认 dialog_json 上 */
const actionDialogShell = computed(() => activeOperation.value?.dialog ?? {})

/** 弹窗标题:动作级 title 优先,其次 create/edit 各自文案;{name} 替换为资源名 */
const dialogTitle = computed(() => {
  const shell = config.value?.dialog
  const actionTitle = actionDialogShell.value.title
  const template = actionTitle || (mode.value === 'create' ? shell?.createTitle : shell?.editTitle)
  return (template || (mode.value === 'create' ? '新增{name}' : '编辑{name}')).replace(
    /\{name\}/g,
    resourceName.value
  )
})

/** 弹窗宽度:动作级 width 优先,缺省 640px */
const dialogWidth = computed(
  () => actionDialogShell.value.width || config.value?.dialog?.width || '640px'
)

/** 弹窗壳(配置未加载完成时回退默认文案,保证底部按钮可用) */
const dialogSafe = computed(() => {
  const d = config.value?.dialog
  return {
    cancelText: actionDialogShell.value.cancelText || d?.cancelText || '取消',
    submitText: actionDialogShell.value.submitText || d?.submitText || '保存',
  }
})

/** 字段级具名插槽转发名单(仅 field-*),避免把页面壳插槽误传进表单 */
const forwardFieldSlots = computed(() =>
  Object.keys(slots).filter((name) => name.startsWith('field-'))
)

/** 查询区自定义控件转发名单(仅 query-*),配合 query_json 的 type=custom */
const forwardQuerySlots = computed(() =>
  Object.keys(slots).filter((name) => name.startsWith('query-'))
)

/** 行内扩展插槽转发名单:宿主没提供就不声明,否则操作列会被空渲染出来 */
const forwardRowSlots = computed(() => Object.keys(slots).filter((name) => name === 'row-extra'))

/** 打开弹窗后重置表单(create 用默认值重建;edit 靠 initial watch 重建) */
async function resetForm() {
  await nextTick()
  formRef.value?.reset()
}

/** 读取动作级提交路径;非法路径记日志并回落到宿主/crud_json 的默认实现 */
function actionSubmitPath(action: CrudActionConfigExt | null): string | null {
  const raw = action?.submit?.api?.trim()
  if (!raw) {
    return null
  }
  const path = safePath(raw)
  if (!path) {
    console.warn(
      `[ConfigurableCrudPage] 动作 "${action?.action}" 的 submit.api 不是合法的站内路径,已忽略`
    )
  }
  return path
}

/** 动作级详情接口;未配置 detail.api 返回 null,回落到宿主 loadEditRow / 列表行 */
function actionDetailLoader(
  action: CrudActionConfigExt | null
): ((row: Record<string, any>) => Promise<Record<string, any>>) | null {
  const raw = action?.detail?.api?.trim()
  if (!raw) {
    return null
  }
  const path = safePath(raw)
  if (!path) {
    console.warn(
      `[ConfigurableCrudPage] 动作 "${action?.action}" 的 detail.api 不是合法的站内路径,已忽略`
    )
    return null
  }
  return (row) => {
    const id = String(row?.[effectiveRowKey.value] ?? '')
    return requestGet<Record<string, any>>(path.replace('{id}', encodeURIComponent(id)))
  }
}

/** 按动作级 method 发请求;缺省方法由调用方按动作类型给出 */
function requestByMethod(
  method: string | undefined,
  path: string,
  payload?: Record<string, unknown>
): Promise<unknown> {
  switch ((method || 'POST').toUpperCase()) {
    case 'GET':
      return requestGet(path)
    case 'PUT':
      return requestPut(path, payload ?? {})
    case 'DELETE':
      return requestDelete(path)
    default:
      return requestPost(path, payload ?? {})
  }
}

/** 动作级新增接口;未配置 submit.api 返回 undefined,由宿主/crud_json 接管 */
function actionCreateApi(action: CrudActionConfigExt | null) {
  const path = actionSubmitPath(action)
  if (!path) {
    return undefined
  }
  return (payload: Record<string, unknown>) =>
    requestByMethod(action?.submit?.method || 'POST', path, payload)
}

/** 动作级编辑接口;{id} 会被替换成选中行主键 */
function actionUpdateApi(action: CrudActionConfigExt | null) {
  const path = actionSubmitPath(action)
  if (!path) {
    return undefined
  }
  return (id: string, payload: Record<string, unknown>) =>
    requestByMethod(
      action?.submit?.method || 'PUT',
      path.replace('{id}', encodeURIComponent(id)),
      payload
    )
}

/** 动作级单条删除接口;未配置时回落到宿主/crud_json 的 deleteApi */
function actionDeleteApi(action: CrudActionConfigExt | null) {
  const path = actionSubmitPath(action)
  if (!path) {
    return undefined
  }
  return (id: string) =>
    requestByMethod(
      action?.submit?.method || 'DELETE',
      path.replace('{id}', encodeURIComponent(id))
    )
}

/** 动作级批量删除接口;请求体字段名取 submit.idsField,缺省 ids */
function actionBatchDeleteApi(action: CrudActionConfigExt | null) {
  const path = actionSubmitPath(action)
  if (!path) {
    return undefined
  }
  const idsField = action?.submit?.idsField?.trim() || 'ids'
  const rowKey = effectiveRowKey.value
  return (rows: Record<string, any>[]) =>
    requestByMethod(action?.submit?.method || 'POST', path, {
      [idsField]: rows.map((row) => String(row?.[rowKey] ?? '')),
    })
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
  buildCreatePayload: (form) => {
    // 优先级：动作级显式覆盖 → 宿主代码组装 → 表单提交字段 → crud_json 旧策略 → 原样提交。
    // 宿主代码常含业务组装（如补 classId），必须盖过声明式表单策略，否则会丢键。
    const actionRule = activeOperation.value?.submit?.payload
    if (actionRule) {
      return buildPayloadByRule(form, actionRule)
    }
    if (props.crud?.buildCreatePayload) {
      return props.crud.buildCreatePayload(form)
    }
    const formRule = activeFormPayload.value?.create
    if (formRule) {
      return buildPayloadByRule(form, formRule)
    }
    return configuredCrud.value?.buildCreatePayload?.(form) ?? form
  },
  buildUpdatePayload: (form, row) => {
    const actionRule = activeOperation.value?.submit?.payload
    if (actionRule) {
      return buildPayloadByRule(form, actionRule)
    }
    if (props.crud?.buildUpdatePayload) {
      return props.crud.buildUpdatePayload(form, row)
    }
    const formRule = activeFormPayload.value?.update
    if (formRule) {
      return buildPayloadByRule(form, formRule)
    }
    return configuredCrud.value?.buildUpdatePayload?.(form, row) ?? form
  },
  create: async (payload) => {
    const configured = actionCreateApi(activeOperation.value)
    return configured ? configured(payload) : activeCrud.value?.createApi?.(payload)
  },
  update: async (id, payload) => {
    const configured = actionUpdateApi(activeOperation.value)
    return configured ? configured(id, payload) : activeCrud.value?.updateApi?.(id, payload)
  },
  // 提交成功后的宿主联动(如左树页跳转选中节点);接口声明在哪层都触达
  afterSubmit: (mode, payload) => activeCrud.value?.afterSubmit?.(mode, payload),
  idOf: (row) => String(row?.[effectiveRowKey.value] ?? ''),
  reload,
  shouldReload: () =>
    activeOperation.value?.dialog?.reloadAfterSubmit ??
    config.value?.dialog?.reloadAfterSubmit ??
    true,
  toMessage,
  messages: {
    createSuccess:
      activeOperation.value?.dialog?.successMessage || config.value?.dialog?.createMessage,
    updateSuccess:
      activeOperation.value?.dialog?.successMessage || config.value?.dialog?.updateMessage,
  },
}))

/** 解构为顶层 ref,模板可直接使用并自动解包 */
const { dialogVisible, mode, submitting, formError } = modal

/** 防止详情/明文回查未返回时重复点击「编辑」发出多组请求 */
let editOpening = false

/**
 * 打开编辑弹窗前，先把列表里被脱敏的敏感列换成明文回填。
 * 有查看明文权限时，编辑框拿到的是真实手机号；没有权限或查看失败时保留掩码，
 * 后端更新接口会忽略掩码文本，不会把 138****5678 写回库。
 *
 * 若该按钮动作配置了 detail.api（或宿主提供了 loadEditRow），先在行数据上合并详情再回填
 * （详情覆盖行）；详情只按按钮声明，不配的按钮直接用列表行回填、不发额外请求。
 * 详情失败时回退列表行数据，不阻塞编辑。
 */
async function openEditWithReveal(row: Record<string, any>) {
  if (editOpening) {
    return
  }
  editOpening = true
  try {
    let target = row
    const rowId = String(row?.[effectiveRowKey.value] ?? '')
    const loadEditRow = actionDetailLoader(activeOperation.value) ?? activeCrud.value?.loadEditRow
    if (loadEditRow && rowId) {
      try {
        const detail = await loadEditRow(row)
        if (detail && typeof detail === 'object') {
          target = { ...row, ...detail }
        }
      } catch (error) {
        console.warn('[ConfigurableCrudPage] 编辑详情加载失败，回退列表行数据', error)
      }
    }
    const canReveal =
      authStore.hasFeature('sensitive-reveal') ||
      (authStore.currentUser?.roles ?? []).includes('PLATFORM_ADMIN')
    const maskedFields = (config.value?.list.columns ?? [])
      .filter((column) => column.sensitiveDisplay === 'MASK' && column.prop)
      .map((column) => String(column.prop))
    const id = String(target?.[effectiveRowKey.value] ?? '')
    if (canReveal && maskedFields.length > 0 && id) {
      const patch: Record<string, any> = {}
      await Promise.all(
        maskedFields.map(async (field) => {
          const raw = target?.[field]
          if (raw === null || raw === undefined || raw === '') {
            return
          }
          try {
            const result = await requestPost<{ field: string; value: string | null }>(
              `/system/lists/${encodeURIComponent(props.resourceCode)}/reveal`,
              {
                id,
                field,
                institutionId:
                  target?.institutionId != null ? String(target.institutionId) : undefined,
                status: target?.status ?? undefined,
                params: activeCrud.value?.fixedParams ?? {},
              }
            )
            if (result && typeof result.value === 'string') {
              patch[field] = result.value
            }
          } catch {
            // 查看失败时保留掩码值，提交时由后端忽略掩码文本
          }
        })
      )
      if (Object.keys(patch).length > 0) {
        target = { ...target, ...patch }
      }
    }
    await modal.openEdit(target)
  } finally {
    editOpening = false
  }
}

function cancel() {
  dialogVisible.value = false
}

/**
 * 弹窗关闭期间冻结的回填初值。
 *
 * el-dialog 默认不销毁内容，第一次打开后表单会一直挂载在后台。此时宿主换机构/换范围
 * 会重建 crud，如果 initialForForm 继续跟着算，ConfigurableForm 的 initial 一变就会
 * 重建模型，弹窗里「上级部门/负责人」这类选择器便在后台重新取数（页面看着没动，网络里
 * 却多出请求）。关闭时返回上次打开的快照，等下次打开再由 dialogVisible 触发重算。
 */
const closedInitial = ref<Record<string, any>>({})

function computeInitialForForm(): Record<string, any> {
  const row = modal.selectedRow.value
  if (modal.mode.value === 'create') {
    const base = activeCrud.value?.buildInitial?.('create', null) ?? {}
    return { ...base, ...(modal.createSeed.value ?? {}) }
  }
  return activeCrud.value?.buildInitial?.(modal.mode.value, row) ?? (row ? { ...row } : {})
}

/** 弹窗回填初值(create 由宿主默认值 + 动作 seed 合成,edit 回填选中行) */
const initialForForm = computed(() =>
  dialogVisible.value ? computeInitialForForm() : closedInitial.value
)

watch(dialogVisible, (visible) => {
  // 打开时留一份快照:关闭期间 crud/fixedParams 再变也不能带着挂载中的表单联动
  if (visible) {
    closedInitial.value = computeInitialForForm()
  }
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

/**
 * 工具栏动作要求恰好勾选 1 行:未选/多选时按钮置灰,点击时再兜底提示。
 * 用于 selectionMode=single 的删除/批量删除,以及配了 seedFromSelection 的新增。
 */
function withSingleSelection(
  handler: ActionHandler,
  emptyTip: string,
  multiTip: string
): ActionHandler {
  return {
    ...handler,
    handler: (row, rows, command, ctx) => {
      const selected = rows ?? listRef.value?.getSelectedRows() ?? []
      if (selected.length !== 1) {
        ElMessage.warning(selected.length === 0 ? emptyTip : multiTip)
        return
      }
      return handler.handler(row, rows, command, ctx)
    },
    toolbarDisabled: (rows) => rows.length !== 1,
    toolbarDisabledTip: (rows) => (rows.length === 0 ? emptyTip : multiTip),
  }
}

/** 依据 actions_json 的 actionType 组装动作处理器;宿主 extraActions 优先覆盖 */
const resolvedActions = computed<Record<string, ActionHandler>>(() => {
  const result: Record<string, ActionHandler> = {}
  const actions = config.value?.actions ?? []
  const crud = activeCrud.value
  const rowKey = effectiveRowKey.value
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
        if (action.seedFromSelection && Object.keys(action.seedFromSelection).length > 0) {
          // 新增下级:要求先勾选一行,把该行字段作为表单初值(如 parentId ← id、orgType ← orgType)
          const seedMap = action.seedFromSelection
          result[name] = withSingleSelection(
            {
              handler: (_row, rows) => {
                const selected = rows ?? listRef.value?.getSelectedRows() ?? []
                const seed: Record<string, unknown> = {}
                for (const [target, source] of Object.entries(seedMap)) {
                  const value = selected[0]?.[source]
                  if (value !== null && value !== undefined && value !== '') {
                    seed[target] = value
                  }
                }
                activeOperation.value = action
                void modal.openCreate(seed)
              },
            },
            '请先勾选一条记录作为上级',
            '新增下级仅支持单条记录'
          )
        } else {
          result[name] = {
            handler: () => {
              activeOperation.value = action
              void modal.openCreate()
            },
          }
        }
        break
      case 'edit':
        if (action.position === 'toolbar') {
          // 工具栏编辑:必须恰好勾选 1 行。0 行/多行置灰并说明原因,点击时再兜底提示。
          result[name] = {
            handler: (_row, rows) => {
              const selected = rows ?? []
              if (selected.length !== 1) {
                ElMessage.warning(
                  selected.length === 0
                    ? '请先勾选要编辑的记录'
                    : '编辑仅支持单条记录，请只勾选一条'
                )
                return
              }
              activeOperation.value = action
              void openEditWithReveal(selected[0])
            },
            toolbarDisabled: (rows) => rows.length !== 1,
            toolbarDisabledTip: (rows) =>
              rows.length === 0 ? '请先勾选要编辑的记录' : '编辑仅支持单条记录，请只勾选一条',
          }
        } else {
          result[name] = {
            handler: (row) => {
              activeOperation.value = action
              void openEditWithReveal(row ?? {})
            },
          }
        }
        break
      case 'delete': {
        const extras = crud?.actionExtras?.delete
        const deleteApi = actionDeleteApi(action) ?? crud?.deleteApi
        if (!deleteApi) {
          console.warn(
            `[ConfigurableCrudPage] 动作 "${name}" 需要 crud.deleteApi 或动作级 submit.api`
          )
          break
        }
        // 批量通道的跳过规则:优先 skipWhen,兼容把禁用规则写在 disabledWhen 上的旧配置
        const actionGuard = compileRowRule(action.skipWhen ?? action.disabledWhen)
        if (action.position === 'toolbar') {
          // 工具栏删除按勾选行走批量通道(一次确认);单行位置仍是行内确认删除
          const confirmTemplate = action.confirmMessage ?? extras?.confirmMessage
          const batchHandler = buildBatchDeleteHandler(ctx, {
            deleteApi,
            getSelectedRows: () => listRef.value?.getSelectedRows() ?? [],
            clearSelection: () => listRef.value?.clearSelection(),
            idOf: (row) => String(row?.[rowKey] ?? ''),
            confirmTitle: action.confirmTitle ?? extras?.confirmTitle,
            // 行内单删的模板文案(如节次「被排课引用会被拒绝…」)在工具栏路径沿用,
            // 多选时把名称合成一段,不让批量确认丢掉这条关键提醒
            confirmMessage: confirmTemplate
              ? (rows) => batchConfirmText(confirmTemplate, rows)
              : undefined,
            rowGuard: (row) => (extras?.disabled?.(row) ?? false) || (actionGuard?.(row) ?? false),
            skippedLabel: action.skippedLabel ?? (extras?.disabled ? '不可删除记录' : undefined),
          })
          result[name] =
            action.selectionMode === 'single'
              ? withSingleSelection(
                  batchHandler,
                  '请先勾选要删除的记录',
                  '删除仅支持单条记录，请只勾选一条'
                )
              : batchHandler
        } else {
          result[name] = buildDeleteHandler(ctx, {
            deleteApi,
            idOf: (row) => String(row?.[rowKey] ?? ''),
            disabled: extras?.disabled,
            confirmTitle: action.confirmTitle ?? extras?.confirmTitle,
            confirmMessage: action.confirmMessage ?? extras?.confirmMessage,
            successMessage: extras?.successMessage,
          })
        }
        break
      }
      case 'batch-delete': {
        const extras = crud?.actionExtras?.batchDelete
        const actionGuard = compileRowRule(action.skipWhen ?? action.disabledWhen)
        const actionBatchDelete = actionBatchDeleteApi(action)
        const deleteApi = actionDeleteApi(action) ?? crud?.deleteApi
        const batchDeleteApi = actionBatchDelete ?? crud?.batchDeleteApi
        if (!deleteApi && !batchDeleteApi) {
          console.warn(
            `[ConfigurableCrudPage] 动作 "${name}" 需要 crud.deleteApi、crud.batchDeleteApi 或动作级 submit.api`
          )
          break
        }
        const confirmTemplate = action.confirmMessage
        const batchHandler = buildBatchDeleteHandler(ctx, {
          deleteApi,
          batchDeleteApi,
          getSelectedRows: () => listRef.value?.getSelectedRows() ?? [],
          clearSelection: () => listRef.value?.clearSelection(),
          idOf: (row) => String(row?.[rowKey] ?? ''),
          confirmTitle: action.confirmTitle ?? extras?.confirmTitle,
          confirmMessage: confirmTemplate
            ? (rows) => batchConfirmText(confirmTemplate, rows)
            : extras?.confirmMessage,
          rowGuard: (row) => (extras?.disabled?.(row) ?? false) || (actionGuard?.(row) ?? false),
          skippedLabel: action.skippedLabel ?? extras?.skippedLabel,
        })
        result[name] =
          action.selectionMode === 'single'
            ? withSingleSelection(
                batchHandler,
                '请先勾选要删除的记录',
                '批量删除仅支持单条记录，请只勾选一条'
              )
            : batchHandler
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
      case 'download': {
        const path = actionSubmitPath(action)
        if (!path) {
          console.warn(`[ConfigurableCrudPage] 动作 "${name}" 配置为 download,但缺少 submit.api`)
          break
        }
        result[name] = buildDownloadHandler(ctx, {
          api: path,
          rowKey,
          displayField: config.value?.page.displayField,
          fileName: action.submit?.fileName,
        })
        break
      }
      case 'request': {
        const path = actionSubmitPath(action)
        if (!path) {
          console.warn(`[ConfigurableCrudPage] 动作 "${name}" 配置为 request,但缺少 submit.api`)
          break
        }
        result[name] = buildRequestHandler(ctx, {
          api: path,
          method: action.submit?.method,
          rowKey,
          label: action.label || name,
          confirmTitle: action.confirmTitle,
          confirmMessage: action.confirmMessage,
          successMessage: action.successMessage,
          reloadAfterSubmit: action.submit?.reloadAfterSubmit,
          reload,
          request: (method, url) => requestByMethod(method, url),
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
 * 以上结果再与 page_json.selectableWhen 取交集(配置里声明"哪些行能勾")。
 *
 * 不把工具栏 delete 也算进来:它已转为批量语义,disabled 在工具栏上无法逐行表达;
 * 且系统内置行需要可勾选以便工具栏编辑,禁删由批量删除的 rowGuard 兜底。
 */
const rowSelectable = computed<((row: Record<string, any>) => boolean) | undefined>(() => {
  let base: ((row: Record<string, any>) => boolean) | undefined
  if (activeCrud.value?.rowSelectable) {
    base = activeCrud.value.rowSelectable
  } else {
    const deleteAction = config.value?.actions.find(
      (action) => action.actionType === 'delete' && action.position !== 'toolbar'
    )
    const handler = deleteAction ? resolvedActions.value[deleteAction.action] : undefined
    if (handler) {
      base = (row: Record<string, any>) =>
        (handler.visible?.(row) ?? true) && !(handler.disabled?.(row) ?? false)
    }
  }

  const rule = compileRowRule(config.value?.page.selectableWhen)
  if (!rule) {
    return base
  }
  return (row: Record<string, any>) => (base ? base(row) : true) && rule(row)
})

/**
 * 预载页面可能用到的全部弹窗表单:
 * dialog_json.formKey + 所有 create/edit 动作的 formKey。
 * 一次拉齐后,新增/编辑切换动作时只换 definition,不再打开弹窗才发请求。
 */
async function preloadDialogForms(page: CrudPageConfig) {
  const keys = new Set<string>()
  if (page.dialog.formKey) {
    keys.add(page.dialog.formKey)
  }
  for (const action of page.actions) {
    if (action.actionType === 'create' || action.actionType === 'edit') {
      const formKey = action.formKey?.trim()
      if (formKey) {
        keys.add(formKey)
      }
    }
  }
  await Promise.all(
    [...keys].map(async (formKey) => {
      if (dialogFormDefinitions.value[formKey] || dialogFormLoadingKeys.value.has(formKey)) {
        return
      }
      dialogFormLoadingKeys.value = new Set([...dialogFormLoadingKeys.value, formKey])
      try {
        const definition = await formConfigStore.getDefinition(formKey)
        if (!definition) {
          dialogFormErrors.value[formKey] =
            `弹窗表单「${formKey}」不存在或已停用，请到「表单配置」检查`
          return
        }
        if (definition.mode !== 'dialog') {
          dialogFormErrors.value[formKey] =
            `表单「${formKey}」不是「列表弹窗」模式，请到「表单配置」检查`
          return
        }
        const parsed = parseFormSurfaceConfig(definition.configJson, definition.formName)
        dialogFormDefinitions.value[formKey] = toFormPageConfig(parsed)
        // 表单若声明了 submit.payload（dialog 模式接管提交字段），随定义一起缓存；
        // 未声明时清掉旧值，避免表单改回「不接管」后仍按旧策略裁剪。
        if (parsed.submitPayload) {
          dialogFormPayloads.value = {
            ...dialogFormPayloads.value,
            [formKey]: parsed.submitPayload,
          }
        } else {
          const nextPayloads = { ...dialogFormPayloads.value }
          delete nextPayloads[formKey]
          dialogFormPayloads.value = nextPayloads
        }
        const nextErrors = { ...dialogFormErrors.value }
        delete nextErrors[formKey]
        dialogFormErrors.value = nextErrors
      } catch (error) {
        dialogFormErrors.value[formKey] = toMessage(error, '弹窗表单加载失败')
      } finally {
        const next = new Set(dialogFormLoadingKeys.value)
        next.delete(formKey)
        dialogFormLoadingKeys.value = next
      }
    })
  )
}

async function loadShellConfig() {
  try {
    const summary = await listConfigStore.getOf(props.resourceCode)
    const parsed = parsePageConfig(summary)
    config.value = parsed
    await preloadDialogForms(parsed)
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
  resetQuery,
  getQueryParams,
  getQueryValues,
  applyQuery,
  formRef,
  getSelectedRows,
  clearSelection,
  /** 设置当前高亮行(主从页面取数后恢复选中类型) */
  setCurrentRow: (row: Record<string, any> | null) => listRef.value?.setCurrentRow?.(row),
  /** 当前高亮行 */
  getCurrentRow: () => listRef.value?.getCurrentRow?.() ?? null,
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
