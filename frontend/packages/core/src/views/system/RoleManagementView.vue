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

/**
 * 编辑前的历史预设权限码。角色弹窗已不再呈现该字段，保存时必须原样回传：
 * 一旦从表单收集（字段不存在 → 空数组），就会静默清空角色的 permission_codes，
 * 这是本次改造最大的事故点。
 */
const preservedPermissionCodes = ref<string[]>([])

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
      preservedPermissionCodes.value = [...(role.permissionCodes || [])]
      return {
        roleCode: role.roleCode,
        roleName: role.roleName,
        status: role.status || 'active',
        remark: role.remark || '',
      }
    }
    preservedPermissionCodes.value = []
    return {
      roleCode: '',
      roleName: '',
      status: defaultStatusValue(statusOptions.value),
      remark: '',
    }
  },
  // 权限码允许为空:实际权限是「预设权限码 ∪ 已勾菜单节点带的码」，V74 种下的机构管理员/教师
  // 两个预设角色只走菜单节点授权，这里再强制填码会让它们连备注都改不了。
  beforeSubmit: () => null,
  buildCreatePayload: (form) => ({
    roleCode: String(form.roleCode ?? '').trim(),
    roleName: String(form.roleName ?? '').trim(),
    // 新角色的权限一律通过「授权页面与功能」授予，不再写历史 CSV
    permissionCodes: [],
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  buildUpdatePayload: (form, row) => {
    const role = row as SystemRoleSummary | null | undefined
    return {
      roleName: String(form.roleName ?? '').trim(),
      // 原样回传编辑前的历史预设码，绝不从（已隐藏的）表单字段收集
      permissionCodes: [...(role?.permissionCodes ?? preservedPermissionCodes.value)],
      status: form.status || 'active',
      remark: trimToUndefined(form.remark),
    }
  },
  createApi: (payload) => createSystemRole(payload),
  updateApi: (id, payload) => updateSystemRole(id, payload),
  // 工具栏下拉会明确给「启用/停用」目标;行内点击不传,按当前状态翻转
  toggleStatusApi: (row, targetStatus) =>
    updateSystemRole(row.id, {
      roleName: row.roleName,
      permissionCodes: row.permissionCodes,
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
