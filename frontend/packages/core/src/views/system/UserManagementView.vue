<template>
  <section class="education-page user-page">
    <!--
      页面级帮助只解释「两个页签 + 左树」这层跨页签的知识。
      页签内的列说明由各自列表配置的 page_json.description 承担：
      小程序账号那份自带说明（会自动长出「帮助」按钮），后台账号那份没有，
      所以本按钮只在「后台账号」页签出现，避免同一页签里出现两个帮助入口。
    -->
    <div v-if="activeTab === 'backend'" class="table-toolbar user-page-toolbar">
      <el-button @click="helpVisible = true">帮助</el-button>
    </div>

    <div class="department-layout" :class="{ 'is-single': activeTab !== 'backend' }">
      <!-- 左树只服务「后台账号」：小程序账号按注册来源收窄，与组织/部门无关 -->
      <aside v-if="activeTab === 'backend'" class="panel-card department-tree-panel">
        <div class="department-tree-head">
          <span class="panel-title">组织 / 部门</span>
          <el-tag v-if="treeData.length" size="small" type="info" effect="plain">
            {{ treeData.length }} 个顶级
          </el-tag>
        </div>
        <div class="department-tree-scroll">
          <el-tree
            v-if="treeData.length"
            ref="orgTreeRef"
            class="department-org-tree"
            :data="treeData"
            node-key="key"
            :props="{ label: 'label', children: 'children' }"
            default-expand-all
            highlight-current
            :expand-on-click-node="false"
            :current-node-key="selectedKey || undefined"
            @node-click="handleNodeClick"
          >
            <template #default="{ data }">
              <span class="department-org-node" :title="data.label">
                {{ data.label }}
              </span>
            </template>
          </el-tree>
          <div v-else class="department-tree-empty">
            {{ treeLoading ? '组织与部门加载中…' : treeHint }}
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel department-main">
        <el-tabs v-model="activeTab" class="user-tabs">
          <el-tab-pane label="后台账号" name="backend">
            <ConfigurableCrudPage
              ref="backendCrudRef"
              resource-code="system-users"
              bare
              :list-context="listRenderContext"
              :form-context="userFormContext"
              :on-field-change="userFieldHooks"
              :crud="backendCrud"
            />
          </el-tab-pane>
          <!-- 小程序账号首屏通常不看，懒挂载省一次配置与取数 -->
          <el-tab-pane label="小程序账号" name="miniapp" :lazy="true">
            <ConfigurableCrudPage
              ref="miniappCrudRef"
              resource-code="system-users-miniapp"
              bare
              :form-context="miniappFormContext"
              :crud="miniappCrud"
            />
          </el-tab-pane>
        </el-tabs>
      </article>
    </div>

    <!-- 批量导入账号向导(整批建号,与单个新增分开) -->
    <UserAccountImportDialog v-model="importDialogVisible" @imported="backendCrudRef?.reload()" />

    <!-- 分配角色弹窗(业务专属,宿主实现) -->
    <el-dialog v-model="roleAssignDialogVisible" title="分配角色" width="520px">
      <div class="education-dialog-context">
        <div><strong>账号:</strong>{{ assignRoleUser?.username || '-' }}</div>
        <div><strong>显示名称:</strong>{{ assignRoleUser?.displayName || '-' }}</div>
      </div>

      <el-alert
        v-if="roleAssignError"
        :title="roleAssignError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-checkbox-group v-model="selectedRoleIds" class="system-role-checks">
        <el-checkbox v-for="item in roles" :key="item.id" :label="item.id">
          {{ item.roleName }}({{ item.roleCode }})
        </el-checkbox>
      </el-checkbox-group>

      <template #footer>
        <el-button @click="roleAssignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleAssignSubmitting" @click="submitRoleAssignment"
          >保存角色</el-button
        >
      </template>
    </el-dialog>

    <PageHelpDialog v-model="helpVisible" title="用户管理说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import {
  createSystemUser,
  deregisterSystemUser,
  fetchSystemRoles,
  resetSystemUserPassword,
  updateSystemUser,
  updateSystemUserRoles,
} from '@cornerstone/core/api/system'
import type { SystemRoleSummary, SystemUserSummary } from '@cornerstone/core/api/system'
import { fetchDepartmentTree, fetchInstitutionTree } from '@cornerstone/core/api/tenant'
import type {
  DepartmentTreeNode,
  InstitutionSummary,
  InstitutionTreeNode,
} from '@cornerstone/core/api/tenant'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import UserAccountImportDialog from '@cornerstone/core/views/system/UserAccountImportDialog.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import type { QueryOption } from '@cornerstone/core/components/ConfigurableList/types'
import {
  ensureStatusDictLoaded,
  toMessage,
  trimToUndefined,
  useInstitutionDisplay,
  useStatusOptions,
} from './shared'

const auth = useAuthStore()
const institutionStore = useInstitutionStore()
const { institutionMap, formatInstitution } = useInstitutionDisplay()

const statusOptions = useStatusOptions()

const backendCrudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const miniappCrudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const institutions = ref<InstitutionSummary[]>([])
const roles = ref<SystemRoleSummary[]>([])
/** 当前表单机构下的部门下拉选项(机构切换时由字段钩子刷新) */
const departmentOptions = ref<QueryOption[]>([])

/** 页签:backend=后台账号(带左树), miniapp=小程序账号(按注册来源收窄) */
const activeTab = ref<'backend' | 'miniapp'>('backend')

/** 批量导入账号向导开关 */
const importDialogVisible = ref(false)

/** 分配角色弹窗状态(与新增/编辑弹窗分离,宿主独立管理) */
const roleAssignDialogVisible = ref(false)
const roleAssignSubmitting = ref(false)
const roleAssignError = ref('')
const assignRoleUser = ref<SystemUserSummary | null>(null)
const selectedRoleIds = ref<string[]>([])

/** 页面级帮助 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '两个页签的分工',
    text: '「后台账号」是能在后台登录的账号，按组织与部门维护，可新增、导入、重置密码、分配角色；「小程序账号」是微信小程序自助注册的账号，没有后台登录口令，只能改资料、启停用或注销。',
  },
  {
    title: '左侧组织与部门树',
    text: '选中组织看该组织（含下级组织）的全部账号；选中部门会连带它下面各级子部门的账号；「未分配部门」只列没有挂部门的账号。换组织/部门后列表自动回到第一页。',
  },
  {
    title: '注销的后果',
    text: '注销会删除账号、角色分配与注册凭证，不可恢复；账号绑定的教师/学员档案保留，但会解除归属，微信绑定需要重新注册。启用中的账号要先停用才能注销。',
  },
]

const listRenderContext = computed<RenderContext>(() => ({
  formatInstitution,
  institutionOptions: institutions.value.map((item) => ({
    label: item.orgName || item.shortName || item.orgCode || `机构 #${item.id}`,
    value: item.id,
  })),
}))

function syncInstitutionMaps(list: InstitutionSummary[]) {
  institutions.value = list
  for (const item of list) {
    institutionMap.set(
      item.id,
      item.orgName || item.shortName || item.orgCode || `机构 #${item.id}`
    )
  }
}

/** 表单 optionsLoader 数据源:机构 + 部门 + 状态字典 */
const userFormContext = computed<RenderContext>(() => ({
  statusOptions: statusOptions.value,
  institutionOptions: institutions.value.map((item) => ({
    label: item.orgName || item.shortName || item.orgCode || `机构 #${item.id}`,
    value: item.id,
  })),
  departmentOptions: departmentOptions.value,
}))

/** 小程序账号表单只有状态一个下拉,不需要机构/部门 */
const miniappFormContext = computed<RenderContext>(() => ({
  statusOptions: statusOptions.value,
}))

// ---------------------------------------------------------------- 左树

/** 树节点:组织与部门两套 ID 空间共用一棵树,key 必须带前缀,否则会串号 */
interface UserTreeItem {
  key: string
  label: string
  kind: 'institution' | 'department' | 'unassigned'
  institutionId: string
  departmentId?: string
  children?: UserTreeItem[]
}

const treeData = ref<UserTreeItem[]>([])
const treeLoading = ref(false)
const treeHint = ref('暂无组织')
const selectedKey = ref<string>('')
const orgTreeRef = ref<{ setCurrentKey?: (key: string) => void } | null>(null)

const selectedNode = computed<UserTreeItem | null>(() =>
  findTreeNode(treeData.value, selectedKey.value)
)

function findTreeNode(nodes: UserTreeItem[], key: string): UserTreeItem | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node
    }
    const found = node.children?.length ? findTreeNode(node.children, key) : null
    if (found) {
      return found
    }
  }
  return null
}

function toDepartmentNodes(nodes: DepartmentTreeNode[]): UserTreeItem[] {
  return nodes.map((node) => ({
    key: `dept-${node.id}`,
    label: node.deptName || node.deptCode || `部门 #${node.id}`,
    kind: 'department' as const,
    institutionId: String(node.institutionId),
    departmentId: String(node.id),
    children: node.children?.length ? toDepartmentNodes(node.children) : undefined,
  }))
}

/** 部门树是辅助数据:没有 tenant:read 会 403,静默降级成「无部门」而不是整页报错 */
async function loadDepartmentNodes(institutionId: string): Promise<UserTreeItem[]> {
  try {
    return toDepartmentNodes(await fetchDepartmentTree(institutionId))
  } catch {
    return []
  }
}

/**
 * 组织树 + 各部门子树拼成一棵可点的树。
 * 每个组织节点下依次是:下级组织 → 本组织部门 → 「未分配部门」。
 * 每次都返回全新数组:el-tree 的 setData 用引用比较,复用旧数组不会刷新。
 */
async function composeTree(nodes: InstitutionTreeNode[]): Promise<UserTreeItem[]> {
  return Promise.all(
    nodes.map(async (node) => {
      const institutionId = String(node.id)
      const [subOrgs, departments] = await Promise.all([
        node.children?.length ? composeTree(node.children) : Promise.resolve([]),
        loadDepartmentNodes(institutionId),
      ])
      return {
        key: `inst-${institutionId}`,
        label: node.orgName || node.shortName || node.orgCode || `机构 #${institutionId}`,
        kind: 'institution' as const,
        institutionId,
        children: [
          ...subOrgs,
          ...departments,
          {
            key: `unassigned-${institutionId}`,
            label: '未分配部门',
            kind: 'unassigned' as const,
            institutionId,
          },
        ],
      }
    })
  )
}

async function loadTree() {
  treeLoading.value = true
  treeHint.value = '暂无组织'
  try {
    const orgTree = await fetchInstitutionTree()
    treeData.value = await composeTree(orgTree)
  } catch {
    // 没有 tenant:read 的账号会 403；左树只是筛选辅助，降级成提示即可
    treeData.value = []
    treeHint.value = '组织树加载失败或无权限查看'
    return
  } finally {
    treeLoading.value = false
  }
  if (!treeData.value.length) {
    treeHint.value = '暂无组织'
    return
  }
  // 首次进来跟随顶栏机构;顶栏没选时落第一个顶级组织,保证列表一开始就是收窄的
  if (!selectedNode.value) {
    const target = institutionStore.currentInstitutionId
    const key =
      target && findTreeNode(treeData.value, `inst-${target}`)
        ? `inst-${target}`
        : treeData.value[0].key
    selectNode(key)
  }
}

function selectNode(key: string) {
  if (!key) {
    return
  }
  selectedKey.value = key
  orgTreeRef.value?.setCurrentKey?.(key)
  // fixedParams 不在 ConfigurableList 内部 watch,换节点必须显式重查并回第一页
  void backendCrudRef.value?.resetAndReload()
}

function handleNodeClick(data: UserTreeItem) {
  if (data.key === selectedKey.value) {
    return
  }
  selectNode(data.key)
}

/** 未选节点时的兜底机构:顶栏机构,再退回登录账号所属机构 */
const fallbackInstitutionId = computed(
  () => institutionStore.currentInstitutionId || auth.currentUser?.institutionId || ''
)

/**
 * 左树选择 → 后台账号列表的固定筛选参数(固定参数优先于查询区,不会被同名条件覆盖)。
 *
 * 树还没加载完、或账号没有 tenant:read 拿不到树时,这里仍要给出机构:
 * 否则首屏会先发一次未收窄的查询,且无树账号会一直看到全量列表。
 */
const backendFixedParams = computed<Record<string, unknown>>(() => {
  const node = selectedNode.value
  if (!node) {
    return fallbackInstitutionId.value ? { institutionId: fallbackInstitutionId.value } : {}
  }
  const params: Record<string, unknown> = { institutionId: node.institutionId }
  if (node.kind === 'department' && node.departmentId) {
    params.departmentId = node.departmentId
  } else if (node.kind === 'unassigned') {
    params.unassignedDepartment = true
  }
  return params
})

// ---------------------------------------------------------------- 表单联动

/** 部门树拍平成下拉项，用全角空格体现层级 */
function flattenDepartments(
  nodes: DepartmentTreeNode[],
  depth = 0,
  result: QueryOption[] = []
): QueryOption[] {
  for (const node of nodes) {
    result.push({ label: `${'　'.repeat(depth)}${node.deptName}`, value: node.id })
    if (node.children?.length) {
      flattenDepartments(node.children, depth + 1, result)
    }
  }
  return result
}

let departmentRequestSeq = 0

/** 按机构加载部门；机构为空时退回当前登录用户所属机构。返回本次加载是否生效 */
async function loadDepartments(institutionId?: string) {
  const target = institutionId || auth.currentUser?.institutionId || institutions.value[0]?.id
  if (!target) {
    departmentOptions.value = []
    return true
  }
  const seq = ++departmentRequestSeq
  try {
    const tree = await fetchDepartmentTree(target)
    // 快速切换机构时丢弃过期响应
    if (seq === departmentRequestSeq) {
      departmentOptions.value = flattenDepartments(tree)
      return true
    }
    return false
  } catch {
    if (seq === departmentRequestSeq) {
      departmentOptions.value = []
    }
    return false
  }
}

/** 机构变化：重载部门选项，并把不属于新机构的已选部门清掉（加载失败时保留原值） */
async function handleUserInstitutionChange(form: Record<string, any>) {
  const loaded = await loadDepartments(String(form.institutionId ?? '').trim())
  const current = String(form.departmentId ?? '')
  if (loaded && current && !departmentOptions.value.some((item) => item.value === current)) {
    form.departmentId = ''
  }
}

const userFieldHooks: Record<string, (form: Record<string, any>) => void> = {
  institutionId: (form) => void handleUserInstitutionChange(form),
}

// ---------------------------------------------------------------- 后台账号 CRUD

const backendCrud = computed<CrudPageOptions>(() => ({
  resourceName: '用户',
  fixedParams: backendFixedParams.value,
  onOpenReset: async () => {
    await nextTick()
    // 重置表单(触发 initial 重建)
    void backendCrudRef.value?.formRef?.reset()
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      const user = row as SystemUserSummary
      return {
        institutionId: user.institutionId,
        departmentId: user.departmentId || '',
        username: user.username,
        displayName: user.displayName,
        phone: user.phone || '',
        initialPassword: '',
        status: user.status || 'active',
        remark: user.remark || '',
      }
    }
    return {
      // 新建默认落在左树当前选中的组织,没有选中时才退回登录账号所属机构
      institutionId:
        selectedNode.value?.institutionId ||
        auth.currentUser?.institutionId ||
        institutions.value[0]?.id ||
        '',
      departmentId: '',
      username: '',
      displayName: '',
      phone: '',
      initialPassword: '',
      status: statusOptions.value[0]?.value || 'active',
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: String(form.institutionId ?? '').trim(),
    departmentId: trimToUndefined(form.departmentId),
    username: String(form.username ?? '').trim(),
    displayName: String(form.displayName ?? '').trim(),
    phone: trimToUndefined(form.phone),
    initialPassword: trimToUndefined(form.initialPassword),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  buildUpdatePayload: (form) => ({
    institutionId: String(form.institutionId ?? '').trim(),
    // 显式带上部门（空值即解绑），避免只改其他字段时把部门清掉
    departmentId: trimToUndefined(form.departmentId) ?? null,
    displayName: String(form.displayName ?? '').trim(),
    phone: trimToUndefined(form.phone),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  createApi: (payload) => createSystemUser(payload),
  updateApi: (id, payload) => updateSystemUser(id, payload),
  // 工具栏下拉会明确给「启用/停用」目标;行内点击不传,按当前状态翻转
  toggleStatusApi: (row, targetStatus) =>
    updateSystemUser(row.id, {
      institutionId: row.institutionId,
      // 停用/启用只翻状态，部门必须原样带回，否则会被当成解绑
      departmentId: row.departmentId ?? null,
      displayName: row.displayName,
      phone: row.phone || undefined,
      status: targetStatus || (row.status === 'active' ? 'disabled' : 'active'),
      remark: row.remark || undefined,
    }),
  extraActions: {
    'user-import': {
      handler: () => {
        importDialogVisible.value = true
      },
    },
    'user-reset-password': {
      handler: (row) => void handleResetPassword(row as SystemUserSummary),
    },
    'user-assign-roles': {
      handler: (row) => openRoleAssignDialog(row as SystemUserSummary),
    },
    'user-deregister': {
      handler: (row) =>
        void handleDeregister(row as SystemUserSummary, () => backendCrudRef.value?.reload()),
      // 注销当前登录账号等于把自己关在门外,后端同样会拒绝
      disabled: (row) =>
        String((row as SystemUserSummary | undefined)?.id ?? '') ===
        String(auth.currentUser?.userId ?? ''),
    },
  },
}))

// ---------------------------------------------------------------- 小程序账号 CRUD

/**
 * 小程序账号由微信端自助注册,没有后台口令:
 * 不提供新增/导入/重置密码/分配角色——重置密码会凭空给它发一个口令。
 * 列表接口与后台账号同一个(/system/users/page),靠 fixedParams 固定注册来源。
 */
const miniappCrud: CrudPageOptions = {
  resourceName: '小程序账号',
  fixedParams: { registerSource: 'WECHAT_MINIAPP' },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        displayName: row.displayName ?? '',
        phone: row.phone ?? '',
        status: row.status ?? 'active',
        remark: row.remark ?? '',
      }
    }
    return { displayName: '', phone: '', status: 'active', remark: '' }
  },
  // 编辑接口要求机构必填、部门按下发值整体覆盖,表单里没有这两个字段,只能从原行带回
  buildUpdatePayload: (form, row) => ({
    institutionId: String(row.institutionId ?? ''),
    departmentId: row.departmentId ?? null,
    displayName: String(form.displayName ?? '').trim(),
    phone: trimToUndefined(form.phone),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  updateApi: (id, payload) => updateSystemUser(id, payload),
  toggleStatusApi: (row, targetStatus) =>
    updateSystemUser(row.id, {
      institutionId: row.institutionId,
      departmentId: row.departmentId ?? null,
      displayName: row.displayName,
      phone: row.phone || undefined,
      status: targetStatus || (row.status === 'active' ? 'disabled' : 'active'),
      remark: row.remark || undefined,
    }),
  extraActions: {
    'miniapp-deregister': {
      handler: (row) =>
        void handleDeregister(row as SystemUserSummary, () => miniappCrudRef.value?.reload()),
    },
  },
}

// ---------------------------------------------------------------- 业务动作

/** 注销确认文案要点:不可恢复 + 会连带清掉什么 + 档案怎么处置 */
async function handleDeregister(user: SystemUserSummary, reload: () => void) {
  if (user.status === 'active') {
    ElMessage.warning('该账号仍在启用中，请先停用再注销')
    return
  }

  const name = user.displayName || user.username
  try {
    await ElMessageBox.confirm(
      `确定注销账号「${name}（${user.username}）」吗?账号、角色分配与注册凭证会被删除且不可恢复;` +
        '该账号绑定的教师/学员档案保留,但会解除归属,微信绑定需重新注册。',
      '注销确认',
      { type: 'warning', confirmButtonText: '确认注销', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await deregisterSystemUser(user.id)
    ElMessage.success('账号已注销')
    reload()
  } catch (error) {
    ElMessage.error(toMessage(error, '注销失败'))
  }
}

async function handleResetPassword(user: SystemUserSummary) {
  try {
    await ElMessageBox.confirm(
      `确定重置用户「${user.displayName || user.username}」的密码吗?重置后将生成新的初始密码,请及时告知该用户。`,
      '重置密码',
      { type: 'warning', confirmButtonText: '重置', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    const result = await resetSystemUserPassword(user.id)
    await ElMessageBox.alert(
      `初始密码:${result.initialPassword}\n登录后请尽快修改密码。`,
      '密码已重置',
      {
        confirmButtonText: '知道了',
      }
    )
    await backendCrudRef.value?.reload()
  } catch (error) {
    ElMessage.error(toMessage(error, '重置密码失败'))
  }
}

function openRoleAssignDialog(user: SystemUserSummary) {
  assignRoleUser.value = user
  selectedRoleIds.value = [...user.roleIds]
  roleAssignError.value = ''
  roleAssignDialogVisible.value = true
}

async function submitRoleAssignment() {
  if (!assignRoleUser.value) {
    return
  }

  roleAssignSubmitting.value = true
  roleAssignError.value = ''
  try {
    await updateSystemUserRoles(assignRoleUser.value.id, {
      roleIds: selectedRoleIds.value,
    })
    ElMessage.success('用户角色已更新')
    roleAssignDialogVisible.value = false
    await backendCrudRef.value?.reload()
  } catch (error) {
    roleAssignError.value = toMessage(error, '分配角色失败')
  } finally {
    roleAssignSubmitting.value = false
  }
}

// 顶栏机构芯片切换后左树跟着走;机构不在可见范围里时保持当前选择
watch(
  () => institutionStore.currentInstitutionId,
  (id) => {
    if (!id || !treeData.value.length) {
      return
    }
    const key = `inst-${id}`
    if (findTreeNode(treeData.value, key) && key !== selectedKey.value) {
      selectNode(key)
    }
  }
)

onMounted(async () => {
  // 机构清单与顶栏共用同一份 store,不再单独请求一遍
  const [roleList] = await Promise.all([
    fetchSystemRoles(),
    institutionStore.loadInstitutions().catch(() => undefined),
  ])
  syncInstitutionMaps(institutionStore.institutions)
  roles.value = roleList
  await Promise.all([
    ensureStatusDictLoaded(),
    loadDepartments(auth.currentUser?.institutionId),
    loadTree(),
  ])
})
</script>

<style scoped>
.user-page-toolbar {
  flex: none;
}

.department-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

/* 小程序账号页签没有左树，主面板独占整行 */
.department-layout.is-single {
  grid-template-columns: minmax(0, 1fr);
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

  .department-layout.is-single {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
