<template>
  <el-dialog v-model="visible" :title="dialogTitle" width="820px" destroy-on-close>
    <div v-loading="loading" class="scope-dialog-body">
      <el-alert
        v-if="error"
        :title="error"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <template v-else-if="config">
        <el-alert
          v-if="config.codeDeclared && config.configured"
          title="当前为页面覆盖配置：保存会整体替换代码声明的默认绑定；点击「恢复代码默认」可清除页面配置并回到代码声明。"
          type="warning"
          show-icon
          :closable="false"
          class="education-alert"
        />
        <el-alert
          v-else-if="config.codeDeclared"
          title="当前使用代码声明默认绑定；保存后页面配置将覆盖代码声明，清除后可恢复默认。"
          type="info"
          show-icon
          :closable="false"
          class="education-alert"
        />
        <p class="scope-tip">
          配置后相关查询接口会自动按当前登录账号的数据范围过滤；每个维度只能绑定一个数字归属列，
          保存后立即生效。
        </p>
        <div v-if="config.codeDeclared && config.defaultBindings.length" class="scope-default">
          <span class="scope-default-label">代码默认：</span>
          <div class="scope-binding-tags">
            <el-tag
              v-for="binding in config.defaultBindings"
              :key="binding.dimensionKey"
              size="small"
              type="info"
              >{{ bindingLabel(binding) }}</el-tag
            >
          </div>
        </div>
        <el-table :data="bindings" border size="small" empty-text="尚未配置维度，点击下方按钮添加">
          <el-table-column label="维度" min-width="150">
            <template #default="{ row }">
              <el-select
                v-model="row.dimensionKey"
                placeholder="选择维度"
                class="scope-select"
                @change="handleDimensionChange(row)"
              >
                <el-option
                  v-for="item in dimensionOptions(row.dimensionKey)"
                  :key="item.dimensionKey"
                  :label="`${item.dimensionLabel}（${item.dimensionKey}）`"
                  :value="item.dimensionKey"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="归属列" min-width="190">
            <template #default="{ row }">
              <el-select
                v-model="row.column"
                filterable
                placeholder="选择数字列"
                class="scope-select"
              >
                <el-option
                  v-for="column in config.columns"
                  :key="column.columnName"
                  :label="`${column.label}（${column.columnName}）`"
                  :value="column.columnName"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="收窄方式" min-width="170">
            <template #default="{ row }">
              <el-select v-model="row.mode" class="scope-select" @change="handleModeChange(row)">
                <el-option
                  v-for="mode in supportedModesFor(row.dimensionKey)"
                  :key="mode"
                  :label="dataScopeModeLabel(mode)"
                  :value="mode"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="哨兵值" width="150">
            <template #default="{ row }">
              <el-input-number
                v-model="row.sentinelValue"
                :disabled="row.mode !== 'WITH_ALL_SENTINEL'"
                :step="1"
                step-strictly
                controls-position="right"
                class="scope-select"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="76" fixed="right">
            <template #default="{ $index }">
              <el-button text type="danger" @click="removeBinding($index)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="scope-actions">
          <el-button
            text
            type="primary"
            :disabled="bindings.length >= config.dimensions.length"
            @click="addBinding"
            >+ 添加维度</el-button
          >
          <el-tag v-if="config.configured" type="success" size="small">已配置</el-tag>
          <el-tag v-else type="info" size="small">未配置</el-tag>
        </div>
        <p class="scope-hint">
          「仅本范围」：列必须有归属，受限时只保留白名单内的行；「含空值」：空值视为机构通用，受限账号仍可见；
          「含哨兵值」：等于哨兵值（常见为 0）的行对所有受限账号可见，可空列不适用。
        </p>
      </template>
    </div>
    <template #footer>
      <el-button
        v-if="config?.configured"
        type="danger"
        plain
        :loading="saving"
        :disabled="loading"
        @click="handleClear"
        >{{ config.codeDeclared ? '恢复代码默认' : '清除配置' }}</el-button
      >
      <el-button @click="visible = false">取消</el-button>
      <el-button v-if="config" type="primary" :loading="saving" :disabled="loading" @click="submit"
        >保存</el-button
      >
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { computed, ref, watch } from 'vue'
import {
  clearDataScopeConfig,
  fetchDataScopeConfig,
  saveDataScopeConfig,
} from '@cornerstone/core/api/system'
import type {
  DynamicDataScopeBinding,
  DynamicDataScopeConfig,
  DynamicDataScopeMode,
} from '@cornerstone/core/api/system'
import { dataScopeModeLabel, toMessage } from './shared'

interface BindingForm {
  dimensionKey: string
  column: string
  mode: DynamicDataScopeMode
  sentinelValue: number
}

const props = defineProps<{
  modelValue: boolean
  resourceKey: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'saved'): void
  (e: 'cleared'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const loading = ref(false)
const saving = ref(false)
const error = ref('')
const config = ref<DynamicDataScopeConfig | null>(null)
const bindings = ref<BindingForm[]>([])

const dialogTitle = computed(() =>
  config.value ? `数据范围 · ${config.value.label}（${config.value.resourceKey}）` : '数据范围配置'
)

function bindingLabel(binding: DynamicDataScopeBinding) {
  const mode =
    binding.mode === 'WITH_ALL_SENTINEL'
      ? `${dataScopeModeLabel(binding.mode)}=${binding.sentinelValue ?? 0}`
      : dataScopeModeLabel(binding.mode)
  return `${binding.dimensionKey} → ${binding.column}（${mode}）`
}

function supportedModesFor(dimensionKey: string): DynamicDataScopeMode[] {
  return (
    config.value?.dimensions.find((item) => item.dimensionKey === dimensionKey)?.supportedModes ||
    []
  )
}

/** 已被其他行占用的维度不再出现在下拉里 */
function dimensionOptions(currentKey: string) {
  const used = new Set(
    bindings.value.map((item) => item.dimensionKey).filter((key) => key && key !== currentKey)
  )
  return (config.value?.dimensions || []).filter(
    (item) => item.dimensionKey === currentKey || !used.has(item.dimensionKey)
  )
}

function toForms(source: DynamicDataScopeBinding[]): BindingForm[] {
  return source.map((binding) => ({
    dimensionKey: binding.dimensionKey,
    column: binding.column,
    mode: binding.mode,
    sentinelValue: binding.sentinelValue ?? 0,
  }))
}

async function loadConfig() {
  if (!props.resourceKey) {
    return
  }
  config.value = null
  bindings.value = []
  error.value = ''
  loading.value = true
  try {
    const result = await fetchDataScopeConfig(props.resourceKey)
    config.value = result
    bindings.value = toForms(result.bindings)
  } catch (err) {
    error.value = toMessage(err, '数据范围配置加载失败')
  } finally {
    loading.value = false
  }
}

function handleDimensionChange(row: BindingForm) {
  const modes = supportedModesFor(row.dimensionKey)
  if (!modes.includes(row.mode)) {
    row.mode = modes[0] || 'DIRECT'
  }
  if (row.mode !== 'WITH_ALL_SENTINEL') {
    row.sentinelValue = 0
  }
}

function handleModeChange(row: BindingForm) {
  if (row.mode !== 'WITH_ALL_SENTINEL') {
    row.sentinelValue = 0
  }
}

function addBinding() {
  const used = new Set(bindings.value.map((item) => item.dimensionKey))
  const dimension = config.value?.dimensions.find((item) => !used.has(item.dimensionKey))
  if (!dimension) {
    ElMessage.warning('没有更多可配置的维度了')
    return
  }
  bindings.value.push({
    dimensionKey: dimension.dimensionKey,
    column: '',
    mode: dimension.supportedModes[0] || 'DIRECT',
    sentinelValue: 0,
  })
}

function removeBinding(index: number) {
  bindings.value.splice(index, 1)
}

async function submit() {
  if (!config.value) {
    return
  }
  if (bindings.value.length === 0) {
    ElMessage.warning('请至少添加一个数据范围维度')
    return
  }
  for (const [index, row] of bindings.value.entries()) {
    if (!row.dimensionKey) {
      ElMessage.warning(`第 ${index + 1} 行请选择维度`)
      return
    }
    if (!row.column) {
      ElMessage.warning(`第 ${index + 1} 行请选择归属列`)
      return
    }
    if (
      row.mode === 'WITH_ALL_SENTINEL' &&
      (row.sentinelValue === null ||
        row.sentinelValue === undefined ||
        Number.isNaN(row.sentinelValue))
    ) {
      ElMessage.warning(`第 ${index + 1} 行请填写哨兵值`)
      return
    }
  }
  saving.value = true
  error.value = ''
  try {
    const saved = await saveDataScopeConfig(config.value.resourceKey, {
      bindings: bindings.value.map((row) => ({
        dimensionKey: row.dimensionKey,
        column: row.column,
        mode: row.mode,
        sentinelValue: row.mode === 'WITH_ALL_SENTINEL' ? row.sentinelValue : null,
      })),
    })
    config.value = saved
    bindings.value = toForms(saved.bindings)
    ElMessage.success('数据范围配置已保存，相关接口立即生效')
    emit('saved')
  } catch (err) {
    error.value = toMessage(err, '保存数据范围配置失败')
  } finally {
    saving.value = false
  }
}

async function handleClear() {
  if (!config.value) {
    return
  }
  const isCode = config.value.codeDeclared
  try {
    await ElMessageBox.confirm(
      isCode
        ? `确定恢复「${config.value.label}」的代码默认数据范围绑定吗？页面覆盖配置将被清除。`
        : `确定清除「${config.value.label}」的数据范围配置吗？清除后该表恢复不做行级数据范围过滤。`,
      isCode ? '恢复默认确认' : '清除确认',
      { confirmButtonText: isCode ? '恢复默认' : '清除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  saving.value = true
  error.value = ''
  try {
    await clearDataScopeConfig(config.value.resourceKey)
    ElMessage.success(isCode ? '已恢复代码默认数据范围绑定' : '数据范围配置已清除')
    emit('cleared')
    visible.value = false
  } catch (err) {
    error.value = toMessage(err, '清除数据范围配置失败')
  } finally {
    saving.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void loadConfig()
    }
  }
)

watch(
  () => props.resourceKey,
  () => {
    if (props.modelValue) {
      void loadConfig()
    }
  }
)
</script>

<style scoped>
.scope-dialog-body {
  min-height: 120px;
}

.scope-tip {
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.scope-default {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin: 0 0 12px;
}

.scope-default-label {
  flex: none;
  font-size: 13px;
  line-height: 24px;
  color: var(--text-primary);
}

.scope-binding-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.scope-select {
  width: 100%;
}

.scope-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}

.scope-hint {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary, var(--text-primary));
}
</style>
