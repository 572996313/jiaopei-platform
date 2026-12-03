<template>
  <div class="filter-bar">
    <div class="filter-bar-filters" :class="{ 'is-collapsed': collapsible && !expanded }">
      <slot />
    </div>
    <div class="filter-bar-tail">
      <el-button
        v-if="collapsible"
        class="filter-bar-toggle"
        link
        type="primary"
        @click="expanded = !expanded"
      >
        {{ expanded ? '收起' : `展开（${itemCount - collapseAt}）` }}
        <el-icon class="filter-bar-toggle-icon" :class="{ 'is-up': expanded }"
          ><ArrowDown
        /></el-icon>
      </el-button>
      <slot name="extra" />
      <el-button type="primary" :loading="loading" @click="emit('query')">查询</el-button>
      <el-button :disabled="loading" @click="emit('reset')">重置</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Comment, Fragment, Text, computed, ref, useSlots, type VNode } from 'vue'
import { ArrowDown } from '@element-plus/icons-vue'

/**
 * 全站统一筛选栏:一行内左侧筛选控件、右侧固定「查询」「重置」两颗按钮。
 * 触发口径:只有点按钮才发事件,控件本身不许 @change 自动查询(输入框回车除外)。
 * 控件超过 collapse-at 个时默认收起(限一行),点「展开(N)」铺开。
 *
 * 页面主操作按钮不在这条线上:它们属于上方的 .table-toolbar(按钮靠左、说明靠右),
 * 本栏只有 .education-context-text 这类短句说明在整屏没有按钮时才用 #extra 挂右侧。
 *
 * 筛选控件直接写在默认插槽里,一个控件 = 一个子节点;控件数即折叠判据。
 * 需要"标题 + 控件"并排时(统计区间、配置化的字段名),两者必须包在同一个元素里
 * (如 <span class="filter-bar-group">),否则标题会被当成一个控件多算一次。
 */
const props = withDefaults(
  defineProps<{
    /** 查询进行中:查询按钮转圈、重置按钮禁用 */
    loading?: boolean
    /** 收起阈值,控件数超过它才出现「展开」;传 0 关闭折叠 */
    collapseAt?: number
  }>(),
  { loading: false, collapseAt: 4 }
)

const emit = defineEmits<{
  query: []
  reset: []
}>()

const slots = useSlots()
const expanded = ref(false)

/** v-for 渲染出来的子节点是 Fragment,要摊开逐个计;空白与注释不算控件 */
function countNodes(nodes: VNode[]): number {
  return nodes.reduce((total, node) => {
    if (!node || node.type === Comment || node.type === Text) return total
    if (node.type === Fragment && Array.isArray(node.children)) {
      return total + countNodes(node.children as VNode[])
    }
    return total + 1
  }, 0)
}

const itemCount = computed(() => countNodes(slots.default?.() ?? []))
const collapsible = computed(() => props.collapseAt > 0 && itemCount.value > props.collapseAt)
</script>

<style scoped>
.filter-bar {
  display: flex;
  align-items: flex-start;
  /* 窄屏时整条工具栏换行:右侧按钮整体落到下一行,而不是被左侧控件挤到溢出去 */
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.filter-bar-filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  /* 基准宽取 0:换行判断只看尾部按钮要不要独占一行,不被筛选控件的固有宽度误触发 */
  flex: 1 1 0;
  /* 但不许压到控件宽度以下:压过了控件会溢出到尾部按钮上,整条工具栏换行更清楚 */
  min-width: min-content;
}

/* 收起态:只显示第一行,展开后恢复自然高度 */
.filter-bar-filters.is-collapsed {
  max-height: 28px;
  overflow: hidden;
}

/* 尾部按钮宽度固定,不许被左侧筛选控件挤窄:一旦允许收缩,按钮会被压到内容宽以下,
   在 main 上撑出横向滚动条(控件多的页面尤其明显)。放不下时整条工具栏换行,
   尾部按钮整体落到下一行,按钮本身永远保持完整。 */
.filter-bar-tail {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 0 0 auto;
  margin-left: auto;
}

/* 与工具栏紧凑按钮同高,保证「展开」与「查询/重置」在同一基线 */
.filter-bar-toggle {
  height: 28px;
}

.filter-bar-toggle-icon {
  margin-left: 2px;
  transition: transform 0.2s;
}

.filter-bar-toggle-icon.is-up {
  transform: rotate(180deg);
}
</style>
