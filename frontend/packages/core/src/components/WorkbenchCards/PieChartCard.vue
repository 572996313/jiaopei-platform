<template>
  <div v-if="points.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="workbench-pie-chart">
    <div class="workbench-pie-ring" :style="{ background: gradient }">
      <div class="workbench-pie-hole">
        <span class="workbench-pie-total">{{ total }}</span>
        <span class="workbench-pie-total-label">合计</span>
      </div>
    </div>
    <ul class="workbench-pie-legend">
      <li v-for="(point, index) in points" :key="index">
        <i :style="{ background: point.color }" />
        <span class="workbench-pie-label" :title="point.label">{{ point.label }}</span>
        <span class="workbench-pie-value">{{ point.value }}（{{ percentText(point.value) }}）</span>
      </li>
    </ul>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 环形图卡（pie）：用 conic-gradient 画占比环，右侧列图例与数值。
 * 兼容取数结果：
 *   - 数组 [{ label, value, color? }]；
 *   - 对象 { items: [...] } 或 { records: [...] }；
 *   - 对象 { labels: [], values: [] }；
 *   - 普通对象 { 标签: 数值 }。
 */
interface PiePoint {
  label: string
  value: number
  color: string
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

function normalizeList(list: unknown[]): Array<{ label: string; value: number; color?: string }> {
  const result: Array<{ label: string; value: number; color?: string }> = []
  for (let i = 0; i < list.length; i++) {
    const raw = list[i]
    if (!raw || typeof raw !== 'object') {
      continue
    }
    const record = raw as Record<string, any>
    const value = Number(record.value ?? record.count ?? record.total)
    if (!Number.isFinite(value) || value <= 0) {
      continue
    }
    result.push({
      label: String(record.label ?? record.name ?? record.title ?? i + 1),
      value,
      color: typeof record.color === 'string' && record.color ? record.color : undefined,
    })
  }
  return result
}

function rawPointsOf(data: any): Array<{ label: string; value: number; color?: string }> {
  if (Array.isArray(data)) {
    return normalizeList(data)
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
      return normalizeList(list)
    }
    if (Array.isArray(record.labels) && Array.isArray(record.values)) {
      const result: Array<{ label: string; value: number }> = []
      const length = Math.min(record.labels.length, record.values.length)
      for (let i = 0; i < length; i++) {
        const value = Number(record.values[i])
        if (Number.isFinite(value) && value > 0) {
          result.push({ label: String(record.labels[i]), value })
        }
      }
      return result
    }
    const result: Array<{ label: string; value: number }> = []
    for (const [key, rawValue] of Object.entries(record)) {
      if (['labels', 'values', 'series', 'items', 'records', 'list'].includes(key)) {
        continue
      }
      const value = Number(rawValue)
      if (Number.isFinite(value) && value > 0) {
        result.push({ label: key, value })
      }
    }
    return result
  }
  return []
}

const points = computed<PiePoint[]>(() =>
  rawPointsOf(props.data).map((point, index) => ({
    label: point.label,
    value: point.value,
    color: point.color || fallbackColors[index % fallbackColors.length],
  }))
)

const total = computed(() => points.value.reduce((sum, point) => sum + point.value, 0))

const gradient = computed(() => {
  const sum = total.value || 1
  let cursor = 0
  const segments = points.value.map((point) => {
    const start = cursor
    cursor += (point.value / sum) * 100
    return `${point.color} ${start.toFixed(2)}% ${cursor.toFixed(2)}%`
  })
  return `conic-gradient(${segments.join(', ')})`
})

function percentText(value: number): string {
  const sum = total.value || 1
  return `${Math.round((value / sum) * 100)}%`
}
</script>

<style scoped>
.workbench-pie-chart {
  display: flex;
  align-items: center;
  gap: 18px;
  min-width: 0;
}

.workbench-pie-ring {
  position: relative;
  flex: none;
  width: 116px;
  height: 116px;
  border-radius: 50%;
}

.workbench-pie-hole {
  position: absolute;
  inset: 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--card-bg);
}

.workbench-pie-total {
  font-size: 18px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--text-primary);
}

.workbench-pie-total-label {
  font-size: 11px;
  color: var(--text-muted);
}

.workbench-pie-legend {
  display: grid;
  gap: 6px;
  min-width: 0;
  margin: 0;
  padding: 0;
  list-style: none;
}

.workbench-pie-legend li {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.workbench-pie-legend i {
  flex: none;
  width: 8px;
  height: 8px;
  border-radius: 2px;
}

.workbench-pie-label {
  flex: 1 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.workbench-pie-value {
  flex: none;
  color: var(--text-primary);
}
</style>
