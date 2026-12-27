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
    :placeholder="field.placeholder || '不选则为顶级部门'"
    :disabled="disabled"
    :loading="loading"
    class="configurable-form-control"
    @visible-change="handleVisibleChange"
  />
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchDepartmentTree, type DepartmentTreeNode } from '@cornerstone/core/api/tenant'
import type { FormFieldConfig, FormMode } from '@cornerstone/core/components/ConfigurableList/types'
import { toMessage } from '@cornerstone/core/utils/error'

/**
 * 部门上级树选（注册表控件 departmentParentTree，部门管理弹窗用）。
 *
 * 部门是树形结构，普通 el-select 装不下层级；候选必须跟「所属组织」一致：
 * 弹窗里换组织后，原来那棵部门树不再适用，所以监听 model.institutionId 重拉。
 * 换组织后旧上级不再属于新组织，清空由表单配置的 clearsOn（"institutionId"）
 * 声明给 ConfigurableForm 统一处理，本控件只管候选。
 * 编辑时把当前节点及其整棵子树从候选里剪掉——后端会拒绝「挂到自己或下级」，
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

const treeProps = { label: 'deptName', children: 'children' }
const treeData = ref<DepartmentTreeNode[]>([])
const loading = ref(false)

/** 表单里的所属组织；换组织就换一棵候选树 */
const institutionId = computed(() => {
  const raw = props.model.institutionId
  return raw === null || raw === undefined || raw === '' ? '' : String(raw)
})

const value = computed<string | null>({
  get: () => {
    const raw = props.model[props.field.field]
    return raw === null || raw === undefined || raw === '' ? null : String(raw)
  },
  set: (next) => {
    // 控件与 ConfigurableForm 共用同一份响应式 model，这里就是表单值的写入口
    // eslint-disable-next-line vue/no-mutating-props
    props.model[props.field.field] = next ?? null
  },
})

/** 编辑态剪掉当前节点及其后代；新增态返回完整树 */
const options = computed(() => {
  const editingId = props.initial?.id
  return editingId ? pruneTree(treeData.value, String(editingId)) : treeData.value
})

function pruneTree(nodes: DepartmentTreeNode[], id: string): DepartmentTreeNode[] {
  return nodes
    .filter((node) => String(node.id) !== id)
    .map((node) => ({
      ...node,
      children: node.children ? pruneTree(node.children, id) : [],
    }))
}

/**
 * 部门 id 是雪花 ID，但小 id（如种子部门）后端仍按数字返回。
 * el-tree-select 按 node-key 严格匹配，数字 1 与字符串 "1" 匹配不上会直接显示裸 id，
 * 所以进树前统一转成字符串。
 */
function normalizeIds(nodes: DepartmentTreeNode[]): DepartmentTreeNode[] {
  return nodes.map((node) => ({
    ...node,
    id: String(node.id),
    parentId: node.parentId === null || node.parentId === undefined ? null : String(node.parentId),
    children: node.children ? normalizeIds(node.children) : [],
  }))
}

async function loadTree() {
  const target = institutionId.value
  if (!target) {
    treeData.value = []
    return
  }
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const nodes = await fetchDepartmentTree(target)
    // 请求期间组织又被换掉：丢弃过期结果，避免候选树和表单不一致
    if (target !== institutionId.value) {
      return
    }
    treeData.value = normalizeIds(nodes)
  } catch (error) {
    treeData.value = []
    ElMessage.error(toMessage(error, '部门树加载失败'))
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

watch(
  institutionId,
  () => {
    // 换组织后旧候选全部失效；值清空归表单配置的 clearsOn 管，这里只换候选
    treeData.value = []
    void loadTree()
  },
  { immediate: true }
)

// 弹窗不是 destroy-on-close，同一个控件实例会被反复打开；institutionId 往往不变，
// 不重拉就会沿用首次（可能还是空树）的结果，种子/编辑值只能显示裸 id。
// 每次打开弹窗 initial 都是新对象，用它当「重新打开」的信号。
watch(
  () => props.initial,
  () => {
    void loadTree()
  }
)
</script>
