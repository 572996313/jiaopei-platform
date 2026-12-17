<template>
  <!--
    收费台账：配置化列表 + 薄宿主（对齐排课管理 V184）。
    列 / 查询 / 按钮全部来自 sys_list_config（resource_code=education-fee-ledgers），
    本页只保留配置装不下的部分：学期/班级两个查询控件、建账/收款/逐月出勤/批量生成四个弹窗
    与两个导出。机构/校区走 crud.fixedParams 强制附加，不进 query_json——范围是安全边界。
  -->
  <section v-if="pageError" class="education-page">
    <article class="panel-card">
      <el-alert :title="pageError" type="error" show-icon :closable="false" />
    </article>
  </section>

  <section v-if="!ready && !pageError" class="education-page">
    <article class="panel-card">
      <div class="fee-loading-tip">页面加载中…</div>
    </article>
  </section>

  <ConfigurableCrudPage
    v-if="ready"
    ref="ledgerPageRef"
    resource-code="education-fee-ledgers"
    :crud="ledgerCrud"
    @loaded="handleLoaded"
  >
    <!-- 查询区：query_json 里学期/班级是 type=custom，按 modelKey 渲染对应插槽 -->
    <template #query-termId="{ value, setValue }">
      <el-select
        :model-value="String(value ?? '')"
        class="fee-query-term"
        placeholder="筛选学期"
        clearable
        filterable
        @update:model-value="(next: string | null | undefined) => setTermQuery(next, setValue)"
      >
        <el-option
          v-for="term in terms"
          :key="term.id"
          :label="term.termName || term.termCode || `学期 #${term.id}`"
          :value="String(term.id)"
        />
      </el-select>
    </template>
    <template #query-classId="{ value, setValue }">
      <ClassSelect
        :model-value="String(value ?? '')"
        :institution-id="institutionId"
        placeholder="筛选班级"
        @update:model-value="(next: string | undefined) => setClassQuery(next, setValue)"
      />
    </template>
  </ConfigurableCrudPage>

  <el-dialog v-model="generateVisible" title="按在班名册生成台账" width="560px">
    <el-alert
      v-if="generateError"
      :title="generateError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />
    <el-form
      ref="generateFormRef"
      :model="generateForm"
      :rules="generateRules"
      label-position="top"
      class="education-form"
      scroll-to-error
      @submit.prevent
    >
      <el-form-item label="学期" prop="termId">
        <el-select v-model="generateForm.termId" placeholder="选择学期" style="width: 100%">
          <el-option
            v-for="term in terms"
            :key="term.id"
            :label="term.termName || term.termCode || `学期 #${term.id}`"
            :value="String(term.id)"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="班级" prop="classId">
        <ClassSelect
          v-model="generateForm.classId"
          :institution-id="institutionId"
          :term-id="generateForm.termId || null"
        />
      </el-form-item>
    </el-form>
    <el-alert
      title="只为名册里还没有该学期台账的学员建账；已存在的学员会跳过，不会覆盖已录入的收费数据。"
      type="info"
      show-icon
      :closable="false"
    />
    <template #footer>
      <el-button @click="generateVisible = false">取消</el-button>
      <el-button type="primary" :loading="generating" @click="submitGenerate">开始生成</el-button>
    </template>
  </el-dialog>

  <FeeLedgerDialog
    v-model="ledgerDialogVisible"
    :mode="ledgerDialogMode"
    :institution-id="String(institutionId || '')"
    :fee-items="feeItems"
    :terms="terms"
    :ledger="editingLedger"
    :default-term-id="termId"
    :default-class-id="classId"
    @saved="refreshAfterChange"
  />

  <FeePaymentDialog v-model="paymentVisible" :ledger="activeLedger" @changed="refreshAfterChange" />

  <FeeMonthlyDialog v-model="monthlyVisible" :ledger="activeLedger" @changed="refreshAfterChange" />
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScope } from '@cornerstone/module-education/composables/useEducationScope'
import {
  classLabelOf,
  rememberClassOptions,
} from '@cornerstone/module-education/composables/classLabels'
import ClassSelect from '../components/ClassSelect.vue'
import FeeLedgerDialog from './FeeLedgerDialog.vue'
import FeePaymentDialog from './FeePaymentDialog.vue'
import FeeMonthlyDialog from './FeeMonthlyDialog.vue'
import {
  deleteFeeLedger,
  exportFeeDetail,
  exportFeeMatrix,
  exportFeeSheet,
  fetchFeeItems,
  fetchFeeLedger,
  generateFeeLedgers,
  type FeeItemRecord,
  type FeeLedgerDetailView,
} from '@cornerstone/module-education/api/fee'

type QuerySetter = (value: unknown) => void

const institutionStore = useInstitutionStore()
const { institutionId, campusId, terms, loadScope } = useEducationScope()

/** 页面初始化（机构/范围字典）完成后才挂列表，避免首取缺机构参数 */
const ready = ref(false)
const pageError = ref('')

/** 当前查询条件镜像（每次列表取数后按 queryModel 同步），供建账预填与导出文件名使用 */
const termId = ref<string | null>(null)
const classId = ref<string | null>(null)
const keyword = ref('')

const feeItems = ref<FeeItemRecord[]>([])

const generateVisible = ref(false)
const generateError = ref('')
const generating = ref(false)
const generateForm = reactive({ termId: '', classId: '' })
const generateFormRef = ref<FormInstance | null>(null)

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const generateRules: FormRules = {
  termId: [{ required: true, message: '请选择学期', trigger: 'change' }],
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }],
}

const ledgerDialogVisible = ref(false)
const ledgerDialogMode = ref<'create' | 'edit'>('create')
const editingLedger = ref<FeeLedgerDetailView | null>(null)

const paymentVisible = ref(false)
const monthlyVisible = ref(false)
const activeLedger = ref<FeeLedgerDetailView | null>(null)

const exportingMatrix = ref(false)
const exportingDetail = ref(false)
const exportingSheet = ref(false)

const ledgerPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 弹窗等后续动作需要的主要 CRUD 实现；表格列/查询/按钮由 sys_list_config 驱动 */
const ledgerCrud = computed<CrudPageOptions>(() => ({
  resourceName: '收费台账',
  fixedParams: {
    ...(institutionId.value ? { institutionId: institutionId.value } : {}),
    ...(campusId.value ? { campusId: campusId.value } : {}),
  },
  /** 删除确认框要说清「哪个学员、哪个班、哪个学期」，与原先手写文案一致 */
  formatRowName: (row) => {
    const student = row?.studentName || row?.studentNo || '该学员'
    const clazz = row?.className || '未知班级'
    const term = row?.termName || '未知学期'
    return `${student} · ${clazz} / ${term}`
  },
  deleteApi: (id) => deleteFeeLedger(id),
  actionExtras: {
    delete: {
      confirmTitle: '删除确认',
      confirmMessage: '确定删除 {name} 的收费台账吗？已有收款流水时会被后端拒绝，请先删除收款。',
      successMessage: () => '收费台账已删除',
    },
  },
  extraActions: {
    'fee-ledger-generate': {
      handler: () => {
        openGenerateDialog()
      },
    },
    'fee-ledger-create': {
      handler: () => {
        void openLedgerDialog('create')
      },
    },
    'fee-ledger-export-matrix': {
      handler: () => exportMatrix(),
      toolbarDisabled: () => exportingMatrix.value,
      toolbarDisabledTip: () => (exportingMatrix.value ? '正在导出收费出勤表…' : ''),
    },
    'fee-ledger-export-detail': {
      handler: () => exportDetail(),
      toolbarDisabled: () => exportingDetail.value,
      toolbarDisabledTip: () => (exportingDetail.value ? '正在导出明细…' : ''),
    },
    'fee-ledger-export-sheet': {
      handler: () => exportSheet(),
      toolbarDisabled: () => exportingSheet.value,
      toolbarDisabledTip: () => (exportingSheet.value ? '正在导出合表…' : ''),
    },
    'fee-ledger-edit': {
      handler: (row) => {
        void openLedgerDialog('edit', row)
      },
    },
    'fee-ledger-payment': {
      handler: (row) => {
        void openPayment(row)
      },
    },
    'fee-ledger-monthly': {
      handler: (row) => {
        void openMonthly(row)
      },
    },
  },
}))

const termNameMap = computed(
  () =>
    new Map(
      terms.value.map((term) => [
        String(term.id),
        term.termName || term.termCode || `学期 #${term.id}`,
      ])
    )
)

/** 范围字典：学期列表与收费项目（建账弹窗用） */
async function refreshLookups() {
  if (!institutionId.value) {
    feeItems.value = []
    terms.value = []
    return
  }
  pageError.value = ''
  try {
    await loadScope()
    feeItems.value = await fetchFeeItems({ institutionId: institutionId.value })
  } catch (error) {
    pageError.value = toMessage(error, '范围数据加载失败')
  }
}

/** 列表每次取数后：回填班级名称缓存、同步查询镜像，供建账预填与导出文件名读取 */
function handleLoaded(payload: { records: Record<string, any>[] }) {
  rememberClassOptions(
    payload.records
      .filter((row) => row.classId)
      .map((row) => ({
        id: String(row.classId),
        className: row.className ?? null,
        classCode: row.classCode ?? null,
      }))
  )
  syncQueryMirrors()
}

/**
 * 动作触发时把镜像对齐到筛选区当前值。
 * 只选条件、还没点「查询」时列表不会取数，@loaded 也不会来，读旧镜像会误判成「没选学期」。
 */
function syncQueryMirrors() {
  const values = ledgerPageRef.value?.getQueryValues() ?? {}
  termId.value = values.termId ? String(values.termId) : null
  classId.value = values.classId ? String(values.classId) : null
  keyword.value = values.keyword ? String(values.keyword) : ''
}

function setTermQuery(next: string | null | undefined, setValue: QuerySetter) {
  setValue(next ? String(next) : '')
}

function setClassQuery(next: string | null | undefined, setValue: QuerySetter) {
  setValue(next ?? '')
}

function openGenerateDialog() {
  syncQueryMirrors()
  generateError.value = ''
  generateForm.termId = termId.value || ''
  generateForm.classId = classId.value || ''
  generateVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次操作
  void nextTick(() => generateFormRef.value?.clearValidate())
}

async function submitGenerate() {
  if (!institutionId.value) {
    generateError.value = '请先选择机构范围'
    return
  }
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await generateFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  // required 规则已保证非空，这里只为类型收窄
  if (!generateForm.termId || !generateForm.classId) {
    return
  }
  generating.value = true
  generateError.value = ''
  try {
    const result = await generateFeeLedgers({
      institutionId: institutionId.value,
      termId: generateForm.termId,
      classId: generateForm.classId,
    })
    ElMessage.success(
      `新建 ${result.createdCount} 份台账，跳过 ${result.skippedCount} 名已有台账的学员，` +
        `每份自动建 ${result.itemCount} 个收费项目行`
    )
    generateVisible.value = false
    // 新台账是「新增行」，回到第一页重查；空对象不会清掉当前筛选
    await ledgerPageRef.value?.applyQuery({})
  } catch (error) {
    generateError.value = toMessage(error, '批量建账失败')
  } finally {
    generating.value = false
  }
}

async function loadLedgerDetail(row: Record<string, any>) {
  try {
    return await fetchFeeLedger(String(row.id))
  } catch (error) {
    ElMessage.error(toMessage(error, '收费台账详情加载失败'))
    return null
  }
}

async function openLedgerDialog(mode: 'create' | 'edit', row?: Record<string, any>) {
  // 新建时弹窗按当前筛选预填学期/班级，先对齐镜像再打开
  syncQueryMirrors()
  ledgerDialogMode.value = mode
  if (mode === 'edit' && row) {
    const detail = await loadLedgerDetail(row)
    if (!detail) {
      return
    }
    editingLedger.value = detail
  } else {
    editingLedger.value = null
  }
  ledgerDialogVisible.value = true
}

async function openPayment(row?: Record<string, any>) {
  if (!row) {
    return
  }
  const detail = await loadLedgerDetail(row)
  if (!detail) {
    return
  }
  activeLedger.value = detail
  paymentVisible.value = true
}

async function openMonthly(row?: Record<string, any>) {
  if (!row) {
    return
  }
  const detail = await loadLedgerDetail(row)
  if (!detail) {
    return
  }
  activeLedger.value = detail
  monthlyVisible.value = true
}

async function refreshAfterChange() {
  // 收款/逐月弹窗改完后顶部汇总还读着打开时的快照，先把详情重新拉一遍再刷列表
  if (activeLedger.value) {
    try {
      activeLedger.value = await fetchFeeLedger(activeLedger.value.id)
    } catch {
      // 列表刷新才是主反馈，详情这一下失败不额外打断操作
    }
  }
  await ledgerPageRef.value?.reload()
}

function exportParams() {
  return {
    institutionId: institutionId.value || undefined,
    campusId: campusId.value || undefined,
    termId: termId.value || undefined,
    classId: classId.value || undefined,
    keyword: trimToUndefined(keyword.value),
  }
}

/** 文件名里的机构/班级名可能带路径字符，去掉再给浏览器 */
function safePart(value?: string | null) {
  return (value ?? '').replace(/[\\/:*?"<>|]/g, '').trim()
}

function exportPrefix() {
  const term = termId.value ? termNameMap.value.get(termId.value) : ''
  const clazz = classId.value ? classLabelOf(classId.value) : ''
  return [safePart(term), safePart(clazz)].filter(Boolean).join('-')
}

async function exportMatrix() {
  syncQueryMirrors()
  if (!termId.value || !classId.value) {
    ElMessage.warning('导出收费出勤表请先选择学期与班级，表按同一班同一学期生成')
    return
  }
  exportingMatrix.value = true
  try {
    const prefix = exportPrefix()
    await exportFeeMatrix(exportParams(), `${prefix ? `${prefix}-` : ''}收费出勤表.xlsx`)
  } catch (error) {
    ElMessage.error(toMessage(error, '导出收费出勤表失败'))
  } finally {
    exportingMatrix.value = false
  }
}

async function exportDetail() {
  syncQueryMirrors()
  exportingDetail.value = true
  try {
    const prefix = exportPrefix()
    await exportFeeDetail(exportParams(), `${prefix ? `${prefix}-` : ''}收费台账明细.xlsx`)
  } catch (error) {
    ElMessage.error(toMessage(error, '导出明细失败'))
  } finally {
    exportingDetail.value = false
  }
}

/** 合表版：每班一张 sheet、按学员块对齐；学期必选，班级可选（不选就导整个学期） */
async function exportSheet() {
  syncQueryMirrors()
  if (!termId.value) {
    ElMessage.warning('导出合表请先选择学期，月份列按学期起止生成')
    return
  }
  exportingSheet.value = true
  try {
    const prefix = exportPrefix()
    await exportFeeSheet(exportParams(), `${prefix ? `${prefix}-` : ''}收费出勤表(合表).xlsx`)
  } catch (error) {
    ElMessage.error(toMessage(error, '导出合表失败'))
  } finally {
    exportingSheet.value = false
  }
}

/** 换机构/换校区时把挂着的弹窗关掉，避免用旧范围的台账继续操作 */
function closeDialogs() {
  generateVisible.value = false
  ledgerDialogVisible.value = false
  paymentVisible.value = false
  monthlyVisible.value = false
  activeLedger.value = null
}

watch(institutionId, async (next, prev) => {
  // 首次装载机构（null → 首个机构）由 initializePage 处理，这里不抢跑
  if (!next || !prev) {
    return
  }
  // fixedParams 经 props 下发，要等父组件重渲染后子组件才拿到新机构；先等一拍再取数
  await nextTick()
  closeDialogs()
  termId.value = null
  classId.value = null
  keyword.value = ''
  await refreshLookups()
  if (!ready.value) {
    return
  }
  await ledgerPageRef.value?.resetQuery()
})

watch(campusId, async (next, prev) => {
  if (!next && !prev) {
    return
  }
  // 校区芯片是全站范围，换了就把本页选中的班级一起清掉（它可能属于旧校区）
  classId.value = null
  if (!ready.value) {
    return
  }
  await nextTick()
  await ledgerPageRef.value?.applyQuery({ classId: '' })
})

async function initializePage() {
  pageError.value = ''
  try {
    await institutionStore.loadInstitutions()
    if (!institutionId.value) {
      pageError.value = '请先选择机构范围'
      return
    }
    await refreshLookups()
    ready.value = true
  } catch (error) {
    pageError.value = toMessage(error, '页面初始化失败')
  }
}

onMounted(() => {
  initializePage()
})
</script>

<style scoped>
.fee-loading-tip {
  padding: 32px;
  text-align: center;
  color: var(--text-secondary);
}

.fee-query-term {
  width: 180px;
}
</style>