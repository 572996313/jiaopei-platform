<template>
  <el-dialog v-model="visible" title="表单使用处" width="820px">
    <div v-loading="loading" class="usage-dialog">
      <el-alert
        v-if="usageForm"
        :title="`表单「${usageForm.formName}」(${usageForm.formKey}) 共被 ${rows.length} 处列表动作引用`"
        :type="rows.length ? 'warning' : 'success'"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-table v-if="rows.length" :data="rows" size="small" border>
        <el-table-column label="列表资源" min-width="150">
          <template #default="{ row }">
            {{ row.resourceName || row.resourceCode || '-' }}
            <div class="muted">{{ row.resourceCode }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="menuCode" label="菜单编码" min-width="130" show-overflow-tooltip />
        <el-table-column label="按钮" min-width="150">
          <template #default="{ row }">
            {{ row.actionLabel || '-' }}
            <div class="muted">{{ row.action }}</div>
          </template>
        </el-table-column>
        <el-table-column label="位置" width="80">
          <template #default="{ row }">{{
            row.position === 'toolbar' ? '工具栏' : '行内'
          }}</template>
        </el-table-column>
        <el-table-column label="列表状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.listStatus === 'active' ? 'success' : 'info'" size="small">
              {{ row.listStatus === 'active' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="没有列表动作引用这张表单，可以安全删除" :image-size="72" />
      <p class="muted usage-note">
        删除会被引用守卫拒绝。如果只是想让页面暂时不用它，请先「停用」；
        确认无人使用后，再到「列表配置」里删除对应按钮，之后即可删除表单。
      </p>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchFormConfigUsages } from '@cornerstone/core/api/system'
import type { FormConfigSummary, FormConfigUsage } from '@cornerstone/core/api/system'
import { toMessage } from '@cornerstone/core/views/system/shared'

/**
 * 表单「使用处」弹窗：列出引用该表单的列表动作，删除前给用户看影响面。
 *
 * <p>从 FormConfigManagementView.vue 拆出；打开即按传入的表单行拉取引用清单。</p>
 */

const props = defineProps<{
  sourceRow: FormConfigSummary
}>()

const visible = ref(true)
const loading = ref(false)
const rows = ref<FormConfigUsage[]>([])
const usageForm = ref<{ formKey: string; formName: string } | null>(null)

onMounted(() => {
  usageForm.value = { formKey: props.sourceRow.formKey, formName: props.sourceRow.formName }
  loading.value = true
  fetchFormConfigUsages(props.sourceRow.id)
    .then((data) => {
      rows.value = data
    })
    .catch((error: unknown) => {
      ElMessage.error(toMessage(error, '使用处加载失败'))
    })
    .finally(() => {
      loading.value = false
    })
})
</script>

<style scoped>
.usage-dialog {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 140px;
}

.usage-note {
  margin: 0;
  line-height: 1.6;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
