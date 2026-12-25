<template>
  <section class="education-page document-lineage">
    <div class="table-toolbar lineage-toolbar">
      <el-radio-group v-model="viewMode" size="small">
        <el-radio-button value="graph">关系图</el-radio-button>
        <el-radio-button value="list">清单</el-radio-button>
      </el-radio-group>

      <el-input
        v-model="keyword"
        placeholder="搜单据 / 表名 / 关联字段 / 说明"
        clearable
        class="lineage-search"
      />
      <el-checkbox v-model="onlyPending">只看待确认</el-checkbox>
      <el-checkbox v-if="viewMode === 'list'" v-model="onlyRelated">只看有上下游</el-checkbox>

      <template v-if="viewMode === 'graph'">
        <LineageScopePicker
          :nodes="businessNodes"
          :selected="selectedCodes"
          :include-neighbors="includeNeighbors"
          :preset="scopePreset"
          :visible-count="visibleBusinessCount"
          @update:selected="selectedCodes = $event"
          @update:include-neighbors="includeNeighbors = $event"
          @update:preset="scopePreset = $event"
        />
        <el-radio-group v-model="techView" size="small">
          <el-radio-button :value="false">业务</el-radio-button>
          <el-radio-button :value="true">技术</el-radio-button>
        </el-radio-group>
      </template>

      <div class="lineage-toolbar-spacer" />

      <div class="lineage-stat-chips">
        <template v-if="viewMode === 'graph'">
          <span class="lineage-stat-chip">
            <b>{{ visibleBusinessCount }}</b> / {{ businessNodes.length }} 张单据
          </span>
          <span class="lineage-stat-chip"><b>{{ graphEdges.length }}</b> 条关系</span>
          <span v-if="visiblePendingCount" class="lineage-stat-chip is-warn">
            <b>{{ visiblePendingCount }}</b> 项待确认
          </span>
        </template>
        <template v-else>
          <span class="lineage-stat-chip">
            <b>{{ filteredNodes.length }}</b> / {{ allDocuments.length }} 个节点
          </span>
          <span class="lineage-stat-chip"><b>{{ listEdgeCount }}</b> 条关系</span>
          <span v-if="listPendingCount" class="lineage-stat-chip is-warn">
            <b>{{ listPendingCount }}</b> 项待确认
          </span>
        </template>
      </div>

      <el-button-group v-if="viewMode === 'graph'">
        <el-button :icon="Minus" title="缩小" @click="graphRef?.zoomOut()" />
        <el-button @click="graphRef?.fit()">适应</el-button>
        <el-button :icon="Plus" title="放大" @click="graphRef?.zoomIn()" />
      </el-button-group>

      <el-button :icon="Refresh" circle :loading="loading" @click="load" />
      <el-button @click="helpVisible = true">帮助</el-button>
    </div>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />

    <template v-if="viewMode === 'graph'">
      <div v-if="techView" class="lineage-tech-banner">
        <strong>技术视图</strong>
        <span>{{ techFocusHint }}</span>
        <span v-if="techFoldedCount" class="lineage-tech-chip">
          另有 {{ techFoldedCount }} 张未登记表已折叠
        </span>
      </div>

      <div class="lineage-graph-layout">
        <div class="lineage-graph-main">
          <LineageGraph
            ref="graphRef"
            :nodes="graphNodes"
            :edges="graphEdges"
            :active-code="activeCode"
            :matched-codes="matchedCodes"
            :pending-codes="pendingCodes"
            :tech="techView"
            :empty-text="graphEmptyText"
            @node-click="focusNode"
            @pane-click="activeCode = ''"
          />
          <div v-if="hiddenBusinessCount > 0" class="lineage-hidden-chip">
            已隐藏 <b>{{ hiddenBusinessCount }}</b> 张单据
            <button type="button" @click="showAll">显示全部</button>
          </div>
        </div>

        <LineageGraphDetailPanel
          v-if="detailNode"
          :node="detailNode"
          :pending="pendingCodes.has(detailNode.code)"
          :display-edges="detailEdges"
          :raw-edges="rawEdges"
          :node-by-code="nodeByCode"
          @focus="focusNode"
          @close="activeCode = ''"
          @go-page="goPage"
        />
      </div>
    </template>

    <LineageListPane
      v-else
      v-model:active-code="activeCode"
      :documents="allDocuments"
      :filtered-nodes="filteredNodes"
      :display-edges="displayEdges"
      :raw-edges="rawEdges"
      :note="lineage?.note ?? ''"
      @go-page="goPage"
      @go-table="goTable"
    />

    <PageHelpDialog v-model="helpVisible" title="业务链路怎么看" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Minus, Plus, Refresh } from '@element-plus/icons-vue'
import {
  fetchDocumentLineage,
  type DocumentLineage,
  type DocumentLineageNode,
} from '@cornerstone/core/api/system'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import LineageGraph from '@cornerstone/core/views/system/lineage/LineageGraph.vue'
import LineageGraphDetailPanel from '@cornerstone/core/views/system/lineage/LineageGraphDetailPanel.vue'
import LineageListPane from '@cornerstone/core/views/system/lineage/LineageListPane.vue'
import LineageScopePicker from '@cornerstone/core/views/system/lineage/LineageScopePicker.vue'
import {
  countListEdges,
  countListPending,
  filterLineageNodes,
  isPendingNode,
  toDisplayEdges,
} from '@cornerstone/core/views/system/lineage/lineageGraph'

/**
 * 业务单据链路页：关系图（业务/技术两档）与清单（三栏上下游）两种视图。
 *
 * <p>本文件负责数据加载、路由参数联动、范围选择与画布可见性计算；
 * 图内详情面板在 LineageGraphDetailPanel.vue，清单视图在 LineageListPane.vue，
 * 展示方向转换与过滤统计等纯逻辑在 lineageGraph.ts。</p>
 */

/** 技术视图最多补多少张未登记的表，避免把整库表铺成毛线球 */
const TECH_NODE_LIMIT = 18

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const error = ref('')
const lineage = ref<DocumentLineage | null>(null)

const viewMode = ref<'graph' | 'list'>('graph')
const techView = ref(false)
const keyword = ref(typeof route.query.table === 'string' ? route.query.table : '')
const onlyPending = ref(false)
const onlyRelated = ref(false)
const activeCode = ref(typeof route.query.code === 'string' ? route.query.code : '')
const selectedCodes = ref<Set<string>>(new Set())
const includeNeighbors = ref(false)
const scopePreset = ref('all')
const graphRef = ref<InstanceType<typeof LineageGraph> | null>(null)
const helpVisible = ref(false)
let selectionInitialized = false

const helpSections = [
  {
    title: '先选范围',
    text: '「显示单据」可以只选一条业务链，或勾选任意几张单据；打开「包含直接关联」会补上下游 1 跳。',
  },
  {
    title: '盒子与线',
    text: '盒子是业务单据，线是业务关系：实线表示生成 / 流转，虚线表示引用 / 核销，琥珀色表示业务口径还没拍板。',
  },
  {
    title: '悬停与点击',
    text: '悬停盒子会高亮整条上下游链路；点击固定高亮并在右侧展开详情，表名、字段和触发入口都在里面。',
  },
  {
    title: '业务视图 / 技术视图',
    text: '业务视图只看已登记单据；技术视图才显示未登记的表和数据库外键，给排查用。',
  },
  {
    title: '清单视图',
    text: '需要逐条核对时切到「清单」，按模块分组查看上游 / 当前 / 下游三栏。',
  },
]

const nodeByCode = computed(() => {
  const map = new Map<string, DocumentLineageNode>()
  for (const node of lineage.value?.documents ?? []) {
    map.set(node.code, node)
  }
  return map
})

const rawEdges = computed(() => lineage.value?.edges ?? [])
const displayEdges = computed(() => toDisplayEdges(rawEdges.value))
const businessDisplayEdges = computed(() => displayEdges.value.filter((edge) => edge.declared))
const allDocuments = computed(() => lineage.value?.documents ?? [])
const businessNodes = computed(() => allDocuments.value.filter((node) => node.declared))
const businessCodeSet = computed(() => new Set(businessNodes.value.map((node) => node.code)))

function isPending(node: DocumentLineageNode) {
  return isPendingNode(node, rawEdges.value)
}

const pendingCodes = computed(
  () => new Set(allDocuments.value.filter((node) => isPending(node)).map((node) => node.code))
)

/** 「只看待确认」保留选择范围内的待确认项及其上下游 1 跳；范围内没有待确认项就显示空状态 */
const pendingContextCodes = computed(() => {
  const inScope = new Set(
    [...pendingCodes.value].filter((code) => scopeCodes.value.has(code))
  )
  const codes = new Set(inScope)
  for (const edge of displayEdges.value) {
    if (!edge.confirmed) {
      if (scopeCodes.value.has(edge.from)) {
        codes.add(edge.from)
      }
      if (scopeCodes.value.has(edge.to)) {
        codes.add(edge.to)
      }
    }
  }
  const base = new Set(codes)
  for (const edge of businessDisplayEdges.value) {
    if (base.has(edge.from) && scopeCodes.value.has(edge.to)) {
      codes.add(edge.to)
    }
    if (base.has(edge.to) && scopeCodes.value.has(edge.from)) {
      codes.add(edge.from)
    }
  }
  return codes
})

const hasPendingInScope = computed(() =>
  [...pendingCodes.value].some((code) => scopeCodes.value.has(code))
)

/** 选择范围只认已登记单据；「包含直接关联」在业务关系上补 1 跳 */
const scopeCodes = computed(() => {
  const codes = new Set([...selectedCodes.value].filter((code) => businessCodeSet.value.has(code)))
  if (includeNeighbors.value) {
    const base = new Set(codes)
    for (const edge of businessDisplayEdges.value) {
      if (base.has(edge.from)) {
        codes.add(edge.to)
      }
      if (base.has(edge.to)) {
        codes.add(edge.from)
      }
    }
  }
  return codes
})

const visibleBusinessNodes = computed(() => {
  const codes = onlyPending.value ? pendingContextCodes.value : scopeCodes.value
  return businessNodes.value.filter((node) => codes.has(node.code))
})

const visibleBusinessCount = computed(() => visibleBusinessNodes.value.length)

const techExtra = computed(() => {
  if (!techView.value) {
    return { nodes: [] as DocumentLineageNode[], folded: 0 }
  }
  // 技术视图是下钻而不是总览：点开哪张单据，才补它自己的外键表
  const focused = activeCode.value ? nodeByCode.value.get(activeCode.value) : undefined
  if (!focused) {
    return { nodes: [] as DocumentLineageNode[], folded: 0 }
  }
  const base = new Set([focused.code])
  const candidateCodes = new Set<string>()
  for (const edge of displayEdges.value) {
    if (base.has(edge.from) && !base.has(edge.to)) {
      candidateCodes.add(edge.to)
    }
    if (base.has(edge.to) && !base.has(edge.from)) {
      candidateCodes.add(edge.from)
    }
  }
  const candidates = [...candidateCodes]
    .map((code) => nodeByCode.value.get(code))
    .filter((node): node is DocumentLineageNode => Boolean(node && !node.declared))
    .sort((left, right) => left.name.localeCompare(right.name, 'zh-CN'))
  if (!focused.declared && !candidates.some((node) => node.code === focused.code)) {
    candidates.unshift(focused)
  }
  return {
    nodes: candidates.slice(0, TECH_NODE_LIMIT),
    folded: Math.max(0, candidates.length - TECH_NODE_LIMIT),
  }
})

const techFocusHint = computed(() => {
  if (!techView.value) {
    return ''
  }
  const focused = activeCode.value ? nodeByCode.value.get(activeCode.value) : undefined
  if (!focused) {
    return '点击一张单据，查看它关联的数据库表和外键。'
  }
  return `当前只看「${focused.name}」关联的数据库表和外键。`
})

const techFoldedCount = computed(() => techExtra.value.folded)

const graphNodes = computed(() => [...visibleBusinessNodes.value, ...techExtra.value.nodes])

const graphEdges = computed(() => {
  const codes = new Set(graphNodes.value.map((node) => node.code))
  return displayEdges.value.filter((edge) => {
    if (!codes.has(edge.from) || !codes.has(edge.to)) {
      return false
    }
    if (edge.declared) {
      return true
    }
    // 技术视图只补「业务单据 ↔ 未登记表」的外键；单据之间的外键已被业务关系覆盖，不再重复画
    const fromDeclared = nodeByCode.value.get(edge.from)?.declared
    const toDeclared = nodeByCode.value.get(edge.to)?.declared
    return techView.value && Boolean(fromDeclared) !== Boolean(toDeclared)
  })
})

const hiddenBusinessCount = computed(
  () => businessNodes.value.length - visibleBusinessCount.value
)

const visiblePendingCount = computed(() => {
  const codes = new Set(graphNodes.value.map((node) => node.code))
  const nodes = [...pendingCodes.value].filter((code) => codes.has(code)).length
  const edges = graphEdges.value.filter((edge) => !edge.confirmed).length
  return nodes + edges
})

const matchedCodes = computed<Set<string> | null>(() => {
  const word = keyword.value.trim().toLowerCase()
  if (!word) {
    return null
  }
  const codes = new Set<string>()
  for (const node of graphNodes.value) {
    const text = [
      node.name,
      node.code,
      node.primaryTable,
      node.description,
      node.remark,
      ...node.relatedTables,
    ]
      .filter(Boolean)
      .join('\n')
      .toLowerCase()
    if (text.includes(word)) {
      codes.add(node.code)
    }
  }
  for (const edge of graphEdges.value) {
    const text = [
      edge.relation,
      ...edge.linkFields,
      edge.triggerLabel,
      edge.description,
    ]
      .filter(Boolean)
      .join('\n')
      .toLowerCase()
    if (text.includes(word)) {
      codes.add(edge.from)
      codes.add(edge.to)
    }
  }
  return codes
})

const graphEmptyText = computed(() => {
  if (!businessNodes.value.length) {
    return '当前模块没有登记业务单据。实现模块的 DocumentLineageContributor 后会自动出现。'
  }
  if (!scopeCodes.value.size) {
    return '没有选择单据。打开「显示单据」至少选一张。'
  }
  if (onlyPending.value) {
    return hasPendingInScope.value
      ? '没有可显示的待确认项。'
      : '当前选择范围内没有待确认项。'
  }
  return '没有可显示的单据。'
})

const detailNode = computed<DocumentLineageNode | null>(() =>
  activeCode.value ? nodeByCode.value.get(activeCode.value) ?? null : null
)

/** 详情面板的关系集合：技术视图含外键，业务视图只有业务关系 */
const detailEdges = computed(() =>
  techView.value ? displayEdges.value : businessDisplayEdges.value
)

/* ---------- 清单视图统计（工具栏徽标；清单本体在 LineageListPane） ---------- */

const filteredNodes = computed<DocumentLineageNode[]>(() =>
  filterLineageNodes(allDocuments.value, rawEdges.value, displayEdges.value, {
    keyword: keyword.value,
    onlyPending: onlyPending.value,
    onlyRelated: onlyRelated.value,
  })
)

const listEdgeCount = computed(() =>
  countListEdges(
    displayEdges.value,
    new Set(filteredNodes.value.map((node) => node.code))
  )
)

const listPendingCount = computed(() =>
  countListPending(
    filteredNodes.value,
    rawEdges.value,
    new Set(filteredNodes.value.map((node) => node.code))
  )
)

function focusNode(code: string) {
  const node = nodeByCode.value.get(code)
  if (!node) {
    return
  }
  if (!node.declared) {
    techView.value = true
  }
  if (!selectedCodes.value.has(code)) {
    const next = new Set(selectedCodes.value)
    next.add(code)
    selectedCodes.value = next
    scopePreset.value = 'custom'
  }
  activeCode.value = code
  void nextTick(() => graphRef.value?.fit())
}

function showAll() {
  onlyPending.value = false
  selectedCodes.value = new Set(businessNodes.value.map((node) => node.code))
  scopePreset.value = 'all'
}

function goPage(path: string) {
  void router.push(path)
}

function goTable(table: string) {
  void router.push({ path: '/system/endpoint-chain', query: { table } })
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await fetchDocumentLineage()
    lineage.value = data
    const business = data.documents.filter((node) => node.declared)
    const businessSet = new Set(business.map((node) => node.code))
    if (!selectionInitialized) {
      selectedCodes.value = new Set(businessSet)
      selectionInitialized = true
    } else {
      selectedCodes.value = new Set(
        [...selectedCodes.value].filter((code) => businessSet.has(code))
      )
    }

    const queryCode = typeof route.query.code === 'string' ? route.query.code : ''
    const queryNode = queryCode
      ? data.documents.find((node) => node.code === queryCode)
      : undefined
    if (queryNode) {
      if (!queryNode.declared) {
        techView.value = true
      } else if (!selectedCodes.value.has(queryNode.code)) {
        const next = new Set(selectedCodes.value)
        next.add(queryNode.code)
        selectedCodes.value = next
      }
      activeCode.value = queryNode.code
    } else if (activeCode.value && !data.documents.some((node) => node.code === activeCode.value)) {
      activeCode.value = ''
    }
  } catch (err) {
    error.value = err instanceof Error ? err.message : '业务链路加载失败'
  } finally {
    loading.value = false
  }
}

watch(graphNodes, (nodes) => {
  if (activeCode.value && !nodes.some((node) => node.code === activeCode.value)) {
    activeCode.value = ''
  }
})

onMounted(() => {
  void load()
})
</script>

<style scoped>
.document-lineage {
  gap: 12px;
}

.lineage-toolbar {
  row-gap: 8px;
}

.lineage-search {
  width: 240px;
  flex-shrink: 0;
}

.lineage-toolbar-spacer {
  flex: 1 1 auto;
}

.lineage-stat-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.lineage-stat-chip {
  padding: 3px 8px;
  font-size: 11px;
  color: var(--el-text-color-regular);
  white-space: nowrap;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 99px;
}

.lineage-stat-chip b {
  color: var(--el-text-color-primary);
  font-weight: 700;
}

.lineage-stat-chip.is-warn {
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border-color: var(--el-color-warning-light-7);
}

.lineage-tech-banner {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 6px 12px;
  font-size: 11.5px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.lineage-tech-banner strong {
  font-size: 12px;
  color: var(--el-text-color-primary);
}

.lineage-tech-chip {
  padding: 2px 7px;
  font-size: 10.5px;
  color: var(--el-text-color-secondary);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 5px;
}

.lineage-graph-layout {
  position: relative;
  display: flex;
  flex: 1 1 0;
  gap: 10px;
  min-height: 420px;
}

.lineage-graph-main {
  position: relative;
  display: flex;
  flex: 1 1 0;
  min-width: 0;
}

.lineage-hidden-chip {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 5;
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 5px 10px;
  font-size: 11px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 99px;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.08);
}

.lineage-hidden-chip button {
  padding: 0;
  font-size: 11px;
  font-weight: 600;
  color: var(--el-color-primary);
  cursor: pointer;
  background: transparent;
  border: 0;
}

@media (max-width: 1280px) {
  .lineage-search {
    width: 200px;
  }
}
</style>
