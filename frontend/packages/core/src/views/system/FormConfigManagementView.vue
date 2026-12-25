<template>
  <section class="education-page form-config-page">
    <div class="form-config-layout">
      <!-- 左树：按后台菜单结构归类。绿色=该页面下有表单，灰色=还没有表单 -->
      <aside class="panel-card form-config-tree-panel">
        <div class="form-config-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuCatalogLoading" size="small" type="info" effect="plain">
            {{ menuPageCount }} 个页面
          </el-tag>
        </div>
        <el-input
          v-model="menuFilterText"
          class="form-config-menu-search"
          placeholder="搜索菜单名称"
          clearable
        />
        <div class="form-config-legend">
          <span><i class="legend-dot is-configured" />有表单</span>
          <span><i class="legend-dot is-unconfigured" />无表单</span>
        </div>
        <div class="form-config-tree-scroll">
          <el-tree
            ref="menuTreeRef"
            class="form-config-tree"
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
                  >{{ data.configCount > 0 ? `${data.configCount} 张` : '无表单' }}</el-tag
                >
                <span v-else class="menu-tree-count">{{ data.configCount || '' }}</span>
              </span>
            </template>
          </el-tree>
          <div v-if="menuCatalogFailed" class="form-config-tree-empty">
            菜单结构加载失败，暂只能查看全部表单
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel form-config-main">
        <div class="form-config-scope-bar">
          <span class="form-config-scope-title">{{ selectedScopeTitle }}</span>
          <span class="muted">{{ scopedRecords.length }} 张表单{{ selectedScopeHint }}</span>
        </div>
        <!-- 主操作按钮单独放上面一行，查询条件在下面一行，两者不混排 -->
        <div class="table-toolbar form-config-toolbar">
          <div class="form-config-actions">
            <template v-if="permissions.canManageFormConfigs">
              <DisabledActionTip :disabled="!currentRow" tip="先在表格里选中一行">
                <el-button :disabled="!currentRow" @click="editCurrent">编辑</el-button>
              </DisabledActionTip>
              <DisabledActionTip :disabled="!currentRow" tip="先在表格里选中一行">
                <el-button :disabled="!currentRow" @click="previewCurrent">预览</el-button>
              </DisabledActionTip>
              <DisabledActionTip :disabled="!currentRow" tip="先在表格里选中一行">
                <el-dropdown
                  trigger="click"
                  :disabled="!currentRow"
                  @command="handleCurrentCommand"
                >
                  <el-button :disabled="!currentRow">更多</el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="copy">复制</el-dropdown-item>
                      <el-dropdown-item command="usages">使用处</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </DisabledActionTip>
              <DisabledActionTip :disabled="!currentRow" tip="先在表格里选中一行">
                <el-button type="danger" plain :disabled="!currentRow" @click="deleteCurrent"
                  >删除</el-button
                >
              </DisabledActionTip>
            </template>
            <el-button @click="helpVisible = true">帮助</el-button>
            <el-button v-if="permissions.canManageFormConfigs" type="primary" @click="openCreate">
              新增表单
            </el-button>
            <el-button :icon="Refresh" circle :loading="loading" @click="load" />
          </div>
        </div>

        <div class="table-filters form-config-filters">
          <el-input
            v-model="filters.keyword"
            placeholder="搜索表单键 / 名称"
            clearable
            class="filter-keyword"
            @keyup.enter="load"
            @clear="load"
          />
          <el-input
            v-model="filters.resourceCode"
            placeholder="资源编码"
            clearable
            class="filter-resource"
            @keyup.enter="load"
            @clear="load"
          />
          <el-select
            v-model="filters.mode"
            placeholder="全部模式"
            clearable
            class="filter-mode"
            @change="load"
          >
            <el-option
              v-for="item in MODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-select
            v-model="filters.status"
            placeholder="全部状态"
            clearable
            class="filter-status"
            @change="load"
          >
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-button @click="load">查询</el-button>
          <el-button text @click="resetFilters">重置</el-button>
        </div>

        <el-alert
          v-if="pageError"
          :title="pageError"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="scopedRecords"
            border
            row-key="id"
            highlight-current-row
            :current-row-key="currentRowId || undefined"
            v-loading="loading"
            :height="height"
            :empty-text="emptyScopeText"
            @current-change="handleCurrentChange"
          >
            <el-table-column
              prop="formKey"
              label="表单键"
              min-width="220"
              fixed="left"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <code class="form-key">{{ row.formKey }}</code>
              </template>
            </el-table-column>
            <el-table-column prop="formName" label="名称" min-width="140" show-overflow-tooltip />
            <el-table-column prop="groupName" label="分组" width="100" show-overflow-tooltip />
            <el-table-column
              prop="resourceCode"
              label="资源编码"
              min-width="150"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <span v-if="row.resourceCode">{{ row.resourceCode }}</span>
                <span v-else class="muted">跨资源</span>
              </template>
            </el-table-column>
            <el-table-column label="所属菜单" min-width="130" show-overflow-tooltip>
              <template #default="{ row }">
                <span v-if="menuNameOf(row.menuCode)">{{ menuNameOf(row.menuCode) }}</span>
                <el-tag v-else-if="row.menuCode" size="small" type="warning" effect="plain"
                  >菜单已删除</el-tag
                >
                <span v-else class="muted">未关联</span>
              </template>
            </el-table-column>
            <el-table-column label="模式" width="90">
              <template #default="{ row }">
                <el-tag :type="modeTagType(row.mode)" size="small">{{
                  modeLabel(row.mode)
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="容器" width="80">
              <template #default="{ row }">{{
                row.container === 'drawer' ? '抽屉' : '弹窗'
              }}</template>
            </el-table-column>
            <el-table-column label="字段数" width="80" align="right">
              <template #default="{ row }">{{ fieldCount(row) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="92">
              <template #default="{ row }">
                <el-switch
                  v-if="permissions.canManageFormConfigs"
                  v-model="row.status"
                  active-value="active"
                  inactive-value="disabled"
                  size="small"
                  :loading="statusLoading[row.id]"
                  :before-change="() => beforeStatusChange(row)"
                />
                <el-tag v-else :type="statusTagType(row.status)" size="small">
                  {{ statusLabel(row.status, statusLabelMap) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="更新时间" width="170">
              <template #default="{ row }">{{
                row.updatedAt ? formatDateTime(row.updatedAt) : '-'
              }}</template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </article>
    </div>

    <FormConfigEditDialog
      v-if="editDialogVisible"
      :mode="editDialogMode"
      :source-row="editingRow"
      @close="editDialogVisible = false"
      @saved="load"
    />

    <FormConfigPreview
      v-if="previewRow"
      v-model="previewVisible"
      :config-json="previewRow.configJson"
      :mode="previewRow.mode"
      :form-name="previewRow.formName"
    />

    <FormConfigUsagesDialog v-if="usageRow" :source-row="usageRow" @close="usageRow = null" />

    <FormConfigHelpDialog v-model="helpVisible" />
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import DisabledActionTip from '@cornerstone/core/components/DisabledActionTip.vue'
import FormConfigPreview from '@cornerstone/core/components/FormConfigDesigner/FormConfigPreview.vue'
import {
  deleteFormConfig,
  fetchFormConfigMenuOptions,
  fetchFormConfigs,
  updateFormConfigStatus,
} from '@cornerstone/core/api/system'
import type {
  FormConfigSummary,
  SystemMenuTreeNode,
} from '@cornerstone/core/api/system'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import {
  ensureStatusDictLoaded,
  statusLabel,
  statusTagType,
  toMessage,
  useStatusLabelMap,
  useStatusOptions,
  useSystemPermissions,
} from './shared'
import {
  buildDescendantCodesByMenu,
  buildFormConfigMenuTree,
  buildMenuLabelByCode,
  collectExpandedMenuKeys,
  countConfigsByMenuCode,
  countMenuPages,
  filterFormConfigMenuNode as filterMenuNode,
  filterUnlinkedConfigs,
  findMenuNode,
  scopeRecordsByMenu,
  type FormConfigMenuNode,
} from '@cornerstone/core/views/system/formConfig/formConfigMenu'
import FormConfigEditDialog from '@cornerstone/core/views/system/formConfig/FormConfigEditDialog.vue'
import FormConfigUsagesDialog from '@cornerstone/core/views/system/formConfig/FormConfigUsagesDialog.vue'
import FormConfigHelpDialog from '@cornerstone/core/views/system/formConfig/FormConfigHelpDialog.vue'
import {
  MODE_OPTIONS,
  fieldCount,
  modeLabel,
  modeTagType,
} from '@cornerstone/core/views/system/formConfig/formConfigModel'

const permissions = useSystemPermissions()
const statusOptions = useStatusOptions()
const statusLabelMap = useStatusLabelMap()
const formConfigStore = useFormConfigStore()

const records = ref<FormConfigSummary[]>([])
/** 表格当前行：编辑/预览/复制/使用处/删除都作用在它身上，操作统一放工具栏 */
const currentRowId = ref<string | null>(null)
const loading = ref(false)
const pageError = ref('')
const filters = reactive({
  keyword: '',
  resourceCode: '',
  mode: '',
  status: '',
})

/* ---------------- 菜单归类左树 ---------------- */

const menuCatalog = ref<SystemMenuTreeNode[]>([])
const menuCatalogLoading = ref(false)
const menuCatalogFailed = ref(false)
const menuFilterText = ref('')
const selectedMenuCode = ref('@@all')
const menuTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

const configCountByMenuCode = computed(() => countConfigsByMenuCode(records.value))
const menuLabelByCode = computed(() => buildMenuLabelByCode(menuCatalog.value))
const menuPageCount = computed(() => countMenuPages(menuCatalog.value))
const expandedMenuKeys = computed(() => collectExpandedMenuKeys(menuCatalog.value))
const unlinkedConfigs = computed(() =>
  filterUnlinkedConfigs(records.value, menuLabelByCode.value)
)
const descendantCodesByMenu = computed(() => buildDescendantCodesByMenu(menuCatalog.value))
const menuTreeData = computed<FormConfigMenuNode[]>(() =>
  buildFormConfigMenuTree(
    menuCatalog.value,
    records.value,
    configCountByMenuCode.value,
    unlinkedConfigs.value.length
  )
)
const selectedMenuNode = computed(() => findMenuNode(menuTreeData.value, selectedMenuCode.value))
const scopedRecords = computed(() =>
  scopeRecordsByMenu(
    records.value,
    selectedMenuCode.value,
    selectedMenuNode.value,
    descendantCodesByMenu.value,
    unlinkedConfigs.value
  )
)

/** 当前选中行只在左树范围内查找，避免工具栏操作作用到树里已经看不到的行 */
const currentRow = computed(
  () => scopedRecords.value.find((row) => row.id === currentRowId.value) ?? null
)

const selectedScopeTitle = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '全部表单'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '未关联资源的表单'
  }
  return selectedMenuNode.value?.name ?? '表单配置'
})

const selectedScopeHint = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '，按菜单查看请点左侧节点'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '，这些表单没有可反查的列表资源'
  }
  if (selectedMenuNode.value?.nodeType === 'menu' && selectedMenuNode.value.configCount === 0) {
    return '，该菜单页面还没有表单'
  }
  return ''
})

const emptyScopeText = computed(() => {
  if (selectedMenuCode.value === '@@unlinked') {
    return '没有未关联资源的表单'
  }
  if (selectedMenuNode.value?.nodeType === 'catalog') {
    return '该目录下暂无表单'
  }
  if (selectedMenuNode.value?.nodeType === 'menu') {
    return '该菜单页面还没有表单'
  }
  return '暂无表单配置'
})

function menuNameOf(menuCode?: string | null) {
  if (!menuCode) {
    return ''
  }
  return menuLabelByCode.value.get(menuCode.trim()) ?? ''
}

/** 切换归类时清空当前行，避免工具栏操作作用在树里已经看不到的行上 */
function handleMenuNodeClick(data: FormConfigMenuNode) {
  selectedMenuCode.value = data.key
  currentRowId.value = null
}

watch(menuFilterText, (value) => menuTreeRef.value?.filter(value))

async function loadMenuCatalog() {
  menuCatalogLoading.value = true
  menuCatalogFailed.value = false
  try {
    menuCatalog.value = await fetchFormConfigMenuOptions()
    await nextTick()
    menuTreeRef.value?.setCurrentKey?.(selectedMenuCode.value)
  } catch {
    menuCatalog.value = []
    menuCatalogFailed.value = true
  } finally {
    menuCatalogLoading.value = false
  }
}

/* ---------------- 弹窗与行操作 ---------------- */

const editDialogVisible = ref(false)
const editDialogMode = ref<'create' | 'edit' | 'copy'>('create')
const editingRow = ref<FormConfigSummary | null>(null)
const helpVisible = ref(false)
const statusLoading = reactive<Record<string, boolean>>({})

const previewVisible = ref(false)
const previewRow = ref<FormConfigSummary | null>(null)

/** 「使用处」弹窗作用的表单行；null 表示不挂载 */
const usageRow = ref<FormConfigSummary | null>(null)

async function load() {
  if (!canManage.value) {
    pageError.value = '当前账号没有表单配置维护权限'
    loading.value = false
    return
  }
  loading.value = true
  pageError.value = ''
  try {
    records.value = await fetchFormConfigs({
      keyword: filters.keyword.trim() || undefined,
      resourceCode: filters.resourceCode.trim() || undefined,
      mode: filters.mode || undefined,
      status: filters.status || undefined,
    })
    // 刷新后原选中行可能已被过滤或删除，避免工具栏操作作用在已不存在的行
    if (currentRowId.value && !records.value.some((row) => row.id === currentRowId.value)) {
      currentRowId.value = null
    }
  } catch (error) {
    pageError.value = toMessage(error, '表单配置加载失败')
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.keyword = ''
  filters.resourceCode = ''
  filters.mode = ''
  filters.status = ''
  void load()
}

function openCreate() {
  editDialogMode.value = 'create'
  editingRow.value = null
  editDialogVisible.value = true
}

function openEdit(row: FormConfigSummary) {
  editDialogMode.value = 'edit'
  editingRow.value = row
  editDialogVisible.value = true
}

/** 复制到新增弹窗：弹窗内会给出建议键，仍要求用户确认后再保存 */
function openCopy(row: FormConfigSummary) {
  editDialogMode.value = 'copy'
  editingRow.value = row
  editDialogVisible.value = true
}

function handleRowCommand(command: string, row: FormConfigSummary) {
  if (command === 'copy') {
    openCopy(row)
  } else if (command === 'usages') {
    openUsages(row)
  }
}

function handleCurrentChange(row: FormConfigSummary | null) {
  currentRowId.value = row?.id ?? null
}

function handleCurrentCommand(command: string) {
  const row = currentRow.value
  if (!row) {
    return
  }
  handleRowCommand(command, row)
}

function editCurrent() {
  if (currentRow.value) {
    openEdit(currentRow.value)
  }
}

function previewCurrent() {
  if (currentRow.value) {
    openPreview(currentRow.value)
  }
}

function deleteCurrent() {
  if (currentRow.value) {
    void handleDelete(currentRow.value)
  }
}

function openPreview(row: FormConfigSummary) {
  previewRow.value = row
  previewVisible.value = true
}

function openUsages(row: FormConfigSummary) {
  usageRow.value = row
}

/** 行内启停：停用前二次确认，成功后让表单定义缓存失效 */
async function beforeStatusChange(row: FormConfigSummary): Promise<boolean> {
  const next = row.status === 'active' ? 'disabled' : 'active'
  if (next === 'disabled') {
    try {
      await ElMessageBox.confirm(
        '停用后，引用它的页面动作将无法打开这张表单。确定停用吗？',
        '停用表单',
        { type: 'warning', confirmButtonText: '停用', cancelButtonText: '取消' }
      )
    } catch {
      return false
    }
  }
  statusLoading[row.id] = true
  try {
    const updated = await updateFormConfigStatus(row.id, next, row.version ?? 0)
    row.status = updated.status
    row.version = updated.version
    row.updatedAt = updated.updatedAt
    formConfigStore.invalidate(row.formKey)
    ElMessage.success(next === 'active' ? '表单已启用' : '表单已停用')
    return true
  } catch (error) {
    ElMessage.error(toMessage(error, '状态更新失败'))
    return false
  } finally {
    statusLoading[row.id] = false
  }
}

async function handleDelete(row: FormConfigSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除表单「${row.formName}」(${row.formKey}) 吗？仍被列表动作引用时会被拒绝。`,
      '删除表单配置',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      }
    )
  } catch {
    return
  }
  try {
    await deleteFormConfig(row.id)
    if (currentRowId.value === row.id) {
      currentRowId.value = null
    }
    formConfigStore.invalidate(row.formKey)
    ElMessage.success('表单配置已删除')
    await load()
  } catch (error) {
    const message = toMessage(error, '删除失败')
    ElMessage.error(message)
    // 有引用时直接打开使用处，告诉用户该先改哪条列表配置
    if (message.includes('引用')) {
      openUsages(row)
    }
  }
}

const canManage = computed(() => permissions.value.canManageFormConfigs)

onMounted(async () => {
  await ensureStatusDictLoaded().catch(() => undefined)
  if (!canManage.value) {
    // 无权限时不请求管理接口，避免整页 403 红条
    loading.value = false
    pageError.value = '当前账号没有表单配置维护权限'
    return
  }
  // 菜单目录与列表并行加载；目录失败时仍保留「全部/未关联」两个入口
  void loadMenuCatalog()
  await load()
})
</script>

<style scoped>
.form-config-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-start;
  gap: 10px;
}

.form-config-filters,
.form-config-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.filter-keyword {
  width: 210px;
}

.filter-resource {
  width: 150px;
}

.filter-mode,
.filter-status {
  width: 130px;
}

.form-key {
  font-size: 12px;
  color: var(--el-color-primary);
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

/* ---------------- 左树 + 右侧列表 ---------------- */

.form-config-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.form-config-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.form-config-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.form-config-menu-search {
  margin-bottom: 8px;
  flex-shrink: 0;
}

.form-config-legend {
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

.form-config-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.form-config-tree {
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

.form-config-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.form-config-main {
  min-width: 0;
}

.form-config-scope-bar {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-shrink: 0;
}

.form-config-scope-title {
  font-size: 14px;
  font-weight: 600;
}

@media (max-width: 1280px) {
  .form-config-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
