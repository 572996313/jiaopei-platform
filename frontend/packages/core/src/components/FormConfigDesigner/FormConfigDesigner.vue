<template>
  <div class="form-config-designer">
    <div class="designer-toolbar">
      <span class="designer-tip">
        可视化编辑只改它认识的键；rules/showOn/options 等高级配置会原样保留，需要精修时切到 JSON。
      </span>
      <el-button text type="primary" @click="applyTemplate">按当前模式插入模板</el-button>
    </div>

    <el-tabs v-model="activeTab" class="designer-tabs">
      <el-tab-pane label="字段" name="fields">
        <el-alert
          v-if="incompatibleFields.length"
          type="warning"
          show-icon
          :closable="false"
          class="education-alert"
          :title="`当前模式不支持这些字段类型：${incompatibleFields.join('、')}，保存会被后端拒绝`"
        />
        <el-alert
          v-if="extraTopKeys.length"
          type="info"
          show-icon
          :closable="false"
          class="education-alert"
          :title="`含仅 JSON 模式可编辑的顶层键：${extraTopKeys.join('、')}（可视化保存会原样保留）`"
        />

        <div class="display-grid">
          <!-- dialog 模式由列表弹窗壳决定标题与宽度，这里不展示无效配置 -->
          <el-form-item v-if="mode !== 'dialog'" label="标题 title">
            <el-input v-model="draft.title" size="small" placeholder="缺省取表单名称" />
          </el-form-item>
          <el-form-item v-if="mode !== 'dialog'" label="宽度 width">
            <el-input v-model="draft.width" size="small" placeholder="如 640px；抽屉如 520px" />
          </el-form-item>
          <el-form-item label="标签宽度 labelWidth">
            <el-input v-model="draft.labelWidth" size="small" placeholder="如 96px 或 auto" />
          </el-form-item>
          <el-form-item label="标签位置 labelPosition">
            <el-select
              v-model="draft.labelPosition"
              size="small"
              clearable
              placeholder="默认 right"
            >
              <el-option value="right" label="right（右侧）" />
              <el-option value="top" label="top（顶部）" />
              <el-option value="left" label="left（左侧）" />
            </el-select>
          </el-form-item>
          <el-form-item label="栅格列数 gridColumns">
            <el-input-number
              v-model="draft.gridColumns"
              size="small"
              :min="1"
              :max="4"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item v-if="mode !== 'dialog'" label="顶部提示 description">
            <el-input v-model="draft.description" size="small" placeholder="黄色提示条正文，可空" />
          </el-form-item>
          <el-form-item v-if="mode !== 'dialog' && mode !== 'view'" label="提交按钮 submitText">
            <el-input v-model="draft.submitText" size="small" placeholder="缺省「提交」/「保存」" />
          </el-form-item>
        </div>

        <el-table :data="draft.fields" size="small" border class="fields-table">
          <el-table-column label="字段名 field" min-width="160">
            <template #default="{ row }">
              <div class="field-name-cell">
                <el-input v-model="row.field" size="small" placeholder="如 name" />
                <el-tooltip
                  v-if="fieldExtraKeys(row).length"
                  placement="top"
                  :content="`仅 JSON 模式可编辑：${fieldExtraKeys(row).join('、')}`"
                >
                  <el-tag size="small" type="info">高级</el-tag>
                </el-tooltip>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="标签 label" min-width="140">
            <template #default="{ row }">
              <el-input v-model="row.label" size="small" placeholder="如 名称" />
            </template>
          </el-table-column>
          <el-table-column label="控件类型 type" width="210">
            <template #default="{ row }">
              <el-select v-model="row.type" size="small" filterable class="full-width">
                <el-option
                  v-for="option in typeOptionsFor(row)"
                  :key="option.value"
                  :label="option.label"
                  :value="option.value"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column v-if="mode !== 'view'" label="必填" width="66" align="center">
            <template #default="{ row }">
              <el-switch v-model="row.required" size="small" />
            </template>
          </el-table-column>
          <el-table-column label="跨列" width="92">
            <template #default="{ row }">
              <el-input-number
                v-model="row.gridSpan"
                size="small"
                :min="1"
                :max="4"
                controls-position="right"
                class="span-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="类型专属配置" min-width="190">
            <template #default="{ row }">
              <DictTypePicker
                v-if="isDictType(row.type)"
                v-model="row.dictType"
                size="small"
              />
              <el-select
                v-else-if="row.type === 'renderer'"
                v-model="row.renderer"
                size="small"
                filterable
                allow-create
                clearable
                placeholder="渲染器 renderer"
                class="full-width"
              >
                <el-option
                  v-for="item in rendererOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
              <el-input
                v-else-if="isOptionType(row.type)"
                v-model="row.optionsLoader"
                size="small"
                placeholder="optionsLoader，如 roles"
              />
              <template v-else-if="mode === 'view' && row.type === 'map'">
                <KeyValueEditor
                  v-model="row.valueMap"
                  key-placeholder="后端值"
                  value-placeholder="显示文案"
                />
                <KeyValueEditor
                  v-model="row.tagTypeMap"
                  key-placeholder="后端值"
                  value-placeholder="颜色"
                  :value-options="TAG_COLOR_OPTIONS"
                />
              </template>
              <el-input
                v-else-if="mode === 'view'"
                v-model="row.suffix"
                size="small"
                placeholder="后缀 suffix，可空"
              />
              <el-input
                v-else
                v-model="row.placeholder"
                size="small"
                placeholder="占位提示，可空"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="188" fixed="right">
            <template #default="{ row, $index }">
              <div class="field-actions">
                <el-button
                  text
                  :icon="ArrowUp"
                  :disabled="$index === 0"
                  @click="moveField($index, -1)"
                />
                <el-button
                  text
                  :icon="ArrowDown"
                  :disabled="$index === draft.fields.length - 1"
                  @click="moveField($index, 1)"
                />
                <el-button text type="primary" @click="openFieldJson(row)">高级</el-button>
                <el-button text type="danger" :icon="Delete" @click="removeField($index)" />
              </div>
            </template>
          </el-table-column>
        </el-table>

        <el-button type="primary" plain :icon="Plus" class="add-field" @click="addField">
          新增字段
        </el-button>
      </el-tab-pane>

      <el-tab-pane v-if="mode !== 'view' && mode !== 'dialog'" label="数据源" name="dataSource">
        <el-form label-position="top" class="designer-form">
          <el-form-item label="数据来源类型 dataSource.type">
            <el-radio-group v-model="draft.dataSource.type">
              <el-radio value="none">none（不取数）</el-radio>
              <el-radio value="row">row（直接用列表行）</el-radio>
              <el-radio value="api">api（按接口拉取）</el-radio>
            </el-radio-group>
          </el-form-item>

          <template v-if="draft.dataSource.type === 'api'">
            <el-form-item label="接口地址 api" required>
              <el-input
                v-model="draft.dataSource.api"
                placeholder="站内相对路径，如 /system/users/{id}"
              />
            </el-form-item>
            <el-form-item label="路径参数 path">
              <ExpressionMapEditor
                v-model="draft.dataSource.path"
                key-placeholder="占位名，如 id"
                value-placeholder="表达式，如 row.id"
                hint="路径里的 {id} 会按这里的表达式取值"
              />
            </el-form-item>
            <el-form-item label="查询参数 query">
              <ExpressionMapEditor
                v-model="draft.dataSource.query"
                key-placeholder="参数名"
                value-placeholder="表达式，如 params.keyword"
              />
            </el-form-item>
            <el-form-item label="返回值映射 map">
              <ExpressionMapEditor
                v-model="draft.dataSource.map"
                key-placeholder="表单字段名"
                value-placeholder="表达式，如 data.detail.name"
                hint="不配时把接口返回对象整体作为表单初始值"
              />
            </el-form-item>
          </template>
          <el-alert
            v-else-if="draft.dataSource.type === 'row'"
            type="info"
            :closable="false"
            show-icon
            title="row：打开表单时直接把列表当前行作为数据，配 initial 可覆盖部分字段。"
          />
          <el-alert
            v-else
            type="info"
            :closable="false"
            show-icon
            title="none：不取数，新增/业务动作表单通常用这种；初始值由 initial 与字段 defaultValue 决定。"
          />
        </el-form>
      </el-tab-pane>

      <el-tab-pane v-if="mode !== 'view' && mode !== 'dialog'" label="初始值" name="initial">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="education-alert"
          title="在数据来源结果之上覆盖初始值。值支持 row.* / params.* / form.* / data.* / const:常量 表达式。"
        />
        <ExpressionMapEditor
          v-model="draft.initial"
          key-placeholder="表单字段名"
          value-placeholder="表达式，如 const:0 / row.status"
        />
      </el-tab-pane>

      <el-tab-pane v-if="mode !== 'view' && mode !== 'dialog'" label="提交" name="submit">
        <el-alert
          v-if="requiredBranch"
          type="warning"
          :closable="false"
          show-icon
          class="education-alert"
          :title="`当前模式（${MODE_LABELS[mode]}）运行时必须配置 ${requiredBranch} 分支，否则保存会被拒绝`"
        />
        <el-collapse v-model="openBranches">
          <el-collapse-item v-for="branch in SUBMIT_BRANCHES" :key="branch.key" :name="branch.key">
            <template #title>
              <span class="branch-title">{{ branch.label }}</span>
              <el-tag
                v-if="branch.key === requiredBranch"
                size="small"
                type="warning"
                class="branch-tag"
              >
                当前模式必需
              </el-tag>
            </template>

            <div v-if="isBranchConfigured(branch.key)" class="branch-body">
              <el-form label-position="top" class="designer-form">
                <el-form-item label="接口地址 api" required>
                  <el-input
                    v-model="draft.submit[branch.key].api"
                    placeholder="站内相对路径，如 /system/users"
                  />
                </el-form-item>
                <el-form-item label="请求方法 method">
                  <el-select
                    v-model="draft.submit[branch.key].method"
                    clearable
                    placeholder="缺省按提交类型推断"
                  >
                    <el-option
                      v-for="item in SUBMIT_METHOD_OPTIONS"
                      :key="item.value"
                      :label="item.label"
                      :value="item.value"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="路径参数 path">
                  <ExpressionMapEditor
                    v-model="draft.submit[branch.key].path"
                    key-placeholder="占位名"
                    value-placeholder="表达式，如 row.id"
                  />
                </el-form-item>
                <el-form-item label="查询参数 query">
                  <ExpressionMapEditor
                    v-model="draft.submit[branch.key].query"
                    key-placeholder="参数名"
                    value-placeholder="表达式，如 form.type"
                  />
                </el-form-item>
                <el-form-item label="提交体 payload">
                  <ExpressionMapEditor
                    v-model="draft.submit[branch.key].payload"
                    key-placeholder="后端字段名"
                    value-placeholder="表达式，如 form.name"
                    hint="不配时直接提交当前表单值"
                  />
                </el-form-item>
              </el-form>
              <el-button text type="danger" @click="removeBranch(branch.key)">
                移除该分支
              </el-button>
            </div>
            <el-button v-else type="primary" plain @click="addBranch(branch.key)">
              配置该分支
            </el-button>
          </el-collapse-item>
        </el-collapse>

        <el-form label-position="top" class="designer-form submit-common">
          <el-form-item label="成功提示 successMessage">
            <el-input v-model="draft.submit.successMessage" placeholder="缺省「已保存」" />
          </el-form-item>
          <el-form-item label="提交前确认 confirm">
            <el-input
              v-model="draft.submit.confirm"
              type="textarea"
              :rows="2"
              placeholder="填写后提交前弹二次确认，可空"
            />
          </el-form-item>
          <el-form-item label="成功后关闭表单 closeOnSuccess">
            <el-switch
              :model-value="draft.submit.closeOnSuccess !== false"
              @change="setCloseOnSuccess"
            />
          </el-form-item>
          <el-form-item label="成功后刷新页面 reload">
            <el-select :model-value="draft.submit.reload ?? 'auto'" @change="setReload">
              <el-option value="auto" label="auto（刷新列表）" />
              <el-option value="none" label="none（不刷新）" />
            </el-select>
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="JSON" name="json">
        <div class="json-toolbar">
          <el-button text type="primary" @click="formatJson">格式化</el-button>
          <el-button text type="primary" @click="resetJsonFromDraft">用可视化内容重置</el-button>
          <span class="json-state" :class="{ 'is-invalid': jsonError }">
            {{ jsonError || 'JSON 合法，切换页签或保存时生效' }}
          </span>
        </div>
        <el-input
          v-model="jsonText"
          type="textarea"
          :rows="20"
          class="json-editor"
          spellcheck="false"
          placeholder="直接编辑完整 config_json"
          @input="onJsonInput"
        />
        <div class="education-context-text">
          直接编辑会保留你写的键与顺序；这里的改动在切回可视化页签或点保存时生效。
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="fieldJsonVisible"
      title="字段高级配置（JSON）"
      width="720px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-alert
        v-if="fieldJsonError"
        :title="fieldJsonError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-input
        v-model="fieldJsonText"
        type="textarea"
        :rows="16"
        class="json-editor"
        spellcheck="false"
      />
      <div class="education-context-text">
        可在这里配置 options、rules、showOn、disabledOn、defaultValue 等高级键。
      </div>
      <template #footer>
        <el-button @click="fieldJsonVisible = false">取消</el-button>
        <el-button type="primary" @click="saveFieldJson">保存字段</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowUp, Delete, Plus } from '@element-plus/icons-vue'
import ExpressionMapEditor from './ExpressionMapEditor.vue'
import DictTypePicker from '@cornerstone/core/components/DictTypePicker.vue'
import KeyValueEditor from '@cornerstone/core/components/ListConfigEditor/KeyValueEditor.vue'
import {
  TAG_COLOR_OPTIONS,
  rendererChoices,
} from '@cornerstone/core/components/ListConfigEditor/types'
import type { FormConfigMode } from '@cornerstone/core/api/system'
import {
  DETAIL_FIELD_TYPE_OPTIONS,
  EDIT_FIELD_TYPE_OPTIONS,
  MODE_LABELS,
  SUBMIT_BRANCHES,
  SUBMIT_METHOD_OPTIONS,
  branchKeyForMode,
  createFieldRow,
  fieldTypeOptions,
  isRecord,
  normalizeDraft,
  parseConfigJson,
  templateForMode,
  unknownFieldKeys,
  unknownTopLevelKeys,
  validateConfigDraft,
  validateFieldObject,
} from './types'

const modelValue = defineModel<string>({ required: true })
const props = defineProps<{ mode: FormConfigMode }>()

const rendererOptions = rendererChoices()

const draft = ref<Record<string, any>>(
  normalizeDraft(parseConfigJson(modelValue.value) ?? { fields: [] })
)
let lastEmitted = modelValue.value
let applyingExternal = false

const activeTab = ref('fields')
const jsonText = ref('')
const jsonError = ref('')
/** JSON 不合法被退回 JSON 页签时，保留用户输入，不要用草稿覆盖 */
let keepJsonText = false
const openBranches = ref<string[]>(
  branchKeyForMode(props.mode) ? [branchKeyForMode(props.mode) as string] : ['create']
)

const fieldJsonVisible = ref(false)
const fieldJsonText = ref('')
const fieldJsonError = ref('')
const editingFieldIndex = ref(-1)

const extraTopKeys = computed(() => unknownTopLevelKeys(draft.value))

const requiredBranch = computed(() => branchKeyForMode(props.mode))

const incompatibleFields = computed(() => {
  const allowed = new Set(fieldTypeOptions(props.mode).map((item) => item.value))
  return draft.value.fields
    .filter((field: unknown) => isRecord(field) && !allowed.has(String(field.type)))
    .map((field: Record<string, any>) => String(field.label || field.field || field.type))
})

function emitDraft() {
  const text = JSON.stringify(draft.value, null, 2)
  lastEmitted = text
  if (text !== modelValue.value) {
    modelValue.value = text
  }
}

/** 可视化页签内的任何改动立即回写 configJson */
watch(
  draft,
  () => {
    if (applyingExternal || activeTab.value === 'json') {
      return
    }
    emitDraft()
  },
  { deep: true }
)

/** 外部载入（打开另一条配置、插入模板）时重建草稿 */
watch(modelValue, (value) => {
  if (value === lastEmitted) {
    return
  }
  const parsed = parseConfigJson(value)
  if (!parsed) {
    return
  }
  applyingExternal = true
  draft.value = normalizeDraft(parsed)
  lastEmitted = value
  if (activeTab.value === 'json') {
    jsonText.value = value
    jsonError.value = ''
  }
  void nextTick(() => {
    applyingExternal = false
  })
})

watch(
  () => props.mode,
  (mode) => {
    const key = branchKeyForMode(mode)
    if (key) {
      openBranches.value = [key]
    }
    // dialog 模式只是列表弹窗的字段定义，数据源/初始值/提交都不参与运行时
    const hiddenTabs =
      mode === 'dialog' ? ['submit', 'dataSource', 'initial'] : mode === 'view' ? ['submit'] : []
    if (hiddenTabs.includes(activeTab.value)) {
      activeTab.value = 'fields'
    }
  }
)

watch(activeTab, (tab, previous) => {
  if (previous === 'json' && tab !== 'json') {
    const parsed = parseConfigJson(jsonText.value)
    if (!parsed) {
      jsonError.value = 'JSON 不合法，修正后才能切换到可视化编辑'
      keepJsonText = true
      activeTab.value = 'json'
      void nextTick(() => {
        keepJsonText = false
      })
      ElMessage.warning(jsonError.value)
      return
    }
    jsonError.value = ''
    draft.value = normalizeDraft(parsed)
    emitDraft()
    return
  }
  if (tab === 'json') {
    // 被退回 JSON 页签时保留用户刚写的文本与错误提示
    if (keepJsonText) {
      return
    }
    jsonText.value = JSON.stringify(draft.value, null, 2)
    jsonError.value = ''
  }
})

function typeOptionsFor(row: Record<string, any>) {
  const options = props.mode === 'view' ? DETAIL_FIELD_TYPE_OPTIONS : EDIT_FIELD_TYPE_OPTIONS
  if (
    typeof row.type === 'string' &&
    row.type &&
    !options.some((item) => item.value === row.type)
  ) {
    return [...options, { value: row.type, label: `${row.type}（当前模式不支持）` }]
  }
  return options
}

function isDictType(type: string) {
  return type === 'dict' || type === 'dict-select'
}

function isOptionType(type: string) {
  return type === 'select' || type === 'radio' || type === 'checkbox-group'
}

function fieldExtraKeys(field: Record<string, any>): string[] {
  return isRecord(field) ? unknownFieldKeys(field, props.mode) : []
}

function addField() {
  draft.value.fields.push(createFieldRow(props.mode))
}

function removeField(index: number) {
  draft.value.fields.splice(index, 1)
}

function moveField(index: number, delta: number) {
  const target = index + delta
  const fields = draft.value.fields
  if (target < 0 || target >= fields.length) {
    return
  }
  const [item] = fields.splice(index, 1)
  fields.splice(target, 0, item)
}

function openFieldJson(field: Record<string, any>) {
  editingFieldIndex.value = draft.value.fields.indexOf(field)
  fieldJsonText.value = JSON.stringify(field, null, 2)
  fieldJsonError.value = ''
  fieldJsonVisible.value = true
}

function saveFieldJson() {
  const parsed = parseConfigJson(fieldJsonText.value)
  const error = validateFieldObject(parsed)
  if (error || !parsed) {
    fieldJsonError.value = error ?? '字段配置必须是 JSON 对象'
    return
  }
  const index = editingFieldIndex.value
  if (index < 0 || index >= draft.value.fields.length) {
    fieldJsonError.value = '字段已不存在，请关闭后重试'
    return
  }
  draft.value.fields.splice(index, 1, parsed)
  fieldJsonVisible.value = false
}

function isBranchConfigured(key: string): boolean {
  return isRecord(draft.value.submit?.[key])
}

function addBranch(key: string) {
  draft.value.submit[key] = {
    api: '',
    method: key === 'create' ? 'POST' : 'PUT',
    payload: {},
  }
}

function removeBranch(key: string) {
  delete draft.value.submit[key]
}

function setCloseOnSuccess(value: string | number | boolean) {
  draft.value.submit.closeOnSuccess = Boolean(value)
}

function setReload(value: string | number | boolean) {
  draft.value.submit.reload = value === 'none' ? 'none' : 'auto'
}

function onJsonInput() {
  const parsed = parseConfigJson(jsonText.value)
  if (!parsed) {
    jsonError.value = 'JSON 格式不正确'
    return
  }
  jsonError.value = ''
  draft.value = normalizeDraft(parsed)
  lastEmitted = jsonText.value
  if (modelValue.value !== jsonText.value) {
    modelValue.value = jsonText.value
  }
}

function formatJson() {
  const parsed = parseConfigJson(jsonText.value)
  if (!parsed) {
    jsonError.value = 'JSON 格式不正确，无法格式化'
    return
  }
  jsonText.value = JSON.stringify(parsed, null, 2)
  onJsonInput()
}

function resetJsonFromDraft() {
  jsonText.value = JSON.stringify(draft.value, null, 2)
  onJsonInput()
}

async function applyTemplate() {
  try {
    await ElMessageBox.confirm(
      `将用「${MODE_LABELS[props.mode]}」模式的示例覆盖当前配置，继续吗？`,
      '插入模板',
      { type: 'warning', confirmButtonText: '覆盖', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  const text = templateForMode(props.mode)
  const parsed = parseConfigJson(text)
  if (!parsed) {
    return
  }
  // 先把 JSON 页签的文本也换成合法模板，避免切页签时被旧文本的校验拦回
  jsonText.value = text
  jsonError.value = ''
  activeTab.value = 'fields'
  draft.value = normalizeDraft(parsed)
  emitDraft()
  ElMessage.success('已插入模板')
}

/** 保存前调用：把 JSON 页签里尚未生效的文本并回草稿 */
function commit(): boolean {
  if (activeTab.value === 'json') {
    const parsed = parseConfigJson(jsonText.value)
    if (!parsed) {
      jsonError.value = 'JSON 格式不正确，无法保存'
      return false
    }
    jsonError.value = ''
    draft.value = normalizeDraft(parsed)
    lastEmitted = jsonText.value
    if (modelValue.value !== jsonText.value) {
      modelValue.value = jsonText.value
    }
    return true
  }
  emitDraft()
  return true
}

function validateDraft(): string | null {
  return validateConfigDraft(draft.value, props.mode)
}

defineExpose({ commit, validateDraft })
</script>

<style scoped>
.form-config-designer {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.designer-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.designer-tip {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.designer-tabs :deep(.el-tabs__content) {
  overflow: visible;
}

.display-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0 14px;
}

.display-grid :deep(.el-form-item) {
  margin-bottom: 10px;
}

.fields-table {
  margin-top: 4px;
}

.field-name-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.field-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.field-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.span-input {
  width: 100%;
}

.add-field {
  margin-top: 8px;
}

.designer-form :deep(.el-form-item) {
  margin-bottom: 12px;
}

.branch-title {
  font-weight: 600;
}

.branch-tag {
  margin-left: 8px;
}

.branch-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.submit-common {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--el-border-color);
}

.json-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-bottom: 6px;
}

.json-state {
  margin-left: auto;
  color: var(--el-color-success);
  font-size: 12px;
}

.json-state.is-invalid {
  color: var(--el-color-danger);
}

.json-editor :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.full-width {
  width: 100%;
}
</style>
