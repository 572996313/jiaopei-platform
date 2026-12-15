<template>
  <!--
    分班与名册：配置化列表样板页（对齐班级档案）。
    表格列 / 查询条件 / 按钮 / 新增入班表单全部来自 sys_list_config（resource_code=education-class-roster），
    本页只保留代码侧不可配置的部分：班级与学员两个远程搜索控件（查询区 + 表单各一对）、
    批量分班导入向导、家长联系人抽屉、帮助弹窗与 payload 组装。
    机构/校区范围走 crud.fixedParams 强制附加，不进 query_json——范围是安全边界，不是可配置条件。
  -->
  <ConfigurableCrudPage
    ref="rosterPageRef"
    resource-code="education-class-roster"
    :crud="rosterCrud"
    :initial-query="initialQuery"
  >
    <!-- 查询区的班级/学员：query_json 里 type=custom，按 modelKey 渲染这两个插槽 -->
    <template #query-classId="{ value, setValue }">
      <ClassSelect
        :model-value="String(value ?? '')"
        :institution-id="institutionId"
        :campus-id="campusId"
        placeholder="全部班级"
        @update:model-value="setValue"
      />
    </template>
    <template #query-studentId="{ value, setValue }">
      <StudentSelect
        :model-value="String(value ?? '') || null"
        :institution-id="institutionId"
        placeholder="姓名或学号"
        @update:model-value="setValue"
      />
    </template>

    <!-- 新增入班弹窗里的同两款控件；班级按当前校区收窄，学员按当前机构搜索 -->
    <template #field-classId="{ model, disabled }">
      <ClassSelect
        v-model="model.classId"
        :institution-id="institutionId"
        :campus-id="campusId"
        :disabled="disabled"
      />
    </template>
    <template #field-studentId="{ model, disabled }">
      <StudentSelect
        v-model="model.studentId"
        :institution-id="institutionId"
        :disabled="disabled"
      />
    </template>
  </ConfigurableCrudPage>

  <!-- 家长联系人是"打电话才看"的明细，收进右侧抽屉，不占名册页的表格空间 -->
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
    @imported="rosterPageRef?.reload()"
  />

  <!-- 口径说明只在第一次上手时需要，收进帮助，不在工具栏每天占一行 -->
  <PageHelpDialog v-model="helpVisible" title="分班与名册说明" :sections="helpSections" />
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScope } from '@cornerstone/module-education/composables/useEducationScope'
import { rememberStudentOptions } from '@cornerstone/module-education/composables/studentLabels'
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
  type ClassStudentCreatePayload,
  type ClassStudentViewRecord,
} from '@cornerstone/module-education/api/education'

const route = useRoute()
const institutionStore = useInstitutionStore()
const { institutionId, campusId } = useEducationScope()

const rosterPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const parentDrawerVisible = ref(false)
const contactStudentId = ref<string | null>(null)
const helpVisible = ref(false)
const importVisible = ref(false)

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
    text: '勾选一行后点工具栏的「联系人」，在右侧抽屉里维护该学员的家长联系电话，不占用名册页的表格空间。',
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
const classStudentImportColumns: ImportColumn[] = [
  { key: 'classCode', label: '班级编码', width: 150 },
  { key: 'campusCode', label: '校区编码', width: 110 },
  { key: 'studentNo', label: '学号', width: 150 },
  { key: 'studentName', label: '姓名', width: 110 },
  { key: 'channel', label: '来源渠道', width: 120, dictType: 'enrollment_channel' },
  { key: 'joinedAt', label: '入班日期', width: 120 },
  { key: 'remark', label: '备注', width: 180 },
]

/**
 * 深链接初值：学员档案会带 ?studentId=，班级档案将来会带 ?classId=。
 * 只在列表首次加载配置时合并；页签被缓存后路由再变化，由下面 watch 调 applyQuery。
 */
const initialQuery = computed<Record<string, string>>(() => {
  const values: Record<string, string> = {}
  if (route.query.classId) {
    values.classId = String(route.query.classId)
  }
  if (route.query.studentId) {
    values.studentId = String(route.query.studentId)
  }
  return values
})

function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

/** 从行上进入联系人抽屉：行自带学员名称，先记进缓存供抽屉标题回显 */
function openParentDrawer(row?: ClassStudentViewRecord | null) {
  if (!row?.studentId) {
    ElMessage.warning('该行没有学员信息，无法查看联系人')
    return
  }
  rememberStudentOptions([
    { id: row.studentId, studentNo: row.studentNo, studentName: row.studentName },
  ])
  contactStudentId.value = String(row.studentId)
  parentDrawerVisible.value = true
}

const rosterCrud = computed<CrudPageOptions>(() => ({
  resourceName: '入班关系',
  queryConditions: true,
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
  },
  /** 移除确认框里要说清「是哪个学员、哪个班」，不能只显示学员名 */
  formatRowName: (row) => {
    const relation = row as ClassStudentViewRecord | undefined
    const student =
      relation?.studentName ||
      relation?.studentNo ||
      (relation?.studentId ? `学员 #${relation.studentId}` : '该学员')
    const clazz =
      relation?.className ||
      relation?.classCode ||
      (relation?.classId ? `班级 #${relation.classId}` : '该班级')
    return `${student} · ${clazz}`
  },
  buildInitial: () => {
    // 按当前筛选预填：先按班级筛选再点「新增入班」时，不用重选一次班级
    const query = rosterPageRef.value?.getQueryValues() ?? {}
    return {
      classId: query.classId ? String(query.classId) : '',
      studentId: query.studentId ? String(query.studentId) : '',
      status: 'active',
      channel: '',
      joinedAt: todayValue(),
      leftAt: '',
      remark: '',
    }
  },
  beforeSubmit: (form) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    // 起止日期是跨字段关系，配置只能表达单字段必填，这条在本页补
    if (form.joinedAt && form.leftAt && String(form.leftAt) < String(form.joinedAt)) {
      return '离班日期不能早于入班日期'
    }
    return null
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    classId: String(form.classId ?? ''),
    studentId: String(form.studentId ?? ''),
    status: form.status || 'active',
    channel: trimToUndefined(form.channel),
    joinedAt: form.joinedAt || todayValue(),
    leftAt: form.leftAt || null,
    remark: trimToUndefined(form.remark),
  }),
  createApi: (payload) => createClassStudent(payload as ClassStudentCreatePayload),
  deleteApi: (id) => deleteClassStudent(id),
  actionExtras: {
    delete: {
      confirmTitle: '移出班级',
      confirmMessage: '确认将「{name}」移出班级吗？移除只断开名册关系，不删除学员档案。',
      successMessage: () => '学员已移出班级',
    },
  },
  extraActions: {
    'roster-import': {
      handler: () => {
        importVisible.value = true
      },
    },
    'roster-help': {
      handler: () => {
        helpVisible.value = true
      },
    },
    // 工具栏动作：点击时 row 为空，目标行在 rows（当前勾选）里；联系人只允许单条查看
    'roster-parent': {
      handler: (_row, rows) => {
        const selected = rows ?? []
        if (selected.length !== 1) {
          ElMessage.warning(
            selected.length === 0
              ? '请先勾选要查看联系人的学员'
              : '联系人仅支持单条查看，请只勾选一条'
          )
          return
        }
        openParentDrawer(selected[0] as ClassStudentViewRecord)
      },
      toolbarDisabled: (rows) => rows.length !== 1,
      toolbarDisabledTip: (rows) =>
        rows.length === 0 ? '请先勾选要查看联系人的学员' : '联系人仅支持单条查看，请只勾选一条',
    },
  },
}))

/** 档案页跳过来时带 ?classId= / ?studentId=，缓存中的页签不会重新挂载，所以要盯着路由参数 */
function applyRouteFilters() {
  void rosterPageRef.value?.applyQuery({
    classId: route.query.classId ? String(route.query.classId) : '',
    studentId: route.query.studentId ? String(route.query.studentId) : '',
  })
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

/** 切机构：关抽屉、清空上一个机构留下的班级/学员等筛选，再回第一页重查 */
watch(
  () => institutionStore.currentInstitutionId,
  async (next, prev) => {
    // fixedParams 经 props 下发，要等父组件重渲染后子组件才拿到新机构；先等一拍再取数
    await nextTick()
    if (!next) {
      return
    }
    if (!prev) {
      // 首次装载机构（null → 首个机构）不算切换：此时 resetQuery 会把深链接种进来的
      // ?classId= / ?studentId= 一起清掉，只按新范围回第一页重查
      await rosterPageRef.value?.resetAndReload()
      return
    }
    parentDrawerVisible.value = false
    contactStudentId.value = null
    await rosterPageRef.value?.resetQuery()
  }
)

onMounted(async () => {
  await institutionStore.loadInstitutions()
})
</script>
