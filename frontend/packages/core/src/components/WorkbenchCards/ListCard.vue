<template>
  <div v-if="items.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="mini-list">
    <button
      v-for="(item, index) in items"
      :key="String(item.key ?? item.id ?? index)"
      type="button"
      class="mini-list-item"
      :class="{ 'is-warning': item.warning === true || item.tagType === 'warning' }"
      @click="openItem(item)"
    >
      <strong>{{ item.title ?? '-' }}</strong>
      <span v-if="item.text">{{ item.text }}</span>
      <span v-if="item.meta" class="workbench-item-meta">{{ item.meta }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 列表卡（list）：逐条列出待办/提醒类条目。
 * 取数结果约定为数组（请求模式若包一层 records/items/list 也能识别），每项字段：
 *   key/title/text/meta/warning/tagType，以及可选跳转 to + query。
 * 项上没有 to 时，整条按卡片入口（config.entry）跳转。
 */
const props = defineProps<{
  data: any
  config: WorkbenchCardConfig | null | undefined
  entry?: { label?: string; to?: string; query?: Record<string, any> } | null
}>()

const router = useRouter()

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
    if (Array.isArray(record.list)) {
      return record.list as Array<Record<string, any>>
    }
  }
  return []
})

function openItem(item: Record<string, any>) {
  const target = item?.to || props.entry?.to
  if (!target) {
    return
  }
  const query = item?.query || props.entry?.query
  if (query && typeof query === 'object') {
    router.push({ path: String(target), query })
    return
  }
  router.push(String(target))
}
</script>

<style scoped>
.mini-list {
  display: grid;
  gap: 8px;
}

.mini-list-item {
  display: grid;
  gap: 4px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 12px;
  color: var(--tint-ink);
  background: var(--subtle-bg);
  text-align: left;
  cursor: pointer;
}

.mini-list-item strong {
  font-size: 14px;
  color: var(--text-primary);
}

.mini-list-item span {
  color: var(--text-secondary);
  font-size: 12.5px;
  line-height: 1.45;
}

.mini-list-item.is-warning {
  border-color: rgba(249, 199, 79, 0.46);
  background: var(--soft-warn-bg);
}
</style>
