<template>
  <!--
    节次明细：配置化列表（resource_code=organization-time-slots）。
    数据量会持续增长，列表走服务端分页（page_json.paged=true，
    接口 GET /system/lists/organization-time-slots/page 返回分页结果，V239 起），
    表头排序也由服务端按白名单执行，
    未点表头时后端按「星期 → 排序号 → 开始时间」升序。
    全量数组接口 GET /organizations/time-slots 仍保留给时段模板页还原网格，本页不再调用。
    「适用校区」是范围列、不在排序白名单里，配置里已把该列 sortable 关掉（V200）。
    本页只保留代码侧不可配置的部分：
    - 来源筛选下拉（选项是当前机构的时段模板 +「手工新增」）→ #query-templateId
    - 适用校区下拉（全站校区范围 store 的同一份数据）→ #field-campusId
    - 节次编码 CodeInput（编号规则建议号）→ #field-slotCode
    - 开始/结束时间 el-time-picker，选完自动重算时长 → #field-startTime / #field-endTime
    - 「查看引用」弹窗（引用课次、清理墓碑）→ custom 动作 + extraActions
    机构/校区是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
    来源/星期/类型/状态是查询区筛选（V199 落库，page_json.queryConditions=true）：
    走通用 conditions 协议，后端用 QueryDefinition.open(TimeSlotEntity.class) 整表开放，
    普通列筛选不需要后端逐字段写代码。
    当前校区范围由顶部横幅的校区芯片切换，本页不放第二颗校区下拉。
  -->
  <!--
    机构未落定前先不挂列表：节次接口在 institutionId 为空时会跨机构返回全部行，
    等机构就绪（v-if 变真）再挂载，首屏就不会出现别的机构的数据。
  -->
  <ConfigurableCrudPage
    v-if="institutionId"
    ref="crudPageRef"
    resource-code="organization-time-slots"
    :crud="timeSlotCrud"
    @loaded="handleLoaded"
  >
    <!--
      来源筛选的选项是当前机构的时段模板（动态数据），配置里的静态 options 装不下，
      由宿主提供控件；配置 options 里的「手工新增」带 op=isNull（template_id 为空），
      其余模板选项沿用字段级 eq，后端按通用 conditions 协议校验并收窄。
    -->
    <template #query-templateId="{ field, value, setValue }">
      <el-select
        :model-value="String(value ?? '')"
        class="time-slot-source-filter"
        placeholder="全部来源"
        clearable
        filterable
        @update:model-value="setValue"
      >
        <el-option
          v-for="item in sourceOptions(field)"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
    </template>

    <!-- 适用校区下拉的选项跟着全站校区范围走，静态配置装不下，由宿主提供控件 -->
    <template #field-campusId="{ model, disabled }">
      <el-select
        v-model="model.campusId"
        placeholder="留空表示机构通用"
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

    <!-- 节次编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
    <template #field-slotCode="{ model, mode }">
      <CodeInput v-model="model.slotCode" resource="time_slot" :mode="mode" />
    </template>

    <!-- 起止时间用时间选择器；选完立刻按差值重算时长（后端要求时长与起止差一致） -->
    <template #field-startTime="{ model, disabled }">
      <el-time-picker
        v-model="model.startTime"
        value-format="HH:mm:ss"
        placeholder="选择开始时间"
        style="width: 100%"
        :disabled="disabled"
        @change="recomputeDuration(model)"
      />
    </template>
    <template #field-endTime="{ model, disabled }">
      <el-time-picker
        v-model="model.endTime"
        value-format="HH:mm:ss"
        placeholder="选择结束时间"
        style="width: 100%"
        :disabled="disabled"
        @change="recomputeDuration(model)"
      />
    </template>
  </ConfigurableCrudPage>
  <section v-else class="education-page">
    <article class="panel-card education-panel">
      <el-empty description="请先选择机构范围" :image-size="70" />
    </article>
  </section>

  <!-- 引用弹窗：节次删不掉时「是谁在挡」只有这里答得出来，尤其是课表页根本不显示的已删除课次 -->
  <el-dialog v-model="refsDialogVisible" :title="refsDialogTitle" width="760px">
    <el-alert
      v-if="refsError"
      :title="refsError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <el-table
      :data="refs"
      border
      max-height="330"
      v-loading="refsLoading"
      :empty-text="refsLoading ? '' : '没有课次引用这个节次，可以直接删除。'"
    >
      <el-table-column label="上课日期" width="120" prop="lessonDate" />
      <el-table-column label="星期" width="90">
        <template #default="{ row }">{{ weekdayLabel(row.lessonWeekday) }}</template>
      </el-table-column>
      <el-table-column label="时间" width="150">
        <template #default="{ row }">{{ row.startTime || '-' }} - {{ row.endTime || '-' }}</template>
      </el-table-column>
      <el-table-column label="班级" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">{{ row.className || `班级 #${row.classId ?? '-'}` }}</template>
      </el-table-column>
      <el-table-column label="课次状态" width="130">
        <template #default="{ row }">
          <el-tag :type="row.deleted ? 'info' : 'warning'">{{
            row.deleted ? '已删除课次' : '在排课中'
          }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="!refsLoading && refs.length > 0" class="education-context-text">
      {{
        liveRefCount > 0
          ? `在排课中的 ${liveRefCount} 节要请到排课或课表与点名页处理${
              tombstoneCount > 0 ? `；另有 ${tombstoneCount} 节已删除的课次可以清理` : ''
            }。`
          : `全部 ${tombstoneCount} 节都是已删除的课次，清理后这个节次就能删除。`
      }}
    </div>
    <template #footer>
      <el-button @click="refsDialogVisible = false">关闭</el-button>
      <el-button
        v-if="canWriteSchedule && tombstoneCount > 0"
        type="warning"
        :loading="purging"
        @click="purgeTombstones"
        >清理已删除课次（{{ tombstoneCount }}）</el-button
      >
      <el-button
        v-if="canWriteOrganization && refs.length === 0 && !refsLoading"
        type="primary"
        @click="deleteReferencedSlot"
        >删除该节次</el-button
      >
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { storeToRefs } from 'pinia'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import {
  createTimeSlot,
  deleteTimeSlot,
  fetchTimeSlotLessonRefs,
  fetchTimeSlotTemplates,
  purgeTimeSlotLessonTombstones,
  updateTimeSlot,
  type TimeSlotCreatePayload,
  type TimeSlotLessonRef,
  type TimeSlotSummary,
  type TimeSlotUpdatePayload,
} from '@cornerstone/module-organization/api/organization'
import { replaceTimeSlotTemplates } from '@cornerstone/module-organization/composables/timeSlotLabels'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { WEEKDAY_OPTIONS, toMinutes } from './components/time-slot-utils'

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const auth = useAuthStore()

/** 清理墓碑归排课域，按功能键显隐；查看引用课次已改为登录即可，不再按读码隐藏 */
const canWriteSchedule = computed(() => auth.hasFeature('time-slot-clean-references'))
const canWriteOrganization = computed(() =>
  ['time-slot-create', 'time-slot-edit', 'time-slot-delete'].some((key) => auth.hasFeature(key))
)

const institutionId = computed(() => institutionStore.currentInstitutionId)
/** 校区范围全站只有一份：横幅那颗芯片改，本页只读；模板页跳过来时停在同一个范围 */
const { campusId, campuses, prefillCampusId } = storeToRefs(scopeStore)

const crudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 起止时间差即时长；后端要求 durationMinutes 与差值完全一致，选完时间就重算 */
function recomputeDuration(model: Record<string, any>) {
  const diff = toMinutes(model.endTime) - toMinutes(model.startTime)
  if (Number.isFinite(diff) && diff > 0) {
    model.durationMinutes = diff
  }
}

function weekdayLabel(value?: number | null) {
  return WEEKDAY_OPTIONS.find((item) => item.value === value)?.label || '-'
}

/** 表单字段与后端 DTO 同名搬运；weekday 是 Integer（下拉给的是字符串，这里转数字），时长按起止差算 */
function buildTimeSlotPayload(form: Record<string, any>): TimeSlotUpdatePayload {
  const startTime = String(form.startTime ?? '')
  const endTime = String(form.endTime ?? '')
  return {
    campusId: form.campusId ? String(form.campusId) : null,
    slotCode: String(form.slotCode ?? '').trim(),
    slotName: String(form.slotName ?? '').trim(),
    weekday: Number(form.weekday ?? 1),
    startTime,
    endTime,
    durationMinutes: toMinutes(endTime) - toMinutes(startTime),
    slotType: trimToUndefined(form.slotType),
    status: trimToUndefined(form.status),
  }
}

/**
 * 范围已收窄到某个校区、保存的却是另一个校区时，把全站范围跟过去，
 * 否则刚保存的那条会被固定在范围外、刷新后看不见。
 * 改成「机构通用」不用切：后端读本校区时一并返回 campus_id 为空的节次。
 * 切范围会重挂页签（setCampus 的既定行为），所以等本次提交流程（关窗/刷新）走完再切。
 */
function followSavedCampus(savedCampusId?: string | null) {
  const target = savedCampusId ? String(savedCampusId) : ''
  if (!target || !campusId.value || campusId.value === target) {
    return
  }
  window.setTimeout(() => scopeStore.setCampus(target), 0)
}

/**
 * 来源列显示的是模板名，接口只给 templateId：列表每次取数后把模板清单刷进本机缓存，
 * 渲染器按 id 查名，模板被删时回显「模板 #id」。
 * 同一份清单兼作查询区「来源」下拉的选项（模板名用于列表回显与筛选，口径一致）。
 */
const templateOptions = ref<{ label: string; value: string }[]>([])

async function loadTemplates() {
  if (!institutionId.value) {
    return
  }
  try {
    const list = await fetchTimeSlotTemplates(institutionId.value)
    replaceTimeSlotTemplates(list)
    templateOptions.value = list
      .filter((item) => Boolean(item.id))
      .map((item) => ({
        label: item.templateName || `模板 #${item.id}`,
        value: String(item.id),
      }))
  } catch {
    // 拉不到模板名就回显「模板 #id」，不打断列表；来源下拉此时只剩「手工新增」
  }
}

/** 来源下拉选项：配置里的静态项（手工新增，带 op=isNull）+ 当前机构的时段模板（eq） */
function sourceOptions(field: { options?: { label: string; value: string }[] }) {
  return [...(field?.options ?? []), ...templateOptions.value]
}

function handleLoaded() {
  void loadTemplates()
}

const timeSlotCrud = computed<CrudPageOptions>(() => ({
  resourceName: '节次',
  // 校区为 null 表示「全部校区」：此时不传参数，后端按本机构全部校区汇总；
  // 传 campusId 时后端返回「本校区 + 机构通用」两类，与自动排课引擎取节次口径一致
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
  },
  /** 节次主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.slotName || row?.slotCode || (row?.id ? `#${row.id}` : '该节次')),
  /** 起止时间是跨字段关系：配置里的 rules 只能逐字段校验，这里统一兜底 */
  beforeSubmit: (form) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    const start = toMinutes(form.startTime)
    const end = toMinutes(form.endTime)
    if (!Number.isFinite(start) || !Number.isFinite(end)) {
      return '请选择开始和结束时间'
    }
    if (end <= start) {
      return '结束时间必须晚于开始时间'
    }
    return null
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        campusId: row.campusId ?? '',
        slotCode: row.slotCode ?? '',
        slotName: row.slotName ?? '',
        slotType: row.slotType ?? '',
        // 下拉选项值是字符串 "1".."7"，后端给的是数字，这里转成字符串才能对上选项
        weekday: String(row.weekday ?? 1),
        startTime: row.startTime ?? '08:00:00',
        endTime: row.endTime ?? '09:30:00',
        durationMinutes: row.durationMinutes ?? 90,
        status: row.status ?? 'active',
      }
    }
    // 与改造前一致：周一、08:00-09:30、90 分钟、启用；校区预填账号默认校区
    return {
      campusId: prefillCampusId.value ?? '',
      slotCode: '',
      slotName: '',
      slotType: '',
      weekday: '1',
      startTime: '08:00:00',
      endTime: '09:30:00',
      durationMinutes: 90,
      status: 'active',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildTimeSlotPayload(form),
  }),
  buildUpdatePayload: (form) => buildTimeSlotPayload(form),
  createApi: async (payload) => {
    const result = await createTimeSlot(payload as TimeSlotCreatePayload)
    followSavedCampus(payload?.campusId)
    return result
  },
  updateApi: async (id, payload) => {
    const result = await updateTimeSlot(id, payload as TimeSlotUpdatePayload)
    followSavedCampus(payload?.campusId)
    return result
  },
  deleteApi: (id) => deleteTimeSlot(id),
  extraActions: {
    // 查看引用是自定义动作：打开引用弹窗，不走内置 CRUD 流程
    'time-slot-refs': {
      handler: (row) => {
        if (row) {
          void openRefsDialog(row as TimeSlotSummary)
        }
      },
    },
  },
  actionExtras: {
    delete: {
      confirmTitle: '删除节次',
      confirmMessage:
        '确定删除节次「{name}」吗？被排课引用时会被后端拒绝，可先点「查看引用」清理已删除课次或改为停用。',
      successMessage: () => '节次已删除',
    },
  },
}))

// ---- 查看引用 ----
const refsDialogVisible = ref(false)
const refsLoading = ref(false)
const refsError = ref('')
const refs = ref<TimeSlotLessonRef[]>([])
const refsSlot = ref<TimeSlotSummary | null>(null)
const purging = ref(false)

const liveRefCount = computed(() => refs.value.filter((item) => !item.deleted).length)
const tombstoneCount = computed(() => refs.value.length - liveRefCount.value)
const refsDialogTitle = computed(
  () => `引用「${refsSlot.value?.slotName || refsSlot.value?.slotCode || ''}」的课次`
)

async function openRefsDialog(row: TimeSlotSummary) {
  refsSlot.value = row
  refs.value = []
  refsError.value = ''
  refsDialogVisible.value = true
  await loadRefs()
}

async function loadRefs() {
  const slot = refsSlot.value
  if (!slot) {
    return
  }
  refsLoading.value = true
  refsError.value = ''
  try {
    refs.value = await fetchTimeSlotLessonRefs(String(slot.id))
  } catch (error) {
    refs.value = []
    refsError.value = toMessage(error, '加载引用课次失败')
  } finally {
    refsLoading.value = false
  }
}

async function purgeTombstones() {
  const slot = refsSlot.value
  if (!slot) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `会物理删除 ${tombstoneCount.value} 个已删除课次及其点名记录，删掉后无法恢复。`,
      '确认清理',
      { type: 'warning', confirmButtonText: '清理', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  purging.value = true
  refsError.value = ''
  try {
    const result = await purgeTimeSlotLessonTombstones(String(slot.id))
    ElMessage.success(
      `已清理 ${result.purgedCount} 个已删除课次` +
        (result.skippedCount > 0
          ? `，${result.skippedCount} 个仍有未删除的补课课次指着、已跳过`
          : '')
    )
    await loadRefs()
  } catch (error) {
    refsError.value = toMessage(error, '清理已删除课次失败')
  } finally {
    purging.value = false
  }
}

/** 清干净之后顺手把这节删掉，省得回列表再找一次 */
async function deleteReferencedSlot() {
  const slot = refsSlot.value
  if (!slot) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定删除节次「${slot.slotName || slot.slotCode || slot.id}」吗？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteTimeSlot(String(slot.id))
    ElMessage.success('节次已删除')
    refsDialogVisible.value = false
    await crudPageRef.value?.reload()
  } catch (error) {
    refsError.value = toMessage(error, '删除节次失败')
  }
}

/** 横幅切校区：列表按新范围重查（resetAndReload 会清筛选状态并回到第一页） */
watch(campusId, () => {
  void crudPageRef.value?.resetAndReload()
})

/**
 * 换机构：来源下拉的选项（时段模板）跟着机构换，旧模板 id 在新机构下只会筛出空表，
 * 所以先清掉旧选项、再走 resetQuery 清掉全部筛选重查，而不是保留筛选只重拉。
 * 新机构的模板清单由下一轮 @loaded 的 loadTemplates 换新。
 */
watch(institutionId, () => {
  templateOptions.value = []
  crudPageRef.value?.resetQuery()
})

onMounted(async () => {
  // 机构加载失败由列表自身的错误条展示；校区清单供表单下拉用，拉不到时下拉为空、不影响列表
  await institutionStore.loadInstitutions().catch(() => undefined)
  await scopeStore.loadCampuses(institutionId.value)
  // 来源下拉的选项在列表首次取数（@loaded）之前就要可用，否则先点开只会看到「手工新增」
  await loadTemplates()
})
</script>

<style scoped>
/* 来源下拉与其余筛选控件等宽（配置化列表的输入框/下拉是 200px） */
.time-slot-source-filter {
  width: 200px;
}
</style>
