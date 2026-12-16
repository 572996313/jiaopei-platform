<template>
  <div class="workbench-stat">
    <div class="workbench-stat-value">{{ statValue }}</div>
    <div v-if="statHint" class="workbench-stat-hint">{{ statHint }}</div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 指标卡（stat）：展示一个数 + 一行说明。
 * 取数结果二选一兼容：
 *   - 对象 { value, hint }（取数器约定，或请求模式配合 settings.valueField/hintField）；
 *   - 直接是数字/字符串（请求模式取回原样，配合 settings.valueField 取字段）。
 * settings.hint 优先于取数结果里的提示，settings.unit 追加在数值后面。
 */
const props = defineProps<{
  data: any
  config: WorkbenchCardConfig | null | undefined
  entry?: { label?: string; to?: string; query?: Record<string, any> } | null
}>()

/** 按点分路径取值，如 "summary.total"；空路径直接返回原对象 */
function pickPath(source: unknown, path: string): unknown {
  if (!path) {
    return source
  }
  const steps = path.split('.')
  let current: any = source
  for (const step of steps) {
    if (current === null || current === undefined) {
      return undefined
    }
    current = current[step as string]
  }
  return current
}

function textOfValue(value: unknown): string {
  if (value === null || value === undefined) {
    return '-'
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}

const settings = computed<Record<string, any>>(() => {
  const raw = props.config?.settings
  return raw && typeof raw === 'object' ? (raw as Record<string, any>) : {}
})

const statValue = computed(() => {
  const settingsValue = settings.value
  const field = typeof settingsValue.valueField === 'string' ? settingsValue.valueField : ''
  let value: unknown
  if (field) {
    value = pickPath(props.data, field)
  } else if (
    props.data &&
    typeof props.data === 'object' &&
    !Array.isArray(props.data) &&
    'value' in (props.data as Record<string, any>)
  ) {
    value = (props.data as Record<string, any>).value
  } else {
    value = props.data
  }
  const unit = typeof settingsValue.unit === 'string' ? settingsValue.unit : ''
  if (value === null || value === undefined) {
    return '-'
  }
  return `${textOfValue(value)}${unit}`
})

const statHint = computed(() => {
  const settingsValue = settings.value
  if (typeof settingsValue.hint === 'string' && settingsValue.hint.trim()) {
    return settingsValue.hint.trim()
  }
  const field = typeof settingsValue.hintField === 'string' ? settingsValue.hintField : 'hint'
  const raw =
    props.data && typeof props.data === 'object' && !Array.isArray(props.data)
      ? (props.data as Record<string, any>)[field]
      : undefined
  return raw === null || raw === undefined ? '' : String(raw)
})
</script>

<style scoped>
.workbench-stat {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  column-gap: 10px;
  row-gap: 2px;
}

.workbench-stat-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--text-primary);
}

.workbench-stat-hint {
  flex-basis: 100%;
  font-size: 12px;
  line-height: 1.4;
  color: var(--text-muted);
}
</style>
