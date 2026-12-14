<template>
  <el-drawer
    :model-value="modelValue"
    size="860px"
    :title="drawerTitle"
    @update:model-value="emit('update:modelValue', Boolean($event))"
  >
    <el-alert
      v-if="pageError"
      :title="pageError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <div v-if="!classId" class="class-empty-hint">请先在列表里选择班级。</div>
    <div v-else-if="detailLoading" class="education-context-text">正在载入班级档案...</div>
    <div v-else-if="!currentClass" class="class-empty-hint is-warn">
      班级主档暂时取不到{{ detailError ? `（${detailError}）` : '' }}，可能是已被删除或不在当前范围，请重新选择。
    </div>

    <template v-else>
      <!-- 概要头固定在最上面：换页签不丢班级上下文，明细才进页签 -->
      <section class="class-profile-hero">
        <div class="class-profile-hero-main">
          <div class="class-profile-hero-title">
            <el-tag :type="statusTagType" size="small" effect="plain">{{ statusLabel }}</el-tag>
            <span class="class-profile-hero-name">
              {{ currentClass.className || `班级 #${currentClass.id}` }}
            </span>
            <span class="class-profile-hero-code">
              {{ currentClass.classCode || `#${currentClass.id}` }}
            </span>
          </div>
          <div class="class-profile-hero-meta">
            <span>{{ currentClass.campusName || formatCampus(currentClass.campusId) }}</span>
            <span>{{ currentClass.termName || formatTerm(currentClass.termId) }}</span>
            <span>{{ formatCourse(currentClass.courseId) }}</span>
            <span>{{ formatClassType(currentClass.classTypeId) }}</span>
          </div>
        </div>
        <div class="class-profile-stats">
          <div class="class-profile-stat">
            <span class="class-profile-stat-label">在班 / 容量</span>
            <span class="class-profile-stat-value">
              {{ activeClassStudentCount }} / {{ currentClass.capacityLimit ?? '不限' }}
            </span>
          </div>
          <div class="class-profile-stat">
            <span class="class-profile-stat-label">课时目标</span>
            <span class="class-profile-stat-value">{{ lessonTargetLabel || '未设定' }}</span>
          </div>
          <div class="class-profile-stat">
            <span class="class-profile-stat-label">整班总课时</span>
            <span class="class-profile-stat-value">{{ currentClass.totalLessons ?? '未设定' }}</span>
          </div>
          <div class="class-profile-stat">
            <span class="class-profile-stat-label">主讲教师</span>
            <span class="class-profile-stat-value">{{ primaryTeacherLabel }}</span>
          </div>
        </div>
      </section>

      <el-tabs v-model="activeTab" class="class-profile-tabs">
        <el-tab-pane label="档案概览" name="overview">
          <section class="panel-card class-profile-block">
            <div class="education-table-head">
              <div class="panel-title">基本信息</div>
            </div>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="班级编码">
                {{ currentClass.classCode || `#${currentClass.id}` }}
              </el-descriptions-item>
              <el-descriptions-item label="班级名称">
                {{ currentClass.className || `班级 #${currentClass.id}` }}
              </el-descriptions-item>
              <el-descriptions-item label="校区">
                {{ currentClass.campusName || formatCampus(currentClass.campusId) }}
              </el-descriptions-item>
              <el-descriptions-item label="学期">
                {{ currentClass.termName || formatTerm(currentClass.termId) }}
              </el-descriptions-item>
              <el-descriptions-item label="课程">
                {{ formatCourse(currentClass.courseId) }}
              </el-descriptions-item>
              <el-descriptions-item label="班型">
                {{ formatClassType(currentClass.classTypeId) }}
              </el-descriptions-item>
              <el-descriptions-item label="开班日期">
                {{ currentClass.openedAt || '未设置' }}
              </el-descriptions-item>
              <el-descriptions-item label="班级状态">{{ statusLabel }}</el-descriptions-item>
              <el-descriptions-item label="备注" :span="2">
                {{ currentClass.remark || '暂无备注' }}
              </el-descriptions-item>
            </el-descriptions>
          </section>

          <section class="panel-card class-profile-block">
            <div class="education-table-head">
              <div class="panel-title">风险与通知</div>
              <el-tag v-if="riskNoticeCount" type="warning" effect="plain" size="small">
                {{ riskNoticeCount }} 条待关注
              </el-tag>
              <span v-else class="education-context-text">
                {{ noticeError ? '变动通知加载失败' : '暂无待处理事项' }}
              </span>
            </div>
            <div v-if="riskNoticeCount === 0 && !noticeError && !noticeLoading" class="education-empty">
              当前班级暂无主档风险或待处理通知。
            </div>
            <div v-else class="class-risk-scroll">
              <div v-if="classProfileRiskItems.length" class="notice-section">
                <div class="notice-section-head">
                  <strong>班级主档风险</strong>
                  <span>未绑定课程、班型、主讲或人数超容时在此提示。</span>
                </div>
                <div class="reminder-list">
                  <div
                    v-for="item in classProfileRiskItems"
                    :key="item.key"
                    class="reminder-item"
                  >
                    <strong>{{ item.title }}</strong>
                    <span>{{ item.text }}</span>
                  </div>
                </div>
              </div>

              <div v-if="noticeError || noticeLoading || classChangeNoticeItems.length" class="notice-section">
                <div class="notice-section-head">
                  <strong>班级变动通知</strong>
                  <span>系统生成的变动提醒，处理后自动消除。</span>
                </div>
                <div v-if="noticeError" class="education-empty">{{ noticeError }}</div>
                <div v-else-if="noticeLoading" class="education-context-text">
                  正在加载班级变动通知...
                </div>
                <div v-else class="reminder-list">
                  <div
                    v-for="item in classChangeNoticeItems"
                    :key="item.key"
                    class="reminder-item is-notice"
                  >
                    <strong>{{ item.title }}</strong>
                    <span>{{ item.text }}</span>
                    <span v-if="item.action" class="reminder-meta">建议动作：{{ item.action }}</span>
                  </div>
                </div>
              </div>
            </div>
          </section>
        </el-tab-pane>

        <el-tab-pane name="teachers">
          <template #label>
            任课教师
            <span v-if="classTeachers.length" class="class-tab-badge">{{
              classTeachers.length
            }}</span>
          </template>

          <section class="panel-card class-profile-block">
            <div class="education-table-head">
              <div class="panel-title">班级教师</div>
              <span class="education-context-text">
                主讲教师同一时间只有一位；「设为主讲」会把原主讲降为普通教师。
              </span>
              <el-button
                v-permission="'education:class:write'"
                type="primary"
                plain
                @click="openTeacherDialog('create')"
                >新增教师</el-button
              >
            </div>

            <el-table
              :data="classTeachers"
              border
              row-key="id"
              highlight-current-row
              :max-height="TABLE_STACK_MAX_HEIGHT"
              empty-text="当前班级下暂无班级教师关系。"
            >
              <el-table-column label="教师" min-width="160" fixed="left">
                <template #default="{ row }">
                  {{ formatTeacher(row.teacherId) }}
                </template>
              </el-table-column>
              <el-table-column label="角色" width="110" prop="teacherRole" sortable>
                <template #default="{ row }">
                  {{ classTeacherRoleLabel(row.teacherRole) }}
                </template>
              </el-table-column>
              <el-table-column label="主讲" width="80" prop="isPrimary" sortable>
                <template #default="{ row }">
                  {{ row.isPrimary ? '是' : '否' }}
                </template>
              </el-table-column>
              <el-table-column prop="joinedAt" label="生效日期" width="120" sortable />
              <el-table-column prop="leftAt" label="结束日期" width="120" sortable />
              <el-table-column prop="status" label="状态" width="100" sortable>
                <template #default="{ row }">
                  <el-tag :type="classTeacherStatusTagType(row.status)">{{
                    classTeacherStatusLabel(row.status)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
              <el-table-column label="操作" width="220" fixed="right">
                <template #default="{ row }">
                  <div class="table-actions">
                    <el-button
                      v-permission="'education:class:write'"
                      link
                      type="warning"
                      :disabled="row.isPrimary"
                      @click="promotePrimaryTeacher(row)"
                      >设为主讲</el-button
                    >
                    <el-button
                      v-permission="'education:class:write'"
                      link
                      type="primary"
                      @click="openTeacherDialog('edit', row)"
                      >编辑</el-button
                    >
                    <el-button
                      v-permission="'education:class:write'"
                      link
                      type="danger"
                      @click="removeClassTeacher(row)"
                      >删除</el-button
                    >
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </section>
        </el-tab-pane>
      </el-tabs>
    </template>

    <el-dialog
      v-model="teacherDialogVisible"
      :title="teacherDialogMode === 'create' ? '新增班级教师' : '编辑班级教师'"
      width="520px"
      append-to-body
    >
      <el-alert
        v-if="teacherFormError"
        :title="teacherFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-form
        ref="teacherFormRef"
        :model="teacherForm"
        :rules="teacherRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="所属班级" prop="classId">
          <el-input :model-value="formatClass(teacherForm.classId)" disabled />
        </el-form-item>
        <el-form-item label="教师" prop="teacherId">
          <el-select v-model="teacherForm.teacherId" placeholder="选择教师" filterable>
            <el-option
              v-for="item in teachers"
              :key="item.id"
              :label="item.teacherName || item.teacherCode || `教师 #${item.id}`"
              :value="String(item.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="教师角色">
          <DictSelect
            v-model="teacherForm.teacherRole"
            type-code="teacher_role"
            placeholder="选择角色"
          />
        </el-form-item>
        <el-form-item label="设为主讲">
          <el-switch v-model="teacherForm.isPrimary" />
        </el-form-item>
        <el-form-item label="关系状态">
          <el-select v-model="teacherForm.status">
            <el-option label="启用" value="active" />
            <el-option label="停用" value="inactive" />
          </el-select>
        </el-form-item>
        <el-form-item label="生效日期">
          <el-date-picker
            v-model="teacherForm.joinedAt"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择生效日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束日期">
          <el-date-picker
            v-model="teacherForm.leftAt"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择结束日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="teacherForm.remark"
            type="textarea"
            :rows="3"
            placeholder="补充班级教师说明"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="teacherDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="teacherSubmitting" @click="submitClassTeacher">
          {{ teacherDialogMode === 'create' ? '提交教师关系' : '保存教师关系' }}
        </el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, reactive, ref, watch } from 'vue'
import DictSelect from '@cornerstone/core/components/DictSelect.vue'
import { TABLE_STACK_MAX_HEIGHT } from '@cornerstone/core/utils/table-view'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { fetchTerms, type TermSummary } from '@cornerstone/module-organization/api/organization'
import {
  createClassTeacher,
  deleteClassTeacher,
  fetchClassChangeNotices,
  fetchClassStudentActiveCount,
  fetchClassTeachers,
  fetchClassTypes,
  fetchCourses,
  fetchTeachers,
  fetchTeachingClass,
  updateClassTeacher,
  type ClassChangeNoticeRecord,
  type ClassTeacherCreatePayload,
  type ClassTeacherRecord,
  type ClassTypeRecord,
  type CourseRecord,
  type TeacherSummary,
  type TeachingClassSummary,
} from '@cornerstone/module-education/api/education'
import {
  classLabelOf,
  rememberClassOptions,
} from '@cornerstone/module-education/composables/classLabels'

/**
 * 班级档案抽屉：从配置化班级列表勾选一行后，点工具栏「档案」打开。
 * 顶部概要头固定展示身份/归属/关键口径，下面拆成两个页签：
 * 「档案概览」放基本信息与风险通知，「任课教师」放教师关系维护。
 * 班级主档的新增/编辑/删除在列表工具栏（配置驱动），本抽屉不重复一套主档表单。
 */
interface ReminderItem {
  key: string
  title: string
  text: string
  noticeType?: string | null
}

interface NoticeItem {
  key: string
  title: string
  text: string
  action?: string | null
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    classId?: string | null
  }>(),
  { classId: null }
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 教师关系变更后通知列表页刷新（主讲/人数等口径可能变化） */
  changed: []
}>()

const dictStore = useDictStore()
const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()

const currentClass = ref<(TeachingClassSummary & {
  campusName?: string | null
  termName?: string | null
}) | null>(null)
const classTeachers = ref<ClassTeacherRecord[]>([])
const classChangeNotices = ref<ClassChangeNoticeRecord[]>([])
const teachers = ref<TeacherSummary[]>([])
const courses = ref<CourseRecord[]>([])
const classTypes = ref<ClassTypeRecord[]>([])
const terms = ref<TermSummary[]>([])
const activeClassStudentCount = ref(0)
const detailLoading = ref(false)
const detailError = ref('')
const pageError = ref('')
const noticeError = ref('')
const noticeLoading = ref(false)
const activeTab = ref<'overview' | 'teachers'>('overview')

const teacherDialogVisible = ref(false)
const teacherDialogMode = ref<'create' | 'edit'>('create')
const editingTeacherId = ref<string | null>(null)
const teacherSubmitting = ref(false)
const teacherFormError = ref('')
const teacherFormRef = ref<FormInstance | null>(null)

const teacherRules: FormRules = {
  classId: [{ required: true, message: '请选择所属班级', trigger: 'change' }],
  teacherId: [{ required: true, message: '请选择教师', trigger: 'change' }],
}

const teacherForm = reactive({
  classId: '' as string | null,
  teacherId: '',
  teacherRole: '',
  isPrimary: true,
  joinedAt: todayValue(),
  leftAt: '',
  status: 'active',
  remark: '',
})

const drawerTitle = computed(() =>
  currentClass.value?.className || currentClass.value?.classCode
    ? `班级档案：${currentClass.value?.className || currentClass.value?.classCode}`
    : '班级档案'
)

const statusLabel = computed(() => teachingClassStatusLabel(currentClass.value?.status))
const statusTagType = computed(() => {
  switch (currentClass.value?.status) {
    case 'active':
      return 'success'
    case 'closed':
      return 'warning'
    case 'inactive':
    default:
      return 'info'
  }
})

const teacherMap = computed(
  () =>
    new Map(
      teachers.value.map((item) => [
        String(item.id),
        item.teacherName || item.teacherCode || `教师 #${item.id}`,
      ])
    )
)
const courseMap = computed(
  () =>
    new Map(
      courses.value.map((item) => [
        String(item.id),
        item.courseName || item.courseCode || `课程 #${item.id}`,
      ])
    )
)
const classTypeMap = computed(
  () =>
    new Map(
      classTypes.value.map((item) => [
        String(item.id),
        item.typeName || item.typeCode || `班型 #${item.id}`,
      ])
    )
)
const termMap = computed(
  () =>
    new Map(
      terms.value.map((item) => [String(item.id), item.termName || item.termCode || `学期 #${item.id}`])
    )
)

const primaryTeacher = computed(
  () => classTeachers.value.find((item) => item.isPrimary) || null
)
const hasPrimaryTeacher = computed(
  () => Boolean(primaryTeacher.value) || Boolean(currentClass.value?.teacherId)
)
const primaryTeacherLabel = computed(() => {
  const teacherId = primaryTeacher.value?.teacherId || currentClass.value?.teacherId
  return teacherId ? formatTeacher(teacherId) : '未设置主讲教师'
})

const lessonTargetLabel = computed(() => {
  const clazz = currentClass.value
  if (!clazz?.weeklyLessons) {
    return ''
  }
  if (clazz.weeklyLessonsMode === 'monthly' && clazz.weeklyLessonsInput) {
    return `${clazz.weeklyLessonsInput} 节/月（≈每周 ${clazz.weeklyLessons} 节）`
  }
  return `${clazz.weeklyLessons} 节/周`
})

const localRiskItems = computed<ReminderItem[]>(() => {
  const items: ReminderItem[] = []
  const clazz = currentClass.value
  if (!clazz) {
    return items
  }
  if (!clazz.courseId) {
    items.push({
      key: 'missing-course',
      title: '班级未绑定课程',
      text: '当前班级还没有绑定课程信息，后续排课和统计口径会受影响。',
      noticeType: 'missing_course',
    })
  }
  if (!clazz.classTypeId) {
    items.push({
      key: 'missing-class-type',
      title: '班级未绑定班型',
      text: '请尽快补齐班型信息，便于成班规则和容量判断承接。',
      noticeType: 'missing_class_type',
    })
  }
  if (!hasPrimaryTeacher.value) {
    items.push({
      key: 'missing-primary-teacher',
      title: '班级未设置主讲教师',
      text: '建议至少指定一位主讲教师，避免排课和责任归属模糊。',
      noticeType: 'missing_primary_teacher',
    })
  }
  if (
    typeof clazz.capacityLimit === 'number' &&
    activeClassStudentCount.value > clazz.capacityLimit
  ) {
    items.push({
      key: 'capacity-overflow',
      title: '在班人数超过容量上限',
      text: `当前在班 ${activeClassStudentCount.value} 人，已超过容量 ${clazz.capacityLimit} 人。名册页可移除多余学员。`,
    })
  }
  return items
})

const classChangeNoticeItems = computed<NoticeItem[]>(() =>
  classChangeNotices.value.map((item) => ({
    key: `${item.id}-${item.noticeType || 'notice'}`,
    title: classChangeNoticeTitle(item.noticeType),
    text: item.noticeMessage || '当前班级存在待处理的变动通知。',
    action: item.suggestedAction || null,
  }))
)

const classProfileRiskItems = computed<ReminderItem[]>(() => {
  const noticeTypes = new Set(
    classChangeNotices.value.map((item) => item.noticeType).filter(Boolean)
  )
  return localRiskItems.value.filter(
    (item) => !item.noticeType || !noticeTypes.has(item.noticeType)
  )
})

/** 概览页签头部的待关注条数：本地主档风险 + 后端变动通知 */
const riskNoticeCount = computed(
  () => classProfileRiskItems.value.length + classChangeNoticeItems.value.length
)

function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

function classChangeNoticeTitle(noticeType?: string | null) {
  switch (noticeType) {
    case 'missing_course':
      return '班级缺少课程绑定'
    case 'missing_class_type':
      return '班级缺少班型信息'
    case 'missing_primary_teacher':
      return '班级缺少主讲教师'
    case 'primary_teacher_changed':
      return '班级主讲已发生变更'
    default:
      return '班级变动通知'
  }
}

function formatClass(id?: string | null) {
  return classLabelOf(id)
}

function formatCampus(id?: string | null) {
  return id ? scopeStore.campusName(String(id)) : '未绑定校区'
}

function formatTerm(id?: string | null) {
  return id ? termMap.value.get(String(id)) || `学期 #${id}` : '未绑定学期'
}

function formatTeacher(id?: string | null) {
  if (!id) {
    return '未选择'
  }
  return teacherMap.value.get(String(id)) || `教师 #${id}`
}

function formatCourse(id?: string | null) {
  return id ? courseMap.value.get(String(id)) || `课程 #${id}` : '未绑定课程'
}

function formatClassType(id?: string | null) {
  return id ? classTypeMap.value.get(String(id)) || `班型 #${id}` : '未绑定班型'
}

function classTeacherRoleLabel(role?: string | null) {
  return dictStore.displayLabel('teacher_role', role)
}

function classTeacherStatusLabel(status?: string | null) {
  return status === 'inactive' ? '停用' : '启用'
}

function classTeacherStatusTagType(status?: string | null) {
  return status === 'inactive' ? 'info' : 'success'
}

function teachingClassStatusLabel(status?: string | null) {
  switch (status) {
    case 'active':
      return '启用'
    case 'inactive':
      return '停用'
    case 'closed':
      return '已结课'
    case 'planning':
    default:
      return '规划中'
  }
}

async function loadLookups() {
  const institutionId = institutionStore.currentInstitutionId
  if (!institutionId) {
    teachers.value = []
    courses.value = []
    classTypes.value = []
    terms.value = []
    return
  }
  if (!scopeStore.campuses.length) {
    await scopeStore.loadCampuses(institutionId).catch(() => undefined)
  }
  const [teacherList, courseList, classTypeList, termList] = await Promise.all([
    fetchTeachers({ institutionId, campusId: scopeStore.campusId }),
    fetchCourses({ institutionId }),
    fetchClassTypes({ institutionId }),
    fetchTerms(institutionId),
  ])
  teachers.value = teacherList
  courses.value = courseList
  classTypes.value = classTypeList
  terms.value = termList
}

async function loadCurrentClass() {
  const institutionId = institutionStore.currentInstitutionId
  const target = props.classId
  if (!institutionId || !target) {
    currentClass.value = null
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    const detail = await fetchTeachingClass(String(institutionId), String(target))
    if (String(props.classId) !== String(target)) {
      return
    }
    currentClass.value = detail
    rememberClassOptions([detail])
  } catch (error) {
    if (String(props.classId) !== String(target)) {
      return
    }
    currentClass.value = null
    detailError.value = toMessage(error, '班级主档加载失败')
  } finally {
    if (String(props.classId) === String(target)) {
      detailLoading.value = false
    }
  }
}

async function loadActiveCount() {
  const institutionId = institutionStore.currentInstitutionId
  const target = props.classId
  if (!institutionId || !target) {
    activeClassStudentCount.value = 0
    return
  }
  try {
    const count = await fetchClassStudentActiveCount(String(institutionId), String(target))
    if (String(props.classId) !== String(target)) {
      return
    }
    activeClassStudentCount.value = count
  } catch {
    activeClassStudentCount.value = 0
  }
}

async function loadClassTeachers() {
  const target = props.classId
  if (!target) {
    classTeachers.value = []
    return
  }
  try {
    const list = await fetchClassTeachers({ classId: String(target) })
    if (String(props.classId) !== String(target)) {
      return
    }
    classTeachers.value = list
  } catch (error) {
    if (String(props.classId) !== String(target)) {
      return
    }
    classTeachers.value = []
    pageError.value = toMessage(error, '班级教师加载失败')
  }
}

async function loadNotices() {
  const institutionId = institutionStore.currentInstitutionId
  const target = props.classId
  if (!institutionId || !target) {
    classChangeNotices.value = []
    noticeError.value = ''
    return
  }
  noticeLoading.value = true
  noticeError.value = ''
  try {
    const list = await fetchClassChangeNotices({
      institutionId: String(institutionId),
      classId: String(target),
      noticeStatus: 'pending',
    })
    if (String(props.classId) !== String(target)) {
      return
    }
    classChangeNotices.value = list
  } catch (error) {
    if (String(props.classId) !== String(target)) {
      return
    }
    classChangeNotices.value = []
    noticeError.value = toMessage(error, '班级变动通知加载失败，当前仅展示本地主档风险兜底。')
  } finally {
    if (String(props.classId) === String(target)) {
      noticeLoading.value = false
    }
  }
}

function resetScopedState() {
  currentClass.value = null
  classTeachers.value = []
  classChangeNotices.value = []
  activeClassStudentCount.value = 0
  detailError.value = ''
  noticeError.value = ''
  pageError.value = ''
}

async function loadAll() {
  if (!props.modelValue || !props.classId) {
    return
  }
  resetScopedState()
  void dictStore.ensureLoaded(['teacher_role']).catch(() => undefined)
  await Promise.all([
    loadLookups().catch(() => undefined),
    loadCurrentClass(),
    loadActiveCount(),
    loadClassTeachers(),
    loadNotices(),
  ])
}

watch(
  () => [props.modelValue, props.classId] as const,
  () => {
    void loadAll()
  }
)

// 换班级时回到概览页签；同一班级里编辑教师后重载列表不打断当前页签
watch(
  () => props.classId,
  () => {
    activeTab.value = 'overview'
  }
)

watch(
  () => institutionStore.currentInstitutionId,
  () => {
    if (props.modelValue) {
      emit('update:modelValue', false)
    }
  }
)

function resetTeacherForm() {
  teacherForm.classId = props.classId ? String(props.classId) : ''
  teacherForm.teacherId = ''
  teacherForm.teacherRole = ''
  teacherForm.isPrimary = !hasPrimaryTeacher.value
  teacherForm.joinedAt = todayValue()
  teacherForm.leftAt = ''
  teacherForm.status = 'active'
  teacherForm.remark = ''
  teacherFormError.value = ''
  editingTeacherId.value = null
}

function openTeacherDialog(mode: 'create' | 'edit', row?: ClassTeacherRecord) {
  resetTeacherForm()
  teacherDialogMode.value = mode
  if (mode === 'edit' && row) {
    editingTeacherId.value = row.id
    teacherForm.teacherId = row.teacherId ? String(row.teacherId) : ''
    teacherForm.teacherRole = row.teacherRole || ''
    teacherForm.isPrimary = Boolean(row.isPrimary)
    teacherForm.joinedAt = row.joinedAt || todayValue()
    teacherForm.leftAt = row.leftAt || ''
    teacherForm.status = row.status || 'active'
    teacherForm.remark = row.remark || ''
  }
  teacherDialogVisible.value = true
}

function buildTeacherPayload(): ClassTeacherCreatePayload {
  return {
    institutionId: String(institutionStore.currentInstitutionId),
    classId: String(teacherForm.classId),
    teacherId: String(teacherForm.teacherId),
    teacherRole: teacherForm.teacherRole,
    isPrimary: teacherForm.isPrimary,
    joinedAt: teacherForm.joinedAt || null,
    leftAt: teacherForm.leftAt || null,
    status: trimToUndefined(teacherForm.status),
    remark: trimToUndefined(teacherForm.remark),
  }
}

async function submitClassTeacher() {
  const valid = await teacherFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  teacherSubmitting.value = true
  teacherFormError.value = ''
  try {
    const payload = buildTeacherPayload()
    if (teacherDialogMode.value === 'create') {
      await createClassTeacher(payload)
      ElMessage.success('班级教师关系已新增')
    } else if (editingTeacherId.value) {
      await updateClassTeacher(editingTeacherId.value, payload)
      ElMessage.success('班级教师关系已更新')
    }
    teacherDialogVisible.value = false
    await loadAll()
    emit('changed')
  } catch (error) {
    teacherFormError.value = toMessage(
      error,
      teacherDialogMode.value === 'create' ? '新增班级教师失败' : '更新班级教师失败'
    )
  } finally {
    teacherSubmitting.value = false
  }
}

async function promotePrimaryTeacher(row: ClassTeacherRecord) {
  try {
    await ElMessageBox.confirm(
      `确定将 ${formatTeacher(row.teacherId)} 设为班级主讲吗？`,
      '切换主讲',
      { type: 'warning', confirmButtonText: '设为主讲', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await updateClassTeacher(row.id, {
      institutionId: String(institutionStore.currentInstitutionId),
      classId: row.classId || String(props.classId),
      teacherId: row.teacherId || '',
      teacherRole: 'lead',
      isPrimary: true,
      joinedAt: row.joinedAt || null,
      leftAt: row.leftAt || null,
      status: row.status || 'active',
      remark: trimToUndefined(row.remark || ''),
    })
    ElMessage.success('已切换主讲教师')
    await loadAll()
    emit('changed')
  } catch (error) {
    ElMessage.error(toMessage(error, '切换主讲教师失败'))
  }
}

async function removeClassTeacher(row: ClassTeacherRecord) {
  try {
    await ElMessageBox.confirm(
      `确认删除 ${formatTeacher(row.teacherId)} 的班级教师关系吗？`,
      '删除班级教师',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await deleteClassTeacher(row.id)
    ElMessage.success('班级教师关系已删除')
    await loadAll()
    emit('changed')
  } catch (error) {
    ElMessage.error(toMessage(error, '删除班级教师失败'))
  }
}
</script>

<style scoped>
.class-profile-hero {
  display: grid;
  gap: 14px;
  padding: 16px 18px;
  margin-bottom: 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-card, 12px);
  background: var(--tint-bg);
}

.class-profile-hero-main {
  display: grid;
  gap: 6px;
  min-width: 0;
}

.class-profile-hero-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.class-profile-hero-name {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  word-break: break-word;
}

.class-profile-hero-code {
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--card-bg);
}

.class-profile-hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
  font-size: 13px;
  color: var(--text-secondary);
}

.class-profile-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.class-profile-stat {
  display: grid;
  gap: 4px;
  min-width: 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--card-bg);
}

.class-profile-stat-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.class-profile-stat-value {
  font-weight: 600;
  color: var(--text-primary);
  word-break: break-word;
}

.class-profile-block {
  padding: 16px;
}

.class-profile-block + .class-profile-block {
  margin-top: 12px;
}

.class-risk-scroll {
  display: grid;
  gap: 12px;
  align-content: start;
  margin-top: 12px;
}

.class-tab-badge {
  display: inline-block;
  min-width: 18px;
  margin-left: 4px;
  padding: 0 6px;
  border-radius: 999px;
  font-size: 12px;
  line-height: 18px;
  text-align: center;
  color: var(--tint-ink);
  background: var(--tint-bg);
}

.class-empty-hint {
  padding: 12px 16px;
  border-radius: 10px;
  color: var(--tint-ink);
  background: var(--tint-bg);
}

.class-empty-hint.is-warn {
  color: var(--soft-warn-ink);
  background: var(--soft-warn-bg);
}

.reminder-list {
  display: grid;
  gap: 12px;
}

.notice-section {
  display: grid;
  gap: 12px;
}

.notice-section + .notice-section {
  padding-top: 18px;
  border-top: 1px solid var(--border);
}

.notice-section-head {
  display: grid;
  gap: 4px;
}

.notice-section-head strong {
  color: var(--text-primary);
}

.notice-section-head span {
  color: var(--text-secondary);
  font-size: 13px;
}

.reminder-item {
  display: grid;
  gap: 6px;
  padding: 12px 14px;
  border-radius: 10px;
  color: var(--soft-warn-ink);
  background: rgba(249, 199, 79, 0.18);
}

.reminder-item strong {
  color: var(--text-primary);
}

.reminder-item.is-notice {
  color: var(--soft-success-ink);
  background: var(--soft-success-bg);
}

.reminder-meta {
  color: var(--text-strong);
  font-size: 13px;
}

@media (max-width: 900px) {
  .class-profile-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
