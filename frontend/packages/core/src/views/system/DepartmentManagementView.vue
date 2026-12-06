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
            ref="orgTreeRef"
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
        <div class="table-toolbar">
          <el-button
            v-if="permissions.canWriteInstitution"
            type="primary"
            :icon="Plus"
            :disabled="!selectedInstitutionId"
            @click="openCreate()"
            >新增顶级部门</el-button
          >
          <template v-if="permissions.canWriteInstitution">
            <el-tooltip content="先在表格里选中一行" placement="top" :disabled="!!currentRow">
              <span>
                <el-button :disabled="!currentRow" @click="openCreate(currentRow ?? undefined)"
                  >新增下级</el-button
                >
              </span>
            </el-tooltip>
            <el-tooltip content="先在表格里选中一行" placement="top" :disabled="!!currentRow">
              <span>
                <el-button :disabled="!currentRow" @click="openEdit">编辑</el-button>
              </span>
            </el-tooltip>
            <el-tooltip content="先在表格里选中一行" placement="top" :disabled="!!currentRow">
              <span>
                <el-button type="danger" plain :disabled="!currentRow" @click="remove"
                  >删除</el-button
                >
              </span>
            </el-tooltip>
          </template>
          <el-button @click="helpVisible = true">帮助</el-button>
          <el-button :icon="Refresh" circle :loading="loading" @click="loadTree" />
        </div>

        <el-alert
          v-if="!selectedInstitutionId"
          title="请在左侧组织树里选择一个组织，再维护它的部门"
          type="info"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <el-alert
          v-if="error"
          :title="error"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="tree"
            row-key="id"
            border
            default-expand-all
            :tree-props="{ children: 'children' }"
            highlight-current-row
            :current-row-key="currentRowId || undefined"
            v-loading="loading"
            :height="height"
            :empty-text="selectedInstitutionId ? '暂无部门' : '请选择左侧组织'"
            @current-change="handleCurrentChange"
          >
            <el-table-column
              prop="deptName"
              label="部门名称"
              min-width="220"
              show-overflow-tooltip
              fixed="left"
            />
            <el-table-column label="所属组织" width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ orgLabel(row.institutionId) }}</template>
            </el-table-column>
            <el-table-column prop="deptCode" label="部门编码" width="160" />
            <el-table-column prop="deptLevel" label="层级" width="80" />
            <el-table-column prop="sortNo" label="排序" width="80" />
            <el-table-column label="负责人" width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ leaderLabel(row.leaderUserId) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">{{ statusLabel(row.status) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
          </el-table>
        </TableFillBox>
      </article>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增部门' : '编辑部门'"
      width="720px"
      destroy-on-close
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
        <div class="system-form-grid">
          <el-form-item label="所属组织" prop="institutionId">
            <el-select
              v-model="form.institutionId"
              filterable
              clearable
              placeholder="选择所属组织"
              style="width: 100%"
              @change="handleInstitutionChange"
            >
              <el-option
                v-for="org in orgOptions"
                :key="org.id"
                :label="orgLabel(org.id)"
                :value="org.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="上级部门">
            <el-tree-select
              v-model="form.parentId"
              :data="parentOptions"
              node-key="id"
              check-strictly
              default-expand-all
              :props="{ label: 'deptName', children: 'children' }"
              placeholder="不选则为顶级部门"
              clearable
            />
          </el-form-item>
          <el-form-item label="部门名称" prop="deptName">
            <el-input v-model="form.deptName" maxlength="128" placeholder="请输入部门名称" />
          </el-form-item>
          <el-form-item label="部门编码">
            <el-input
              v-model="form.deptCode"
              :disabled="dialogMode === 'edit'"
              maxlength="64"
              placeholder="如 JWB、ZSB"
            />
          </el-form-item>
          <el-form-item label="负责人">
            <el-select
              v-model="form.leaderUserId"
              filterable
              clearable
              placeholder="选择负责人（可空）"
              style="width: 100%"
            >
              <el-option
                v-for="user in userOptions"
                :key="user.id"
                :label="user.displayName || user.username"
                :value="user.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number
              v-model="form.sortNo"
              :min="0"
              :max="99999"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="备注" class="department-form-span">
            <el-input
              v-model="form.remark"
              type="textarea"
              :rows="3"
              maxlength="500"
              placeholder="补充部门说明"
            />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <PageHelpDialog v-model="helpVisible" title="部门管理说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Plus, Refresh } from '@element-plus/icons-vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import {
  createDepartment,
  deleteDepartment,
  fetchDepartmentTree,
  fetchInstitutionOptions,
  fetchInstitutionTree,
  updateDepartment,
  type DepartmentTreeNode,
  type InstitutionOption,
  type InstitutionTreeNode,
} from '@cornerstone/core/api/tenant'
import { fetchSystemUserPage, type SystemUserSummary } from '@cornerstone/core/api/system'
import { useSystemPermissions } from './shared'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'

const permissions = useSystemPermissions()
const institutionStore = useInstitutionStore()

const orgTree = ref<InstitutionTreeNode[]>([])
const orgTreeLoading = ref(false)
const orgTreeHint = ref('暂无组织')
const orgTreeRef = ref<{ setCurrentKey?: (key: string) => void } | null>(null)
const selectedInstitutionId = ref<string | null>(null)
/** 组织下拉选项：与数据源 organizations 同一接口，登录即可取 */
const orgOptions = ref<InstitutionOption[]>([])

const tree = ref<DepartmentTreeNode[]>([])
const loading = ref(false)
const error = ref('')
const users = ref<SystemUserSummary[]>([])
/** 弹窗里按「所属组织」加载的负责人候选；换组织时跟着换，不与表格的负责人字典混用 */
const dialogUsers = ref<SystemUserSummary[]>([])
/** 弹窗里的上级部门候选：编辑别的组织时不能拿当前左侧树的部门当候选 */
const dialogDeptTree = ref<DepartmentTreeNode[]>([])
/** 表格当前行：新增下级/编辑/删除都作用在它身上，操作不再散进表格操作列 */
const currentRowId = ref<string | null>(null)

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref<string | null>(null)
const submitting = ref(false)
const formError = ref('')
const formRef = ref<FormInstance>()

const form = reactive({
  institutionId: null as string | null,
  deptName: '',
  deptCode: '',
  parentId: null as string | null,
  leaderUserId: null as string | null,
  sortNo: 0,
  status: 'active',
  remark: '',
})

const rules: FormRules = {
  institutionId: [{ required: true, message: '请选择所属组织', trigger: 'change' }],
  deptName: [{ required: true, message: '请输入部门名称', trigger: 'blur' }],
  deptCode: [{ required: true, message: '请输入部门编码', trigger: 'blur' }],
}

const statusOptions = [
  { value: 'active', label: '启用' },
  { value: 'disabled', label: '停用' },
]

const helpVisible = ref(false)
const helpSections = [
  {
    title: '左侧组织树',
    text: '部门属于组织，部门树按组织隔离：一个部门只属于一个组织，下级部门不能跨组织。先在左侧组织树选中要维护的组织，右侧列出该组织的部门。',
  },
  {
    title: '所属组织',
    text: '新增/编辑弹窗里可以直接选「所属组织」。换组织只允许没有下级部门、也没有用户挂在该部门下的空部门；换组织后上级部门与负责人会清空，需要按新组织重新选择。',
  },
  {
    title: '和校区的关系',
    text: '部门是企业内部科室，校区是教学地点，两者互不替代。现有业务仍按机构/校区收口；部门留给后续单据使用。',
  },
  {
    title: '删除限制',
    text: '存在下级部门或部门下还有用户时不能删除，先把下级和用户移走。',
  },
]

const userOptions = computed(() => dialogUsers.value)

/** 组织 id → 展示名：优先用下拉选项，左侧树补齐（两者都取自登录账号可见范围） */
const orgLabelMap = computed(() => {
  const map = new Map<string, string>()
  for (const org of orgOptions.value) {
    map.set(String(org.id), org.orgName || org.orgCode || `组织 #${org.id}`)
  }
  for (const node of flattenOrgTree(orgTree.value)) {
    const key = String(node.id)
    if (!map.has(key)) {
      map.set(key, node.orgName || node.orgCode || `组织 #${node.id}`)
    }
  }
  return map
})

function flattenOrgTree(nodes: InstitutionTreeNode[]): InstitutionTreeNode[] {
  const result: InstitutionTreeNode[] = []
  for (const node of nodes) {
    result.push(node)
    if (node.children?.length) {
      result.push(...flattenOrgTree(node.children))
    }
  }
  return result
}

/** id 在种子里是小数字、生产是雪花字符串，统一按字符串比较，避免 1 与 '1' 对不上 */
function sameId(left?: string | number | null, right?: string | number | null) {
  return String(left ?? '') === String(right ?? '')
}

function orgLabel(id?: string | number | null) {
  if (id === null || id === undefined || id === '') {
    return '-'
  }
  return orgLabelMap.value.get(String(id)) || `组织 #${id}`
}

const leaderMap = computed(() => {
  const map = new Map<string, string>()
  for (const user of users.value) {
    map.set(user.id, user.displayName || user.username)
  }
  return map
})

/** 编辑时不能把部门挂到自己或自己的下级下面，这里把整棵子树从候选里剪掉 */
const parentOptions = computed(() => {
  if (dialogMode.value !== 'edit' || !editingId.value) {
    return dialogDeptTree.value
  }
  return pruneTree(dialogDeptTree.value, editingId.value)
})

function pruneTree(nodes: DepartmentTreeNode[], id: string): DepartmentTreeNode[] {
  return nodes
    .filter((node) => node.id !== id)
    .map((node) => ({
      ...node,
      children: node.children ? pruneTree(node.children, id) : [],
    }))
}

function findOrgNode(nodes: InstitutionTreeNode[], id: string): InstitutionTreeNode | null {
  for (const node of nodes) {
    if (node.id === id) {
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
  return nodes.length ? nodes[0].id : null
}

/** 按 id 在部门树里找回当前行对象；刷新后对象会换新，所以只存 id */
function findDeptNode(nodes: DepartmentTreeNode[], id: string | null): DepartmentTreeNode | null {
  if (!id) {
    return null
  }
  for (const node of nodes) {
    if (node.id === id) {
      return node
    }
    const found = node.children ? findDeptNode(node.children, id) : null
    if (found) {
      return found
    }
  }
  return null
}

const currentRow = computed(() => findDeptNode(tree.value, currentRowId.value))

function handleCurrentChange(row: DepartmentTreeNode | null) {
  currentRowId.value = row?.id ?? null
}

function leaderLabel(userId?: string | null) {
  if (!userId) {
    return '-'
  }
  return leaderMap.value.get(userId) || `用户 #${userId}`
}

function statusLabel(value?: string | null) {
  return statusOptions.find((item) => item.value === value)?.label || value || '-'
}

async function loadOrgTree() {
  orgTreeLoading.value = true
  orgTreeHint.value = '暂无组织'
  try {
    orgTree.value = await fetchInstitutionTree()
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

async function loadOrgOptions() {
  try {
    orgOptions.value = await fetchInstitutionOptions()
  } catch {
    // 组织下拉是辅助数据，取不到就留空，不阻断左侧树与部门表
    orgOptions.value = []
  }
}

function selectInstitution(id: string | null) {
  if (!id) {
    return
  }
  selectedInstitutionId.value = id
  // 换组织就是换一张部门表，原来选中的部门不再属于当前视图
  currentRowId.value = null
  orgTreeRef.value?.setCurrentKey?.(id)
  loadTree()
  loadUsers()
}

function handleOrgClick(data: InstitutionTreeNode) {
  if (data.id === selectedInstitutionId.value) {
    return
  }
  selectInstitution(data.id)
}

async function loadUsers() {
  const institutionId = selectedInstitutionId.value || undefined
  if (!institutionId) {
    users.value = []
    return
  }
  try {
    const page = await fetchSystemUserPage({ page: 1, pageSize: 200, institutionId })
    users.value = page.records || []
  } catch {
    // 负责人下拉加载失败不影响部门树本身，静默降级
    users.value = []
  }
}

/** 弹窗里的上级部门候选：与表单当前选中的组织保持一致 */
async function loadDialogDeptTree(institutionId: string | null | undefined) {
  if (!institutionId) {
    dialogDeptTree.value = []
    return
  }
  if (sameId(institutionId, selectedInstitutionId.value)) {
    dialogDeptTree.value = tree.value
    return
  }
  try {
    dialogDeptTree.value = await fetchDepartmentTree(institutionId)
  } catch {
    dialogDeptTree.value = []
  }
}

/** 弹窗里的负责人候选：跟着表单里的所属组织走 */
async function loadDialogUsers(institutionId: string | null | undefined) {
  if (!institutionId) {
    dialogUsers.value = []
    return
  }
  try {
    const page = await fetchSystemUserPage({ page: 1, pageSize: 200, institutionId })
    dialogUsers.value = page.records || []
  } catch {
    dialogUsers.value = []
  }
}

async function prepareDialogOptions() {
  await Promise.all([loadDialogDeptTree(form.institutionId), loadDialogUsers(form.institutionId)])
}

async function handleInstitutionChange() {
  // 换组织后原来的上级部门与负责人都不再属于新组织，清空让操作员重选
  form.parentId = null
  form.leaderUserId = null
  await prepareDialogOptions()
}

async function loadTree() {
  error.value = ''
  if (!selectedInstitutionId.value) {
    // 没有选中组织时不请求：后端不传机构会跨机构返回，页面分不清部门属于谁
    tree.value = []
    currentRowId.value = null
    return
  }
  loading.value = true
  try {
    tree.value = await fetchDepartmentTree(selectedInstitutionId.value)
    // 选中的部门在刷新后可能已被删掉或移走，清掉悬空选中
    if (currentRowId.value && !findDeptNode(tree.value, currentRowId.value)) {
      currentRowId.value = null
    }
  } catch (exception) {
    error.value = toMessage(exception, '部门树加载失败')
  } finally {
    loading.value = false
  }
}

function resetForm() {
  Object.assign(form, {
    institutionId: selectedInstitutionId.value,
    deptName: '',
    deptCode: '',
    parentId: null,
    leaderUserId: null,
    sortNo: 0,
    status: 'active',
    remark: '',
  })
  formError.value = ''
}

function openCreate(parent?: DepartmentTreeNode) {
  if (!selectedInstitutionId.value) {
    ElMessage.warning('请先在左侧选择组织')
    return
  }
  dialogMode.value = 'create'
  editingId.value = null
  resetForm()
  if (parent) {
    form.institutionId = parent.institutionId || selectedInstitutionId.value
    form.parentId = parent.id
  }
  dialogVisible.value = true
  void prepareDialogOptions()
}

function openEdit() {
  const row = currentRow.value
  if (!row) {
    return
  }
  dialogMode.value = 'edit'
  editingId.value = row.id
  formError.value = ''
  Object.assign(form, {
    institutionId: row.institutionId || selectedInstitutionId.value,
    deptName: row.deptName || '',
    deptCode: row.deptCode || '',
    parentId: row.parentId || null,
    leaderUserId: row.leaderUserId || null,
    sortNo: row.sortNo ?? 0,
    status: row.status || 'active',
    remark: row.remark || '',
  })
  dialogVisible.value = true
  void prepareDialogOptions()
}

async function submit() {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  submitting.value = true
  formError.value = ''
  const targetInstitutionId = form.institutionId
  try {
    if (dialogMode.value === 'create') {
      await createDepartment({
        institutionId: targetInstitutionId,
        parentId: form.parentId,
        deptCode: form.deptCode.trim(),
        deptName: form.deptName.trim(),
        leaderUserId: form.leaderUserId,
        sortNo: form.sortNo,
        status: form.status,
        remark: form.remark || undefined,
      })
      ElMessage.success('部门已创建')
    } else if (editingId.value) {
      await updateDepartment(editingId.value, {
        institutionId: targetInstitutionId,
        deptName: form.deptName.trim(),
        parentId: form.parentId,
        leaderUserId: form.leaderUserId,
        sortNo: form.sortNo,
        status: form.status,
        remark: form.remark || undefined,
      })
      ElMessage.success('部门已保存')
    }
    dialogVisible.value = false
    if (targetInstitutionId && !sameId(targetInstitutionId, selectedInstitutionId.value)) {
      // 部门被建到/移到别的组织，左侧树跟过去，才能马上看到它
      selectInstitution(targetInstitutionId)
    } else {
      await loadTree()
    }
  } catch (exception) {
    formError.value = toMessage(exception, '保存失败')
  } finally {
    submitting.value = false
  }
}

async function remove() {
  const row = currentRow.value
  if (!row) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定删除部门「${row.deptName}」吗？存在下级部门或用户时会被拒绝。`,
      '删除部门',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteDepartment(row.id)
    ElMessage.success('部门已删除')
    currentRowId.value = null
    await loadTree()
  } catch (exception) {
    ElMessage.error(toMessage(exception, '删除失败'))
  }
}

// 顶栏机构芯片切换后，左侧树跟着选中新机构；机构列表里没有该节点时退回第一个顶级组织
watch(
  () => institutionStore.currentInstitutionId,
  async (id) => {
    if (!orgTree.value.length) {
      await loadOrgTree()
      return
    }
    const target = id && findOrgNode(orgTree.value, id) ? id : firstOrgId(orgTree.value)
    if (target && target !== selectedInstitutionId.value) {
      selectInstitution(target)
    }
  }
)

onMounted(async () => {
  await institutionStore.loadInstitutions()
  await Promise.all([loadOrgOptions(), loadOrgTree()])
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

.department-form-span {
  grid-column: 1 / -1;
}

@media (max-width: 1280px) {
  .department-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
