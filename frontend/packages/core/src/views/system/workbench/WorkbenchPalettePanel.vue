<template>
  <aside class="builder-palette">
    <div class="builder-pane-head">
      <div class="builder-pane-title">组件面板</div>
      <span class="builder-pane-sub">{{ usedCount }} 张已用</span>
    </div>
    <el-input
      v-model="keyword"
      size="small"
      clearable
      :prefix-icon="Search"
      placeholder="搜索组件"
      class="builder-palette-search"
    />
    <div class="builder-palette-scroll">
      <div
        v-for="group in groups"
        :key="group.label"
        class="builder-palette-group"
      >
        <div class="builder-palette-group-title">{{ group.label }}</div>
        <div class="builder-palette-grid">
          <button
            v-for="item in group.items"
            :key="item.type"
            type="button"
            class="builder-palette-item"
            draggable="true"
            :title="item.description || item.label"
            @dragstart="emit('drag-start', item.type, $event)"
            @dragend="emit('drag-end')"
            @click="emit('add', item.type)"
          >
            <span class="builder-palette-icon">
              <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
              <span v-else>{{ item.name.slice(0, 1) }}</span>
            </span>
            <span class="builder-palette-label">{{ item.name }}</span>
            <span class="builder-palette-plus">+</span>
          </button>
        </div>
      </div>
      <div v-if="!groups.length" class="builder-hint">没有匹配的卡片组件</div>
    </div>
    <div class="builder-palette-foot">拖到画布任意位置，或点击直接追加到末尾</div>
  </aside>

</template>

<script setup lang="ts">
import { Search } from '@element-plus/icons-vue'
import type { PaletteGroup } from '@cornerstone/core/views/system/workbench/workbenchModel'

/** 工作台搭建器左侧组件面板：按卡片类型分组展示，点击或拖入画布添加卡片 */
defineProps<{
  groups: PaletteGroup[]
  usedCount: number
}>()

const keyword = defineModel<string>('keyword', { required: true })

const emit = defineEmits<{
  (e: 'add', type: string): void
  (e: 'drag-start', type: string, event: DragEvent): void
  (e: 'drag-end'): void
}>()
</script>

<style scoped>
.builder-pane-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px 8px;
}

.builder-pane-title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary);
}

.builder-pane-sub {
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-muted);
}

.builder-hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-muted);
}

.builder-palette-search {
  width: auto;
  margin: 0 12px 8px;
}

.builder-palette-scroll {
  display: grid;
  flex: 1 1 auto;
  gap: 12px;
  align-content: start;
  min-height: 0;
  overflow-y: auto;
  padding: 0 12px 10px;
}

.builder-palette-group-title {
  margin-bottom: 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-muted);
  letter-spacing: 0.04em;
}

.builder-palette-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}

.builder-palette-item {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-width: 0;
  padding: 9px 4px;
  border: 1px solid var(--border);
  border-radius: 9px;
  background: var(--card-bg);
  color: var(--text-primary);
  text-align: center;
  cursor: grab;
  transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s;
}

.builder-palette-item:hover {
  border-color: var(--el-color-primary);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  transform: translateY(-1px);
}

.builder-palette-item:active {
  cursor: grabbing;
}

.builder-palette-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-size: 15px;
}

.builder-palette-label {
  max-width: 100%;
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.2;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-palette-plus {
  position: absolute;
  top: 2px;
  right: 4px;
  font-size: 12px;
  line-height: 1;
  color: var(--el-color-primary);
  opacity: 0;
  transition: opacity 0.15s;
}

.builder-palette-item:hover .builder-palette-plus {
  opacity: 1;
}

.builder-palette-foot {
  padding: 8px 12px;
  border-top: 1px dashed var(--border);
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-muted);
}
</style>
