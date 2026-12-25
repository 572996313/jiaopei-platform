<template>
  <section class="education-page course-page">
    <article v-if="pageError" class="panel-card">
      <el-alert :title="pageError" type="error" show-icon :closable="false" />
    </article>

    <!-- 课程分类是课程的从属档案，跟着课程同屏；班型与课程无关（建班级时才选），已独立成「班型档案」页。
         它只列常用列并封顶三行，再长也不把下面的课程主表挤出首屏。 -->
    <article class="panel-card resource-card course-category-card">
      <div class="education-table-head">
        <div class="panel-title">课程分类</div>
      </div>
      <div class="table-toolbar">
        <el-button v-if="canManage" type="primary" @click="openCourseCategoryDialog('create')"
          >新增分类</el-button
        >
      </div>
      <!-- 分类是全量小表,排序走 Element Plus 本地比较,不发请求 -->
      <el-table
        :data="courseCategories"
        border
        row-key="id"
        highlight-current-row
        :max-height="AUX_TABLE_MAX_HEIGHT"
      >
        <el-table-column prop="categoryCode" label="分类编码" width="150" fixed="left" sortable />
        <el-table-column
          prop="categoryName"
          label="分类名称"
          min-width="200"
          show-overflow-tooltip
          sortable
        />
        <el-table-column label="状态" width="100" prop="status" sortable>
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">{{ enabledStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="90" align="right" sortable />
        <el-table-column prop="remark" label="备注" min-width="240" show-overflow-tooltip />
        <el-table-column v-if="canManage" label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCourseCategoryDialog('edit', row)"
              >编辑</el-button
            >
            <el-button link type="danger" @click="confirmDeleteCourseCategory(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </article>

    <!--
      课程主表：配置化列表（resource_code=education-courses）。
      列 / 查询条件 / 按钮 / 新增编辑表单来自 sys_list_config；
      本页只保留代码侧不可配置的部分：课程编码建议号控件、课程分类下拉（选项是本页分类卡的同一份数据）。
      机构是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
    -->
    <ConfigurableCrudPage
      ref="courseCrudPageRef"
      class="course-crud-page"
      resource-code="education-courses"
      :crud="courseCrud"
    >
      <!-- 课程编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
      <template #field-courseCode="{ model, mode }">
        <CodeInput v-model="model.courseCode" resource="course" :mode="mode" />
      </template>

      <!-- 课程分类下拉的选项跟着当前机构走，静态配置装不下，由宿主提供控件 -->
      <template #field-categoryId="{ model, disabled }">
        <el-select
          v-model="model.categoryId"
          placeholder="选择课程分类"
          clearable
          filterable
          :disabled="disabled"
        >
          <el-option
            v-for="item in courseCategories"
            :key="`${item.id}-${item.categoryName || item.categoryCode || ''}`"
            :label="item.categoryName || item.categoryCode || `分类 #${item.id}`"
            :value="item.id"
          />
        </el-select>
      </template>
    </ConfigurableCrudPage>

    <el-dialog
      v-model="courseCategoryDialogVisible"
      :title="courseCategoryDialogMode === 'create' ? '新增课程分类' : '编辑课程分类'"
      width="560px"
    >
      <el-alert
        v-if="courseCategoryFormError"
        :title="courseCategoryFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form
        ref="courseCategoryFormRef"
        :model="courseCategoryForm"
        :rules="courseCategoryRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="分类编码" prop="categoryCode">
          <CodeInput
            v-model="courseCategoryForm.categoryCode"
            resource="course_category"
            :mode="courseCategoryDialogMode"
          />
        </el-form-item>
        <el-form-item label="分类名称" prop="categoryName"
          ><el-input v-model="courseCategoryForm.categoryName"
        /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="courseCategoryForm.status">
            <el-option label="启用" value="active" />
            <el-option label="停用" value="disabled" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序"
          ><el-input-number v-model="courseCategoryForm.sortOrder" :min="0" style="width: 100%"
        /></el-form-item>
        <el-form-item label="备注"
          ><el-input v-model="courseCategoryForm.remark" type="textarea" :rows="2"
        /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="courseCategoryDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="courseCategorySubmitting"
          @click="submitCourseCategory"
          >{{ courseCategoryDialogMode === 'create' ? '提交分类' : '保存修改' }}</el-button
        >
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { tableViewportHeight } from '@cornerstone/core/utils/table-view'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import {
  batchDeleteCourses,
  createCourse,
  createCourseCategory,
  deleteCourse,
  deleteCourseCategory,
  fetchCourseCategories,
  updateCourse,
  updateCourseCategory,
  type CourseCategoryRecord,
  type CourseCreatePayload,
} from '@cornerstone/module-education/api/education'
import { replaceCourseCategories } from '@cornerstone/module-education/composables/courseLabels'

const institutionStore = useInstitutionStore()
const auth = useAuthStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)

// 写操作与后端 @RequiresPermission("education:catalog:write") 同一口径
const canManage = computed(() => ['course-create', 'course-edit', 'course-delete', 'course-category-create', 'course-category-edit', 'course-category-delete'].some((key) => auth.hasFeature(key)))

/**
 * 分类卡给三行（表头 38 + 3×36 = 146，整卡 229）。
 * 这个数字不是随手取的：整页 729 里卡头 43 + 卡内间距 12 + 表体 146 + 卡片内边距 28 = 229，
 * 再加与主表之间的 18 间距，主表只剩 480；加到四行（表体 182）主表就掉到 444，
 * 课程分页的 10 条更放不下。分类是小体量档案，十几条时表体自己滚，
 * 改完点卡头上的「新增」始终免滚轮。
 */
const AUX_TABLE_MAX_HEIGHT = tableViewportHeight(3)

const courseCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const courseCategories = ref<CourseCategoryRecord[]>([])
const pageError = ref('')

const courseCategoryDialogVisible = ref(false)
const courseCategoryDialogMode = ref<'create' | 'edit'>('create')
const editingCourseCategoryId = ref<string | null>(null)
const courseCategorySubmitting = ref(false)
const courseCategoryFormError = ref('')
const courseCategoryFormRef = ref<FormInstance | null>(null)

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const courseCategoryRules: FormRules = {
  categoryCode: [{ required: true, whitespace: true, message: '请填写分类编码', trigger: 'blur' }],
  categoryName: [{ required: true, whitespace: true, message: '请填写分类名称', trigger: 'blur' }],
}

const courseCategoryForm = reactive({
  categoryCode: '',
  categoryName: '',
  status: 'active',
  sortOrder: 10,
  remark: '',
})

function statusTagType(value?: string | null) {
  return value === 'active' ? 'success' : 'info'
}

function enabledStatusLabel(value?: string | null) {
  if (value === 'disabled') {
    return '停用'
  }
  if (value === 'active') {
    return '启用'
  }
  return value || '-'
}

function resetCourseCategoryForm() {
  courseCategoryForm.categoryCode = ''
  courseCategoryForm.categoryName = ''
  courseCategoryForm.status = 'active'
  courseCategoryForm.sortOrder = 10
  courseCategoryForm.remark = ''
  courseCategoryFormError.value = ''
}

/** 表单里与后端 DTO 同名的字段原样搬运；空串统一转 undefined，分类空值传 null 表示不分类 */
function buildCoursePayload(form: Record<string, any>) {
  return {
    categoryId: form.categoryId ? String(form.categoryId) : null,
    courseCode: String(form.courseCode ?? '').trim(),
    courseName: String(form.courseName ?? '').trim(),
    subjectName: trimToUndefined(form.subjectName),
    teachingMethod: trimToUndefined(form.teachingMethod),
    status: trimToUndefined(form.status),
    remark: trimToUndefined(form.remark),
  }
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着机构范围变。
 * ConfigurableCrudPage 每次取数都重新读 crud，机构切换后这里重算即生效。
 */
const courseCrud = computed<CrudPageOptions>(() => ({
  resourceName: '课程',
  queryConditions: false,
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  /** 课程主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    row?.courseName || row?.courseCode || (row?.id ? `#${row.id}` : '该课程'),
  beforeSubmit: () => (institutionId.value ? null : '请先选择机构范围'),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        categoryId: row.categoryId ?? '',
        courseCode: row.courseCode ?? '',
        courseName: row.courseName ?? '',
        subjectName: row.subjectName ?? '',
        teachingMethod: row.teachingMethod ?? '',
        status: row.status ?? '',
        remark: row.remark ?? '',
      }
    }
    return {
      // 与改造前一致：新增默认落在第一个分类上
      categoryId: courseCategories.value[0]?.id ?? '',
      courseCode: '',
      courseName: '',
      subjectName: '',
      teachingMethod: '',
      status: 'active',
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildCoursePayload(form),
  }),
  buildUpdatePayload: (form) => buildCoursePayload(form),
  createApi: (payload) => createCourse(payload as CourseCreatePayload),
  updateApi: (id, payload) => updateCourse(id, payload),
  deleteApi: (id) => deleteCourse(id),
  batchDeleteApi: (rows) => batchDeleteCourses(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除课程',
      confirmMessage: '确定删除课程「{name}」吗？',
      successMessage: () => '课程已删除',
    },
  },
}))

function openCourseCategoryDialog(mode: 'create' | 'edit', row?: CourseCategoryRecord) {
  courseCategoryDialogMode.value = mode
  if (mode === 'edit' && row) {
    editingCourseCategoryId.value = row.id
    courseCategoryForm.categoryCode = row.categoryCode ?? ''
    courseCategoryForm.categoryName = row.categoryName ?? ''
    courseCategoryForm.status = row.status ?? 'active'
    courseCategoryForm.sortOrder = row.sortOrder ?? 10
    courseCategoryForm.remark = row.remark ?? ''
  } else {
    editingCourseCategoryId.value = null
    resetCourseCategoryForm()
  }
  courseCategoryFormError.value = ''
  courseCategoryDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => courseCategoryFormRef.value?.clearValidate())
}

async function submitCourseCategory() {
  if (!institutionId.value) {
    courseCategoryFormError.value = '请先选择机构范围'
    return
  }
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await courseCategoryFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  courseCategorySubmitting.value = true
  courseCategoryFormError.value = ''
  try {
    if (courseCategoryDialogMode.value === 'create') {
      await createCourseCategory({
        institutionId: institutionId.value,
        categoryCode: courseCategoryForm.categoryCode.trim(),
        categoryName: courseCategoryForm.categoryName.trim(),
        status: courseCategoryForm.status,
        sortOrder: courseCategoryForm.sortOrder,
        remark: trimToUndefined(courseCategoryForm.remark),
      })
      ElMessage.success('课程分类已新增')
    } else if (editingCourseCategoryId.value) {
      await updateCourseCategory(editingCourseCategoryId.value, {
        categoryCode: courseCategoryForm.categoryCode.trim(),
        categoryName: courseCategoryForm.categoryName.trim(),
        status: courseCategoryForm.status,
        sortOrder: courseCategoryForm.sortOrder,
        remark: trimToUndefined(courseCategoryForm.remark),
      })
      ElMessage.success('课程分类已更新')
    }
    courseCategoryDialogVisible.value = false
    await loadCourseCategories()
  } catch (error) {
    courseCategoryFormError.value = toMessage(
      error,
      courseCategoryDialogMode.value === 'create' ? '新增课程分类失败' : '更新课程分类失败'
    )
  } finally {
    courseCategorySubmitting.value = false
  }
}

async function confirmDeleteCourseCategory(row: CourseCategoryRecord) {
  try {
    await ElMessageBox.confirm(
      `确定删除课程分类「${row.categoryName || row.categoryCode || row.id}」吗？分类下的课程会保留，但会显示成"分类 #编号"。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      }
    )
  } catch {
    return
  }
  try {
    await deleteCourseCategory(row.id)
    ElMessage.success('课程分类已删除')
    await loadCourseCategories()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除课程分类失败'))
  }
}

async function loadCourseCategories() {
  if (!institutionId.value) {
    courseCategories.value = []
    return
  }
  try {
    courseCategories.value = await fetchCourseCategories({ institutionId: institutionId.value })
    // 课程列表的「课程分类」列只拿得到 id，名称靠这份缓存回显
    replaceCourseCategories(courseCategories.value)
  } catch (error) {
    courseCategories.value = []
    ElMessage.error(toMessage(error, '课程分类加载失败'))
  }
}

/** 换机构：分类与课程范围都变了，分类重拉、课程回第一页重查 */
watch(institutionId, async (value) => {
  if (value) {
    await loadCourseCategories()
  } else {
    courseCategories.value = []
  }
  await courseCrudPageRef.value?.resetAndReload()
})

onMounted(async () => {
  try {
    await institutionStore.loadInstitutions()
  } catch (error) {
    pageError.value = toMessage(error, '页面初始化失败')
  }
  if (institutionId.value) {
    await loadCourseCategories()
  }
})
</script>

<style scoped>
/* 分类卡整行铺开、不给 max-height：表体已按三行封顶，卡片高度只由内容决定
   （标题 25 + 12 + 按钮行 32 + 12 + 表体 146 + 上下内边距 40 = 267），剩下的都是课程主表的。
   内边距与卡内间距都回到 core 的统一档（--card-flow-gap + .panel-card 的 20px），
   不再单独收紧——同一屏两张卡两种节奏是这里原先"看着不齐"的根因。
   flex:0 0 auto 是必需的：.education-page 是纵向 flex，主表靠 TableFillBox 自量高度，
   这一卡若不固定，会被 flex 拉伸、把主表顶下去。 */
.course-category-card {
  min-height: 0;
  overflow: hidden;
  flex: 0 0 auto;
}

/* ConfigurableCrudPage 的根节点自带 .education-page + min-height:100%；
   嵌在本页外层 section 里时，100% 会把分类卡之上再叠一整个页面高度（底部被裁掉）。
   子选择器提高优先级，把它变回"吃掉分类卡之外的剩余高度"。 */
.course-page > .course-crud-page {
  flex: 1 1 auto;
  min-height: 0;
}
</style>
