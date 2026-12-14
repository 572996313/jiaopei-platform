<template>
  <!--
    班级档案：配置化列表样板页（对齐学员档案）。
    表格列 / 查询条件 / 按钮 / 新增编辑表单全部来自 sys_list_config（resource_code=education-classes），
    本页只保留代码侧不可配置的部分：班级编码输入框（编号规则建议号）、关联下拉与课时目标控件、
    导入向导、档案抽屉与 payload 组装。
    页面说明写进列表配置的 page_json.description，由 ConfigurableCrudPage 收进列表工具行的说明。
    机构/校区范围走 crud.fixedParams 强制附加，不进 query_json——范围是安全边界，不是可配置条件。
  -->
  <ConfigurableCrudPage
    ref="classCrudPageRef"
    resource-code="education-classes"
    :crud="classCrud"
    @loaded="onClassesLoaded"
  >
    <!-- 班级编码用 CodeInput：新增时给出编号规则建议号，编辑时只显示已有编号 -->
    <template #field-classCode="{ model, mode }">
      <CodeInput
        v-model="model.classCode"
        resource="class"
        :mode="mode"
        placeholder="留空按编号规则自动生成"
      />
    </template>

    <!-- 关联下拉按当前机构（教师再按当前校区）收窄，见 ClassOptionSelect -->
    <template #field-campusId="{ model, disabled }">
      <ClassOptionSelect
        v-model="model.campusId"
        kind="campus"
        label="校区"
        placeholder="选择所属校区"
        :clearable="false"
        :disabled="disabled"
      />
    </template>
    <template #field-termId="{ model, disabled }">
      <ClassOptionSelect v-model="model.termId" kind="term" label="学期" :disabled="disabled" />
    </template>
    <template #field-courseId="{ model, disabled }">
      <ClassOptionSelect v-model="model.courseId" kind="course" label="课程" :disabled="disabled" />
    </template>
    <template #field-classTypeId="{ model, disabled }">
      <ClassOptionSelect
        v-model="model.classTypeId"
        kind="classType"
        label="班型"
        :disabled="disabled"
      />
    </template>
    <template #field-teacherId="{ model, disabled }">
      <ClassOptionSelect
        v-model="model.teacherId"
        kind="teacher"
        label="主讲教师"
        :disabled="disabled"
      />
    </template>

    <!-- 课时目标三件事（口径 + 原值 + 整班总课时）收进一个对象值，提交时由宿主拆回 DTO -->
    <template #field-lessonTarget="{ model, disabled }">
      <ClassLessonTargetField :model="model" :disabled="disabled" />
    </template>
  </ConfigurableCrudPage>

  <!-- 班级档案抽屉：主档风险与任课教师维护；主档新增/编辑/删除走工具栏动作（配置驱动） -->
  <ClassProfileDrawer
    v-model="profileDrawerVisible"
    :class-id="profileClassId"
    @changed="classCrudPageRef?.reload()"
  />

  <!-- 批量导入班级主档：校区/学期/课程/班型/教师必须先存在，模板只解析编码 -->
  <XlsxImportDialog
    v-model="importVisible"
    title="批量导入班级档案"
    intro="一行 = 一个班级主档，建在当前登录账号所属机构下；同一校区下已存在同编码的班会跳过（不改资料），同校区重名会报错。本模板只建班级，不建校区/学期/课程/班型/教师，这些要先维护好。"
    upload-tip="只支持模板格式的 xlsx，内容须在第一个工作表，单次不超过 500 行；班级编码留空时按编号规则自动生成；状态填 planning / active / inactive / closed（规划中 / 启用 / 停用 / 已结课），留空按 planning"
    :columns="classImportColumns"
    :download-template="downloadClassImportTemplate"
    :preview="previewClassImport"
    :commit="commitClassImport"
    created-label="新建班级"
    created-hint="班级编码留空的行已按编号规则生成"
    @imported="classCrudPageRef?.reload()"
  />
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import {
  createTeachingClass,
  deleteTeachingClass,
  updateTeachingClass,
  type TeachingClassCreatePayload,
  type TeachingClassSummary,
  type TeachingClassUpdatePayload,
} from '@cornerstone/module-education/api/education'
import {
  commitClassImport,
  downloadClassImportTemplate,
  previewClassImport,
} from '@cornerstone/module-education/api/imports'
import { rememberClassOptions } from '@cornerstone/module-education/composables/classLabels'
import XlsxImportDialog from '../components/XlsxImportDialog.vue'
import type { ImportColumn } from '../components/import-columns'
import ClassLessonTargetField from './ClassLessonTargetField.vue'
import ClassOptionSelect from './ClassOptionSelect.vue'
import ClassProfileDrawer from './ClassProfileDrawer.vue'

const route = useRoute()
const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)

const classCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const profileDrawerVisible = ref(false)
const profileClassId = ref<string | null>(null)

/** 批量导入班级档案：预览表列与后端 cells 键一一对应 */
const importVisible = ref(false)
const classImportColumns: ImportColumn[] = [
  { key: 'classCode', label: '班级编码', width: 150 },
  { key: 'className', label: '班级名称', width: 150 },
  { key: 'campusCode', label: '校区编码', width: 110 },
  { key: 'termCode', label: '学期编码', width: 110 },
  { key: 'courseCode', label: '课程编码', width: 110 },
  { key: 'classTypeCode', label: '班型编码', width: 110 },
  { key: 'teacherCode', label: '教师编码', width: 110 },
  { key: 'capacityLimit', label: '容量', width: 80 },
  { key: 'weeklyLessons', label: '每周节数', width: 90 },
  { key: 'openedAt', label: '开班日期', width: 110 },
  { key: 'status', label: '状态', width: 90 },
  { key: 'remark', label: '备注', width: 160 },
]

/**
 * 编辑弹窗当前行：容量上限要和在班人数比较（跨字段、且行数据不在表单里），
 * 配置只能表达单字段校验，所以在 buildInitial 时记下来给 beforeSubmit 用。
 */
const currentEditRow = ref<TeachingClassSummary | null>(null)

/** 表单字段与后端 DTO 同名原样搬运；编码/名称去首尾空格，空串转 undefined */
function buildClassPayload(form: Record<string, any>) {
  const target = form.lessonTarget ?? {}
  return {
    termId: form.termId || null,
    courseId: form.courseId || null,
    classTypeId: form.classTypeId || null,
    classCode: String(form.classCode ?? '').trim(),
    className: String(form.className ?? '').trim(),
    teacherId: form.teacherId || null,
    capacityLimit: Number.isFinite(Number(form.capacityLimit))
      ? Number(form.capacityLimit)
      : 0,
    weeklyLessonsMode: target.mode ?? 'weekly',
    weeklyLessonsInput: target.input ?? null,
    totalLessons: target.total ?? null,
    status: form.status || 'planning',
    remark: trimToUndefined(form.remark),
  }
}

/** 列表每次取数后把本页班级记进名称缓存，档案抽屉与名册页回显都靠它 */
function onClassesLoaded(payload: { records: Record<string, any>[] }) {
  rememberClassOptions(
    payload.records.map((row) => ({
      id: String(row.id),
      classCode: row.classCode,
      className: row.className,
      campusId: row.campusId ? String(row.campusId) : null,
      termId: row.termId ? String(row.termId) : null,
    }))
  )
}

function openProfile(row?: Record<string, any> | null) {
  if (!row?.id) {
    return
  }
  rememberClassOptions([
    {
      id: String(row.id),
      classCode: row.classCode,
      className: row.className,
      campusId: row.campusId ? String(row.campusId) : null,
      termId: row.termId ? String(row.termId) : null,
    },
  ])
  profileClassId.value = String(row.id)
  profileDrawerVisible.value = true
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着当前机构/校区变。
 * ConfigurableCrudPage 每次取数都重新读 crud，范围切换后这里重算即生效。
 */
const classCrud = computed<CrudPageOptions>(() => ({
  resourceName: '班级',
  queryConditions: true,
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(scopeStore.campusId ? { campusId: scopeStore.campusId } : {}),
  },
  /** 班级主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) => {
    const clazz = row as TeachingClassSummary | undefined
    return clazz?.className || clazz?.classCode || (clazz?.id ? `#${clazz.id}` : '该班级')
  },
  beforeSubmit: (form, mode) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    // 容量是数字字段，但校验要看在班人数：配置只能表达单字段必填，跨字段关系在这里补
    if (mode === 'edit' && currentEditRow.value) {
      const active = Number(currentEditRow.value.currentStudents ?? 0)
      if (Number(form.capacityLimit ?? 0) < active) {
        return '容量上限不能小于当前在班人数'
      }
    }
    return null
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      const clazz = row as TeachingClassSummary
      currentEditRow.value = clazz
      return {
        campusId: clazz.campusId ? String(clazz.campusId) : '',
        classCode: clazz.classCode ?? '',
        className: clazz.className ?? '',
        termId: clazz.termId ? String(clazz.termId) : '',
        courseId: clazz.courseId ? String(clazz.courseId) : '',
        classTypeId: clazz.classTypeId ? String(clazz.classTypeId) : '',
        teacherId: clazz.teacherId ? String(clazz.teacherId) : '',
        capacityLimit: clazz.capacityLimit ?? 0,
        lessonTarget: {
          mode: clazz.weeklyLessonsMode ?? 'weekly',
          input: clazz.weeklyLessonsInput ?? null,
          total: clazz.totalLessons ?? null,
        },
        status: clazz.status ?? 'planning',
        openedAt: clazz.openedAt ?? '',
        remark: clazz.remark ?? '',
      }
    }
    currentEditRow.value = null
    return {
      // 新增默认落在横幅当前校区；「全部校区」时留空由用户选
      campusId: scopeStore.prefillCampusId ? String(scopeStore.prefillCampusId) : '',
      classCode: '',
      className: '',
      termId: '',
      courseId: '',
      classTypeId: '',
      teacherId: '',
      capacityLimit: 0,
      lessonTarget: { mode: 'weekly', input: null, total: null },
      status: 'planning',
      openedAt: '',
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    campusId: String(form.campusId ?? ''),
    openedAt: form.openedAt || null,
    ...buildClassPayload(form),
  }),
  buildUpdatePayload: (form, row) => {
    const clazz = row as TeachingClassSummary
    return {
      institutionId: clazz.institutionId || institutionId.value || '',
      // 校区与开班日期在编辑弹窗里不开放修改，沿用行上原值
      campusId: clazz.campusId ? String(clazz.campusId) : String(form.campusId ?? ''),
      openedAt: clazz.openedAt ?? null,
      ...buildClassPayload(form),
    }
  },
  createApi: async (payload) => {
    const created = await createTeachingClass(payload as TeachingClassCreatePayload)
    // 建在别的校区的班级，当前范围收窄着就看不见：把范围跟过去，不然用户以为没建成
    if (
      scopeStore.campusId &&
      created?.campusId &&
      String(created.campusId) !== String(scopeStore.campusId)
    ) {
      scopeStore.setCampus(String(created.campusId))
      return created
    }
    // 建在当前范围：直接打开档案抽屉，省一次「再去列表找这个班」
    if (created?.id) {
      profileClassId.value = String(created.id)
      profileDrawerVisible.value = true
    }
    return created
  },
  updateApi: (id, payload) => updateTeachingClass(id, payload as TeachingClassUpdatePayload),
  deleteApi: (id) => deleteTeachingClass(id),
  actionExtras: {
    delete: {
      confirmTitle: '删除班级',
      confirmMessage:
        '确定删除班级「{name}」吗？若班级仍有在班学员，删除会被拒绝。',
      successMessage: () => '班级已删除',
    },
  },
  extraActions: {
    'class-import': {
      handler: () => {
        importVisible.value = true
      },
    },
    // 工具栏动作：点击时 row 为空，目标行在 rows（当前勾选）里；档案只允许单条查看
    'class-profile': {
      handler: (_row, rows) => {
        const selected = rows ?? []
        if (selected.length !== 1) {
          ElMessage.warning(
            selected.length === 0
              ? '请先勾选要查看档案的班级'
              : '档案仅支持单条查看，请只勾选一条'
          )
          return
        }
        openProfile(selected[0])
      },
      toolbarDisabled: (rows) => rows.length !== 1,
      toolbarDisabledTip: (rows) =>
        rows.length === 0 ? '请先勾选要查看档案的班级' : '档案仅支持单条查看，请只勾选一条',
    },
  },
}))

/** 名册页/课表跳回来时带 ?classId=，缓存中的页签不会重新挂载，所以要盯着路由参数 */
function applyRouteClassId() {
  const value = route.query.classId
  if (!value) {
    return
  }
  profileClassId.value = String(value)
  profileDrawerVisible.value = true
}

watch(
  () => route.query.classId,
  () => {
    if (route.name !== 'classes') {
      return
    }
    applyRouteClassId()
  }
)

/** 切机构：关掉抽屉、回第一页重查（fixedParams 变了，停在原页会看着像没数据） */
watch(
  () => institutionStore.currentInstitutionId,
  async () => {
    profileClassId.value = null
    profileDrawerVisible.value = false
    currentEditRow.value = null
    // fixedParams 经 props 下发，要等父组件重渲染后子组件才拿到新机构；先等一拍再取数
    await nextTick()
    await classCrudPageRef.value?.resetAndReload()
  }
)

onMounted(async () => {
  await institutionStore.loadInstitutions()
  // 机构装载时上面那条 watch 会把班级清空，所以带 ?classId= 进来要等初始化完再落一次
  applyRouteClassId()
})
</script>
