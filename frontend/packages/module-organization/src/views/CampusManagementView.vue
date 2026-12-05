<template>
  <section class="campus-page">
    <!--
      页面级帮助：校区与学期的关系、周边档案在哪。两张列表各自的列说明由配置化列表承担，
      这里只放跨卡片的知识。工具栏不再放全局刷新——每张卡自己带刷新圆圈，两份数据互不影响。
    -->
    <div class="table-toolbar">
      <el-button @click="helpVisible = true">帮助</el-button>
    </div>

    <div class="campus-grid">
      <article class="panel-card resource-card campus-card">
        <div class="education-table-head">
          <div class="panel-title">校区列表</div>
        </div>
        <!--
          配置化列表（resource_code=organization-campuses，全量模式）：
          接口 GET /organizations/campuses 直接返回数组，表头排序走本地比较、不渲染分页器。
          bare=true 让列表直接成为本卡片的 flex 子项，不再套一层页面壳留白。
        -->
        <ConfigurableCrudPage
          v-if="institutionId"
          ref="campusCrudRef"
          resource-code="organization-campuses"
          :crud="campusCrud"
          bare
        >
          <!-- 校区编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
          <template #field-campusCode="{ model, mode }">
            <CodeInput v-model="model.campusCode" resource="campus" :mode="mode" />
          </template>
        </ConfigurableCrudPage>
        <el-empty v-else description="请先选择机构范围" :image-size="70" />
      </article>

      <article class="panel-card resource-card campus-card">
        <div class="education-table-head">
          <div class="panel-title">学期列表</div>
        </div>
        <!-- 配置化列表（resource_code=organization-terms，全量模式），学期编码同样走 CodeInput -->
        <ConfigurableCrudPage
          v-if="institutionId"
          ref="termCrudRef"
          resource-code="organization-terms"
          :crud="termCrud"
          bare
        >
          <template #field-termCode="{ model, mode }">
            <CodeInput v-model="model.termCode" resource="term" :mode="mode" />
          </template>
        </ConfigurableCrudPage>
        <el-empty v-else description="请先选择机构范围" :image-size="70" />
      </article>
    </div>

    <PageHelpDialog v-model="helpVisible" title="校区与学期说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import {
  batchDeleteCampuses,
  batchDeleteTerms,
  createCampus,
  createTerm,
  deleteCampus,
  deleteTerm,
  fetchCampuses,
  updateCampus,
  updateTerm,
  type CampusCreatePayload,
  type CampusUpdatePayload,
  type TermCreatePayload,
  type TermUpdatePayload,
} from '@cornerstone/module-organization/api/organization'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)

const campusCrudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const termCrudRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 页面帮助：把原常驻说明收进弹窗，用户用熟后不必每天看 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '校区与学期的关系',
    text: '校区决定教室与时间段的归属；学期是排课的周期维度，班级可以不挂学期。',
  },
  {
    title: '周边档案在哪',
    text: '账号默认校区在「校区默认账号」，教室在「教室管理」，节次在「时段模板」。',
  },
]

/** 校区表单字段与后端 DTO 同名原样搬运；空串统一转 undefined，编码/名称/地址去首尾空格 */
function buildCampusPayload(form: Record<string, any>): CampusUpdatePayload {
  return {
    campusCode: String(form.campusCode ?? '').trim(),
    campusName: String(form.campusName ?? '').trim(),
    campusType: trimToUndefined(form.campusType),
    principalName: trimToUndefined(form.principalName),
    phone: trimToUndefined(form.phone),
    address: String(form.address ?? '').trim(),
    capacityLimit: Number(form.capacityLimit ?? 100),
    status: trimToUndefined(form.status),
  }
}

/** 学期表单字段同理；起止日期由 date 控件给 YYYY-MM-DD，与后端 LocalDate 直接对齐 */
function buildTermPayload(form: Record<string, any>): TermUpdatePayload {
  return {
    termCode: String(form.termCode ?? '').trim(),
    termName: String(form.termName ?? '').trim(),
    academicYear: String(form.academicYear ?? '').trim(),
    season: trimToUndefined(form.season),
    startDate: String(form.startDate ?? ''),
    endDate: String(form.endDate ?? ''),
    status: trimToUndefined(form.status),
  }
}

/**
 * 校区是本页维护的机构结构：增删改后把全站那一份校区清单刷掉，
 * 横幅范围芯片与其余页面的名称回显才不会停在旧列表。
 * 删掉的正好是当前范围时收回「全部校区」，不然各页都在筛一个已经不存在的校区。
 */
async function refreshCampusScope() {
  if (!institutionId.value) {
    return
  }
  try {
    const list = await fetchCampuses(institutionId.value)
    await scopeStore.loadCampuses(institutionId.value, true)
    if (scopeStore.campusId && !list.some((item) => item.id === scopeStore.campusId)) {
      scopeStore.setCampus(null)
    }
  } catch {
    // 拉不到就保持现状，不误清当前范围
  }
}

/**
 * 切校区范围会重挂页签：等本次提交流程（关窗 / 列表刷新）走完再同步，
 * 避免在提交半路把宿主组件卸载掉。
 */
function deferCampusScopeSync() {
  window.setTimeout(() => {
    void refreshCampusScope()
  }, 0)
}

const campusCrud = computed<CrudPageOptions>(() => ({
  resourceName: '校区',
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  /** 校区主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.campusName || row?.campusCode || (row?.id ? `#${row.id}` : '该校区')),
  /** 受限角色只能维护被授权的校区：新建校区会改变机构结构，后端也会拒，工具栏按范围显隐 */
  toolbarVisible: (action) => action !== 'campus-create' || !scopeStore.campusRestricted,
  beforeSubmit: () => (institutionId.value ? null : '请先选择机构范围'),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        campusCode: row.campusCode ?? '',
        campusName: row.campusName ?? '',
        campusType: row.campusType ?? '',
        principalName: row.principalName ?? '',
        phone: row.phone ?? '',
        address: row.address ?? '',
        capacityLimit: row.capacityLimit ?? 100,
        status: row.status ?? 'active',
      }
    }
    // 与改造前一致：容量默认 100、状态默认启用中
    return {
      campusCode: '',
      campusName: '',
      campusType: '',
      principalName: '',
      phone: '',
      address: '',
      capacityLimit: 100,
      status: 'active',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildCampusPayload(form),
  }),
  buildUpdatePayload: (form) => buildCampusPayload(form),
  createApi: async (payload) => {
    const result = await createCampus(payload as CampusCreatePayload)
    deferCampusScopeSync()
    return result
  },
  updateApi: async (id, payload) => {
    const result = await updateCampus(id, payload as CampusUpdatePayload)
    deferCampusScopeSync()
    return result
  },
  deleteApi: async (id) => {
    const result = await deleteCampus(id)
    deferCampusScopeSync()
    return result
  },
  batchDeleteApi: async (rows) => {
    const result = await batchDeleteCampuses(rows.map((row) => String(row.id)))
    deferCampusScopeSync()
    return result
  },
  actionExtras: {
    delete: {
      confirmTitle: '删除校区',
      confirmMessage:
        '确定删除校区「{name}」吗？已被角色授权引用的校区会被后端拒绝，请先在角色授权里移除后再删除。',
      successMessage: () => '校区已删除',
    },
  },
}))

const termCrud = computed<CrudPageOptions>(() => ({
  resourceName: '学期',
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  formatRowName: (row) =>
    String(row?.termName || row?.termCode || (row?.id ? `#${row.id}` : '该学期')),
  /** 起止日期是跨字段关系：配置里的 rules 只能逐字段校验，这里统一兜底 */
  beforeSubmit: (form) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    if (
      form.startDate &&
      form.endDate &&
      String(form.startDate) > String(form.endDate)
    ) {
      return '结束日期不能早于开始日期'
    }
    return null
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        termCode: row.termCode ?? '',
        termName: row.termName ?? '',
        academicYear: row.academicYear ?? '',
        season: row.season ?? '',
        startDate: row.startDate ?? '',
        endDate: row.endDate ?? '',
        status: row.status ?? 'active',
      }
    }
    // 与改造前一致：学年给下一学年示例、状态默认启用
    return {
      termCode: '',
      termName: '',
      academicYear: '2026-2027',
      season: '',
      startDate: '',
      endDate: '',
      status: 'active',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildTermPayload(form),
  }),
  buildUpdatePayload: (form) => buildTermPayload(form),
  createApi: (payload) => createTerm(payload as TermCreatePayload),
  updateApi: (id, payload) => updateTerm(id, payload as TermUpdatePayload),
  deleteApi: (id) => deleteTerm(id),
  batchDeleteApi: (rows) => batchDeleteTerms(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除学期',
      confirmMessage: '确定删除学期「{name}」吗？',
      successMessage: () => '学期已删除',
    },
  },
}))

/** 换机构：两份档案都按新机构重查（全量模式没有页码，resetAndReload 会回第一页） */
watch(institutionId, () => {
  void campusCrudRef.value?.resetAndReload()
  void termCrudRef.value?.resetAndReload()
})

onMounted(async () => {
  // 机构加载失败时列表不挂载（v-if=institutionId），页面提示先选机构范围
  await institutionStore.loadInstitutions().catch(() => undefined)
})
</script>

<style scoped>
/* 两张同类卡并排、等高吃满页签行以下那一段。
   不走 core 的 .resource-grid：那条规则把末张卡整行铺开（grid-column:1/-1）、
   又给表体钉了 398px 的十行保底，两张卡照它排反而装不进 729。
   grid-template-rows 必须是 minmax(0,1fr)：默认行高由内容撑开，TableFillBox 就量不到剩余空间。 */
.campus-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-template-rows: minmax(0, 1fr);
  gap: 18px;
  align-items: stretch;
  flex: 1 1 0;
  min-height: 0;
}

.campus-card {
  min-height: 0;
  overflow: hidden;
}

@media (max-width: 1280px) {
  .campus-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
