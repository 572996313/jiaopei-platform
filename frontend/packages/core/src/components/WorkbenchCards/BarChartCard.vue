<template>
  <div v-if="points.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="workbench-bar-chart">
    <div v-for="(point, index) in points" :key="index" class="workbench-bar-row">
      <span class="workbench-bar-label" :title="point.label">{{ point.label }}</span>
      <div class="workbench-bar-track">
        <div
          class="workbench-bar-fill"
          :style="{
            width: percentOf(point.value),
            background: point.color || fallbackColors[index % fallbackColors.length],
          }"
        />
      </div>
      <span class="workbench-bar-value">{{ point.value }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 条形图卡（bar）：用纯 CSS 横条展示一组分类数值。
 * 兼容三种取数结果：
 *   - 数组 [{ label, value, color? }]；
 *   - 对象 { labels: [], values: [] }；
 *   - 对象 { items: [{ label, value }] } 或 { records: [...] }。
 */
interface ChartPoint {
  label: string
  value: number
  color?: string
}

const props = defineProps<{
  data: any
  config: WorkbenchCardConfig | null | undefined
  entry?: { label?: string; to?: string; query?: Record<string, any> } | null
}>()

const fallbackColors = [
  'var(--el-color-primary)',
  'var(--el-color-success)',
  'var(--el-color-warning)',
  'var(--el-color-danger)',
  'var(--el-color-info)',
]

const settings = computed<Record<string, any>>(() => {
  const raw = props.config?.settings
  return raw && typeof raw === 'object' ? (raw as Record<string, any>) : {}
})

const emptyText = computed(() => {
  const text = settings.value.emptyText
  return typeof text === 'string' && text.trim() ? text.trim() : '暂无数据'
})

function normalizeItem(raw: unknown, index: number): ChartPoint | null {
  if (!raw || typeof raw !== 'object') {
    return null
  }
  const record = raw as Record<string, any>
  const labelValue = record.label ?? record.name ?? record.title ?? record.key ?? index + 1
  const value = Number(record.value ?? record.count ?? record.total ?? 0)
  if (!Number.isFinite(value)) {
    return null
  }
  const color = typeof record.color === 'string' && record.color ? record.color : undefined
  return { label: String(labelValue), value, color }
}

const points = computed<ChartPoint[]>(() => {
  const data = props.data
  if (Array.isArray(data)) {
    return data
      .map((item, index) => normalizeItem(item, index))
      .filter((item): item is ChartPoint => item !== null)
  }
  if (data && typeof data === 'object') {
    const record = data as Record<string, any>
    const list = Array.isArray(record.items)
      ? record.items
      : Array.isArray(record.records)
        ? record.records
        : Array.isArray(record.list)
          ? record.list
          : null
    if (list) {
      return list
        .map((item: unknown, index: number) => normalizeItem(item, index))
        .filter((item: ChartPoint | null): item is ChartPoint => item !== null)
    }
    if (Array.isArray(record.labels) && Array.isArray(record.values)) {
      const result: ChartPoint[] = []
      const length = Math.min(record.labels.length, record.values.length)
      for (let i = 0; i < length; i++) {
        const value = Number(record.values[i])
        if (Number.isFinite(value)) {
          result.push({ label: String(record.labels[i]), value })
        }
      }
      return result
    }
  }
  return []
})

const maxValue = computed(() => {
  const max = Math.max(...points.value.map((point) => point.value), 0)
  return max > 0 ? max : 1
})

function percentOf(value: number): string {
  return `${Math.max(0, Math.min(100, (value / maxValue.value) * 100))}%`
}
</script>

<style scoped>
.workbench-bar-chart {
  display: grid;
  gap: 10px;
}

.workbench-bar-row {
  display: grid;
  grid-template-columns: minmax(64px, 120px) minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
}

.workbench-bar-label {
  overflow: hidden;
  font-size: 12.5px;
  color: var(--text-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.workbench-bar-track {
  height: 10px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--subtle-bg);
}

.workbench-bar-fill {
  height: 100%;
  min-width: 2px;
  border-radius: 999px;
  transition: width 0.25s ease;
}

.workbench-bar-value {
  min-width: 32px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-primary);
  text-align: right;
}
</style>
