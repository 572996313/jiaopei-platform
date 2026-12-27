<template>
  <section class="education-page tree-list-page">
    <div class="tree-list-layout">
      <aside class="panel-card tree-list-tree-panel">
        <div class="tree-list-tree-head">
          <span class="panel-title">{{ treeTitleText || '范围' }}</span>
          <el-tag v-if="treeRows.length" size="small" type="info" effect="plain">
            {{ treeRows.length }} 个顶级
          </el-tag>
        </div>
        <div class="tree-list-tree-scroll">
          <el-tree
            v-if="treeRows.length"
            class="tree-list-tree"
            :data="treeRows"
            node-key="id"
            :props="{ label: renderNodeLabel, children: treeChildrenField }"
            default-expand-all
            highlight-current
            :expand-on-click-node="false"
            :current-node-key="selectedNodeId || undefined"
            @node-click="handleNodeClick"
          >
            <template #default="{ data }">
              <span class="tree-list-node" :title="renderNodeLabel(data)">
                {{ renderNodeLabel(data) }}
              </span>
            </template>
          </el-tree>
          <div v-else class="tree-list-tree-empty">
            {{ treeLoading ? '左树加载中…' : treeHint }}
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel tree-list-main">
        <!--
          右侧列表（resourceCode）由 sys_list_config + sys_form_config 驱动；
          宿主只负责左侧树、把选中节点作为固定参数下发、保存后按归属节点跳转选中。
          左侧树也是配置出来的：treeResourceCode 指向一个全量列表配置（行带 id/parentId）。
        -->
        <ConfigurableCrudPage
          v-if="selectedNodeId"
          ref="crudRef"
          :resource-code="resourceCode"
          :crud="crud"
          bare
        />
        <el-empty
          v-else
          :description="treeLoading ? '左树加载中…' : '请先在左侧树里选择一个节点'"
          :image-size="70"
        />
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { parsePageShell } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import {
  findTreeNodeById,
  normalizeTreeNodeIds,
  normalizeTreeRows,
} from '@cornerstone/core/components/ConfigurableList/treeRows'
import { fetchListConfigByCode } from '@cornerstone/core/api/system/listConfig'
import { requestGet } from '@cornerstone/core/api/request'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'

/**
 * 左树 + 配置化列表页（菜单驱动，前端组件键 tree-list）。
 *
 * 与 org-tree-list（部门管理等需要自定义字段控件的宿主页）不同，本模板零宿主代码：
 * - 左树数据 = treeResourceCode 指向的全量列表配置，行带 id/parentId（嵌套 children 亦可），
 *   走通用列表端点，可见范围/授权都由该配置自己的 preGuard 与资源绑定决定；
 * - 右侧列表 = resourceCode 指向的列表配置，选中节点经 treeParamKey 作为固定参数下发，
 *   后端必须真正消费该参数（PARAM_EQ 固定过滤或 ListQueryGuard hook），否则等于没过滤。
 */
const props = defineProps<{
  /** 右侧列表配置资源编码，对应 sys_list_config.resource_code */
  resourceCode: string
  /** 左树列表配置资源编码：必须是全量（paged=false）列表，行带 id/parentId */
  treeResourceCode: string
  /** 选中节点回填给右侧列表的固定参数名（如 institutionId） */
  treeParamKey: string
  /** 左树面板标题；缺省取左树资源的资源名 */
  treeTitle?: string
  /** 是否跟随顶栏机构芯片切换选中节点；填 'true' 开启（仅左树是组织树时有意义） */
  treeFollowInstitution?: string
}>()

const institutionStore = useInstitutionStore()

const treeRows = ref<Record<string, any>[]>([])
const treeLoading = ref(false)
const treeHint = ref('暂无数据')
/** 树节点显示字段：取左树资源 page_json.displayField，缺省退化到它 columns_json 的第一列 */
const labelField = ref('')
const treeChildrenField = ref('children')
const treeTitleText = ref(props.treeTitle?.trim() || '')
const selectedNodeId = ref<string | null>(null)
const followInstitution = computed(() => props.treeFollowInstitution === 'true')

const crudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

function renderNodeLabel(row: Record<string, any>): string {
  for (const field of [labelField.value, 'name']) {
    const value = field ? row?.[field] : undefined
    if (value !== null && value !== undefined && value !== '') {
      return String(value)
    }
  }
  // displayField 未配、第一列也没有可显示的值：退化显示 id，避免渲染出 [object Object]
  return row?.id === null || row?.id === undefined ? '未命名节点' : `#${row.id}`
}

function firstNodeId(nodes: Record<string, any>[]): string | null {
  return nodes.length ? String(nodes[0].id) : null
}

function selectNode(id: string | number | null) {
  if (id === null || id === undefined || id === '') {
    return
  }
  const next = String(id)
  if (next === selectedNodeId.value) {
    return
  }
  selectedNodeId.value = next
}

function handleNodeClick(data: Record<string, any>) {
  selectNode(data?.id)
}

async function loadTree() {
  treeLoading.value = true
  treeHint.value = '暂无数据'
  let childrenField = 'children'
  try {
    const summary = await fetchListConfigByCode(props.treeResourceCode)
    const shell = parsePageShell(summary.pageJson)
    if (shell.paged) {
      // 左树必须全量取数，分页配置只会拿到第一页；不取数，直接给维护提示
      treeRows.value = []
      treeHint.value = '左树资源配置有误：页面设置里必须关闭分页（全量列表）'
      return
    }
    childrenField = shell.childrenField || 'children'
    if (!treeTitleText.value) {
      treeTitleText.value = summary.resourceName || ''
    }
    labelField.value = shell.displayField?.trim() || firstColumnProp(summary.columnsJson)
    treeChildrenField.value = childrenField
    const rows = await requestGet<Record<string, any>[] | { records?: Record<string, any>[] }>(
      summary.endpoint
    )
    const flat = Array.isArray(rows) ? rows : (Array.isArray(rows?.records) ? rows.records : [])
    treeRows.value = normalizeTreeNodeIds(normalizeTreeRows(flat, childrenField), childrenField)
  } catch {
    // 配置不存在或没有该资源权限时会 403/404；左树是辅助选择器，静默降级成提示，不弹错误
    treeRows.value = []
    treeHint.value = '左树加载失败或无权限查看'
    return
  } finally {
    treeLoading.value = false
  }
  if (!treeRows.value.length) {
    treeHint.value = '暂无数据'
    return
  }
  if (!selectedNodeId.value) {
    // 初始选中：开启机构联动且当前机构在树里时选它，否则选第一个顶级节点
    const chipId = institutionStore.currentInstitutionId
    const chipNode =
      followInstitution.value && chipId
        ? findTreeNodeById(treeRows.value, String(chipId), childrenField)
        : null
    selectNode(chipNode ? String(chipId) : firstNodeId(treeRows.value))
  }
}

/** columns_json 第一列的 prop，作为节点显示字段的兜底（首列通常是名称列） */
function firstColumnProp(columnsJson?: string | null): string {
  if (!columnsJson || !columnsJson.trim()) {
    return ''
  }
  try {
    const columns = JSON.parse(columnsJson)
    if (Array.isArray(columns)) {
      const first = columns.find(
        (column) => column && typeof column.prop === 'string' && column.prop.trim()
      )
      return first?.prop?.trim() || ''
    }
  } catch {
    // columns_json 非法：忽略，显示字段退化到 name/id
  }
  return ''
}

/**
 * 换节点后列表按新范围重查。fixedParams 不是响应式下发（ConfigurableList 不监听），
 * 必须显式 resetAndReload；内部已先 await nextTick()，宿主不要再抢跑。
 */
watch(selectedNodeId, () => {
  void crudRef.value?.resetAndReload()
})

// 顶栏机构芯片切换后，左树跟着选中新机构；树里没有该节点时退回第一个顶级节点
watch(
  () => institutionStore.currentInstitutionId,
  async (id) => {
    if (!followInstitution.value) {
      return
    }
    if (!treeRows.value.length) {
      await loadTree()
      return
    }
    const target =
      id && findTreeNodeById(treeRows.value, String(id), treeChildrenField.value)
        ? String(id)
        : firstNodeId(treeRows.value)
    if (target && target !== selectedNodeId.value) {
      selectNode(target)
    }
  }
)

const crud = computed<CrudPageOptions>(() => ({
  fixedParams: selectedNodeId.value ? { [props.treeParamKey]: selectedNodeId.value } : {},
  beforeSubmit: () => (selectedNodeId.value ? null : '请先选择左侧树节点'),
  buildInitial: (mode, row) => {
    if (mode === 'create') {
      // 新增行默认挂到左树当前选中节点；弹窗里可以改到别的节点
      return { [props.treeParamKey]: selectedNodeId.value ?? '' }
    }
    return row ? { ...row } : {}
  },
  afterSubmit: (_mode, payload) => {
    // 行被建到/移到别的节点时，左树跟过去，才能马上看到它
    const target = payload?.[props.treeParamKey]
    if (target !== null && target !== undefined && target !== '') {
      selectNode(target)
    }
  },
}))

onMounted(() => {
  void loadTree()
})
</script>

<style scoped>
.tree-list-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.tree-list-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.tree-list-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.tree-list-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.tree-list-tree {
  background: transparent;
}

.tree-list-node {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tree-list-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.tree-list-main {
  min-width: 0;
}

@media (max-width: 1280px) {
  .tree-list-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
