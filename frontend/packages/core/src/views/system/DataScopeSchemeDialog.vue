<template>
  <el-dialog
    :model-value="modelValue"
    title="数据范围方案管理"
    width="900px"
    top="6vh"
    destroy-on-close
    append-to-body
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="scheme-toolbar">
      <div class="scheme-toolbar-tip">
        方案决定角色参与哪些数据范围维度；不勾选任何维度表示该方案下的角色不套数据范围（如家长/学生按绑定关系看数据）。
        「不限制」仍只属于平台管理员，不通过方案配置。
      </div>
      <el-button type="primary" size="small" @click="startCreate">新增方案</el-button>
    </div>

    <el-table v-loading="loading" :data="schemes" size="small" border class="scheme-table">
      <el-table-column prop="schemeName" label="方案名称" min-width="140" />
      <el-table-column prop="schemeCode" label="编码" min-width="150" />
      <el-table-column label="适用端" width="120">
        <template #default="{ row }">{{ portalLabel(row.appliesPortal) }}</template>
      </el-table-column>
      <el-table-column label="参与维度" min-width="160">
        <template #default="{ row }">
          <el-tag v-if="row.dimensionKeys.length === 0" size="small" type="info" effect="plain">
            不参与
          </el-tag>
          <template v-else>
            <el-tag
              v-for="key in row.dimensionKeys"
              :key="key"
              size="small"
              effect="plain"
              class="scheme-dim-tag"
            >
              {{ dimensionLabel(key) }}
            </el-tag>
          </template>
        </template>
      </el-table-column>
      <el-table-column label="标记" width="130">
        <template #default="{ row }">
          <el-tag v-if="row.isDefault" size="small" effect="plain">端默认</el-tag>
          <el-tag v-if="row.isSystem" size="small" type="warning" effect="plain" class="scheme-dim-tag">
            内置
          </el-tag>
          <el-tag v-if="row.status !== 'active'" size="small" type="danger" effect="plain" class="scheme-dim-tag">
            已停用
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="startEdit(row)">编辑</el-button>
          <el-button
            link
            type="danger"
            size="small"
            :disabled="row.isSystem === true"
            @click="remove(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="editing" class="scheme-form">
      <div class="scheme-form-title">{{ form.id ? '编辑方案' : '新增方案' }}</div>
      <el-form label-width="96px" size="small">
        <el-form-item label="方案编码" required>
          <el-input
            v-model="form.schemeCode"
            :disabled="Boolean(form.id)"
            maxlength="64"
            placeholder="字母、数字或下划线，创建后不可修改"
          />
        </el-form-item>
        <el-form-item label="方案名称" required>
          <el-input v-model="form.schemeName" maxlength="128" />
        </el-form-item>
        <el-form-item label="适用端">
          <el-select v-model="form.appliesPortal" clearable placeholder="留空 = 其他端的兜底方案">
            <el-option label="管理后台 (admin)" value="admin" />
            <el-option label="家长端 (parent)" value="parent" />
            <el-option label="学生端 (student)" value="student" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input
            v-model="form.schemeHint"
            type="textarea"
            :rows="2"
            maxlength="500"
            placeholder="展示在角色授权弹窗，帮助操作员理解该方案的口径"
          />
        </el-form-item>
        <el-form-item label="参与维度">
          <el-checkbox-group v-model="form.dimensionKeys">
            <el-checkbox
              v-for="dimension in dimensions"
              :key="dimension.dimensionKey"
              :value="dimension.dimensionKey"
            >
              {{ dimension.dimensionLabel }}
            </el-checkbox>
          </el-checkbox-group>
          <div class="scheme-form-tip">不勾选 = 该方案下的角色不参与任何数据范围维度。</div>
        </el-form-item>
        <el-form-item label="端默认">
          <el-switch v-model="form.isDefault" />
          <span class="scheme-form-tip">同一端只能有一个默认方案，未显式挂方案的角色跟随它。</span>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="active">启用</el-radio>
            <el-radio value="disabled">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
      </el-form>
      <div class="scheme-form-actions">
        <el-button size="small" @click="editing = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="save">保存方案</el-button>
      </div>
    </div>

    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createRoleDataScopeScheme,
  deleteRoleDataScopeScheme,
  fetchRoleDataScopeDimensions,
  fetchRoleDataScopeSchemes,
  updateRoleDataScopeScheme,
} from '@cornerstone/core/api/system'
import type {
  RoleDataScopeDimensionInfo,
  RoleDataScopeScheme,
} from '@cornerstone/core/api/system'
import { toMessage } from './shared'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 方案列表发生变更，宿主可刷新角色授权预览 */
  saved: []
}>()

const schemes = ref<RoleDataScopeScheme[]>([])
const dimensions = ref<RoleDataScopeDimensionInfo[]>([])
const loading = ref(false)
const saving = ref(false)
const errorText = ref('')
const editing = ref(false)

interface SchemeForm {
  id: string
  schemeCode: string
  schemeName: string
  appliesPortal: string
  schemeHint: string
  isDefault: boolean
  status: string
  sortOrder: number
  dimensionKeys: string[]
}

function emptyForm(): SchemeForm {
  return {
    id: '',
    schemeCode: '',
    schemeName: '',
    appliesPortal: '',
    schemeHint: '',
    isDefault: false,
    status: 'active',
    sortOrder: 0,
    dimensionKeys: [],
  }
}

const form = reactive<SchemeForm>(emptyForm())

function portalLabel(portal?: string | null) {
  if (!portal) {
    return '其他端兜底'
  }
  if (portal === 'admin') {
    return '管理后台'
  }
  if (portal === 'parent') {
    return '家长端'
  }
  if (portal === 'student') {
    return '学生端'
  }
  return portal
}

function dimensionLabel(key: string) {
  return dimensions.value.find((item) => item.dimensionKey === key)?.dimensionLabel || key
}

async function load() {
  loading.value = true
  errorText.value = ''
  try {
    const [schemeList, dimensionList] = await Promise.all([
      fetchRoleDataScopeSchemes(),
      fetchRoleDataScopeDimensions(),
    ])
    schemes.value = schemeList
    dimensions.value = dimensionList
  } catch (error) {
    errorText.value = toMessage(error, '数据范围方案加载失败')
  } finally {
    loading.value = false
  }
}

function startCreate() {
  Object.assign(form, emptyForm())
  editing.value = true
}

function startEdit(row: RoleDataScopeScheme) {
  Object.assign(form, {
    id: row.id,
    schemeCode: row.schemeCode,
    schemeName: row.schemeName,
    appliesPortal: row.appliesPortal || '',
    schemeHint: row.schemeHint || '',
    isDefault: row.isDefault === true,
    status: row.status || 'active',
    sortOrder: row.sortOrder ?? 0,
    dimensionKeys: [...row.dimensionKeys],
  })
  editing.value = true
}

async function save() {
  if (!form.schemeCode.trim() || !form.schemeName.trim()) {
    errorText.value = '方案编码和方案名称不能为空'
    return
  }
  saving.value = true
  errorText.value = ''
  const payload = {
    schemeCode: form.schemeCode.trim().toUpperCase(),
    schemeName: form.schemeName.trim(),
    appliesPortal: form.appliesPortal || null,
    schemeHint: form.schemeHint.trim() || null,
    isDefault: form.isDefault,
    status: form.status,
    sortOrder: form.sortOrder,
    dimensionKeys: [...form.dimensionKeys],
  }
  try {
    if (form.id) {
      await updateRoleDataScopeScheme(form.id, payload)
    } else {
      await createRoleDataScopeScheme(payload)
    }
    ElMessage.success('数据范围方案已保存')
    editing.value = false
    await load()
    emit('saved')
  } catch (error) {
    errorText.value = toMessage(error, '保存数据范围方案失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: RoleDataScopeScheme) {
  try {
    await ElMessageBox.confirm(`确定删除方案「${row.schemeName}」？`, '删除方案', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await deleteRoleDataScopeScheme(row.id)
    ElMessage.success('数据范围方案已删除')
    if (form.id === row.id) {
      Object.assign(form, emptyForm())
      editing.value = false
    }
    await load()
    emit('saved')
  } catch (error) {
    errorText.value = toMessage(error, '删除数据范围方案失败')
  }
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      Object.assign(form, emptyForm())
      editing.value = false
      void load()
    }
  }
)
</script>

<style scoped>
.scheme-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 10px;
}

.scheme-toolbar-tip {
  flex: 1 1 auto;
  color: var(--text-faint);
  font-size: 12px;
  line-height: 1.6;
}

.scheme-table {
  max-height: 320px;
}

.scheme-dim-tag {
  margin: 0 4px 2px 0;
}

.scheme-form {
  margin-top: 14px;
  padding: 14px 16px 6px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

.scheme-form-title {
  margin-bottom: 10px;
  font-size: 14px;
  font-weight: 600;
}

.scheme-form-tip {
  margin-left: 8px;
  color: var(--text-faint);
  font-size: 12px;
}

.scheme-form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 10px 0 12px;
}
</style>
