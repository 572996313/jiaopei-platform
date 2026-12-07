<template>
  <!--
    操作日志：配置化列表（resource_code=system-operlogs）。
    列 / 筛选 / 按钮来自 sys_list_config；行上「详情」的 actionType=form，
    由全局 FormSurfaceHost 按 formKey=system-operlogs:detail 打开只读抽屉，
    页面代码不再维护详情内容。
    筛选统一走 conditions（queryConditions=true）：时间区间拆成 createdAt 的 gte/lte 两条。
  -->
  <ConfigurableCrudPage resource-code="system-operlogs" :crud="operLogCrud" />
</template>

<script setup lang="ts">
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'

const operLogCrud: CrudPageOptions = {
  resourceName: '操作日志',
  // 后端由 OperLogEntity 注解驱动查询能力，筛选（含 eq）统一走 conditions 协议
  queryConditions: true,
}
</script>
