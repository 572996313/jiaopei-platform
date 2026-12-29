<template>
  <el-dialog
    v-model="visible"
    :title="dialogMode === 'edit' ? '编辑表单配置' : '新增表单配置'"
    width="1200px"
    :close-on-click-modal="false"
    class="form-config-dialog"
  >
    <el-alert
      v-if="formError"
      :title="formError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      class="education-form"
      scroll-to-error
      @submit.prevent
    >
      <div class="form-config-grid">
        <el-form-item label="表单键" prop="formKey">
          <el-input
            v-model="form.formKey"
            :disabled="dialogMode === 'edit'"
            maxlength="80"
            placeholder="如 system-operlogs:detail，建后不可改"
          />
        </el-form-item>
        <el-form-item label="表单名称" prop="formName">
          <el-input v-model="form.formName" maxlength="80" placeholder="如 操作日志详情" />
        </el-form-item>
        <el-form-item label="分组">
          <el-input v-model="form.groupName" maxlength="64" placeholder="如 系统 / 教务" />
        </el-form-item>
        <el-form-item label="资源编码">
          <el-input v-model="form.resourceCode" maxlength="64" placeholder="跨资源表单可留空" />
        </el-form-item>
        <el-form-item label="表单模式">
          <el-select v-model="form.mode" class="full-width" @change="onModeChange">
            <el-option
              v-for="item in MODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="容器">
          <el-radio-group v-model="form.container">
            <el-radio value="dialog">弹窗</el-radio>
            <el-radio value="drawer">抽屉</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" class="full-width">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排序号">
          <el-input-number v-model="form.sortNo" :min="0" :max="9999" controls-position="right" />
        </el-form-item>
        <el-form-item label="提交功能键">
          <el-select
            v-model="form.submitFeatureKeys"
            multiple
            filterable
            allow-create
            default-first-option
            class="full-width"
            placeholder="留空=不限制；选中任一功能即可见"
            :no-data-text="
              submitFeatureOptions.length
                ? '没有匹配的功能键'
                : '未找到所属页面的功能，可直接输入功能键'
            "
          >
            <el-option
              v-for="item in submitFeatureOptions"
              :key="item.key"
              :label="`${item.name}（${item.key}）`"
              :value="item.key"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            maxlength="500"
            placeholder="说明这张表单用在哪个页面/动作"
          />
        </el-form-item>
      </div>

      <el-form-item label="表单配置" prop="configJson">
        <FormConfigDesigner
          ref="designerRef"
          :key="editorKey"
          v-model="form.configJson"
          :mode="form.mode"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import FormConfigDesigner from '@cornerstone/core/components/FormConfigDesigner/FormConfigDesigner.vue'
import {
  createFormConfig,
  fetchFeaturePages,
  fetchListConfigOptions,
  updateFormConfig,
} from '@cornerstone/core/api/system'
import type {
  FormConfigMode,
  FormConfigPayload,
  FormConfigSummary,
} from '@cornerstone/core/api/system'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { toMessage, useStatusOptions } from '@cornerstone/core/views/system/shared'
import {
  MODE_OPTIONS,
  buildSubmitFeatureOptions,
  emptyForm,
  splitFeatureKeys,
  suggestCopyKey,
  templateForUntouchedMode,
  type FormState,
} from '@cornerstone/core/views/system/formConfig/formConfigModel'

/**
 * 表单配置的新增/编辑弹窗：基础信息 + FormConfigDesigner 可视化设计器。
 *
 * <p>从 FormConfigManagementView.vue 拆出。支持三种进入方式——新增、编辑、复制（复制
 * 到新增弹窗并给出建议键）；由父级 v-if 控制挂载，打开即重置草稿。保存成功后
 * emit saved 由列表页刷新，关闭时 emit close。</p>
 */

const props = defineProps<{
  mode: 'create' | 'edit' | 'copy'
  sourceRow: FormConfigSummary | null
  /** 新增时预填的资源编码（从页面配置页点「新增表单」进来，落在当前页面资源上，可改） */
  presetResourceCode?: string | null
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'saved'): void
}>()

const formConfigStore = useFormConfigStore()
const statusOptions = useStatusOptions()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})

const dialogMode = computed(() => props.mode)
const saving = ref(false)
const formError = ref('')
const editingId = computed(() => (props.mode === 'edit' && props.sourceRow ? props.sourceRow.id : null))
const editingVersion = computed(() =>
  props.mode === 'edit' && props.sourceRow ? (props.sourceRow.version ?? 0) : 0
)
const formRef = ref<FormInstance | null>(null)
const designerRef = ref<InstanceType<typeof FormConfigDesigner> | null>(null)
/** 每次打开换 key，让可视化编辑器按最新 configJson 重建草稿 */
const editorKey = ref(0)

const form = reactive<FormState>(emptyForm('edit'))

/** 提交按钮功能键可选项：按表单所属资源反查页面，再取该页启用功能；找不到页面时给全量兜底 */
const featurePages = ref<Awaited<ReturnType<typeof fetchFeaturePages>>>([])
const listConfigOptions = ref<Awaited<ReturnType<typeof fetchListConfigOptions>>>([])

async function loadSubmitFeatureOptions() {
  try {
    const [pages, options] = await Promise.all([fetchFeaturePages(), fetchListConfigOptions()])
    featurePages.value = pages
    listConfigOptions.value = options
  } catch {
    featurePages.value = []
    listConfigOptions.value = []
  }
}

const submitFeatureOptions = computed(() =>
  buildSubmitFeatureOptions(featurePages.value, listConfigOptions.value, form.resourceCode)
)

const rules: FormRules = {
  formKey: [
    { required: true, message: '表单键不能为空', trigger: 'blur' },
    {
      pattern: /^[a-z0-9][a-z0-9-]*:[a-z0-9][a-z0-9-]*$/,
      message: '格式为 资源:用途，仅小写字母、数字和中划线',
      trigger: 'blur',
    },
  ],
  formName: [{ required: true, message: '表单名称不能为空', trigger: 'blur' }],
  configJson: [
    { required: true, message: '表单配置不能为空', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        try {
          const parsed = JSON.parse(value)
          if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
            throw new Error('必须是 JSON 对象')
          }
          if (!Array.isArray(parsed.fields) || parsed.fields.length === 0) {
            throw new Error('缺少非空的 fields 数组')
          }
          callback()
        } catch (error) {
          callback(new Error(error instanceof Error ? error.message : 'JSON 格式不正确'))
        }
      },
      trigger: 'blur',
    },
  ],
}

// 弹窗由父级 v-if 挂载，这里按 props 初始化一次草稿
if (props.mode === 'create') {
  Object.assign(form, emptyForm('edit'))
  // 从页面配置页带资源进来：预填资源编码并同步表单键前缀，仍可手改
  const preset = props.presetResourceCode?.trim()
  if (preset) {
    form.resourceCode = preset
    if (!form.formKey && /^[a-z0-9][a-z0-9-]*$/.test(preset)) {
      form.formKey = `${preset}:`
    }
  }
} else if (props.sourceRow) {
  const row = props.sourceRow
  Object.assign(form, {
    formKey: props.mode === 'copy' ? suggestCopyKey(row.formKey) : row.formKey,
    formName: props.mode === 'copy' ? `${row.formName}（副本）` : row.formName,
    groupName: row.groupName ?? '',
    resourceCode: row.resourceCode ?? '',
    mode: row.mode,
    container: row.container,
    configJson: row.configJson,
    submitFeatureKeys: splitFeatureKeys(row.submitFeatureKeys),
    status: row.status,
    sortNo: row.sortNo ?? 0,
    remark: row.remark ?? '',
  })
}
editorKey.value += 1
formError.value = ''
void loadSubmitFeatureOptions()

/** 切换模式时，若 JSON 还是未改动的示例，就同步换成新模式对应的模板 */
function onModeChange(mode: FormConfigMode) {
  const next = templateForUntouchedMode(form.configJson, mode)
  if (next !== null) {
    form.configJson = next
  }
}

async function save() {
  formError.value = ''
  // JSON 页签里尚未生效的文本先并回草稿，再做本地协议校验
  const committed = designerRef.value?.commit() ?? true
  if (!committed) {
    formError.value = 'JSON 页签内容不是合法 JSON，请先修正'
    return
  }
  const configError = designerRef.value?.validateDraft() ?? null
  if (configError) {
    formError.value = configError
    return
  }
  if (!formRef.value) {
    return
  }
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  const payload: FormConfigPayload = {
    formKey: form.formKey.trim(),
    formName: form.formName.trim(),
    groupName: form.groupName.trim() || null,
    resourceCode: form.resourceCode.trim() || null,
    mode: form.mode,
    container: form.container,
    configJson: form.configJson,
    submitFeatureKeys: form.submitFeatureKeys.join(',') || null,
    status: form.status,
    sortNo: form.sortNo,
    remark: form.remark.trim() || null,
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateFormConfig(editingId.value, { ...payload, version: editingVersion.value })
    } else {
      await createFormConfig(payload)
    }
    formConfigStore.invalidate(payload.formKey)
    ElMessage.success(editingId.value ? '表单配置已更新' : '表单配置已创建')
    visible.value = false
    emit('saved')
  } catch (error) {
    formError.value = toMessage(error, '保存失败')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.form-config-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 18px;
}

.full-width {
  width: 100%;
}
</style>
