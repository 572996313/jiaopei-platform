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
 *
 * 低代码切分(V234/V201):列表取数已切通用接口 /system/lists/system-users-miniapp/page,
 * 注册来源由后端 preGuard(MINIAPP_USER_SCOPE_GUARD)权威收窄,不再靠前端传参;
 * 编辑/启停接口走 crud_json(update PUT /{id}、启停 PUT /{id}/status 只切状态踢会话)。
 * 宿主只剩一件事:编辑 payload 带回 institutionId/departmentId——这两个键不在弹窗
 * 表单里(form_json 没有 hidden 字段类型),只能从原行取;宿主 buildUpdatePayload
 * 整体盖过 crud_json 的裁剪规则,所以 trim/空串转 undefined 在这里自己完成,
 * 与旧宿主逐字段等价。
 */
const miniappCrud: CrudPageOptions = {
  resourceName: '小程序账号',
  buildUpdatePayload: (form, row) => ({
    institutionId: String(row.institutionId ?? ''),
    departmentId: row.departmentId ?? null,
    displayName: String(form.displayName ?? '').trim(),
    phone: trimToUndefined(form.phone),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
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
