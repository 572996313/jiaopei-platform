<template>
  <div class="configurable-form">
    <!-- 配置错误:直接展示,由管理页修复 -->
    <el-alert
      v-if="configError"
      :title="configError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <!-- 未配置表单:提示先到列表配置里填写表单配置 -->
    <el-empty
      v-else-if="!formConfig"
      :description="
        resourceCode
          ? `资源「${resourceCode}」未配置弹窗表单，请在「表单配置」中维护并回到「列表配置」选择`
          : '表单定义为空，请检查表单配置'
      "
      :image-size="80"
    />

    <el-form
      v-else
      ref="formRef"
      :model="model"
      :rules="rules"
      :label-width="formConfig?.labelWidth ?? 'auto'"
      :label-position="labelPosition"
      class="configurable-form-body"
      @submit.prevent
    >
      <div
        class="configurable-form-grid"
        :style="{ gridTemplateColumns: `repeat(${gridColumns}, minmax(0, 1fr))` }"
      >
        <el-form-item
          v-for="field in visibleFields"
          :key="field.field"
          :prop="field.field"
          :label="field.label"
          :class="{ 'is-full-row': (field.gridSpan ?? 1) >= gridColumns }"
          :style="spanStyle(field)"
        >
          <!-- input / password -->
          <el-input
            v-if="field.type === 'input' || field.type === 'password'"
            v-model="model[field.field]"
            :type="field.type === 'password' ? 'password' : 'text'"
            :show-password="field.type === 'password'"
            :placeholder="field.placeholder || `请输入${field.label}`"
            :maxlength="field.maxlength"
            :disabled="isDisabled(field)"
            clearable
          />

          <!-- textarea -->
          <el-input
            v-else-if="field.type === 'textarea'"
            v-model="model[field.field]"
            type="textarea"
            :rows="field.rows ?? 3"
            :maxlength="field.maxlength"
            :placeholder="field.placeholder || `请输入${field.label}`"
            :disabled="isDisabled(field)"
          />

          <!-- code-list:文本域录入,按分隔符拆成字符串数组提交 -->
          <el-input
            v-else-if="field.type === 'code-list'"
            :model-value="codeTexts[field.field] ?? ''"
            type="textarea"
            :rows="field.rows ?? 6"
            :maxlength="field.maxlength"
            :placeholder="field.placeholder || '多个值用逗号或换行分隔'"
            :disabled="isDisabled(field)"
            @update:model-value="updateCodeList(field, $event)"
          />

          <!-- number -->
          <el-input-number
            v-else-if="field.type === 'number'"
            v-model="model[field.field]"
            :min="field.min ?? 0"
            :max="field.max ?? 9999"
            :placeholder="field.placeholder"
            :disabled="isDisabled(field)"
            controls-position="right"
          />

          <!-- select:静态 options 或 optionsLoader -->
          <el-select
            v-else-if="field.type === 'select'"
            v-model="model[field.field]"
            :placeholder="field.placeholder || '请选择'"
            :clearable="field.clearable !== false"
            :disabled="isDisabled(field)"
            filterable
            class="configurable-form-control"
            @change="handleFieldChange(field, model[field.field])"
          >
            <el-option
              v-for="option in optionsFor(field)"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>

          <!-- dict-select:字典下拉 -->
          <DictSelect
            v-else-if="field.type === 'dict-select'"
            v-model="model[field.field]"
            :type-code="field.dictType || ''"
            :placeholder="field.placeholder || '请选择'"
            :disabled="isDisabled(field)"
            @change="handleFieldChange(field, model[field.field])"
          />

          <!-- tags:标签组,输入后回车添加,值以数组提交(JSON 列可直接存) -->
          <el-select
            v-else-if="field.type === 'tags'"
            v-model="model[field.field]"
            multiple
            filterable
            allow-create
            default-first-option
            :reserve-keyword="false"
            :placeholder="field.placeholder || '输入后回车添加'"
            :disabled="isDisabled(field)"
            class="configurable-form-control"
            @change="handleFieldChange(field, model[field.field])"
          />

          <!-- switch -->
          <el-switch
            v-else-if="field.type === 'switch'"
            v-model="model[field.field]"
            :disabled="isDisabled(field)"
            @change="handleFieldChange(field, model[field.field])"
          />

          <!-- radio -->
          <el-radio-group
            v-else-if="field.type === 'radio'"
            v-model="model[field.field]"
            :disabled="isDisabled(field)"
            @change="handleFieldChange(field, model[field.field])"
          >
            <el-radio v-for="option in optionsFor(field)" :key="option.value" :value="option.value">
              {{ option.label }}
            </el-radio>
          </el-radio-group>

          <!-- checkbox-group -->
          <el-checkbox-group
            v-else-if="field.type === 'checkbox-group'"
            v-model="model[field.field]"
            :disabled="isDisabled(field)"
            @change="handleFieldChange(field, model[field.field])"
          >
            <el-checkbox
              v-for="option in optionsFor(field)"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </el-checkbox>
          </el-checkbox-group>

          <!-- date:日期选择,值格式 YYYY-MM-DD,与后端 LocalDate 直接对齐 -->
          <el-date-picker
            v-else-if="field.type === 'date'"
            v-model="model[field.field]"
            type="date"
            value-format="YYYY-MM-DD"
            class="configurable-form-control"
            :placeholder="field.placeholder || `选择${field.label}`"
            :disabled="isDisabled(field)"
            @change="handleFieldChange(field, model[field.field])"
          />

          <!-- 复合渲染器(type=custom 或如 permission-groups):先查注册表控件,未命中回落宿主插槽 -->
          <component
            v-else-if="resolveCustomControl(field)"
            :is="resolveCustomControl(field)"
            :field="field"
            :model="model"
            :disabled="isDisabled(field)"
            :mode="mode"
            :initial="initial"
          />
          <slot
            v-else
            :name="`field-${field.field}`"
            :field="field"
            :model="model"
            :disabled="isDisabled(field)"
            :mode="mode"
            :initial="initial"
          />

          <div v-if="field.tip" class="configurable-form-tip">{{ field.tip }}</div>
        </el-form-item>
      </div>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import type { FormInstance, FormItemRule } from 'element-plus'
import DictSelect from '@cornerstone/core/components/DictSelect.vue'
import { getFormControl } from '@cornerstone/core/components/FormControls/registry'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'
import { resolveOptionLoader, type RenderContext } from '../ConfigurableList/renderers'
import type {
  FormFieldConfig,
  FormMode,
  FormPageConfig,
  QueryOption,
} from '../ConfigurableList/types'

const props = withDefaults(
  defineProps<{
    /** 列表配置资源编码,如 system-users；提供 definition 时可不传 */
    resourceCode?: string
    /**
     * 直接给表单定义（来自 sys_form_config），此时不走列表配置 store。
     * 通用表单弹窗/抽屉由 FormSurface 用这份定义渲染。
     */
    definition?: FormPageConfig
    /** 当前模式:create=新增 / edit=编辑 / action=业务动作；view 由 ConfigurableDetail 承担 */
    mode: FormMode
    /** 编辑回填初始值(键与 field 对应,缺省用字段 defaultValue) */
    initial?: Record<string, any>
    /** 选项加载上下文(optionsLoader 数据源,宿主注入) */
    context?: RenderContext
    /** 字段联动回调:field.field → (form, field) => void(如机构变化刷新下级下拉) */
    onFieldChange?: Record<string, (form: Record<string, any>, field: FormFieldConfig) => void>
    /** 是否禁用整个表单(如提交中) */
    disabled?: boolean
    /** 栅格列数;不传(0)时取 form_json 的 gridColumns,再缺省 2 */
    gridColumns?: number
  }>(),
  {
    resourceCode: '',
    definition: undefined,
    context: undefined,
    onFieldChange: undefined,
    disabled: false,
    gridColumns: 0,
  }
)

const emit = defineEmits<{
  /** 任意字段值变化(供宿主监听做联动/脏检查) */
  change: [field: string, value: unknown]
}>()

const listConfigStore = useListConfigStore()
const dictStore = useDictStore()
const dataSourceStore = useDataSourceStore()

const configError = ref('')
const loading = ref(true)
const formConfig = ref<FormPageConfig | null>(null)
const model = reactive<Record<string, any>>({})
/**
 * code-list 的文本缓冲:值本身以数组存进 model,文本框只读写这份原文。
 * 不能每次输入都回写数组再拼回文本,否则用户刚敲下的分隔符会被立刻吞掉。
 */
const codeTexts = reactive<Record<string, string>>({})
const formRef = ref<FormInstance | null>(null)

const visibleFields = computed<FormFieldConfig[]>(() => {
  if (!formConfig.value) {
    return []
  }
  const mode = props.mode
  return formConfig.value.fields.filter((field) => !field.showOn || field.showOn.includes(mode))
})

const gridColumns = computed(() => props.gridColumns || formConfig.value?.gridColumns || 2)

/** 标签位置:form_json 可配,缺省 right(Element Plus 默认);单列长表单用 top */
const labelPosition = computed<'top' | 'right' | 'left'>(
  () => formConfig.value?.labelPosition ?? 'right'
)

/** 由 schema 生成 el-form rules(必填/轻量规则),复杂校验走宿主 submit 前自检 */
const rules = computed<Record<string, FormItemRule[]>>(() => {
  const result: Record<string, FormItemRule[]> = {}
  for (const field of visibleFields.value) {
    const list: FormItemRule[] = []
    // code-list 的值是数组,required 必须声明 type=array 才能按长度判空
    const valueType = field.type === 'code-list' ? ('array' as const) : undefined
    if (field.required) {
      list.push({
        required: true,
        type: valueType,
        message: `${field.label}不能为空`,
        trigger: 'blur',
      })
    }
    for (const rule of field.rules ?? []) {
      if (rule.required !== undefined) {
        list.push({
          required: rule.required,
          type: valueType,
          message: rule.message || `${field.label}不能为空`,
          trigger: 'blur',
        })
      }
    }
    if (list.length) {
      result[field.field] = list
    }
  }
  return result
})

function isDisabled(field: FormFieldConfig) {
  return props.disabled || Boolean(field.disabledOn?.includes(props.mode))
}

/** 选项:静态 options 优先,其次 optionsLoader 统一解析(context 优先,配置化兜底) */
function optionsFor(field: FormFieldConfig): QueryOption[] {
  if (field.options?.length) {
    return field.options
  }
  if (field.optionsLoader) {
    return resolveOptionLoader(field.optionsLoader, props.context)
  }
  return []
}

function spanStyle(field: FormFieldConfig) {
  const span = field.gridSpan ?? 1
  const cols = gridColumns.value
  if (span >= cols || cols <= 1) {
    return { gridColumn: `1 / -1` }
  }
  return span > 1 ? { gridColumn: `span ${span}` } : undefined
}

/** code-list 分隔符:英文/中文逗号、分号、换行 */
const CODE_LIST_SEPARATOR = /[\n,，;；]/

/** 文本 → 编码数组:去空、去重,保持输入顺序 */
function splitCodeList(text: string): string[] {
  const result: string[] = []
  const seen = new Set<string>()
  for (const part of text.split(CODE_LIST_SEPARATOR)) {
    const value = part.trim()
    if (value && !seen.has(value)) {
      seen.add(value)
      result.push(value)
    }
  }
  return result
}

/** 初始值(数组或文本)→ 编码数组 */
function normalizeCodeList(value: unknown): string[] {
  if (Array.isArray(value)) {
    return splitCodeList(value.map((item) => String(item ?? '')).join('\n'))
  }
  return splitCodeList(String(value ?? ''))
}

/** 编码数组 → 文本域内容:一行一个,方便批量核对 */
function codeListText(value: unknown): string {
  return normalizeCodeList(value).join('\n')
}

/** 文本域输入:原文留在缓冲里,拆好的数组写进 model 提交 */
function updateCodeList(field: FormFieldConfig, value: unknown) {
  const text = value == null ? '' : String(value)
  codeTexts[field.field] = text
  model[field.field] = splitCodeList(text)
}

/** 控件默认值:按类型给合理初值(下拉给空串以兼容 trim,勾选给数组) */
function defaultFor(field: FormFieldConfig): unknown {
  if (field.defaultValue !== undefined) {
    return field.defaultValue
  }
  switch (field.type) {
    case 'checkbox-group':
    case 'permission-groups':
    case 'tags':
    case 'code-list':
      return []
    case 'switch':
      return false
    case 'number':
      return 0
    case 'select':
    case 'dict-select':
      return ''
    default:
      return ''
  }
}

function initModel() {
  for (const key of Object.keys(model)) {
    delete model[key]
  }
  for (const key of Object.keys(codeTexts)) {
    delete codeTexts[key]
  }
  if (!formConfig.value) {
    return
  }
  const initial = props.initial ?? {}
  for (const field of formConfig.value.fields) {
    const fallback = defaultFor(field)
    const raw = field.field in initial ? initial[field.field] : fallback
    const value = raw == null && Array.isArray(fallback) ? [] : raw
    if (field.type === 'code-list') {
      // 数组进 model、文本进缓冲,两边的空值/字符串形态都在这里统一
      model[field.field] = normalizeCodeList(value)
      codeTexts[field.field] = codeListText(model[field.field])
    } else {
      // 数组类控件(tags/多选)拿到 null 时补空数组,否则 el-select multiple 的 v-model 会告警
      model[field.field] = value
    }
  }
}

/** 值初始化完成后,通知声明了 onChange 联动钩子的字段(如机构变化刷新下级下拉选项) */
function notifyFieldHooks() {
  if (!props.onFieldChange) {
    return
  }
  for (const field of visibleFields.value) {
    const hook = props.onFieldChange[field.field]
    if (field.onChange && hook) {
      hook(model, field)
    }
  }
}

/** 由配置 JSON 字符串解析成 FormPageConfig;返回 null 表示未配置 */
function parseFormJson(
  raw: string | null | undefined,
  resourceCode: string
): FormPageConfig | null {
  if (!raw || !raw.trim()) {
    return null
  }
  let parsed: unknown
  try {
    parsed = JSON.parse(raw)
  } catch {
    throw new Error(`资源「${resourceCode}」的表单配置 form_json 解析失败,请到「列表配置」中修正`)
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error(`资源「${resourceCode}」的表单配置 form_json 必须是 JSON 对象`)
  }
  const obj = parsed as {
    fields?: unknown
    labelWidth?: unknown
    labelPosition?: unknown
    gridColumns?: unknown
  }
  if (!Array.isArray(obj.fields) || obj.fields.length === 0) {
    throw new Error(`资源「${resourceCode}」的表单配置 form_json 缺少非空的 fields 数组`)
  }
  return {
    resourceCode,
    labelWidth: obj.labelWidth as string | number | undefined,
    labelPosition:
      obj.labelPosition === 'top' || obj.labelPosition === 'left' || obj.labelPosition === 'right'
        ? obj.labelPosition
        : undefined,
    gridColumns: obj.gridColumns as number | undefined,
    fields: obj.fields as FormFieldConfig[],
  }
}

/** 预热字典与表单 optionsLoader 引用的配置化数据源（宿主未注入的编码） */
async function preloadFormAssets(config: FormPageConfig) {
  const dictTypes = config.fields
    .filter((field) => field.type === 'dict-select' && field.dictType)
    .map((field) => field.dictType as string)
  if (dictTypes.length) {
    await dictStore.ensureLoaded(dictTypes)
  }
  const loaderCodes = config.fields
    .map((field) => field.optionsLoader)
    .filter((code): code is string => Boolean(code))
  if (loaderCodes.length) {
    await dataSourceStore.preloadCodes(loaderCodes)
  }
}

async function loadConfig() {
  configError.value = ''
  try {
    // 通用表单定义优先：sys_form_config 不依赖列表配置行
    if (props.definition) {
      formConfig.value = props.definition
    } else if (props.resourceCode) {
      const summary = await listConfigStore.getOf(props.resourceCode)
      formConfig.value = parseFormJson(summary.formJson, props.resourceCode)
    } else {
      formConfig.value = null
    }
    if (formConfig.value) {
      await preloadFormAssets(formConfig.value)
    }
    initModel()
    notifyFieldHooks()
  } catch (error) {
    formConfig.value = null
    configError.value = error instanceof Error ? error.message : '表单配置加载失败'
  } finally {
    loading.value = false
  }
}

/** type=custom 的渲染出口:先查注册表(field.control),未命中回落宿主插槽 */
function resolveCustomControl(field: FormFieldConfig) {
  const control = getFormControl(field.control)
  if (field.control?.trim() && !control) {
    // 配置写了控件名但没注册(打错字/模块未装配):回落插槽并在控制台留痕,方便定位配置错误
    console.warn(`[ConfigurableForm] 字段「${field.field}」声明的控件「${field.control}」未注册`)
  }
  return control
}

function handleFieldChange(field: FormFieldConfig, value: unknown) {
  emit('change', field.field, value)
  // 配置级联动清空:声明 clearsOn 的字段在被依赖字段变化时清空(如换所属组织清空上级部门)。
  // 只在用户交互的 change 流程里执行,弹窗重开回填不走这里,编辑值不会被误清。
  for (const other of formConfig.value?.fields ?? []) {
    if (!other.clearsOn?.includes(field.field)) {
      continue
    }
    if (model[other.field] !== null && model[other.field] !== undefined) {
      model[other.field] = null
    }
  }
  if (props.onFieldChange?.[field.field]) {
    props.onFieldChange[field.field](model, field)
  }
}

/** 供宿主在打开弹窗时重置为默认值(不触发校验) */
function reset() {
  initModel()
  formRef.value?.clearValidate()
  notifyFieldHooks()
}

/** 同步校验;返回是否通过,宿主在 submit 前调用 */
async function validate(): Promise<boolean> {
  if (!formRef.value) {
    return false
  }
  try {
    await formRef.value.validate()
    return true
  } catch {
    return false
  }
}

/** 当前表单值(宿主组装 payload 用) */
function values(): Record<string, any> {
  return { ...model }
}

/** 供宿主在打开弹窗后按需设置某字段值(如默认机构),可触发字段 change 钩子 */
function setFieldValue(field: string, value: unknown, notify = false) {
  const fieldConfig = formConfig.value?.fields.find((item) => item.field === field)
  if (fieldConfig?.type === 'code-list') {
    const list = normalizeCodeList(value)
    model[field] = list
    codeTexts[field] = codeListText(list)
  } else {
    model[field] = value
  }
  if (notify && fieldConfig) {
    handleFieldChange(fieldConfig, model[field])
  }
}

watch(
  () => props.resourceCode,
  () => {
    // 直接给了 definition 时，resourceCode 只是展示名，不触发列表配置加载
    if (!props.definition) {
      void loadConfig()
    }
  }
)
watch(
  () => props.definition,
  () => {
    if (props.definition) {
      void loadConfig()
    }
  }
)
watch(
  () => props.mode,
  () => {
    // 切换 create/edit 时重建可见字段默认值(如仅 create 字段消失)
    initModel()
    formRef.value?.clearValidate()
  }
)

watch(
  () => props.initial,
  () => {
    // 宿主在打开弹窗后异步回填 initial(如先 set mode 再 set 选中行)时重建表单值
    initModel()
    formRef.value?.clearValidate()
    notifyFieldHooks()
  }
)

defineExpose({
  reset,
  validate,
  values,
  setFieldValue,
  get fields() {
    return visibleFields.value
  },
  get form() {
    return model
  },
})

onMounted(() => {
  void loadConfig()
})
</script>
