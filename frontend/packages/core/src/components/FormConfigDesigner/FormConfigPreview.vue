<template>
  <el-dialog
    v-model="visible"
    :title="`表单预览 · ${formName}`"
    width="980px"
    append-to-body
    :close-on-click-modal="false"
    destroy-on-close
  >
    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <div v-else class="preview-layout">
      <aside class="preview-side">
        <div class="preview-side-title">示例数据（仅预览）</div>
        <el-input
          v-model="sampleText"
          type="textarea"
          :rows="14"
          spellcheck="false"
          class="sample-editor"
        />
        <div class="preview-side-actions">
          <el-button size="small" @click="regenerateSample">重新生成</el-button>
          <el-button size="small" type="primary" @click="applySample">应用数据</el-button>
        </div>
        <el-alert
          v-if="sampleError"
          :title="sampleError"
          type="error"
          show-icon
          :closable="false"
        />
        <p class="preview-note">
          预览只渲染界面，不会调用表单自身的 dataSource.api 或提交接口，也不会写库。
          字段的 optionsLoader 仍可能读取配置化数据源；dataSource 为 api 时请直接在左侧示例数据里填值。
        </p>
      </aside>

      <section class="preview-main">
        <ConfigurableDetail
          v-if="mode === 'view' && config"
          :fields="detailFields"
          :data="sampleData"
          :grid-columns="config.gridColumns ?? 1"
          :label-width="config.labelWidth ?? 'auto'"
        />
        <ConfigurableForm
          v-else-if="config"
          ref="formRef"
          :definition="definition"
          :mode="previewMode"
          :initial="sampleData"
          :grid-columns="config.gridColumns ?? 0"
        />
        <div v-if="mode !== 'view'" class="preview-actions">
          <el-button size="small" @click="validateForm">校验表单</el-button>
          <el-button size="small" @click="showValues">查看当前值</el-button>
        </div>
        <pre v-if="valuesText" class="values-preview">{{ valuesText }}</pre>
      </section>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ConfigurableDetail from '@cornerstone/core/components/ConfigurableDetail/index.vue'
import ConfigurableForm from '@cornerstone/core/components/ConfigurableForm/index.vue'
import {
  parseFormSurfaceConfig,
  toFormPageConfig,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type {
  FormDetailFieldConfig,
  FormSurfaceConfig,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'
import type { FormConfigMode } from '@cornerstone/core/api/system'
import type { FormMode } from '@cornerstone/core/components/ConfigurableList/types'
import { isRecord, sampleDataForFields } from './types'

const visible = defineModel<boolean>({ required: true })
const props = defineProps<{
  configJson: string
  mode: FormConfigMode
  formName: string
}>()

const sampleData = ref<Record<string, any>>({})
const sampleText = ref('')
const sampleError = ref('')
const valuesText = ref('')
const formRef = ref<InstanceType<typeof ConfigurableForm> | null>(null)

/** 解析结果放在一个 computed 里，避免在 computed 中写 ref（eslint 禁止副作用） */
const parseResult = computed<{ config: FormSurfaceConfig | null; error: string }>(() => {
  if (!visible.value) {
    return { config: null, error: '' }
  }
  try {
    return { config: parseFormSurfaceConfig(props.configJson, props.formName), error: '' }
  } catch (exception) {
    return {
      config: null,
      error: exception instanceof Error ? exception.message : '表单配置解析失败',
    }
  }
})

const config = computed(() => parseResult.value.config)
const error = computed(() => parseResult.value.error)

const detailFields = computed(() => (config.value?.fields ?? []) as FormDetailFieldConfig[])
/** dialog 模式只定义列表弹窗字段，预览按可编辑表单（编辑态）渲染 */
const previewMode = computed<FormMode>(() => (props.mode === 'dialog' ? 'edit' : props.mode))
const definition = computed(() =>
  config.value ? toFormPageConfig(config.value) : undefined
)

function reset() {
  sampleError.value = ''
  valuesText.value = ''
  const parsed = config.value
  if (!parsed) {
    sampleData.value = {}
    sampleText.value = ''
    return
  }
  sampleData.value = sampleDataForFields(parsed.fields as Array<Record<string, any>>)
  sampleText.value = JSON.stringify(sampleData.value, null, 2)
}

function regenerateSample() {
  const parsed = config.value
  if (!parsed) {
    return
  }
  sampleData.value = sampleDataForFields(parsed.fields as Array<Record<string, any>>)
  sampleText.value = JSON.stringify(sampleData.value, null, 2)
  sampleError.value = ''
}

function applySample() {
  try {
    const parsed: unknown = JSON.parse(sampleText.value)
    if (!isRecord(parsed)) {
      throw new Error('示例数据必须是 JSON 对象')
    }
    sampleData.value = parsed
    sampleError.value = ''
    ElMessage.success('示例数据已应用')
  } catch (exception) {
    sampleError.value = exception instanceof Error ? exception.message : '示例数据格式不正确'
  }
}

async function validateForm() {
  if (!formRef.value) {
    return
  }
  const passed = await formRef.value.validate()
  if (passed) {
    ElMessage.success('校验通过')
  } else {
    ElMessage.warning('校验未通过，请检查必填项')
  }
}

function showValues() {
  valuesText.value = JSON.stringify(formRef.value?.values() ?? {}, null, 2)
}

watch(
  visible,
  (open) => {
    if (open) {
      reset()
    }
  },
  // 组件随 v-if 创建时 visible 已经是 true，需要立即生成一次示例数据
  { immediate: true }
)

watch(
  () => [props.configJson, props.mode] as const,
  () => {
    if (visible.value) {
      reset()
    }
  }
)
</script>

<style scoped>
.preview-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.preview-side {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.preview-side-title {
  font-weight: 600;
  font-size: 13px;
}

.preview-side-actions {
  display: flex;
  gap: 8px;
}

.preview-note {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.sample-editor :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.preview-main {
  min-width: 0;
  max-height: 62vh;
  overflow: auto;
  padding: 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
}

.preview-actions {
  display: flex;
  gap: 8px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--el-border-color);
}

.values-preview {
  margin: 10px 0 0;
  max-height: 200px;
  overflow: auto;
  padding: 8px;
  border-radius: 4px;
  background: var(--subtle-bg);
  font-size: 12px;
  line-height: 1.6;
}
</style>
