<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="sectionError" class="education-empty">
        {{ sectionError }}
      </article>
      <template v-else>
        <div class="table-toolbar">
          <el-button @click="guideVisible = true">帮助</el-button>
          <el-button
            v-if="permissions.canManageDynamicTables"
            type="primary"
            @click="openCreateDialog"
            >登记动态表</el-button
          >
          <el-button :icon="Refresh" circle :loading="loading" @click="loadRecords" />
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
            <el-table-column
              prop="tableCode"
              label="表编码"
              min-width="150"
              show-overflow-tooltip
              fixed="left"
              sortable
            >
              <template #default="{ row }">
                <code class="dynamic-code">{{ row.tableCode }}</code>
              </template>
            </el-table-column>
            <el-table-column
              prop="tableName"
              label="显示名称"
              min-width="140"
              show-overflow-tooltip
              sortable
            />
            <el-table-column
              prop="physicalTable"
              label="物理表 / 视图"
              min-width="170"
              show-overflow-tooltip
              sortable
            >
              <template #default="{ row }">
                <code class="dynamic-code">{{ row.physicalTable }}</code>
              </template>
            </el-table-column>
            <el-table-column label="对象类型" width="100">
              <template #default="{ row }">
                <el-tag v-if="row.tableKind === 'VIEW_READONLY'" type="warning" size="small"
                  >只读视图</el-tag
                >
                <el-tag v-else type="info" size="small">物理表</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="字段数" width="80" align="right">
              <template #default="{ row }">{{ row.columnCount ?? '—' }}</template>
            </el-table-column>
            <el-table-column label="结构" width="90">
              <template #default="{ row }">
                <el-tooltip
                  v-if="row.schemaError"
                  :content="row.schemaError"
                  placement="top"
                  effect="dark"
                >
                  <el-tag type="danger" size="small">异常</el-tag>
                </el-tooltip>
                <el-tag v-else type="success" size="small">正常</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90" prop="status" sortable>
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)">{{
                  statusLabel(row.status, statusLabelMap)
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column
              prop="remark"
              label="备注"
              min-width="160"
              show-overflow-tooltip
              sortable
            />
            <el-table-column label="登记时间" width="170">
              <template #default="{ row }">{{
                row.createdAt ? formatDateTime(row.createdAt) : '-'
              }}</template>
            </el-table-column>
            <el-table-column
              v-if="permissions.canManageDynamicTables"
              label="操作"
              width="280"
              fixed="right"
            >
              <template #default="{ row }">
                <div class="system-operation-group">
                  <el-button text type="primary" @click="openColumnsDrawer(row)">字段</el-button>
                  <el-button text type="primary" @click="openEditDialog(row)">编辑</el-button>
                  <el-button
                    text
                    :type="row.status === 'active' ? 'warning' : 'success'"
                    @click="toggleStatus(row)"
                    >{{ row.status === 'active' ? '停用' : '启用' }}</el-button
                  >
                  <el-button text type="danger" @click="handleDelete(row)">删除</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <!-- 登记 / 编辑弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '登记动态表' : '编辑动态表登记'"
      width="680px"
    >
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-alert
        v-if="dialogMode === 'create'"
        :title="kindHint"
        type="info"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="对象类型" prop="tableKind">
          <el-radio-group
            v-model="form.tableKind"
            :disabled="dialogMode === 'edit'"
            @change="handleKindChange"
          >
            <el-radio value="TABLE">物理表（动态数据接口读写）</el-radio>
            <el-radio value="VIEW_READONLY">只读视图（通用列表零代码查询）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="form.tableKind === 'VIEW_READONLY' ? '视图' : '物理表'" prop="physicalTable">
          <el-select
            v-model="form.physicalTable"
            :disabled="dialogMode === 'edit'"
            filterable
            clearable
            :loading="availableLoading"
            :placeholder="form.tableKind === 'VIEW_READONLY'
              ? '选择当前库中已建好的视图（须带出 id 稳定键列）'
              : '选择当前库中已建好、且带 13 个系统列的物理表'"
            class="dynamic-select"
            @change="handlePhysicalTableChange"
          >
            <el-option
              v-for="item in selectableTables"
              :key="item.tableName"
              :label="availableLabel(item)"
              :value="item.tableName"
            />
          </el-select>
        </el-form-item>
        <div class="dynamic-form-grid">
          <el-form-item label="表编码" prop="tableCode">
            <el-input
              v-model="form.tableCode"
              :disabled="dialogMode === 'edit'"
              maxlength="64"
              placeholder="如 customer-follow"
            />
          </el-form-item>
          <el-form-item label="显示名称" prop="tableName">
            <el-input v-model="form.tableName" maxlength="128" placeholder="如 客户跟进" />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="选填，例如这张表存什么数据、由谁维护"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">
          {{ dialogMode === 'create' ? '登记' : '保存编辑' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 字段结构抽屉 -->
    <el-drawer v-model="columnsVisible" :title="columnsTitle" size="860px" destroy-on-close>
      <div v-loading="columnsLoading" class="dynamic-columns-body">
        <el-alert
          v-if="columnsError"
          :title="columnsError"
          type="error"
          show-icon
          :closable="false"
        />
        <template v-else>
          <p class="dynamic-columns-tip">
            字段由 INFORMATION_SCHEMA
            实时读取。标记「系统列」的字段由接口托管，新增/编辑时不能直接写。
          </p>
          <el-table :data="columns" border size="small" max-height="calc(100vh - 200px)">
            <el-table-column prop="columnName" label="物理列名" min-width="150" />
            <el-table-column prop="prop" label="字段名" min-width="130" />
            <el-table-column label="显示名称" min-width="120">
              <template #default="{ row }">{{ row.label || '—' }}</template>
            </el-table-column>
            <el-table-column prop="columnType" label="列类型" min-width="130" />
            <el-table-column label="属性" min-width="210">
              <template #default="{ row }">
                <div class="dynamic-tag-group">
                  <el-tag v-if="row.primaryKey" type="warning" size="small">主键</el-tag>
                  <el-tag v-if="row.reserved" type="info" size="small">系统列</el-tag>
                  <el-tag v-if="row.searchable" size="small">可搜索</el-tag>
                  <el-tag v-if="row.sortable" size="small">可排序</el-tag>
                  <el-tag v-if="row.filterable" size="small">可筛选</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="可读写" width="90">
              <template #default="{ row }">
                <el-tag :type="row.supported ? 'success' : 'info'" size="small">{{
                  row.supported ? '是' : '否'
                }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>

    <!-- 帮助弹窗 -->
    <el-dialog v-model="guideVisible" title="动态表登记说明" width="680px">
      <div class="guide-section">
        <h4 class="guide-title">这是什么?</h4>
        <p class="guide-text">
          动态表登记把「已经建好的物理表」映射成一个表编码，通用单表接口才按
          <code>/api/system/dynamic/{表编码}</code>
          提供分页、增删改、批量删除和启停。登记后到「列表配置」里把资源接口指向这个地址，
          不用为这张表写后端接口和前端页面。
        </p>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">登记前要准备什么?</h4>
        <ul class="guide-list">
          <li>物理表已经由管理员建好，业务字段按需要设计。</li>
          <li>
            必须带齐 13 个系统列（主键、状态、审计、启停时间/人、逻辑删除、删除时间/人），
            且建表时显式写 <code>COLLATE=utf8mb4_unicode_ci</code>。
          </li>
          <li>系统只读结构、不建表不改表；缺列或主键不对会直接拒绝登记。</li>
        </ul>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">哪些能改、哪些不能改?</h4>
        <p class="guide-text">
          显示名称和备注随时可改。表编码被接口路径引用、物理表名换了等于换一张表，
          这两项登记后都不可修改；填错了请删除登记后重新登记。
        </p>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">停用和删除有什么区别?</h4>
        <ul class="guide-list">
          <li>停用：通用单表接口不再接受该表编码，已配置页面会报错；重新启用即恢复。</li>
          <li>删除：只删除登记映射，<strong>不会删除物理表，也不会删除数据</strong>。</li>
        </ul>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">行级数据范围怎么配?</h4>
        <p class="guide-text">
          行级数据范围统一在「数据范围配置」页面维护，本页不再重复入口。到该页面选择本表，
          配置维度（所属组织 / 校区 / 班级等）、归属数字列与收窄方式后保存。
          保存后通用单表接口的分页、详情、增删改、批量删除与启停都会按当前登录账号的数据范围过滤；
          未配置的表不做行级过滤。归属列必须是物理表里真实存在的数字列，表里没有时先建列再配置。
        </p>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">只读视图是什么、什么时候登记?</h4>
        <ul class="guide-list">
          <li>
            视图 = 把多表连接写成一条 <code>CREATE VIEW</code> SQL（由会写 SQL 的人准备好），
            登记成 VIEW_READONLY 后，它就成了一张「只读的表」，可配置列表页直接使用，
            <strong>不需要写任何 Java 代码</strong>。
          </li>
          <li>
            编写铁律：每张参与表过滤 <code>deleted = 0</code>；带出
            <code>institution_id</code>（机构收窄用）；带出稳定的 <code>id</code> 列
            （翻页稳定）；可空维表用 <code>LEFT JOIN</code>。
          </li>
          <li>
            视图登记后<strong>不能</strong>在通用数据接口里增删改（接口会直接拒绝）；
            写操作永远走原始单表的既有页面。
          </li>
          <li>
            下一步：到「列表配置」新建资源，<code>query_table</code> 填视图名，
            接口路径填 <code>/system/lists/{资源编码}/page</code>，列/筛选/菜单与单表零区别。
          </li>
        </ul>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">下一步怎么做?</h4>
        <p class="guide-text">
          登记后到「列表配置」新建一条配置，<code>crud_json</code> 的 <code>api.base</code> 填
          <code>/system/dynamic/{表编码}</code>，再建菜单页面即可。 完整链路（建表 → 登记 → 表单 →
          列表 → 菜单 → 授权）见仓库 <code>docs/低代码实战教程-客户跟进.md</code>。
        </p>
      </div>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import {
  createDynamicTable,
  deleteDynamicTable,
  fetchAvailableDynamicTables,
  fetchDynamicTableColumns,
  fetchDynamicTables,
  updateDynamicTable,
  updateDynamicTableStatus,
} from '@cornerstone/core/api/system'
import type {
  DynamicTableAvailable,
  DynamicTableColumn,
  DynamicTableSummary,
} from '@cornerstone/core/api/system'
import {
  ensureStatusDictLoaded,
  statusLabel,
  statusTagType,
  toMessage,
  trimToUndefined,
  useStatusLabelMap,
  useSystemPermissions,
} from './shared'

const permissions = useSystemPermissions()
const statusLabelMap = useStatusLabelMap()

const sectionError = ref('')
const loading = ref(false)
const records = ref<DynamicTableSummary[]>([])

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formError = ref('')
const selectedRecord = ref<DynamicTableSummary | null>(null)
const formRef = ref<FormInstance | null>(null)

const availableLoading = ref(false)
const availableTables = ref<DynamicTableAvailable[]>([])

const columnsVisible = ref(false)
const columnsLoading = ref(false)
const columnsError = ref('')
const columnsTitle = ref('字段结构')
const columns = ref<DynamicTableColumn[]>([])

const guideVisible = ref(false)

const form = reactive({
  tableCode: '',
  tableKind: 'TABLE',
  physicalTable: '',
  tableName: '',
  remark: '',
})

const selectableTables = ref<DynamicTableAvailable[]>([])

/** 登记提示随对象类型切换：物理表看 13 系统列，视图看稳定键铁律 */
const kindHint = computed(() =>
  form.tableKind === 'VIEW_READONLY'
    ? '登记只建立映射，不会创建或修改视图；视图须带出 id 稳定键列（翻页稳定）与 institution_id（机构收窄用）。表编码与视图名登记后不可修改。'
    : '登记只建立映射，不会创建或修改物理表；物理表必须已具备 13 个系统列。表编码与物理表名登记后不可修改。'
)

function availableLabel(item: DynamicTableAvailable) {
  const name = item.tableComment ? `${item.tableName} · ${item.tableComment}` : item.tableName
  return item.view ? `${name}（视图）` : name
}

const formRules: FormRules = {
  physicalTable: [{ required: true, message: '请选择物理表', trigger: 'change' }],
  tableCode: [
    { required: true, whitespace: true, message: '请填写表编码', trigger: 'blur' },
    {
      pattern: /^[a-z][a-z0-9_-]{0,63}$/,
      message: '须以小写字母开头，只能包含小写字母、数字、中划线或下划线，最长 64 位',
      trigger: 'blur',
    },
  ],
  tableName: [{ required: true, whitespace: true, message: '请填写显示名称', trigger: 'blur' }],
}

/* ---------------- 数据加载 ---------------- */

async function loadRecords() {
  loading.value = true
  sectionError.value = ''
  try {
    records.value = await fetchDynamicTables()
  } catch (error) {
    records.value = []
    sectionError.value = toMessage(error, '动态表登记加载失败')
  } finally {
    loading.value = false
  }
}

async function loadAvailableTables() {
  availableLoading.value = true
  try {
    availableTables.value = await fetchAvailableDynamicTables()
  } catch (error) {
    availableTables.value = []
    ElMessage.error(toMessage(error, '可登记物理表加载失败'))
  } finally {
    availableLoading.value = false
  }
}

function refreshSelectableTables() {
  // 已登记的表不再出现在新增下拉里；编辑态要保留当前物理表用于回显；
  // 对象类型过滤：物理表登记只看 BASE TABLE，视图登记只看 VIEW
  const current = form.physicalTable
  const wantView = form.tableKind === 'VIEW_READONLY'
  selectableTables.value = availableTables.value.filter(
    (item) =>
      (!item.registered || item.tableName === current) && (wantView ? item.view : !item.view)
  )
}

/** 切换对象类型时清掉已选对象，避免物理表名残留在视图登记里 */
function handleKindChange() {
  form.physicalTable = ''
  selectableTables.value = []
  void loadAvailableTables().then(refreshSelectableTables)
}

/* ---------------- 打开 / 关闭 ---------------- */

function resetForm() {
  form.tableCode = ''
  form.tableKind = 'TABLE'
  form.physicalTable = ''
  form.tableName = ''
  form.remark = ''
  formError.value = ''
}

function openCreateDialog() {
  dialogMode.value = 'create'
  selectedRecord.value = null
  resetForm()
  dialogVisible.value = true
  void loadAvailableTables().then(refreshSelectableTables)
  void nextTick(() => formRef.value?.clearValidate())
}

function openEditDialog(row: DynamicTableSummary) {
  dialogMode.value = 'edit'
  selectedRecord.value = row
  form.tableCode = row.tableCode
  form.tableKind = row.tableKind === 'VIEW_READONLY' ? 'VIEW_READONLY' : 'TABLE'
  form.physicalTable = row.physicalTable
  form.tableName = row.tableName
  form.remark = row.remark || ''
  formError.value = ''
  selectableTables.value = [
    {
      tableName: row.physicalTable,
      tableComment: null,
      registered: true,
      view: row.tableKind === 'VIEW_READONLY',
    },
  ]
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

/** 选中物理表/视图后带出显示名称与表编码建议值，仍允许手动改 */
function handlePhysicalTableChange(value: string) {
  if (!value || dialogMode.value === 'edit') {
    return
  }
  const table = availableTables.value.find((item) => item.tableName === value)
  if (table?.tableComment) {
    form.tableName = table.tableComment
  }
  if (!form.tableCode) {
    form.tableCode = value.replace(/_/g, '-').toLowerCase()
  }
}

/* ---------------- 提交 ---------------- */

async function submitForm() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }

  submitting.value = true
  formError.value = ''
  try {
    if (dialogMode.value === 'create') {
      await createDynamicTable({
        tableCode: form.tableCode.trim(),
        physicalTable: form.physicalTable,
        tableName: form.tableName.trim(),
        tableKind: form.tableKind,
        remark: trimToUndefined(form.remark),
      })
      ElMessage.success('动态表已登记')
    } else if (selectedRecord.value) {
      await updateDynamicTable(selectedRecord.value.id, {
        tableName: form.tableName.trim(),
        remark: trimToUndefined(form.remark),
      })
      ElMessage.success('动态表登记已更新')
    }
    dialogVisible.value = false
    await loadRecords()
  } catch (error) {
    formError.value = toMessage(
      error,
      dialogMode.value === 'create' ? '登记动态表失败' : '保存动态表登记失败'
    )
  } finally {
    submitting.value = false
  }
}

/* ---------------- 启停 / 删除 ---------------- */

async function toggleStatus(row: DynamicTableSummary) {
  const nextStatus = row.status === 'active' ? 'disabled' : 'active'
  const action = nextStatus === 'active' ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      nextStatus === 'active'
        ? `确定启用「${row.tableName}」吗?启用后通用单表接口恢复接受该表编码。`
        : `确定停用「${row.tableName}」吗?停用后通用单表接口将拒绝该表编码，已配置页面会报错。`,
      `${action}确认`,
      { confirmButtonText: action, cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  try {
    await updateDynamicTableStatus(row.id, nextStatus)
    ElMessage.success(`已${action}`)
    await loadRecords()
  } catch (error) {
    ElMessage.error(toMessage(error, `${action}失败`))
  }
}

async function handleDelete(row: DynamicTableSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除「${row.tableName}」的登记吗?只删除登记映射，不会删除物理表，也不会删除数据。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  try {
    await deleteDynamicTable(row.id)
    ElMessage.success('动态表登记已删除')
    await loadRecords()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除动态表登记失败'))
  }
}

/* ---------------- 字段结构 ---------------- */

async function openColumnsDrawer(row: DynamicTableSummary) {
  columnsTitle.value = `字段结构 · ${row.tableName}（${row.physicalTable}）`
  columns.value = []
  columnsError.value = ''
  columnsVisible.value = true
  columnsLoading.value = true
  try {
    columns.value = await fetchDynamicTableColumns(row.id)
  } catch (error) {
    columnsError.value = toMessage(error, '字段结构加载失败')
  } finally {
    columnsLoading.value = false
  }
}

onMounted(async () => {
  await Promise.allSettled([ensureStatusDictLoaded(), loadRecords()])
})

watch(dialogVisible, (visible) => {
  if (!visible) {
    formError.value = ''
  }
})
</script>

<style scoped>
.dynamic-code {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.dynamic-form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 16px;
}

.dynamic-select {
  width: 100%;
}

.dynamic-tag-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.dynamic-columns-body {
  min-height: 120px;
}

.dynamic-columns-tip {
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.guide-section {
  margin-bottom: 18px;
}

.guide-title {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tint-ink);
}

.guide-text {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.guide-text code {
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 5px;
  font-size: 12px;
}

.guide-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
  color: var(--text-primary);
}
</style>
