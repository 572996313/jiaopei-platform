<template>
  <!--
    注册凭证：配置化列表（resource_code=system-invitations）。
    列 / 筛选 / 按钮来自 sys_list_config；创建邀请码、生成激活码是两套不同 payload 的宿主弹窗，
    停用是单向动作（不是启停切换），都走 extraActions，不硬塞进通用 create 表单。
    业务模块登记的行操作（如小程序码）经 #row-extra 注入操作列，配置按钮不受影响。
  -->
  <ConfigurableCrudPage ref="invitationCrudPageRef" resource-code="system-invitations" :crud="invitationCrud">
    <template #row-extra="{ row }">
      <component
        v-for="action in contributedInvitationActions(row.kind)"
        :is="action.component"
        :key="action.key"
        :row="row"
      />
    </template>
  </ConfigurableCrudPage>

  <!-- 创建邀请码 -->
  <el-dialog v-model="inviteDialogVisible" title="创建邀请码" width="520px">
    <el-alert
      v-if="inviteFormError"
      :title="inviteFormError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <el-form
      ref="inviteFormRef"
      :model="inviteForm"
      :rules="inviteRules"
      label-position="top"
      scroll-to-error
      @submit.prevent
    >
      <el-form-item label="机构" prop="institutionId">
        <el-select v-model="inviteForm.institutionId" filterable placeholder="选择机构">
          <el-option
            v-for="item in institutions"
            :key="item.id"
            :label="item.orgName || item.id"
            :value="item.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="注册后分配的角色" prop="roleCode">
        <el-select v-model="inviteForm.roleCode" filterable placeholder="选择角色">
          <el-option
            v-for="role in roles"
            :key="role.id"
            :label="`${role.roleName}(${role.roleCode})`"
            :value="role.roleCode"
          />
        </el-select>
      </el-form-item>
      <div class="invite-form-grid">
        <el-form-item label="可用次数(留空不限)">
          <el-input-number
            v-model="inviteForm.maxUses"
            :min="1"
            placeholder="不限"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="有效天数(留空长期)">
          <el-input-number
            v-model="inviteForm.validDays"
            :min="1"
            placeholder="长期"
            style="width: 100%"
          />
        </el-form-item>
      </div>
      <el-form-item label="备注">
        <el-input v-model="inviteForm.remark" maxlength="500" placeholder="如 秋季班家长注册" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="inviteDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="inviteSubmitting" @click="submitInvite">创建</el-button>
    </template>
  </el-dialog>

  <!-- 生成激活码 -->
  <el-dialog v-model="activationDialogVisible" title="为待激活账号生成激活码" width="520px">
    <el-alert
      v-if="activationFormError"
      :title="activationFormError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <el-form
      ref="activationFormRef"
      :model="activationForm"
      :rules="activationRules"
      label-position="top"
      scroll-to-error
      @submit.prevent
    >
      <el-form-item label="待激活账号" prop="userId">
        <el-select
          v-model="activationForm.userId"
          filterable
          placeholder="选择状态为待激活的账号"
          :loading="pendingLoading"
        >
          <el-option
            v-for="user in pendingUsers"
            :key="user.id"
            :label="`${user.displayName}(${user.username})`"
            :value="user.id"
          />
        </el-select>
      </el-form-item>
      <p class="activation-tip">
        待激活账号在「用户管理」里以状态 pending_activation 创建(如批量导入的家长账号)。
        同一账号重复申请会返回仍在有效期内的原激活码。
      </p>
    </el-form>
    <template #footer>
      <el-button @click="activationDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="activationSubmitting" @click="submitActivation">
        生成激活码
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { nextTick, onMounted, reactive, ref } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import { runSelectedRows } from '@cornerstone/core/components/ConfigurableCrudPage/actions'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import {
  createActivationCode,
  createInvite,
  disableInvitation,
} from '@cornerstone/core/api/invitation'
import { fetchSystemRoles, fetchSystemUserPage } from '@cornerstone/core/api/system'
import type { SystemRoleSummary, SystemUserSummary } from '@cornerstone/core/api/system'
import { fetchInstitutions, type InstitutionSummary } from '@cornerstone/core/api/tenant'
import { contributedInvitationActions } from '@cornerstone/core/extension/module-extensions'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'

const invitationCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const institutions = ref<InstitutionSummary[]>([])
const roles = ref<SystemRoleSummary[]>([])
const pendingUsers = ref<SystemUserSummary[]>([])
const pendingLoading = ref(false)

const inviteDialogVisible = ref(false)
const inviteSubmitting = ref(false)
const inviteFormError = ref('')
const inviteFormRef = ref<FormInstance | null>(null)
const inviteForm = reactive({
  institutionId: '',
  roleCode: '',
  maxUses: undefined as number | undefined,
  validDays: undefined as number | undefined,
  remark: '',
})

const inviteRules: FormRules = {
  institutionId: [{ required: true, message: '请选择机构', trigger: 'change' }],
  roleCode: [{ required: true, message: '请选择注册后分配的角色', trigger: 'change' }],
}

const activationDialogVisible = ref(false)
const activationSubmitting = ref(false)
const activationFormError = ref('')
const activationFormRef = ref<FormInstance | null>(null)
const activationForm = reactive({ userId: '' })

const activationRules: FormRules = {
  userId: [{ required: true, message: '请选择待激活账号', trigger: 'change' }],
}

/** 创建/停用后回到第一页重查：新凭证按创建时间倒序，停在原页会看不见 */
function reloadFromFirstPage() {
  return invitationCrudPageRef.value?.resetAndReload()
}

const invitationCrud: CrudPageOptions = {
  resourceName: '注册凭证',
  queryConditions: false,
  /** 行展示名是凭证码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) => row?.code || (row?.id ? `#${row.id}` : '该凭证'),
  /** 操作列里除了「停用」还有业务模块注入的小程序码按钮，显式给够宽度 */
  actionsWidth: 220,
  /** 停用是单向动作：只有启用中的凭证可勾选，批量停用不会把已停用记录再发一遍 */
  rowSelectable: (row) => row?.status === 'active',
  extraActions: {
    'invitation-create-invite': {
      handler: () => openInviteDialog(),
    },
    'invitation-create-activation': {
      handler: () => openActivationDialog(),
    },
    'invitation-disable': {
      // 工具栏:处理勾选行;行内:只处理当前行。确认与逐条调用统一在 disableRows 里做
      handler: (row, rows) => {
        void disableRows(row ? [row] : (rows ?? []))
      },
      // 停用是单向动作：已停用的凭证不再可点
      disabled: (row) => row?.status !== 'active',
      toolbarDisabled: (rows) => rows.length === 0,
      toolbarDisabledTip: () => '请先勾选要停用的凭证',
    },
  },
}

async function loadOptions() {
  try {
    const [institutionList, roleList] = await Promise.all([fetchInstitutions(), fetchSystemRoles()])
    institutions.value = institutionList
    roles.value = roleList
  } catch {
    // 选项加载失败不阻断列表,弹窗里再提示
  }
}

async function loadPendingUsers() {
  pendingLoading.value = true
  try {
    const result = await fetchSystemUserPage({
      status: 'pending_activation',
      page: 1,
      pageSize: 100,
    })
    pendingUsers.value = result.records
  } catch (error) {
    pendingUsers.value = []
    activationFormError.value = toMessage(error, '待激活账号加载失败')
  } finally {
    pendingLoading.value = false
  }
}

function openInviteDialog() {
  inviteDialogModeGuard()
  inviteForm.institutionId = institutions.value.length === 1 ? institutions.value[0].id : ''
  inviteForm.roleCode = ''
  // 默认给"1 次/7 天"并真正进表单:之前只写 placeholder,提交的是空值,
  // 后端按"不限/长期"落库,与界面展示的 1/7 相反。要不限/长期就清空对应输入框。
  inviteForm.maxUses = 1
  inviteForm.validDays = 7
  inviteForm.remark = ''
  inviteFormError.value = ''
  inviteDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => inviteFormRef.value?.clearValidate())
}

function inviteDialogModeGuard() {
  // 选项还没加载成功时先补一次,避免下拉空白
  if (institutions.value.length === 0) {
    void loadOptions()
  }
}

async function submitInvite() {
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await inviteFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  inviteSubmitting.value = true
  inviteFormError.value = ''
  try {
    const created = await createInvite({
      institutionId: inviteForm.institutionId,
      roleCode: inviteForm.roleCode,
      maxUses: inviteForm.maxUses,
      validDays: inviteForm.validDays,
      remark: trimToUndefined(inviteForm.remark),
    })
    inviteDialogVisible.value = false
    ElMessage.success(`邀请码已创建:${created.code}`)
    await reloadFromFirstPage()
  } catch (error) {
    inviteFormError.value = toMessage(error, '创建邀请码失败')
  } finally {
    inviteSubmitting.value = false
  }
}

function openActivationDialog() {
  activationForm.userId = ''
  activationFormError.value = ''
  activationDialogVisible.value = true
  void loadPendingUsers()
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => activationFormRef.value?.clearValidate())
}

async function submitActivation() {
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await activationFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  activationSubmitting.value = true
  activationFormError.value = ''
  try {
    const created = await createActivationCode({ userId: activationForm.userId })
    activationDialogVisible.value = false
    ElMessage.success(`激活码已生成:${created.code}`)
    await reloadFromFirstPage()
  } catch (error) {
    activationFormError.value = toMessage(error, '生成激活码失败')
  } finally {
    activationSubmitting.value = false
  }
}

async function disableRows(rows: Record<string, any>[]) {
  await runSelectedRows(
    {
      reload: () => invitationCrudPageRef.value?.reload(),
      toMessage,
      resourceName: '注册凭证',
      formatRowName: (row) => row?.code || '该凭证',
    },
    {
      rows,
      // 双保险:rowSelectable 已挡住非启用行,行内/异常数据仍在此过滤
      eligible: (row) => row?.status === 'active',
      skippedLabel: '非启用状态',
      actionWord: '停用',
      confirmTitle: '停用确认',
      run: (row) => disableInvitation(String(row.id)),
      clearSelection: () => invitationCrudPageRef.value?.clearSelection(),
    }
  )
}

onMounted(async () => {
  await loadOptions()
})
</script>

<style scoped>
.invite-form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 16px;
}

.activation-tip {
  margin: 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary);
}
</style>
