<template>
  <section class="education-page list-config-page">
    <div class="list-config-layout">
      <!-- 左树：按后台菜单结构归类。绿色=该菜单页面已接入可配置列表，灰色=未接入 -->
      <aside class="panel-card list-config-tree-panel">
        <div class="list-config-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuCatalogLoading" size="small" type="info" effect="plain"
            >{{ menuPageCount }} 个页面</el-tag
          >
        </div>
        <el-input
          v-model="menuFilterText"
          class="list-config-menu-search"
          placeholder="搜索菜单名称"
          clearable
        />
        <div class="list-config-legend">
          <span><i class="legend-dot is-configured" />已配置</span>
          <span><i class="legend-dot is-unconfigured" />未配置</span>
        </div>
        <div class="list-config-tree-scroll">
          <el-tree
            ref="menuTreeRef"
            class="list-config-tree"
            :data="menuTreeData"
            node-key="key"
            :props="{ label: 'name', children: 'children' }"
            :filter-node-method="filterMenuNode"
            :default-expanded-keys="expandedMenuKeys"
            highlight-current
            :expand-on-click-node="false"
            @node-click="handleMenuNodeClick"
          >
            <template #default="{ data }">
              <span
                class="menu-tree-row"
                :class="{
                  'is-synthetic': data.synthetic,
                  'is-empty-page': data.nodeType === 'menu' && data.configCount === 0,
                }"
              >
                <span class="menu-tree-name">{{ data.name }}</span>
                <el-tag
                  v-if="data.nodeType === 'menu'"
                  size="small"
                  :type="data.configCount > 0 ? 'success' : 'info'"
                  effect="plain"
                  >{{ data.configCount > 0 ? `已配置 ${data.configCount}` : '未配置' }}</el-tag
                >
                <span v-else class="menu-tree-count">{{ data.configCount || '' }}</span>
              </span>
            </template>
          </el-tree>
          <div v-if="menuCatalogFailed" class="list-config-tree-empty">
            菜单结构加载失败，暂只能查看全部配置
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel list-config-main">
        <article v-if="listConfigSectionError" class="education-empty">
          {{ listConfigSectionError }}
        </article>
        <template v-else>
          <div class="list-config-scope-bar">
            <span class="list-config-scope-title">{{ selectedScopeTitle }}</span>
            <span class="education-context-text"
              >共 {{ listConfigTotal }} 条配置{{ selectedScopeHint }}</span
            >
          </div>
          <div class="table-toolbar">
            <el-button @click="guideDialogVisible = true">使用教程</el-button>
            <el-button
              v-if="permissions.canManageListConfigs"
              type="primary"
              @click="openCreateDialog()"
              >新增配置</el-button
            >
            <el-button
              :icon="Refresh"
              circle
              :loading="listConfigLoading"
              @click="refreshConfigData"
            />
          </div>

          <TableFillBox v-if="listConfigRecords.length" v-slot="{ height }">
            <el-table
              ref="listConfigTableRef"
              :data="listConfigRecords"
              border
              row-key="id"
              highlight-current-row
              v-loading="listConfigLoading"
              :height="height"
              :cell-class-name="sort.cellClass"
              @sort-change="sort.onSortChange"
            >
              <el-table-column
                prop="resourceCode"
                label="资源编码"
                min-width="150"
                show-overflow-tooltip
                fixed="left"
                sortable="custom"
              />
              <el-table-column
                prop="resourceName"
                label="资源名称"
                min-width="120"
                show-overflow-tooltip
                sortable="custom"
              />
              <el-table-column label="所属菜单" min-width="140" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="menuNameOf(row.menuCode)">{{ menuNameOf(row.menuCode) }}</span>
                  <el-tag v-else-if="row.menuCode" size="small" type="warning" effect="plain"
                    >菜单已删除</el-tag
                  >
                  <span v-else class="education-context-text">未挂菜单</span>
                </template>
              </el-table-column>
              <el-table-column prop="endpoint" label="分页接口" min-width="220" sortable="custom">
                <template #default="{ row }">
                  <div class="endpoint-cell">
                    <span class="endpoint-text">{{ row.endpoint }}</span>
                    <el-tag
                      v-if="row.queryTable"
                      size="small"
                      type="success"
                      effect="plain"
                      :title="`通用查询表:${row.queryTable}`"
                      >通用 · {{ row.queryTable }}</el-tag
                    >
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="关联数据源" min-width="220">
                <template #default="{ row }">
                  <template v-if="referencedLoaders(row).length">
                    <el-tooltip
                      v-for="code in referencedLoaders(row)"
                      :key="code"
                      :content="dataSourceEndpointHint(code)"
                      placement="top"
                    >
                      <el-tag size="small" class="source-ref-tag" :type="sourceRefTagType(code)">
                        {{ code }}
                      </el-tag>
                    </el-tooltip>
                  </template>
                  <span v-else class="education-context-text">-</span>
                </template>
              </el-table-column>
              <el-table-column
                prop="pageSize"
                label="每页条数"
                width="90"
                align="right"
                sortable="custom"
              />
              <el-table-column label="状态" width="100" prop="status" sortable="custom">
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)">{{
                    statusLabel(row.status, statusLabelMap)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column
                prop="remark"
                label="备注"
                min-width="150"
                show-overflow-tooltip
                sortable="custom"
              />
              <el-table-column
                v-if="permissions.canManageListConfigs"
                label="操作"
                width="150"
                fixed="right"
              >
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button text type="primary" @click="openEditDialog(row)">编辑</el-button>
                    <el-button
                      text
                      type="danger"
                      :disabled="seedListConfigIds.has(row.id)"
                      @click="handleDelete(row)"
                      >删除</el-button
                    >
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
          <div v-else class="list-config-scope-empty">
            <el-empty :description="emptyScopeText" :image-size="80">
              <el-button
                v-if="permissions.canManageListConfigs && selectedPageMenuCode"
                type="primary"
                @click="openCreateDialog(selectedPageMenuCode || undefined)"
                >为该菜单新增配置</el-button
              >
            </el-empty>
          </div>
          <el-pagination
            v-if="listConfigTotal > 0"
            v-model:current-page="listConfigPage"
            v-model:page-size="listConfigPageSize"
            :total="listConfigTotal"
            :page-sizes="[20, 50, 100, 200]"
            layout="total, sizes, prev, pager, next, jumper"
            @current-change="handlePageChange"
            @size-change="handlePageSizeChange"
          />
        </template>
      </article>
    </div>

    <ListConfigEditDialog
      v-if="listConfigDialogVisible"
      :mode="listConfigDialogMode"
      :source-row="editingRow"
      :preset-menu-code="createPresetMenuCode"
      :menu-select-tree-data="menuSelectTreeData"
      :feature-pages="featurePages"
      @close="listConfigDialogVisible = false"
      @saved="handleDialogSaved"
    />

    <ListConfigGuideDialog v-model="guideDialogVisible" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { useTableSort } from '@cornerstone/core/composables/use-table-sort'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import {
  deleteListConfig,
  fetchListConfigMenuCatalog,
  fetchListConfigPage,
  fetchFeaturePages,
} from '@cornerstone/core/api/system'
import type { FeaturePage, ListConfigSummary, SystemMenuTreeNode } from '@cornerstone/core/api/system'
import { referencedLoaders } from '@cornerstone/core/views/system/listConfig/listConfigJson'
import ListConfigEditDialog from '@cornerstone/core/views/system/listConfig/ListConfigEditDialog.vue'
import ListConfigGuideDialog from '@cornerstone/core/views/system/listConfig/ListConfigGuideDialog.vue'
import {
  buildMenuLabelByCode,
  buildMenuSelectTreeData,
  buildMenuTree,
  collectExpandedMenuKeys,
  countMenuPages,
  filterMenuNode,
  findMenuNode,
  scopeParamsOf,
} from '@cornerstone/core/views/system/listConfig/listConfigMenu'
import type { ListConfigMenuNode } from '@cornerstone/core/views/system/listConfig/listConfigMenu'
import {
  ensureStatusDictLoaded,
  statusLabel,
  statusTagType,
  toMessage,
  useStatusLabelMap,
  useSystemPermissions,
} from './shared'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'

const listConfigStore = useListConfigStore()
const dataSourceStore = useDataSourceStore()
const permissions = useSystemPermissions()
const statusLabelMap = useStatusLabelMap()

const listConfigSectionError = ref('')
const listConfigLoading = ref(false)
const listConfigRecords = ref<ListConfigSummary[]>([])
const listConfigDialogVisible = ref(false)
const listConfigDialogMode = ref<'create' | 'edit'>('create')
const editingRow = ref<ListConfigSummary | null>(null)
/** 新增时预选的所属菜单：显式传入优先，否则沿用左树当前选中的页面节点 */
const createPresetMenuCode = ref('')
// V20 种子的三条内置配置(id 1-3)支撑系统设置三个列表页,后端禁删,前端同步禁用删除按钮
const seedListConfigIds = new Set(['1', '2', '3'])

/* ---------------- 右表分页与排序 ---------------- */

/**
 * 配置数量会持续增长,进页面只取第一页;左树点击时带着范围参数重新查询。
 * 全量记录既撑不住首屏,也让徽标/复制下拉依赖"数据恰好都在内存里"。
 */
const listConfigPage = ref(1)
const listConfigPageSize = ref(20)
const listConfigTotal = ref(0)
/** 请求令牌:连续切左树/翻页时只认最后一次请求的响应 */
let listConfigFetchToken = 0
const listConfigTableRef = ref<{ clearSort: () => void } | null>(null)
const sort = useTableSort({
  onSorted: () => {
    listConfigPage.value = 1
    void loadListConfigPage()
  },
  clearTableSort: () => listConfigTableRef.value?.clearSort(),
})

/* ---------------- 菜单归类 ---------------- */

const menuCatalog = ref<SystemMenuTreeNode[]>([])
const menuCatalogLoading = ref(false)
const menuCatalogFailed = ref(false)
const menuFilterText = ref('')
const selectedMenuCode = ref('@@all')
const menuTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

/**
 * 菜单编码 → 该菜单直接关联的配置条数。由后端随菜单目录一次返回:
 * 右表分页后前端手里只有当前页,不能再靠全量记录统计徽标。
 */
const configCountByMenuCode = ref<Record<string, number>>({})
/** 「全部列表配置」与「未挂菜单的配置」徽标条数,同样来自后端统计 */
const configTotalAll = ref(0)
const configUnlinkedTotal = ref(0)

/** 菜单编码 → 菜单名，列表「所属菜单」列与左树共用 */
const menuLabelByCode = computed(() => buildMenuLabelByCode(menuCatalog.value))

/** 后台页面节点总数：左树头部徽标 */
const menuPageCount = computed(() => countMenuPages(menuCatalog.value))

const expandedMenuKeys = computed(() => collectExpandedMenuKeys(menuCatalog.value))

const menuTreeData = computed<ListConfigMenuNode[]>(() =>
  buildMenuTree(
    menuCatalog.value,
    configCountByMenuCode.value,
    configTotalAll.value,
    configUnlinkedTotal.value
  )
)

/** 编辑弹窗「所属菜单」下拉：只有页面节点可选，目录置灰但仍可展开定位 */
const menuSelectTreeData = computed(() => buildMenuSelectTreeData(menuCatalog.value))

const selectedMenuNode = computed(() => findMenuNode(menuTreeData.value, selectedMenuCode.value))

/** 「为该菜单新增配置」只在选中单个页面节点时出现（目录/全部/未挂菜单没有唯一归属） */
const selectedPageMenuCode = computed(() =>
  selectedMenuNode.value?.nodeType === 'menu' ? (selectedMenuNode.value.menuCode ?? null) : null
)

function handlePageChange() {
  void loadListConfigPage()
}

function handlePageSizeChange() {
  listConfigPage.value = 1
  void loadListConfigPage()
}

const selectedScopeTitle = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '全部列表配置'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '未挂菜单的配置'
  }
  return selectedMenuNode.value?.name ?? '列表配置'
})

const selectedScopeHint = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '，按菜单查看请点左侧节点'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '，这些配置还没关联到菜单页面'
  }
  if (selectedMenuNode.value?.nodeType === 'menu' && selectedMenuNode.value.configCount === 0) {
    return '，该菜单页面尚未接入可配置列表'
  }
  return ''
})

const emptyScopeText = computed(() => {
  if (selectedMenuCode.value === '@@unlinked') {
    return '没有未挂菜单的配置'
  }
  if (selectedMenuNode.value?.nodeType === 'catalog') {
    return '该目录下暂无列表配置'
  }
  if (selectedMenuNode.value?.nodeType === 'menu') {
    return '该菜单页面还没有列表配置（可能是手写页面，或尚未接入）'
  }
  return '暂无列表配置'
})

function menuNameOf(menuCode?: string | null) {
  if (!menuCode) {
    return ''
  }
  return menuLabelByCode.value.get(menuCode.trim()) ?? ''
}

function handleMenuNodeClick(data: ListConfigMenuNode) {
  if (selectedMenuCode.value === data.key) {
    return
  }
  selectedMenuCode.value = data.key
  // 换范围回到第一页并重新查询:目录节点由后端展开后代页面,前端只传节点编码
  listConfigPage.value = 1
  void loadListConfigPage()
}

watch(menuFilterText, (value) => menuTreeRef.value?.filter(value))

async function loadMenuCatalog() {
  menuCatalogLoading.value = true
  menuCatalogFailed.value = false
  try {
    const catalog = await fetchListConfigMenuCatalog()
    menuCatalog.value = catalog.menus
    configCountByMenuCode.value = catalog.configCounts || {}
    configTotalAll.value = catalog.total
    configUnlinkedTotal.value = catalog.unlinkedTotal
    // 选中的菜单被删后树里已找不到:回落到「全部」,避免标题与右侧查询范围不一致
    if (
      selectedMenuCode.value !== '@@all' &&
      selectedMenuCode.value !== '@@unlinked' &&
      !selectedMenuNode.value
    ) {
      selectedMenuCode.value = '@@all'
      listConfigPage.value = 1
    }
    await nextTick()
    menuTreeRef.value?.setCurrentKey?.(selectedMenuCode.value)
  } catch {
    menuCatalog.value = []
    configCountByMenuCode.value = {}
    configTotalAll.value = 0
    configUnlinkedTotal.value = 0
    menuCatalogFailed.value = true
  } finally {
    menuCatalogLoading.value = false
  }
}

/** 页面功能清单：操作页签里按钮的功能键 featureKey 从这里选（传给编辑弹窗） */
const featurePages = ref<FeaturePage[]>([])

async function loadFeaturePages() {
  try {
    featurePages.value = await fetchFeaturePages()
  } catch {
    // 功能清单拉取失败不阻塞配置维护：按钮功能键退化为手填
    featurePages.value = []
  }
}

/* ---------------- 数据加载 ---------------- */

/** 数据源编码 → 接口路径/字典类型提示(来自已配置的数据源定义) */
function dataSourceEndpointHint(code: string): string {
  const definition = dataSourceStore.getDefinition(code)
  if (definition) {
    return definition.sourceType === 'dict'
      ? `${code}:字典 ${definition.dictType || ''}`
      : `${code}:${definition.endpoint || ''}`
  }
  return code
}

function sourceRefTagType(code: string): 'primary' | 'warning' | 'info' {
  if (dataSourceStore.getDefinition(code)) {
    return 'primary'
  }
  // 已请求但不存在的数据源(负缓存)标灰;未请求的暂作 info
  return 'info'
}

/**
 * 按当前左树范围 + 分页 + 排序取一页。左树点击、翻页、排序、保存/删除后都走它;
 * 删除最后一页的最后一条时会自动回退一页,避免停在空白页。
 * 连续点左树时用 fetchToken 丢弃晚到的旧响应,避免范围和列表错位。
 */
async function loadListConfigPage() {
  const token = ++listConfigFetchToken
  listConfigLoading.value = true
  listConfigSectionError.value = ''
  try {
    const result = await fetchListConfigPage({
      page: listConfigPage.value,
      pageSize: listConfigPageSize.value,
      ...scopeParamsOf(selectedMenuCode.value, selectedMenuNode.value),
      ...sort.sortParams(),
    })
    if (token !== listConfigFetchToken) {
      return
    }
    listConfigRecords.value = result.records
    listConfigTotal.value = result.total
    if (!result.records.length && result.total > 0 && listConfigPage.value > 1) {
      listConfigPage.value = Math.max(1, Math.ceil(result.total / listConfigPageSize.value))
      await loadListConfigPage()
      return
    }
    // 预加载当前页引用的数据源定义,供「关联数据源」列展示接口路径
    const loaderCodes = listConfigRecords.value
      .flatMap((row) => referencedLoaders(row))
      .filter((code) => !dataSourceStore.getDefinition(code))
    if (loaderCodes.length) {
      await dataSourceStore.preloadDefinitions(loaderCodes)
    }
  } catch (error) {
    if (token !== listConfigFetchToken) {
      return
    }
    listConfigRecords.value = []
    listConfigTotal.value = 0
    listConfigSectionError.value = toMessage(error, '列表配置加载失败')
  } finally {
    if (token === listConfigFetchToken) {
      listConfigLoading.value = false
    }
  }
}

/** 工具栏刷新:配置条数会变,左树徽标要跟着一起刷;先刷树再刷表,范围以最新菜单结构为准 */
async function refreshConfigData() {
  await loadMenuCatalog()
  await loadListConfigPage()
}

/* ---------------- 弹窗打开 / 保存 / 删除 ---------------- */

/**
 * @param presetMenuCode 从左侧页面节点进来时带上该菜单；工具栏进来则沿用当前选中的页面节点
 */
function openCreateDialog(presetMenuCode?: string) {
  listConfigDialogMode.value = 'create'
  editingRow.value = null
  createPresetMenuCode.value = presetMenuCode ?? selectedPageMenuCode.value ?? ''
  listConfigDialogVisible.value = true
}

function openEditDialog(row: ListConfigSummary) {
  listConfigDialogMode.value = 'edit'
  editingRow.value = row
  listConfigDialogVisible.value = true
}

/** 弹窗保存成功后刷新右表与左树徽标 */
async function handleDialogSaved() {
  await refreshConfigData()
}

async function handleDelete(row: ListConfigSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除列表配置「${row.resourceName || row.resourceCode}」吗?使用该配置的列表页将无法展示数据。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  try {
    await deleteListConfig(row.id)
    ElMessage.success('列表配置已删除')
    listConfigStore.invalidate()
    await refreshConfigData()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除列表配置失败'))
  }
}

const guideDialogVisible = ref(false)

onMounted(async () => {
  await Promise.allSettled([
    ensureStatusDictLoaded(),
    loadMenuCatalog(),
    loadListConfigPage(),
    loadFeaturePages(),
  ])
})
</script>

<style scoped>
.source-ref-tag {
  margin: 0 4px 4px 0;
}

.endpoint-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  min-width: 0;
}

.endpoint-text {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 左树 + 右侧列表 ---------------- */

/* 与权限总览同款：左树固定宽、右侧吃掉剩余高度，表格滚动交给 TableFillBox */
.list-config-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.list-config-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.list-config-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.list-config-menu-search {
  margin-bottom: 8px;
  flex-shrink: 0;
}

.list-config-legend {
  display: flex;
  gap: 12px;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.legend-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  margin-right: 4px;
  border-radius: 50%;
  vertical-align: middle;
}

.legend-dot.is-configured {
  background: var(--el-color-success);
}

.legend-dot.is-unconfigured {
  background: var(--el-text-color-disabled);
}

.list-config-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.list-config-tree {
  background: transparent;
}

.menu-tree-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
  padding-right: 6px;
  font-size: 13px;
}

.menu-tree-name {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-tree-row.is-empty-page .menu-tree-name {
  color: var(--el-text-color-secondary);
}

.menu-tree-row.is-synthetic {
  font-weight: 600;
}

.menu-tree-count {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-secondary);
}

.list-config-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.list-config-main {
  min-width: 0;
}

.list-config-scope-bar {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-shrink: 0;
}

.list-config-scope-title {
  font-size: 14px;
  font-weight: 600;
}

.list-config-scope-empty {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

@media (max-width: 1280px) {
  .list-config-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
