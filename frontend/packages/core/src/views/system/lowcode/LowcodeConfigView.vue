<template>
  <section class="education-page lowcode-page">
    <div class="lowcode-layout">
      <!-- 左树：菜单结构，节点同时挂「列表/表单」两个徽标，一眼看出哪个页面缺什么 -->
      <aside class="panel-card lowcode-tree-panel">
        <div class="lowcode-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuCatalogLoading" size="small" type="info" effect="plain">
            {{ menuPageCount }} 个页面
          </el-tag>
        </div>
        <el-input
          v-model="menuFilterText"
          class="lowcode-menu-search"
          placeholder="搜索菜单名称"
          clearable
        />
        <div class="lowcode-legend">
          <span><i class="legend-dot dot-list" />列表</span>
          <span><i class="legend-dot dot-form" />表单</span>
        </div>
        <div class="lowcode-tree-scroll">
          <el-tree
            ref="menuTreeRef"
            class="lowcode-tree"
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
                  'is-empty-page': data.nodeType === 'menu' && data.listCount === 0 && data.formCount === 0,
                }"
              >
                <span class="menu-tree-name">{{ data.name }}</span>
                <span class="node-badges">
                  <template v-if="data.nodeType === 'menu'">
                    <el-tag size="small" :type="data.listCount > 0 ? 'primary' : 'info'" effect="plain">
                      {{ data.listCount > 0 ? `列表 ${data.listCount}` : '无列表' }}
                    </el-tag>
                    <el-tag size="small" :type="data.formCount > 0 ? 'success' : 'info'" effect="plain">
                      {{ data.formCount > 0 ? `表单 ${data.formCount}` : '无表单' }}
                    </el-tag>
                  </template>
                  <span v-else class="menu-tree-count">{{ data.formCount || data.listCount || '' }}</span>
                </span>
              </span>
            </template>
          </el-tree>
          <div v-if="menuCatalogFailed" class="lowcode-tree-empty">
            菜单结构加载失败，暂只能查看全部配置
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel lowcode-main">
        <!-- 「全部」节点：列表侧是分页的，前端手里只有当前页，拼不出全量，给引导文案 -->
        <template v-if="selectedMenuCode === '@@all'">
          <div class="lowcode-empty-all">
            <el-empty description="从左侧选择一个页面，查看它的列表配置与表单配置" :image-size="90" />
          </div>
        </template>

        <!-- 未挂菜单：双卡对照，两边的孤儿数据统一收进这一个合成节点 -->
        <template v-else-if="selectedMenuCode === '@@unlinked'">
          <div class="lowcode-scope-bar">
            <span class="lowcode-scope-title">未挂菜单的配置</span>
            <span class="education-context-text">
              列表 {{ unlinkedListConfigs.length }} 条、表单 {{ unlinkedForms.length }} 张
            </span>
          </div>
          <div class="lowcode-split-cards">
            <div class="lowcode-card">
              <div class="lowcode-card-head">
                <span class="t">列表配置</span>
                <span class="sub">未挂菜单 / 菜单已删除</span>
              </div>
              <el-table :data="unlinkedListConfigs" size="small" border>
                <el-table-column prop="resourceCode" label="资源编码" min-width="140" show-overflow-tooltip />
                <el-table-column prop="resourceName" label="名称" min-width="120" show-overflow-tooltip />
                <el-table-column label="状态" width="80">
                  <template #default="{ row }">
                    <el-tag :type="statusTagType(row.status)" size="small">
                      {{ statusLabel(row.status, statusLabelMap) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column v-if="canManageList" label="操作" width="70" fixed="right">
                  <template #default="{ row }">
                    <el-button text type="primary" @click="openListEdit(row)">编辑</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </div>
            <div class="lowcode-card">
              <div class="lowcode-card-head">
                <span class="t">表单</span>
                <span class="sub">无 resourceCode 可反查</span>
              </div>
              <el-table :data="unlinkedForms" size="small" border>
                <el-table-column prop="formKey" label="表单键" min-width="160" show-overflow-tooltip />
                <el-table-column prop="formName" label="名称" min-width="110" show-overflow-tooltip />
                <el-table-column label="模式" width="90">
                  <template #default="{ row }">
                    <el-tag :type="modeTagType(row.mode)" size="small">{{ modeLabel(row.mode) }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="80">
                  <template #default="{ row }">
                    <el-tag :type="statusTagType(row.status)" size="small">
                      {{ statusLabel(row.status, statusLabelMap) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column v-if="canManageForm" label="操作" width="70" fixed="right">
                  <template #default="{ row }">
                    <el-button text type="primary" @click="openFormEdit(row)">编辑</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </div>
        </template>

        <!-- 页面详情：列表摘要卡（每条配置一张，tree-list 页可能有主列表+树源两张）+ 表单卡 -->
        <template v-else>
          <div class="lowcode-scope-bar">
            <span class="lowcode-scope-title">{{ selectedMenuNode?.name ?? '页面详情' }}</span>
            <span class="education-context-text">
              {{ pageListConfigs.length }} 份列表配置 · {{ pageForms.length }} 张表单
            </span>
            <span class="lowcode-scope-actions">
              <el-button
                v-if="canManageList && selectedPageMenuCode"
                type="primary"
                plain
                size="small"
                @click="openListCreate"
                >新增列表配置</el-button
              >
              <el-button
                v-if="canManageForm && selectedPageMenuCode"
                type="primary"
                size="small"
                @click="openFormCreate"
                >新增表单</el-button
              >
            </span>
          </div>

          <el-alert
            v-if="listSectionError"
            :title="listSectionError"
            type="warning"
            show-icon
            :closable="false"
            class="education-alert"
          />
          <el-alert
            v-if="formSectionError"
            :title="formSectionError"
            type="warning"
            show-icon
            :closable="false"
            class="education-alert"
          />

          <div class="lowcode-detail-scroll" v-loading="listLoading || formLoading">
            <!-- 列表配置卡：摘要只做一眼判断，编辑进 ListConfigEditor -->
            <div v-for="config in pageListConfigs" :key="config.id" class="lowcode-card">
              <div class="lowcode-card-head">
                <span class="t">列表配置</span>
                <span class="sub">
                  <code class="lowcode-resource-code">{{ config.resourceCode }}</code>
                  <span class="muted">{{ config.resourceName }}</span>
                </span>
                <span class="ops">
                  <el-tag v-if="config.queryTable" size="small" type="success" effect="plain">
                    通用 · {{ config.queryTable }}
                  </el-tag>
                  <el-tag :type="statusTagType(config.status)" size="small">
                    {{ statusLabel(config.status, statusLabelMap) }}
                  </el-tag>
                  <el-button
                    v-if="canManageList"
                    text
                    type="primary"
                    size="small"
                    @click="openListEdit(config)"
                    >编辑</el-button
                  >
                  <el-button
                    v-if="canManageList && !seedListConfigIds.has(config.id)"
                    text
                    type="danger"
                    size="small"
                    @click="handleListDelete(config)"
                    >删除</el-button
                  >
                </span>
              </div>
              <div class="lowcode-card-body">
                <div class="lowcode-summary-grid">
                  <div class="summary-item">
                    <span class="k">分页接口</span>
                    <span class="v"><code>{{ config.endpoint }}</code></span>
                  </div>
                  <div class="summary-item">
                    <span class="k">列数 / 每页</span>
                    <span class="v">{{ columnCount(config) }} 列 · {{ config.pageSize }} 条</span>
                  </div>
                  <div class="summary-item">
                    <span class="k">按钮</span>
                    <span class="v">
                      <span v-if="actionSummary(config)">{{ actionSummary(config) }}</span>
                      <span v-else class="muted">未配置（宿主插槽）</span>
                    </span>
                  </div>
                </div>
              </div>
            </div>
            <div v-if="!pageListConfigs.length" class="lowcode-card lowcode-card-empty">
              <el-empty
                description="该页面没有列表配置（可能是手写页面，或尚未接入）"
                :image-size="60"
              />
            </div>

            <!-- 表单卡：按模式排列，「被引用」直接显示是哪个列表按钮在用它 -->
            <div class="lowcode-card">
              <div class="lowcode-card-head">
                <span class="t">表单</span>
                <span class="sub">{{ pageForms.length ? `${pageForms.length} 张，按模式排列` : '尚未配置' }}</span>
              </div>
              <el-table v-if="pageForms.length" :data="sortedPageForms" size="small" border>
                <el-table-column prop="formKey" label="表单键" min-width="200" show-overflow-tooltip>
                  <template #default="{ row }">
                    <code class="lowcode-resource-code">{{ row.formKey }}</code>
                  </template>
                </el-table-column>
                <el-table-column prop="formName" label="名称" min-width="120" show-overflow-tooltip />
                <el-table-column label="模式" width="90">
                  <template #default="{ row }">
                    <el-tag :type="modeTagType(row.mode)" size="small">{{ modeLabel(row.mode) }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="字段" width="70" align="right">
                  <template #default="{ row }">{{ fieldCount(row) }}</template>
                </el-table-column>
                <el-table-column label="被引用" min-width="150" show-overflow-tooltip>
                  <template #default="{ row }">
                    <span v-if="formUsageSummary(row)">{{ formUsageSummary(row) }}</span>
                    <span v-else class="muted">未被列表动作引用</span>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="100">
                  <template #default="{ row }">
                    <el-tag :type="statusTagType(row.status)" size="small">
                      {{ statusLabel(row.status, statusLabelMap) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="canManageForm"
                  label="操作"
                  width="200"
                  fixed="right"
                >
                  <template #default="{ row }">
                    <div class="system-operation-group">
                      <el-button text type="primary" size="small" @click="openFormPreview(row)">预览</el-button>
                      <el-button text type="primary" size="small" @click="openFormEdit(row)">编辑</el-button>
                      <el-button text type="primary" size="small" @click="openFormUsages(row)">使用处</el-button>
                      <el-button text type="danger" size="small" @click="handleFormDelete(row)">删除</el-button>
                    </div>
                  </template>
                </el-table-column>
              </el-table>
              <el-empty v-else description="该页面还没有表单" :image-size="60" />
            </div>
          </div>
        </template>
      </article>
    </div>

    <!-- 表单弹窗复用旧页组件；编辑按行打开，新增带当前页面资源预填 -->
    <FormConfigEditDialog
      v-if="formEditVisible"
      :mode="formEditMode"
      :source-row="formEditingRow"
      :preset-resource-code="formPresetResourceCode"
      @close="formEditVisible = false"
      @saved="reloadFormData"
    />

    <FormConfigPreview
      v-if="previewRow"
      v-model="previewVisible"
      :config-json="previewRow.configJson"
      :mode="previewRow.mode"
      :form-name="previewRow.formName"
    />

    <FormConfigUsagesDialog v-if="usageRow" :source-row="usageRow" @close="usageRow = null" />

    <ListConfigGuideDialog v-model="guideDialogVisible" />
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import {
  deleteFormConfig,
  deleteListConfig,
  fetchFormConfigs,
  fetchListConfigMenuCatalog,
  fetchListConfigPage,
} from '@cornerstone/core/api/system'
import type {
  FormConfigSummary,
  ListConfigSummary,
  SystemMenuTreeNode,
} from '@cornerstone/core/api/system'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import FormConfigEditDialog from '@cornerstone/core/views/system/formConfig/FormConfigEditDialog.vue'
import FormConfigPreview from '@cornerstone/core/components/FormConfigDesigner/FormConfigPreview.vue'
import FormConfigUsagesDialog from '@cornerstone/core/views/system/formConfig/FormConfigUsagesDialog.vue'
import ListConfigGuideDialog from '@cornerstone/core/views/system/listConfig/ListConfigGuideDialog.vue'
import {
  MODE_OPTIONS,
  fieldCount,
  modeLabel,
  modeTagType,
} from '@cornerstone/core/views/system/formConfig/formConfigModel'
import {
  buildMenuLabelByCode,
  collectExpandedMenuKeys,
  countMenuPages,
  filterFormConfigMenuNode as filterMenuNode,
  filterUnlinkedConfigs,
} from '@cornerstone/core/views/system/formConfig/formConfigMenu'
import {
  ensureStatusDictLoaded,
  statusLabel,
  statusTagType,
  toMessage,
  useStatusLabelMap,
  useSystemPermissions,
} from '@cornerstone/core/views/system/shared'

/**
 * 低代码「页面配置」统一维护页（方案 A：以页面为中心）。
 *
 * <p>一个菜单页 = 1~N 份列表配置 + 0~N 张表单：左树沿用菜单结构、节点同时挂
 * 「列表/表单」两个徽标；右侧页面详情 = 列表摘要卡 + 表单清单卡。两旧页
 * （列表配置/表单配置）第一阶段原样保留，本页复用它们的接口与编辑器。</p>
 *
 * <p>权限分侧：两个 Controller 都是类级 @FeatureApi，GET 也在内——只授一侧的角色
 * 会在另一侧 403，所以列表/表单分开加载、分开容错，一侧失败只禁那一侧。</p>
 */

const router = useRouter()
const permissions = useSystemPermissions()
const statusLabelMap = useStatusLabelMap()
const listConfigStore = useListConfigStore()
const formConfigStore = useFormConfigStore()

const canManageList = computed(() => permissions.value.canManageListConfigs)
const canManageForm = computed(() => permissions.value.canManageFormConfigs)

/** V20 种子的三条内置配置(id 1-3)后端禁删，与 ListConfigManagementView 同口径 */
const seedListConfigIds = new Set(['1', '2', '3'])

/* ---------------- 左树 ---------------- */

const menuCatalog = ref<SystemMenuTreeNode[]>([])
const menuCatalogLoading = ref(false)
const menuCatalogFailed = ref(false)
const menuFilterText = ref('')
const selectedMenuCode = ref('@@all')
const menuTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

const menuLabelByCode = computed(() => buildMenuLabelByCode(menuCatalog.value))
const menuPageCount = computed(() => countMenuPages(menuCatalog.value))
const expandedMenuKeys = computed(() => collectExpandedMenuKeys(menuCatalog.value))

/** 表单记录：全量接口，前端手里有全部行，徽标可以现场数 */
const forms = ref<FormConfigSummary[]>([])
const formSectionError = ref('')
const formLoading = ref(false)

/** 列表记录：分页接口。徽标数来自后端目录接口，不依赖全量记录 */
const listConfigTotalByMenuCode = ref<Record<string, number>>({})
const listConfigTotalAll = ref(0)
const listConfigUnlinkedTotal = ref(0)
const listSectionError = ref('')
const listLoading = ref(false)
/** 选中页面节点的配置记录（menuCode 精确匹配）；「全部」节点用不到，按需加载 */
const scopedListConfigs = ref<ListConfigSummary[]>([])

interface LowcodeMenuNode {
  key: string
  name: string
  menuCode?: string
  nodeType?: 'catalog' | 'menu'
  listCount: number
  formCount: number
  synthetic?: boolean
  children?: LowcodeMenuNode[]
}

/** 合并树：列表徽标用后端统计，表单徽标前端现场数；目录节点取后代累计 */
const menuTreeData = computed<LowcodeMenuNode[]>(() => {
  const formCountByMenuCode = new Map<string, number>()
  for (const row of forms.value) {
    const code = row.menuCode?.trim()
    if (code) {
      formCountByMenuCode.set(code, (formCountByMenuCode.get(code) ?? 0) + 1)
    }
  }
  const build = (nodes: SystemMenuTreeNode[]): LowcodeMenuNode[] =>
    nodes.map((node) => {
      const children = node.children?.length ? build(node.children) : undefined
      const isMenu = node.menuType === 'menu'
      const ownList = isMenu ? (listConfigTotalByMenuCode.value[node.menuCode] ?? 0) : 0
      const ownForm = isMenu ? (formCountByMenuCode.get(node.menuCode) ?? 0) : 0
      const childList = children?.reduce((sum, child) => sum + child.listCount, 0) ?? 0
      const childForm = children?.reduce((sum, child) => sum + child.formCount, 0) ?? 0
      return {
        key: `menu:${node.menuCode}`,
        name: node.menuName,
        menuCode: node.menuCode,
        nodeType: isMenu ? 'menu' : 'catalog',
        listCount: ownList + childList,
        formCount: ownForm + childForm,
        children,
      }
    })
  return [
    {
      key: '@@all',
      name: '全部页面',
      listCount: listConfigTotalAll.value,
      formCount: forms.value.length,
      synthetic: true,
    },
    ...build(menuCatalog.value),
    {
      key: '@@unlinked',
      name: '未挂菜单的配置',
      listCount: listConfigUnlinkedTotal.value,
      formCount: unlinkedForms.value.length,
      synthetic: true,
    },
  ]
})

const selectedMenuNode = computed(() => findNodeByKey(menuTreeData.value, selectedMenuCode.value))

/** 按 key 深度查找树节点；合并树的节点结构与 formConfigMenu 的 FormConfigMenuNode 不同，不复用其查找函数 */
function findNodeByKey(nodes: LowcodeMenuNode[], key: string): LowcodeMenuNode | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node
    }
    const hit = node.children ? findNodeByKey(node.children, key) : null
    if (hit) {
      return hit
    }
  }
  return null
}

const selectedPageMenuCode = computed(() =>
  selectedMenuNode.value?.nodeType === 'menu' ? (selectedMenuNode.value.menuCode ?? null) : null
)

/** 未挂菜单（或挂到已删除菜单）的表单；未挂菜单的列表配置后端已统计条数，右表按需查询 */
const unlinkedForms = computed(() => filterUnlinkedConfigs(forms.value, menuLabelByCode.value))
const unlinkedListConfigs = ref<ListConfigSummary[]>([])

function handleMenuNodeClick(data: LowcodeMenuNode) {
  if (selectedMenuCode.value === data.key) {
    return
  }
  selectedMenuCode.value = data.key
  if (data.key === '@@unlinked') {
    void loadUnlinkedListConfigs()
  } else if (data.nodeType === 'menu' && data.menuCode) {
    void loadPageListConfigs(data.menuCode)
  }
}

watch(menuFilterText, (value) => menuTreeRef.value?.filter(value))

/* ---------------- 页面详情数据 ---------------- */

/** 选中页面的表单：menuCode 精确匹配（树源表单也挂在页面菜单下） */
const pageForms = computed(() => {
  const code = selectedPageMenuCode.value
  if (!code) {
    return []
  }
  return forms.value.filter((row) => row.menuCode?.trim() === code)
})

/** 按模式排列：新增/编辑/详情/动作/弹窗，与表单配置页同一顺序 */
const MODE_ORDER = MODE_OPTIONS.map((item) => item.value)
const sortedPageForms = computed(() =>
  [...pageForms.value].sort((a, b) => MODE_ORDER.indexOf(a.mode) - MODE_ORDER.indexOf(b.mode))
)

/** 选中页面的列表配置：menuCode 精确匹配 */
const pageListConfigs = computed(() => scopedListConfigs.value)

async function loadPageListConfigs(menuCode: string) {
  listLoading.value = true
  listSectionError.value = ''
  scopedListConfigs.value = []
  try {
    const result = await fetchListConfigPage({ menuCode, pageSize: 200, page: 1 })
    scopedListConfigs.value = result.records
  } catch (error) {
    // 一侧 403 不拖垮整页：列表卡降级为提示
    scopedListConfigs.value = []
    listSectionError.value = toMessage(error, '列表配置加载失败')
  } finally {
    listLoading.value = false
  }
}

async function loadUnlinkedListConfigs() {
  listLoading.value = true
  listSectionError.value = ''
  // 不清 scopedListConfigs：切换节点时保留之前页面的配置，
  // 让「被引用」的全局派生视野覆盖会话里看过的一切页面
  try {
    const result = await fetchListConfigPage({ unlinked: true, pageSize: 200, page: 1 })
    unlinkedListConfigs.value = result.records
  } catch (error) {
    unlinkedListConfigs.value = []
    listSectionError.value = toMessage(error, '列表配置加载失败')
  } finally {
    listLoading.value = false
  }
}

/* ---------------- 列表摘要渲染 ---------------- */

function columnCount(config: ListConfigSummary): number {
  try {
    const parsed = JSON.parse(config.columnsJson)
    return Array.isArray(parsed) ? parsed.length : 0
  } catch {
    return 0
  }
}

/** 按钮摘要：从 actions_json 提取 label，损坏 JSON 不阻断摘要渲染 */
function actionSummary(config: ListConfigSummary): string {
  if (!config.actionsJson) {
    return ''
  }
  try {
    const actions = JSON.parse(config.actionsJson)
    if (!Array.isArray(actions)) {
      return ''
    }
    return actions
      .map((action) =>
        typeof action?.label === 'string' && action.label ? action.label : String(action?.action ?? '')
      )
      .filter(Boolean)
      .join('、')
  } catch {
    return ''
  }
}

/* ---------------- 表单「被引用」：现场派生，扫描列表配置的 actions/dialog JSON ---------------- */

/**
 * 资源编码 → 引用它页面表单的动作摘要（如「工具栏·新增、行内·编辑」）。
 * 口径照抄后端 FormConfigServiceImpl#findUsagesByKey：actions 数组的 formKey +
 * dialog_json.formKey 两条引用路。
 */
const formUsagesByFormKey = computed(() => {
  const map = new Map<string, string[]>()
  for (const config of scopedListConfigs.value) {
    collectFormUsages(config, map)
  }
  return map
})

/** 当前会话里加载过的列表配置（页面详情 + 未挂菜单）——「被引用」的全局派生只覆盖这些；
 * 没浏览过的页面里的引用要靠「使用处」弹窗查全 */
const allLoadedListConfigs = computed(() => [
  ...scopedListConfigs.value,
  ...unlinkedListConfigs.value,
])

/** formKey → 全会话已加载配置里的引用摘要；选中页面外的引用（如跨资源表单）也能显示 */
const formUsagesByFormKeyGlobal = computed(() => {
  const map = new Map<string, string[]>()
  for (const config of allLoadedListConfigs.value) {
    collectFormUsages(config, map)
  }
  return map
})

function positionPrefix(position: unknown): string {
  return position === 'toolbar' ? '工具栏·' : '行内·'
}

function collectFormUsages(config: ListConfigSummary, map: Map<string, string[]>) {
  // 引用路 1：actions_json 里打开表单/新增/编辑的动作
  if (config.actionsJson) {
    try {
      const actions = JSON.parse(config.actionsJson)
      if (Array.isArray(actions)) {
        for (const action of actions) {
          const key = typeof action?.formKey === 'string' ? action.formKey : ''
          if (!key) {
            continue
          }
          const label = `${positionPrefix(action.position)}${action.label || action.action || key}`
          const list = map.get(key) ?? []
          list.push(`${config.resourceName || config.resourceCode} ${label}`)
          map.set(key, list)
        }
      }
    } catch {
      // 损坏 JSON 不阻断
    }
  }
  // 引用路 2：dialog_json.formKey 指向新增/编辑弹窗表单
  if (config.dialogJson) {
    try {
      const dialog = JSON.parse(config.dialogJson)
      const key = typeof dialog?.formKey === 'string' ? dialog.formKey : ''
      if (key) {
        const list = map.get(key) ?? []
        list.push(`${config.resourceName || config.resourceCode} 页面弹窗`)
        map.set(key, list)
      }
    } catch {
      // 损坏 JSON 不阻断
    }
  }
}

/** 表单行的「被引用」列：选中页面的配置优先，再补会话内已加载的其他配置 */
function formUsageSummary(row: FormConfigSummary): string {
  const scoped = formUsagesByFormKey.value.get(row.formKey) ?? []
  const global = formUsagesByFormKeyGlobal.value.get(row.formKey) ?? []
  // global 已含 scoped 的来源集合，按条目去重合并即可
  return Array.from(new Set([...scoped, ...global])).join('、')
}

/* ---------------- 左树加载 ---------------- */

async function loadMenuCatalog() {
  menuCatalogLoading.value = true
  menuCatalogFailed.value = false
  try {
    const catalog = await fetchListConfigMenuCatalog()
    menuCatalog.value = catalog.menus
    listConfigTotalByMenuCode.value = catalog.configCounts || {}
    listConfigTotalAll.value = catalog.total
    listConfigUnlinkedTotal.value = catalog.unlinkedTotal
    await nextTick()
    menuTreeRef.value?.setCurrentKey?.(selectedMenuCode.value)
  } catch {
    menuCatalog.value = []
    listConfigTotalByMenuCode.value = {}
    listConfigTotalAll.value = 0
    listConfigUnlinkedTotal.value = 0
    menuCatalogFailed.value = true
  } finally {
    menuCatalogLoading.value = false
  }
}

/* ---------------- 表单加载 ---------------- */

async function loadForms() {
  if (!canManageForm.value) {
    // 无表单权限时整块静默降级：徽标不显示表单数，右侧提示无权限（接口会 403，不白发请求）
    formSectionError.value = '当前账号没有表单配置权限，表单侧只读降级'
    forms.value = []
    return
  }
  formLoading.value = true
  formSectionError.value = ''
  try {
    forms.value = await fetchFormConfigs()
  } catch (error) {
    forms.value = []
    formSectionError.value = toMessage(error, '表单配置加载失败')
  } finally {
    formLoading.value = false
  }
}

/** 保存/删除后：表单重拉 + 列表侧刷新（表单增删会改徽标与被引用）+ 左树徽标；弹窗内已按 formKey 清缓存 */
async function reloadFormData() {
  await Promise.allSettled([loadForms(), refreshScopedListConfigs()])
}

async function refreshScopedListConfigs() {
  if (selectedMenuCode.value === '@@unlinked') {
    await loadUnlinkedListConfigs()
  } else if (selectedPageMenuCode.value) {
    await loadPageListConfigs(selectedPageMenuCode.value)
  }
  await loadMenuCatalog()
}

/* ---------------- 列表编辑跳转与删除 ---------------- */

function openListCreate() {
  const menuCode = selectedPageMenuCode.value ?? ''
  void router.push({
    name: 'system-list-config-create',
    query: menuCode ? { menuCode } : {},
  })
}

function openListEdit(row: ListConfigSummary) {
  void router.push({ name: 'system-list-config-edit', params: { id: row.id } })
}

/** 本页被 keep-alive 缓存：编辑页签保存后靠 store revision 回来刷新 */
watch(
  () => listConfigStore.revision,
  () => {
    void refreshScopedListConfigs()
  }
)

async function handleListDelete(row: ListConfigSummary) {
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
    listConfigStore.bumpRevision()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除列表配置失败'))
  }
}

/* ---------------- 表单弹窗与行操作 ---------------- */

const formEditVisible = ref(false)
const formEditMode = ref<'create' | 'edit'>('create')
const formEditingRow = ref<FormConfigSummary | null>(null)
const formPresetResourceCode = ref<string | null>(null)

function openFormCreate() {
  formEditMode.value = 'create'
  formEditingRow.value = null
  // 新增表单落在当前页面资源上；页面没有列表配置时留空（跨资源表单）
  formPresetResourceCode.value = selectedPageMenuCode.value
    ? (scopedListConfigs.value[0]?.resourceCode ?? null)
    : null
  formEditVisible.value = true
}

function openFormEdit(row: FormConfigSummary) {
  formEditMode.value = 'edit'
  formEditingRow.value = row
  formPresetResourceCode.value = null
  formEditVisible.value = true
}

const previewVisible = ref(false)
const previewRow = ref<FormConfigSummary | null>(null)

function openFormPreview(row: FormConfigSummary) {
  previewRow.value = row
  previewVisible.value = true
}

const usageRow = ref<FormConfigSummary | null>(null)

function openFormUsages(row: FormConfigSummary) {
  usageRow.value = row
}

async function handleFormDelete(row: FormConfigSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除表单「${row.formName}」(${row.formKey}) 吗？仍被列表动作引用时会被拒绝。`,
      '删除表单配置',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteFormConfig(row.id)
    formConfigStore.invalidate(row.formKey)
    ElMessage.success('表单配置已删除')
    await reloadFormData()
  } catch (error) {
    const message = toMessage(error, '删除失败')
    ElMessage.error(message)
    // 有引用时直接打开使用处，告诉用户该先改哪条列表配置
    if (message.includes('引用')) {
      openFormUsages(row)
    }
  }
}

const guideDialogVisible = ref(false)

onMounted(async () => {
  await ensureStatusDictLoaded().catch(() => undefined)
  // 目录与表单并行；列表侧按需加载（选中页面后才查），失败只禁一侧
  await Promise.allSettled([loadMenuCatalog(), loadForms()])
})
</script>

<style scoped>
.lowcode-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.lowcode-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.lowcode-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.lowcode-menu-search {
  margin-bottom: 8px;
  flex-shrink: 0;
}

.lowcode-legend {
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

.legend-dot.dot-list {
  background: var(--el-color-primary);
}

.legend-dot.dot-form {
  background: var(--el-color-success);
}

.lowcode-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.lowcode-tree {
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

.node-badges {
  display: inline-flex;
  gap: 4px;
  flex-shrink: 0;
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

.lowcode-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.lowcode-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.lowcode-scope-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  flex-shrink: 0;
  margin-bottom: 8px;
}

.lowcode-scope-title {
  font-size: 14px;
  font-weight: 600;
}

.lowcode-scope-actions {
  margin-left: auto;
  display: inline-flex;
  gap: 8px;
}

.lowcode-detail-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
  padding-bottom: 8px;
}

.lowcode-card {
  margin-top: 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  overflow: hidden;
}

.lowcode-card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  background: var(--el-fill-color-light);
  border-bottom: 1px solid var(--el-border-color-lighter);
  flex-wrap: wrap;
}

.lowcode-card-head .t {
  font-size: 13px;
  font-weight: 600;
}

.lowcode-card-head .sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  min-width: 0;
}

.lowcode-card-head .ops {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.lowcode-card-body {
  padding: 12px 14px;
}

.lowcode-card-empty {
  padding: 8px 0;
}

.lowcode-summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 8px 18px;
}

.summary-item {
  display: flex;
  gap: 8px;
  font-size: 12px;
  align-items: baseline;
  min-width: 0;
}

.summary-item .k {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
  width: 72px;
  text-align: right;
}

.summary-item .v {
  min-width: 0;
  word-break: break-all;
}

.lowcode-resource-code {
  color: var(--el-color-primary);
  font-size: 12px;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.lowcode-split-cards {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.lowcode-split-cards .lowcode-card {
  margin-top: 0;
}

@media (max-width: 1280px) {
  .lowcode-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }

  .lowcode-split-cards {
    grid-template-columns: 1fr;
  }
}
</style>
