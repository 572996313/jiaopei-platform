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

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑表单配置' : '新增表单配置'"
      width="1200px"
      :close-on-click-modal="false"
      class="form-config-dialog"
    >
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <div class="form-config-grid">
          <el-form-item label="表单键" prop="formKey">
            <el-input
              v-model="form.formKey"
              :disabled="!!editingId"
              maxlength="80"
              placeholder="如 system-operlogs:detail，建后不可改"
            />
          </el-form-item>
          <el-form-item label="表单名称" prop="formName">
            <el-input v-model="form.formName" maxlength="80" placeholder="如 操作日志详情" />
          </el-form-item>
          <el-form-item label="分组">
            <el-input v-model="form.groupName" maxlength="64" placeholder="如 系统 / 教务" />
          </el-form-item>
          <el-form-item label="资源编码">
            <el-input v-model="form.resourceCode" maxlength="64" placeholder="跨资源表单可留空" />
          </el-form-item>
          <el-form-item label="表单模式">
            <el-select v-model="form.mode" class="full-width" @change="onModeChange">
              <el-option
                v-for="item in MODE_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="容器">
            <el-radio-group v-model="form.container">
              <el-radio value="dialog">弹窗</el-radio>
              <el-radio value="drawer">抽屉</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" class="full-width">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="排序号">
            <el-input-number v-model="form.sortNo" :min="0" :max="9999" controls-position="right" />
          </el-form-item>
          <el-form-item label="提交功能键">
            <el-select
              v-model="form.submitFeatureKeys"
              multiple
              filterable
              allow-create
              default-first-option
              class="full-width"
              placeholder="留空=不限制；选中任一功能即可见"
              :no-data-text="
                submitFeatureOptions.length
                  ? '没有匹配的功能键'
                  : '未找到所属页面的功能，可直接输入功能键'
              "
            >
              <el-option
                v-for="item in submitFeatureOptions"
                :key="item.key"
                :label="`${item.name}（${item.key}）`"
                :value="item.key"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="旧权限码">
            <el-input
              v-model="form.submitPermission"
              maxlength="128"
              placeholder="过渡兜底，改选功能键后可清空"
            />
          </el-form-item>
          <el-form-item label="备注">
            <el-input
              v-model="form.remark"
              maxlength="500"
              placeholder="说明这张表单用在哪个页面/动作"
            />
          </el-form-item>
        </div>

        <el-form-item label="表单配置" prop="configJson">
          <FormConfigDesigner
            ref="designerRef"
            :key="editorKey"
            v-model="form.configJson"
            :mode="form.mode"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <FormConfigPreview
      v-if="previewRow"
      v-model="previewVisible"
      :config-json="previewRow.configJson"
      :mode="previewRow.mode"
      :form-name="previewRow.formName"
    />

    <el-dialog v-model="usageVisible" title="表单使用处" width="820px">
      <div v-loading="usageLoading" class="usage-dialog">
        <el-alert
          v-if="usageForm"
          :title="`表单「${usageForm.formName}」(${usageForm.formKey}) 共被 ${usageRows.length} 处列表动作引用`"
          :type="usageRows.length ? 'warning' : 'success'"
          show-icon
          :closable="false"
          class="education-alert"
        />
        <el-table v-if="usageRows.length" :data="usageRows" size="small" border>
          <el-table-column label="列表资源" min-width="150">
            <template #default="{ row }">
              {{ row.resourceName || row.resourceCode || '-' }}
              <div class="muted">{{ row.resourceCode }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="menuCode" label="菜单编码" min-width="130" show-overflow-tooltip />
          <el-table-column label="按钮" min-width="150">
            <template #default="{ row }">
              {{ row.actionLabel || '-' }}
              <div class="muted">{{ row.action }}</div>
            </template>
          </el-table-column>
          <el-table-column label="位置" width="80">
            <template #default="{ row }">{{
              row.position === 'toolbar' ? '工具栏' : '行内'
            }}</template>
          </el-table-column>
          <el-table-column label="列表状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.listStatus === 'active' ? 'success' : 'info'" size="small">
                {{ row.listStatus === 'active' ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else description="没有列表动作引用这张表单，可以安全删除" :image-size="72" />
        <p class="muted usage-note">
          删除会被引用守卫拒绝。如果只是想让页面暂时不用它，请先「停用」；
          确认无人使用后，再到「列表配置」里删除对应按钮，之后即可删除表单。
        </p>
      </div>
      <template #footer>
        <el-button @click="usageVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="helpVisible" title="表单配置说明" width="760px">
      <div class="form-config-help">
        <p>
          <b>表单键</b>全局唯一，格式为 <code>资源:用途</code>，建后不可改；列表动作在
          <code>actions_json</code> 里用 <code>actionType=form</code> +
          <code>formKey</code> 引用它。
        </p>
        <p>
          <b>数据来源</b>：<code>dataSource.type</code> 可选
          <code>none</code>（不取数）、<code>row</code>（直接用列表行）、 <code>api</code>（按
          <code>api</code> + <code>path</code> 拉取，<code>map</code> 可把返回值映射成表单字段）。
        </p>
        <p>
          <b>提交</b>：<code>submit.create / update / action</code> 分别对应新增、编辑、业务动作；
          值为表达式映射，支持 <code>row.*</code>、<code>form.*</code>、<code>data.*</code>、
          <code>params.*</code>、<code>context.*</code>、<code>const:常量</code>。
        </p>
        <p>
          <b>列表弹窗</b>（mode=dialog）给列表页的新增/编辑弹窗提供字段与布局， 在「列表配置 →
          弹窗显示」里用 <code>dialog_json.formKey</code> 引用； 它不配数据源和提交接口，
          初始值与接口仍由列表页负责。弹窗表单可以在「提交字段」页签声明新增/编辑时保留哪些字段
          （<code>submit.payload</code>），不接管时沿用列表配置的旧 <code>crud_json.payload</code>。
        </p>
        <p>
          <b>只读详情</b>（mode=view）不需要 submit；字段用详情类型，
          <code>pre</code> 适合请求参数、异常信息这类长文本。
        </p>
        <p>
          <b>可视化编辑</b>：字段、数据源、初始值、提交分支都可以在页签里改；
          <code>rules/showOn/options</code> 等高级键请切到 JSON 页签，或点字段行的「高级」。
          可视化保存只改它认识的键，其余配置原样保留。
        </p>
        <p>
          <b>预览</b
          >只渲染界面，不会调用数据源或提交接口；可编辑表单的示例数据只用于查看布局与校验效果。
        </p>
        <p>
          <b>启停与删除</b>：列表里可以直接启停；停用后引用它的页面动作打不开表单。
          删除前会扫描所有列表配置的
          <code>actions_json</code>，仍被引用时拒绝删除，「使用处」里能看到具体按钮。
        </p>
        <p class="muted">
          接口路径只允许站内相对路径（以 <code>/</code> 开头），不允许外链、<code>..</code>
          或反斜杠。 目标接口自身仍会校验登录、权限与租户范围，表单配置只决定界面怎么展示与调用。
        </p>
      </div>
      <template #footer>
        <el-button @click="helpVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import DisabledActionTip from '@cornerstone/core/components/DisabledActionTip.vue'
import FormConfigDesigner from '@cornerstone/core/components/FormConfigDesigner/FormConfigDesigner.vue'
import FormConfigPreview from '@cornerstone/core/components/FormConfigDesigner/FormConfigPreview.vue'
import { templateForMode } from '@cornerstone/core/components/FormConfigDesigner/types'
import {
  createFormConfig,
  deleteFormConfig,
  fetchFeaturePages,
  fetchFormConfigMenuOptions,
  fetchFormConfigs,
  fetchFormConfigUsages,
  fetchListConfigOptions,
  updateFormConfig,
  updateFormConfigStatus,
} from '@cornerstone/core/api/system'
import type {
  FeaturePage,
  FormConfigContainer,
  FormConfigMode,
  FormConfigPayload,
  FormConfigSummary,
  FormConfigUsage,
  ListConfigOption,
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

const MODE_OPTIONS: Array<{ value: FormConfigMode; label: string }> = [
  { value: 'view', label: '只读详情' },
  { value: 'create', label: '新增' },
  { value: 'edit', label: '编辑' },
  { value: 'action', label: '业务动作' },
  { value: 'dialog', label: '列表弹窗' },
]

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

/**
 * 左树节点。key 用 menu:<menuCode> 与 @@all/@@unlinked 前缀；
 * 同一个菜单下可以挂多张表单，节点只需要一个键。
 */
interface FormConfigMenuNode {
  key: string
  name: string
  menuCode?: string
  nodeType?: 'catalog' | 'menu'
  configCount: number
  synthetic?: boolean
  children?: FormConfigMenuNode[]
}

const menuCatalog = ref<SystemMenuTreeNode[]>([])
const menuCatalogLoading = ref(false)
const menuCatalogFailed = ref(false)
const menuFilterText = ref('')
const selectedMenuCode = ref('@@all')
const menuTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

/** 菜单编码 → 该菜单下的表单数（只统计挂了菜单的表单） */
const configCountByMenuCode = computed(() => {
  const counts = new Map<string, number>()
  for (const row of records.value) {
    const code = row.menuCode?.trim()
    if (code) {
      counts.set(code, (counts.get(code) ?? 0) + 1)
    }
  }
  return counts
})

/** 菜单编码 → 菜单名，表格「所属菜单」列与左树共用 */
const menuLabelByCode = computed(() => {
  const labels = new Map<string, string>()
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      labels.set(node.menuCode, node.menuName)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return labels
})

/** 后台页面节点总数：左树头部徽标 */
const menuPageCount = computed(() => {
  let count = 0
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'menu') {
        count += 1
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return count
})

/**
 * 默认展开的节点键。菜单目录是异步加载的，default-expand-all 只在初始挂载时生效，
 * 数据晚到就只剩折叠状态；用响应式的 default-expanded-keys 才能在加载后自动展开。
 */
const expandedMenuKeys = computed(() => {
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      keys.push(`menu:${node.menuCode}`)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return keys
})

/** 未挂菜单（或挂到已删除菜单）的表单：单独成一类，保证任何表单都不会在树里消失 */
const unlinkedConfigs = computed(() =>
  records.value.filter((row) => {
    const code = row.menuCode?.trim()
    return !code || !menuLabelByCode.value.has(code)
  })
)

/** 目录节点选择时展开到其下所有页面：返回 menuCode → 后代页面编码 */
const descendantCodesByMenu = computed(() => {
  const map = new Map<string, string[]>()
  const walk = (node: SystemMenuTreeNode): string[] => {
    const codes: string[] = []
    if (node.menuType === 'menu') {
      codes.push(node.menuCode)
    }
    for (const child of node.children ?? []) {
      codes.push(...walk(child))
    }
    map.set(node.menuCode, codes)
    return codes
  }
  for (const node of menuCatalog.value) {
    walk(node)
  }
  return map
})

const menuTreeData = computed<FormConfigMenuNode[]>(() => {
  const build = (nodes: SystemMenuTreeNode[]): FormConfigMenuNode[] =>
    nodes.map((node) => {
      const children = node.children?.length ? build(node.children) : undefined
      const own =
        node.menuType === 'menu' ? (configCountByMenuCode.value.get(node.menuCode) ?? 0) : 0
      const childCount = children?.reduce((sum, child) => sum + child.configCount, 0) ?? 0
      return {
        key: `menu:${node.menuCode}`,
        name: node.menuName,
        menuCode: node.menuCode,
        nodeType: node.menuType === 'menu' ? 'menu' : 'catalog',
        configCount: own + childCount,
        children,
      }
    })
  return [
    {
      key: '@@all',
      name: '全部表单',
      configCount: records.value.length,
      synthetic: true,
    },
    ...build(menuCatalog.value),
    {
      key: '@@unlinked',
      name: '未关联资源的表单',
      configCount: unlinkedConfigs.value.length,
      synthetic: true,
    },
  ]
})

const selectedMenuNode = computed<FormConfigMenuNode | null>(() => {
  const find = (nodes: FormConfigMenuNode[]): FormConfigMenuNode | null => {
    for (const node of nodes) {
      if (node.key === selectedMenuCode.value) {
        return node
      }
      const hit = node.children ? find(node.children) : null
      if (hit) {
        return hit
      }
    }
    return null
  }
  return find(menuTreeData.value)
})

/** 左树选中的节点下的表单；「全部」直接返回整张列表 */
const scopedRecords = computed(() => {
  const key = selectedMenuCode.value
  if (key === '@@all') {
    return records.value
  }
  if (key === '@@unlinked') {
    return unlinkedConfigs.value
  }
  const menuCode = selectedMenuNode.value?.menuCode
  const codes = menuCode ? descendantCodesByMenu.value.get(menuCode) : undefined
  if (!codes?.length) {
    return []
  }
  const matched = new Set(codes)
  return records.value.filter((row) => {
    const code = row.menuCode?.trim()
    return code ? matched.has(code) : false
  })
})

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

function filterMenuNode(value: string, data: FormConfigMenuNode) {
  // 合成节点（全部/未关联）始终保留，避免筛选后看不到全局入口
  return !value || Boolean(data.synthetic) || data.name.includes(value)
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

const dialogVisible = ref(false)
const saving = ref(false)
const formError = ref('')
const editingId = ref<string | null>(null)
const editingVersion = ref(0)
const formRef = ref<FormInstance | null>(null)
const designerRef = ref<InstanceType<typeof FormConfigDesigner> | null>(null)
/** 每次打开新增/编辑都换 key，让可视化编辑器按最新 configJson 重建草稿 */
const editorKey = ref(0)
const helpVisible = ref(false)
const statusLoading = reactive<Record<string, boolean>>({})

const previewVisible = ref(false)
const previewRow = ref<FormConfigSummary | null>(null)

const usageVisible = ref(false)
const usageLoading = ref(false)
const usageRows = ref<FormConfigUsage[]>([])
const usageForm = ref<{ formKey: string; formName: string } | null>(null)

interface FormState {
  formKey: string
  formName: string
  groupName: string
  resourceCode: string
  mode: FormConfigMode
  container: FormConfigContainer
  configJson: string
  submitPermission: string
  submitFeatureKeys: string[]
  status: string
  sortNo: number
  remark: string
}

const form = reactive<FormState>(emptyForm('edit'))

/** 提交按钮功能键可选项：按表单所属资源反查页面，再取该页启用功能；找不到页面时给全量兜底 */
const featurePages = ref<FeaturePage[]>([])
const listConfigOptions = ref<ListConfigOption[]>([])

async function loadSubmitFeatureOptions() {
  try {
    const [pages, options] = await Promise.all([fetchFeaturePages(), fetchListConfigOptions()])
    featurePages.value = pages
    listConfigOptions.value = options
  } catch {
    featurePages.value = []
    listConfigOptions.value = []
  }
}

const submitFeatureOptions = computed(() => {
  const resourceCode = form.resourceCode.trim()
  const menuCode = resourceCode
    ? listConfigOptions.value.find((item) => item.resourceCode === resourceCode)?.menuCode
    : null
  const page = menuCode ? featurePages.value.find((item) => item.menuCode === menuCode) : null
  const source = page
    ? page.features.map((feature) => ({ ...feature, pageName: page.menuName }))
    : featurePages.value.flatMap((item) =>
        item.features.map((feature) => ({ ...feature, pageName: item.menuName }))
      )
  const seen = new Set<string>()
  return source
    .filter((feature) => feature.status === 'active' && feature.featureKey)
    .filter((feature) => (seen.has(feature.featureKey) ? false : seen.add(feature.featureKey)))
    .map((feature) => ({
      key: feature.featureKey,
      name: page ? feature.featureName : `${feature.pageName}·${feature.featureName}`,
    }))
})

function splitFeatureKeys(raw?: string | null): string[] {
  return (raw || '')
    .split(',')
    .map((key) => key.trim())
    .filter(Boolean)
}

function emptyForm(mode: FormConfigMode): FormState {
  return {
    formKey: '',
    formName: '',
    groupName: '',
    resourceCode: '',
    mode,
    container: 'dialog',
    configJson: templateForMode(mode),
    submitPermission: '',
    submitFeatureKeys: [],
    status: 'active',
    sortNo: 0,
    remark: '',
  }
}

const rules: FormRules = {
  formKey: [
    { required: true, message: '表单键不能为空', trigger: 'blur' },
    {
      pattern: /^[a-z0-9][a-z0-9-]*:[a-z0-9][a-z0-9-]*$/,
      message: '格式为 资源:用途，仅小写字母、数字和中划线',
      trigger: 'blur',
    },
  ],
  formName: [{ required: true, message: '表单名称不能为空', trigger: 'blur' }],
  configJson: [
    { required: true, message: '表单配置不能为空', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        try {
          const parsed = JSON.parse(value)
          if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
            throw new Error('必须是 JSON 对象')
          }
          if (!Array.isArray(parsed.fields) || parsed.fields.length === 0) {
            throw new Error('缺少非空的 fields 数组')
          }
          callback()
        } catch (error) {
          callback(new Error(error instanceof Error ? error.message : 'JSON 格式不正确'))
        }
      },
      trigger: 'blur',
    },
  ],
}

const modeMap = new Map(MODE_OPTIONS.map((item) => [item.value, item.label]))

function modeLabel(mode: string) {
  return modeMap.get(mode as FormConfigMode) ?? mode
}

function modeTagType(mode: string): 'info' | 'warning' | 'primary' {
  if (mode === 'view') {
    return 'info'
  }
  if (mode === 'action') {
    return 'warning'
  }
  return 'primary'
}

function fieldCount(row: FormConfigSummary) {
  try {
    const parsed = JSON.parse(row.configJson)
    return Array.isArray(parsed?.fields) ? parsed.fields.length : 0
  } catch {
    return 0
  }
}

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
  Object.assign(form, emptyForm('edit'))
  editingId.value = null
  editingVersion.value = 0
  formError.value = ''
  editorKey.value += 1
  dialogVisible.value = true
}

/** 切换模式时，若 JSON 还是未改动的示例，就同步换成新模式对应的模板 */
function onModeChange(mode: FormConfigMode) {
  const current = form.configJson.trim()
  const isUntouched =
    !current || MODE_OPTIONS.some((item) => templateForMode(item.value).trim() === current)
  if (isUntouched) {
    form.configJson = templateForMode(mode)
  }
}

function openEdit(row: FormConfigSummary) {
  Object.assign(form, {
    formKey: row.formKey,
    formName: row.formName,
    groupName: row.groupName ?? '',
    resourceCode: row.resourceCode ?? '',
    mode: row.mode,
    container: row.container,
    configJson: row.configJson,
    submitPermission: row.submitPermission ?? '',
    submitFeatureKeys: splitFeatureKeys(row.submitFeatureKeys),
    status: row.status,
    sortNo: row.sortNo ?? 0,
    remark: row.remark ?? '',
  })
  editingId.value = row.id
  editingVersion.value = row.version ?? 0
  formError.value = ''
  editorKey.value += 1
  dialogVisible.value = true
}

/** 复制到新增弹窗：表单键给一个建议值，仍要求用户确认后再保存 */
function openCopy(row: FormConfigSummary) {
  Object.assign(form, {
    formKey: suggestCopyKey(row.formKey),
    formName: `${row.formName}（副本）`,
    groupName: row.groupName ?? '',
    resourceCode: row.resourceCode ?? '',
    mode: row.mode,
    container: row.container,
    configJson: row.configJson,
    submitPermission: row.submitPermission ?? '',
    submitFeatureKeys: splitFeatureKeys(row.submitFeatureKeys),
    status: row.status,
    sortNo: row.sortNo ?? 0,
    remark: row.remark ?? '',
  })
  editingId.value = null
  editingVersion.value = 0
  formError.value = ''
  editorKey.value += 1
  dialogVisible.value = true
}

function suggestCopyKey(formKey: string): string {
  const suffix = '-copy'
  const base = formKey.slice(0, Math.max(0, 80 - suffix.length))
  return `${base}${suffix}`
}

function handleRowCommand(command: string, row: FormConfigSummary) {
  if (command === 'copy') {
    openCopy(row)
  } else if (command === 'usages') {
    void openUsages(row)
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

async function openUsages(row: FormConfigSummary) {
  usageForm.value = { formKey: row.formKey, formName: row.formName }
  usageRows.value = []
  usageVisible.value = true
  usageLoading.value = true
  try {
    usageRows.value = await fetchFormConfigUsages(row.id)
  } catch (error) {
    ElMessage.error(toMessage(error, '使用处加载失败'))
  } finally {
    usageLoading.value = false
  }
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

async function save() {
  formError.value = ''
  // JSON 页签里尚未生效的文本先并回草稿，再做本地协议校验
  const committed = designerRef.value?.commit() ?? true
  if (!committed) {
    formError.value = 'JSON 页签内容不是合法 JSON，请先修正'
    return
  }
  const configError = designerRef.value?.validateDraft() ?? null
  if (configError) {
    formError.value = configError
    return
  }
  if (!formRef.value) {
    return
  }
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  const payload: FormConfigPayload = {
    formKey: form.formKey.trim(),
    formName: form.formName.trim(),
    groupName: form.groupName.trim() || null,
    resourceCode: form.resourceCode.trim() || null,
    mode: form.mode,
    container: form.container,
    configJson: form.configJson,
    submitPermission: form.submitPermission.trim() || null,
    submitFeatureKeys: form.submitFeatureKeys.join(',') || null,
    status: form.status,
    sortNo: form.sortNo,
    remark: form.remark.trim() || null,
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateFormConfig(editingId.value, { ...payload, version: editingVersion.value })
    } else {
      await createFormConfig(payload)
    }
    formConfigStore.invalidate(payload.formKey)
    ElMessage.success(editingId.value ? '表单配置已更新' : '表单配置已创建')
    dialogVisible.value = false
    await load()
  } catch (error) {
    formError.value = toMessage(error, '保存失败')
  } finally {
    saving.value = false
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
      void openUsages(row)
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
  void loadSubmitFeatureOptions()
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

.form-config-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 18px;
}

.full-width {
  width: 100%;
}

.json-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-bottom: 6px;
}

.json-hint {
  margin-left: auto;
  max-width: 62%;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.json-editor :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.form-config-help p {
  margin: 0 0 10px;
  line-height: 1.7;
}

.form-config-help code {
  padding: 1px 4px;
  border-radius: 3px;
  background: var(--subtle-bg);
  font-size: 12px;
}

.usage-dialog {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 140px;
}

.usage-note {
  margin: 0;
  line-height: 1.6;
}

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
