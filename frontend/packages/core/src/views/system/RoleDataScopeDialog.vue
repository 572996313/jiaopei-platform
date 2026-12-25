<template>
  <el-dialog
    :model-value="modelValue"
    title="配置数据范围"
    width="1080px"
    top="6vh"
    destroy-on-close
    append-to-body
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="education-dialog-context">
      <div><strong>角色:</strong>{{ role?.roleName || '-' }}</div>
      <div><strong>角色编码:</strong>{{ role?.roleCode || '-' }}</div>
      <div><strong>机构:</strong>{{ institutionStore.currentInstitutionName }}</div>
    </div>

    <div class="role-auth-scheme">
      <div class="role-auth-scheme-row">
        <span class="role-auth-scope-title">数据范围方案</span>
        <el-select
          v-model="selectedScheme"
          size="small"
          class="role-auth-scheme-select"
          @change="onSchemeChange"
        >
          <el-option label="跟随端默认方案" value="" />
          <el-option
            v-for="scheme in schemes"
            :key="scheme.id"
            :label="scheme.schemeName"
            :value="scheme.schemeCode"
            :disabled="scheme.status !== 'active'"
          >
            <span>{{ scheme.schemeName }}</span>
            <span v-if="scheme.status !== 'active'" class="role-auth-scheme-code">已停用</span>
          </el-option>
        </el-select>
        <el-button v-if="isPlatformAdmin" link type="primary" @click="schemeDialogVisible = true">
          管理方案
        </el-button>
      </div>
      <div class="role-auth-scheme-hint">
        <span>{{ schemeLabel || '当前方案' }}</span>
        <span v-if="selectedScheme === ''">（跟随端默认）</span>
        <span v-if="schemeHint">：{{ schemeHint }}</span>
      </div>
    </div>

    <div v-if="dataScopes.length" class="role-auth-scopes">
      <div
        v-for="scope in dataScopes"
        :key="scope.dimensionKey"
        class="role-auth-scope"
      >
        <div class="role-auth-scope-head">
          <span class="role-auth-scope-title">{{ scope.dimensionLabel }}</span>
          <span v-if="!scope.configured" class="role-auth-scope-hint">
            未配置时等同{{ defaultLevelLabel(scope) }}
          </span>
        </div>
        <el-radio-group v-model="scope.scopeLevel" size="small">
          <el-radio v-for="level in scope.levels" :key="level.code" :value="level.code">
            {{ level.label }}
          </el-radio>
        </el-radio-group>
        <div v-if="selectedLevelHint(scope)" class="role-auth-scope-hint">
          {{ selectedLevelHint(scope) }}
        </div>
        <template v-if="levelRequiresValues(scope)">
          <el-tree-select
            v-if="isTreeScope(scope)"
            v-model="scope.values"
            :data="treeOptions(scope)"
            node-key="value"
            multiple
            show-checkbox
            check-strictly
            filterable
            :default-expand-all="scope.options.length <= 60"
            :props="{ label: 'name', children: 'children', disabled: 'disabled' }"
            class="role-auth-scope-select"
            :placeholder="`请选择${scope.dimensionLabel}`"
          />
          <el-select
            v-else
            v-model="scope.values"
            multiple
            filterable
            collapse-tags
            class="role-auth-scope-select"
            :placeholder="`请选择${scope.dimensionLabel}`"
          >
            <el-option
              v-for="option in scope.options"
              :key="option.value"
              :label="option.name || option.code || option.value"
              :value="option.value"
              :disabled="option.selectable === false && !scope.values.includes(option.value)"
            />
          </el-select>
        </template>
      </div>
    </div>
    <div v-else class="role-auth-scheme-empty">
      当前方案不参与任何数据范围维度；这类端的数据可见性可能由业务绑定关系等其他规则维护。
    </div>

    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="role-auth-session-tip"
      title="只调整数据范围不会强制在线用户退出：范围在下次请求起按库实时收窄，无需重新登录。"
    />

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading" @click="submit">
        保存数据范围
      </el-button>
    </template>

    <DataScopeSchemeDialog v-model="schemeDialogVisible" @saved="onSchemesSaved" />
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ROLE_DATA_SCOPE_DEFAULT_PREVIEW,
  fetchRoleAuthorization,
  fetchRoleDataScopeSchemes,
  updateRoleDataScope,
} from '@cornerstone/core/api/system'
import type {
  RoleDataScopeScheme,
  RoleDataScopeView,
  SystemRoleSummary,
} from '@cornerstone/core/api/system'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import DataScopeSchemeDialog from './DataScopeSchemeDialog.vue'
import { toMessage } from './shared'

const props = defineProps<{
  modelValue: boolean
  role: SystemRoleSummary | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 保存成功后通知宿主刷新角色列表 */
  saved: []
}>()

const institutionStore = useInstitutionStore()
const authStore = useAuthStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)
const isPlatformAdmin = computed(
  () => authStore.currentUser?.roles?.includes('PLATFORM_ADMIN') === true
)

const loading = ref(false)
const saving = ref(false)
const errorText = ref('')
const dataScopes = ref<RoleDataScopeView[]>([])
const schemes = ref<RoleDataScopeScheme[]>([])
const selectedScheme = ref('')
const schemeLabel = ref('')
const schemeHint = ref('')
const schemeDialogVisible = ref(false)

async function load() {
  const role = props.role
  if (!role) {
    return
  }
  loading.value = true
  errorText.value = ''
  dataScopes.value = []
  schemes.value = []
  selectedScheme.value = ''
  schemeLabel.value = ''
  schemeHint.value = ''
  try {
    const [authorization, schemeResult] = await Promise.all([
      fetchRoleAuthorization(role.id, institutionId.value),
      fetchRoleDataScopeSchemes().catch(() => []),
    ])
    dataScopes.value = authorization.dataScopes
    schemes.value = schemeResult
    // 角色挂的方案可能已被删除/停用：此时运行时按端默认解析，界面也回落到「跟随端默认」
    const mounted = authorization.dataScopeScheme || ''
    const mountedScheme = schemeResult.find((item) => item.schemeCode === mounted)
    selectedScheme.value = mountedScheme && mountedScheme.status === 'active' ? mounted : ''
    schemeLabel.value = authorization.dataScopeSchemeLabel || ''
    schemeHint.value = authorization.dataScopeSchemeHint || ''
  } catch (error) {
    errorText.value = toMessage(error, '数据范围加载失败')
  } finally {
    loading.value = false
  }
}

/**
 * 切换方案只刷新数据范围预览，不改角色当前的页面/功能授权：
 * 预览「跟随端默认」时传占位符，后端按角色所属端的默认方案返回维度。
 */
async function onSchemeChange(code: string) {
  const role = props.role
  if (!role) {
    return
  }
  try {
    const authorization = await fetchRoleAuthorization(
      role.id,
      institutionId.value,
      code || ROLE_DATA_SCOPE_DEFAULT_PREVIEW
    )
    dataScopes.value = authorization.dataScopes
    schemeLabel.value = authorization.dataScopeSchemeLabel || ''
    schemeHint.value = authorization.dataScopeSchemeHint || ''
  } catch (error) {
    errorText.value = toMessage(error, '切换数据范围方案失败')
  }
}

/** 方案管理弹窗保存后：刷新下拉选项，并重新预览当前选中的方案 */
async function onSchemesSaved() {
  const role = props.role
  schemes.value = await fetchRoleDataScopeSchemes().catch(() => schemes.value)
  if (!role) {
    return
  }
  // 被删掉或停用的方案回落到「跟随端默认」，避免下拉/预览停在已不可用的编码上
  const current = schemes.value.find((item) => item.schemeCode === selectedScheme.value)
  if (selectedScheme.value && (!current || current.status !== 'active')) {
    selectedScheme.value = ''
  }
  await onSchemeChange(selectedScheme.value)
}

/** 未配置时的等价档位名：该维度最宽的一档（后端把 ALL 放在展示顺序首位） */
function defaultLevelLabel(scope: RoleDataScopeView) {
  return scope.levels[0]?.label ?? '不限'
}

/** 当前选中的档位是否要求再选节点（只有自定义档为 true） */
function levelRequiresValues(scope: RoleDataScopeView) {
  return scope.levels.find((level) => level.code === scope.scopeLevel)?.requiresValues === true
}

/** 当前选中档位的口径说明（如「本人任教班级」按任课关系动态计算） */
function selectedLevelHint(scope: RoleDataScopeView) {
  return scope.levels.find((level) => level.code === scope.scopeLevel)?.hint || ''
}

/** 节点带 parentValue 的维度（组织/部门/班级）用树形多选，扁平维度（校区）仍用下拉 */
function isTreeScope(scope: RoleDataScopeView) {
  return scope.options.some((option) => option.parentValue != null)
}

interface ScopeTreeNode {
  value: string
  name: string
  disabled: boolean
  children: ScopeTreeNode[]
}

/** 把扁平选项按 parentValue 拼成树；父节点不在选项集里的当作顶层 */
function treeOptions(scope: RoleDataScopeView): ScopeTreeNode[] {
  const nodeById = new Map<string, ScopeTreeNode>()
  for (const option of scope.options) {
    nodeById.set(option.value, {
      value: option.value,
      name: option.name || option.code || option.value,
      disabled: option.selectable === false && !scope.values.includes(option.value),
      children: [],
    })
  }
  const roots: ScopeTreeNode[] = []
  for (const option of scope.options) {
    const node = nodeById.get(option.value)
    if (!node) {
      continue
    }
    const parent = option.parentValue == null ? null : nodeById.get(option.parentValue)
    if (parent) {
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  }
  return roots
}

async function submit() {
  if (!props.role) {
    return
  }
  const emptyScope = dataScopes.value.find(
    (scope) => levelRequiresValues(scope) && scope.values.length === 0
  )
  if (emptyScope) {
    errorText.value = `${emptyScope.dimensionLabel}至少要选择一个节点`
    return
  }
  saving.value = true
  errorText.value = ''
  try {
    await updateRoleDataScope(
      props.role.id,
      {
        dataScopes: dataScopes.value.map((scope) => ({
          dimensionKey: scope.dimensionKey,
          scopeLevel: scope.scopeLevel,
          values: levelRequiresValues(scope) ? [...scope.values] : [],
        })),
        dataScopeScheme: selectedScheme.value,
      },
      institutionId.value
    )
    ElMessage.success('角色数据范围已保存')
    emit('saved')
    emit('update:modelValue', false)
  } catch (error) {
    errorText.value = toMessage(error, '保存角色数据范围失败')
  } finally {
    saving.value = false
  }
}

watch(
  () => [props.modelValue, props.role?.id, institutionId.value] as const,
  ([visible]) => {
    if (visible) {
      void load()
    }
  }
)
</script>

<style scoped>
.role-auth-scheme {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 12px 0 0;
}

.role-auth-scheme-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.role-auth-scheme-select {
  width: 260px;
}

.role-auth-scheme-hint {
  font-size: 12px;
  color: var(--text-faint);
}

.role-auth-scheme-code {
  margin-left: 8px;
  color: var(--text-faint);
  font-size: 12px;
}

.role-auth-scheme-empty {
  margin: 10px 0;
  padding: 14px 12px;
  border: 1px dashed var(--border);
  border-radius: var(--radius-block);
  color: var(--text-faint);
  font-size: 13px;
}

.role-auth-scopes {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 12px 0;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

.role-auth-scope {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.role-auth-scope-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.role-auth-scope-title {
  font-size: 13px;
  font-weight: 600;
}

.role-auth-scope-hint {
  font-size: 12px;
  color: var(--text-faint);
}

.role-auth-scope-select {
  max-width: 100%;
}

.role-auth-session-tip {
  margin-top: 12px;
}
</style>
