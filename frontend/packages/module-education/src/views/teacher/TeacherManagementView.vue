<template>
  <!--
    教师档案：配置化列表（resource_code=education-teachers）。
    表格列 / 查询条件 / 按钮 / 新增编辑表单全部来自 sys_list_config；
    本页只保留代码侧不可配置的部分：学号/编码建议号控件、校区下拉（动态选项）、导入、导出、匹配账号与统计开关。
    机构与校区是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
  -->
  <article v-if="pageError" class="panel-card">
    <el-alert :title="pageError" type="error" show-icon :closable="false" />
  </article>

  <!-- 统计是整页视图开关：按钮在配置化工具栏里，面板由宿主 ref 控制显示 -->
  <div v-show="statsVisible" class="dashboard-grid education-stat-grid">
    <article class="stat-card">
      <div class="stat-label">教师数</div>
      <div class="stat-value">{{ teacherTotal }}</div>
      <div class="stat-hint">范围：{{ scopeStore.campusName(campusId) }}</div>
    </article>
    <article class="stat-card">
      <div class="stat-label">校区数</div>
      <div class="stat-value">{{ campuses.length }}</div>
      <div class="stat-hint">当前机构：{{ institutionName }}</div>
    </article>
  </div>

  <ConfigurableCrudPage
    ref="teacherCrudPageRef"
    resource-code="education-teachers"
    :crud="teacherCrud"
    @loaded="onTeachersLoaded"
  >
    <!-- 教师编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
    <template #field-teacherCode="{ model, mode }">
      <CodeInput
        v-model="model.teacherCode"
        resource="teacher"
        :mode="mode"
        placeholder="例如 TCH-20260609-001"
      />
    </template>

    <!-- 校区下拉的选项跟着机构走，静态配置装不下，由宿主提供控件 -->
    <template #field-campusId="{ model, disabled }">
      <el-select
        v-model="model.campusId"
        placeholder="选择校区"
        clearable
        filterable
        :disabled="disabled"
      >
        <el-option
          v-for="item in campuses"
          :key="item.id"
          :label="item.campusName || item.campusCode || `校区 #${item.id}`"
          :value="item.id"
        />
      </el-select>
    </template>
  </ConfigurableCrudPage>

  <TeacherImportDialog v-model="importVisible" @imported="teacherCrudPageRef?.reload()" />
  <TeacherAccountLinkDialog v-model="linkVisible" @linked="teacherCrudPageRef?.reload()" />
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { storeToRefs } from 'pinia'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import {
  batchDeleteTeachers,
  createTeacher,
  deleteTeacher,
  updateTeacher,
  type TeacherCreatePayload,
} from '@cornerstone/module-education/api/education'
import { exportTeachers } from '@cornerstone/module-education/api/teacherImport'
import TeacherAccountLinkDialog from '@cornerstone/module-education/views/teacher/TeacherAccountLinkDialog.vue'
import TeacherImportDialog from '@cornerstone/module-education/views/teacher/TeacherImportDialog.vue'

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
/** 校区范围是全站那一份：本页跟着横幅芯片收窄，「全部校区」就是不收窄的显式档 */
const { campusId, prefillCampusId } = storeToRefs(scopeStore)
const institutionId = computed(() => institutionStore.currentInstitutionId)
const institutionName = computed(() => institutionStore.currentInstitutionName)
/** 弹窗校区下拉与表格「校区」列的名称来源，机构全量，不随范围收窄 */
const campuses = computed(() => scopeStore.campuses)

const teacherCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const pageError = ref('')
const statsVisible = ref(false)
const teacherTotal = ref(0)
const importVisible = ref(false)
const linkVisible = ref(false)
const exporting = ref(false)

function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

/** 表单里与后端 DTO 同名的字段原样搬运；空串统一转 undefined，日期空串转 null */
function buildTeacherPayload(form: Record<string, any>) {
  return {
    campusId: form.campusId ? String(form.campusId) : undefined,
    teacherCode: String(form.teacherCode ?? '').trim(),
    teacherName: String(form.teacherName ?? '').trim(),
    phone: trimToUndefined(form.phone),
    employmentType: trimToUndefined(form.employmentType),
    status: trimToUndefined(form.status),
    hiredAt: form.hiredAt || null,
    // 负载上限：留空/0 都按「不限」处理，更新时显式传 null 才能清掉旧值
    maxWeeklyLessons:
      typeof form.maxWeeklyLessons === 'number' && Number.isFinite(form.maxWeeklyLessons)
        ? form.maxWeeklyLessons
        : null,
    maxDailyLessons:
      typeof form.maxDailyLessons === 'number' && Number.isFinite(form.maxDailyLessons)
        ? form.maxDailyLessons
        : null,
    remark: trimToUndefined(form.remark),
  }
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着机构/校区范围变。
 * 校区为空时不要放这个键，否则会把「全部校区」窄化成"无校区"。
 */
const teacherCrud = computed<CrudPageOptions>(() => ({
  resourceName: '教师',
  queryConditions: false,
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
  },
  /** 教师主展示字段是姓名/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    row?.teacherName || row?.teacherCode || (row?.id ? `#${row.id}` : '该教师'),
  beforeSubmit: (form) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    // 入职日期选填，但选了就不能是未来；校验器只能进 rules 的 required，这里补一条
    if (form.hiredAt && String(form.hiredAt) > todayValue()) {
      return '入职日期不能晚于今天'
    }
    return null
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        teacherCode: row.teacherCode ?? '',
        teacherName: row.teacherName ?? '',
        campusId: row.campusId ?? '',
        phone: row.phone ?? '',
        employmentType: row.employmentType ?? '',
        status: row.status ?? '',
        hiredAt: row.hiredAt ?? '',
        maxWeeklyLessons: row.maxWeeklyLessons ?? null,
        maxDailyLessons: row.maxDailyLessons ?? null,
        remark: row.remark ?? '',
      }
    }
    return {
      teacherCode: '',
      teacherName: '',
      // 范围收到具体校区就建进该校区；「全部校区」时回落账号默认校区
      campusId: prefillCampusId.value ?? '',
      phone: '',
      employmentType: '',
      status: '',
      hiredAt: '',
      maxWeeklyLessons: null,
      maxDailyLessons: null,
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildTeacherPayload(form),
  }),
  buildUpdatePayload: (form) => buildTeacherPayload(form),
  createApi: async (payload) => {
    const created = await createTeacher(payload as TeacherCreatePayload)
    // 建到别的校区、当前范围又收窄着，这条档案会筛不见：把范围跟过去，不然用户以为没建成
    if (campusId.value && created?.campusId && created.campusId !== campusId.value) {
      scopeStore.setCampus(created.campusId)
    }
    return created
  },
  updateApi: (id, payload) => updateTeacher(id, payload),
  deleteApi: (id) => deleteTeacher(id),
  batchDeleteApi: (rows) => batchDeleteTeachers(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除教师',
      confirmMessage: '确定删除教师「{name}」吗？',
      successMessage: () => '教师已删除',
    },
  },
  extraActions: {
    'teacher-import': {
      handler: () => {
        importVisible.value = true
      },
    },
    'teacher-export': {
      handler: () => {
        void handleExport()
      },
    },
    'teacher-link': {
      handler: () => {
        linkVisible.value = true
      },
    },
    'teacher-stats': {
      handler: () => {
        statsVisible.value = !statsVisible.value
      },
    },
  },
}))

/** 统计卡的教师数取当前筛选范围的总数 */
function onTeachersLoaded(payload: { total: number }) {
  teacherTotal.value = payload.total
}

/** 导出走列表当前的筛选条件，不带分页：拿到的就是"我筛出来的这批人" */
async function handleExport() {
  if (!institutionId.value) {
    ElMessage.warning('请先选择机构范围')
    return
  }
  const params = teacherCrudPageRef.value?.getQueryParams() ?? {}
  const keyword = typeof params.keyword === 'string' ? params.keyword : undefined
  exporting.value = true
  try {
    await exportTeachers({
      institutionId: institutionId.value,
      campusId: campusId.value,
      keyword,
    })
  } catch (error) {
    ElMessage.error(toMessage(error, '导出失败，请稍后重试'))
  } finally {
    exporting.value = false
  }
}

async function loadCampuses(id: string) {
  try {
    // 弹窗校区下拉与「校区」列的名称都取全站那一份机构级校区清单
    await scopeStore.loadCampuses(id)
  } catch (error) {
    pageError.value = toMessage(error, '校区数据加载失败')
  }
}

/** 换机构：范围参数变了，回第一页重查；校区清单也跟着新机构重取 */
watch(institutionId, async (value) => {
  teacherTotal.value = 0
  if (value) {
    await loadCampuses(value)
  }
  await teacherCrudPageRef.value?.resetAndReload()
})

/** 换校区：只影响列表范围，回第一页重查 */
watch(campusId, async () => {
  await teacherCrudPageRef.value?.resetAndReload()
})

onMounted(async () => {
  try {
    await institutionStore.loadInstitutions()
  } catch (error) {
    pageError.value = toMessage(error, '页面初始化失败')
  }
  if (institutionId.value) {
    await loadCampuses(institutionId.value)
  }
})
</script>
