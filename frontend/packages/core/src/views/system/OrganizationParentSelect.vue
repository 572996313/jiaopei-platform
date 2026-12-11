<template>
  <el-tree-select
    v-model="value"
    :data="options"
    node-key="id"
    check-strictly
    default-expand-all
    clearable
    filterable
    :props="treeProps"
    :placeholder="field.placeholder || '不选则为顶级组织'"
    :disabled="disabled"
    :loading="loading"
    class="configurable-form-control"
    @visible-change="handleVisibleChange"
  />
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchInstitutionTree, type InstitutionTreeNode } from '@cornerstone/core/api/tenant'
import type { FormFieldConfig, FormMode } from '@cornerstone/core/components/ConfigurableList/types'
import { toMessage } from '@cornerstone/core/utils/error'

/**
 * 上级组织选择器。
 *
 * 组织是树形结构，普通 el-select 装不下层级；这里用 el-tree-select 直接选节点。
 * 编辑时要把当前节点及其整棵子树从候选里剪掉——后端会拒绝「挂到自己或下级」，
 * 前端先剪掉，避免操作员选完才收到 400。
 *
 * 当前节点 id 不在 model 里（ConfigurableForm 只为配置字段建 model），所以由
 * ConfigurableForm 额外透传 initial（编辑态是整行数据），从 initial.id 取。
 */
const props = defineProps<{
  field: FormFieldConfig
  model: Record<string, any>
  disabled?: boolean
  mode?: FormMode
  /** 弹窗初值：编辑态含行 id，用于剪掉自身子树 */
  initial?: Record<string, any>
}>()

const treeProps = { label: 'orgName', children: 'children' }
const treeData = ref<InstitutionTreeNode[]>([])
const loading = ref(false)

const value = computed<string | null>({
  get: () => {
    const raw = props.model[props.field.field]
    return raw === null || raw === undefined || raw === '' ? null : String(raw)
  },
  set: (next) => {
    // 插槽控件与 ConfigurableForm 共用同一份响应式 model，这里就是表单值的写入口
    // eslint-disable-next-line vue/no-mutating-props
    props.model[props.field.field] = next ?? null
  },
})

/** 编辑态剪掉当前节点及其后代；新增态返回完整树 */
const options = computed(() => {
  const editingId = props.initial?.id
  return editingId ? pruneTree(treeData.value, String(editingId)) : treeData.value
})

function pruneTree(nodes: InstitutionTreeNode[], id: string): InstitutionTreeNode[] {
  return nodes
    .filter((node) => String(node.id) !== id)
    .map((node) => ({
      ...node,
      children: node.children ? pruneTree(node.children, id) : [],
    }))
}

/**
 * 组织 id 是雪花 ID，但小 id（如初始机构 1）后端仍按数字返回。
 * el-tree-select 按 node-key 严格匹配，数字 1 与字符串 "1" 匹配不上会直接显示裸 id，
 * 所以进树前统一转成字符串。
 */
function normalizeIds(nodes: InstitutionTreeNode[]): InstitutionTreeNode[] {
  return nodes.map((node) => ({
    ...node,
    id: String(node.id),
    children: node.children ? normalizeIds(node.children) : [],
  }))
}

async function loadTree() {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    treeData.value = normalizeIds(await fetchInstitutionTree())
  } catch (error) {
    ElMessage.error(toMessage(error, '组织树加载失败'))
  } finally {
    loading.value = false
  }
}

/** 弹窗不是 destroy-on-close，每次展开下拉都重拉，新增节点后能立刻看到 */
function handleVisibleChange(visible: boolean) {
  if (visible) {
    void loadTree()
  }
}

onMounted(loadTree)
</script>