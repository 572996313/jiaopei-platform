<template>
  <ConfigurableCrudPage
    resource-code="system-roles"
    :form-context="roleFormContext"
    :crud="roleCrud"
  />

  <!-- 页面 + 功能授权弹窗（客户视角，不出现权限码） -->
  <RoleAuthorizationDialog v-model="authorizationVisible" :role="authorizationRole" />
  <!-- 数据范围单独维护：与页面/功能授权分开，避免一个弹窗承载两套互不相干的配置 -->
  <RoleDataScopeDialog v-model="dataScopeVisible" :role="dataScopeRole" />
  <!-- 套用岗位模板：整组替换页面、功能与数据范围 -->
  <RoleTemplateApplyDialog v-model="templateApplyVisible" :role="templateApplyRole" />
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createSystemRole, updateSystemRole } from '@cornerstone/core/api/system'
import type { SystemRoleSummary } from '@cornerstone/core/api/system'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import RoleAuthorizationDialog from './RoleAuthorizationDialog.vue'
import RoleDataScopeDialog from './RoleDataScopeDialog.vue'
import RoleTemplateApplyDialog from './RoleTemplateApplyDialog.vue'
import {
  defaultStatusValue,
  ensureStatusDictLoaded,
  trimToUndefined,
  useStatusOptions,
} from './shared'

const statusOptions = useStatusOptions()

/** 页面 + 功能授权弹窗 */
const authorizationVisible = ref(false)
const authorizationRole = ref<SystemRoleSummary | null>(null)
/** 数据范围弹窗 */
const dataScopeVisible = ref(false)
const dataScopeRole = ref<SystemRoleSummary | null>(null)
/** 套用岗位模板弹窗 */
const templateApplyVisible = ref(false)
const templateApplyRole = ref<SystemRoleSummary | null>(null)

const roleFormContext = computed<RenderContext>(() => ({
  statusOptions: statusOptions.value,
}))

function openAuthorizationDialog(role: SystemRoleSummary) {
  authorizationRole.value = role
  authorizationVisible.value = true
}

function openDataScopeDialog(role: SystemRoleSummary) {
  dataScopeRole.value = role
  dataScopeVisible.value = true
}

function openTemplateApplyDialog(role: SystemRoleSummary) {
  templateApplyRole.value = role
  templateApplyVisible.value = true
}

/** 注册到列表 actions 的内置动作；授权弹窗仍由宿主处理 */
const roleCrud: CrudPageOptions = {
  resourceName: '角色',
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      const role = row as SystemRoleSummary
      return {
        roleCode: role.roleCode,
        roleName: role.roleName,
        status: role.status || 'active',
        remark: role.remark || '',
      }
    }
    return {
      roleCode: '',
      roleName: '',
      status: defaultStatusValue(statusOptions.value),
      remark: '',
    }
  },
  beforeSubmit: () => null,
  buildCreatePayload: (form) => ({
    roleCode: String(form.roleCode ?? '').trim(),
    roleName: String(form.roleName ?? '').trim(),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  buildUpdatePayload: (form) => ({
    roleName: String(form.roleName ?? '').trim(),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  createApi: (payload) => createSystemRole(payload),
  updateApi: (id, payload) => updateSystemRole(id, payload),
  // 工具栏下拉会明确给「启用/停用」目标;行内点击不传,按当前状态翻转
  toggleStatusApi: (row, targetStatus) =>
    updateSystemRole(row.id, {
      roleName: row.roleName,
      status: targetStatus || (row.status === 'active' ? 'disabled' : 'active'),
      remark: row.remark || undefined,
    }),
  extraActions: {
    'role-assign-menus': {
      handler: (row) => openAuthorizationDialog(row as SystemRoleSummary),
    },
    'role-data-scope': {
      handler: (row) => openDataScopeDialog(row as SystemRoleSummary),
    },
    'role-apply-template': {
      handler: (row) => openTemplateApplyDialog(row as SystemRoleSummary),
    },
  },
}

onMounted(() => {
  void ensureStatusDictLoaded()
})
</script>
