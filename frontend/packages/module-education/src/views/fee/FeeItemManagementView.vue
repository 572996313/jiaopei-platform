<template>
  <!--
    收费项目：配置化列表（resource_code=education-fee-items）。
    接口 GET /education/fee-items 直接返回数组（page_json.paged=false）：
    表头排序走本地比较、不渲染分页器。
    本页只保留代码侧不可配置的部分：项目编码的 CodeInput（编号规则建议号）、
    价目弹窗（FeePriceDialog，配置装不下的多维度价目表）。
    机构是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
  -->
  <!--
    机构未落定前先不挂列表：收费项目接口在 institutionId 为空时会跨机构返回全部行，
    等机构就绪（v-if 变真）再挂载，首屏就不会出现别的机构的数据。
  -->
  <ConfigurableCrudPage
    v-if="institutionId"
    ref="crudPageRef"
    resource-code="education-fee-items"
    :crud="feeItemCrud"
  >
    <!-- 项目编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
    <template #field-itemCode="{ model, mode }">
      <CodeInput v-model="model.itemCode" resource="fee_item" :mode="mode" />
    </template>
  </ConfigurableCrudPage>
  <section v-else class="education-page">
    <article class="panel-card education-panel">
      <el-empty description="请先选择机构范围" :image-size="70" />
    </article>
  </section>

  <!-- 价目维护：按「学员 > 班级 > 校区 > 学期」取价，配置化表单装不下，保留手写弹窗 -->
  <FeePriceDialog
    v-model="priceDialogVisible"
    :institution-id="institutionId || ''"
    :item="priceItem"
    :campuses="campuses"
    :terms="terms"
  />
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import { useEducationScope } from '@cornerstone/module-education/composables/useEducationScope'
import {
  batchDeleteFeeItems,
  createFeeItem,
  deleteFeeItem,
  updateFeeItem,
  type FeeItemPayload,
  type FeeItemRecord,
} from '@cornerstone/module-education/api/fee'
import FeePriceDialog from './FeePriceDialog.vue'

const institutionStore = useInstitutionStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)
const { campuses, terms, loadScope } = useEducationScope()
const crudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const priceDialogVisible = ref(false)
const priceItem = ref<FeeItemRecord | null>(null)

function openPriceDialog(row?: Record<string, any>) {
  priceItem.value = (row as FeeItemRecord) ?? null
  priceDialogVisible.value = true
}

/** 表单字段与后端 DTO 同名原样搬运；空串统一转 undefined，名称去首尾空格 */
function buildFeeItemPayload(form: Record<string, any>): Omit<FeeItemPayload, 'institutionId'> {
  return {
    itemCode: trimToUndefined(form.itemCode),
    itemName: String(form.itemName ?? '').trim(),
    billingMode: String(form.billingMode ?? ''),
    sortNo: Number(form.sortNo ?? 10),
    status: trimToUndefined(form.status),
    remark: trimToUndefined(form.remark),
  }
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着机构范围变。
 * 机构切换后这里重算，宿主的 watch 再调 resetAndReload 让列表按新范围重查。
 */
const feeItemCrud = computed<CrudPageOptions>(() => ({
  resourceName: '收费项目',
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  /** 收费项目主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.itemName || row?.itemCode || (row?.id ? `#${row.id}` : '该收费项目')),
  beforeSubmit: () => (institutionId.value ? null : '请先选择机构范围'),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        itemCode: row.itemCode ?? '',
        itemName: row.itemName ?? '',
        billingMode: row.billingMode ?? 'monthly',
        sortNo: row.sortNo ?? 10,
        status: row.status ?? 'active',
        remark: row.remark ?? '',
      }
    }
    // 与改造前一致：新增默认按月计费、排序号 10、启用
    return {
      itemCode: '',
      itemName: '',
      billingMode: 'monthly',
      sortNo: 10,
      status: 'active',
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildFeeItemPayload(form),
  }),
  buildUpdatePayload: (form) => buildFeeItemPayload(form),
  createApi: (payload) => createFeeItem(payload as FeeItemPayload),
  updateApi: (id, payload) => updateFeeItem(id, payload as Omit<FeeItemPayload, 'institutionId'>),
  deleteApi: (id) => deleteFeeItem(id),
  batchDeleteApi: (rows) => batchDeleteFeeItems(rows.map((row) => String(row.id))),
  extraActions: {
    // 价目是自定义动作：打开手写弹窗，不走内置 CRUD 流程
    'fee-item-price': { handler: (row) => openPriceDialog(row) },
  },
  actionExtras: {
    delete: {
      confirmTitle: '删除确认',
      confirmMessage:
        '确定删除收费项目「{name}」吗？已被价目或台账引用的项目会被后端拒绝，改停用即可。',
      successMessage: () => '收费项目已删除',
    },
  },
}))

/** 换机构：收费项目范围变了，列表按新机构重查（全量模式没有页码，resetAndReload 会回第一页） */
watch(institutionId, () => {
  void crudPageRef.value?.resetAndReload()
})

onMounted(async () => {
  // 列表范围依赖当前机构；价目弹窗的校区/学期下拉来自范围数据
  await institutionStore.loadInstitutions().catch(() => undefined)
  await loadScope().catch(() => undefined)
})
</script>
