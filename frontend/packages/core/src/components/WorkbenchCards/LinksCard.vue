<template>
  <div v-if="items.length === 0" class="education-empty">{{ emptyText }}</div>
  <div v-else class="quick-link-list" :style="listStyle">
    <button
      v-for="(item, index) in items"
      :key="String(item.key ?? item.to ?? item.label ?? index)"
      type="button"
      class="quick-link-card"
      @click="openLink(item)"
    >
      <div class="quick-link-title">{{ item.label ?? item.title ?? '-' }}</div>
      <div class="quick-link-text">{{ item.hint ?? item.text ?? item.to ?? '' }}</div>
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import type { WorkbenchCardConfig } from '@cornerstone/core/api/system'

/**
 * 入口卡（links）：一列直达其它页面的静态入口，不请求数据（data.mode=none）。
 * 入口清单写在 config.settings.items：[{ label, hint, to, query? }]，开发维护时一眼能看到去哪。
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
  return typeof text === 'string' && text.trim() ? text.trim() : '还没有配置入口'
})

const items = computed<Array<Record<string, any>>>(() => {
  const raw = settings.value.items
  return Array.isArray(raw) ? (raw as Array<Record<string, any>>) : []
})

/** 入口排列：缺省按卡片宽度自动分栏；显式配置 1/2/3 列时按指定列数排 */
const listStyle = computed<Record<string, string>>(() => {
  const columns = settings.value.columns
  if (columns === '1') {
    return { gridTemplateColumns: '1fr' }
  }
  if (columns === '2') {
    return { gridTemplateColumns: 'repeat(2, minmax(0, 1fr))' }
  }
  if (columns === '3') {
    return { gridTemplateColumns: 'repeat(3, minmax(0, 1fr))' }
  }
  return { gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 1fr))' }
})

function openLink(item: Record<string, any>) {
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
.quick-link-list {
  gap: 8px;
}

.quick-link-card {
  min-width: 0;
  padding: 10px 12px;
  border-radius: 12px;
}

.quick-link-title {
  overflow: hidden;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.quick-link-text {
  display: -webkit-box;
  margin-top: 3px;
  overflow: hidden;
  font-size: 12px;
  line-height: 1.4;
  color: var(--text-muted);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
</style>
