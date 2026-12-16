<template>
  <ul v-if="rows.length" class="workbench-kv">
    <li v-for="row in rows" :key="row.key">
      <span class="workbench-kv-label">{{ row.label }}</span>
      <span class="workbench-kv-value">{{ row.value }}</span>
    </li>
  </ul>
  <div v-else class="education-empty">{{ emptyText }}</div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 键值卡（kv）：范围与资源这类"几行标签 + 值"的摘要。
 * 取数结果兼容两种形状：
 *   - 数组 [{ key?, label, value }]；
 *   - 对象 { 标签: 值 }（对象键直接当标签）。
 */
const props = defineProps<{
  data: any
  config: WorkbenchCardConfig | null | undefined
  entry?: { label?: string; to?: string; query?: Record<string, any> } | null
}>()

const settings = computed<Record<string, any>>(() => {
  const raw = props.config?.settings
  return raw && typeof raw === 'object' ? (raw as Record<string, any>) : {}
})

const emptyText = computed(() => {
  const text = settings.value.emptyText
  return typeof text === 'string' && text.trim() ? text.trim() : '暂无数据'
})

function text(value: unknown): string {
  if (value === null || value === undefined) {
    return '-'
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}

const rows = computed<Array<{ key: string; label: string; value: string }>>(() => {
  const data = props.data
  if (Array.isArray(data)) {
    return (data as Array<Record<string, any>>).map((item, index) => ({
      key: String(item?.key ?? index),
      label: text(item?.label ?? item?.name ?? '-'),
      value: text(item?.value),
    }))
  }
  if (data && typeof data === 'object') {
    return Object.entries(data as Record<string, unknown>).map(([label, value]) => ({
      key: label,
      label,
      value: text(value),
    }))
  }
  return []
})
</script>

<style scoped>
.workbench-kv {
  display: grid;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.workbench-kv li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 6px 10px;
  border-radius: 8px;
  background: var(--subtle-bg);
  font-size: 12.5px;
}

.workbench-kv-label {
  color: var(--text-secondary);
}

.workbench-kv-value {
  overflow: hidden;
  font-weight: 600;
  color: var(--text-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
