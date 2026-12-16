import { registerWorkbenchDataAdapter } from '@cornerstone/core/extension/module-extensions'
import type { WorkbenchRuntimeContext } from '@cornerstone/core/extension/module-extensions'
import {
  fetchClassCount,
  fetchDayTimetable,
  fetchLessonAttendancePage,
  fetchStudentPage,
  fetchTeachers,
  type AttendanceLessonPage,
  type ScheduleLessonRecord,
  type TeacherSummary,
} from '@cornerstone/module-education/api/education'
import {
  fetchClassrooms,
  type ClassroomSummary,
} from '@cornerstone/module-organization/api/organization'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { classLabelOf, ensureClassLabels } from '@cornerstone/module-education/composables/classLabels'
import {
  compactTimeRange,
  lessonStatusLabel,
  lessonStatusTagType,
} from '@cornerstone/module-education/utils/schedule'

/**
 * 教培工作台的命名取数器（Data Adapter）。
 *
 * <p>底座工作台不认识"课次/点名/教师"这些业务名词，只按配置 data.adapter 找这里登记的取数器。
 * 原来 DashboardView 里的九块数据逻辑整段搬到这里，并借工作台运行时的 context.cache
 * 共享同一趟刷新内的主数据：今日课表 + 逐课次点名进度只请求一趟，范围/资源也只查询一趟，
 * 避免九张卡片各拉一遍（原页面的 N+1 在这里收敛为一次）。</p>
 */

interface BoardData {
  lessons: ScheduleLessonRecord[]
  attendancePages: Record<string, AttendanceLessonPage>
}

interface ResourceData {
  teachers: TeacherSummary[]
  classrooms: ClassroomSummary[]
  studentTotal: number
  classTotal: number
}

interface ReminderItem {
  key: string
  title: string
  text: string
}

function sharedLoad<T>(
  context: WorkbenchRuntimeContext,
  key: string,
  loader: () => Promise<T>
): Promise<T> {
  const cached = context.cache.get(key)
  if (cached) {
    return cached as Promise<T>
  }
  const promise = loader()
  context.cache.set(key, promise)
  return promise
}

function dateOf(params: Record<string, any>, context: WorkbenchRuntimeContext): string {
  const raw = params?.date
  return typeof raw === 'string' && raw.trim() ? raw.trim() : context.today
}

function limitOf(params: Record<string, any>, fallback: number): number {
  const value = Number(params?.limit ?? fallback)
  return Number.isFinite(value) && value > 0 ? Math.round(value) : fallback
}

function sortLessons(values: ScheduleLessonRecord[]): ScheduleLessonRecord[] {
  return [...values].sort((left, right) => {
    const leftKey = `${left.startTime || ''} ${left.id}`
    const rightKey = `${right.startTime || ''} ${right.id}`
    return leftKey.localeCompare(rightKey)
  })
}

// 与「课表与点名」口径一致：调课/补课课次仍要实际上课，可点名可结课；停课不产生考勤
function isAttendanceAllowedStatus(status?: string | null) {
  return (
    status === 'scheduled' ||
    status === 'rescheduled' ||
    status === 'makeup' ||
    status === 'completed'
  )
}

function canCompleteLesson(lesson: Pick<ScheduleLessonRecord, 'lessonStatus'>) {
  return (
    lesson.lessonStatus === 'scheduled' ||
    lesson.lessonStatus === 'rescheduled' ||
    lesson.lessonStatus === 'makeup'
  )
}

/** 主数据：今日课表 + 每个课次的点名进度；九张卡片共享同一趟 */
async function loadBoard(context: WorkbenchRuntimeContext, date: string): Promise<BoardData> {
  const institutionId = context.institutionId || useInstitutionStore().currentInstitutionId
  if (!institutionId) {
    return { lessons: [], attendancePages: {} }
  }
  return sharedLoad(context, `education-board:${institutionId}:${date}`, async () => {
    const scopeStore = useEducationScopeStore()
    // 校区范围由横幅芯片初始化；这里 await 一次，保证首屏那趟查询按已落定的范围取数
    await scopeStore.initScope(institutionId)
    const campusId = scopeStore.campusId
    const lessons = sortLessons(
      await fetchDayTimetable({ institutionId, campusId, lessonDate: date })
    )
    await ensureClassLabels(
      institutionId,
      lessons.map((item) => item.classId)
    )
    const pages = await Promise.all(
      lessons.map(async (lesson) => {
        try {
          return [lesson.id, await fetchLessonAttendancePage(lesson.id)] as const
        } catch {
          return null
        }
      })
    )
    const attendancePages: Record<string, AttendanceLessonPage> = {}
    for (const entry of pages) {
      if (entry) {
        attendancePages[entry[0]] = entry[1]
      }
    }
    return { lessons, attendancePages }
  })
}

/** 范围与资源：教师/教室列表、学员总数（分页接口取 total）与班级数量（服务端统计接口） */
async function loadResources(context: WorkbenchRuntimeContext): Promise<ResourceData> {
  const institutionId = context.institutionId || useInstitutionStore().currentInstitutionId
  if (!institutionId) {
    return { teachers: [], classrooms: [], studentTotal: 0, classTotal: 0 }
  }
  return sharedLoad(context, `education-resources:${institutionId}`, async () => {
    const scopeStore = useEducationScopeStore()
    await scopeStore.initScope(institutionId)
    const campusId = scopeStore.campusId
    const [teacherList, classroomList, studentPage, classCount] = await Promise.all([
      fetchTeachers({ institutionId, campusId }),
      // 不传校区时后端返回全部教室；之前未选校区会跳过加载，导致"教室数量：0"
      fetchClassrooms(campusId),
      // 学员档案是机构级（校区由班级推导），所以这一条不随校区收窄
      fetchStudentPage({ institutionId, page: 1, pageSize: 1 }),
      // 班级改成按需搜索后走服务端统计接口
      fetchClassCount({ institutionId, campusId }),
    ])
    return {
      teachers: teacherList,
      classrooms: classroomList,
      studentTotal: studentPage.total,
      classTotal: classCount,
    }
  })
}

/** ================= 业务口径的展示工具（原 DashboardView 搬过来） ================= */

function normalizeTeacherIds(values?: Array<string | number> | null) {
  return Array.from(new Set((values || []).map((item) => String(item))))
}

function formatInstitution(id?: string | null) {
  if (!id) {
    return '未选择'
  }
  const matched = useInstitutionStore().institutions.find((item) => item.id === id)
  return matched?.orgName || matched?.shortName || matched?.orgCode || `机构 #${id}`
}

function formatCampus(id?: string | null) {
  const scopeStore = useEducationScopeStore()
  if (!id) {
    return scopeStore.campusName(null)
  }
  return scopeStore.campusName(id)
}

function formatClass(id?: string | null) {
  if (!id) {
    return '未分配班级'
  }
  return classLabelOf(id)
}

function formatClassroom(id: string | number | null | undefined, resources: ResourceData) {
  if (!id) {
    return '未分配教室'
  }
  const matched = resources.classrooms.find((item) => String(item.id) === String(id))
  return matched?.classroomName || matched?.classroomCode || `教室 #${id}`
}

function formatTeacherNames(
  values: Array<string | number> | null | undefined,
  resources: ResourceData
) {
  const ids = normalizeTeacherIds(values)
  if (ids.length === 0) {
    return '未分配教师'
  }
  return ids
    .map((id) => {
      const matched = resources.teachers.find((item) => String(item.id) === id)
      return matched?.teacherName || matched?.teacherCode || `教师 #${id}`
    })
    .join('、')
}

function attendanceProgressText(lesson: ScheduleLessonRecord, board: BoardData) {
  if (lesson.lessonStatus === 'cancelled') {
    return '已停课，无需点名'
  }
  const page = board.attendancePages[lesson.id]
  if (!page) {
    return lesson.lessonStatus === 'completed' ? '已结课，待回查点名' : '待加载点名进度'
  }
  return `已点 ${page.summary.markedCount} / 应到 ${page.summary.expectedCount}`
}

function pendingLessons(board: BoardData): ScheduleLessonRecord[] {
  return sortLessons(
    board.lessons.filter((lesson) => {
      if (!isAttendanceAllowedStatus(lesson.lessonStatus) || !canCompleteLesson(lesson)) {
        return false
      }
      const page = board.attendancePages[lesson.id]
      if (!page) {
        return true
      }
      return page.summary.markedCount < page.summary.expectedCount
    })
  )
}

function readyLessons(board: BoardData): ScheduleLessonRecord[] {
  return sortLessons(
    board.lessons.filter((lesson) => {
      if (!canCompleteLesson(lesson)) {
        return false
      }
      const page = board.attendancePages[lesson.id]
      return Boolean(
        page &&
        page.summary.expectedCount > 0 &&
        page.summary.markedCount >= page.summary.expectedCount
      )
    })
  )
}

function reminderItems(board: BoardData): ReminderItem[] {
  const items: ReminderItem[] = []
  for (const lesson of board.lessons) {
    const page = board.attendancePages[lesson.id]
    if (page?.message) {
      items.push({
        key: `${lesson.id}-attendance-message`,
        title:
          `${formatClass(lesson.classId)} ${compactTimeRange(lesson.startTime, lesson.endTime) || ''}`.trim(),
        text: page.message,
      })
    }
    if (lesson.remark) {
      items.push({
        key: `${lesson.id}-remark`,
        title: `${formatClass(lesson.classId)} 变动备注`,
        text: lesson.remark,
      })
    }
    if (lesson.lessonStatus === 'cancelled') {
      items.push({
        key: `${lesson.id}-cancelled`,
        title: `${formatClass(lesson.classId)} 已取消`,
        text: '该课次已取消，请同步关注补课与通知安排。',
      })
    }
  }
  return items.slice(0, 8)
}

function weekdayLabel(weekday?: number | null) {
  switch (weekday) {
    case 1:
      return '周一'
    case 2:
      return '周二'
    case 3:
      return '周三'
    case 4:
      return '周四'
    case 5:
      return '周五'
    case 6:
      return '周六'
    case 7:
      return '周日'
    default:
      return '未知'
  }
}

function dateLabel(date: string) {
  const day = new Date(`${date}T00:00:00`)
  return `${date} ${weekdayLabel(day.getDay() === 0 ? 7 : day.getDay())}`
}

function scheduleTarget(date: string, focus?: string) {
  return {
    date,
    tab: 'management',
    focus: focus || undefined,
  }
}

/** ================= 取数器登记 ================= */

registerWorkbenchDataAdapter({
  name: 'education-stat-lessons',
  label: '今日课次指标',
  description: '今日课表总条数与日期说明。',
  params: [{ name: 'date', label: '日期（yyyy-MM-dd，占位 {{today}}）', defaultValue: '{{today}}' }],
  load: async (params, context) => {
    const date = dateOf(params as Record<string, any>, context)
    const board = await loadBoard(context, date)
    return { value: board.lessons.length, hint: `${dateLabel(date)} 的日课表` }
  },
})

registerWorkbenchDataAdapter({
  name: 'education-stat-pending',
  label: '待点名课次指标',
  description: '今日尚未完成点名的课次数。',
  params: [{ name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' }],
  load: async (params, context) => {
    const date = dateOf(params as Record<string, any>, context)
    const board = await loadBoard(context, date)
    return { value: pendingLessons(board).length, hint: '优先处理未完成点名的课次' }
  },
})

registerWorkbenchDataAdapter({
  name: 'education-stat-ready-complete',
  label: '待结课课次指标',
  description: '点名已覆盖应到学员、可以结课的课次数。',
  params: [{ name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' }],
  load: async (params, context) => {
    const date = dateOf(params as Record<string, any>, context)
    const board = await loadBoard(context, date)
    return { value: readyLessons(board).length, hint: '点名完成后可直接结课' }
  },
})

registerWorkbenchDataAdapter({
  name: 'education-stat-next-lesson',
  label: '下一节课指标',
  description: '按时间顺序的第一节待执行（scheduled）课次。',
  params: [{ name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' }],
  load: async (params, context) => {
    const date = dateOf(params as Record<string, any>, context)
    const [board, resources] = await Promise.all([loadBoard(context, date), loadResources(context)])
    const nextLesson = sortLessons(board.lessons).find(
      (lesson) => lesson.lessonStatus === 'scheduled'
    )
    if (!nextLesson) {
      return { value: '暂无', hint: '当前没有待执行课次' }
    }
    return {
      value: compactTimeRange(nextLesson.startTime, nextLesson.endTime) || '待定',
      hint: `${formatClass(nextLesson.classId)} / ${formatTeacherNames(nextLesson.teacherIds, resources)}`,
    }
  },
})

registerWorkbenchDataAdapter({
  name: 'education-today-queue',
  label: '今日执行清单',
  description: '待点名、可结课与变动提醒收敛成的待办条目，每项带可跳转的课表地址。',
  params: [
    { name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' },
    { name: 'limit', label: '最多条数', defaultValue: '5' },
  ],
  load: async (params, context) => {
    const settings = params as Record<string, any>
    const date = dateOf(settings, context)
    const limit = limitOf(settings, 5)
    const [board, resources] = await Promise.all([loadBoard(context, date), loadResources(context)])
    const queue: Array<Record<string, any>> = []
    for (const lesson of pendingLessons(board).slice(0, 3)) {
      queue.push({
        key: `${lesson.id}-pending`,
        title: `${compactTimeRange(lesson.startTime, lesson.endTime) || '待定时段'} ${formatClass(lesson.classId)} 待点名`,
        text: `${formatTeacherNames(lesson.teacherIds, resources)} / ${formatClassroom(lesson.classroomId, resources)} / ${attendanceProgressText(lesson, board)}`,
        meta: '立即点名',
        to: '/schedule',
        query: scheduleTarget(date, 'pending'),
      })
    }
    for (const lesson of readyLessons(board).slice(0, 2)) {
      queue.push({
        key: `${lesson.id}-complete`,
        title: `${compactTimeRange(lesson.startTime, lesson.endTime) || '待定时段'} ${formatClass(lesson.classId)} 可结课`,
        text: '点名状态已覆盖应到学员，可以进入「课表与点名」完成结课。',
        meta: '去结课',
        to: '/schedule',
        query: scheduleTarget(date, 'completed'),
      })
    }
    for (const item of reminderItems(board).slice(0, 2)) {
      queue.push({
        key: `${item.key}-reminder`,
        title: item.title,
        text: item.text,
        meta: '查看提醒',
        to: '/schedule',
        query: scheduleTarget(date, 'reminders'),
      })
    }
    return queue.slice(0, limit)
  },
})

registerWorkbenchDataAdapter({
  name: 'education-attendance-pending',
  label: '待点名课次列表',
  description: '未完成点名的课次列表，逐条可跳转到课表待办。',
  params: [
    { name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' },
    { name: 'limit', label: '最多条数', defaultValue: '4' },
  ],
  load: async (params, context) => {
    const settings = params as Record<string, any>
    const date = dateOf(settings, context)
    const limit = limitOf(settings, 4)
    const board = await loadBoard(context, date)
    return pendingLessons(board)
      .slice(0, limit)
      .map((lesson) => ({
        key: lesson.id,
        title: formatClass(lesson.classId),
        text: `${compactTimeRange(lesson.startTime, lesson.endTime) || '待定时段'} · ${attendanceProgressText(lesson, board)}`,
        meta: '去点名',
        to: '/schedule',
        query: scheduleTarget(date, 'pending'),
      }))
  },
})

registerWorkbenchDataAdapter({
  name: 'education-attendance-reminder',
  label: '变动提醒列表',
  description: '点名提示、变动备注与停课提醒。',
  params: [
    { name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' },
    { name: 'limit', label: '最多条数', defaultValue: '4' },
  ],
  load: async (params, context) => {
    const settings = params as Record<string, any>
    const date = dateOf(settings, context)
    const limit = limitOf(settings, 4)
    const board = await loadBoard(context, date)
    return reminderItems(board)
      .slice(0, limit)
      .map((item) => ({
        key: item.key,
        title: item.title,
        text: item.text,
        warning: true,
        to: '/schedule',
        query: scheduleTarget(date, 'reminders'),
      }))
  },
})

registerWorkbenchDataAdapter({
  name: 'education-lesson-rhythm',
  label: '今日课次节奏',
  description: '按时间顺序列出今日课次的时段、班级、教师、教室、状态与点名进度。',
  params: [{ name: 'date', label: '日期（占位 {{today}}）', defaultValue: '{{today}}' }],
  load: async (params, context) => {
    const date = dateOf(params as Record<string, any>, context)
    const [board, resources] = await Promise.all([loadBoard(context, date), loadResources(context)])
    return sortLessons(board.lessons).map((lesson) => ({
      key: lesson.id,
      time: compactTimeRange(lesson.startTime, lesson.endTime) || '待定',
      title: formatClass(lesson.classId),
      tag: {
        label: lessonStatusLabel(lesson.lessonStatus),
        type: lessonStatusTagType(lesson.lessonStatus),
      },
      text: `${formatTeacherNames(lesson.teacherIds, resources)} / ${formatClassroom(lesson.classroomId, resources)}`,
      progress: attendanceProgressText(lesson, board),
    }))
  },
})

registerWorkbenchDataAdapter({
  name: 'education-resource-summary',
  label: '范围与资源摘要',
  description: '当前机构、校区与班级/教师/学员/教室数量。',
  params: [],
  load: async (_params, context) => {
    const institutionStore = useInstitutionStore()
    const scopeStore = useEducationScopeStore()
    const institutionId = context.institutionId || institutionStore.currentInstitutionId
    const resources = await loadResources(context)
    const campusId = scopeStore.campusId
    return [
      { key: 'institution', label: '当前机构', value: formatInstitution(institutionId) },
      { key: 'campus', label: '当前校区', value: formatCampus(campusId) },
      { key: 'classes', label: '班级数量', value: resources.classTotal },
      { key: 'teachers', label: '教师数量', value: resources.teachers.length },
      { key: 'students', label: '学员数量（全机构）', value: resources.studentTotal },
      { key: 'classrooms', label: '教室数量', value: resources.classrooms.length },
    ]
  },
})
