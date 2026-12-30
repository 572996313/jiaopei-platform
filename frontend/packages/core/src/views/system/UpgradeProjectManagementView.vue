<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="sectionError" class="education-empty">
        {{ sectionError }}
      </article>
      <template v-else>
        <div class="table-toolbar">
          <el-button v-if="canManage" type="primary" @click="openCreate">新增项目</el-button>
          <el-input
            v-model="keyword"
            placeholder="搜索项目编码 / 名称"
            clearable
            class="upgrade-filter-input"
            @keyup.enter="loadProjects"
            @clear="loadProjects"
          />
          <el-select
            v-model="statusFilter"
            placeholder="全部状态"
            clearable
            class="upgrade-filter-select"
            @change="loadProjects"
          >
            <el-option
              v-for="option in statusOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button :icon="Search" @click="loadProjects">查询</el-button>
          <el-button :icon="Refresh" circle :loading="loading" @click="loadProjects" />
          <NoteHint label="项目台账怎么用" :width="760">
            <p>
              项目台账登记每一个要升级的客户项目，以及它当前已执行到的
              <b>app 轨 / core 轨迁移版本</b>。项目库离线，系统不直连探测；当前版本按项目库
              flyway_schema_history 人工登记，升级工单验收通过时由系统自动回写。
            </p>
            <p>
              <b>偏差登记</b>记录项目上对产品资产做过的手工改动（改过的表结构、改过的种子配置、
              fork 过的代码）。升级工单核对 [SEED]/[FIX]/[BREAK] 清单时逐条对照这份台账——
              台账会漏记，但比没有强。
            </p>
            <p>新增项目后，到「升级工单」页选项目与目标版本建单，按版本区间自动生成核对清单。</p>
          </NoteHint>
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="projects"
            border
            row-key="id"
            highlight-current-row
            v-loading="loading"
            :height="height"
            empty-text="暂无项目，点击「新增项目」登记第一个要升级的项目"
          >
            <el-table-column
              prop="projectCode"
              label="项目编码"
              min-width="150"
              show-overflow-tooltip
              fixed="left"
              sortable
            >
              <template #default="{ row }">
                <code class="upgrade-code">{{ row.projectCode }}</code>
              </template>
            </el-table-column>
            <el-table-column
              prop="projectName"
              label="项目名称"
              min-width="170"
              show-overflow-tooltip
              sortable
            />
            <el-table-column label="当前 app 轨版本" width="130" align="center" sortable prop="appVersion">
              <template #default="{ row }">
                <span>{{ row.appVersion > 0 ? `V${row.appVersion}` : '未登记' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="当前 core 轨版本" width="130" align="center" sortable prop="coreVersion">
              <template #default="{ row }">
                <span>{{ row.coreVersion > 0 ? `V${row.coreVersion}` : '未登记' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="最近升级验收" width="170">
              <template #default="{ row }">
                {{ row.lastUpgradeAt ? formatDateTime(row.lastUpgradeAt) : '未验收过' }}
              </template>
            </el-table-column>
            <el-table-column label="偏差登记" width="110" align="center">
              <template #default="{ row }">
                <el-button
                  text
                  type="primary"
                  :title="'查看 / 维护项目偏差登记'"
                  @click="openDeviations(row)"
                >
                  {{ row.deviationCount }} 条
                </el-button>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)">{{
                  statusLabel(row.status, statusLabelMap)
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
            <el-table-column label="登记时间" width="170">
              <template #default="{ row }">{{
                row.createdAt ? formatDateTime(row.createdAt) : '-'
              }}</template>
            </el-table-column>
            <el-table-column v-if="canManage" label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <div class="system-operation-group">
                  <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
                  <el-button text type="danger" @click="handleDelete(row)">删除</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <!-- 新建 / 编辑项目 -->
    <el-dialog
      v-model="editorVisible"
      :title="editorMode === 'create' ? '新增项目' : '编辑项目'"
      width="820px"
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
        <div class="upgrade-form-grid">
          <el-form-item label="项目编码" prop="projectCode">
            <el-input v-model="form.projectCode" maxlength="64" placeholder="如：px-school-a" />
          </el-form-item>
          <el-form-item label="项目名称" prop="projectName">
            <el-input v-model="form.projectName" maxlength="128" placeholder="如：某某培训学校" />
          </el-form-item>
          <el-form-item label="当前 app 轨版本">
            <el-input-number v-model="form.appVersion" :min="0" controls-position="right" />
            <div class="upgrade-form-hint">项目库已执行到的 app 轨最大迁移版本号，0 表示未登记</div>
          </el-form-item>
          <el-form-item label="当前 core 轨版本">
            <el-input-number v-model="form.coreVersion" :min="0" controls-position="right" />
            <div class="upgrade-form-hint">项目库已执行到的 core 轨最大迁移版本号，0 表示未登记</div>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" class="upgrade-form-full">
              <el-option
                v-for="option in statusOptions"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="项目环境、联系人等说明"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <!-- 项目偏差登记 -->
    <el-dialog
      v-model="deviationVisible"
      :title="`偏差登记 - ${activeProject?.projectName || ''}`"
      width="1100px"
      top="5vh"
      destroy-on-close
    >
      <el-alert
        v-if="deviationError"
        :title="deviationError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <div v-if="activeProject" class="upgrade-deviation-summary">
        <span>
          项目编码 <code class="upgrade-code">{{ activeProject.projectCode }}</code>
        </span>
        <span>当前 app 轨版本：{{ activeProject.appVersion > 0 ? `V${activeProject.appVersion}` : '未登记' }}</span>
        <span>当前 core 轨版本：{{ activeProject.coreVersion > 0 ? `V${activeProject.coreVersion}` : '未登记' }}</span>
      </div>

      <div v-if="canManage" class="upgrade-deviation-add">
        <el-select v-model="deviationForm.deviationType" class="upgrade-deviation-type">
          <el-option label="表结构" value="SCHEMA" />
          <el-option label="配置" value="CONFIG" />
          <el-option label="代码" value="CODE" />
        </el-select>
        <el-input
          v-model="deviationForm.targetName"
          placeholder="偏差对象：表名 / 配置项 / 模块名"
          maxlength="191"
          class="upgrade-deviation-target"
        />
        <el-input
          v-model="deviationForm.description"
          placeholder="偏差说明：改了什么、为什么"
          maxlength="500"
          class="upgrade-deviation-desc"
        />
        <el-button type="primary" :loading="deviationSaving" @click="handleAddDeviation">
          添加偏差
        </el-button>
      </div>

      <el-table
        :data="deviations"
        border
        row-key="id"
        v-loading="deviationLoading"
        max-height="420"
        empty-text="还没有登记偏差；项目上改过表结构、种子配置或代码时请在这里登记"
      >
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag :type="deviationTypeMeta(row.deviationType).type" size="small">
              {{ deviationTypeMeta(row.deviationType).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="targetName" label="偏差对象" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <code class="upgrade-code">{{ row.targetName }}</code>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="偏差说明" min-width="320" show-overflow-tooltip />
        <el-table-column label="登记时间" width="170">
          <template #default="{ row }">{{
            row.createdAt ? formatDateTime(row.createdAt) : '-'
          }}</template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button text type="danger" @click="handleDeleteDeviation(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, onMounted, reactive, ref } from 'vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  createUpgradeDeviation,
  createUpgradeProject,
  deleteUpgradeDeviation,
  deleteUpgradeProject,
  fetchUpgradeDeviations,
  fetchUpgradeProjects,
  updateUpgradeProject,
} from '@cornerstone/core/api/system'
import type {
  UpgradeDeviation,
  UpgradeDeviationType,
  UpgradeProject,
} from '@cornerstone/core/api/system'
import {
  statusLabel,
  statusTagType,
  toMessage,
  useStatusLabelMap,
  useStatusOptions,
} from './shared'

const auth = useAuthStore()
const canManage = computed(() => auth.hasFeature('upgrade-project-manage'))
const statusOptions = useStatusOptions()
const statusLabelMap = useStatusLabelMap()

const sectionError = ref('')
const loading = ref(false)
const projects = ref<UpgradeProject[]>([])
const keyword = ref('')
const statusFilter = ref('')

async function loadProjects() {
  loading.value = true
  sectionError.value = ''
  try {
    projects.value = await fetchUpgradeProjects({
      keyword: keyword.value.trim() || undefined,
      status: statusFilter.value || undefined,
    })
  } catch (error) {
    projects.value = []
    sectionError.value = toMessage(error, '项目台账加载失败')
  } finally {
    loading.value = false
  }
}

// ---------------------------------------------------------------- 新建 / 编辑项目

const editorVisible = ref(false)
const editorMode = ref<'create' | 'edit'>('create')
const editorError = ref('')
const editingId = ref('')
const saving = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  projectCode: '',
  projectName: '',
  appVersion: 0,
  coreVersion: 0,
  status: 'active',
  remark: '',
})

const rules: FormRules = {
  projectCode: [{ required: true, message: '请填写项目编码', trigger: 'blur' }],
  projectName: [{ required: true, message: '请填写项目名称', trigger: 'blur' }],
}

function openCreate() {
  editorMode.value = 'create'
  editingId.value = ''
  editorError.value = ''
  form.projectCode = ''
  form.projectName = ''
  form.appVersion = 0
  form.coreVersion = 0
  form.status = 'active'
  form.remark = ''
  editorVisible.value = true
}

function openEdit(row: UpgradeProject) {
  editorMode.value = 'edit'
  editingId.value = row.id
  editorError.value = ''
  form.projectCode = row.projectCode
  form.projectName = row.projectName
  form.appVersion = row.appVersion
  form.coreVersion = row.coreVersion
  form.status = row.status || 'active'
  form.remark = row.remark || ''
  editorVisible.value = true
}

async function handleSave() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  editorError.value = ''
  const payload = {
    projectCode: form.projectCode.trim(),
    projectName: form.projectName.trim(),
    appVersion: form.appVersion,
    coreVersion: form.coreVersion,
    status: form.status,
    // 备注用空串而不是 undefined：updateById 忽略 null，发 undefined 时清空备注不会落库
    remark: form.remark.trim(),
  }
  try {
    if (editorMode.value === 'create') {
      await createUpgradeProject(payload)
      ElMessage.success('项目已创建')
    } else {
      await updateUpgradeProject(editingId.value, payload)
      ElMessage.success('项目已保存')
    }
    editorVisible.value = false
    await loadProjects()
  } catch (error) {
    editorError.value = toMessage(error, '保存项目失败')
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: UpgradeProject) {
  try {
    await ElMessageBox.confirm(
      `确定删除项目「${row.projectName}（${row.projectCode}）」吗？它的偏差登记会一并删除；` +
        '存在进行中的升级工单时不能删除。',
      '删除项目',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteUpgradeProject(row.id)
    ElMessage.success('项目已删除')
    await loadProjects()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除项目失败'))
  }
}

// ---------------------------------------------------------------- 偏差登记

const deviationVisible = ref(false)
const deviationLoading = ref(false)
const deviationSaving = ref(false)
const deviationError = ref('')
const activeProject = ref<UpgradeProject | null>(null)
const deviations = ref<UpgradeDeviation[]>([])
const deviationForm = reactive<{
  deviationType: UpgradeDeviationType
  targetName: string
  description: string
}>({
  deviationType: 'SCHEMA',
  targetName: '',
  description: '',
})

function deviationTypeMeta(type: string): {
  label: string
  type: 'warning' | 'danger' | 'info'
} {
  if (type === 'SCHEMA') {
    return { label: '表结构', type: 'warning' }
  }
  if (type === 'CONFIG') {
    return { label: '配置', type: 'info' }
  }
  if (type === 'CODE') {
    return { label: '代码', type: 'danger' }
  }
  return { label: type, type: 'info' }
}

async function loadDeviations() {
  if (!activeProject.value) {
    return
  }
  deviationLoading.value = true
  deviationError.value = ''
  try {
    deviations.value = await fetchUpgradeDeviations(activeProject.value.id)
  } catch (error) {
    deviations.value = []
    deviationError.value = toMessage(error, '偏差登记加载失败')
  } finally {
    deviationLoading.value = false
  }
}

async function openDeviations(row: UpgradeProject) {
  activeProject.value = row
  deviationForm.deviationType = 'SCHEMA'
  deviationForm.targetName = ''
  deviationForm.description = ''
  deviationError.value = ''
  deviations.value = []
  deviationVisible.value = true
  await loadDeviations()
}

async function handleAddDeviation() {
  if (!activeProject.value) {
    return
  }
  if (!deviationForm.targetName.trim()) {
    ElMessage.warning('请填写偏差对象（表名 / 配置项 / 模块名）')
    return
  }
  deviationSaving.value = true
  deviationError.value = ''
  try {
    await createUpgradeDeviation(activeProject.value.id, {
      deviationType: deviationForm.deviationType,
      targetName: deviationForm.targetName.trim(),
      description: deviationForm.description.trim() || undefined,
    })
    ElMessage.success('偏差已登记')
    deviationForm.targetName = ''
    deviationForm.description = ''
    await loadDeviations()
    await loadProjects()
  } catch (error) {
    deviationError.value = toMessage(error, '登记偏差失败')
  } finally {
    deviationSaving.value = false
  }
}

async function handleDeleteDeviation(row: UpgradeDeviation) {
  if (!activeProject.value) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定删除偏差登记「${row.targetName}」吗？`,
      '删除偏差登记',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteUpgradeDeviation(activeProject.value.id, row.id)
    ElMessage.success('偏差登记已删除')
    await loadDeviations()
    await loadProjects()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除偏差登记失败'))
  }
}

onMounted(() => {
  void loadProjects()
})
</script>

<style scoped>
.upgrade-filter-input {
  width: 220px;
}

.upgrade-filter-select {
  width: 140px;
}

.upgrade-code {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.upgrade-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.upgrade-form-full {
  width: 100%;
}

.upgrade-form-hint {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-deviation-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-deviation-add {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.upgrade-deviation-type {
  width: 120px;
  flex: none;
}

.upgrade-deviation-target {
  width: 260px;
  flex: none;
}

.upgrade-deviation-desc {
  flex: 1;
}
</style>
