import type { RouteRecordRaw } from 'vue-router'
import { defineAsyncComponent, h } from 'vue'
import { ElTag } from 'element-plus'
import {
  onInstitutionReset,
  registerBannerChips,
  registerListRenderer,
  registerPermissionLabels,
  registerWorkbenchContextParam,
} from '@cornerstone/core/extension/module-extensions'
import { registerResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { timeSlotTemplateLabelOf } from '@cornerstone/module-organization/composables/timeSlotLabels'
import { WEEKDAY_OPTIONS } from '@cornerstone/module-organization/views/components/time-slot-utils'
import { classroomResourcePage } from '@cornerstone/module-organization/views/classroomDefinition'

/**
 * 组织主数据模块入口：对外只暴露路由清单，其余（页面/API/store）由包内相对路径引用。
 * 对底座的扩展点注册写在这里，import 本入口即完成注册，
 * 所以壳工程装配清单必须引到本文件（只挂路由不引入口 = 扩展点不生效）。
 */

/** 组织模块路由：校区与学期 / 校区默认账号 / 教室 / 时段模板 / 节次明细 */
export const organizationRoutes: RouteRecordRaw[] = [
  {
    path: 'campus',
    name: 'campus',
    component: () => import('@cornerstone/module-organization/views/CampusManagementView.vue'),
  },
  {
    path: 'campus-accounts',
    name: 'campus-accounts',
    component: () =>
      import('@cornerstone/module-organization/views/CampusAccountManagementView.vue'),
  },
  // 教室管理（/classrooms）已迁菜单驱动：菜单节点 component=configurable-list，
  // 由兜底路由 MenuDrivenPage 渲染 ConfigurableListPage；配置装不下的部分在
  // views/classroomDefinition.ts 登记。故此处不再保留静态路由。
  {
    path: 'time-slots',
    name: 'time-slots',
    component: () => import('@cornerstone/module-organization/views/TimeSlotTemplateView.vue'),
  },
  {
    path: 'time-slot-list',
    name: 'time-slot-list',
    component: () => import('@cornerstone/module-organization/views/TimeSlotListView.vue'),
  },
]

/**
 * 本模块权限码的中文名与分组：只在权限选项接口不可用时作离线兜底，
 * 并给角色弹窗的权限网格提供分组名。权威中文名仍是 sys_menu 按钮节点。
 */
registerPermissionLabels([
  { code: 'organization:write', label: '组织维护', group: '组织档案' },
])

/**
 * 教室列表的单元格渲染器：行里只有校区 id，名称从全站范围 store 取；
 * 状态按空闲/占用/维护出标签（与改造前手写页的标签口径一致）。
 */
registerListRenderer({
  name: 'classroomCampus',
  label: 'classroomCampus(教室所属校区名)',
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
  name: 'classroomStatus',
  label: 'classroomStatus(教室状态标签)',
  render: (row) => {
    const map: Record<string, { label: string; type: 'info' | 'warning' }> = {
      idle: { label: '空闲', type: 'info' },
      occupied: { label: '占用', type: 'info' },
      maintenance: { label: '维护', type: 'warning' },
    }
    const item = map[String(row.status ?? '')]
    return h(ElTag, { type: item?.type ?? 'info', size: 'small' }, () =>
      item?.label ?? (row.status ? String(row.status) : '-')
    )
  },
})

/** 校区状态：规划中/启用中/暂停中/已关闭，只有「启用中」用成功色，其余中性 */
registerListRenderer({
  name: 'campusStatus',
  label: 'campusStatus(校区状态标签)',
  render: (row) => {
    const value = String(row.status ?? '')
    const label =
      value === 'active'
        ? '启用中'
        : value === 'suspended'
          ? '暂停中'
          : value === 'closed'
            ? '已关闭'
            : '规划中'
    const type: 'success' | 'warning' | 'info' =
      value === 'active' ? 'success' : value === 'suspended' ? 'warning' : 'info'
    return h(ElTag, { type, size: 'small' }, () => label)
  },
})

/** 学期状态：启用/草稿/归档，只有「启用」用成功色 */
registerListRenderer({
  name: 'termStatus',
  label: 'termStatus(学期状态标签)',
  render: (row) => {
    const value = String(row.status ?? '')
    const label = value === 'active' ? '启用' : value === 'archived' ? '归档' : '草稿'
    return h(ElTag, { type: value === 'active' ? 'success' : 'info', size: 'small' }, () => label)
  },
})

/** 学期起止日期：两个字段合成一列，与改造前手写页的「开始 至 结束」口径一致 */
registerListRenderer({
  name: 'termDateRange',
  label: 'termDateRange(学期起止日期)',
  render: (row) =>
    h('span', `${row.startDate || '-'} 至 ${row.endDate || '-'}`),
})

/** 节次来源：模板生成的显示模板名，手工录入的显示「手工新增」 */
registerListRenderer({
  name: 'timeSlotSource',
  label: 'timeSlotSource(节次来源模板名)',
  render: (row) =>
    h('span', row.templateId ? timeSlotTemplateLabelOf(String(row.templateId)) : '手工新增'),
})

/** 节次星期：1..7 映射周一..周日 */
registerListRenderer({
  name: 'timeSlotWeekday',
  label: 'timeSlotWeekday(节次星期)',
  render: (row) => {
    const weekday = Number(row.weekday)
    const label = WEEKDAY_OPTIONS.find((item) => item.value === weekday)?.label || '-'
    return h('span', label)
  },
})

/** 节次适用校区：有 campusId 取全站范围 store 的名称，空表示机构通用 */
registerListRenderer({
  name: 'timeSlotCampus',
  label: 'timeSlotCampus(节次适用校区)',
  render: (row) => {
    if (!row.campusId) {
      return h('span', '机构通用')
    }
    const scopeStore = useEducationScopeStore()
    const campusId = String(row.campusId)
    return h('span', scopeStore.campusName(campusId) || campusId)
  },
})

/** 节次起止时间：两个时间字段合成一列 */
registerListRenderer({
  name: 'timeSlotRange',
  label: 'timeSlotRange(节次起止时间)',
  render: (row) => h('span', `${row.startTime || '-'} - ${row.endTime || '-'}`),
})

/** 节次状态：启用/停用 */
registerListRenderer({
  name: 'timeSlotStatus',
  label: 'timeSlotStatus(节次状态标签)',
  render: (row) =>
    h(ElTag, { type: row.status === 'active' ? 'success' : 'info', size: 'small' }, () =>
      row.status === 'active' ? '启用' : '停用'
    ),
})

/**
 * 本模块的侧边栏入口：**不需要在这里登记**。
 * 「基础资料」是 `sys_menu` 里的顶层目录（id 130），顶层组名、组间顺序、图标、组内页面与顺序
 * 全部由当前用户已授权的菜单树驱动（见 core 的 AppLayout），后台改名/改序/换图标/挪页面即生效。
 * 以前在这里写死的 `groupOrder: 40` 与八条 `prefixes` 正是"客户调了 sort_no、界面不动"的根因；
 * 删掉之后跨模块的三张档案页（教师/课程/班型）也跟着目录认，不再需要手工补前缀。
 */

/** 机构切换/退出登录时清空本模块维护的教学范围（校区/学期） */
onInstitutionReset(() => {
  useEducationScopeStore().reset()
})

/**
 * 工作台上下文参数：配置里写 {{campusId}} 时解析成当前校区范围（整数值，未选=空串表示全部校区）。
 * 底座不认识"校区"这个业务概念，所以由组织模块经扩展点贡献。
 */
registerWorkbenchContextParam({
  name: 'campusId',
  label: '当前校区范围（来自横幅校区芯片）',
  init: () =>
    useEducationScopeStore().initScope(useInstitutionStore().currentInstitutionId),
  resolve: () => useEducationScopeStore().campusId,
})

/**
 * 横幅上的校区范围芯片：底座不认识"校区"这个概念，组件按 registerBannerChips 注入机构芯片右侧。
 * 它同时是 campusId 的初值来源（进系统/换机构时 initScope 落账号默认校区），
 * 所以业务模块没装配时页面一律按"全部校区"跑，不会拿不到范围。
 */
registerBannerChips([
  {
    key: 'organization-campus-scope',
    order: 100,
    component: defineAsyncComponent(
      () => import('@cornerstone/module-organization/views/components/CampusScopeChip.vue')
    ),
  },
])

/**
 * 配置化列表页「资源页定义」：菜单驱动页（ConfigurableListPage）按 resourceCode 查表，
 * 补齐「配置装不下」的宿主部分（fixedParams/payload/字段控件/保存后跟随校区副作用）。
 * 教室管理已迁菜单驱动，这里登记它的定义。
 */
registerResourcePageDefinition('organization-classrooms', classroomResourcePage)
