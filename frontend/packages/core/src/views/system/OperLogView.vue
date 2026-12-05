<template>
  <!--
    操作日志：配置化列表（resource_code=system-operlogs）。
    列 / 筛选 / 按钮来自 sys_list_config；日志只读，没有新增/编辑/删除，
    行上「详情」打开右侧抽屉（traceId、User-Agent、请求参数、异常信息这些长字段不进表格）。
    筛选统一走 conditions（queryConditions=true）：时间区间拆成 createdAt 的 gte/lte 两条，
    不再发送 beginTime / endTime 平铺参数。
  -->
  <ConfigurableCrudPage resource-code="system-operlogs" :crud="operLogCrud" />

  <el-drawer v-model="detailVisible" title="操作日志详情" size="520px">
    <el-descriptions v-if="detail" :column="1" border>
      <el-descriptions-item label="操作时间">{{
        detail.createdAt ? formatDateTime(detail.createdAt) : '-'
      }}</el-descriptions-item>
      <el-descriptions-item label="操作名称">{{ detail.operation || '-' }}</el-descriptions-item>
      <el-descriptions-item label="操作类型">{{
        operLogActionTypeLabel(detail.actionType)
      }}</el-descriptions-item>
      <el-descriptions-item label="操作人">{{ detail.username || '-' }}</el-descriptions-item>
      <el-descriptions-item label="端口">{{
        operLogPortalLabel(detail.portal) || '未知'
      }}</el-descriptions-item>
      <el-descriptions-item label="登录渠道">{{
        detail.loginProvider || '-'
      }}</el-descriptions-item>
      <el-descriptions-item label="请求方法">{{ detail.method || '-' }}</el-descriptions-item>
      <el-descriptions-item label="请求路径">{{ detail.path || '-' }}</el-descriptions-item>
      <el-descriptions-item label="客户端IP">{{ detail.clientIp || '-' }}</el-descriptions-item>
      <el-descriptions-item label="耗时">{{ detail.durationMs ?? '-' }} ms</el-descriptions-item>
      <el-descriptions-item label="状态">
        <el-tag size="small" :type="detail.success ? 'success' : 'danger'">{{
          detail.success ? '成功' : '失败'
        }}</el-tag>
      </el-descriptions-item>
      <el-descriptions-item label="链路ID">{{ detail.traceId || '-' }}</el-descriptions-item>
      <el-descriptions-item label="User-Agent">
        <span style="word-break: break-all">{{ detail.userAgent || '-' }}</span>
      </el-descriptions-item>
      <el-descriptions-item label="请求参数">
        <pre v-if="detail.params" class="operlog-params">{{ detail.params }}</pre>
        <span v-else>-</span>
      </el-descriptions-item>
      <el-descriptions-item label="异常信息">
        <pre v-if="detail.errorMsg" class="operlog-params">{{ detail.errorMsg }}</pre>
        <span v-else>-</span>
      </el-descriptions-item>
    </el-descriptions>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import {
  formatDateTime,
  operLogActionTypeLabel,
  operLogPortalLabel,
} from '@cornerstone/core/components/ConfigurableList/renderers'
import type { OperLogSummary } from '@cornerstone/core/api/system'

const detailVisible = ref(false)
const detail = ref<OperLogSummary | null>(null)

const operLogCrud: CrudPageOptions = {
  resourceName: '操作日志',
  // 后端由 OperLogEntity 注解驱动查询能力，筛选（含 eq）统一走 conditions 协议
  queryConditions: true,
  extraActions: {
    'operlog-detail': {
      handler: (row) => {
        if (row) {
          openDetail(row as OperLogSummary)
        }
      },
    },
  },
}

function openDetail(row: OperLogSummary) {
  detail.value = row
  detailVisible.value = true
}
</script>

<style scoped>
.operlog-params {
  margin: 0;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  line-height: 1.6;
  background: var(--subtle-bg);
  padding: 8px;
  border-radius: 4px;
}
</style>
