<template>
  <el-dialog
    v-model="visible"
    :title="mode === 'create' ? '新增菜单节点' : '编辑菜单节点'"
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
            :data="parentTreeData"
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
            :disabled="mode === 'edit'"
            placeholder="如 system_users_manage"
          />
        </el-form-item>
        <el-form-item label="名称" prop="menuName">
          <el-input v-model="menuForm.menuName" placeholder="如 学员档案" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="menuForm.sortNo" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="路径">
          <el-input v-model="menuForm.path" placeholder="如 /system/users" />
        </el-form-item>
        <el-form-item label="前端组件">
          <el-radio-group v-model="componentMode" @change="onComponentModeChange">
            <el-radio-button value="custom">自定义组件</el-radio-button>
            <el-radio-button value="configurable">低代码配置</el-radio-button>
          </el-radio-group>
          <el-input
            v-if="componentMode === 'custom'"
            v-model="menuForm.component"
            placeholder="如 system/users（按原方式由代码静态路由承载）"
            style="width: 100%; margin-top: 8px"
          />
          <el-select
            v-else
            v-model="menuForm.component"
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
              v-for="item in listConfigOptionsFor(prop)"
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
          <div v-if="prop.fullListOnly" class="menu-component-hint">
            左树必须全量取数：这里只列出已关闭分页（paged=false）的配置，选了分页配置页面会拒绝加载。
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
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="menuSubmitting" @click="submitMenu">
        {{ mode === 'create' ? '创建节点' : '保存编辑' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useRouter } from 'vue-router'
import {
  createSystemMenu,
  fetchListConfigOptions,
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
  defaultStatusValue,
  toMessage,
  trimToUndefined,
  useStatusOptions,
} from '@cornerstone/core/views/system/shared'
import { buildParentTreeData } from './menuScopeTree'

/**
 * 菜单节点编辑弹窗：基础信息 + 前端组件维护（自定义路径 / 低代码模板两种方式）。
 *
 * <p>从 MenuManagementView.vue 拆出，由父级用 v-if 控制挂载。新建时的默认父节点
 * 由左树当前选中范围换算后经 presetParentId 传入；保存成功只发 saved，
 * 菜单树与侧边栏刷新由父级完成。</p>
 */

const props = defineProps<{
  mode: 'create' | 'edit'
  /** 编辑时的菜单节点原文；新建传 null。只在挂载时读一次 */
  sourceNode: SystemMenuTreeNode | null
  /** 新建时的默认父节点（左树选中范围换算），编辑时忽略 */
  presetParentId: string
  /** 整棵菜单树，用于父节点候选（只剩目录） */
  menuTree: SystemMenuTreeNode[]
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'saved'): void
}>()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})

const statusOptions = useStatusOptions()

const source = props.mode === 'edit' ? props.sourceNode : null

const menuFormError = ref('')
const menuSubmitting = ref(false)
const menuFormRef = ref<FormInstance | null>(null)

const menuTypeOptions = [
  { value: 'catalog', label: '目录' },
  { value: 'menu', label: '菜单（页面）' },
]

const menuIconOptions = MENU_ICON_OPTIONS

const menuForm = reactive({
  parentId: source ? (source.parentId || '') : (props.presetParentId || ''),
  menuCode: source?.menuCode ?? '',
  menuName: source?.menuName ?? '',
  menuType: source?.menuType ?? 'menu',
  path: source?.path ?? '',
  component: source?.component ?? '',
  /** 前端组件参数（如通用列表页的 resourceCode），提交时序列化为 propsJson */
  props: source ? parsePropsJson(source.propsJson) : ({} as Record<string, string>),
  permissionCode: source?.permissionCode ?? '',
  icon: source ? (normalizeMenuIconKey(source.icon) || '') : '',
  sortNo: source?.sortNo ?? 0,
  visible: source ? source.visible !== false : true,
  status: source?.status || defaultStatusValue(statusOptions.value),
  remark: source?.remark ?? '',
})

/* ---------------- 菜单驱动路由：前端组件与参数 ---------------- */

const router = useRouter()

/**
 * 前端组件两种维护方式：
 * - custom：保持原先的自定义写法，组件路径原样保存，页面由代码静态路由承载；
 * - configurable：选注册表里的低代码模板并填写参数，由 MenuDrivenPage 渲染。
 * 不强制所有页面都用低代码。
 */
const componentMode = ref<'custom' | 'configurable'>(
  source ? inferComponentMode(source.component) : 'custom'
)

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

/**
 * 按参数声明过滤下拉项：fullListOnly（左树这类必须全量取数的参数）
 * 只列显式 paged=false 的配置，把「选了分页配置」的组合在选的时候就排除掉；
 * 历史值不在过滤结果里时 el-select 会回显裸编码，维护者看到自然会改绑。
 */
function listConfigOptionsFor(prop: { source?: string; fullListOnly?: boolean }) {
  if (prop.source !== 'list-config') {
    return []
  }
  if (prop.fullListOnly) {
    return listConfigOptions.value.filter((item) => item.paged === false)
  }
  return listConfigOptions.value
}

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

// 历史行按组件值判断：注册键回显低代码模式，其余（含原先的自定义路径）保持自定义
if (componentMode.value === 'configurable') {
  void ensureListConfigOptions()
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
}

/** 父节点候选只剩目录：菜单树只有「分组 → 页面」两层，页面下不再允许挂节点 */
const parentTreeData = computed<SystemMenuTreeNode[]>(() => buildParentTreeData(props.menuTree))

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
    if (props.mode === 'create') {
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
    } else if (source) {
      await updateSystemMenu(source.id, {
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
    visible.value = false
    emit('saved')
  } catch (error) {
    menuFormError.value = toMessage(
      error,
      props.mode === 'create' ? '创建菜单失败' : '编辑菜单失败'
    )
  } finally {
    menuSubmitting.value = false
  }
}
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
</style>
