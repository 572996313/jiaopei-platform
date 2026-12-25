<template>
  <el-dialog
    v-if="container !== 'drawer'"
    v-model="visible"
    :title="title"
    :width="width"
    :close-on-click-modal="false"
    append-to-body
    class="form-surface"
    @closed="emit('close')"
  >
    <div v-loading="loading" class="form-surface-body">
      <el-alert
        v-if="error"
        :title="error"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-alert
        v-if="config?.description"
        type="warning"
        show-icon
        :closable="false"
        class="education-alert"
        title="提示"
        :description="config.description"
      />
      <template v-if="config">
        <ConfigurableDetail
          v-if="isView"
          :fields="detailFields"
          :data="viewData"
          :context="entry.context"
          :label-width="config.labelWidth"
          :grid-columns="config.gridColumns"
        />
        <ConfigurableForm
          v-else
          ref="formRef"
          :definition="formDefinition"
          :mode="definitionMode"
          :initial="initial"
          :context="entry.context"
        />
      </template>
    </div>
    <template #footer>
      <el-button @click="visible = false">{{ isView ? '关闭' : '取消' }}</el-button>
      <el-button
        v-if="!isView && submitAllowed"
        type="primary"
        :loading="submitting"
        :disabled="loading || !config || !sourceReady"
        @click="submit"
      >
        {{ config?.submitText || (definitionMode === 'action' ? '提交' : '保存') }}
      </el-button>
    </template>
  </el-dialog>

  <el-drawer
    v-else
    v-model="visible"
    :title="title"
    :size="width"
    :close-on-click-modal="false"
    append-to-body
    class="form-surface"
    @closed="emit('close')"
  >
    <div v-loading="loading" class="form-surface-body">
      <el-alert
        v-if="error"
        :title="error"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-alert
        v-if="config?.description"
        type="warning"
        show-icon
        :closable="false"
        class="education-alert"
        title="提示"
        :description="config.description"
      />
      <template v-if="config">
        <ConfigurableDetail
          v-if="isView"
          :fields="detailFields"
          :data="viewData"
          :context="entry.context"
          :label-width="config.labelWidth"
          :grid-columns="config.gridColumns"
        />
        <ConfigurableForm
          v-else
          ref="formRef"
          :definition="formDefinition"
          :mode="definitionMode"
          :initial="initial"
          :context="entry.context"
        />
      </template>
    </div>
    <template #footer>
      <el-button @click="visible = false">{{ isView ? '关闭' : '取消' }}</el-button>
      <el-button
        v-if="!isView && submitAllowed"
        type="primary"
        :loading="submitting"
        :disabled="loading || !config || !sourceReady"
        @click="submit"
      >
        {{ config?.submitText || (definitionMode === 'action' ? '提交' : '保存') }}
      </el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ConfigurableDetail from '@cornerstone/core/components/ConfigurableDetail/index.vue'
import ConfigurableForm from '@cornerstone/core/components/ConfigurableForm/index.vue'
import {
  assertSafeApi,
  resolveExpressionMap,
  resolvePathTemplate,
  type FormExpressionScope,
} from '@cornerstone/core/components/ConfigurableFormSurface/expression'
import {
  parseFormSurfaceConfig,
  toFormPageConfig,
  type FormDetailFieldConfig,
  type FormSurfaceConfig,
  type FormSurfaceEntry,
  type FormSubmitBranch,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type { FormMode } from '@cornerstone/core/components/ConfigurableList/types'
import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { toMessage } from '@cornerstone/core/utils/error'
import type { FormConfigDefinition } from '@cornerstone/core/api/system'

const props = defineProps<{
  entry: FormSurfaceEntry
}>()

const emit = defineEmits<{
  close: []
}>()

const formConfigStore = useFormConfigStore()
const auth = useAuthStore()

const visible = ref(true)
const loading = ref(true)
const submitting = ref(false)
/** 数据来源已成功就绪；加载失败时禁止提交，避免把空表单写回后端 */
const sourceReady = ref(false)
const error = ref('')
const definition = ref<FormConfigDefinition | null>(null)
const config = ref<FormSurfaceConfig | null>(null)
const initial = ref<Record<string, any>>({})
const viewData = ref<Record<string, any>>({})
/** 数据来源接口的原始返回，供 data.* 表达式与提交分支使用 */
const sourceData = ref<Record<string, any>>({})
const formRef = ref<InstanceType<typeof ConfigurableForm> | null>(null)

const isView = computed(() => definition.value?.mode === 'view')
const container = computed(() => definition.value?.container ?? 'dialog')
const title = computed(() => config.value?.title || definition.value?.formName || '表单')
const width = computed(
  () => config.value?.width || (container.value === 'drawer' ? '520px' : '640px')
)
const definitionMode = computed<FormMode>(() => {
  const mode = definition.value?.mode
  // dialog 只给列表新增/编辑弹窗用，不会走到这里；兜底按可编辑处理
  return !mode || mode === 'dialog' ? 'edit' : mode
})
const formDefinition = computed(() => (config.value ? toFormPageConfig(config.value) : undefined))
const detailFields = computed(() => (config.value?.fields ?? []) as FormDetailFieldConfig[])
const submitAllowed = computed(() => {
  // 新口径：功能键任一命中即可见；旧权限码只在没配功能键时兜底
  const featureKeys = (definition.value?.submitFeatureKeys || '')
    .split(',')
    .map((key) => key.trim())
    .filter(Boolean)
  if (featureKeys.length) {
    return featureKeys.some((key) => auth.hasFeature(key))
  }
  const permission = definition.value?.submitPermission
  return !permission || auth.hasPermission(permission)
})

function scopeWith(data: Record<string, any>, form?: Record<string, any>): FormExpressionScope {
  return {
    row: props.entry.row,
    params: props.entry.params,
    context: props.entry.context,
    form,
    data,
  }
}

/** 按 dataSource 取数据：row 直接吃列表行，api 拉详情，none 不取数 */
async function loadSourceData(parsed: FormSurfaceConfig): Promise<Record<string, any>> {
  const source = parsed.dataSource
  if (source.type === 'row') {
    return { ...(props.entry.row ?? {}) }
  }
  if (source.type !== 'api') {
    return {}
  }
  if (!source.api) {
    throw new Error('表单数据来源配置为 api，但缺少 dataSource.api')
  }
  const scope = scopeWith({})
  const path = resolveExpressionMap(source.path, scope)
  const url = resolvePathTemplate(assertSafeApi(source.api), path)
  const query = resolveExpressionMap(source.query, scope)
  const data = await requestGet<Record<string, any>>(url, query)
  return data ?? {}
}

/** 组装初始值：数据来源结果之上叠加 initial 表达式 */
function buildInitial(parsed: FormSurfaceConfig): Record<string, any> {
  const source = parsed.dataSource
  const scope = scopeWith(sourceData.value)
  const mapped = resolveExpressionMap(source.map, scope)
  let base: Record<string, any>
  if (mapped) {
    base = mapped
  } else if (source.type === 'row') {
    base = { ...(props.entry.row ?? {}) }
  } else if (source.type === 'api') {
    base = { ...sourceData.value }
  } else {
    base = {}
  }
  return { ...base, ...(resolveExpressionMap(parsed.initial, scope) ?? {}) }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const loaded = await formConfigStore.getDefinition(props.entry.formKey)
    if (!loaded) {
      throw new Error(`表单「${props.entry.formKey}」不存在或已停用`)
    }
    if (loaded.mode === 'dialog') {
      throw new Error(
        `表单「${props.entry.formKey}」是列表弹窗字段定义，只能从列表的新增/编辑按钮打开`
      )
    }
    definition.value = loaded
    const parsed = parseFormSurfaceConfig(loaded.configJson, loaded.formName)
    config.value = parsed
    sourceData.value = await loadSourceData(parsed)
    initial.value = buildInitial(parsed)
    viewData.value = { ...initial.value }
    sourceReady.value = true
  } catch (exception) {
    sourceReady.value = false
    error.value = toMessage(exception, '表单配置加载失败')
  } finally {
    loading.value = false
  }
}

function submitBranch(mode: FormMode): FormSubmitBranch | undefined {
  if (mode === 'create') {
    return config.value?.submit?.create
  }
  if (mode === 'edit') {
    return config.value?.submit?.update
  }
  if (mode === 'action') {
    return config.value?.submit?.action
  }
  return undefined
}

async function callApi(
  method: string,
  url: string,
  payload: Record<string, unknown> | undefined,
  query: Record<string, unknown> | undefined
) {
  switch (method.toUpperCase()) {
    case 'POST':
      return requestPost(url, payload ?? {})
    case 'PUT':
      return requestPut(url, payload ?? {}, query)
    case 'DELETE':
      return requestDelete(url)
    case 'GET':
      return requestGet(url, query ?? payload)
    default:
      throw new Error(`不支持的提交方法：${method}`)
  }
}

async function submit() {
  const mode = definition.value?.mode
  if (!mode || mode === 'view' || mode === 'dialog' || !sourceReady.value) {
    return
  }
  if (formRef.value && !(await formRef.value.validate())) {
    return
  }
  const branch = submitBranch(mode)
  if (!branch) {
    error.value = `表单未配置 ${mode} 对应的 submit 分支，请到「表单配置」中补全`
    return
  }

  error.value = ''
  const form = formRef.value?.values() ?? {}
  const scope = scopeWith(sourceData.value, form)

  try {
    const path = resolveExpressionMap(branch.path, scope)
    const url = resolvePathTemplate(assertSafeApi(branch.api), path)
    const query = resolveExpressionMap(branch.query, scope)
    const payload = branch.payload ? resolveExpressionMap(branch.payload, scope) : form
    const method = branch.method || (mode === 'create' ? 'POST' : mode === 'edit' ? 'PUT' : 'POST')

    if (config.value?.submit?.confirm) {
      await ElMessageBox.confirm(config.value.submit.confirm, '确认', {
        type: 'warning',
        confirmButtonText: '确定',
        cancelButtonText: '取消',
      })
    }

    submitting.value = true
    const result = await callApi(method, url, payload, query)
    ElMessage.success(config.value?.submit?.successMessage || '已保存')
    if (config.value?.submit?.reload !== 'none') {
      await props.entry.onSuccess?.(result)
    }
    if (config.value?.submit?.closeOnSuccess !== false) {
      visible.value = false
    }
  } catch (exception) {
    // 用户取消确认框不是错误，不弹红条
    if (exception === 'cancel' || exception === 'close') {
      return
    }
    error.value = toMessage(exception, '提交失败')
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<style scoped>
.form-surface-body {
  min-height: 80px;
}
</style>
