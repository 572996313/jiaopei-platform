<template>
  <section class="education-page">
    <div class="menu-mgmt-layout">
      <!--
        左树只列目录与页面。2026-12 起菜单不再有按钮节点：按钮在列表配置里维护，
        授权粒度由页面功能承载，菜单树只剩“分组 → 页面”两层。
      -->
      <aside class="panel-card menu-mgmt-tree-panel">
        <div class="menu-mgmt-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuTreeLoading" size="small" type="info" effect="plain">
            {{ menuStats.pages }} 个页面
          </el-tag>
        </div>
        <el-input
          v-model="menuFilterText"
          class="menu-mgmt-tree-search"
          placeholder="搜索菜单名称"
          clearable
        />
        <div class="menu-mgmt-tree-scroll">
          <el-tree
            ref="menuScopeTreeRef"
            class="menu-mgmt-tree"
            :data="menuScopeTree"
            node-key="key"
            :props="{ label: 'name', children: 'children' }"
            :filter-node-method="filterScopeNode"
            :default-expanded-keys="expandedScopeKeys"
            highlight-current
            :expand-on-click-node="false"
            @node-click="handleScopeClick"
          >
            <template #default="{ data }">
              <span class="menu-scope-row" :class="{ 'is-synthetic': data.synthetic }">
                <span class="menu-scope-name">{{ data.name }}</span>
                <span class="menu-scope-count">
                  {{ data.nodeType === 'menu' ? '页面' : `${data.pageCount} 页` }}
                </span>
              </span>
            </template>
          </el-tree>
          <div v-if="menuSectionError" class="menu-mgmt-tree-empty">菜单结构加载失败</div>
        </div>
      </aside>

      <article class="panel-card education-panel menu-mgmt-main">
        <article v-if="menuSectionError" class="education-empty">
          {{ menuSectionError }}
        </article>
        <template v-else>
          <div class="menu-mgmt-scope-bar">
            <span class="menu-mgmt-scope-title">{{ selectedScopeTitle }}</span>
            <span class="education-context-text"
              >共 {{ menuPageTotal }} 个节点{{ selectedScopeHint }}</span
            >
          </div>
          <div class="table-toolbar">
            <el-button
              v-if="permissions.canManageMenus"
              type="primary"
              @click="openCreateMenuDialog"
              >新增菜单</el-button
            >
            <el-button @click="helpVisible = true">帮助</el-button>
            <el-button
              :icon="Refresh"
              circle
              :loading="menuTreeLoading || menuPageLoading"
              @click="refreshMenuData"
            />
          </div>

          <TableFillBox v-if="menuRecords.length" v-slot="{ height }">
            <el-table
              :data="menuRecords"
              border
              row-key="id"
              highlight-current-row
              v-loading="menuPageLoading"
              :height="height"
              :empty-text="scopeEmptyText"
            >
              <el-table-column
                prop="menuName"
                label="名称"
                min-width="180"
                show-overflow-tooltip
                fixed="left"
              />
              <el-table-column label="上级菜单" min-width="140" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="menuParentName(row)">{{ menuParentName(row) }}</span>
                  <span v-else class="education-context-text">顶级</span>
                </template>
              </el-table-column>
              <el-table-column prop="menuCode" label="编码" width="180" />
              <el-table-column label="类型" width="90">
                <template #default="{ row }">{{ menuTypeLabel(row.menuType) }}</template>
              </el-table-column>
              <el-table-column prop="path" label="路径" min-width="160" show-overflow-tooltip />
              <el-table-column label="权限码" min-width="170">
                <template #default="{ row }">
                  <el-tooltip
                    v-if="row.permissionCode"
                    :content="row.permissionCode"
                    placement="top"
                  >
                    <span>{{ row.permissionCode }}</span>
                  </el-tooltip>
                  <span v-else>-</span>
                </template>
              </el-table-column>
              <el-table-column label="可见" width="80">
                <template #default="{ row }">{{ row.visible === false ? '否' : '是' }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100">
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)">{{
                    statusLabel(row.status, statusLabelMap)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
              <el-table-column
                v-if="permissions.canManageMenus"
                label="操作"
                width="140"
                fixed="right"
              >
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button text type="primary" @click="openEditMenuDialog(row)">编辑</el-button>
                    <el-button text type="danger" @click="handleDeleteMenu(row)">删除</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
          <div v-else class="menu-mgmt-scope-empty">
            <el-empty :description="scopeEmptyText" :image-size="80" />
          </div>
          <el-pagination
            v-if="menuPageTotal > 0"
            v-model:current-page="menuPage"
            v-model:page-size="menuPageSize"
            :total="menuPageTotal"
            :page-sizes="[20, 50, 100, 200]"
            layout="total, sizes, prev, pager, next, jumper"
            @current-change="handlePageChange"
            @size-change="handlePageSizeChange"
          />
        </template>
      </article>
    </div>

    <MenuEditDialog
      v-if="menuDialogVisible"
      :mode="menuDialogMode"
      :source-node="selectedMenuNode"
      :preset-parent-id="presetParentId"
      :menu-tree="menuTree"
      @close="menuDialogVisible = false"
      @saved="onMenuSaved"
    />

    <PageHelpDialog v-model="helpVisible" title="菜单与权限码说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  deleteSystemMenu,
  fetchSystemMenuPage,
  fetchSystemMenusTree,
} from '@cornerstone/core/api/system'
import type { SystemMenuTreeNode } from '@cornerstone/core/api/system'
import {
  ensureStatusDictLoaded,
  menuTypeLabel,
  statusLabel,
  statusTagType,
  toMessage,
  useStatusLabelMap,
  useSystemPermissions,
} from '@cornerstone/core/views/system/shared'
import MenuEditDialog from './menu/MenuEditDialog.vue'
import {
  ALL_SCOPE_KEY,
  buildExpandedScopeKeys,
  buildMenuNameById,
  buildMenuScopeTree,
  countMenuPages,
  findMenuNodeById,
  findScopeNode,
  resolveFallbackScopeKey,
  type MenuScopeNode,
} from './menu/menuScopeTree'

/**
 * 菜单管理页：左树（目录/页面两层的作用范围树）+ 右侧菜单分页表格。
 *
 * <p>交互与列表配置页一致：左树只负责选范围，点左树带范围参数重新查询右表第一页；
 * 右表平铺分页（层级用「上级菜单」列体现），不再一次铺开整棵树。菜单节点编辑弹窗在
 * menu/MenuEditDialog.vue，范围树构建与查找等纯逻辑在 menu/menuScopeTree.ts。</p>
 */

const auth = useAuthStore()
const permissions = useSystemPermissions()
const statusLabelMap = useStatusLabelMap()

const menuTreeLoading = ref(false)
const menuPageLoading = ref(false)

/** 页面帮助：把原常驻说明收进弹窗，用户用熟后不必每天看 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '菜单只管入口',
    text: '菜单树只有目录（分组）与页面两层：页面节点决定侧边栏入口，目录节点只做归类，都不承载“按钮”。',
  },
  {
    title: '按钮与授权去哪配',
    text: '按钮在「列表配置 → 操作」里维护（文案、位置、显隐）；能不能做由「页面功能」授权决定，角色授权只勾页面与功能。',
  },
]
const menuSectionError = ref('')
const menuTree = ref<SystemMenuTreeNode[]>([])

/* ---------------- 左树筛选范围 ---------------- */

const menuFilterText = ref('')
const selectedScopeKey = ref(ALL_SCOPE_KEY)
const menuScopeTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

const menuDialogVisible = ref(false)
const menuDialogMode = ref<'create' | 'edit'>('create')
const selectedMenuNode = ref<SystemMenuTreeNode | null>(null)
const presetParentId = ref('')

/** 全站页面数量：左树头部徽标 */
const menuStats = computed(() => ({ pages: countMenuPages(menuTree.value) }))

/** 左树数据：只保留目录与页面 */
const menuScopeTree = computed<MenuScopeNode[]>(() => buildMenuScopeTree(menuTree.value))

/** 菜单 id → 菜单名，右表「上级菜单」列使用 */
const menuNameById = computed(() => buildMenuNameById(menuTree.value))

/** 菜单树异步加载，default-expand-all 只在挂载时生效，用响应式展开键才能在数据晚到时展开 */
const expandedScopeKeys = computed(() => buildExpandedScopeKeys(menuTree.value))

const selectedScopeNode = computed(() => findScopeNode(menuScopeTree.value, selectedScopeKey.value))

/* ---------------- 右表分页 ---------------- */

/**
 * 菜单数量会持续增长，进页面只取第一页；左树点击时带着范围参数重新查询。
 * 与列表配置页同款：连续切左树/翻页时用请求令牌只认最后一次响应。
 */
const menuPage = ref(1)
const menuPageSize = ref(20)
const menuPageTotal = ref(0)
const menuRecords = ref<SystemMenuTreeNode[]>([])
let menuPageFetchToken = 0

const selectedScopeTitle = computed(() =>
  selectedScopeKey.value === ALL_SCOPE_KEY ? '全部菜单' : (selectedScopeNode.value?.name ?? '菜单')
)

const selectedScopeHint = computed(() => {
  if (selectedScopeKey.value === ALL_SCOPE_KEY) {
    return '，按目录或页面缩小范围请点左侧节点'
  }
  return ''
})

const scopeEmptyText = computed(() => {
  if (selectedScopeKey.value === ALL_SCOPE_KEY) {
    return '暂无菜单节点'
  }
  return selectedScopeNode.value?.nodeType === 'menu' ? '该页面暂无内容' : '该目录下暂无节点'
})

function menuParentName(row: SystemMenuTreeNode) {
  if (!row.parentId) {
    return ''
  }
  return menuNameById.value.get(row.parentId) ?? ''
}

function filterScopeNode(value: string, data: MenuScopeNode) {
  // 合成节点（全部菜单）始终保留，避免筛选后没有回到全局的入口
  return !value || Boolean(data.synthetic) || data.name.includes(value)
}

function handleScopeClick(data: MenuScopeNode) {
  if (selectedScopeKey.value === data.key) {
    return
  }
  selectedScopeKey.value = data.key
  // 换范围回到第一页并重新查询：目录节点由后端展开后代节点，前端只传节点 id
  menuPage.value = 1
  void loadMenuPage()
}

function handlePageChange() {
  void loadMenuPage()
}

function handlePageSizeChange() {
  menuPage.value = 1
  void loadMenuPage()
}

async function syncScopeCurrentKey() {
  if (!findScopeNode(menuScopeTree.value, selectedScopeKey.value)) {
    selectedScopeKey.value = ALL_SCOPE_KEY
  }
  await nextTick()
  menuScopeTreeRef.value?.setCurrentKey?.(selectedScopeKey.value)
}

watch(menuFilterText, (value) => menuScopeTreeRef.value?.filter(value))

function openCreateMenuDialog() {
  // 左树选中目录时把新页面挂进该目录；选中页面时按“同级新建”处理——
  // 菜单树只有「分组 → 页面」两层，页面下不再允许挂节点（按钮已移至列表配置）
  const parentScope = selectedScopeKey.value === ALL_SCOPE_KEY ? null : selectedScopeNode.value
  presetParentId.value =
    parentScope?.nodeType === 'menu'
      ? (findMenuNodeById(menuTree.value, parentScope.menuId ?? '')?.parentId ?? '')
      : (parentScope?.menuId ?? '')
  menuDialogMode.value = 'create'
  selectedMenuNode.value = null
  menuDialogVisible.value = true
}

function openEditMenuDialog(node: SystemMenuTreeNode) {
  menuDialogMode.value = 'edit'
  selectedMenuNode.value = node
  menuDialogVisible.value = true
}

async function loadMenuTree() {
  menuTreeLoading.value = true
  menuSectionError.value = ''
  try {
    menuTree.value = await fetchSystemMenusTree()
    await syncScopeCurrentKey()
  } catch (error) {
    menuTree.value = []
    menuRecords.value = []
    menuPageTotal.value = 0
    menuSectionError.value = toMessage(error, '菜单树加载失败')
  } finally {
    menuTreeLoading.value = false
  }
}

/**
 * 按当前左树范围 + 分页取一页。左树点击、翻页、保存/删除后都走它；
 * 删除最后一页的最后一条时会自动回退一页，避免停在空白页。
 * 连续点左树时用 fetchToken 丢弃晚到的旧响应，避免范围和列表错位。
 */
async function loadMenuPage() {
  const token = ++menuPageFetchToken
  menuPageLoading.value = true
  try {
    const result = await fetchSystemMenuPage({
      page: menuPage.value,
      pageSize: menuPageSize.value,
      menuId:
        selectedScopeKey.value === ALL_SCOPE_KEY ? undefined : selectedScopeNode.value?.menuId,
    })
    if (token !== menuPageFetchToken) {
      return
    }
    menuRecords.value = result.records
    menuPageTotal.value = result.total
    if (!result.records.length && result.total > 0 && menuPage.value > 1) {
      menuPage.value = Math.max(1, Math.ceil(result.total / menuPageSize.value))
      await loadMenuPage()
      return
    }
  } catch (error) {
    if (token !== menuPageFetchToken) {
      return
    }
    menuRecords.value = []
    menuPageTotal.value = 0
    ElMessage.error(toMessage(error, '菜单列表加载失败'))
  } finally {
    if (token === menuPageFetchToken) {
      menuPageLoading.value = false
    }
  }
}

/** 工具栏刷新：菜单结构（左树徽标/计数）和右表一起刷；先刷树再刷表，范围以最新菜单结构为准 */
async function refreshMenuData() {
  await loadMenuTree()
  if (!menuSectionError.value) {
    await loadMenuPage()
  }
}

/** 增删改后重拉；fallbackKey 用于“当前选中节点被删”时退回父节点 */
async function reloadMenuTree(fallbackKey?: string) {
  menuTree.value = await fetchSystemMenusTree()
  if (fallbackKey) {
    selectedScopeKey.value = fallbackKey
  }
  await syncScopeCurrentKey()
  await loadMenuPage()
}

async function onMenuSaved() {
  await reloadMenuTree()
  await auth.loadCurrentMenus()
}

async function handleDeleteMenu(node: SystemMenuTreeNode) {
  try {
    await ElMessageBox.confirm(`确定删除菜单「${node.menuName}」吗?`, '删除确认', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }

  // 删的就是当前选中节点时，重拉后要退回父节点，否则右侧会空掉且左树没有高亮
  const wasSelected = selectedScopeKey.value === `menu:${node.id}`
  const fallbackKey = wasSelected
    ? resolveFallbackScopeKey(menuScopeTree.value, node.parentId)
    : undefined
  try {
    await deleteSystemMenu(node.id)
    ElMessage.success('菜单已删除')
    await reloadMenuTree(fallbackKey)
    await auth.loadCurrentMenus()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除菜单失败'))
  }
}

onMounted(async () => {
  await Promise.allSettled([ensureStatusDictLoaded(), refreshMenuData()])
})
</script>

<style scoped>
/* ---------------- 左树 + 右侧列表 ---------------- */

/* 与列表配置页同款：左树固定宽、右栏吃掉剩余高度，表格滚动交给 TableFillBox */
.menu-mgmt-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.menu-mgmt-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.menu-mgmt-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.menu-mgmt-tree-search {
  margin-bottom: 6px;
  flex-shrink: 0;
}

.menu-mgmt-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.menu-mgmt-tree {
  background: transparent;
}

.menu-scope-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
  padding-right: 6px;
  font-size: 13px;
}

.menu-scope-name {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-scope-row.is-synthetic {
  font-weight: 600;
}

.menu-scope-count {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-secondary);
}

.menu-mgmt-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.menu-mgmt-main {
  min-width: 0;
}

.menu-mgmt-scope-bar {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-shrink: 0;
}

.menu-mgmt-scope-title {
  font-size: 14px;
  font-weight: 600;
}

.menu-mgmt-scope-empty {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

@media (max-width: 1280px) {
  .menu-mgmt-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
