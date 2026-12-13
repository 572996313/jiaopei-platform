<template>
  <el-popover
    v-model:visible="popoverVisible"
    placement="bottom-start"
    :width="380"
    trigger="click"
    popper-class="lineage-scope-popper"
  >
    <template #reference>
      <el-button>
        显示单据
        <span class="lineage-scope-count">{{ visibleCount }}/{{ nodes.length }}</span>
      </el-button>
    </template>

    <div class="lineage-scope">
      <div class="lineage-scope-head">
        <strong>显示哪些单据</strong>
        <span>只画选中的单据和它们之间的线；不选就不会自动补全。</span>
      </div>

      <div class="lineage-scope-presets">
        <button
          v-for="item in PRESETS"
          :key="item.key"
          type="button"
          class="lineage-scope-preset"
          :class="{ 'is-active': preset === item.key }"
          @click="applyPreset(item.key)"
        >
          {{ item.label }}
        </button>
      </div>

      <el-checkbox
        :model-value="includeNeighbors"
        class="lineage-scope-option"
        @change="onIncludeNeighbors"
      >
        包含直接关联（上下游 1 跳）
      </el-checkbox>

      <div class="lineage-scope-list">
        <div v-for="group in groups" :key="group.key" class="lineage-scope-group">
          <div class="lineage-scope-group-head">
            <span>{{ group.label }} · {{ group.nodes.length }}</span>
            <span>
              <button type="button" @click="selectGroup(group.nodes, true)">全选</button>
              <button type="button" @click="selectGroup(group.nodes, false)">清空</button>
            </span>
          </div>
          <label v-for="node in group.nodes" :key="node.code" class="lineage-scope-row">
            <el-checkbox
              :model-value="selected.has(node.code)"
              @change="toggle(node.code, $event)"
            />
            <span class="lineage-scope-name">{{ node.name }}</span>
            <span class="lineage-scope-table">{{ node.primaryTable }}</span>
          </label>
        </div>
        <div v-if="!nodes.length" class="lineage-scope-empty">当前没有已登记的单据。</div>
      </div>

      <div class="lineage-scope-foot">
        <span>已选 {{ selected.size }} · 显示 {{ visibleCount }} / {{ nodes.length }} 张单据</span>
        <el-button size="small" @click="clear">清空</el-button>
        <el-button size="small" type="primary" @click="popoverVisible = false">完成</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { DocumentLineageNode } from '@cornerstone/core/api/system'
import { CATEGORY_ORDER } from '@cornerstone/core/views/system/lineage/lineageGraph'

const props = defineProps<{
  nodes: DocumentLineageNode[]
  selected: Set<string>
  includeNeighbors: boolean
  preset: string
  visibleCount: number
}>()

const emit = defineEmits<{
  'update:selected': [value: Set<string>]
  'update:includeNeighbors': [value: boolean]
  'update:preset': [value: string]
}>()

const popoverVisible = ref(false)

/** 预设按业务分组取并集；「自定义」只表示当前是手动勾选，不改变选择 */
const PRESETS = [
  { key: 'all', label: '全部业务', categories: null as string[] | null },
  { key: 'fee', label: '收费链', categories: ['主数据', '收费', '金额汇总'] },
  { key: 'teach', label: '排课考勤', categories: ['教务执行'] },
  { key: 'custom', label: '自定义', categories: [] },
]

const groups = computed(() => {
  const byCategory = new Map<string, DocumentLineageNode[]>()
  for (const node of props.nodes) {
    const key = node.category || '未分组'
    const list = byCategory.get(key) ?? []
    list.push(node)
    byCategory.set(key, list)
  }
  return [...byCategory.entries()]
    .sort(([left], [right]) => {
      const leftIndex = CATEGORY_ORDER.indexOf(left)
      const rightIndex = CATEGORY_ORDER.indexOf(right)
      return (leftIndex < 0 ? 99 : leftIndex) - (rightIndex < 0 ? 99 : rightIndex)
    })
    .map(([key, nodes]) => ({ key, label: key, nodes }))
})

function applyPreset(key: string) {
  emit('update:preset', key)
  if (key === 'custom') {
    return
  }
  if (key === 'all') {
    emit('update:selected', new Set(props.nodes.map((node) => node.code)))
    return
  }
  const preset = PRESETS.find((item) => item.key === key)
  if (!preset?.categories?.length) {
    return
  }
  const categories = new Set(preset.categories)
  emit(
    'update:selected',
    new Set(
      props.nodes
        .filter((node) => categories.has(node.category || ''))
        .map((node) => node.code)
    )
  )
}

function toggle(code: string, checked: string | number | boolean) {
  const next = new Set(props.selected)
  if (checked) {
    next.add(code)
  } else {
    next.delete(code)
  }
  emit('update:selected', next)
  emit('update:preset', 'custom')
}

function selectGroup(nodes: DocumentLineageNode[], checked: boolean) {
  const next = new Set(props.selected)
  for (const node of nodes) {
    if (checked) {
      next.add(node.code)
    } else {
      next.delete(node.code)
    }
  }
  emit('update:selected', next)
  emit('update:preset', 'custom')
}

function clear() {
  emit('update:selected', new Set<string>())
  emit('update:preset', 'custom')
}

function onIncludeNeighbors(value: string | number | boolean) {
  emit('update:includeNeighbors', Boolean(value))
}
</script>

<style scoped>
.lineage-scope-count {
  margin-left: 4px;
  font-size: 10.5px;
  font-weight: 500;
  color: var(--el-text-color-secondary);
}

.lineage-scope {
  display: flex;
  flex-direction: column;
}

.lineage-scope-head strong {
  font-size: 13px;
}

.lineage-scope-head span {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  color: var(--el-text-color-secondary);
}

.lineage-scope-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0;
}

.lineage-scope-preset {
  padding: 4px 9px;
  font-size: 11px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 7px;
}

.lineage-scope-preset:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.lineage-scope-preset.is-active {
  font-weight: 600;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary);
}

.lineage-scope-option {
  margin-bottom: 6px;
}

.lineage-scope-list {
  max-height: min(420px, 56vh);
  padding: 4px 2px;
  overflow: auto;
  border-top: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.lineage-scope-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 6px 4px;
  font-size: 10.5px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
}

.lineage-scope-group-head button {
  padding: 0 2px;
  font-size: 10.5px;
  color: var(--el-color-primary);
  cursor: pointer;
  background: transparent;
  border: 0;
}

.lineage-scope-row {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 4px 6px;
  cursor: pointer;
  border-radius: 6px;
}

.lineage-scope-row:hover {
  background: var(--el-fill-color-lighter);
}

.lineage-scope-name {
  flex: 1 1 auto;
  font-size: 12px;
}

.lineage-scope-table {
  max-width: 150px;
  overflow: hidden;
  font-family: ui-monospace, 'SFMono-Regular', Consolas, monospace;
  font-size: 10px;
  color: var(--el-text-color-placeholder);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lineage-scope-empty {
  padding: 16px 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.lineage-scope-foot {
  display: flex;
  gap: 8px;
  align-items: center;
  padding-top: 10px;
}

.lineage-scope-foot > span {
  flex: 1 1 auto;
  font-size: 10.5px;
  color: var(--el-text-color-secondary);
}
</style>
