<template>
  <TableEditorShell
    ref="shellRef"
    v-model="modelValue"
    :create-row="createRow"
    @expand-change="handleExpandChange"
  >
    <el-table-column prop="field" label="查询参数名 field" min-width="150">
      <template #default="{ row }">
        <el-select
          v-model="row.field"
          size="small"
          filterable
          allow-create
          default-first-option
          placeholder="选择列字段或输入参数名,如 username"
        >
          <el-option v-for="opt in fieldOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="label" label="标签 label" min-width="110">
      <template #default="{ row }">
        <el-input v-model="row.label" size="small" placeholder="如 账号" />
      </template>
    </el-table-column>

    <el-table-column prop="type" label="控件类型 type" width="160">
      <template #default="{ row }">
        <el-select v-model="row.type" size="small" filterable>
          <el-option
            v-for="opt in QUERY_TYPE_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="operator" label="操作符 operator" width="190">
      <template #default="{ row }">
        <el-select
          :model-value="row.operator || 'eq'"
          size="small"
          @update:model-value="(value: string) => (row.operator = value)"
        >
          <el-option
            v-for="opt in QUERY_OPERATOR_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="modelKey" label="模型键 modelKey" min-width="140">
      <template #default="{ row }">
        <el-input
          v-model="row.modelKey"
          size="small"
          placeholder="留空=同 field；同一字段配多条时必填"
        />
      </template>
    </el-table-column>

    <el-table-column prop="placeholder" label="占位提示" min-width="140">
      <template #default="{ row }">
        <el-input v-model="row.placeholder" size="small" placeholder="框内灰色提示" />
      </template>
    </el-table-column>

    <el-table-column label="更多" width="104">
      <template #default="{ row }">
        <el-button
          size="small"
          :type="expandedRows.has(row) ? 'primary' : 'default'"
          plain
          @click="toggleExpand(row)"
        >
          更多
          <span v-if="advancedCount(row)" class="query-more-count">{{ advancedCount(row) }}</span>
        </el-button>
      </template>
    </el-table-column>

    <template #expand="{ row }">
      <div class="te-expand-grid">
        <el-form-item label="默认值 defaultValue">
          <el-input v-model="row.defaultValue" size="small" placeholder="进入页面默认带上的值" />
        </el-form-item>

        <el-form-item v-if="row.field.trim() === 'keyword'" label="关键字匹配字段 keywordFields" class="full-span">
          <el-select
            :model-value="row.keywordFields ?? []"
            size="small"
            multiple
            filterable
            allow-create
            default-first-option
            placeholder="留空=后端声明的全部候选字段；输入字段名后回车"
            @update:model-value="(value: string[]) => (row.keywordFields = value)"
          >
            <el-option
              v-for="opt in fieldOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
          <div class="education-context-text">
            只能选后端实体标注 keyword=true 的字段；运行期会再校验，越界返回 400。
          </div>
        </el-form-item>

        <template v-if="row.type === 'dict-select'">
          <el-form-item label="字典类型 dictType">
            <DictTypePicker v-model="row.dictType" size="small" />
          </el-form-item>
        </template>

        <template v-if="row.type === 'daterange' || row.type === 'datetimerange'">
          <el-form-item label="区间结束参数 fieldEnd">
            <el-input v-model="row.fieldEnd" size="small" placeholder="如 createdTo" />
          </el-form-item>
          <el-form-item label="传值格式 valueFormat">
            <el-input
              v-model="row.valueFormat"
              size="small"
              placeholder="缺省 YYYY-MM-DD / YYYY-MM-DD HH:mm:ss；后端要 ISO 时填 YYYY-MM-DDTHH:mm:ss"
            />
          </el-form-item>
        </template>

        <template v-if="row.type === 'select'">
          <el-form-item label="选项来源" class="full-span">
            <el-radio-group
              :model-value="modeOf(row)"
              @update:model-value="setMode(row, $event as string)"
            >
              <el-radio value="options">手填选项</el-radio>
              <el-radio value="loader">用现成数据源(optionsLoader)</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item
            v-if="modeOf(row) === 'loader'"
            label="数据源 optionsLoader"
            class="full-span"
          >
            <el-select
              v-model="row.optionsLoader"
              size="small"
              clearable
              filterable
              allow-create
              default-first-option
              placeholder="选择底座数据源,或输入已配置的业务数据源编码"
            >
              <el-option
                v-for="opt in OPTIONS_LOADER_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-else label="静态选项 options" class="full-span">
            <KeyValueEditor
              v-model="row.options"
              key-placeholder="选项值,如 active"
              value-placeholder="显示文案,如 启用"
              :key-options="optionValueCandidates(row)"
            />
            <span
              v-if="optionValueCandidates(row).length"
              class="education-context-text option-candidate-hint"
            >
              同名列已配值映射/字典，选项值可下拉选也可手输。
            </span>
          </el-form-item>
        </template>
      </div>
    </template>
  </TableEditorShell>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import DictTypePicker from '@cornerstone/core/components/DictTypePicker.vue'
import { useDictStore } from '@cornerstone/core/stores/dict'
import KeyValueEditor from './KeyValueEditor.vue'
import TableEditorShell from './TableEditorShell.vue'
import {
  OPTIONS_LOADER_OPTIONS,
  QUERY_OPERATOR_OPTIONS,
  QUERY_TYPE_OPTIONS,
  type ColumnRow,
  type QueryRow,
} from './types'

const modelValue = defineModel<QueryRow[]>({ required: true })

/** 同一份配置里的表格列:查询参数名大多就是列 prop,选项值可联动列的值映射/字典 */
const props = defineProps<{
  /** 当前配置的表格列(表格列页签的 formState.columns),用于 field 与选项值联动 */
  columns?: ColumnRow[]
}>()

const dictStore = useDictStore()

/** 列 prop 候选:label 在前便于人眼挑,value 是真实的 prop;没传 columns 时下拉为空、退化为纯输入 */
const fieldOptions = computed(() =>
  (props.columns ?? [])
    .filter((column) => column.prop?.trim())
    .map((column) => ({
      value: column.prop.trim(),
      label: column.label?.trim() ? `${column.label.trim()}（${column.prop.trim()}）` : column.prop.trim(),
    }))
)

function createRow(): QueryRow {
  return {
    field: '',
    label: '',
    type: 'input',
    operator: 'eq',
    options: [],
  }
}

/**
 * 读当前「选项来源」:显式标记优先(点过单选组就记住),没点过时按数据推断兜底
 * (存量手填选项 → options,其余 → loader)。只靠数据推断的话,刚点「手填选项」
 * 还没填行时 options 仍是空数组,模式会跳回数据源,表现为点了没反应。
 */
function modeOf(row: QueryRow): 'options' | 'loader' {
  if (row.optionsMode) {
    return row.optionsMode
  }
  return (row.options ?? []).length > 0 ? 'options' : 'loader'
}

/** 切换选项来源:落显式标记并清空另一侧,避免同时提交冲突(后端要求二选一) */
function setMode(row: QueryRow, mode: string) {
  row.optionsMode = mode === 'options' ? 'options' : 'loader'
  if (mode === 'options') {
    row.optionsLoader = undefined
    if (!row.options) {
      row.options = []
    }
  } else {
    row.options = []
    if (!row.optionsLoader) {
      row.optionsLoader = ''
    }
  }
}

/**
 * 手填选项的候选值:同名列配了 valueMap / dictType / tagTypeMap 时,
 * 把已配的值列出来供下拉选择(仍可手输)。选项值必须能和表格行对上,
 * 从列配置联动比凭记忆手填可靠。
 */
function optionValueCandidates(row: QueryRow): Array<{ value: string; label: string }> {
  const field = row.field.trim()
  if (!field || !props.columns?.length) {
    return []
  }
  const column = props.columns.find((item) => item.prop?.trim() === field)
  if (!column) {
    return []
  }
  const candidates = new Map<string, string>()
  for (const pair of column.valueMap ?? []) {
    if (pair.key?.trim()) {
      candidates.set(pair.key.trim(), pair.value?.trim() || pair.key.trim())
    }
  }
  for (const pair of column.tagTypeMap ?? []) {
    if (pair.key?.trim() && !candidates.has(pair.key.trim())) {
      candidates.set(pair.key.trim(), pair.value?.trim() || pair.key.trim())
    }
  }
  if (column.dictType?.trim()) {
    for (const item of dictStore.optionsOf(column.dictType.trim())) {
      if (item.itemValue && !candidates.has(item.itemValue)) {
        candidates.set(item.itemValue, item.itemName || item.itemValue)
      }
    }
  }
  return [...candidates.entries()].map(([value, label]) => ({ value, label }))
}

/** 字典候选需要字典条目已加载;引用的字典类型变化时预热缓存 */
watch(
  () =>
    modelValue.value
      .filter((row) => row.type === 'select')
      .map((row) => {
        const column = (props.columns ?? []).find(
          (item) => item.prop?.trim() === row.field.trim()
        )
        return column?.dictType?.trim() ?? ''
      })
      .filter(Boolean)
      .join(','),
  (joined) => {
    const codes = joined ? joined.split(',') : []
    if (codes.length) {
      void dictStore.ensureLoaded(codes).catch(() => undefined)
    }
  },
  { immediate: true }
)

/* ---------------- 展开行控制:「更多」按钮 + 已配置项徽标(与列编辑器同款) ---------------- */

const shellRef = ref<{
  toggleRowExpansion: (row: QueryRow, expanded?: boolean) => void
} | null>(null)

/** 当前已展开的行对象集合;行对象被整组替换时自动清掉失效引用 */
const expandedRows = ref<Set<QueryRow>>(new Set())

function toggleExpand(row: QueryRow) {
  shellRef.value?.toggleRowExpansion(row)
}

function handleExpandChange(row: Record<string, any>, expanded: boolean) {
  const queryRow = row as QueryRow
  const next = new Set(expandedRows.value)
  if (expanded) {
    next.add(queryRow)
  } else {
    next.delete(queryRow)
  }
  expandedRows.value = next
}

watch(
  () => modelValue.value,
  (rows) => {
    if (!expandedRows.value.size) {
      return
    }
    const next = new Set<QueryRow>()
    for (const row of rows) {
      if (expandedRows.value.has(row)) {
        next.add(row)
      }
    }
    expandedRows.value = next
  }
)

/** 「更多」徽标计数:展开行里已配置的项数,一眼看出哪些条件配过高级项 */
function advancedCount(row: QueryRow) {
  let count = 0
  if (row.defaultValue?.trim()) {
    count++
  }
  if (row.field.trim() === 'keyword' && (row.keywordFields ?? []).length) {
    count++
  }
  if (row.type === 'dict-select' && row.dictType?.trim()) {
    count++
  }
  if (row.type === 'daterange' || row.type === 'datetimerange') {
    if (row.fieldEnd?.trim()) {
      count++
    }
    if (row.valueFormat?.trim()) {
      count++
    }
  }
  if (row.type === 'select') {
    if ((row.options ?? []).some((item) => item.key?.trim())) {
      count++
    }
    if (row.optionsLoader?.trim()) {
      count++
    }
  }
  return count
}
</script>

<style scoped src="./editor.css"></style>

<style scoped>
/* 徽标样式与列编辑器的 .column-more-count 保持一致 */
.query-more-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 16px;
  height: 16px;
  margin-left: 4px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--el-color-primary);
  color: var(--el-color-white);
  font-size: 11px;
  line-height: 1;
}

.option-candidate-hint {
  display: block;
  margin-top: 4px;
}
</style>
