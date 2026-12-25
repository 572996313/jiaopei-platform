<template>
  <div class="lineage-layout">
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
              @click="emit('go-page', listSelected.pagePath)"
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
              <el-tag size="small" class="lineage-table-tag" @click="emit('go-table', table)">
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

        <article class="panel-card lineage-note">{{ note }}</article>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { DocumentLineageEdge, DocumentLineageNode } from '@cornerstone/core/api/system'
import {
  edgeKey,
  isPendingNode,
  moduleLabel,
  MODULE_ORDER,
  type DisplayEdge,
} from '@cornerstone/core/views/system/lineage/lineageGraph'

/**
 * 业务链路的清单视图：左侧按模块分组的单据清单，右侧当前单据的上下游三栏。
 *
 * <p>从 DocumentLineageView.vue 拆出。节点过滤（关键词/待确认/有上下游）由父级用
 * lineageGraph.ts 的 filterLineageNodes 完成后传入；当前单据 code 用 defineModel
 * 与父级共享（关系图与清单共用选中态）。</p>
 */

const props = defineProps<{
  /** 全量单据，用于上下游反查节点 */
  documents: DocumentLineageNode[]
  /** 过滤后的单据（父级负责过滤），清单分组与默认选中都基于它 */
  filteredNodes: DocumentLineageNode[]
  displayEdges: DisplayEdge[]
  rawEdges: DocumentLineageEdge[]
  /** 接口返回的链路说明，页脚展示 */
  note: string
}>()

const activeCode = defineModel<string>('activeCode', { required: true })

const emit = defineEmits<{
  (e: 'go-page', path: string): void
  (e: 'go-table', table: string): void
}>()

interface EdgeHit {
  edge: DisplayEdge
  node: DocumentLineageNode
}

function isPending(node: DocumentLineageNode) {
  return isPendingNode(node, props.rawEdges)
}

const groups = computed(() => {
  const byModule = new Map<string, DocumentLineageNode[]>()
  for (const node of props.filteredNodes) {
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
  const nodes = props.filteredNodes
  return nodes.find((node) => node.code === activeCode.value) ?? nodes[0] ?? null
})

const listUpstream = computed<EdgeHit[]>(() => {
  const current = listSelected.value
  if (!current) {
    return []
  }
  return props.displayEdges
    .filter((edge) => edge.to === current.code)
    .map((edge) => ({ edge, node: props.documents.find((doc) => doc.code === edge.from) }))
    .filter((hit): hit is EdgeHit => Boolean(hit.node))
    .sort((left, right) => left.node.name.localeCompare(right.node.name, 'zh-CN'))
})

const listDownstream = computed<EdgeHit[]>(() => {
  const current = listSelected.value
  if (!current) {
    return []
  }
  return props.displayEdges
    .filter((edge) => edge.from === current.code)
    .map((edge) => ({ edge, node: props.documents.find((doc) => doc.code === edge.to) }))
    .filter((hit): hit is EdgeHit => Boolean(hit.node))
    .sort((left, right) => left.node.name.localeCompare(right.node.name, 'zh-CN'))
})

const tablesOf = (node: DocumentLineageNode) => [node.primaryTable, ...node.relatedTables]
</script>

<style scoped>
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

@media (max-width: 1200px) {
  .lineage-layout {
    grid-template-columns: 280px minmax(0, 1fr);
  }

  .lineage-flow {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
