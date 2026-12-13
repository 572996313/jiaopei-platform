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

        <aside v-if="detailNode" class="lineage-detail-panel">
          <div class="lineage-detail-head">
            <div>
              <div class="lineage-detail-kicker">
                {{ detailNode.declared ? '业务单据' : '数据库表 · 仅表' }}
              </div>
              <h3>{{ detailNode.name }}</h3>
            </div>
            <el-button text circle :icon="Close" title="关闭" @click="activeCode = ''" />
          </div>

          <p class="lineage-detail-desc">
            {{ detailNode.description || '没有填写业务说明。' }}
          </p>

          <div class="lineage-detail-tags">
            <el-tag size="small" effect="plain">{{ categoryLabel(detailNode.category) }}</el-tag>
            <el-tag size="small" type="info" effect="plain">
              {{ moduleLabel(detailNode.moduleKey) }}
            </el-tag>
            <el-tag size="small" type="info" effect="plain" class="lineage-mono">
              {{ detailNode.primaryTable }}
            </el-tag>
            <el-tag v-if="pendingCodes.has(detailNode.code)" size="small" type="warning" effect="plain">
              待确认
            </el-tag>
          </div>

          <el-alert
            v-if="detailNode.remark"
            :title="detailNode.remark"
            type="warning"
            :closable="false"
            show-icon
            class="lineage-detail-alert"
          />
          <el-alert
            v-if="!detailNode.declared"
            title="这张表还没有登记业务上下游关系；如果它属于某个单据，请在模块的 DocumentLineageContributor 里补充。"
            type="info"
            :closable="false"
            show-icon
            class="lineage-detail-alert"
          />

          <div class="lineage-detail-section">上游 · 从这些单据来</div>
          <button
            v-for="item in detailUpstream"
            :key="item.key"
            type="button"
            class="lineage-rel-item"
            @click="focusNode(item.node.code)"
          >
            <span class="lineage-rel-name">{{ item.node.name }}</span>
            <span class="lineage-rel-verb">← {{ item.edge.relation }}</span>
          </button>
          <div v-if="!detailUpstream.length" class="lineage-rel-empty">没有已登记的上游单据</div>

          <div class="lineage-detail-section">下游 · 会影响这些单据</div>
          <button
            v-for="item in detailDownstream"
            :key="item.key"
            type="button"
            class="lineage-rel-item"
            @click="focusNode(item.node.code)"
          >
            <span class="lineage-rel-name">{{ item.node.name }}</span>
            <span class="lineage-rel-verb">{{ item.edge.relation }} →</span>
          </button>
          <div v-if="!detailDownstream.length" class="lineage-rel-empty">没有已登记的下游单据</div>

          <template v-if="detailSelfEdges.length">
            <div class="lineage-detail-section">自引用</div>
            <div v-for="edge in detailSelfEdges" :key="edgeKey(edge)" class="lineage-self-note">
              ↻ {{ edge.relation }}：{{ edge.description }}
            </div>
          </template>

          <div class="lineage-detail-section">触发入口</div>
          <div v-if="detailTriggers.length" class="lineage-trigger-list">
            <span
              v-for="trigger in detailTriggers"
              :key="trigger.label"
              class="lineage-trigger-chip"
              :title="trigger.endpoint || undefined"
            >
              {{ trigger.label }}
            </span>
          </div>
          <div v-else class="lineage-rel-empty">没有界面触发入口</div>

          <el-button
            v-if="detailNode.pagePath"
            class="lineage-detail-go"
            @click="goPage(detailNode.pagePath)"
          >
            去页面
          </el-button>
          <p class="lineage-detail-note">{{ detailNote }}</p>
        </aside>
      </div>
    </template>

    <div v-else class="lineage-layout">
      <aside class="panel-card lineage-list">
        <div v-for="group in groups" :key="group.key" class="lineage-group">
          <div class="lineage-group-head">
            {{ group.label }}
            <span>{{ group.nodes.length }}</span>
          </div>
          <button
            v-for="node in group.nodes"
            :key="node.code"
            type="button"
            class="lineage-node-item"
            :class="{ 'is-active': listSelected?.code === node.code }"
            @click="activeCode = node.code"
          >
            <span class="lineage-node-name">{{ node.name }}</span>
            <code class="lineage-node-table">{{ node.primaryTable }}</code>
            <el-tag v-if="!node.declared" size="small" type="info" effect="plain">仅表</el-tag>
            <el-tag v-else-if="isPending(node)" size="small" type="warning" effect="plain">
              待确认
            </el-tag>
          </button>
        </div>
        <div v-if="!groups.length" class="lineage-empty">
          没有匹配的单据，换个关键词试试——直接搜表名也可以。
        </div>
      </aside>

      <div class="lineage-detail">
        <div v-if="!listSelected" class="panel-card lineage-empty-large">
          当前模块没有登记业务单据。实现模块的
          <code>DocumentLineageContributor</code> 后会自动出现。
        </div>

        <template v-else>
          <article class="panel-card lineage-head">
            <div class="lineage-title-row">
              <strong class="lineage-title">{{ listSelected.name }}</strong>
              <el-tag size="small" effect="plain">{{ moduleLabel(listSelected.moduleKey) }}</el-tag>
              <el-tag v-if="!listSelected.declared" size="small" type="info" effect="plain">
                仅表 · 未登记关系
              </el-tag>
              <el-tag v-if="!listSelected.confirmed" size="small" type="warning" effect="plain">
                业务口径待确认
              </el-tag>
              <el-button
                v-if="listSelected.pagePath"
                link
                type="primary"
                size="small"
                @click="goPage(listSelected.pagePath)"
              >
                去页面
              </el-button>
            </div>
            <div class="lineage-code">{{ listSelected.code }}</div>
            <div v-if="listSelected.description" class="lineage-description">
              {{ listSelected.description }}
            </div>
            <div class="lineage-tables">
              <span class="lineage-tables-label">数据表</span>
              <el-tooltip
                v-for="table in tablesOf(listSelected)"
                :key="table"
                content="在接口链路里反查这张表"
                placement="top"
              >
                <el-tag size="small" class="lineage-table-tag" @click="goTable(table)">
                  {{ table }}
                </el-tag>
              </el-tooltip>
            </div>
            <el-alert
              v-if="listSelected.remark"
              :title="listSelected.remark"
              type="warning"
              :closable="false"
              show-icon
              class="lineage-remark"
            />
            <el-alert
              v-if="!listSelected.declared"
              title="这张表还没有登记业务上下游关系；如果它属于某个单据，请在模块的 DocumentLineageContributor 里补充。"
              type="info"
              :closable="false"
              show-icon
              class="lineage-remark"
            />
          </article>

          <div class="lineage-flow">
            <article class="panel-card lineage-column">
              <div class="lineage-column-title">
                上游 · 从这些单据来
                <span>{{ listUpstream.length }}</span>
              </div>
              <button
                v-for="item in listUpstream"
                :key="edgeKey(item.edge)"
                type="button"
                class="lineage-edge-card"
                @click="activeCode = item.node.code"
              >
                <div class="lineage-edge-head">
                  <strong>{{ item.node.name }}</strong>
                  <el-tag size="small" effect="plain">{{ item.edge.relation }}</el-tag>
                  <el-tag v-if="!item.edge.declared" size="small" type="info" effect="plain">
                    外键
                  </el-tag>
                  <el-tag v-if="!item.edge.confirmed" size="small" type="warning" effect="plain">
                    待确认
                  </el-tag>
                </div>
                <div class="lineage-edge-meta">
                  关联字段 <code>{{ item.edge.linkFields.join('、') }}</code>
                </div>
                <div v-if="item.edge.triggerLabel" class="lineage-edge-meta">
                  触发 {{ item.edge.triggerLabel }}
                </div>
                <div v-if="item.edge.triggerEndpoint" class="lineage-edge-endpoint">
                  {{ item.edge.triggerEndpoint }}
                </div>
                <div v-if="item.edge.description" class="lineage-edge-desc">
                  {{ item.edge.description }}
                </div>
              </button>
              <div v-if="!listUpstream.length" class="lineage-muted">没有已登记的上游单据</div>
            </article>

            <article class="panel-card lineage-column lineage-current">
              <div class="lineage-column-title">当前单据</div>
              <div class="lineage-current-card">
                <strong>{{ listSelected.name }}</strong>
                <code>{{ listSelected.primaryTable }}</code>
                <span class="lineage-muted">
                  上游 {{ listUpstream.length }} · 下游 {{ listDownstream.length }}
                </span>
              </div>
              <div class="lineage-muted">
                点左右两栏的单据可切换当前单据，顺着关系一跳一跳走；不会一次展开整张图。
              </div>
            </article>

            <article class="panel-card lineage-column">
              <div class="lineage-column-title">
                下游 · 会影响这些单据
                <span>{{ listDownstream.length }}</span>
              </div>
              <button
                v-for="item in listDownstream"
                :key="edgeKey(item.edge)"
                type="button"
                class="lineage-edge-card"
                @click="activeCode = item.node.code"
              >
                <div class="lineage-edge-head">
                  <strong>{{ item.node.name }}</strong>
                  <el-tag size="small" effect="plain">{{ item.edge.relation }}</el-tag>
                  <el-tag v-if="!item.edge.declared" size="small" type="info" effect="plain">
                    外键
                  </el-tag>
                  <el-tag v-if="!item.edge.confirmed" size="small" type="warning" effect="plain">
                    待确认
                  </el-tag>
                </div>
                <div class="lineage-edge-meta">
                  关联字段 <code>{{ item.edge.linkFields.join('、') }}</code>
                </div>
                <div v-if="item.edge.triggerLabel" class="lineage-edge-meta">
                  触发 {{ item.edge.triggerLabel }}
                </div>
                <div v-if="item.edge.triggerEndpoint" class="lineage-edge-endpoint">
                  {{ item.edge.triggerEndpoint }}
                </div>
                <div v-if="item.edge.description" class="lineage-edge-desc">
                  {{ item.edge.description }}
                </div>
              </button>
              <div v-if="!listDownstream.length" class="lineage-muted">没有已登记的下游单据</div>
            </article>
          </div>

          <article class="panel-card lineage-note">{{ lineage?.note }}</article>
        </template>
      </div>
    </div>

    <PageHelpDialog v-model="helpVisible" title="业务链路怎么看" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Close, Minus, Plus, Refresh } from '@element-plus/icons-vue'
import {
  fetchDocumentLineage,
  type DocumentLineage,
  type DocumentLineageNode,
} from '@cornerstone/core/api/system'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import LineageGraph from '@cornerstone/core/views/system/lineage/LineageGraph.vue'
import LineageScopePicker from '@cornerstone/core/views/system/lineage/LineageScopePicker.vue'
import {
  categoryLabel,
  edgeKey,
  isPendingNode,
  toDisplayEdges,
  type DisplayEdge,
} from '@cornerstone/core/views/system/lineage/lineageGraph'

const MODULE_LABELS: Record<string, string> = {
  core: '底座',
  organization: '组织',
  education: '教务',
  other: '其他',
}
const MODULE_ORDER = ['core', 'organization', 'education', 'other']

/** 技术视图最多补多少张未登记的表，避免把整库表铺成毛线球 */
const TECH_NODE_LIMIT = 18

interface EdgeHit {
  edge: DisplayEdge
  node: DocumentLineageNode
}

interface DetailRelation {
  key: string
  edge: DisplayEdge
  node: DocumentLineageNode
}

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

const moduleLabel = (key: string) => MODULE_LABELS[key] || key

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

const detailEdges = computed(() =>
  techView.value ? displayEdges.value : businessDisplayEdges.value
)

const detailUpstream = computed<DetailRelation[]>(() => {
  const code = activeCode.value
  if (!code) {
    return []
  }
  return detailEdges.value
    .filter((edge) => edge.to === code)
    .map((edge) => ({ key: edgeKey(edge), edge, node: nodeByCode.value.get(edge.from) }))
    .filter((item): item is DetailRelation => Boolean(item.node))
})

const detailDownstream = computed<DetailRelation[]>(() => {
  const code = activeCode.value
  if (!code) {
    return []
  }
  return detailEdges.value
    .filter((edge) => edge.from === code)
    .map((edge) => ({ key: edgeKey(edge), edge, node: nodeByCode.value.get(edge.to) }))
    .filter((item): item is DetailRelation => Boolean(item.node))
})

const detailSelfEdges = computed(() =>
  rawEdges.value.filter((edge) => edge.from === activeCode.value && edge.to === activeCode.value)
)

const detailTriggers = computed(() => {
  const triggers = new Map<string, string | null>()
  for (const item of [...detailUpstream.value, ...detailDownstream.value]) {
    if (item.edge.triggerLabel) {
      triggers.set(item.edge.triggerLabel, item.edge.triggerEndpoint ?? null)
    }
  }
  return [...triggers.entries()].map(([label, endpoint]) => ({ label, endpoint }))
})

const detailNote = computed(() => {
  if (!detailNode.value) {
    return ''
  }
  const parts: string[] = []
  const relations = [...detailUpstream.value, ...detailDownstream.value]
  if (relations.some((item) => item.edge.reversed)) {
    parts.push('「核销」按阅读方向画成 应收明细 → 收款流水；数据里的引用方向相反。')
  }
  if (detailSelfEdges.value.length) {
    parts.push('「结转」字段已预留，当前没有任何服务读写，是否启用待业务确认。')
  }
  if (!detailNode.value.declared) {
    parts.push('技术视图节点：只在排查时出现，业务视图默认隐藏。')
  }
  if (!parts.length) {
    parts.push('图为业务关系，不代表某一次请求的实际数据流。')
  }
  return parts.join(' ')
})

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

/* ---------- 清单视图 ---------- */

const filteredNodes = computed<DocumentLineageNode[]>(() => {
  const word = keyword.value.trim().toLowerCase()
  return allDocuments.value.filter((node) => {
    if (onlyPending.value && !isPending(node)) {
      return false
    }
    if (onlyRelated.value && !hasEdges(node)) {
      return false
    }
    if (!word) {
      return true
    }
    return [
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
      .includes(word)
  })
})

function hasEdges(node: DocumentLineageNode) {
  return displayEdges.value.some((edge) => edge.from === node.code || edge.to === node.code)
}

const filteredCodeSet = computed(() => new Set(filteredNodes.value.map((node) => node.code)))

const listEdgeCount = computed(
  () =>
    displayEdges.value.filter(
      (edge) => filteredCodeSet.value.has(edge.from) && filteredCodeSet.value.has(edge.to)
    ).length
)

const listPendingCount = computed(() => {
  const nodes = filteredNodes.value.filter((node) => !node.confirmed).length
  const edges = rawEdges.value.filter(
    (edge) =>
      filteredCodeSet.value.has(edge.from) &&
      filteredCodeSet.value.has(edge.to) &&
      !edge.confirmed
  ).length
  return nodes + edges
})

const groups = computed(() => {
  const byModule = new Map<string, DocumentLineageNode[]>()
  for (const node of filteredNodes.value) {
    const list = byModule.get(node.moduleKey) ?? []
    list.push(node)
    byModule.set(node.moduleKey, list)
  }
  const keys = [...byModule.keys()].sort((left, right) => {
    const leftIndex = MODULE_ORDER.indexOf(left)
    const rightIndex = MODULE_ORDER.indexOf(right)
    return (leftIndex < 0 ? 99 : leftIndex) - (rightIndex < 0 ? 99 : rightIndex)
  })
  return keys.map((key) => ({ key, label: moduleLabel(key), nodes: byModule.get(key) ?? [] }))
})

const listSelected = computed<DocumentLineageNode | null>(() => {
  const nodes = filteredNodes.value
  return nodes.find((node) => node.code === activeCode.value) ?? nodes[0] ?? null
})

const listUpstream = computed<EdgeHit[]>(() => {
  const current = listSelected.value
  if (!current) {
    return []
  }
  return displayEdges.value
    .filter((edge) => edge.to === current.code)
    .map((edge) => ({ edge, node: nodeByCode.value.get(edge.from) }))
    .filter((hit): hit is EdgeHit => Boolean(hit.node))
    .sort((left, right) => left.node.name.localeCompare(right.node.name, 'zh-CN'))
})

const listDownstream = computed<EdgeHit[]>(() => {
  const current = listSelected.value
  if (!current) {
    return []
  }
  return displayEdges.value
    .filter((edge) => edge.from === current.code)
    .map((edge) => ({ edge, node: nodeByCode.value.get(edge.to) }))
    .filter((hit): hit is EdgeHit => Boolean(hit.node))
    .sort((left, right) => left.node.name.localeCompare(right.node.name, 'zh-CN'))
})

const tablesOf = (node: DocumentLineageNode) => [node.primaryTable, ...node.relatedTables]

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

.lineage-detail-panel {
  flex: 0 0 330px;
  padding: 14px 16px 20px;
  overflow: auto;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}

.lineage-detail-head {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  justify-content: space-between;
}

.lineage-detail-kicker {
  font-size: 10.5px;
  color: var(--el-text-color-secondary);
  text-transform: uppercase;
  letter-spacing: 0.08em;
}

.lineage-detail-head h3 {
  margin: 4px 0 0;
  font-size: 17px;
  line-height: 1.3;
}

.lineage-detail-desc {
  margin: 10px 0 12px;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--el-text-color-regular);
}

.lineage-detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}

.lineage-mono {
  font-family: ui-monospace, 'SFMono-Regular', Consolas, monospace;
}

.lineage-detail-alert {
  margin-bottom: 10px;
}

.lineage-detail-section {
  margin: 16px 0 7px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
  letter-spacing: 0.04em;
}

.lineage-rel-item {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 8px 9px;
  margin-bottom: 6px;
  font-size: 12px;
  text-align: left;
  cursor: pointer;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.lineage-rel-item:hover {
  border-color: var(--el-color-primary);
}

.lineage-rel-name {
  font-weight: 600;
}

.lineage-rel-verb {
  font-size: 10.5px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}

.lineage-rel-empty {
  padding: 3px 0 7px;
  font-size: 11.5px;
  color: var(--el-text-color-secondary);
}

.lineage-self-note {
  padding: 8px 10px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-7);
  border-radius: 8px;
}

.lineage-trigger-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.lineage-trigger-chip {
  padding: 3px 7px;
  font-size: 10.5px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 5px;
}

.lineage-detail-go {
  width: 100%;
  margin-top: 16px;
}

.lineage-detail-note {
  margin-top: 12px;
  font-size: 10.5px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

/* ---------- 清单视图（保留原有三栏） ---------- */

.lineage-layout {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* 视口填充：basis 必须写 0，写 auto 会按内容长高、左右两块就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.lineage-list {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: auto;
  padding: 10px;
  gap: 4px;
}

.lineage-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 6px 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-secondary);
}

.lineage-group-head span {
  font-weight: 400;
}

.lineage-node-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  grid-template-areas:
    'name tag'
    'table tag';
  gap: 2px 8px;
  width: 100%;
  padding: 7px 8px;
  text-align: left;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 6px;
  cursor: pointer;
}

.lineage-node-item:hover {
  background: var(--el-fill-color-light);
}

.lineage-node-item.is-active {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-7);
}

.lineage-node-name {
  grid-area: name;
  font-size: 13px;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lineage-node-table {
  grid-area: table;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lineage-node-item :deep(.el-tag) {
  grid-area: tag;
  align-self: center;
}

.lineage-empty,
.lineage-empty-large {
  padding: 24px 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.lineage-detail {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 0;
  overflow: hidden;
}

.lineage-head {
  flex-shrink: 0;
  padding: 12px 14px;
}

.lineage-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.lineage-title {
  font-size: 16px;
}

.lineage-code {
  margin-top: 4px;
  font-family: monospace;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.lineage-description {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}

.lineage-tables {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
}

.lineage-tables-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.lineage-table-tag {
  cursor: pointer;
  font-family: monospace;
}

.lineage-remark {
  margin-top: 10px;
}

.lineage-flow {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 210px minmax(0, 1fr);
  gap: 10px;
  flex: 1 1 0;
  min-height: 0;
}

.lineage-column {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
  overflow: auto;
  padding: 12px;
}

.lineage-column-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-secondary);
}

.lineage-column-title span {
  font-weight: 400;
}

.lineage-current {
  justify-content: flex-start;
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-7);
}

.lineage-current-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 8px;
}

.lineage-current-card code {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.lineage-edge-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  cursor: pointer;
}

.lineage-edge-card:hover {
  border-color: var(--el-color-primary-light-5);
}

.lineage-edge-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 13px;
}

.lineage-edge-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.5;
}

.lineage-edge-meta code {
  color: var(--el-text-color-regular);
}

.lineage-edge-endpoint {
  font-family: monospace;
  font-size: 11px;
  color: var(--el-color-primary);
  word-break: break-all;
}

.lineage-edge-desc {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}

.lineage-muted {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.lineage-note {
  flex-shrink: 0;
  padding: 10px 14px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

@media (max-width: 1280px) {
  .lineage-detail-panel {
    flex-basis: 300px;
  }

  .lineage-search {
    width: 200px;
  }
}

@media (max-width: 1200px) {
  .lineage-layout {
    grid-template-columns: 280px minmax(0, 1fr);
  }

  .lineage-flow {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 980px) {
  .lineage-detail-panel {
    position: absolute;
    top: 0;
    right: 0;
    bottom: 0;
    z-index: 10;
    width: min(340px, 86vw);
    box-shadow: -8px 0 24px rgba(15, 23, 42, 0.12);
  }
}
</style>
