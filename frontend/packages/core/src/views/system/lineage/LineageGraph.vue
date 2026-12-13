<template>
  <div
    ref="stageRef"
    class="lineage-graph-stage"
    :class="{ 'has-focus': focusSet, 'is-dragging': dragging }"
    @pointerdown="onPointerDown"
    @pointermove="onPointerMove"
    @pointerup="onPointerUp"
    @pointercancel="onPointerUp"
    @wheel.prevent="onWheel"
    @click="onStageClick"
    @dragstart.prevent
  >
    <div class="lineage-graph-canvas" :style="canvasStyle">
      <svg
        class="lineage-graph-edges"
        :width="layout.width"
        :height="layout.height"
        :viewBox="`0 0 ${layout.width} ${layout.height}`"
        aria-hidden="true"
      >
        <defs>
          <marker
            id="lineage-arrow"
            markerWidth="9"
            markerHeight="9"
            refX="8"
            refY="4.5"
            orient="auto"
            markerUnits="strokeWidth"
          >
            <path d="M0,0 L9,4.5 L0,9 z" fill="var(--el-text-color-placeholder)" />
          </marker>
          <marker
            id="lineage-arrow-active"
            markerWidth="9"
            markerHeight="9"
            refX="8"
            refY="4.5"
            orient="auto"
            markerUnits="strokeWidth"
          >
            <path d="M0,0 L9,4.5 L0,9 z" fill="var(--el-color-primary)" />
          </marker>
          <marker
            id="lineage-arrow-amber"
            markerWidth="9"
            markerHeight="9"
            refX="8"
            refY="4.5"
            orient="auto"
            markerUnits="strokeWidth"
          >
            <path d="M0,0 L9,4.5 L0,9 z" fill="var(--el-color-warning)" />
          </marker>
          <marker
            id="lineage-arrow-tech"
            markerWidth="9"
            markerHeight="9"
            refX="8"
            refY="4.5"
            orient="auto"
            markerUnits="strokeWidth"
          >
            <path d="M0,0 L9,4.5 L0,9 z" fill="var(--el-text-color-secondary)" />
          </marker>
        </defs>

        <g
          v-for="item in layout.edges"
          :key="item.key"
          class="lineage-gedge"
          :class="{
            'is-dashed': !item.edge.confirmed || !item.edge.declared,
            'is-pending': !item.edge.confirmed,
            'is-tech': !item.edge.declared,
            'is-active': isEdgeActive(item.edge),
            'is-search-dim': isEdgeSearchDim(item.edge),
          }"
        >
          <path :d="item.path" :marker-end="markerFor(item.edge)" />
          <g
            v-if="item.edge.declared || isEdgeActive(item.edge)"
            class="lineage-gedge-label"
            :transform="`translate(${item.label.x}, ${item.label.y})`"
          >
            <rect
              :x="-item.label.width / 2"
              y="-9"
              :width="item.label.width"
              height="18"
              rx="6"
            />
            <text text-anchor="middle" y="3.5">{{ item.edge.relation }}</text>
          </g>
        </g>
      </svg>

      <button
        v-for="item in layout.nodes"
        :key="item.node.code"
        type="button"
        class="lineage-gnode"
        :class="[
          `cat-${categoryKey(item.node.category)}`,
          {
            'is-tech': tech,
            'is-active': isNodeActive(item.node.code),
            'is-search-dim': isNodeSearchDim(item.node.code),
          },
        ]"
        :style="{
          left: `${item.x}px`,
          top: `${item.y}px`,
          width: `${NODE_WIDTH}px`,
          height: `${NODE_HEIGHT}px`,
        }"
        :title="item.node.description || item.node.name"
        @mouseenter="hoverCode = item.node.code"
        @mouseleave="hoverCode = ''"
        @click.stop="emit('node-click', item.node.code)"
      >
        <span class="lineage-gnode-bar" />
        <span class="lineage-gnode-top">
          <span class="lineage-gnode-title">{{ item.node.name }}</span>
          <span v-if="pendingCodes.has(item.node.code)" class="lineage-gnode-badge">待确认</span>
        </span>
        <span class="lineage-gnode-hint">{{ nodeHint(item.node) }}</span>
        <span v-if="tech" class="lineage-gnode-table">{{ item.node.primaryTable }}</span>
      </button>
    </div>

    <div v-if="!nodes.length" class="lineage-graph-empty">
      <span>{{ emptyText }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import dagre from '@dagrejs/dagre'
import type { DocumentLineageNode } from '@cornerstone/core/api/system'
import {
  categoryKey,
  collectPath,
  edgeKey,
  nodeHint,
  type DisplayEdge,
} from '@cornerstone/core/views/system/lineage/lineageGraph'

const props = withDefaults(
  defineProps<{
    nodes: DocumentLineageNode[]
    edges: DisplayEdge[]
    activeCode?: string | null
    matchedCodes?: Set<string> | null
    pendingCodes?: Set<string>
    tech?: boolean
    emptyText?: string
  }>(),
  {
    activeCode: '',
    matchedCodes: null,
    pendingCodes: () => new Set<string>(),
    tech: false,
    emptyText: '没有可显示的单据',
  }
)

const emit = defineEmits<{
  'node-click': [code: string]
  'pane-click': []
}>()

/** 卡片尺寸与画布留白；dagre 只负责算中心点，渲染仍用绝对定位的 HTML 卡片 */
const NODE_WIDTH = 184
const NODE_HEIGHT = 92
const STAGE_PADDING = 28

interface LayoutNode {
  node: DocumentLineageNode
  x: number
  y: number
}

interface LayoutEdge {
  key: string
  edge: DisplayEdge
  path: string
  label: { x: number; y: number; width: number }
}

interface Point {
  x: number
  y: number
}

const stageRef = ref<HTMLElement | null>(null)
const hoverCode = ref('')
const scale = ref(1)
const translateX = ref(0)
const translateY = ref(0)
const dragging = ref(false)

const visibleCodes = computed(() => new Set(props.nodes.map((node) => node.code)))

/** 悬停优先，其次点击固定；鼠标移开后回到固定节点 */
const focusCode = computed(() => hoverCode.value || props.activeCode || '')

const focusSet = computed(() => {
  if (!focusCode.value || !visibleCodes.value.has(focusCode.value)) {
    return null
  }
  return collectPath(focusCode.value, props.edges, visibleCodes.value)
})

const layout = computed(() => {
  const graph = new dagre.graphlib.Graph({ multigraph: true })
  graph.setGraph({
    rankdir: 'LR',
    nodesep: 36,
    ranksep: 92,
    marginx: STAGE_PADDING,
    marginy: STAGE_PADDING,
  })
  graph.setDefaultEdgeLabel(() => ({}))

  // 固定插入顺序，避免每次刷新时同一层节点的上下顺序漂移
  const sorted = [...props.nodes].sort((left, right) => {
    const leftKey = `${categoryKey(left.category)}:${left.name}`
    const rightKey = `${categoryKey(right.category)}:${right.name}`
    return leftKey.localeCompare(rightKey, 'zh-CN')
  })

  for (const node of sorted) {
    graph.setNode(node.code, { width: NODE_WIDTH, height: NODE_HEIGHT })
  }
  for (const edge of props.edges) {
    if (!graph.hasNode(edge.from) || !graph.hasNode(edge.to)) {
      continue
    }
    graph.setEdge(edge.from, edge.to, {}, edgeKey(edge))
  }

  dagre.layout(graph)

  const nodeMap = new Map<string, LayoutNode>()
  const nodes: LayoutNode[] = []
  let maxRight = 0
  let maxBottom = 0
  for (const node of sorted) {
    const position = graph.node(node.code)
    const x = position.x - NODE_WIDTH / 2
    const y = position.y - NODE_HEIGHT / 2
    const item = { node, x, y }
    nodes.push(item)
    nodeMap.set(node.code, item)
    maxRight = Math.max(maxRight, x + NODE_WIDTH)
    maxBottom = Math.max(maxBottom, y + NODE_HEIGHT)
  }

  const edges: LayoutEdge[] = []
  for (const edge of props.edges) {
    const from = nodeMap.get(edge.from)
    const to = nodeMap.get(edge.to)
    if (!from || !to) {
      continue
    }
    const label = graph.edge({ v: edge.from, w: edge.to, name: edgeKey(edge) })
    const points = label?.points?.length
      ? label.points
      : [
          { x: from.x + NODE_WIDTH, y: from.y + NODE_HEIGHT / 2 },
          { x: to.x, y: to.y + NODE_HEIGHT / 2 },
        ]
    edges.push({
      key: edgeKey(edge),
      edge,
      path: roundedPath(points),
      label: labelPosition(points, edge.relation),
    })
  }

  return {
    nodes,
    edges,
    width: Math.max(maxRight + STAGE_PADDING, 320),
    height: Math.max(maxBottom + STAGE_PADDING, 240),
  }
})

const canvasStyle = computed(() => ({
  width: `${layout.value.width}px`,
  height: `${layout.value.height}px`,
  transform: `translate(${translateX.value}px, ${translateY.value}px) scale(${scale.value})`,
}))

function roundedPath(points: Point[]): string {
  if (points.length < 2) {
    return ''
  }
  let path = `M ${points[0].x} ${points[0].y}`
  for (let index = 1; index < points.length - 1; index += 1) {
    const previous = points[index - 1]
    const current = points[index]
    const next = points[index + 1]
    const inLength = Math.hypot(current.x - previous.x, current.y - previous.y)
    const outLength = Math.hypot(next.x - current.x, next.y - current.y)
    const radius = Math.min(10, inLength / 2, outLength / 2)
    if (radius < 0.5) {
      path += ` L ${current.x} ${current.y}`
      continue
    }
    const start = {
      x: current.x + ((previous.x - current.x) / inLength) * radius,
      y: current.y + ((previous.y - current.y) / inLength) * radius,
    }
    const end = {
      x: current.x + ((next.x - current.x) / outLength) * radius,
      y: current.y + ((next.y - current.y) / outLength) * radius,
    }
    path += ` L ${start.x} ${start.y} Q ${current.x} ${current.y} ${end.x} ${end.y}`
  }
  const last = points[points.length - 1]
  return `${path} L ${last.x} ${last.y}`
}

/** 标签放在折线中点；横向段往上抬一点，避免压住线 */
function labelPosition(points: Point[], relation: string) {
  let total = 0
  const lengths: number[] = []
  for (let index = 0; index < points.length - 1; index += 1) {
    const length = Math.hypot(
      points[index + 1].x - points[index].x,
      points[index + 1].y - points[index].y
    )
    lengths.push(length)
    total += length
  }

  let remain = total / 2
  let point = points[0]
  let horizontal = true
  for (let index = 0; index < lengths.length; index += 1) {
    const length = lengths[index]
    if (remain <= length || index === lengths.length - 1) {
      const ratio = length > 0 ? remain / length : 0
      const start = points[index]
      const end = points[index + 1]
      point = {
        x: start.x + (end.x - start.x) * ratio,
        y: start.y + (end.y - start.y) * ratio,
      }
      horizontal = Math.abs(end.x - start.x) >= Math.abs(end.y - start.y)
      break
    }
    remain -= length
  }

  return {
    x: point.x,
    y: point.y - (horizontal ? 12 : 0),
    width: Math.max(30, Array.from(relation).length * 11.5 + 12),
  }
}

function isNodeActive(code: string): boolean {
  return Boolean(focusSet.value?.nodes.has(code))
}

function isNodeSearchDim(code: string): boolean {
  return Boolean(props.matchedCodes && !props.matchedCodes.has(code))
}

function isEdgeActive(edge: DisplayEdge): boolean {
  return Boolean(focusSet.value?.edges.has(edgeKey(edge)))
}

function isEdgeSearchDim(edge: DisplayEdge): boolean {
  if (!props.matchedCodes) {
    return false
  }
  return !props.matchedCodes.has(edge.from) || !props.matchedCodes.has(edge.to)
}

function markerFor(edge: DisplayEdge): string {
  if (isEdgeActive(edge)) {
    return 'url(#lineage-arrow-active)'
  }
  if (!edge.confirmed) {
    return 'url(#lineage-arrow-amber)'
  }
  if (!edge.declared) {
    return 'url(#lineage-arrow-tech)'
  }
  return 'url(#lineage-arrow)'
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value))
}

function fit() {
  const stage = stageRef.value
  if (!stage) {
    return
  }
  const { width, height } = layout.value
  const stageWidth = stage.clientWidth
  const stageHeight = stage.clientHeight
  if (!stageWidth || !stageHeight) {
    return
  }
  const nextScale = clamp(
    Math.min((stageWidth - 48) / width, (stageHeight - 48) / height),
    0.4,
    1.12
  )
  scale.value = nextScale
  translateX.value = (stageWidth - width * nextScale) / 2
  translateY.value = (stageHeight - height * nextScale) / 2
}

function zoomAt(anchorX: number, anchorY: number, targetScale: number) {
  const nextScale = clamp(targetScale, 0.4, 1.8)
  const ratio = nextScale / scale.value
  translateX.value = anchorX - (anchorX - translateX.value) * ratio
  translateY.value = anchorY - (anchorY - translateY.value) * ratio
  scale.value = nextScale
}

function zoomIn() {
  const stage = stageRef.value
  if (stage) {
    zoomAt(stage.clientWidth / 2, stage.clientHeight / 2, scale.value * 1.15)
  }
}

function zoomOut() {
  const stage = stageRef.value
  if (stage) {
    zoomAt(stage.clientWidth / 2, stage.clientHeight / 2, scale.value / 1.15)
  }
}

function onWheel(event: WheelEvent) {
  const stage = stageRef.value
  if (!stage) {
    return
  }
  const rect = stage.getBoundingClientRect()
  const anchorX = event.clientX - rect.left
  const anchorY = event.clientY - rect.top
  const factor = event.deltaY < 0 ? 1.12 : 1 / 1.12
  zoomAt(anchorX, anchorY, scale.value * factor)
}

let dragStart = { x: 0, y: 0, translateX: 0, translateY: 0 }
let dragMoved = false

function onPointerDown(event: PointerEvent) {
  if (event.button !== 0) {
    return
  }
  const target = event.target as HTMLElement
  if (target.closest('.lineage-gnode')) {
    return
  }
  // 清掉别处遗留的选区，避免按住时把已选中的文字拖进画布
  window.getSelection()?.removeAllRanges()
  const stage = event.currentTarget as HTMLElement
  dragging.value = true
  dragMoved = false
  dragStart = {
    x: event.clientX,
    y: event.clientY,
    translateX: translateX.value,
    translateY: translateY.value,
  }
  stage.setPointerCapture(event.pointerId)
}

function onPointerMove(event: PointerEvent) {
  if (!dragging.value) {
    return
  }
  const deltaX = event.clientX - dragStart.x
  const deltaY = event.clientY - dragStart.y
  if (Math.abs(deltaX) + Math.abs(deltaY) > 4) {
    dragMoved = true
  }
  translateX.value = dragStart.translateX + deltaX
  translateY.value = dragStart.translateY + deltaY
}

function onPointerUp(event: PointerEvent) {
  if (!dragging.value) {
    return
  }
  dragging.value = false
  const stage = event.currentTarget as HTMLElement
  if (stage.hasPointerCapture(event.pointerId)) {
    stage.releasePointerCapture(event.pointerId)
  }
}

function onStageClick(event: MouseEvent) {
  if (dragMoved) {
    dragMoved = false
    return
  }
  const target = event.target as HTMLElement
  if (target.closest('.lineage-gnode')) {
    return
  }
  emit('pane-click')
}

let resizeObserver: ResizeObserver | null = null

onMounted(() => {
  if (stageRef.value) {
    resizeObserver = new ResizeObserver(() => fit())
    resizeObserver.observe(stageRef.value)
  }
  void nextTick(fit)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
})

watch(layout, () => {
  void nextTick(fit)
})

defineExpose({ fit, zoomIn, zoomOut })
</script>

<style scoped>
.lineage-graph-stage {
  position: relative;
  flex: 1 1 0;
  min-height: 420px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background-color: var(--el-bg-color);
  background-image: radial-gradient(circle, var(--el-border-color-lighter) 1px, transparent 1px);
  background-size: 18px 18px;
  cursor: grab;
  touch-action: none;
  /* 画布只用来拖拽/缩放：禁止选中文字，否则第二次拖动会变成浏览器拖文字 */
  user-select: none;
  -webkit-user-select: none;
}

.lineage-graph-stage.is-dragging {
  cursor: grabbing;
}

.lineage-graph-canvas {
  position: absolute;
  left: 0;
  top: 0;
  transform-origin: 0 0;
}

.lineage-graph-stage:not(.is-dragging) .lineage-graph-canvas {
  transition: transform 0.18s ease;
}

.lineage-graph-edges {
  position: absolute;
  inset: 0;
  overflow: visible;
  pointer-events: none;
}

.lineage-gedge path {
  fill: none;
  stroke: var(--el-text-color-placeholder);
  stroke-width: 1.5;
  stroke-linecap: round;
  transition: stroke 0.16s, opacity 0.16s;
}

.lineage-gedge.is-dashed path {
  stroke-dasharray: 5 5;
}

.lineage-gedge.is-pending path {
  stroke: var(--el-color-warning);
}

.lineage-gedge.is-tech path {
  stroke: var(--el-text-color-secondary);
}

.lineage-gedge.is-active path {
  stroke: var(--el-color-primary);
  stroke-width: 2.4;
}

.lineage-gedge-label rect {
  fill: var(--el-bg-color);
  stroke: var(--el-border-color-lighter);
}

.lineage-gedge-label text {
  font-size: 10.5px;
  font-weight: 500;
  fill: var(--el-text-color-secondary);
}

.lineage-gedge.is-active .lineage-gedge-label text {
  fill: var(--el-color-primary);
  font-weight: 700;
}

.lineage-gedge.is-active .lineage-gedge-label rect {
  stroke: var(--el-color-primary);
}

.lineage-graph-stage.has-focus .lineage-gedge:not(.is-active) {
  opacity: 0.12;
}

.lineage-graph-stage.has-focus .lineage-gedge:not(.is-active) .lineage-gedge-label {
  opacity: 0.08;
}

.lineage-gedge.is-search-dim {
  opacity: 0.08;
}

.lineage-gnode {
  position: absolute;
  z-index: 2;
  display: flex;
  flex-direction: column;
  padding: 9px 12px 9px 15px;
  overflow: hidden;
  color: var(--el-text-color-primary);
  text-align: left;
  cursor: pointer;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 11px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.05);
  transition: opacity 0.16s, border-color 0.16s, box-shadow 0.16s, transform 0.16s;
}

.lineage-gnode:hover {
  border-color: var(--el-color-primary);
  box-shadow: 0 8px 20px rgba(15, 23, 42, 0.1);
  transform: translateY(-1px);
}

.lineage-gnode-bar {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 4px;
  background: var(--group-color, var(--el-text-color-placeholder));
  border-radius: 11px 0 0 11px;
}

.lineage-gnode.cat-master {
  --group-color: #64748b;
}

.lineage-gnode.cat-fee {
  --group-color: #2d6cdf;
}

.lineage-gnode.cat-teach {
  --group-color: #0f766e;
}

.lineage-gnode.cat-amount {
  --group-color: #b8862f;
}

.lineage-gnode.cat-table,
.lineage-gnode.cat-other {
  --group-color: #94a3b8;
}

.lineage-gnode.cat-table {
  background: var(--el-fill-color-lighter);
  border-style: dashed;
}

:global(html.dark) .lineage-gnode.cat-fee {
  --group-color: #60a5fa;
}

:global(html.dark) .lineage-gnode.cat-teach {
  --group-color: #5eead4;
}

:global(html.dark) .lineage-gnode.cat-amount {
  --group-color: #e6c15c;
}

.lineage-gnode-top {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  justify-content: space-between;
}

.lineage-gnode-title {
  display: -webkit-box;
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  font-size: 13.5px;
  font-weight: 700;
  line-height: 1.3;
  word-break: break-all;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.lineage-gnode-hint {
  display: -webkit-box;
  margin-top: 3px;
  overflow: hidden;
  font-size: 11px;
  line-height: 1.35;
  color: var(--el-text-color-secondary);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.lineage-gnode.is-tech .lineage-gnode-hint {
  -webkit-line-clamp: 1;
}

.lineage-gnode-table {
  margin-top: 4px;
  overflow: hidden;
  font-family: ui-monospace, 'SFMono-Regular', Consolas, monospace;
  font-size: 10px;
  color: var(--el-text-color-placeholder);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lineage-gnode-badge {
  flex-shrink: 0;
  padding: 0 6px;
  font-size: 9.5px;
  font-weight: 600;
  line-height: 16px;
  color: var(--el-color-warning);
  white-space: nowrap;
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-7);
  border-radius: 99px;
}

.lineage-gnode.is-active {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 3px var(--el-color-primary-light-8), 0 8px 20px rgba(15, 23, 42, 0.1);
  transform: translateY(-1px);
}

.lineage-graph-stage.has-focus .lineage-gnode:not(.is-active) {
  opacity: 0.2;
}

.lineage-gnode.is-search-dim {
  opacity: 0.15;
}

.lineage-graph-empty {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  pointer-events: none;
}

.lineage-graph-empty span {
  padding: 18px 24px;
  font-size: 12px;
  line-height: 1.8;
  color: var(--el-text-color-secondary);
  text-align: center;
  background: var(--el-bg-color);
  border: 1px dashed var(--el-border-color);
  border-radius: 12px;
}
</style>
