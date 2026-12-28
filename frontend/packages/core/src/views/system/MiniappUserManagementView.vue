<template>
  <!--
    页面级帮助（注册来源口径 + 注销后果）写在 system-users-miniapp 的 page_json.description，
    由 ConfigurableCrudPage 自动收进「帮助」弹窗；后台账号在用户管理页单独维护，
    两个页面各自只有一个帮助入口。
  -->
  <ConfigurableCrudPage
    ref="miniappCrudRef"
    resource-code="system-users-miniapp"
    :form-context="miniappFormContext"
    :crud="miniappCrud"
  />
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { updateSystemUser } from '@cornerstone/core/api/system'
import type { SystemUserSummary } from '@cornerstone/core/api/system'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import {
  deregisterUserWithConfirm,
  ensureStatusDictLoaded,
  trimToUndefined,
  useStatusOptions,
} from './shared'

const miniappCrudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const statusOptions = useStatusOptions()

/** 小程序账号表单只有状态一个下拉,不需要机构/部门 */
const miniappFormContext = computed<RenderContext>(() => ({
  statusOptions: statusOptions.value,
}))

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
        void deregisterUserWithConfirm(
          row as SystemUserSummary,
          () => miniappCrudRef.value?.reload()
        ),
    },
  },
}

onMounted(() => {
  void ensureStatusDictLoaded()
})
</script>
