<template>
  <section class="builder-canvas-pane">
    <div class="builder-canvas-bar">
      <div class="builder-canvas-bar-title">
        <span class="builder-pane-title">{{ preview ? '预览模式' : '画布' }}</span>
        <span class="builder-pane-sub">
          {{
            preview
              ? '按当前配置与示例数据渲染，隐藏编辑控件'
              : '拖动卡片调整位置，拖组件面板到画布任意位置插入'
          }}
        </span>
      </div>
      <div class="builder-canvas-bar-actions">
        <el-tag size="small" effect="plain">{{ cards.length }} 张</el-tag>
        <el-button
          v-if="!preview && cards.length"
          size="small"
          text
          type="primary"
          @click="emit('add-blank')"
          >+ 空白卡片</el-button
        >
      </div>
    </div>

    <div
      class="dashboard-grid builder-canvas"
      :class="{ 'is-preview': preview, 'is-empty': !cards.length }"
      @dragover.prevent="emit('canvas-dragover', $event)"
      @drop.prevent="emit('canvas-drop')"
    >
      <template v-if="!cards.length">
        <div class="builder-canvas-empty">
          <div class="builder-empty-icon">＋</div>
          <div class="builder-empty-title">从左侧拖入组件开始搭建</div>
          <div class="builder-hint">
            也可以点击左侧组件卡片，或点上方「空白卡片」手动配置
          </div>
        </div>
      </template>
      <template v-else>
        <article
          v-for="(card, index) in cards"
          :key="index"
          class="panel-card workbench-card builder-canvas-card"
          :class="[
            {
              'panel-card-wide': card.span === '2',
              'panel-card-span3': card.span === '3',
              'panel-card-full': card.span === 'full',
              'workbench-card-stat': card.cardType === 'stat',
              'is-selected': !preview && selectedIndex === index,
              'is-dragging': draggingIndex === index,
              'is-drop-before':
                dropIndex === index && dropPosition === 'before',
              'is-drop-after':
                dropIndex === index && dropPosition === 'after',
            },
            cardSizeClassOf(card.settings?.size),
          ]"
          :title="
            `${card.cardKey || '未设置卡片键'} · ${cardTypeLabel(card.cardType)} · ${spanLabel(card.span)} · ${cardSizeLabelOf(card.settings?.size)}`
          "
          :draggable="preview ? 'false' : 'true'"
          @click="emit('select', index)"
          @dragstart="emit('card-dragstart', index, $event)"
          @dragover.prevent="emit('card-dragover', index, $event)"
          @drop.prevent.stop="emit('card-drop', index, $event)"
          @dragend="emit('drag-end')"
        >
          <div class="workbench-section-head builder-canvas-card-head">
            <div class="builder-card-title-wrap">
              <div class="panel-title">{{ card.cardName || '未命名卡片' }}</div>
              <div v-if="previewHintOf(card)" class="education-context-text">
                {{ previewHintOf(card) }}
              </div>
            </div>
            <div class="workbench-card-actions" @click.stop>
              <template v-if="preview">
                <el-button v-if="card.entryTo" link type="primary">{{
                  card.entryLabel || '查看'
                }}</el-button>
              </template>
              <template v-else>
                <el-button
                  text
                  circle
                  size="small"
                  title="编辑卡片"
                  :icon="Edit"
                  @click="emit('select', index)"
                />
                <el-button
                  text
                  circle
                  size="small"
                  type="danger"
                  title="删除卡片"
                  :icon="Delete"
                  @click="emit('remove', index)"
                />
              </template>
            </div>
          </div>
          <div
            v-if="previewComponentOf(card)"
            class="workbench-card-body builder-canvas-card-body"
          >
            <component
              :is="previewComponentOf(card)"
              :data="previewDataOf(card)"
              :config="previewConfigOf(card)"
              :entry="previewEntryOf(card)"
            />
          </div>
          <div v-else class="education-empty">
            未登记的卡片类型：{{ card.cardType || '未选择' }}
          </div>
          <div v-if="!preview" class="builder-card-foot">
            <span class="builder-card-data-mode"
              >{{ spanLabel(card.span) }} · {{ dataModeLabel(card.dataMode) }}</span
            >
            <span v-if="card.dataMode === 'adapter'" class="builder-card-source">
              {{ card.adapter || '未选取数器' }}
            </span>
            <span v-else-if="card.dataMode === 'request'" class="builder-card-source">
              {{ (card.method || 'GET').toUpperCase() }} {{ card.endpointe || '未填接口' }}
            </span>
            <span v-else class="builder-card-source">不请求数据</span>
            <span class="builder-card-count">#{{ index + 1 }}</span>
          </div>
        </article>
        <div
          v-if="!preview && !!dragSource"
          class="builder-canvas-drop-tail"
          :class="{ 'is-active': dropIndex === cards.length }"
          @dragover.prevent="emit('tail-dragover')"
          @drop.prevent.stop="emit('canvas-drop')"
        >
          拖到这里追加到末尾
        </div>
      </template>
    </div>
  </section>

</template>

<script setup lang="ts">
import { Delete, Edit } from '@element-plus/icons-vue'
import {
  cardSizeClassOf,
  cardSizeLabelOf,
} from '@cornerstone/core/views/workbench/workbenchDisplay'
import { dataModeLabel, previewComponentOf, previewConfigOf, previewDataOf, previewEntryOf, previewHintOf, spanLabel, cardTypeLabel } from '@cornerstone/core/views/system/workbench/cardEditing'
import type { BuilderDragPayload, CardEditItem } from '@cornerstone/core/views/system/workbench/workbenchModel'

/** 工作台搭建器中间画布：按四列网格渲染卡片，支持选中、拖拽排序与拖入插入 */
defineProps<{
  cards: CardEditItem[]
  preview: boolean
  selectedIndex: number
  draggingIndex: number
  dropIndex: number
  dropPosition: 'before' | 'after'
  dragSource: BuilderDragPayload | null
}>()

const emit = defineEmits<{
  (e: 'add-blank'): void
  (e: 'select', index: number): void
  (e: 'remove', index: number): void
  (e: 'drag-end'): void
  (e: 'tail-dragover'): void
  (e: 'canvas-dragover', event: DragEvent): void
  (e: 'canvas-drop'): void
  (e: 'card-dragstart', index: number, event: DragEvent): void
  (e: 'card-dragover', index: number, event: DragEvent): void
  (e: 'card-drop', index: number, event: DragEvent): void
}>()
</script>

<style scoped>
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

.builder-canvas-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--border);
  background: var(--card-bg);
}

.builder-canvas-bar-title {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.builder-canvas-bar-actions {
  display: flex;
  align-items: center;
  flex: none;
  gap: 6px;
}

.builder-canvas {
  flex: 1 1 auto;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  align-content: start;
  min-height: 0;
  overflow-y: auto;
  padding: 10px;
}

.builder-canvas.is-empty {
  display: flex;
  align-items: center;
  justify-content: center;
}

.builder-canvas.is-preview {
  align-content: start;
}

.builder-canvas-empty {
  padding: 48px 24px;
  border: 1.5px dashed var(--border);
  border-radius: 14px;
  text-align: center;
  width: 100%;
}

.builder-empty-icon {
  margin-bottom: 6px;
  font-size: 34px;
  line-height: 1;
  color: var(--tint-ink);
}

.builder-empty-title {
  margin-bottom: 4px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
}

.builder-canvas-card {
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: var(--workbench-card-min-height, 0);
  padding: var(--workbench-card-padding, 14px);
  cursor: grab;
  transition: border-color 0.15s, box-shadow 0.15s, opacity 0.15s;
}

.builder-canvas-card:hover {
  border-color: var(--hover-line);
}

.builder-canvas-card.is-selected {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px var(--el-color-primary);
}

.builder-canvas-card.is-dragging {
  opacity: 0.45;
}

.builder-canvas-card.is-drop-before::before,
.builder-canvas-card.is-drop-after::after {
  position: absolute;
  top: 6px;
  bottom: 6px;
  width: 3px;
  border-radius: 999px;
  background: var(--el-color-primary);
  content: '';
  z-index: 2;
}

.builder-canvas-card.is-drop-before::before {
  left: -7px;
}

.builder-canvas-card.is-drop-after::after {
  position: absolute;
  top: 6px;
  bottom: 6px;
  width: 3px;
  border-radius: 999px;
  background: var(--el-color-primary);
  content: '';
  z-index: 2;
}

.builder-canvas.is-preview .builder-canvas-card {
  cursor: default;
}

.builder-canvas-card.workbench-card-stat {
  padding: var(--workbench-card-padding, 10px 14px);
}

.builder-canvas-card.workbench-card-stat .builder-canvas-card-head {
  margin-bottom: 4px;
}

.builder-canvas-card.workbench-card-stat .panel-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.builder-canvas-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 4px;
  margin-bottom: 8px;
}

.builder-canvas-card-head .panel-title {
  margin-bottom: 0;
  overflow: hidden;
  font-size: 15px;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-card-title-wrap {
  flex: 1 1 auto;
  min-width: 0;
}

.builder-card-title-wrap .education-context-text {
  display: -webkit-box;
  margin-top: 2px;
  overflow: hidden;
  font-size: 11px;
  line-height: 1.4;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.builder-canvas-card .workbench-card-meta {
  display: inline-block;
  margin-left: 6px;
  font-size: 11.5px;
  font-weight: 400;
  color: var(--text-muted);
}

.builder-canvas-card .workbench-card-actions {
  display: flex;
  align-items: center;
  flex: none;
  flex-wrap: wrap;
  gap: 4px;
}

.builder-canvas-card-body {
  flex: 1 1 auto;
  min-height: 0;
  max-height: var(--workbench-card-body-max, 220px);
  overflow-y: auto;
  pointer-events: none;
}

.builder-canvas.is-preview .builder-canvas-card-body {
  max-height: var(--workbench-card-body-max, 340px);
}

.builder-card-foot {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--border);
  font-size: 11px;
  color: var(--text-muted);
}

.builder-card-data-mode {
  flex: none;
  padding: 1px 5px;
  border-radius: 999px;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-weight: 600;
  white-space: nowrap;
}

.builder-card-source {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-card-count {
  flex: none;
  margin-left: auto;
}

.builder-canvas-drop-tail {
  grid-column: 1 / -1;
  padding: 10px;
  border: 1.5px dashed var(--border);
  border-radius: 10px;
  color: var(--text-muted);
  font-size: 12px;
  text-align: center;
  transition: border-color 0.15s, background 0.15s, color 0.15s;
}

.builder-canvas-drop-tail.is-active {
  border-color: var(--el-color-primary);
  background: var(--tint-bg);
  color: var(--tint-ink);
}
</style>
