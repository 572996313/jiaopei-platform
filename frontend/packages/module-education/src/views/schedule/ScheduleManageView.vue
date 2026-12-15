<template>
  <!--
    排课管理：配置化列表样板页（对齐分班与名册）。
    表格列 / 查询条件 / 按钮全部来自 sys_list_config（resource_code=education-schedule-lessons），
    本页只保留代码侧不可配置的部分：学期/班级/排课日期三个查询控件（排课日期选完即切换）、
    新增/编辑排课的冲突预检弹窗、周期计划/排课规则弹窗、帮助弹窗与路由深链。
    机构/校区范围走 crud.fixedParams 强制附加，不进 query_json——范围是安全边界，不是可配置条件。
  -->
  <section v-if="pageError" class="education-page">
    <article class="panel-card">
      <el-alert :title="pageError" type="error" show-icon :closable="false" />
    </article>
  </section>

  <section v-if="!ready && !pageError" class="education-page">
    <article class="panel-card">
      <div class="schedule-loading-tip">页面加载中…</div>
    </article>
  </section>

  <ConfigurableCrudPage
    v-if="ready"
    ref="schedulePageRef"
    resource-code="education-schedule-lessons"
    :crud="scheduleCrud"
    :initial-query="seededQuery"
    @loaded="handleLoaded"
  >
    <!-- 查询区：query_json 里三个字段都是 type=custom，按 modelKey 渲染对应插槽 -->
    <template #query-termId="{ value, setValue }">
      <el-select
        :model-value="String(value ?? '')"
        class="schedule-query-select"
        placeholder="筛选学期"
        clearable
        filterable
        @update:model-value="onTermChange($event, setValue)"
      >
        <el-option
          v-for="item in terms"
          :key="item.id"
          :label="item.termName || item.termCode || `学期 #${item.id}`"
          :value="item.id"
        />
      </el-select>
    </template>
    <template #query-classId="{ value, setValue }">
      <ClassSelect
        :model-value="String(value ?? '')"
        :institution-id="institutionId"
        :campus-id="campusId"
        :term-id="termId"
        placeholder="筛选班级"
        @update:model-value="onClassChange($event, setValue)"
      />
    </template>
    <template #query-lessonDate="{ value, setValue }">
      <el-date-picker
        :model-value="String(value ?? '') || undefined"
        class="schedule-query-date"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="全部日期"
        clearable
        @update:model-value="onDateChange($event, setValue)"
      />
    </template>
  </ConfigurableCrudPage>

  <ScheduleLessonFormDialog
    v-model="dialogVisible"
    :mode="dialogMode"
    :lesson="dialogLesson"
    :prefill="dialogPrefill"
    :institution-id="String(institutionId || '')"
    :scope-campus-id="campusId"
    :scope-term-id="termId"
    :scope-class-id="classId"
    :institutions="institutions"
    :campuses="campuses"
    :terms="terms"
    :time-slots="timeSlots"
    :default-date="lessonDate"
    :format-class="formatClass"
    @saved="handleLessonSaved"
  />

  <SchedulePlanWizardDialog
    v-model="planWizardVisible"
    :institution-id="String(institutionId || '')"
    :edit-plan="planEditing"
    :terms="terms"
    :teachers="teachers"
    :classrooms="classrooms"
    :time-slots="timeSlots"
    :scope-campus-id="campusId"
    :scope-class-id="classId"
    :lookup-loading="lookupLoading"
    :format-campus="formatCampus"
    @saved="handlePlanSaved"
  />

  <SchedulePlanListDialog
    ref="planListRef"
    v-model="planListVisible"
    :institution-id="String(institutionId || '')"
    :teachers="teachers"
    :classrooms="classrooms"
    :time-slots="timeSlots"
    :scope-campus-id="campusId"
    :scope-class-id="classId"
    :format-class="formatClass"
    @create="openPlanWizard(null)"
    @edit="openPlanWizard"
    @changed="reloadLessons"
  />

  <ScheduleRuleListDialog
    ref="ruleListRef"
    v-model="ruleListVisible"
    :institution-id="String(institutionId || '')"
    :teachers="teachers"
    :classrooms="classrooms"
    :campuses="campuses"
    :time-slots="timeSlots"
    :scope-campus-id="campusId"
    @create="openRuleEditor(null)"
    @edit="openRuleEditor"
    @changed="reloadLessons"
  />

  <ScheduleRuleEditorDialog
    v-model="ruleEditorVisible"
    :institution-id="String(institutionId || '')"
    :edit-rule="ruleEditing"
    :teachers="teachers"
    :classrooms="classrooms"
    :time-slots="timeSlots"
    :scope-campus-id="campusId"
    :lookup-loading="lookupLoading"
    :format-campus="formatCampus"
    @saved="handleRuleSaved"
  />

  <PageHelpDialog v-model="helpVisible" title="排课管理说明" :sections="helpSections" />
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { storeToRefs } from 'pinia'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'
import {
  deleteScheduleLesson,
  fetchTeachers,
  type ScheduleLessonRecord,
  type SchedulePlanRecord,
  type ScheduleRuleRecord,
  type TeacherSummary,
} from '@cornerstone/module-education/api/education'
import {
  fetchClassrooms,
  fetchTimeSlots,
  type ClassroomSummary,
  type TimeSlotSummary,
} from '@cornerstone/module-organization/api/organization'
import { useEducationScope } from '@cornerstone/module-education/composables/useEducationScope'
import {
  classLabelOf,
  rememberClassOptions,
} from '@cornerstone/module-education/composables/classLabels'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import ScheduleLessonFormDialog from './ScheduleLessonFormDialog.vue'
import SchedulePlanWizardDialog from './SchedulePlanWizardDialog.vue'
import SchedulePlanListDialog from './SchedulePlanListDialog.vue'
import ScheduleRuleListDialog from './ScheduleRuleListDialog.vue'
import ScheduleRuleEditorDialog from './ScheduleRuleEditorDialog.vue'
import ClassSelect from '../components/ClassSelect.vue'

type QuerySetter = (value: unknown) => void

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const { termId } = storeToRefs(scopeStore)
/**
 * 校区范围在横幅那颗芯片上选，本页跟着它筛课次。
 * 教师/教室/时段字典是排课弹窗用的，列表名称由后端回带，字典仍按机构/全量拉取。
 */
const { institutions, institutionId, campuses, campusId, terms, loadScope } = useEducationScope()
const route = useRoute()
const router = useRouter()

/** 页面帮助：把原常驻说明收进弹窗，用户用熟后不必每天看 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '本页管什么',
    text: '本页维护排课计划与课次；点名、结课、停课、补课等执行操作在「课表与点名」。',
  },
  {
    title: '范围与日期',
    text: '校区范围走顶部横幅的校区芯片；学期、班级点「查询」才生效；排课日期是「看哪一天」的导航，选中即切换。',
  },
  {
    title: '周期计划与规则',
    text: '「周期计划」和「排课规则」是自动生成课次的来源，手工新增的课次会与自动排课一起列出。',
  },
]

const schedulePageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 页面初始化（机构/范围字典/深链校验）完成后才挂列表，避免首取缺机构参数或种错条件 */
const ready = ref(false)
const pageError = ref('')
const lookupLoading = ref(false)

const teachers = ref<TeacherSummary[]>([])
const classrooms = ref<ClassroomSummary[]>([])
const timeSlots = ref<TimeSlotSummary[]>([])

/** 当前查询条件镜像（列表取数后按 queryModel 同步），供排课弹窗预填与行操作使用 */
const classId = ref<string | null>(null)
const lessonDate = ref<string | null>(null)

/** 列表首次加载配置时合并的深链初值（?date/?classId/?termId） */
const seededQuery = ref<Record<string, string>>({})
/** editId 深链：等列表加载出目标行后再一次性打开编辑弹窗 */
const pendingEditId = ref('')

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const dialogLesson = ref<ScheduleLessonRecord | null>(null)
const dialogPrefill = ref<Record<string, string> | null>(null)

const planWizardVisible = ref(false)
const planListVisible = ref(false)
const planEditing = ref<SchedulePlanRecord | null>(null)
const planListRef = ref<InstanceType<typeof SchedulePlanListDialog> | null>(null)

const ruleListVisible = ref(false)
const ruleEditorVisible = ref(false)
const ruleEditing = ref<ScheduleRuleRecord | null>(null)
const ruleListRef = ref<InstanceType<typeof ScheduleRuleListDialog> | null>(null)

const campusMap = computed(() => {
  return new Map(
    campuses.value.map((item) => [
      item.id,
      item.campusName || item.campusCode || `校区 #${item.id}`,
    ])
  )
})

function formatCampus(id?: string | null) {
  if (!id) {
    return '未选择'
  }
  return campusMap.value.get(id) || `校区 #${id}`
}

function formatClass(id?: string | null) {
  return classLabelOf(id)
}

const scheduleCrud = computed<CrudPageOptions>(() => ({
  resourceName: '排课',
  queryConditions: true,
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
  },
  /** 删除确认框要说清「哪一天、哪个班」，与原先手写的确认文案保持一致 */
  formatRowName: (row) => {
    const lesson = row as ScheduleLessonRecord | undefined
    const date = lesson?.lessonDate || '未设置日期'
    const clazz =
      lesson?.className ||
      lesson?.classCode ||
      (lesson?.classId ? classLabelOf(lesson.classId) : '未知班级')
    return `${date} ${clazz}`
  },
  deleteApi: (id) => deleteScheduleLesson(id),
  actionExtras: {
    delete: {
      confirmTitle: '删除排课',
      confirmMessage: '确认删除 {name} 的排课吗？',
      successMessage: () => '排课已删除',
    },
  },
  extraActions: {
    'schedule-create': {
      handler: () => {
        openCreateDialog()
      },
    },
    'schedule-plan-list': {
      handler: () => {
        planListVisible.value = true
      },
    },
    'schedule-rule-list': {
      handler: () => {
        ruleListVisible.value = true
      },
    },
    'schedule-help': {
      handler: () => {
        helpVisible.value = true
      },
    },
    'schedule-edit': {
      handler: (row) => {
        openEditDialog(row as ScheduleLessonRecord)
      },
    },
    // 停课补课行：跳到关联的原停课（原课日期/班级由后端回带，不再逐条拉详情）
    'schedule-related-jump': {
      visible: (row) => {
        const lesson = row as ScheduleLessonRecord | undefined
        return (
          lesson?.lessonStatus === 'makeup' &&
          lesson?.changeType === 'cancelled_makeup' &&
          Boolean(lesson?.relatedLessonId) &&
          Boolean(lesson?.relatedLessonDate)
        )
      },
      handler: (row) => {
        const lesson = row as ScheduleLessonRecord | undefined
        if (!lesson?.relatedLessonDate) {
          return
        }
        const values: Record<string, unknown> = {
          lessonDate: String(lesson.relatedLessonDate),
        }
        if (lesson.relatedClassId) {
          values.classId = String(lesson.relatedClassId)
        }
        void schedulePageRef.value?.applyQuery(values)
      },
    },
  },
}))

/** 学期下拉写回共享 store：后续切到课表/考勤页用的是同一个学期 */
function onTermChange(next: string | null | undefined, setValue: QuerySetter) {
  const value = next ? String(next) : ''
  setValue(value)
  scopeStore.setTerm(value || null)
}

function onClassChange(next: string | null | undefined, setValue: QuerySetter) {
  const value = next ? String(next) : ''
  setValue(value)
  classId.value = value || null
}

/** 排课日期是「看哪一天」的导航：选完立刻重查，不要求再点「查询」 */
function onDateChange(next: string | null | undefined, setValue: QuerySetter) {
  const value = next ? String(next) : ''
  setValue(value)
  lessonDate.value = value || null
  void schedulePageRef.value?.applyQuery({ lessonDate: value })
}

async function refreshScopeData() {
  if (!institutionId.value) {
    terms.value = []
    teachers.value = []
    classrooms.value = []
    timeSlots.value = []
    scopeStore.setTerm(null)
    classId.value = null
    lessonDate.value = null
    return
  }

  lookupLoading.value = true
  pageError.value = ''
  try {
    await loadScope()
    await loadSupportingOptions()

    if (scopeStore.termId && !terms.value.some((item) => item.id === scopeStore.termId)) {
      scopeStore.setTerm(null)
      await loadScope()
    }
  } catch (error) {
    pageError.value = toMessage(error, '范围数据加载失败')
  } finally {
    lookupLoading.value = false
  }
}

async function loadSupportingOptions() {
  if (!institutionId.value) {
    teachers.value = []
    classrooms.value = []
    timeSlots.value = []
    return
  }

  const [teacherList, classroomList, timeSlotList] = await Promise.all([
    fetchTeachers({ institutionId: institutionId.value }),
    fetchClassrooms(null),
    fetchTimeSlots(institutionId.value),
  ])

  teachers.value = teacherList
  classrooms.value = classroomList
  timeSlots.value = timeSlotList
}

function reloadLessons() {
  void schedulePageRef.value?.reload()
}

/** 列表每次取数后：回填班级名称缓存、同步查询镜像/学期 store、消费一次性的 editId */
function handleLoaded(payload: {
  total: number
  records: Record<string, any>[]
  aggregates: unknown
}) {
  const records = payload.records as ScheduleLessonRecord[]
  // 行上已带班级名称，记进缓存让排课弹窗里的班级回显无需再等按 id 补取
  rememberClassOptions(
    records
      .filter((row) => row.classId)
      .map((row) => ({
        id: String(row.classId),
        className: row.className ?? null,
        classCode: row.classCode ?? null,
      }))
  )
  // 查询条件以列表的 queryModel 为准（重置会清空条件），这里同步回学期 store 与弹窗预填镜像
  const values = schedulePageRef.value?.getQueryValues() ?? {}
  const nextTerm = values.termId ? String(values.termId) : null
  if (scopeStore.termId !== nextTerm) {
    scopeStore.setTerm(nextTerm)
  }
  classId.value = values.classId ? String(values.classId) : null
  lessonDate.value = values.lessonDate ? String(values.lessonDate) : null

  const targetId = pendingEditId.value
  if (targetId) {
    // 只尝试一次：目标不在当前页时与原手写页一致，不做自动翻页
    pendingEditId.value = ''
    const target = records.find((item) => String(item.id) === targetId)
    if (target) {
      openEditDialog(target)
    }
  }
}

function openCreateDialog() {
  dialogMode.value = 'create'
  dialogLesson.value = null
  dialogPrefill.value = null
  dialogVisible.value = true
}

function openEditDialog(lesson: ScheduleLessonRecord) {
  dialogMode.value = 'edit'
  dialogLesson.value = lesson
  dialogPrefill.value = null
  dialogVisible.value = true
}

function handleLessonSaved(message: string) {
  ElMessage.success(message)
  reloadLessons()
}

function openPlanWizard(plan: SchedulePlanRecord | null) {
  planEditing.value = plan
  planWizardVisible.value = true
}

function handlePlanSaved(message: string) {
  ElMessage.success(message)
  planListRef.value?.reload()
  reloadLessons()
}

function openRuleEditor(rule: ScheduleRuleRecord | null) {
  ruleEditing.value = rule
  ruleEditorVisible.value = true
}

function handleRuleSaved(message: string) {
  ElMessage.success(message)
  ruleListRef.value?.reload()
}

/** 执行页跳转带参：create=1 直接打开新增弹窗（周课表空格点击），editId 直接打开编辑 */
function openCreateFromRoute(
  query: typeof route.query,
  date: string,
  queryClassId: string
) {
  dialogMode.value = 'create'
  dialogLesson.value = null
  // 校区取全站范围、学期取校验之后的值：学期不存在时 refreshScopeData 已把它清回 null
  dialogPrefill.value = {
    ...(date ? { lessonDate: date } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
    ...(scopeStore.termId ? { termId: scopeStore.termId } : {}),
    ...(typeof query.timeSlotId === 'string' && query.timeSlotId
      ? { timeSlotId: query.timeSlotId }
      : {}),
    ...(typeof query.classroomId === 'string' && query.classroomId
      ? { classroomId: query.classroomId }
      : {}),
    ...(queryClassId ? { classId: queryClassId } : {}),
  }
  dialogVisible.value = true
  // create=1 是一次性动作标记：留在地址里会让页签「刷新页面」把弹窗重新弹出来，消费掉即抹掉
  void router.replace({
    path: route.path,
    query: { ...route.query, create: undefined },
  })
}

/** 页面停留时从执行页等入口带参跳转：只覆盖路由里出现的条件，其余保留（与原手写页一致） */
async function applyRouteQueryChange() {
  const query = route.query
  const date = typeof query.date === 'string' && query.date ? query.date : ''
  const queryClassId = typeof query.classId === 'string' && query.classId ? query.classId : ''
  const queryTermId = typeof query.termId === 'string' && query.termId ? query.termId : ''
  const values: Record<string, string> = {}
  if (date) {
    lessonDate.value = date
    values.lessonDate = date
  }
  if (queryTermId && scopeStore.termId !== queryTermId) {
    scopeStore.setTerm(queryTermId)
    await refreshScopeData()
  }
  if (queryTermId) {
    values.termId = scopeStore.termId || ''
  }
  if (queryClassId) {
    classId.value = queryClassId
    values.classId = queryClassId
  }
  // 路由没带学期时沿用共享 store 的学期（与原来下拉直接绑 store 一致）：
  // 页签缓存期间别的页面改过学期，这里把列表条件补齐
  if (!queryTermId) {
    const currentTerm = schedulePageRef.value?.getQueryValues().termId
    const storeTerm = scopeStore.termId || null
    if ((currentTerm ? String(currentTerm) : null) !== storeTerm) {
      values.termId = storeTerm || ''
    }
  }
  if (query.create === '1') {
    openCreateFromRoute(query, date, queryClassId)
  } else if (typeof query.editId === 'string' && query.editId) {
    pendingEditId.value = query.editId
  }
  if (Object.keys(values).length > 0) {
    await schedulePageRef.value?.applyQuery(values)
  } else {
    await schedulePageRef.value?.reload()
  }
}

async function initializePage() {
  lookupLoading.value = true
  pageError.value = ''
  try {
    await institutionStore.loadInstitutions()
    if (institutionId.value) {
      await refreshScopeData()
    }
    const query = route.query
    const date = typeof query.date === 'string' && query.date ? query.date : ''
    const queryClassId = typeof query.classId === 'string' && query.classId ? query.classId : ''
    const queryTermId = typeof query.termId === 'string' && query.termId ? query.termId : ''
    if (queryTermId && scopeStore.termId !== queryTermId) {
      scopeStore.setTerm(queryTermId)
      await refreshScopeData()
    }
    seededQuery.value = {
      ...(date ? { lessonDate: date } : {}),
      ...(queryClassId ? { classId: queryClassId } : {}),
      ...(scopeStore.termId ? { termId: scopeStore.termId } : {}),
    }
    lessonDate.value = date || null
    classId.value = queryClassId || null
    if (query.create === '1') {
      openCreateFromRoute(query, date, queryClassId)
    } else if (typeof query.editId === 'string' && query.editId) {
      pendingEditId.value = query.editId
    }
    ready.value = true
  } catch (error) {
    pageError.value = toMessage(error, '页面初始化失败')
  } finally {
    lookupLoading.value = false
  }
}

// 换机构：store 的 reset() 已清空校区范围，本页清自己选的筛选并重新加载范围字典
watch(
  () => institutionStore.currentInstitutionId,
  async (next, prev) => {
    // 首次装载机构（null → 首个机构）由 initializePage 处理：这里 resetQuery 会把深链条件一起清掉
    if (!next || !prev) {
      return
    }
    // fixedParams 经 props 下发，要等父组件重渲染后子组件才拿到新机构；先等一拍再取数
    await nextTick()
    scopeStore.setTerm(null)
    classId.value = null
    lessonDate.value = null
    dialogVisible.value = false
    planWizardVisible.value = false
    planListVisible.value = false
    ruleEditorVisible.value = false
    ruleListVisible.value = false
    pendingEditId.value = ''
    await refreshScopeData()
    if (!ready.value) {
      return
    }
    await schedulePageRef.value?.resetQuery()
  }
)

// 页面停留时从执行页等入口带参跳转也要生效（初始化时由 initializePage 处理）
watch(
  () => [
    route.name,
    route.query.date,
    route.query.classId,
    route.query.termId,
    route.query.create,
    route.query.editId,
    route.query.timeSlotId,
    route.query.classroomId,
  ],
  () => {
    if (route.name !== 'scheduling' || !ready.value) {
      return
    }
    void applyRouteQueryChange()
  }
)

onMounted(() => {
  initializePage()
})
</script>

<style scoped>
.schedule-loading-tip {
  padding: 32px;
  text-align: center;
  color: var(--text-secondary);
}

.schedule-query-select {
  width: 160px;
}

.schedule-query-date {
  width: 150px;
}
</style>
