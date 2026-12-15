<template>
  <section class="education-page department-page">
    <div class="department-layout">
      <aside class="panel-card department-tree-panel">
        <div class="department-tree-head">
          <span class="panel-title">组织</span>
          <el-tag v-if="orgTree.length" size="small" type="info" effect="plain">
            {{ orgTree.length }} 个顶级
          </el-tag>
        </div>
        <div class="department-tree-scroll">
          <el-tree
            v-if="orgTree.length"
            class="department-org-tree"
            :data="orgTree"
            node-key="id"
            :props="{ label: 'orgName', children: 'children' }"
            default-expand-all
            highlight-current
            :expand-on-click-node="false"
            :current-node-key="selectedInstitutionId || undefined"
            @node-click="handleOrgClick"
          >
            <template #default="{ data }">
              <span class="department-org-node" :title="data.orgName">
                {{ data.orgName || data.orgCode || '未命名组织' }}
              </span>
            </template>
          </el-tree>
          <div v-else class="department-tree-empty">
            {{ orgTreeLoading ? '组织加载中…' : orgTreeHint }}
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel department-main">
        <!--
          部门列表（resource_code=system-departments，树表全量模式）：
          列 / 按钮 / 弹窗 / payload 全部由 sys_list_config 与 sys_form_config 驱动，
          宿主只负责左侧组织树、按组织固定参数、跨组织跳转与两个自定义字段控件。
        -->
        <ConfigurableCrudPage
          v-if="selectedInstitutionId"
          ref="crudRef"
          :resource-code="resourceCode"
          :crud="crud"
          :on-field-change="onFieldChange"
          bare
        >
          <!-- 上级部门要按「所属组织」加载树形候选，编辑时剪掉自身子树 -->
          <template #field-parentId="slotProps">
            <DepartmentParentSelect v-bind="slotProps" />
          </template>
          <!-- 负责人候选跟着「所属组织」走，普通 el-select 装不下 -->
          <template #field-leaderUserId="slotProps">
            <DepartmentLeaderSelect v-bind="slotProps" />
          </template>
        </ConfigurableCrudPage>
        <el-empty v-else description="请先在左侧组织树里选择一个组织" :image-size="70" />
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import {
  createDepartment,
  fetchInstitutionTree,
  updateDepartment,
  type InstitutionTreeNode,
} from '@cornerstone/core/api/tenant'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import DepartmentParentSelect from './DepartmentParentSelect.vue'
import DepartmentLeaderSelect from './DepartmentLeaderSelect.vue'

/**
 * 部门管理页（菜单驱动，前端组件键 org-tree-list）。
 *
 * 左侧组织树是「范围选择器」：部门按组织隔离，右侧列表只查选中组织的部门。
 * ConfigurableList 不监听 fixedParams，所以换组织后必须显式 resetAndReload()。
 */
defineProps<{
  /** 列表配置资源编码，对应 sys_list_config.resource_code */
  resourceCode: string
}>()

const institutionStore = useInstitutionStore()

const orgTree = ref<InstitutionTreeNode[]>([])
const orgTreeLoading = ref(false)
const orgTreeHint = ref('暂无组织')
const selectedInstitutionId = ref<string | null>(null)

const crudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

function findOrgNode(nodes: InstitutionTreeNode[], id: string): InstitutionTreeNode | null {
  for (const node of nodes) {
    if (String(node.id) === id) {
      return node
    }
    const found = node.children ? findOrgNode(node.children, id) : null
    if (found) {
      return found
    }
  }
  return null
}

function firstOrgId(nodes: InstitutionTreeNode[]): string | null {
  return nodes.length ? String(nodes[0].id) : null
}

/** 种子库 id 是数字、生产是雪花字符串，统一按字符串比较 */
function sameId(left?: string | number | null, right?: string | number | null) {
  return String(left ?? '') === String(right ?? '')
}

/** 组织树节点 id 统一转字符串，el-tree 的 node-key 按严格相等匹配 */
function normalizeIds(nodes: InstitutionTreeNode[]): InstitutionTreeNode[] {
  return nodes.map((node) => ({
    ...node,
    id: String(node.id),
    parentId: node.parentId === null || node.parentId === undefined ? null : String(node.parentId),
    children: node.children ? normalizeIds(node.children) : [],
  }))
}

function selectInstitution(id: string | number | null) {
  if (id === null || id === undefined || id === '') {
    return
  }
  // 一律转字符串：机构 store 里的 id 可能是数字（种子库的 1），
  // 而数据源下拉的 value 统一是字符串，数字进 el-select 会匹配不上、显示原始 id
  const next = String(id)
  if (sameId(next, selectedInstitutionId.value)) {
    return
  }
  selectedInstitutionId.value = next
}

function handleOrgClick(data: InstitutionTreeNode) {
  selectInstitution(String(data.id))
}

async function loadOrgTree() {
  orgTreeLoading.value = true
  orgTreeHint.value = '暂无组织'
  try {
    orgTree.value = normalizeIds(await fetchInstitutionTree())
  } catch {
    // 没有 tenant:read 的账号会 403；左侧树是辅助选择器，静默降级成提示，不弹错误
    orgTree.value = []
    orgTreeHint.value = '组织树加载失败或无权限查看'
    return
  } finally {
    orgTreeLoading.value = false
  }
  if (!orgTree.value.length) {
    orgTreeHint.value = '暂无组织'
    return
  }
  if (!selectedInstitutionId.value) {
    selectInstitution(institutionStore.currentInstitutionId || firstOrgId(orgTree.value))
  }
}

/**
 * 换组织后列表按新范围重查（全量树表没有页码，resetAndReload 仍回第一页）。
 * 这里不能直接取数：fixedParams 要等父组件重渲染才通过 props 到 ConfigurableList，
 * ConfigurableCrudPage.resetAndReload() 内部已先 await nextTick()，宿主不要再抢跑。
 */
watch(selectedInstitutionId, () => {
  void crudRef.value?.resetAndReload()
})

/** 表单里换「所属组织」：原上级部门与负责人都不再属于新组织，清空让操作员重选 */
const onFieldChange = {
  institutionId: (form: Record<string, any>) => {
    form.parentId = null
    form.leaderUserId = null
  },
}

/** 部门被建到/移到别的组织时，左侧树跟过去，才能马上看到它 */
function jumpToInstitution(target?: unknown) {
  const id = target === null || target === undefined || target === '' ? '' : String(target)
  if (id) {
    selectInstitution(id)
  }
}

const crud = computed<CrudPageOptions>(() => ({
  // 列表配置的资源名是「部门管理」，直接用在 toast 里读起来别扭（已删除 1 条部门管理）
  resourceName: '部门',
  fixedParams: selectedInstitutionId.value
    ? { institutionId: selectedInstitutionId.value }
    : {},
  /** 部门主展示字段是名称，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.deptName || row?.deptCode || (row?.id ? `#${row.id}` : '该部门')),
  beforeSubmit: () => (selectedInstitutionId.value ? null : '请先选择组织范围'),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        // 插槽控件拿 initial 做两件事：parentId 树剪掉自身子树（要 id）、
        // leaderUserId 兜底回显负责人名字（要 leaderName）；引擎不会替我们补，必须带出来
        id: row.id,
        leaderName: row.leaderName ?? null,
        institutionId: row.institutionId ? String(row.institutionId) : selectedInstitutionId.value,
        parentId: row.parentId ? String(row.parentId) : null,
        deptCode: row.deptCode ?? '',
        deptName: row.deptName ?? '',
        leaderUserId: row.leaderUserId ? String(row.leaderUserId) : null,
        sortNo: row.sortNo ?? 0,
        status: row.status || 'active',
        remark: row.remark ?? '',
      }
    }
    // 与改造前一致：默认排序 0、状态启用，所属组织取左侧选中项
    return {
      institutionId: selectedInstitutionId.value,
      parentId: null,
      deptCode: '',
      deptName: '',
      leaderUserId: null,
      sortNo: 0,
      status: 'active',
      remark: '',
    }
  },
  createApi: async (payload) => {
    const result = await createDepartment(payload)
    // 弹窗里可以把部门建到别的组织；成功后左侧树跟过去，列表的固定范围也随之切换
    jumpToInstitution(payload?.institutionId)
    return result
  },
  updateApi: async (id, payload) => {
    const result = await updateDepartment(id, payload)
    jumpToInstitution(payload?.institutionId)
    return result
  },
}))

// 顶栏机构芯片切换后，左侧树跟着选中新机构；机构列表里没有该节点时退回第一个顶级组织
watch(
  () => institutionStore.currentInstitutionId,
  async (id) => {
    if (!orgTree.value.length) {
      await loadOrgTree()
      return
    }
    const target = id && findOrgNode(orgTree.value, String(id)) ? String(id) : firstOrgId(orgTree.value)
    if (target && !sameId(target, selectedInstitutionId.value)) {
      selectInstitution(target)
    }
  }
)

onMounted(async () => {
  // 机构加载失败时左侧树照常尝试；列表在选中组织后才挂载
  await institutionStore.loadInstitutions().catch(() => undefined)
  await loadOrgTree()
})
</script>

<style scoped>
.department-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.department-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.department-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.department-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.department-org-tree {
  background: transparent;
}

.department-org-node {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.department-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.department-main {
  min-width: 0;
}

@media (max-width: 1280px) {
  .department-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
