<template>
  <section class="education-page">
    <article v-if="pageError" class="panel-card">
      <el-alert :title="pageError" type="error" show-icon :closable="false" />
    </article>

    <!-- 名册只管"班里有哪些人"：口径说明收进「帮助」，不在工具栏常驻 -->
    <div class="table-toolbar">
      <el-button v-permission="'education:class:write'" type="primary" @click="openDialog"
        >新增入班</el-button
      >
      <el-button v-permission="'education:class:write'" :icon="Upload" @click="importVisible = true"
        >批量分班</el-button
      >
      <!-- 留在本页的动作放刷新圆圈左侧；会跳走的入口才放右侧 -->
      <el-button @click="helpVisible = true">帮助</el-button>
      <el-button :icon="Refresh" circle :loading="loading" @click="refreshAll" />
    </div>

    <!-- 统一筛选栏:校区范围在横幅那颗芯片上选,本页只按它筛名册;控件都不自动触发,点「查询」才重拉 -->
    <FilterBar :loading="tableLoading" @query="applyFilters" @reset="resetFilters">
      <span class="filter-bar-group">
        <span class="filter-bar-group-label">班级</span>
        <ClassSelect
          v-model="classId"
          :institution-id="institutionId"
          :campus-id="campusId"
          placeholder="全部班级"
        />
      </span>
      <span class="filter-bar-group">
        <span class="filter-bar-group-label">学员</span>
        <StudentSelect
          v-model="studentId"
          :institution-id="institutionId"
          placeholder="姓名或学号"
        />
      </span>
      <span class="filter-bar-group">
        <span class="filter-bar-group-label">姓名模糊</span>
        <el-input
          v-model="studentNameKeyword"
          class="roster-filter-control"
          placeholder="输入姓名片段"
          clearable
          @keyup.enter="applyFilters"
        />
      </span>
      <span class="filter-bar-group">
        <span class="filter-bar-group-label">来源渠道</span>
        <el-select
          v-model="channelFilter"
          class="roster-filter-control"
          placeholder="全部渠道"
          multiple
          collapse-tags
          collapse-tags-tooltip
          clearable
        >
          <el-option
            v-for="item in channelOptions"
            :key="item.itemValue"
            :label="item.itemName"
            :value="item.itemValue"
          />
        </el-select>
      </span>
      <span class="filter-bar-group">
        <span class="filter-bar-group-label">入班日期</span>
        <el-date-picker
          v-model="joinedAtRange"
          class="roster-filter-control"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
        />
      </span>
    </FilterBar>

    <article class="panel-card education-panel roster-panel">
      <TableFillBox v-slot="{ height }">
        <el-table
          ref="rosterTableRef"
          :data="records"
          border
          row-key="id"
          highlight-current-row
          v-loading="tableLoading"
          :height="height"
          :empty-text="tableLoading ? '' : '当前筛选范围下暂无班级学员关系。'"
          :cell-class-name="rosterSort.cellClass"
          @sort-change="rosterSort.onSortChange"
        >
          <el-table-column label="班级" min-width="180" fixed="left">
            <template #default="{ row }">
              {{ classLabel(row) }}
            </template>
          </el-table-column>
          <el-table-column label="课程 / 班型" min-width="220">
            <template #default="{ row }">
              <div class="class-inline-meta">
                <span>{{ formatCourse(row.courseId) }}</span>
                <span>{{ formatClassType(row.classTypeId) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="学员" min-width="180">
            <template #default="{ row }">
              {{ studentLabel(row) }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120" prop="status" sortable="custom">
            <template #default="{ row }">
              <el-tag :type="classStudentTagType(row.status)">
                {{ classStudentStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="channel" label="来源渠道" width="140" sortable="custom">
            <template #default="{ row }">{{ enrollmentChannelLabel(row.channel) }}</template>
          </el-table-column>
          <el-table-column prop="joinedAt" label="入班日期" width="140" sortable="custom" />
          <el-table-column prop="leftAt" label="离班日期" width="140" sortable="custom" />
          <el-table-column
            prop="remark"
            label="备注"
            min-width="220"
            show-overflow-tooltip
            sortable="custom"
          />
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <div class="table-actions">
                <el-button link type="primary" @click="openParentDrawer(row)">联系人</el-button>
                <el-button
                  v-permission="'education:class:write'"
                  link
                  type="danger"
                  @click="removeClassStudent(row)"
                  >移除</el-button
                >
              </div>
            </template>
          </el-table-column>
        </el-table>
      </TableFillBox>

      <el-pagination
        v-model:current-page="rosterPage"
        v-model:page-size="rosterPageSize"
        class="panel-pagination"
        :total="rosterTotal"
        :page-sizes="[20, 50, 100, 200, 500, 1000]"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="loadRosterPage"
        @size-change="handleRosterPageSizeChange"
      />
    </article>

    <el-dialog v-model="dialogVisible" title="新增入班关系" width="520px">
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-form
        ref="rosterFormRef"
        :model="form"
        :rules="rosterRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="入班班级" prop="classId">
          <ClassSelect
            v-model="form.classId"
            :institution-id="institutionId"
            :campus-id="campusId"
          />
        </el-form-item>
        <el-form-item label="学员" prop="studentId">
          <StudentSelect v-model="form.studentId" :institution-id="institutionId" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" placeholder="选择状态">
            <el-option label="在班" value="active" />
            <el-option label="退班" value="quit" />
            <el-option label="结业" value="graduated" />
            <el-option label="预占" value="reserved" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源渠道">
          <DictSelect
            v-model="form.channel"
            type-code="enrollment_channel"
            placeholder="选择报名渠道（选填）"
          />
        </el-form-item>
        <el-form-item label="入班日期">
          <el-date-picker
            v-model="form.joinedAt"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择入班日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="离班日期" prop="leftAt">
          <el-date-picker
            v-model="form.leftAt"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择离班日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="补充关系说明" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitClassStudent">
          提交入班
        </el-button>
      </template>
    </el-dialog>

    <!-- 家长联系人是"打电话才看"的明细，收进右侧抽屉，不占名册页的纵向预算 -->
    <StudentParentDrawer
      v-model="parentDrawerVisible"
      :institution-id="institutionId"
      :student-id="contactStudentId"
    />

    <!-- 批量分班：一行 = 一次入班（入班即报名），已在班的行会跳过 -->
    <XlsxImportDialog
      v-model="importVisible"
      title="批量分班"
      intro="一行 = 一个学员加入一个班（入班即报名）。学员与班级都必须先存在：学员请先用「学员管理」页的「导入学员」建好。该学员已经在这个班里时会跳过（不算错误），重传整份文件不会整批失败。"
      upload-tip="只支持模板格式的 xlsx，内容须在第一个工作表，单次不超过 500 行；同一班级编码在多个校区都存在时，校区编码列必填用来区分；来源渠道填字典启用条目的中文名；入班日期留空按今天"
      :columns="classStudentImportColumns"
      :download-template="downloadClassStudentImportTemplate"
      :preview="previewClassStudentImport"
      :commit="commitClassStudentImport"
      created-label="新增入班"
      created-hint="已在班的关系会跳过"
      @imported="refreshAll"
    />

    <!-- 口径说明只在第一次上手时需要，收进帮助，不在工具栏每天占一行 -->
    <PageHelpDialog v-model="helpVisible" title="分班与名册说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Refresh, Upload } from '@element-plus/icons-vue'
import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import FilterBar from '@cornerstone/core/components/FilterBar.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import DictSelect from '@cornerstone/core/components/DictSelect.vue'
import { useTableSort } from '@cornerstone/core/composables/use-table-sort'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { toMessage } from '@cornerstone/core/utils/error'
import { buildConditions } from '@cornerstone/core/utils/queryConditions'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScope } from '@cornerstone/module-education/composables/useEducationScope'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import {
  rememberStudentOptions,
  studentLabelOf,
} from '@cornerstone/module-education/composables/studentLabels'
import { classLabelOf } from '@cornerstone/module-education/composables/classLabels'
import ClassSelect from '../components/ClassSelect.vue'
import StudentSelect from '../components/StudentSelect.vue'
import StudentParentDrawer from '../components/StudentParentDrawer.vue'
import XlsxImportDialog from '../components/XlsxImportDialog.vue'
import type { ImportColumn } from '../components/import-columns'
import {
  commitClassStudentImport,
  downloadClassStudentImportTemplate,
  previewClassStudentImport,
} from '@cornerstone/module-education/api/imports'
import {
  createClassStudent,
  deleteClassStudent,
  fetchClassStudentPage,
  fetchClassTypes,
  fetchCourses,
  type ClassStudentViewRecord,
  type ClassTypeRecord,
  type CourseRecord,
} from '@cornerstone/module-education/api/education'

const route = useRoute()
const institutionStore = useInstitutionStore()
const dictStore = useDictStore()
const scopeStore = useEducationScopeStore()
const { campusId } = storeToRefs(scopeStore)
const { institutionId, loadScope } = useEducationScope()

const courses = ref<CourseRecord[]>([])
const classTypes = ref<ClassTypeRecord[]>([])

const classId = ref<string | null>(null)
const studentId = ref<string | null>(null)
const contactStudentId = ref<string | null>(null)

/** 可配置条件的草稿：点「查询」才组装成 conditions 传给接口 */
const studentNameKeyword = ref('')
const channelFilter = ref<string[]>([])
const joinedAtRange = ref<[string, string] | null>(null)

/** 渠道多选直接取字典，不把共享 DictSelect 的 string|null 模型改成多选 */
const channelOptions = computed(() => dictStore.optionsOf('enrollment_channel'))

const records = ref<ClassStudentViewRecord[]>([])
const rosterPage = ref(1)
const rosterPageSize = ref(20)
const rosterTotal = ref(0)
const rosterTableRef = ref<{ clearSort: () => void } | null>(null)
/** 表头排序走服务端：点表头回第一页重查，取消排序回到接口默认排序 */
const rosterSort = useTableSort({
  onSorted: () => {
    rosterPage.value = 1
    void loadRosterPage()
  },
  clearTableSort: () => rosterTableRef.value?.clearSort(),
})

const pageError = ref('')
const formError = ref('')
const loading = ref(false)
const tableLoading = ref(false)
const submitting = ref(false)
const dialogVisible = ref(false)
const parentDrawerVisible = ref(false)
const helpVisible = ref(false)

/** 帮助口径：解释「入班即报名」「移除不断档案」这类用熟就不需要的说明 */
const helpSections = [
  {
    title: '入班即报名',
    text: '在名册页新增入班就等于给学员报名：会生成一条班级与学员的关系记录，可同时记录来源渠道（取自报名渠道字典）。',
  },
  {
    title: '移除与学员档案',
    text: '移除只断开班级与学员的关系，不会删除学员档案，学员仍可在「学员管理」里查到，也可以再入到别的班。',
  },
  {
    title: '维护家长联系人',
    text: '点行上的「联系人」，在右侧抽屉里维护该学员的家长联系电话，不占用名册页的表格空间。',
  },
  {
    title: '批量分班',
    items: [
      '一行 = 一个学员加入一个班，学员与班级都必须先存在（学员先用「学员管理」的「导入学员」建好）。',
      '已在班的学员会跳过，不算错误；重传整份文件不会整批失败。',
      '来源渠道填字典启用条目的中文名，入班日期留空按今天。',
    ],
  },
]
/** 批量分班：预览表列与后端 cells 键一一对应 */
const importVisible = ref(false)
const classStudentImportColumns: ImportColumn[] = [
  { key: 'classCode', label: '班级编码', width: 150 },
  { key: 'campusCode', label: '校区编码', width: 110 },
  { key: 'studentNo', label: '学号', width: 150 },
  { key: 'studentName', label: '姓名', width: 110 },
  { key: 'channel', label: '来源渠道', width: 120, dictType: 'enrollment_channel' },
  { key: 'joinedAt', label: '入班日期', width: 120 },
  { key: 'remark', label: '备注', width: 180 },
]

const form = reactive({
  classId: '' as string | null,
  studentId: '' as string | null,
  status: 'active',
  channel: '',
  joinedAt: todayValue(),
  leftAt: '',
  remark: '',
})

const rosterFormRef = ref<FormInstance | null>(null)

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const rosterRules: FormRules = {
  classId: [{ required: true, message: '请选择入班班级', trigger: 'change' }],
  studentId: [{ required: true, message: '请选择学员', trigger: 'change' }],
  leftAt: [
    {
      // 起止日期是跨字段关系：改入班日期时也要重新校验离班日期那一格
      validator: (_rule, value: string, callback) => {
        if (value && form.joinedAt && form.joinedAt > value) {
          callback(new Error('离班日期不能早于入班日期'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
}

watch(
  () => form.joinedAt,
  () => {
    if (form.leftAt) {
      void rosterFormRef.value?.validateField('leftAt').catch(() => undefined)
    }
  }
)

const courseMap = computed(() => {
  return new Map(
    courses.value.map((item) => [item.id, item.courseName || item.courseCode || `课程 #${item.id}`])
  )
})

const classTypeMap = computed(() => {
  return new Map(
    classTypes.value.map((item) => [item.id, item.typeName || item.typeCode || `班型 #${item.id}`])
  )
})

function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

/** 分页行自带班级与学员名称，查不到时才回落本地缓存 */
function classLabel(row: ClassStudentViewRecord) {
  return row.className || row.classCode || classLabelOf(row.classId)
}

function studentLabel(row: ClassStudentViewRecord) {
  return row.studentName || row.studentNo || studentLabelOf(row.studentId)
}

function formatCourse(id?: string | null) {
  if (!id) {
    return '未绑定课程'
  }
  return courseMap.value.get(id) || `课程 #${id}`
}

function formatClassType(id?: string | null) {
  if (!id) {
    return '未绑定班型'
  }
  return classTypeMap.value.get(id) || `班型 #${id}`
}

function classStudentStatusLabel(status?: string | null) {
  switch (status) {
    case 'quit':
      return '退班'
    case 'graduated':
      return '结业'
    case 'reserved':
      return '预占'
    // 旧版页面写过 suspended / left，存量行按这两个词回显，不硬映射成"在班"
    case 'suspended':
      return '停班'
    case 'left':
      return '已离班'
    case 'active':
    default:
      return '在班'
  }
}

function classStudentTagType(status?: string | null) {
  switch (status) {
    case 'quit':
    case 'left':
      return 'info'
    case 'graduated':
      return 'success'
    case 'reserved':
    case 'suspended':
      return 'warning'
    case 'active':
    default:
      return 'success'
  }
}

function enrollmentChannelLabel(value?: string | null) {
  return dictStore.displayLabel('enrollment_channel', value)
}

function resetForm() {
  form.classId = classId.value || ''
  form.studentId = studentId.value || ''
  form.status = 'active'
  form.channel = ''
  form.joinedAt = todayValue()
  form.leftAt = ''
  form.remark = ''
  formError.value = ''
}

/** 名册页只需要课程、班型与报名渠道字典做名称回显，教师与班级数组不进这页 */
async function refreshLookups() {
  // 渠道字典与机构范围无关，先保证回显有中文
  void dictStore.ensureLoaded(['enrollment_channel'])
  if (!institutionId.value) {
    courses.value = []
    classTypes.value = []
    return
  }
  try {
    await loadScope()
    const [courseList, classTypeList] = await Promise.all([
      fetchCourses({ institutionId: institutionId.value }),
      fetchClassTypes({ institutionId: institutionId.value }),
    ])
    courses.value = courseList
    classTypes.value = classTypeList
  } catch (error) {
    pageError.value = toMessage(error, '范围数据加载失败')
  }
}

async function loadRosterPage() {
  if (!institutionId.value) {
    records.value = []
    rosterTotal.value = 0
    return
  }
  tableLoading.value = true
  pageError.value = ''
  try {
    const result = await fetchClassStudentPage({
      institutionId: institutionId.value,
      campusId: campusId.value,
      classId: classId.value,
      studentId: studentId.value,
      conditions: buildConditions([
        { field: 'studentName', op: 'contains', value: studentNameKeyword.value },
        { field: 'channel', op: 'in', values: channelFilter.value },
        { field: 'joinedAt', op: 'gte', value: joinedAtRange.value?.[0] },
        { field: 'joinedAt', op: 'lte', value: joinedAtRange.value?.[1] },
      ]),
      page: rosterPage.value,
      pageSize: rosterPageSize.value,
      ...rosterSort.sortParams(),
    })
    records.value = result.records
    rosterTotal.value = result.total
  } catch (error) {
    records.value = []
    rosterTotal.value = 0
    pageError.value = toMessage(error, '分班与名册加载失败')
  } finally {
    tableLoading.value = false
  }
}

async function loadRecords() {
  rosterPage.value = 1
  await loadRosterPage()
}

function handleRosterPageSizeChange() {
  rosterPage.value = 1
  void loadRosterPage()
}

/** 点「查询」才应用:保留已选的班级/学员草稿,重拉范围数据后按当前条件查名册 */
async function applyFilters() {
  await refreshLookups()
  await loadRecords()
}

/** 重置 = 清空本页所有筛选并重查（校区是全站范围，不由本页重置） */
async function resetFilters() {
  classId.value = null
  studentId.value = null
  studentNameKeyword.value = ''
  channelFilter.value = []
  joinedAtRange.value = null
  contactStudentId.value = null
  parentDrawerVisible.value = false
  await applyFilters()
}

function openDialog() {
  resetForm()
  dialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => rosterFormRef.value?.clearValidate())
}

/** 从行上进入联系人抽屉：行自带学员名称，先记进缓存供抽屉标题回显 */
function openParentDrawer(row?: ClassStudentViewRecord | null) {
  if (row?.studentId) {
    rememberStudentOptions([
      { id: row.studentId, studentNo: row.studentNo, studentName: row.studentName },
    ])
  }
  contactStudentId.value = row?.studentId || studentId.value || null
  parentDrawerVisible.value = true
}

async function submitClassStudent() {
  if (!institutionId.value) {
    formError.value = '请先选择机构范围'
    return
  }
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await rosterFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  // required 规则已保证非空，这里只为类型收窄
  if (!form.classId || !form.studentId) {
    return
  }

  submitting.value = true
  formError.value = ''
  try {
    await createClassStudent({
      institutionId: institutionId.value,
      classId: form.classId,
      studentId: form.studentId,
      status: form.status,
      channel: trimToUndefined(form.channel),
      joinedAt: form.joinedAt,
      leftAt: form.leftAt || null,
      remark: trimToUndefined(form.remark),
    })
    ElMessage.success('入班关系已新增')
    dialogVisible.value = false
    resetForm()
    await loadRecords()
  } catch (error) {
    formError.value = toMessage(error, '新增入班失败')
  } finally {
    submitting.value = false
  }
}

async function removeClassStudent(row: ClassStudentViewRecord) {
  try {
    await ElMessageBox.confirm(
      `确认将 ${studentLabel(row)} 移出班级 ${classLabel(row)} 吗？`,
      '移出班级',
      { type: 'warning', confirmButtonText: '移除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await deleteClassStudent(row.id)
    ElMessage.success('学员已移出班级')
    await loadRecords()
  } catch (error) {
    ElMessage.error(toMessage(error, '移出班级失败'))
  }
}

async function refreshAll() {
  loading.value = true
  try {
    await refreshLookups()
    await loadRecords()
  } finally {
    loading.value = false
  }
}

/** 档案页跳过来时带 ?classId= / ?studentId=，缓存中的页签不会重新挂载，所以要盯着路由参数 */
function applyRouteFilters() {
  const nextClassId = route.query.classId ? String(route.query.classId) : null
  const nextStudentId = route.query.studentId ? String(route.query.studentId) : null
  if (nextClassId === classId.value && nextStudentId === studentId.value) {
    return
  }
  classId.value = nextClassId
  studentId.value = nextStudentId
  void loadRecords()
}

watch(
  () => [route.query.classId, route.query.studentId],
  () => {
    if (route.name !== 'class-roster') {
      return
    }
    applyRouteFilters()
  }
)

watch(
  () => institutionStore.currentInstitutionId,
  async () => {
    // 校区范围由横幅芯片在新机构上重新 initScope，本页只清自己选的筛选
    classId.value = null
    studentId.value = null
    studentNameKeyword.value = ''
    channelFilter.value = []
    joinedAtRange.value = null
    contactStudentId.value = null
    parentDrawerVisible.value = false
    await refreshLookups()
    await loadRecords()
  }
)

onMounted(async () => {
  // 抽屉里的关系列要字典，由 StudentParentDrawer 自己拉
  await institutionStore.loadInstitutions()
  await refreshAll()
  // 机构装载时上面那条 watch 会把班级清空，所以带 ?classId=/?studentId= 进来要等初始化完再落一次
  applyRouteFilters()
})
</script>

<style scoped>
/* 一屏只有一张主表：表体吃满剩余高度，整页不出现纵向滚动 */
.roster-panel {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
}

.class-inline-meta {
  display: grid;
  gap: 4px;
  color: var(--text-secondary);
  font-size: 13px;
}

/* 与 FilterBar 内其它控件同宽，日期区间由全局 .el-date-editor--daterange 规则放宽 */
.roster-filter-control {
  width: 200px;
}
</style>
