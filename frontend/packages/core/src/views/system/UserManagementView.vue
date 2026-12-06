<template>
  <ConfigurableCrudPage
    ref="userCrudPageRef"
    resource-code="system-users"
    :list-context="listRenderContext"
    :form-context="userFormContext"
    :on-field-change="userFieldHooks"
    :crud="userCrud"
  />

  <!-- 批量导入账号向导(整批建号,与单个新增分开) -->
  <UserAccountImportDialog v-model="importDialogVisible" @imported="userCrudPageRef?.reload()" />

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
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { computed, nextTick, onMounted, ref } from 'vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  createSystemUser,
  deregisterSystemUser,
  fetchSystemRoles,
  resetSystemUserPassword,
  updateSystemUser,
  updateSystemUserRoles,
} from '@cornerstone/core/api/system'
import type { SystemRoleSummary, SystemUserSummary } from '@cornerstone/core/api/system'
import { fetchInstitutions, fetchDepartmentTree } from '@cornerstone/core/api/tenant'
import type { DepartmentTreeNode, InstitutionSummary } from '@cornerstone/core/api/tenant'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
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
const { institutionMap, formatInstitution } = useInstitutionDisplay()

const statusOptions = useStatusOptions()

const userCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const institutions = ref<InstitutionSummary[]>([])
const roles = ref<SystemRoleSummary[]>([])
/** 当前表单机构下的部门下拉选项(机构切换时由字段钩子刷新) */
const departmentOptions = ref<QueryOption[]>([])

/** 批量导入账号向导开关 */
const importDialogVisible = ref(false)

/** 分配角色弹窗状态(与新增/编辑弹窗分离,宿主独立管理) */
const roleAssignDialogVisible = ref(false)
const roleAssignSubmitting = ref(false)
const roleAssignError = ref('')
const assignRoleUser = ref<SystemUserSummary | null>(null)
const selectedRoleIds = ref<string[]>([])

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

const userCrud: CrudPageOptions = {
  resourceName: '用户',
  onOpenReset: async () => {
    await nextTick()
    // 重置表单(触发 initial 重建)
    void userCrudPageRef.value?.formRef?.reset()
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
      institutionId: auth.currentUser?.institutionId || institutions.value[0]?.id || '',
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
      handler: (row) => void handleDeregister(row as SystemUserSummary),
      // 注销当前登录账号等于把自己关在门外,后端同样会拒绝
      disabled: (row) =>
        String((row as SystemUserSummary | undefined)?.id ?? '') ===
        String(auth.currentUser?.userId ?? ''),
    },
  },
}

/** 注销确认文案要点:不可恢复 + 会连带清掉什么 + 档案怎么处置 */
async function handleDeregister(user: SystemUserSummary) {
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
    await userCrudPageRef.value?.reload()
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
    await userCrudPageRef.value?.reload()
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
    await userCrudPageRef.value?.reload()
  } catch (error) {
    roleAssignError.value = toMessage(error, '分配角色失败')
  } finally {
    roleAssignSubmitting.value = false
  }
}

onMounted(async () => {
  const [institutionList, roleList] = await Promise.all([fetchInstitutions(), fetchSystemRoles()])
  syncInstitutionMaps(institutionList)
  roles.value = roleList
  await ensureStatusDictLoaded()
  await loadDepartments(auth.currentUser?.institutionId)
})
</script>
