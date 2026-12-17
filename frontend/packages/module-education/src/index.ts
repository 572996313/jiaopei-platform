import { defineAsyncComponent, h } from 'vue'
import { ElTag } from 'element-plus'
import type { RouteRecordRaw } from 'vue-router'
import {
  registerBannerActions,
  registerInvitationActions,
  registerListRenderer,
  registerPermissionLabels,
} from '@cornerstone/core/extension/module-extensions'
import { registerResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
// 副作用 import：登记教务工作台的九个命名取数器（统计卡/清单/提醒/节奏/资源摘要）
import '@cornerstone/module-education/workbenchCards'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { classTypeResourcePage } from '@cornerstone/module-education/views/course/classTypeDefinition'
import { courseCategoryLabelOf } from '@cornerstone/module-education/composables/courseLabels'
import {
  ANNOUNCEMENT_STATUS_OPTIONS,
  AUDIENCE_OPTIONS,
} from '@cornerstone/module-education/api/announcement'
import {
  compactTimeRange,
  lessonStatusLabel,
  lessonStatusTagType,
  timeSlotOptionLabel,
} from '@cornerstone/module-education/utils/schedule'
import { moneyText } from '@cornerstone/module-education/api/fee'

/**
 * 教务模块入口：对外只暴露路由清单。
 * 对底座的扩展点注册写在本文件，import 即完成注册。
 */

/** 教务模块路由：教师/学员/班级/课程/排课/考勤 */
export const educationRoutes: RouteRecordRaw[] = [
  {
    path: 'teachers',
    name: 'teachers',
    component: () => import('@cornerstone/module-education/views/teacher/TeacherManagementView.vue'),
  },
  {
    path: 'courses',
    name: 'courses',
    component: () => import('@cornerstone/module-education/views/course/CourseManagementView.vue'),
  },
  // 班型档案（/class-types）已迁菜单驱动：菜单节点 component=configurable-list，
  // 由兜底路由 MenuDrivenPage 渲染 ConfigurableListPage；配置装不下的部分在
  // views/course/classTypeDefinition.ts 登记。故此处不再保留静态路由。
  {
    path: 'students',
    name: 'students',
    component: () => import('@cornerstone/module-education/views/student/StudentManagementView.vue'),
  },
  {
    path: 'classes',
    name: 'classes',
    component: () => import('@cornerstone/module-education/views/teachingclass/ClassManagementView.vue'),
  },
  {
    path: 'class-roster',
    name: 'class-roster',
    component: () => import('@cornerstone/module-education/views/teachingclass/ClassRosterView.vue'),
  },
  {
    path: 'scheduling',
    name: 'scheduling',
    component: () => import('@cornerstone/module-education/views/schedule/ScheduleManageView.vue'),
  },
  {
    path: 'schedule',
    name: 'schedule',
    component: () => import('@cornerstone/module-education/views/schedule/ScheduleAttendanceView.vue'),
  },
  {
    path: 'attendance-overview',
    name: 'attendance-overview',
    component: () => import('@cornerstone/module-education/views/attendance/AttendanceOverviewView.vue'),
  },
  {
    path: 'schedule-timetable',
    name: 'schedule-timetable',
    component: () => import('@cornerstone/module-education/views/schedule/ScheduleTimetableView.vue'),
  },
  {
    path: 'schedule-completeness',
    name: 'schedule-completeness',
    component: () => import('@cornerstone/module-education/views/schedule/ScheduleCompletenessView.vue'),
  },
  {
    path: 'announcements',
    name: 'announcements',
    component: () => import('@cornerstone/module-education/views/announcement/AnnouncementCenterView.vue'),
  },
  {
    path: 'messages/subscriptions',
    name: 'message-subscriptions',
    component: () => import('@cornerstone/module-education/views/message/MessageSubscriptionView.vue'),
  },
  {
    path: 'messages',
    name: 'messages',
    component: () => import('@cornerstone/module-education/views/message/MessageCenterView.vue'),
  },
  {
    path: 'system/message-types',
    name: 'system-message-types',
    component: () => import('@cornerstone/module-education/views/message/MessageTypeManagementView.vue'),
  },
  {
    path: 'system/message-ledger',
    name: 'system-message-ledger',
    component: () => import('@cornerstone/module-education/views/message/MessageLedgerView.vue'),
  },
  {
    path: 'fee-ledger',
    name: 'fee-ledger',
    component: () => import('@cornerstone/module-education/views/fee/FeeLedgerView.vue'),
  },
  {
    path: 'fee-items',
    name: 'fee-items',
    component: () => import('@cornerstone/module-education/views/fee/FeeItemManagementView.vue'),
  },
]

/**
 * 本模块权限码的中文名与分组：只在权限选项接口不可用时作离线兜底，
 * 并给角色弹窗的权限网格提供分组名。权威中文名仍是 sys_menu 按钮节点。
 */
registerPermissionLabels([
  { code: 'education:schedule:write', label: '排课维护', group: '教务管理' },
  { code: 'education:attendance:write', label: '课次点名', group: '教务管理' },
  { code: 'education:attendance:manage', label: '考勤管理', group: '教务管理' },
  { code: 'education:class:write', label: '班级与学员维护', group: '教务管理' },
  { code: 'education:profile:write', label: '师生档案维护', group: '教务管理' },
  { code: 'education:catalog:write', label: '课程档案维护', group: '教务管理' },
  { code: 'education:fee:write', label: '收费台账与收款', group: '收费与财务' },
  { code: 'education:fee:config:write', label: '收费项目与价目', group: '收费与财务' },
  { code: 'announcement:write', label: '公告维护', group: '公告中心' },
  { code: 'message:item:write', label: '事项维护', group: '消息与事项' },
  { code: 'message:self:write', label: '个人订阅维护', group: '消息与事项' },
  { code: 'miniapp:access', label: '小程序端访问', group: '小程序端' },
])

/**
 * 本模块的侧边栏入口：**不需要在这里登记**（理由同组织模块）。
 * 排课与上课(15)、学员与班级(139)、基础资料(130)、公告中心(25) 都是 `sys_menu` 的顶层节点，
 * 顶层组的名称、顺序、图标与组内页面一律由已授权的菜单树驱动，后台改完刷新即生效。
 * 目录节点必须授给所有在职角色这条没变：漏授权时子页会被当成孤儿提升到根，
 * 于是那一张页面自己变成一个顶层图标，而不是整组消失（见 docs/前端交付说明.md 3.4）。
 */

/**
 * 教师档案列表的单元格渲染器：校区 id 要回显校区名，账号绑定要按 userId 出标签。
 * 配置化列表只存字段与渲染器名，名称数据由渲染器自己从范围 store 取。
 */
registerListRenderer({
  name: 'teacherCampus',
  label: 'teacherCampus(教师所属校区名)',
  render: (row) => {
    const campusId = row.campusId ? String(row.campusId) : ''
    if (!campusId) {
      return h('span', '未分配校区')
    }
    const scopeStore = useEducationScopeStore()
    return h('span', scopeStore.campusName(campusId) || campusId)
  },
})

registerListRenderer({
  name: 'teacherAccountBound',
  label: 'teacherAccountBound(教师账号绑定标签)',
  render: (row) =>
    h(ElTag, { type: row.userId ? 'success' : 'info', size: 'small' }, () =>
      row.userId ? '已绑定' : '未绑定'
    ),
})

/**
 * 课程档案列表的单元格渲染器：行里只有分类 id，名称由页面拉分类后记进本机缓存。
 * 分类是教务业务档案，不进底座渲染器表。
 */
registerListRenderer({
  name: 'courseCategory',
  label: 'courseCategory(课程所属分类名)',
  render: (row) => h('span', courseCategoryLabelOf(row.categoryId)),
})

/** 课程的启用状态：active=启用，其余按停用展示（与改造前手写页的标签口径一致） */
registerListRenderer({
  name: 'courseStatus',
  label: 'courseStatus(课程启用状态标签)',
  render: (row) =>
    h(ElTag, { type: row.status === 'active' ? 'success' : 'info', size: 'small' }, () =>
      row.status === 'active' ? '启用' : '停用'
    ),
})

/**
 * 班型档案列表的单元格渲染器：人数区间是两个字段合成一列，状态要按启用/停用出标签。
 * 班型是教务业务档案，不进底座渲染器表。
 */
registerListRenderer({
  name: 'classTypeStudentRange',
  label: 'classTypeStudentRange(班型人数区间)',
  render: (row) => h('span', `${row.minStudents ?? '-'} ~ ${row.maxStudents ?? '-'}`),
})

registerListRenderer({
  name: 'classTypeStatus',
  label: 'classTypeStatus(班型启用状态标签)',
  render: (row) =>
    h(ElTag, { type: row.status === 'active' ? 'success' : 'info', size: 'small' }, () =>
      row.status === 'active' ? '启用' : '停用'
    ),
})

/**
 * 班级档案列表的单元格渲染器：课时目标按录入口径回显、容量列把「在班/上限」合成一格。
 * 班级是教务业务档案，不进底座渲染器表。
 */
registerListRenderer({
  name: 'classLessonTarget',
  label: 'classLessonTarget(班级课时目标，按周/按月口径回显)',
  render: (row) => {
    const weekly = row.weeklyLessons
    if (weekly === null || weekly === undefined || weekly === '') {
      return h('span', { style: 'color:var(--text-muted)' }, '未设定')
    }
    const input = row.weeklyLessonsInput
    if (row.weeklyLessonsMode === 'monthly' && input !== null && input !== undefined) {
      return h('span', `${input} 节/月（≈每周 ${weekly} 节）`)
    }
    return h('span', `${weekly} 节/周`)
  },
})

registerListRenderer({
  name: 'classCapacity',
  label: 'classCapacity(班级在班人数/容量上限，超容标红)',
  render: (row) => {
    const current = Number(row.currentStudents ?? 0)
    const limit = row.capacityLimit
    const text = limit === null || limit === undefined ? `${current} / -` : `${current} / ${limit}`
    const over = limit !== null && limit !== undefined && current > Number(limit)
    return h('span', { style: over ? 'color:var(--el-color-danger)' : undefined }, text)
  },
})

/** 班级状态标签：planning/active/inactive/closed 四档，中文名与后端枚举一致 */
registerListRenderer({
  name: 'classStatus',
  label: 'classStatus(班级状态标签)',
  render: (row) => {
    const status = row.status ? String(row.status) : ''
    const labelMap: Record<string, string> = {
      planning: '规划中',
      active: '启用',
      inactive: '停用',
      closed: '已结课',
    }
    const tagMap: Record<string, 'info' | 'success' | 'warning' | 'danger'> = {
      planning: 'info',
      active: 'success',
      inactive: 'info',
      closed: 'warning',
    }
    return h(ElTag, { type: tagMap[status] ?? 'info', size: 'small' }, () =>
      labelMap[status] ?? (status || '—')
    )
  },
})

/* ===== 收费台账的金额渲染器 =====
 * 收费页的金额口径是「最多 4 位小数、至少 2 位」，与底座 amountCurrency 的
 * 「¥ + 2 位」不是同一套；未收费为负数表示预收要标黄，结余是可退金额要加粗。
 * 这三个口径只有收费业务在用，不进底座渲染器表。
 */

registerListRenderer({
  name: 'feeMoney',
  label: 'feeMoney(收费金额，最多 4 位小数)',
  render: (row, column) => h('span', moneyText(row[column.prop])),
})

registerListRenderer({
  name: 'feeUnpaid',
  label: 'feeUnpaid(未收费；负数=预收，标黄)',
  render: (row, column) => {
    const value = row[column.prop]
    return h(
      'span',
      { style: Number(value ?? 0) < 0 ? 'color:var(--el-color-warning)' : undefined },
      moneyText(value)
    )
  },
})

registerListRenderer({
  name: 'feeBalance',
  label: 'feeBalance(结余/可退金额，加粗)',
  render: (row, column) => h('b', moneyText(row[column.prop])),
})

/* ===== 排课管理的单元格渲染器 =====
 * 排课列表是多字段合成一列的典型：时段要拼名称/起止时间/星期，状态要带「待补课」「禁排」两枚附加标签，
 * 停补关联要按停课/补课状态转述关联原课。这些是排课业务口径，不进底座渲染器表。
 */

/** 时段列：时段名称 + 起止时间；没有时段名时退化到课次自带的起止时间 */
registerListRenderer({
  name: 'scheduleTimeSlot',
  label: 'scheduleTimeSlot(排课时段：名称 / 起止时间 / 星期)',
  render: (row) => {
    if (row.timeSlotName) {
      return h(
        'span',
        timeSlotOptionLabel(row.timeSlotName, row.startTime, row.endTime, row.lessonWeekday)
      )
    }
    const range = compactTimeRange(row.startTime, row.endTime)
    return h('span', range || (row.timeSlotId ? `时间段 #${row.timeSlotId}` : '未选择'))
  },
})

/** 教师列：后端回带的 teacherNames 与 teacherIds 按下标对齐，教师已删除时回落成裸 ID */
registerListRenderer({
  name: 'scheduleTeacherNames',
  label: 'scheduleTeacherNames(排课授课教师姓名，顿号拼接)',
  render: (row) => {
    const ids: Array<string | number> = Array.isArray(row.teacherIds) ? row.teacherIds : []
    if (ids.length === 0) {
      return h('span', '未选择')
    }
    const names: Array<string | null> = Array.isArray(row.teacherNames) ? row.teacherNames : []
    return h(
      'span',
      ids.map((id, index) => names[index] || `教师 #${id}`).join('、')
    )
  },
})

/** 状态列：主状态标签 + 待补课 + 禁排（悬浮展示服务端给出的禁排原因） */
registerListRenderer({
  name: 'scheduleLessonStatus',
  label: 'scheduleLessonStatus(课次状态 + 待补课 + 禁排标签)',
  render: (row) => {
    const messages: string[] = Array.isArray(row.ruleConflictMessages)
      ? row.ruleConflictMessages
      : []
    return h(
      'div',
      { style: 'display:flex;flex-direction:column;align-items:flex-start;gap:6px' },
      [
        h(ElTag, { type: lessonStatusTagType(row.lessonStatus), size: 'small' }, () =>
          lessonStatusLabel(row.lessonStatus)
        ),
        row.pendingMakeup === true
          ? h(ElTag, { size: 'small', type: 'danger', effect: 'plain' }, () => '待补课')
          : null,
        messages.length > 0
          ? h(
              ElTag,
              {
                size: 'small',
                type: 'danger',
                effect: 'plain',
                title: messages.join('；'),
              },
              () => '禁排'
            )
          : null,
      ]
    )
  },
})

/** 停补关联列：停课看是否已安排补课，停课补课行展示原课日期与班级（与跳转动作同源） */
registerListRenderer({
  name: 'scheduleLessonRelation',
  label: 'scheduleLessonRelation(停补关联摘要)',
  render: (row) => {
    if (row.lessonStatus === 'cancelled') {
      if (row.pendingMakeup === true) {
        return h('span', '未关联补课')
      }
      return h('span', row.pendingMakeup === false ? '已安排补课' : '—')
    }
    if (row.lessonStatus === 'makeup' && row.changeType === 'cancelled_makeup') {
      if (!row.relatedLessonDate) {
        return h('span', { style: 'color:var(--text-muted)' }, '补课原课缺失')
      }
      const clazz =
        row.relatedClassName || (row.relatedClassId ? `班级 #${row.relatedClassId}` : '未知班级')
      return h('span', `补 ${row.relatedLessonDate} ${clazz}`)
    }
    return h('span', '—')
  },
})

/* ===== 公告中心的单元格渲染器 =====
 * 公告列表是「多字段合成一列」的典型：阅读进度要拼 readCount/receiverTotal、
 * 发布与撤回是同一条时间线的两段留痕。这些是公告业务口径，不进底座渲染器表。
 */

/** 标题列：置顶公告在标题前加红色「置顶」标签（与接收端排前一致） */
registerListRenderer({
  name: 'announcementTitle',
  label: 'announcementTitle(公告标题 + 置顶标签)',
  render: (row) =>
    h('span', { style: 'display:inline-flex;align-items:center;gap:6px;min-width:0' }, [
      row.top ? h(ElTag, { type: 'danger', size: 'small' }, () => '置顶') : null,
      h(
        'span',
        {
          style: 'overflow:hidden;text-overflow:ellipsis;white-space:nowrap',
          title: row.title ? String(row.title) : undefined,
        },
        row.title ? String(row.title) : '-'
      ),
    ]),
})

/** 状态列：草稿/已发布/已撤回三档用不同颜色，中文名与后端枚举一一对应 */
registerListRenderer({
  name: 'announcementStatus',
  label: 'announcementStatus(公告状态标签)',
  render: (row) => {
    const option = ANNOUNCEMENT_STATUS_OPTIONS.find((item) => item.value === row.status)
    // 状态选项里的 tag 是普通字符串，el-tag 的 type 收窄成固定枚举，这里按枚举断言
    const tagType = (option?.tag ?? 'info') as 'info' | 'success' | 'warning' | 'danger'
    return h(ElTag, { type: tagType, size: 'small' }, () =>
      option?.label ?? (row.status ? String(row.status) : '—')
    )
  },
})

/** 接收对象列：存的是 teacher/parent/account 快照，按中文名顿号拼接 */
registerListRenderer({
  name: 'announcementAudience',
  label: 'announcementAudience(公告接收对象中文名)',
  render: (row) => {
    const values: string[] = Array.isArray(row.audienceCodes) ? row.audienceCodes : []
    if (!values.length) {
      return h('span', { style: 'color:var(--text-muted)' }, '未选择')
    }
    return h(
      'span',
      values
        .map((value) => AUDIENCE_OPTIONS.find((item) => item.value === value)?.label ?? value)
        .join('、')
    )
  },
})

/** 范围列：全校区/指定校区数 + 限定班级数 */
registerListRenderer({
  name: 'announcementScope',
  label: 'announcementScope(公告校区与班级范围)',
  render: (row) => {
    const parts: string[] = []
    parts.push(row.campusScope === 'part' ? `${row.campusIds?.length ?? 0} 个校区` : '全校区')
    if (row.classIds?.length) {
      parts.push(`${row.classIds.length} 个班级`)
    }
    return h('span', parts.join(' · '))
  },
})

/** 阅读进度列：草稿没有分母，显示「未发布」；已发布显示 已读/接收总数 */
registerListRenderer({
  name: 'announcementReadProgress',
  label: 'announcementReadProgress(公告已读/接收总数)',
  render: (row) =>
    row.status === 'draft'
      ? h('span', { style: 'color:var(--text-muted)' }, '未发布')
      : h('span', `${row.readCount ?? 0} / ${row.receiverTotal ?? 0}`),
})

/** 发布 / 撤回列：同一条时间线的两段留痕，撤回信息用灰字压在发布信息下方 */
registerListRenderer({
  name: 'announcementPublishMeta',
  label: 'announcementPublishMeta(公告发布与撤回留痕)',
  render: (row) => {
    const format = (value?: string | null) => (value ? value.replace('T', ' ').slice(0, 16) : '—')
    const lines: Array<ReturnType<typeof h>> = []
    if (row.publishedAt) {
      lines.push(
        h('div', `${row.publishedByName || '—'} · ${format(row.publishedAt)}`)
      )
    }
    if (row.recalledAt) {
      lines.push(
        h(
          'div',
          { style: 'color:var(--text-muted)' },
          `撤回 ${row.recalledByName || '—'} · ${format(row.recalledAt)}`
        )
      )
    }
    if (!lines.length) {
      return h('span', { style: 'color:var(--text-muted)' }, '—')
    }
    return h('div', lines)
  },
})

/**
 * 注册凭证页的行操作：邀请码可生成直达小程序注册页的太阳码。
 * 底座凭证页不认识"微信/小程序码"这类端能力，组件按扩展点注入操作列。
 */
registerInvitationActions([
  {
    key: 'education-wxacode',
    kinds: ['INVITE'],
    order: 10,
    component: defineAsyncComponent(
      () => import('@cornerstone/module-education/views/invitation/InvitationWxacodeAction.vue')
    ),
  },
])

/**
 * 顶栏右侧的全局入口：公告铃铛。它不属于任何一张页面（收件箱接口只认登录态、无权限码），
 * 底座横幅不认识"公告"这个概念，组件按 registerBannerActions 注入。
 */
registerBannerActions([
  {
    key: 'education-announcement-bell',
    order: 10,
    component: defineAsyncComponent(
      () => import('@cornerstone/module-education/views/announcement/AnnouncementBell.vue')
    ),
  },
])

/**
 * 配置化列表页「资源页定义」：菜单驱动页（ConfigurableListPage）按 resourceCode 查表，
 * 补齐「配置装不下」的宿主部分（fixedParams/payload/跨字段校验/字段控件）。
 * 班型档案已迁菜单驱动，这里登记它的定义（系统参数/文件等零宿主页不需要登记）。
 */
registerResourcePageDefinition('education-class-types', classTypeResourcePage)
