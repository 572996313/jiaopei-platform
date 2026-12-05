<template>
  <!--
    学员档案：配置化样板页。
    表格列 / 查询条件 / 按钮 / 新增编辑表单全部来自 sys_list_config（resource_code=education-students），
    本页只保留代码侧不可配置的部分：学号输入框（要带编号规则建议号）、导入向导、两个抽屉、帮助弹窗与 payload 组装。
    机构范围走 crud.fixedParams 强制附加，不进 query_json——机构是安全边界，不是可配置条件。
  -->
  <ConfigurableCrudPage
    ref="studentCrudPageRef"
    resource-code="education-students"
    :crud="studentCrud"
    @loaded="onStudentsLoaded"
  >
    <!-- 学号用 CodeInput：新增时给出编号规则建议号，编辑时只显示已有编号 -->
    <template #field-studentNo="{ model, mode }">
      <CodeInput
        v-model="model.studentNo"
        resource="student"
        :mode="mode"
        placeholder="留空按编号规则自动生成"
      />
    </template>
  </ConfigurableCrudPage>

  <!-- 家长联系人是"打电话才看"的明细，收进右侧抽屉，不占档案页的纵向预算 -->
  <StudentParentDrawer
    v-model="parentDrawerVisible"
    :institution-id="institutionId"
    :student-id="contactStudentId"
  />

  <!-- 单个学员的考勤汇总与逐课次明细，同样收进右侧抽屉 -->
  <StudentAttendanceDrawer
    v-model="attendanceDrawerVisible"
    :institution-id="institutionId"
    :student-id="attendanceStudentId"
  />

  <!-- 批量导入与教师导入同一套三步式：下载模板 → 校验预览 → 确认导入 -->
  <XlsxImportDialog
    v-model="importVisible"
    title="批量导入学员档案"
    intro="一行 = 一份学员档案，只建档、不创建登录账号。档案建在当前登录账号所属机构下；本机构已有同学号会跳过（不改资料）。学员档案是机构级的、没有校区列，校区由所在班级推导，分班请到「分班与名册」页。"
    upload-tip="只支持模板格式的 xlsx，内容须在第一个工作表，单次不超过 500 行；性别与学员状态填字典启用条目的中文名（导出文件里就是中文，改完可直接回灌）；学号留空时按编号规则自动生成"
    :columns="studentImportColumns"
    :download-template="downloadStudentImportTemplate"
    :preview="previewStudentImport"
    :commit="commitStudentImport"
    created-label="新建档案"
    created-hint="学号留空的行已按编号规则生成"
    @imported="studentCrudPageRef?.reload()"
  />

  <PageHelpDialog v-model="helpVisible" title="学员档案说明" :sections="helpSections" />
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { rememberStudentOptions } from '@cornerstone/module-education/composables/studentLabels'
import StudentParentDrawer from '../components/StudentParentDrawer.vue'
import StudentAttendanceDrawer from './StudentAttendanceDrawer.vue'
import XlsxImportDialog from '../components/XlsxImportDialog.vue'
import type { ImportColumn } from '../components/import-columns'
import {
  commitStudentImport,
  downloadStudentImportTemplate,
  previewStudentImport,
} from '@cornerstone/module-education/api/imports'
import {
  batchDeleteStudents,
  createStudent,
  deleteStudent,
  updateStudent,
  type StudentSummary,
} from '@cornerstone/module-education/api/education'

const router = useRouter()
const institutionStore = useInstitutionStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)

const studentCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 页面帮助：把培养使用习惯的口径说明收进弹窗，用户用熟后不必每天看 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '档案与入班分开',
    text: '本页只管学员本身。报名即入班，进班与报名渠道都在「分班与名册」维护。',
  },
  {
    title: '删除的影响',
    text: '删除学员会连带影响在班记录，请先确认该学员已无在读班级。',
  },
  {
    title: '行上动线',
    text: '「联系人」维护家长电话，「考勤」看这个孩子的出勤汇总，「在班」跳到名册看报过哪些班。',
  },
]

/** 批量导入学员档案：预览表列与后端 cells 键一一对应 */
const importVisible = ref(false)
const studentImportColumns: ImportColumn[] = [
  { key: 'studentNo', label: '学号', width: 150 },
  { key: 'studentName', label: '姓名', width: 110 },
  { key: 'gender', label: '性别', width: 80, dictType: 'gender' },
  { key: 'birthday', label: '出生日期', width: 120 },
  { key: 'guardianName', label: '监护人', width: 110 },
  { key: 'guardianPhone', label: '监护人电话', width: 130 },
  { key: 'status', label: '状态', width: 90, dictType: 'student_status' },
  { key: 'enrolledAt', label: '入学日期', width: 120 },
  { key: 'remark', label: '备注', width: 180 },
]

const parentDrawerVisible = ref(false)
const contactStudentId = ref<string | null>(null)

const attendanceDrawerVisible = ref(false)
const attendanceStudentId = ref<string | null>(null)

/** 新建时入学日期默认今天（与改造前一致），其余留空 */
function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

/** 表单里与后端 DTO 同名的字段原样搬运，空串统一转 undefined（后端按"未传"处理） */
function buildStudentPayload(form: Record<string, any>) {
  return {
    studentNo: String(form.studentNo ?? '').trim(),
    studentName: String(form.studentName ?? '').trim(),
    gender: trimToUndefined(form.gender),
    birthday: form.birthday || null,
    guardianName: trimToUndefined(form.guardianName),
    guardianPhone: trimToUndefined(form.guardianPhone),
    status: trimToUndefined(form.status),
    enrolledAt: form.enrolledAt || null,
    remark: trimToUndefined(form.remark),
  }
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着当前机构变。
 * ConfigurableCrudPage 每次取数都重新读 crud，机构切换后这里重算即生效。
 */
const studentCrud = computed<CrudPageOptions>(() => ({
  resourceName: '学员',
  queryConditions: true,
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  /** 学员主展示字段是姓名/学号，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) => {
    const student = row as StudentSummary | undefined
    return student?.studentName || student?.studentNo || (student?.id ? `#${student.id}` : '该学员')
  },
  beforeSubmit: () => (institutionId.value ? null : '请先选择机构范围'),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      const student = row as StudentSummary
      return {
        studentNo: student.studentNo ?? '',
        studentName: student.studentName ?? '',
        gender: student.gender ?? '',
        birthday: student.birthday ?? '',
        guardianName: student.guardianName ?? '',
        guardianPhone: student.guardianPhone ?? '',
        status: student.status ?? '',
        enrolledAt: student.enrolledAt ?? '',
        remark: student.remark ?? '',
      }
    }
    return {
      studentNo: '',
      studentName: '',
      gender: '',
      birthday: '',
      guardianName: '',
      guardianPhone: '',
      status: '',
      enrolledAt: todayValue(),
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value,
    ...buildStudentPayload(form),
  }),
  buildUpdatePayload: (form) => buildStudentPayload(form),
  createApi: (payload) => createStudent(payload),
  updateApi: (id, payload) => updateStudent(id, payload),
  deleteApi: (id) => deleteStudent(id),
  batchDeleteApi: (rows) => batchDeleteStudents(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除学员',
      confirmMessage: '确认删除学员「{name}」吗？删除会连带影响该学员的在班记录。',
      successMessage: () => '学员已删除',
    },
  },
  extraActions: {
    'student-import': {
      handler: () => {
        importVisible.value = true
      },
    },
    'student-contact': {
      handler: (row) => {
        const student = row as StudentSummary | undefined
        if (!student) {
          return
        }
        // 把这一行的姓名记进缓存，抽屉标题才不显示裸 ID
        rememberStudentOptions([student])
        contactStudentId.value = student.id
        parentDrawerVisible.value = true
      },
    },
    'student-attendance': {
      handler: (row) => {
        const student = row as StudentSummary | undefined
        if (!student) {
          return
        }
        rememberStudentOptions([student])
        attendanceStudentId.value = student.id
        attendanceDrawerVisible.value = true
      },
    },
    'student-roster': {
      handler: (row) => {
        const student = row as StudentSummary | undefined
        if (!student) {
          return
        }
        // 报名即入班，名册就是报名记录；把学员带过去当筛选条件
        rememberStudentOptions([student])
        void router.push({ path: '/class-roster', query: { studentId: String(student.id) } })
      },
    },
    'student-help': {
      handler: () => {
        helpVisible.value = true
      },
    },
  },
}))

/** 列表每次取数后把本页学员记进名称缓存，抽屉标题与名册页的回显都靠它 */
function onStudentsLoaded(payload: { records: Record<string, any>[] }) {
  rememberStudentOptions(
    payload.records.map((row) => ({
      id: String(row.id),
      studentNo: row.studentNo,
      studentName: row.studentName,
    }))
  )
}

/** 切机构：关掉抽屉、回第一页重查（范围参数变了，停在原页会看着像没数据） */
watch(
  () => institutionStore.currentInstitutionId,
  async () => {
    contactStudentId.value = null
    parentDrawerVisible.value = false
    attendanceStudentId.value = null
    attendanceDrawerVisible.value = false
    // fixedParams 经 props 下发，要等父组件重渲染后子组件才拿到新机构；先等一拍再取数
    await nextTick()
    await studentCrudPageRef.value?.resetAndReload()
  }
)

onMounted(async () => {
  await institutionStore.loadInstitutions()
})
</script>
