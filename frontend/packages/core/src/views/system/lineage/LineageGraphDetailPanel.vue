<template>
  <aside class="lineage-detail-panel">
    <div class="lineage-detail-head">
      <div>
        <div class="lineage-detail-kicker">
          {{ node.declared ? '业务单据' : '数据库表 · 仅表' }}
        </div>
        <h3>{{ node.name }}</h3>
      </div>
      <el-button text circle :icon="Close" title="关闭" @click="emit('close')" />
    </div>

    <p class="lineage-detail-desc">
      {{ node.description || '没有填写业务说明。' }}
    </p>

    <div class="lineage-detail-tags">
      <el-tag size="small" effect="plain">{{ categoryLabel(node.category) }}</el-tag>
      <el-tag size="small" type="info" effect="plain">
        {{ moduleLabel(node.moduleKey) }}
      </el-tag>
      <el-tag size="small" type="info" effect="plain" class="lineage-mono">
        {{ node.primaryTable }}
      </el-tag>
      <el-tag v-if="pending" size="small" type="warning" effect="plain">待确认</el-tag>
    </div>

    <el-alert
      v-if="node.remark"
      :title="node.remark"
      type="warning"
      :closable="false"
      show-icon
      class="lineage-detail-alert"
    />
    <el-alert
      v-if="!node.declared"
      title="这张表还没有登记业务上下游关系；如果它属于某个单据，请在模块的 DocumentLineageContributor 里补充。"
      type="info"
      :closable="false"
      show-icon
      class="lineage-detail-alert"
    />

    <div class="lineage-detail-section">上游 · 从这些单据来</div>
    <button
      v-for="item in upstream"
      :key="item.key"
      type="button"
      class="lineage-rel-item"
      @click="emit('focus', item.node.code)"
    >
      <span class="lineage-rel-name">{{ item.node.name }}</span>
      <span class="lineage-rel-verb">← {{ item.edge.relation }}</span>
    </button>
    <div v-if="!upstream.length" class="lineage-rel-empty">没有已登记的上游单据</div>

    <div class="lineage-detail-section">下游 · 会影响这些单据</div>
    <button
      v-for="item in downstream"
      :key="item.key"
      type="button"
      class="lineage-rel-item"
      @click="emit('focus', item.node.code)"
    >
      <span class="lineage-rel-name">{{ item.node.name }}</span>
      <span class="lineage-rel-verb">{{ item.edge.relation }} →</span>
    </button>
    <div v-if="!downstream.length" class="lineage-rel-empty">没有已登记的下游单据</div>

    <template v-if="selfEdges.length">
      <div class="lineage-detail-section">自引用</div>
      <div v-for="edge in selfEdges" :key="edgeKey(edge)" class="lineage-self-note">
        ↻ {{ edge.relation }}：{{ edge.description }}
      </div>
    </template>

    <div class="lineage-detail-section">触发入口</div>
    <div v-if="triggers.length" class="lineage-trigger-list">
      <span
        v-for="trigger in triggers"
        :key="trigger.label"
        class="lineage-trigger-chip"
        :title="trigger.endpoint || undefined"
      >
        {{ trigger.label }}
      </span>
    </div>
    <div v-else class="lineage-rel-empty">没有界面触发入口</div>

    <el-button v-if="node.pagePath" class="lineage-detail-go" @click="emit('go-page', node.pagePath)">
      去页面
    </el-button>
    <p class="lineage-detail-note">{{ note }}</p>
  </aside>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Close } from '@element-plus/icons-vue'
import type { DocumentLineageEdge, DocumentLineageNode } from '@cornerstone/core/api/system'
import {
  categoryLabel,
  edgeKey,
  moduleLabel,
  type DisplayEdge,
} from '@cornerstone/core/views/system/lineage/lineageGraph'

/**
 * 关系图视图右侧的节点详情面板：上下游关系、自引用、触发入口与业务备注。
 *
 * <p>从 DocumentLineageView.vue 拆出；关系集合由父级按当前视图模式（业务/技术）
 * 过滤后传入，面板内部只做按当前节点的聚合与文案拼装。</p>
 */

const props = defineProps<{
  node: DocumentLineageNode
  /** 当前节点是否命中「待确认」口径 */
  pending: boolean
  /** 按视图模式过滤后的展示方向关系（业务视图只有业务关系，技术视图含外键） */
  displayEdges: DisplayEdge[]
  /** 原始关系，用于收集自引用（自环不进画布） */
  rawEdges: DocumentLineageEdge[]
  nodeByCode: Map<string, DocumentLineageNode>
}>()

const emit = defineEmits<{
  (e: 'focus', code: string): void
  (e: 'close'): void
  (e: 'go-page', path: string): void
}>()

interface DetailRelation {
  key: string
  edge: DisplayEdge
  node: DocumentLineageNode
}

const upstream = computed<DetailRelation[]>(() =>
  props.displayEdges
    .filter((edge) => edge.to === props.node.code)
    .map((edge) => ({ key: edgeKey(edge), edge, node: props.nodeByCode.get(edge.from) }))
    .filter((item): item is DetailRelation => Boolean(item.node))
)

const downstream = computed<DetailRelation[]>(() =>
  props.displayEdges
    .filter((edge) => edge.from === props.node.code)
    .map((edge) => ({ key: edgeKey(edge), edge, node: props.nodeByCode.get(edge.to) }))
    .filter((item): item is DetailRelation => Boolean(item.node))
)

const selfEdges = computed(() =>
  props.rawEdges.filter(
    (edge) => edge.from === props.node.code && edge.to === props.node.code
  )
)

const triggers = computed(() => {
  const found = new Map<string, string | null>()
  for (const item of [...upstream.value, ...downstream.value]) {
    if (item.edge.triggerLabel) {
      found.set(item.edge.triggerLabel, item.edge.triggerEndpoint ?? null)
    }
  }
  return [...found.entries()].map(([label, endpoint]) => ({ label, endpoint }))
})

const note = computed(() => {
  const parts: string[] = []
  const relations = [...upstream.value, ...downstream.value]
  if (relations.some((item) => item.edge.reversed)) {
    parts.push('「核销」按阅读方向画成 应收明细 → 收款流水；数据里的引用方向相反。')
  }
  if (selfEdges.value.length) {
    parts.push('「结转」字段已预留，当前没有任何服务读写，是否启用待业务确认。')
  }
  if (!props.node.declared) {
    parts.push('技术视图节点：只在排查时出现，业务视图默认隐藏。')
  }
  if (!parts.length) {
    parts.push('图为业务关系，不代表某一次请求的实际数据流。')
  }
  return parts.join(' ')
})
</script>

<style scoped>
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

@media (max-width: 1280px) {
  .lineage-detail-panel {
    flex-basis: 300px;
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
