<template>
  <el-dialog v-model="visible" title="未绑定写接口" width="960px" top="6vh">
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="education-alert"
      title="以下写接口没有绑定任何启用功能。普通角色调用会被拒绝；平台管理员直通。请到对应页面新增或编辑功能把它们纳入授权。"
    />
    <el-table :data="endpoints" border height="440" empty-text="没有未绑定写接口">
      <el-table-column label="方法" width="90">
        <template #default="{ row }">
          <span class="feature-method" :class="`is-${methodClass(row.httpMethod)}`">
            {{ row.httpMethod }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="summary" label="接口说明" min-width="220" show-overflow-tooltip />
      <el-table-column prop="path" label="路径" min-width="260" show-overflow-tooltip />
      <el-table-column prop="controllerName" label="控制器" width="160" show-overflow-tooltip />
    </el-table>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import type { FeatureEndpointView } from '@cornerstone/core/api/system'
import { methodClass } from './featureModel'

/**
 * 未绑定写接口清单弹窗：让管理员知道还有哪些写操作没纳入功能授权。
 *
 * <p>从 FeatureManagementView.vue 拆出，由父级用 v-if 控制挂载。</p>
 */

defineProps<{
  endpoints: FeatureEndpointView[]
}>()

const emit = defineEmits<{
  (e: 'close'): void
}>()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})
</script>

<style scoped>
.feature-method {
  flex: 0 0 auto;
  min-width: 54px;
  padding: 1px 6px;
  border: 1px solid currentColor;
  border-radius: 4px;
  font-family: var(--font-mono, monospace);
  font-size: 11px;
  line-height: 17px;
  text-align: center;
}

.feature-method.is-success {
  color: var(--el-color-success, #67c23a);
}

.feature-method.is-primary {
  color: var(--el-color-primary, #409eff);
}

.feature-method.is-warning {
  color: var(--el-color-warning, #e6a23c);
}

.feature-method.is-danger {
  color: var(--el-color-danger, #f56c6c);
}

.feature-method.is-info {
  color: var(--text-faint);
}
</style>
