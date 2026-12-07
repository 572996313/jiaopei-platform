<template>
  <div class="expression-map-editor">
    <div v-if="rows.length === 0" class="map-empty">暂无配置，点下方「添加一行」</div>
    <div v-for="(row, index) in rows" :key="row.id" class="map-row">
      <el-input
        v-model="row.key"
        size="small"
        :placeholder="keyPlaceholder"
        class="map-key"
      />
      <el-input
        v-model="row.text"
        size="small"
        :placeholder="valuePlaceholder"
        class="map-value"
      />
      <el-button text type="danger" :icon="Delete" @click="removeRow(index)" />
    </div>
    <div class="map-actions">
      <el-button text type="primary" :icon="Plus" @click="addRow">添加一行</el-button>
      <span v-if="hint" class="education-context-text">{{ hint }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { Delete, Plus } from '@element-plus/icons-vue'

/**
 * 表达式映射编辑器：key 固定，value 是表达式字符串。
 * 非字符串值（如 {"const": true}）以 JSON 文本展示；只要用户没改这行，就原样保留原值，
 * 改了才按文本/JSON 重新解析，避免可视化往返把高级写法降级成字符串。
 */
const modelValue = defineModel<Record<string, unknown> | undefined>({ default: undefined })

withDefaults(
  defineProps<{
    keyPlaceholder?: string
    valuePlaceholder?: string
    hint?: string
  }>(),
  {
    keyPlaceholder: '参数名',
    valuePlaceholder: '表达式，如 row.id / const:1',
    hint: '',
  }
)

interface MapRow {
  id: number
  key: string
  text: string
  original: unknown
  originalText: string
  raw: boolean
}

let sequence = 0
const rows = ref<MapRow[]>([])

function displayText(value: unknown): string {
  if (typeof value === 'string') {
    return value
  }
  try {
    return JSON.stringify(value)
  } catch {
    return String(value ?? '')
  }
}

function syncRows(value: Record<string, unknown> | undefined) {
  rows.value = Object.entries(value ?? {}).map(([key, item]) => {
    const text = displayText(item)
    return {
      id: ++sequence,
      key,
      text,
      original: item,
      originalText: text,
      raw: typeof item !== 'string',
    }
  })
}

function toValue(row: MapRow): unknown {
  // 未改动的非字符串值原样保留（例如 {"const": ...}）
  if (row.raw && row.text === row.originalText) {
    return row.original
  }
  const text = row.text.trim()
  if (text.startsWith('{') || text.startsWith('[')) {
    try {
      return JSON.parse(text)
    } catch {
      return row.text
    }
  }
  return row.text
}

function toRecord(list: MapRow[]): Record<string, unknown> {
  const result: Record<string, unknown> = {}
  for (const row of list) {
    const key = row.key.trim()
    if (key) {
      result[key] = toValue(row)
    }
  }
  return result
}

watch(
  modelValue,
  (value) => {
    if (JSON.stringify(toRecord(rows.value)) === JSON.stringify(value ?? {})) {
      return
    }
    syncRows(value)
  },
  { deep: true, immediate: true }
)

watch(
  rows,
  () => {
    const record = toRecord(rows.value)
    if (JSON.stringify(record) === JSON.stringify(modelValue.value ?? {})) {
      return
    }
    modelValue.value = record
  },
  { deep: true }
)

function addRow() {
  rows.value.push({
    id: ++sequence,
    key: '',
    text: '',
    original: '',
    originalText: '',
    raw: false,
  })
}

function removeRow(index: number) {
  rows.value.splice(index, 1)
}
</script>

<style scoped>
.expression-map-editor {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.map-row {
  display: grid;
  grid-template-columns: minmax(140px, 0.9fr) minmax(240px, 2fr) 32px;
  gap: 8px;
  align-items: center;
}

.map-empty {
  padding: 6px 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.map-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
