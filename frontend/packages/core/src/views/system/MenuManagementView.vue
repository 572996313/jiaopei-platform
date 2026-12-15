<template>
  <section class="education-page">
    <div class="menu-mgmt-layout">
      <!--
        左树只列目录与页面：按钮是维护量的大头，挂在页面下按需查看，
        避免一进页面几百个节点全部铺开。右侧只渲染当前范围。
      -->
      <aside class="panel-card menu-mgmt-tree-panel">
        <div class="menu-mgmt-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuTreeLoading" size="small" type="info" effect="plain">
            {{ menuStats.pages }} 页 / {{ menuStats.buttons }} 按钮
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
                  {{
                    data.nodeType === 'menu' ? `${data.buttonCount} 按钮` : `${data.pageCount} 页`
                  }}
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
              >{{ scopeNodeCount }} 个节点{{ selectedScopeHint }}</span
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
            <el-button :icon="Refresh" circle :loading="menuTreeLoading" @click="loadMenuTree" />
          </div>

          <TableFillBox v-slot="{ height }">
            <el-table
              :data="scopedMenus"
              border
              row-key="id"
              highlight-current-row
              :tree-props="{ children: 'children' }"
              :expand-row-keys="expandedTableRowKeys"
              v-loading="menuTreeLoading"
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
                    <span>{{ permissionOptionLabel(row.permissionCode || '') }}</span>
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
        </template>
      </article>
    </div>

    <el-dialog
      v-model="menuDialogVisible"
      :title="menuDialogMode === 'create' ? '新增菜单节点' : '编辑菜单节点'"
      width="620px"
    >
      <el-alert
        v-if="menuFormError"
        :title="menuFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-form
        ref="menuFormRef"
        :model="menuForm"
        :rules="menuRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <div class="system-form-grid">
          <el-form-item label="父节点">
            <el-tree-select
              v-model="menuForm.parentId"
              :data="menuTree"
              node-key="id"
              check-strictly
              default-expand-all
              :props="{ label: 'menuName', children: 'children' }"
              placeholder="不选则为顶级节点"
              clearable
            />
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="menuForm.menuType">
              <el-option
                v-for="item in menuTypeOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="编码" prop="menuCode">
            <el-input
              v-model="menuForm.menuCode"
              :disabled="menuDialogMode === 'edit'"
              placeholder="如 system_users_manage"
            />
          </el-form-item>
          <el-form-item label="名称" prop="menuName">
            <el-input v-model="menuForm.menuName" placeholder="按钮节点请填写中文权限名" />
          </el-form-item>
          <el-form-item label="权限码" prop="permissionCode">
            <el-select
              v-model="menuForm.permissionCode"
              filterable
              allow-create
              default-first-option
              clearable
              :placeholder="
                menuForm.menuType === 'button'
                  ? '按钮节点必填:本操作的写码,如 system:menu:manage'
                  : menuForm.menuType === 'menu'
                    ? '页面节点填进入本页所需的读取码;接口只需登录的页面留空'
                    : '目录节点不挂权限码'
              "
            >
              <el-option
                v-for="item in permissionOptions"
                :key="item.value"
                :label="`${item.label}(${item.value})`"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="menuForm.sortNo" :min="0" :max="9999" />
          </el-form-item>
          <el-form-item label="路径">
            <el-input
              v-model="menuForm.path"
              :disabled="menuForm.menuType === 'button'"
              placeholder="如 /system/users"
            />
          </el-form-item>
          <el-form-item label="前端组件">
            <el-radio-group
              v-model="componentMode"
              :disabled="menuForm.menuType === 'button'"
              @change="onComponentModeChange"
            >
              <el-radio-button value="custom">自定义组件</el-radio-button>
              <el-radio-button value="configurable">低代码配置</el-radio-button>
            </el-radio-group>
            <el-input
              v-if="componentMode === 'custom'"
              v-model="menuForm.component"
              :disabled="menuForm.menuType === 'button'"
              placeholder="如 system/users（按原方式由代码静态路由承载）"
              style="width: 100%; margin-top: 8px"
            />
            <el-select
              v-else
              v-model="menuForm.component"
              :disabled="menuForm.menuType === 'button'"
              filterable
              clearable
              placeholder="选择已登记的前端组件模板"
              style="width: 100%; margin-top: 8px"
              @change="onComponentChange"
            >
              <el-option
                v-for="item in componentOptions"
                :key="item.key"
                :label="item.label"
                :value="item.key"
              >
                <span class="menu-component-option">
                  <span>{{ item.label }}</span>
                  <span class="menu-component-option-desc">{{ item.description }}</span>
                </span>
              </el-option>
            </el-select>
            <div
              v-if="componentHint"
              class="menu-component-hint"
              :class="{ 'is-warning': componentMode === 'configurable' && pathHasStaticRoute }"
            >
              {{ componentHint }}
            </div>
          </el-form-item>
          <el-form-item
            v-for="prop in componentPropDefinitions"
            :key="prop.name"
            :label="prop.label"
            :required="prop.required"
          >
            <el-select
              v-if="prop.source === 'list-config'"
              v-model="menuForm.props[prop.name]"
              filterable
              clearable
              allow-create
              default-first-option
              :loading="listConfigOptionsLoading"
              :placeholder="prop.placeholder || '选择列表配置'"
              style="width: 100%"
              @focus="ensureListConfigOptions"
            >
              <el-option
                v-for="item in listConfigOptions"
                :key="item.resourceCode"
                :label="`${item.resourceCode}（${item.resourceName}）`"
                :value="item.resourceCode"
              />
            </el-select>
            <el-input
              v-else
              v-model="menuForm.props[prop.name]"
              :placeholder="prop.placeholder || `填写 ${prop.label}`"
            />
            <div class="menu-component-hint">
              保存后由页面组件作为参数接收；参数键由前端组件注册表定义，后端只校验 JSON 格式。
            </div>
          </el-form-item>
          <el-form-item label="图标">
            <el-select
              v-model="menuForm.icon"
              filterable
              clearable
              placeholder="选择图标,用于侧边栏展示"
              style="width: 100%"
            >
              <el-option
                v-for="item in menuIconOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              >
                <span class="menu-icon-option">
                  <el-icon v-if="resolveMenuIcon(item.value)"
                    ><component :is="resolveMenuIcon(item.value)"
                  /></el-icon>
                  <span>{{ item.label }}</span>
                </span>
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="menuForm.status">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="侧边栏可见">
            <el-switch v-model="menuForm.visible" />
          </el-form-item>
        </div>

        <el-form-item label="备注">
          <el-input
            v-model="menuForm.remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            placeholder="补充节点用途说明"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="menuDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="menuSubmitting" @click="submitMenu">
          {{ menuDialogMode === 'create' ? '创建节点' : '保存编辑' }}
        </el-button>
      </template>
    </el-dialog>

    <PageHelpDialog v-model="helpVisible" title="菜单与权限码说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  createSystemMenu,
  deleteSystemMenu,
  fetchListConfigOptions,
  fetchSystemMenusTree,
  updateSystemMenu,
} from '@cornerstone/core/api/system'
import type { ListConfigOption, SystemMenuTreeNode } from '@cornerstone/core/api/system'
import {
  findPageComponentDefinition,
  listPageComponentOptions,
} from '@cornerstone/core/router/page-components'
import {
  MENU_ICON_OPTIONS,
  normalizeMenuIconKey,
  resolveMenuIcon,
} from '@cornerstone/core/constants/menuIcons'
import {
  ensurePermissionOptionsLoaded,
  permissionOptionLabel,
  usePermissionOptionList,
} from '@cornerstone/core/stores/permissionOptions'
import {
  defaultStatusValue,
  ensureStatusDictLoaded,
  menuTypeLabel,
  statusLabel,
  statusTagType,
  toMessage,
  trimToUndefined,
  useStatusLabelMap,
  useStatusOptions,
  useSystemPermissions,
} from './shared'

const auth = useAuthStore()
const permissions = useSystemPermissions()
const statusOptions = useStatusOptions()
const statusLabelMap = useStatusLabelMap()

const permissionOptions = usePermissionOptionList()

const menuTreeLoading = ref(false)

/** 页面帮助：把原常驻说明收进弹窗，用户用熟后不必每天看 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '权限码怎么分',
    text: '权限码按节点性质分配：页面节点挂进入本页所需的读取码，按钮节点只挂写操作码，目录节点不挂码。',
  },
  {
    title: '怎么授权',
    text: '在角色管理的「分配菜单」里勾选页面即可读、勾选按钮即可写。',
  },
]
const menuSectionError = ref('')
const menuTree = ref<SystemMenuTreeNode[]>([])

/* ---------------- 左树筛选范围 ---------------- */

interface MenuScopeNode {
  key: string
  name: string
  menuId?: string
  nodeType?: 'catalog' | 'menu'
  /** 后代页面数（不含自身），目录节点显示 */
  pageCount: number
  /** 后代按钮数，页面节点显示 */
  buttonCount: number
  synthetic?: boolean
  children?: MenuScopeNode[]
}

const ALL_SCOPE_KEY = '@@all'

const menuFilterText = ref('')
const selectedScopeKey = ref(ALL_SCOPE_KEY)
const menuScopeTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

const menuDialogVisible = ref(false)
const menuDialogMode = ref<'create' | 'edit'>('create')
const menuSubmitting = ref(false)
const menuFormError = ref('')
const selectedMenuNode = ref<SystemMenuTreeNode | null>(null)

const menuFormRef = ref<FormInstance | null>(null)

const menuTypeOptions = [
  { value: 'catalog', label: '目录' },
  { value: 'menu', label: '菜单' },
  { value: 'button', label: '按钮' },
]

const menuIconOptions = MENU_ICON_OPTIONS

const menuForm = reactive({
  parentId: '' as string | null,
  menuCode: '',
  menuName: '',
  menuType: 'menu',
  path: '',
  component: '',
  /** 前端组件参数（如通用列表页的 resourceCode），提交时序列化为 propsJson */
  props: {} as Record<string, string>,
  permissionCode: '',
  icon: '',
  sortNo: 0,
  visible: true,
  status: 'active',
  remark: '',
})

/* ---------------- 菜单驱动路由：前端组件与参数 ---------------- */

const router = useRouter()

/**
 * 前端组件两种维护方式：
 * - custom：保持原先的自定义写法，组件路径原样保存，页面由代码静态路由承载；
 * - configurable：选注册表里的低代码模板并填写参数，由 MenuDrivenPage 渲染。
 * 不强制所有页面都用低代码。
 */
const componentMode = ref<'custom' | 'configurable'>('custom')

function inferComponentMode(component?: string | null): 'custom' | 'configurable' {
  return findPageComponentDefinition(component) ? 'configurable' : 'custom'
}

/** 切换维护方式时清掉不属于新方式的值，避免把注册键当路径、或把路径当注册键保存 */
function onComponentModeChange() {
  if (componentMode.value === 'configurable') {
    if (menuForm.component && !findPageComponentDefinition(menuForm.component)) {
      menuForm.component = ''
    }
    void ensureListConfigOptions()
  } else if (findPageComponentDefinition(menuForm.component)) {
    menuForm.component = ''
  }
  menuForm.props = {}
}

const componentOptions = computed(() => {
  const registered = listPageComponentOptions()
  const current = menuForm.component?.trim()
  // 历史值（如 system/users）不在注册表里时保留回显，避免编辑时看起来被清空
  if (current && !registered.some((item) => item.key === current)) {
    return [
      {
        key: current,
        label: `当前值（未注册）：${current}`,
        description: '历史组件路径或已下线的注册键，需重新选择',
      },
      ...registered,
    ]
  }
  return registered
})

const selectedComponentDefinition = computed(() => findPageComponentDefinition(menuForm.component))

const componentPropDefinitions = computed(() =>
  menuForm.menuType === 'menu' && componentMode.value === 'configurable'
    ? (selectedComponentDefinition.value?.props ?? [])
    : []
)

/** 有静态路由的路径以代码路由为准：组件设置要等该页迁移后再生效 */
const staticRoutePaths = new Set(
  router
    .getRoutes()
    .filter((record) => record.name !== 'menu-page' && !record.path.includes(':'))
    .map((record) => record.path)
)

function normalizeMenuPath(path: string) {
  const trimmed = path.trim()
  return trimmed.length > 1 ? trimmed.replace(/\/+$/, '') : trimmed
}

const pathHasStaticRoute = computed(() => {
  if (menuForm.menuType !== 'menu') {
    return false
  }
  const path = normalizeMenuPath(menuForm.path || '')
  return Boolean(path) && staticRoutePaths.has(path)
})

const componentHint = computed(() => {
  if (menuForm.menuType !== 'menu') {
    return ''
  }
  if (componentMode.value === 'custom') {
    if (pathHasStaticRoute.value) {
      return '该路径由代码静态路由承载，自定义组件按原方式使用，无需低代码配置。'
    }
    if (menuForm.component?.trim()) {
      return '自定义组件只作为标识保存；该路径还没有静态路由，需要开发者在路由文件中登记后页面才能访问。'
    }
    return '留空表示该页面由代码静态路由承载；零代码页面请切到「低代码配置」。'
  }
  if (pathHasStaticRoute.value) {
    return '该路径目前由代码静态路由承载，低代码配置要等该页迁移为菜单驱动后才生效。'
  }
  if (!menuForm.component?.trim()) {
    return '请选择前端组件模板；选「通用配置化列表页」后还要绑定列表配置。'
  }
  if (!selectedComponentDefinition.value) {
    return '该组件键未在前端注册表中登记，页面会显示「组件未注册」，请重新选择。'
  }
  return selectedComponentDefinition.value.description
})

const listConfigOptions = ref<ListConfigOption[]>([])
const listConfigOptionsLoading = ref(false)
const listConfigOptionsLoaded = ref(false)

/** 列表配置下拉登录即可读，失败不阻断保存，仍可手输资源编码 */
async function ensureListConfigOptions() {
  if (listConfigOptionsLoaded.value || listConfigOptionsLoading.value) {
    return
  }
  listConfigOptionsLoading.value = true
  try {
    listConfigOptions.value = await fetchListConfigOptions()
    listConfigOptionsLoaded.value = true
  } catch {
    listConfigOptions.value = []
  } finally {
    listConfigOptionsLoading.value = false
  }
}

/** 切换组件时清空旧参数，避免把上一个模板的键带过去 */
function onComponentChange() {
  menuForm.props = {}
}

function parsePropsJson(raw?: string | null): Record<string, string> {
  if (!raw?.trim()) {
    return {}
  }
  try {
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return {}
    }
    const result: Record<string, string> = {}
    for (const [key, value] of Object.entries(parsed)) {
      result[key] = value == null ? '' : String(value)
    }
    return result
  } catch {
    return {}
  }
}

const menuRules: FormRules = {
  // 编码只在新建时填写，编辑态输入框禁用且必带回显值，统一规则即可通过
  menuCode: [{ required: true, whitespace: true, message: '请填写菜单编码', trigger: 'blur' }],
  menuName: [{ required: true, whitespace: true, message: '请填写菜单名称', trigger: 'blur' }],
  // 跨字段联动：只有按钮节点必须绑定权限码，依赖 menuType 在下方 watch 里重校验
  permissionCode: [
    {
      // 可清空的 el-select 清空后值是 undefined，先归一成字符串再判空
      validator: (_rule, value: string | undefined, callback) => {
        const text = typeof value === 'string' ? value : ''
        if (menuForm.menuType === 'button' && !text.trim()) {
          callback(new Error('按钮节点必须绑定权限码'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
}

/** 全站页面/按钮数量：左树头部徽标 */
const menuStats = computed(() => {
  let pages = 0
  let buttons = 0
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'menu') {
        pages += 1
      } else if (node.menuType === 'button') {
        buttons += 1
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuTree.value)
  return { pages, buttons }
})

/** 统计一个节点下的页面与按钮数量（左树行尾的提示） */
function countDescendants(node: SystemMenuTreeNode) {
  let pages = 0
  let buttons = 0
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const item of nodes) {
      if (item.menuType === 'menu') {
        pages += 1
      } else if (item.menuType === 'button') {
        buttons += 1
      }
      if (item.children?.length) {
        walk(item.children)
      }
    }
  }
  walk(node.children ?? [])
  return { pages, buttons }
}

/** 左树数据：只保留目录与页面，按钮数量挂在页面行尾 */
const menuScopeTree = computed<MenuScopeNode[]>(() => {
  const build = (nodes: SystemMenuTreeNode[]): MenuScopeNode[] =>
    nodes
      .filter((node) => node.menuType !== 'button')
      .map((node) => {
        const counts = countDescendants(node)
        return {
          key: `menu:${node.id}`,
          name: node.menuName,
          menuId: node.id,
          nodeType: node.menuType === 'menu' ? 'menu' : 'catalog',
          pageCount: counts.pages,
          buttonCount: counts.buttons,
          children: node.children?.length ? build(node.children) : undefined,
        }
      })

  return [
    {
      key: ALL_SCOPE_KEY,
      name: '全部菜单',
      pageCount: menuStats.value.pages,
      buttonCount: menuStats.value.buttons,
      synthetic: true,
    },
    ...build(menuTree.value),
  ]
})

/** 菜单树异步加载，default-expand-all 只在挂载时生效，用响应式展开键才能在数据晚到时展开 */
const expandedScopeKeys = computed(() => {
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'button') {
        continue
      }
      keys.push(`menu:${node.id}`)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuTree.value)
  return keys
})

function findScopeNode(nodes: MenuScopeNode[], key: string): MenuScopeNode | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node
    }
    const hit = node.children ? findScopeNode(node.children, key) : null
    if (hit) {
      return hit
    }
  }
  return null
}

function findMenuNodeById(nodes: SystemMenuTreeNode[], id: string): SystemMenuTreeNode | null {
  for (const node of nodes) {
    if (node.id === id) {
      return node
    }
    const hit = node.children ? findMenuNodeById(node.children, id) : null
    if (hit) {
      return hit
    }
  }
  return null
}

const selectedScopeNode = computed(() => findScopeNode(menuScopeTree.value, selectedScopeKey.value))

/** 右侧数据：选“全部”给整棵树，选目录/页面只给该节点自身+后代（含按钮） */
const scopedMenus = computed<SystemMenuTreeNode[]>(() => {
  if (selectedScopeKey.value === ALL_SCOPE_KEY) {
    return menuTree.value
  }
  const menuId = selectedScopeNode.value?.menuId
  if (!menuId) {
    return menuTree.value
  }
  const node = findMenuNodeById(menuTree.value, menuId)
  return node ? [node] : menuTree.value
})

function countTreeNodes(nodes: SystemMenuTreeNode[]): number {
  let count = 0
  for (const node of nodes) {
    count += 1
    if (node.children?.length) {
      count += countTreeNodes(node.children)
    }
  }
  return count
}

const scopeNodeCount = computed(() => countTreeNodes(scopedMenus.value))

/**
 * 选了目录/页面就把整个范围展开（范围本身很小）；
 * 看“全部菜单”时保持折叠，避免一屏铺满几百行。
 */
const expandedTableRowKeys = computed(() => {
  if (selectedScopeKey.value === ALL_SCOPE_KEY) {
    return []
  }
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.children?.length) {
        keys.push(node.id)
        walk(node.children)
      }
    }
  }
  walk(scopedMenus.value)
  return keys
})

const selectedScopeTitle = computed(() =>
  selectedScopeKey.value === ALL_SCOPE_KEY ? '全部菜单' : (selectedScopeNode.value?.name ?? '菜单')
)

const selectedScopeHint = computed(() => {
  if (selectedScopeKey.value === ALL_SCOPE_KEY) {
    return '，按目录或页面缩小范围请点左侧节点'
  }
  if (selectedScopeNode.value?.nodeType === 'menu') {
    return '，含该页面下的按钮'
  }
  return ''
})

const scopeEmptyText = computed(() =>
  selectedScopeNode.value?.nodeType === 'menu' ? '该页面暂无按钮节点' : '该目录下暂无节点'
)

function filterScopeNode(value: string, data: MenuScopeNode) {
  // 合成节点（全部菜单）始终保留，避免筛选后没有回到全局的入口
  return !value || Boolean(data.synthetic) || data.name.includes(value)
}

function handleScopeClick(data: MenuScopeNode) {
  selectedScopeKey.value = data.key
}

/** 选中节点被删除时退回父节点；父节点也不在了就回“全部菜单” */
function fallbackScopeKey(parentId?: string | null) {
  if (parentId && findScopeNode(menuScopeTree.value, `menu:${parentId}`)) {
    return `menu:${parentId}`
  }
  return ALL_SCOPE_KEY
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
  menuDialogMode.value = 'create'
  selectedMenuNode.value = null
  // 左树选中目录/页面时预填父节点：页面下新增的几乎都是按钮，类型一并给出默认值
  const parentScope = selectedScopeKey.value === ALL_SCOPE_KEY ? null : selectedScopeNode.value
  menuForm.parentId = parentScope?.menuId ?? ''
  menuForm.menuCode = ''
  menuForm.menuName = ''
  menuForm.menuType = parentScope?.nodeType === 'menu' ? 'button' : 'menu'
  menuForm.path = ''
  menuForm.component = ''
  menuForm.props = {}
  // 默认走自定义，保持原有习惯；要用低代码模板时用户自己切换
  componentMode.value = 'custom'
  menuForm.permissionCode = ''
  menuForm.icon = ''
  menuForm.sortNo = 0
  menuForm.visible = true
  menuForm.status = defaultStatusValue(statusOptions.value)
  menuForm.remark = ''
  menuFormError.value = ''
  menuDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => menuFormRef.value?.clearValidate())
}

function openEditMenuDialog(node: SystemMenuTreeNode) {
  menuDialogMode.value = 'edit'
  selectedMenuNode.value = node
  menuForm.parentId = node.parentId || ''
  menuForm.menuCode = node.menuCode
  menuForm.menuName = node.menuName
  menuForm.menuType = node.menuType
  menuForm.path = node.path || ''
  menuForm.component = node.component || ''
  menuForm.props = parsePropsJson(node.propsJson)
  // 历史行按组件值判断：注册键回显低代码模式，其余（含原先的自定义路径）保持自定义
  componentMode.value = inferComponentMode(node.component)
  if (componentMode.value === 'configurable') {
    void ensureListConfigOptions()
  }
  menuForm.permissionCode = node.permissionCode || ''
  menuForm.icon = normalizeMenuIconKey(node.icon) || ''
  menuForm.sortNo = node.sortNo ?? 0
  menuForm.visible = node.visible !== false
  menuForm.status = node.status || 'active'
  menuForm.remark = node.remark || ''
  menuFormError.value = ''
  menuDialogVisible.value = true
  void nextTick(() => menuFormRef.value?.clearValidate())
}

async function loadMenuTree() {
  menuTreeLoading.value = true
  menuSectionError.value = ''
  try {
    menuTree.value = await fetchSystemMenusTree()
    await syncScopeCurrentKey()
  } catch (error) {
    menuTree.value = []
    menuSectionError.value = toMessage(error, '菜单树加载失败')
  } finally {
    menuTreeLoading.value = false
  }
}

/** 增删改后重拉；fallbackKey 用于“当前选中节点被删”时退回父节点 */
async function reloadMenuTree(fallbackKey?: string) {
  menuTree.value = await fetchSystemMenusTree()
  if (fallbackKey) {
    selectedScopeKey.value = fallbackKey
  }
  await syncScopeCurrentKey()
}

async function submitMenu() {
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await menuFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }

  // 组件参数是动态字段，el-form 的静态 rules 覆盖不到，这里按注册表补必填校验
  const missingProps = componentPropDefinitions.value.filter(
    (prop) => prop.required && !menuForm.props[prop.name]?.trim()
  )
  if (missingProps.length) {
    menuFormError.value = `请填写组件参数：${missingProps.map((prop) => prop.label).join('、')}`
    return
  }

  // 只有低代码模式提交组件参数；自定义模式保持原先只存组件路径的行为，顺带清掉历史参数
  const propsJson =
    componentMode.value === 'configurable' && Object.keys(menuForm.props).length > 0
      ? JSON.stringify(menuForm.props)
      : undefined

  menuSubmitting.value = true
  menuFormError.value = ''
  try {
    if (menuDialogMode.value === 'create') {
      await createSystemMenu({
        parentId: menuForm.parentId || null,
        menuCode: menuForm.menuCode.trim(),
        menuName: menuForm.menuName.trim(),
        menuType: menuForm.menuType,
        path: trimToUndefined(menuForm.path),
        component: trimToUndefined(menuForm.component),
        propsJson,
        permissionCode: trimToUndefined(menuForm.permissionCode),
        icon: trimToUndefined(menuForm.icon),
        sortNo: menuForm.sortNo ?? 0,
        visible: menuForm.visible,
        status: menuForm.status,
        remark: trimToUndefined(menuForm.remark),
      })
      ElMessage.success('菜单已创建')
    } else if (selectedMenuNode.value) {
      await updateSystemMenu(selectedMenuNode.value.id, {
        parentId: menuForm.parentId || null,
        menuName: menuForm.menuName.trim(),
        menuType: menuForm.menuType,
        path: trimToUndefined(menuForm.path),
        component: trimToUndefined(menuForm.component),
        propsJson,
        permissionCode: trimToUndefined(menuForm.permissionCode),
        icon: trimToUndefined(menuForm.icon),
        sortNo: menuForm.sortNo ?? 0,
        visible: menuForm.visible,
        status: menuForm.status,
        remark: trimToUndefined(menuForm.remark),
      })
      ElMessage.success('菜单已更新')
    }
    menuDialogVisible.value = false
    await reloadMenuTree()
    await auth.loadCurrentMenus()
  } catch (error) {
    menuFormError.value = toMessage(
      error,
      menuDialogMode.value === 'create' ? '创建菜单失败' : '编辑菜单失败'
    )
  } finally {
    menuSubmitting.value = false
  }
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
  const fallbackKey = wasSelected ? fallbackScopeKey(node.parentId) : undefined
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
  await Promise.allSettled([
    ensureStatusDictLoaded(),
    ensurePermissionOptionsLoaded(),
    ensureListConfigOptions(),
    loadMenuTree(),
  ])
})

watch(
  () => menuForm.menuType,
  () => {
    // 弹窗未打开时（打开弹窗前给 menuType 赋默认值）不要触发校验
    if (!menuDialogVisible.value) {
      return
    }
    // 类型在目录/菜单/按钮之间切换时，权限码那一格的必填红框要立刻跟上
    void menuFormRef.value?.validateField('permissionCode').catch(() => undefined)
  }
)
</script>

<style scoped>
/* ---------------- 前端组件选择 ---------------- */
.menu-component-option {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.menu-component-option-desc {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.menu-component-hint {
  width: 100%;
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.menu-component-hint.is-warning {
  color: var(--el-color-warning);
}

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

@media (max-width: 1280px) {
  .menu-mgmt-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
