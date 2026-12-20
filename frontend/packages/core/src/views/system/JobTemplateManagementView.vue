<template>
  <section class="education-page job-template-page">
    <div class="table-toolbar">
      <el-button type="primary" @click="openCreate">新增岗位模板</el-button>
      <NoteHint label="岗位模板怎么用" :width="720">
        <p>
          岗位模板把一类岗位常用的<b>页面、功能与数据范围</b>预先配好。建角色后，在角色管理的
          「套用岗位模板」里一键套用，业务员不需要逐项理解权限码。
        </p>
        <p>
          模板里的数据范围只支持不需要选节点的档位（如「全部班级」「本人任教班级」）；
          需要指定具体班级/部门的，请套用后到角色的「配置数据范围」里补充自定义范围。
        </p>
        <p>
          内置模板由系统启动时维护，不能删除；如不再使用请改为停用。
        </p>
      </NoteHint>
    </div>

    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <TableFillBox v-slot="{ height }">
      <el-table
        :data="templates"
        v-loading="loading"
        border
        row-key="id"
        :height="height"
        empty-text="暂无岗位模板，点击「新增岗位模板」开始维护"
      >
        <el-table-column label="模板名称" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="job-template-name-cell">
              <strong>{{ row.templateName }}</strong>
              <el-tag v-if="row.builtIn" size="small" type="info" effect="plain">内置</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="templateCode" label="模板编码" width="160" show-overflow-tooltip />
        <el-table-column prop="description" label="说明" min-width="280" show-overflow-tooltip />
        <el-table-column label="数据范围" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="!row.scopes.length" class="job-template-muted">默认全部</span>
            <span v-else>
              {{ row.scopes.map((scope: JobTemplateScope) => `${scope.dimensionLabel}：${scope.scopeLabel}`).join('；') }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="内容" width="150">
          <template #default="{ row }">
            {{ row.menuIds.length }} 页 / {{ row.featureIds.length }} 项功能
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : 'info'" effect="plain">
              {{ row.status === 'active' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortNo" label="排序" width="80" sortable />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <div class="system-operation-group">
              <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button
                text
                type="danger"
                :disabled="row.builtIn"
                :title="row.builtIn ? '内置岗位模板不允许删除，请改为停用' : '删除模板'"
                @click="handleDelete(row)"
                >删除</el-button
              >
            </div>
          </template>
        </el-table-column>
      </el-table>
    </TableFillBox>

    <el-dialog
      v-model="editorVisible"
      :title="editorMode === 'create' ? '新增岗位模板' : '编辑岗位模板'"
      width="1200px"
      top="4vh"
      destroy-on-close
    >
      <el-alert
        v-if="editorError"
        :title="editorError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="job-template-basic-grid">
          <el-form-item label="模板编码" prop="templateCode">
            <el-input
              v-model="form.templateCode"
              maxlength="64"
              placeholder="如：teacher、front_desk"
              :disabled="editorMode === 'edit' && editingBuiltIn"
            />
          </el-form-item>
          <el-form-item label="模板名称" prop="templateName">
            <el-input
              v-model="form.templateName"
              maxlength="128"
              placeholder="如：授课教师、前台"
            />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" class="job-template-status-select">
              <el-option label="启用" value="active" />
              <el-option label="停用" value="disabled" />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="form.sortNo" :min="0" :step="10" controls-position="right" />
          </el-form-item>
        </div>
        <el-form-item label="模板说明">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="用业务语言说明这个岗位能做什么、能看到哪些数据，会展示在套用弹窗里"
          />
        </el-form-item>

        <div class="job-template-section">
          <div class="job-template-section-title">
            <span>页面与功能</span>
            <span class="job-template-muted">
              已选 {{ form.menuIds.length }} 个页面、{{ form.featureIds.length }} 项功能
            </span>
          </div>
          <div class="job-template-picker">
            <aside class="job-template-pages">
              <el-input v-model="pageKeyword" placeholder="搜索页面名称" clearable size="small" />
              <div class="job-template-page-list">
                <template v-for="group in filteredPageGroups" :key="group.id">
                  <div v-if="!isStandaloneGroup(group)" class="job-template-group">
                    {{ group.name }}
                  </div>
                  <div
                    v-for="page in group.pages"
                    :key="page.menuId"
                    class="job-template-page-item"
                    :class="{
                      'is-active': page.menuId === activePageId,
                      'is-child': !isStandaloneGroup(group),
                    }"
                    role="button"
                    tabindex="0"
                    @click="activePageId = page.menuId"
                    @keydown.enter="activePageId = page.menuId"
                  >
                    <el-checkbox
                      :model-value="form.menuIds.includes(page.menuId)"
                      @click.stop
                      @change="togglePage(page, $event as boolean)"
                    />
                    <span class="job-template-page-name" :title="page.menuName">
                      {{ page.menuName }}
                    </span>
                    <el-tag v-if="page.features.length === 0" size="small" type="info" effect="plain">
                      只读
                    </el-tag>
                  </div>
                </template>
                <div v-if="filteredPageGroups.length === 0" class="job-template-empty">
                  没有匹配的页面
                </div>
              </div>
            </aside>
            <section class="job-template-features">
              <template v-if="activePage">
                <div class="job-template-features-head">
                  <b>{{ activePage.menuName }}</b>
                  <span v-if="!form.menuIds.includes(activePage.menuId)" class="job-template-muted">
                    请先勾选左侧页面
                  </span>
                </div>
                <div v-if="activePage.features.length === 0" class="job-template-empty">
                  本页暂未维护功能；勾选页面即可授予进入权限。
                </div>
                <div v-else class="job-template-feature-list">
                  <div v-for="feature in activePage.features" :key="feature.id" class="job-template-feature">
                    <el-checkbox
                      :model-value="form.featureIds.includes(feature.id)"
                      :disabled="!form.menuIds.includes(activePage.menuId) || feature.status !== 'active'"
                      @change="toggleFeature(feature, $event as boolean)"
                    >
                      {{ feature.featureName }}
                    </el-checkbox>
                    <div v-if="feature.description" class="job-template-feature-desc">
                      {{ feature.description }}
                    </div>
                  </div>
                </div>
              </template>
              <div v-else class="job-template-empty">请选择左侧页面</div>
            </section>
          </div>
        </div>

        <div class="job-template-section">
          <div class="job-template-section-title">
            <span>数据范围</span>
            <span class="job-template-muted">
              只提供不需要选择节点的档位；未涉及的维度套用后按全部处理
            </span>
          </div>
          <div v-if="scopeOptions.length" class="job-template-scopes">
            <div v-for="option in scopeOptions" :key="option.dimensionKey" class="job-template-scope">
              <div class="job-template-scope-label">{{ option.dimensionLabel }}</div>
              <el-radio-group v-model="form.scopes[option.dimensionKey]" size="small">
                <el-radio v-for="level in option.levels" :key="level.code" :value="level.code">
                  {{ level.label }}
                </el-radio>
              </el-radio-group>
              <div v-if="selectedHint(option)" class="job-template-muted">
                {{ selectedHint(option) }}
              </div>
            </div>
          </div>
          <div v-else class="job-template-empty">当前没有可配置的数据范围维度</div>
        </div>

        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            maxlength="500"
            show-word-limit
            placeholder="可选，只给管理员看"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存岗位模板</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  createJobTemplate,
  deleteJobTemplate,
  fetchFeaturePages,
  fetchJobTemplateScopeOptions,
  fetchJobTemplates,
  updateJobTemplate,
} from '@cornerstone/core/api/system'
import type {
  FeaturePage,
  FeatureView,
  JobTemplate,
  JobTemplateScope,
  JobTemplateScopeOption,
  JobTemplateSavePayload,
  RoleDataScopeLevelCode,
} from '@cornerstone/core/api/system'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { toMessage } from './shared'

const loading = ref(false)
const saving = ref(false)
const errorText = ref('')
const templates = ref<JobTemplate[]>([])
const pages = ref<FeaturePage[]>([])
const scopeOptions = ref<JobTemplateScopeOption[]>([])

const editorVisible = ref(false)
const editorMode = ref<'create' | 'edit'>('create')
const editorError = ref('')
const editingId = ref('')
const editingBuiltIn = ref(false)
const activePageId = ref('')
const pageKeyword = ref('')
const formRef = ref<FormInstance>()

interface EditorForm {
  templateCode: string
  templateName: string
  description: string
  status: string
  sortNo: number
  remark: string
  menuIds: string[]
  featureIds: string[]
  scopes: Record<string, RoleDataScopeLevelCode>
}

const form = reactive<EditorForm>({
  templateCode: '',
  templateName: '',
  description: '',
  status: 'active',
  sortNo: 0,
  remark: '',
  menuIds: [],
  featureIds: [],
  scopes: {},
})

const rules: FormRules = {
  templateCode: [{ required: true, message: '请填写模板编码', trigger: 'blur' }],
  templateName: [{ required: true, message: '请填写模板名称', trigger: 'blur' }],
}

interface FeaturePageGroup {
  id: string
  name: string
  pages: FeaturePage[]
}

const filteredPageGroups = computed<FeaturePageGroup[]>(() => {
  const keyword = pageKeyword.value.trim().toLowerCase()
  const groups: FeaturePageGroup[] = []
  for (const page of pages.value) {
    if (
      keyword &&
      !page.menuName.toLowerCase().includes(keyword) &&
      !page.menuCode.toLowerCase().includes(keyword)
    ) {
      continue
    }
    const groupId = page.groupId || page.menuId
    const current = groups[groups.length - 1]
    if (current && current.id === groupId) {
      current.pages.push(page)
      continue
    }
    groups.push({
      id: groupId,
      name: page.groupName || page.menuName,
      pages: [page],
    })
  }
  return groups
})

function isStandaloneGroup(group: FeaturePageGroup) {
  return group.pages.length === 1 && group.pages[0].menuId === group.id
}

const activePage = computed<FeaturePage | null>(() => {
  const found = pages.value.find((page) => page.menuId === activePageId.value)
  return found ?? pages.value[0] ?? null
})

function selectedHint(option: JobTemplateScopeOption) {
  const code = form.scopes[option.dimensionKey]
  return option.levels.find((level) => level.code === code)?.hint || ''
}

function defaultScopes(): Record<string, RoleDataScopeLevelCode> {
  const scopes: Record<string, RoleDataScopeLevelCode> = {}
  for (const option of scopeOptions.value) {
    scopes[option.dimensionKey] = 'ALL'
  }
  return scopes
}

async function loadTemplates() {
  loading.value = true
  errorText.value = ''
  try {
    templates.value = await fetchJobTemplates()
  } catch (error) {
    errorText.value = toMessage(error, '岗位模板加载失败')
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  try {
    const [pageResult, scopeResult] = await Promise.all([
      fetchFeaturePages(),
      fetchJobTemplateScopeOptions(),
    ])
    pages.value = pageResult
    scopeOptions.value = scopeResult
  } catch (error) {
    errorText.value = toMessage(error, '页面与数据范围选项加载失败')
  }
}

function openCreate() {
  editorMode.value = 'create'
  editingId.value = ''
  editingBuiltIn.value = false
  editorError.value = ''
  form.templateCode = ''
  form.templateName = ''
  form.description = ''
  form.status = 'active'
  form.sortNo = templates.value.length * 10 + 10
  form.remark = ''
  form.menuIds = []
  form.featureIds = []
  form.scopes = defaultScopes()
  pageKeyword.value = ''
  activePageId.value = pages.value[0]?.menuId || ''
  editorVisible.value = true
}

function openEdit(row: JobTemplate) {
  editorMode.value = 'edit'
  editingId.value = row.id
  editingBuiltIn.value = row.builtIn === true
  editorError.value = ''
  form.templateCode = row.templateCode
  form.templateName = row.templateName
  form.description = row.description || ''
  form.status = row.status || 'active'
  form.sortNo = row.sortNo ?? 0
  form.remark = row.remark || ''
  form.menuIds = [...row.menuIds]
  form.featureIds = [...row.featureIds]
  const scopes = defaultScopes()
  for (const scope of row.scopes) {
    if (scope.dimensionKey in scopes) {
      scopes[scope.dimensionKey] = scope.scopeLevel
    }
  }
  form.scopes = scopes
  pageKeyword.value = ''
  activePageId.value = form.menuIds[0] || pages.value[0]?.menuId || ''
  editorVisible.value = true
}

function togglePage(page: FeaturePage, checked: boolean) {
  if (checked) {
    if (!form.menuIds.includes(page.menuId)) {
      form.menuIds = [...form.menuIds, page.menuId]
    }
    return
  }
  form.menuIds = form.menuIds.filter((id) => id !== page.menuId)
  const pageFeatureIds = new Set(page.features.map((feature) => feature.id))
  form.featureIds = form.featureIds.filter((id) => !pageFeatureIds.has(id))
}

function toggleFeature(feature: FeatureView, checked: boolean) {
  if (checked) {
    if (!form.featureIds.includes(feature.id)) {
      form.featureIds = [...form.featureIds, feature.id]
    }
    return
  }
  form.featureIds = form.featureIds.filter((id) => id !== feature.id)
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  editorError.value = ''
  const payload: JobTemplateSavePayload = {
    templateCode: form.templateCode.trim(),
    templateName: form.templateName.trim(),
    description: form.description.trim() || undefined,
    sortNo: form.sortNo,
    status: form.status,
    remark: form.remark.trim() || undefined,
    menuIds: [...form.menuIds],
    featureIds: [...form.featureIds],
    scopes: scopeOptions.value.map((option) => ({
      dimensionKey: option.dimensionKey,
      scopeLevel: form.scopes[option.dimensionKey] || 'ALL',
    })),
  }
  try {
    if (editorMode.value === 'create') {
      await createJobTemplate(payload)
      ElMessage.success('岗位模板已创建')
    } else {
      await updateJobTemplate(editingId.value, payload)
      ElMessage.success('岗位模板已保存')
    }
    editorVisible.value = false
    await loadTemplates()
  } catch (error) {
    editorError.value = toMessage(error, '保存岗位模板失败')
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: JobTemplate) {
  try {
    await ElMessageBox.confirm(
      `确定删除岗位模板「${row.templateName}」吗？已套用该模板的角色不受影响。`,
      '删除岗位模板',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteJobTemplate(row.id)
    ElMessage.success('岗位模板已删除')
    await loadTemplates()
  } catch (error) {
    errorText.value = toMessage(error, '删除岗位模板失败')
  }
}

onMounted(() => {
  void loadOptions()
  void loadTemplates()
})
</script>

<style scoped>
.job-template-name-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.job-template-muted {
  color: var(--text-faint);
  font-size: 12px;
}

.job-template-basic-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.job-template-status-select {
  width: 100%;
}

.job-template-section {
  margin: 4px 0 16px;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

.job-template-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
}

.job-template-picker {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 12px;
  min-height: 320px;
}

.job-template-pages {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.job-template-page-list {
  flex: 1;
  max-height: 360px;
  overflow-y: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  padding: 4px;
}

.job-template-group {
  padding: 6px 8px 2px;
  font-size: 12px;
  color: var(--text-faint);
}

.job-template-page-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 8px;
  border-radius: 4px;
  cursor: pointer;
}

.job-template-page-item.is-child {
  padding-left: 20px;
}

.job-template-page-item.is-active {
  background: var(--el-color-primary-light-9);
}

.job-template-page-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
}

.job-template-features {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  max-height: 360px;
  overflow-y: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  padding: 10px 12px;
}

.job-template-features-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.job-template-feature-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.job-template-feature-desc {
  margin-left: 24px;
  font-size: 12px;
  color: var(--text-faint);
}

.job-template-scopes {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.job-template-scope {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.job-template-scope-label {
  font-size: 13px;
  font-weight: 600;
}

.job-template-empty {
  padding: 14px 12px;
  color: var(--text-faint);
  font-size: 13px;
  text-align: center;
}
</style>
