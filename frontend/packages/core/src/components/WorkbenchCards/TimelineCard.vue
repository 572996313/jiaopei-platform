<template>
  <div v-if="items.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="workbench-timeline">
    <div
      v-for="(item, index) in items"
      :key="String(item.key ?? item.id ?? index)"
      class="workbench-timeline-item"
    >
      <div class="workbench-timeline-time">{{ item.time ?? '-' }}</div>
      <div class="workbench-timeline-main">
        <div class="workbench-timeline-title">
          {{ item.title ?? '-' }}
          <el-tag
            v-if="item.tag && item.tag.label"
            size="small"
            :type="item.tag.type || 'info'"
            >{{ item.tag.label }}</el-tag
          >
        </div>
        <div v-if="item.text" class="workbench-timeline-text">{{ item.text }}</div>
      </div>
      <div v-if="item.progress" class="workbench-timeline-progress">{{ item.progress }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 时间线卡（timeline）：按时间顺序回看一天/一段流程的执行节奏。
 * 取数结果约定为数组，每项字段：key/time/title/text/progress/tag({ label, type })。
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

const items = computed<Array<Record<string, any>>>(() => {
  const data = props.data
  if (Array.isArray(data)) {
    return data as Array<Record<string, any>>
  }
  if (data && typeof data === 'object') {
    const record = data as Record<string, any>
    if (Array.isArray(record.records)) {
      return record.records as Array<Record<string, any>>
    }
    if (Array.isArray(record.items)) {
      return record.items as Array<Record<string, any>>
    }
  }
  return []
})
</script>

<style scoped>
.workbench-timeline {
  display: grid;
  gap: 8px;
}

.workbench-timeline-item {
  display: grid;
  grid-template-columns: 92px minmax(0, 1fr) 140px;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--subtle-bg);
}

.workbench-timeline-time {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}

.workbench-timeline-main {
  display: grid;
  gap: 6px;
}

.workbench-timeline-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-weight: 700;
  color: var(--text-primary);
}

.workbench-timeline-text,
.workbench-timeline-progress {
  color: var(--text-secondary);
  font-size: 13px;
}

.workbench-timeline-progress {
  align-self: center;
  justify-self: end;
  font-weight: 700;
  color: var(--tint-ink);
}

@media (max-width: 900px) {
  .workbench-timeline-item {
    grid-template-columns: 1fr;
  }

  .workbench-timeline-progress {
    justify-self: start;
  }
}
</style>
