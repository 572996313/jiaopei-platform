<template>
  <el-dialog
    :model-value="modelValue"
    title="套用岗位模板"
    width="880px"
    top="8vh"
    destroy-on-close
    append-to-body
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="education-dialog-context">
      <div><strong>角色：</strong>{{ role?.roleName || '-' }}</div>
      <div><strong>角色编码：</strong>{{ role?.roleCode || '-' }}</div>
      <div><strong>机构：</strong>{{ institutionStore.currentInstitutionName }}</div>
    </div>

    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <div v-loading="loading" class="role-template-body">
      <el-radio-group v-model="selectedId" class="role-template-list">
        <label
          v-for="template in activeTemplates"
          :key="template.id"
          class="role-template-item"
          :class="{ 'is-active': template.id === selectedId }"
        >
          <el-radio :value="template.id">
            <span class="role-template-name">{{ template.templateName }}</span>
            <el-tag v-if="template.builtIn" size="small" type="info" effect="plain">内置</el-tag>
          </el-radio>
          <div v-if="template.description" class="role-template-desc">
            {{ template.description }}
          </div>
          <div class="role-template-meta">
            <span>{{ template.menuIds.length }} 个页面</span>
            <span>{{ template.featureIds.length }} 项功能</span>
            <span v-for="scope in template.scopes" :key="scope.dimensionKey">
              {{ scope.dimensionLabel }}：{{ scope.scopeLabel }}
            </span>
          </div>
        </label>
      </el-radio-group>
      <div v-if="!loading && activeTemplates.length === 0" class="role-template-empty">
        暂无启用中的岗位模板，请先到「岗位模板」页面维护。
      </div>
    </div>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="role-auth-session-tip"
      title="套用后会按模板整组替换该角色的页面、功能与数据范围档位（自定义范围需要套用后再单独补充）；页面或功能有变化时，持有该角色的在线用户需重新登录。"
    />

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button
        type="primary"
        :loading="saving"
        :disabled="loading || !selectedId"
        @click="submit"
      >
        套用模板
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { applyRoleTemplate, fetchJobTemplates } from '@cornerstone/core/api/system'
import type { JobTemplate, SystemRoleSummary } from '@cornerstone/core/api/system'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from './shared'

const props = defineProps<{
  modelValue: boolean
  role: SystemRoleSummary | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 套用成功后通知宿主刷新角色列表 */
  saved: []
}>()

const institutionStore = useInstitutionStore()
const loading = ref(false)
const saving = ref(false)
const errorText = ref('')
const templates = ref<JobTemplate[]>([])
const selectedId = ref('')

const activeTemplates = computed(() =>
  templates.value.filter((template) => template.status === 'active')
)

async function load() {
  loading.value = true
  errorText.value = ''
  selectedId.value = ''
  try {
    templates.value = await fetchJobTemplates()
  } catch (error) {
    templates.value = []
    errorText.value = toMessage(error, '岗位模板加载失败')
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!props.role || !selectedId.value) {
    return
  }
  saving.value = true
  errorText.value = ''
  try {
    await applyRoleTemplate(
      props.role.id,
      selectedId.value,
      institutionStore.currentInstitutionId
    )
    ElMessage.success('岗位模板已套用')
    emit('saved')
    emit('update:modelValue', false)
  } catch (error) {
    errorText.value = toMessage(error, '套用岗位模板失败')
  } finally {
    saving.value = false
  }
}

watch(
  () => [props.modelValue, props.role?.id] as const,
  ([visible]) => {
    if (visible) {
      void load()
    }
  }
)
</script>

<style scoped>
.role-template-body {
  margin: 12px 0;
  min-height: 120px;
}

.role-template-list {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
  width: 100%;
}

.role-template-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  cursor: pointer;
}

.role-template-item.is-active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.role-template-name {
  font-weight: 600;
  margin-right: 6px;
}

.role-template-desc {
  margin-left: 24px;
  font-size: 12px;
  color: var(--text-faint);
}

.role-template-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-left: 24px;
  font-size: 12px;
  color: var(--text-faint);
}

.role-template-empty {
  padding: 16px 12px;
  border: 1px dashed var(--border);
  border-radius: var(--radius-block);
  color: var(--text-faint);
  font-size: 13px;
  text-align: center;
}

.role-auth-session-tip {
  margin-top: 12px;
}
</style>
