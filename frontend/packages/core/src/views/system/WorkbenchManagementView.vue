<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="pageError" class="education-empty">{{ pageError }}</article>
      <template v-else>
        <div class="table-toolbar">
          <el-button :icon="Refresh" circle :loading="loading" @click="loadWorkbenches" />
          <el-button
            v-if="permissions.canManageWorkbenches"
            type="primary"
            @click="openCreateDialog"
            >新增工作台</el-button
          >
          <div class="education-context-text">
            工作台是通用能力：一个工作台绑定一组角色，用户登录后按角色请求期解析出可用的工作台；
            卡片在搭建器里按组件面板拖拽编排、画布实时预览、右侧面板编辑取数与样式。
          </div>
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="records"
            border
            row-key="id"
            highlight-current-row
            v-loading="loading"
            :height="height"
          >
            <el-table-column label="工作台" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <div class="workbench-row-name">
                  <strong>{{ row.workbenchName }}</strong>
                  <el-tag v-if="row.isDefault" type="success" size="small">默认</el-tag>
                </div>
                <div class="workbench-row-code">{{ row.workbenchCode }}</div>
              </template>
            </el-table-column>
            <el-table-column
              prop="description"
              label="说明"
              min-width="220"
              show-overflow-tooltip
            />
            <el-table-column label="卡片" width="80">
              <template #default="{ row }">{{ row.cards?.length ?? 0 }} 张</template>
            </el-table-column>
            <el-table-column label="绑定角色" min-width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ roleNames(row.roleIds) }}</template>
            </el-table-column>
            <el-table-column label="排序" width="80" prop="sortNo" sortable />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">{{
                  row.status === 'active' ? '启用' : '停用'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="permissions.canManageWorkbenches"
              label="操作"
              width="140"
              fixed="right"
            >
              <template #default="{ row }">
                <div class="system-operation-group">
                  <el-button text type="primary" @click="openEditDialog(row)">编辑</el-button>
                  <el-button
                    text
                    type="danger"
                    :disabled="row.isDefault === true"
                    :title="
                      row.isDefault === true
                        ? '默认工作台不允许删除，请先把其他工作台设为默认'
                        : '删除工作台'
                    "
                    @click="handleDelete(row)"
                    >删除</el-button
                  >
                </div>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <WorkbenchBuilderDialog
      v-if="dialogVisible"
      :mode="dialogMode"
      :source-row="editingRow"
      :role-options="roleOptions"
      :default-sort-no="(records.length + 1) * 10"
      @close="dialogVisible = false"
      @saved="handleBuilderSaved"
    />
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { deleteWorkbench, fetchSystemRoles, fetchWorkbenches } from '@cornerstone/core/api/system'
import type { SystemRoleSummary, WorkbenchSummary } from '@cornerstone/core/api/system'
import { toMessage, useSystemPermissions } from './shared'
import WorkbenchBuilderDialog from '@cornerstone/core/views/system/workbench/WorkbenchBuilderDialog.vue'

/**
 * 工作台配置管理页：列表、删除与角色名回显。
 *
 * <p>拖拽搭建器已拆到 workbench/WorkbenchBuilderDialog.vue（每次打开重新挂载），
 * 本页只负责列表查询与打开弹窗的传参顺序。</p>
 */

const permissions = useSystemPermissions()

const records = ref<WorkbenchSummary[]>([])
const loading = ref(false)
const pageError = ref('')
const roleOptions = ref<SystemRoleSummary[]>([])

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingRow = ref<WorkbenchSummary | null>(null)

async function loadWorkbenches() {
  loading.value = true
  pageError.value = ''
  try {
    records.value = await fetchWorkbenches()
  } catch (error) {
    records.value = []
    pageError.value = toMessage(error, '工作台配置加载失败')
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  try {
    roleOptions.value = await fetchSystemRoles()
  } catch {
    roleOptions.value = []
  }
}

function roleNames(roleIds: string[]) {
  if (!roleIds || roleIds.length === 0) {
    return '未绑定（回退默认工作台）'
  }
  return roleIds
    .map((id) => {
      const role = roleOptions.value.find((item) => String(item.id) === String(id))
      return role ? role.roleName || role.roleCode : `角色 #${id}`
    })
    .join('、')
}

function openCreateDialog() {
  editingRow.value = null
  dialogMode.value = 'create'
  dialogVisible.value = true
}

function openEditDialog(row: WorkbenchSummary) {
  editingRow.value = row
  dialogMode.value = 'edit'
  dialogVisible.value = true
}

async function handleBuilderSaved() {
  dialogVisible.value = false
  await loadWorkbenches()
}

async function handleDelete(row: WorkbenchSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除工作台「${row.workbenchName}」吗？它的卡片与角色绑定会一起清掉。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await deleteWorkbench(row.id)
    ElMessage.success('工作台已删除')
    await loadWorkbenches()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除工作台失败'))
  }
}

onMounted(() => {
  void Promise.allSettled([loadWorkbenches(), loadRoles()])
})
</script>

<style scoped>
.workbench-row-name {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--text-primary);
}

.workbench-row-code {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
  font-family: var(--el-font-family-mono, monospace);
  word-break: break-all;
}
</style>
