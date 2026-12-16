<template>
  <div v-if="labels.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="workbench-line-chart">
    <div v-if="seriesList.length > 1" class="workbench-line-legend">
      <span v-for="(item, index) in seriesList" :key="index" class="workbench-line-legend-item">
        <i :style="{ background: colorOf(item.color, index) }" />
        {{ item.name }}
      </span>
    </div>
    <svg class="workbench-line-svg" viewBox="0 0 320 150" role="img">
      <line
        v-for="gridIndex in 4"
        :key="gridIndex"
        x1="28"
        x2="312"
        :y1="18 + ((gridIndex - 1) * 108) / 3"
        :y2="18 + ((gridIndex - 1) * 108) / 3"
        stroke="var(--border)"
        stroke-width="0.6"
        stroke-dasharray="3 3"
      />
      <g v-for="(item, index) in seriesList" :key="index">
        <polyline
          :points="polylineOf(item.values)"
          fill="none"
          :stroke="colorOf(item.color, index)"
          stroke-width="2"
          stroke-linejoin="round"
          stroke-linecap="round"
        />
        <circle
          v-for="(point, pointIndex) in pointsOf(item.values)"
          :key="pointIndex"
          :cx="point.x"
          :cy="point.y"
          r="2.6"
          :fill="colorOf(item.color, index)"
        />
      </g>
    </svg>
    <div class="workbench-line-labels">
      <span v-for="(label, index) in visibleLabels" :key="index">{{ label }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 折线图卡（line）：用纯 SVG 画趋势线，支持单序列与多序列。
 * 兼容取数结果：
 *   - 数组 [{ label, value }]（单序列）；
 *   - 对象 { labels: [], values: [] }（单序列）；
 *   - 对象 { labels: [], series: [{ name, values, color? }] }（多序列）；
 *   - 对象 { items: [{ label, value }] } 或 { records: [...] }。
 */
interface LineSeries {
  name: string
  values: number[]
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
]

const settings = computed<Record<string, any>>(() => {
  const raw = props.config?.settings
  return raw && typeof raw === 'object' ? (raw as Record<string, any>) : {}
})

const emptyText = computed(() => {
  const text = settings.value.emptyText
  return typeof text === 'string' && text.trim() ? text.trim() : '暂无数据'
})

const numericList = (raw: unknown): number[] => {
  if (!Array.isArray(raw)) {
    return []
  }
  return raw.map((item) => Number(item)).filter((value) => Number.isFinite(value))
}

function normalizeList(list: unknown[]): { labels: string[]; series: LineSeries[] } {
  const labels: string[] = []
  const values: number[] = []
  for (let i = 0; i < list.length; i++) {
    const raw = list[i]
    if (!raw || typeof raw !== 'object') {
      continue
    }
    const record = raw as Record<string, any>
    const value = Number(record.value ?? record.count ?? record.total)
    if (!Number.isFinite(value)) {
      continue
    }
    labels.push(String(record.label ?? record.name ?? record.title ?? i + 1))
    values.push(value)
  }
  return { labels, series: values.length ? [{ name: '数据', values }] : [] }
}

const chartData = computed<{ labels: string[]; series: LineSeries[] }>(() => {
  const data = props.data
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
    const labels = Array.isArray(record.labels)
      ? record.labels.map((item: unknown) => String(item))
      : []
    if (Array.isArray(record.series)) {
      const series = (record.series as unknown[])
        .map((rawSeries, index): LineSeries | null => {
          if (!rawSeries || typeof rawSeries !== 'object') {
            return null
          }
          const item = rawSeries as Record<string, any>
          const values = numericList(item.values ?? item.data)
          if (values.length === 0) {
            return null
          }
          return {
            name: String(item.name ?? `序列 ${index + 1}`),
            values,
            color: typeof item.color === 'string' && item.color ? item.color : undefined,
          }
        })
        .filter((item): item is LineSeries => item !== null)
      if (series.length > 0) {
        const maxLength = Math.max(...series.map((item) => item.values.length))
        const resolvedLabels =
          labels.length > 0
            ? labels.slice(0, maxLength)
            : Array.from({ length: maxLength }, (_, index) => String(index + 1))
        return { labels: resolvedLabels, series }
      }
    }
    const values = numericList(record.values)
    if (values.length > 0) {
      const resolvedLabels =
        labels.length > 0
          ? labels.slice(0, values.length)
          : values.map((_, index) => String(index + 1))
      return { labels: resolvedLabels, series: [{ name: '数据', values }] }
    }
  }
  return { labels: [], series: [] }
})

const labels = computed(() => chartData.value.labels)
const seriesList = computed(() => chartData.value.series)

const bounds = computed(() => {
  const all = seriesList.value.flatMap((item) => item.values)
  if (all.length === 0) {
    return { min: 0, max: 1 }
  }
  const max = Math.max(...all)
  const min = Math.min(...all, 0)
  return { min, max: max === min ? min + 1 : max }
})

function colorOf(color: string | undefined, index: number): string {
  return color || fallbackColors[index % fallbackColors.length]
}

function pointsOf(values: number[]): Array<{ x: number; y: number }> {
  const { min, max } = bounds.value
  const count = values.length
  const stepX = count > 1 ? (312 - 28) / (count - 1) : 0
  return values.map((value, index) => ({
    x: count > 1 ? 28 + index * stepX : (28 + 312) / 2,
    y: 126 - ((value - min) / (max - min)) * 108,
  }))
}

function polylineOf(values: number[]): string {
  return pointsOf(values)
    .map((point) => `${point.x.toFixed(1)},${point.y.toFixed(1)}`)
    .join(' ')
}

const visibleLabels = computed(() => {
  const all = labels.value
  if (all.length <= 6) {
    return all
  }
  const step = Math.ceil(all.length / 6)
  return all.filter((_, index) => index % step === 0 || index === all.length - 1)
})
</script>

<style scoped>
.workbench-line-chart {
  display: grid;
  gap: 6px;
}

.workbench-line-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

.workbench-line-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.workbench-line-legend-item i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.workbench-line-svg {
  display: block;
  width: 100%;
  height: 150px;
}

.workbench-line-labels {
  display: flex;
  justify-content: space-between;
  gap: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.workbench-line-labels span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
