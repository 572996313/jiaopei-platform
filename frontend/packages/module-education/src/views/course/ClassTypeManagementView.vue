<template>
  <!--
    班型档案：配置化列表（resource_code=education-class-types）。
    列 / 按钮 / 新增编辑表单来自 sys_list_config，且该接口是全量数组（page_json.paged=false），
    表头排序走本地比较、不渲染分页器。
    本页只保留代码侧不可配置的部分：班型编码的 CodeInput（编号规则建议号）
    与人数区间「最多 >= 最少」的跨字段校验（beforeSubmit）。
    机构是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
  -->
  <!--
    机构未落定前先不挂列表：班型接口在 institutionId 为空时会跨机构返回全部行，
    等机构就绪（v-if 变真）再挂载，首屏就不会出现别的机构的数据。
  -->
  <ConfigurableCrudPage
    v-if="institutionId"
    ref="crudPageRef"
    resource-code="education-class-types"
    :crud="classTypeCrud"
  >
    <!-- 班型编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
    <template #field-typeCode="{ model, mode }">
      <CodeInput v-model="model.typeCode" resource="class_type" :mode="mode" />
    </template>
  </ConfigurableCrudPage>
  <section v-else class="education-page">
    <article class="panel-card education-panel">
      <el-empty description="请先选择机构范围" :image-size="70" />
    </article>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import {
  batchDeleteClassTypes,
  createClassType,
  deleteClassType,
  updateClassType,
  type ClassTypeCreatePayload,
  type ClassTypeUpdatePayload,
} from '@cornerstone/module-education/api/education'

const institutionStore = useInstitutionStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)
const crudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 表单字段与后端 DTO 同名原样搬运；空串统一转 undefined，编码/名称去首尾空格 */
function buildClassTypePayload(form: Record<string, any>): ClassTypeUpdatePayload {
  return {
    typeCode: String(form.typeCode ?? '').trim(),
    typeName: String(form.typeName ?? '').trim(),
    teachingMethod: trimToUndefined(form.teachingMethod),
    minStudents: Number(form.minStudents ?? 0),
    maxStudents: Number(form.maxStudents ?? 0),
    status: trimToUndefined(form.status),
    remark: trimToUndefined(form.remark),
  }
}

/**
 * 用 computed 而不是普通对象：fixedParams 要跟着机构范围变。
 * 机构切换后这里重算，宿主的 watch 再调 resetAndReload 让列表按新范围重查。
 */
const classTypeCrud = computed<CrudPageOptions>(() => ({
  resourceName: '班型',
  fixedParams: institutionId.value ? { institutionId: institutionId.value } : {},
  /** 班型主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.typeName || row?.typeCode || (row?.id ? `#${row.id}` : '该班型')),
  beforeSubmit: (form) => {
    if (!institutionId.value) {
      return '请先选择机构范围'
    }
    // 人数区间是跨字段关系：配置只能表达单字段必填，这里补「最多不小于最少」
    const min = Number(form.minStudents ?? 0)
    const max = Number(form.maxStudents ?? 0)
    if (max < min) {
      return '最多人数不能小于最少人数'
    }
    return null
  },
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        typeCode: row.typeCode ?? '',
        typeName: row.typeName ?? '',
        teachingMethod: row.teachingMethod ?? '',
        minStudents: row.minStudents ?? 1,
        maxStudents: row.maxStudents ?? 12,
        status: row.status ?? 'active',
        remark: row.remark ?? '',
      }
    }
    return {
      // 与改造前一致：新增默认 1~12 人、启用
      typeCode: '',
      typeName: '',
      teachingMethod: '',
      minStudents: 1,
      maxStudents: 12,
      status: 'active',
      remark: '',
    }
  },
  buildCreatePayload: (form) => ({
    institutionId: institutionId.value ?? '',
    ...buildClassTypePayload(form),
  }),
  buildUpdatePayload: (form) => buildClassTypePayload(form),
  createApi: (payload) => createClassType(payload as ClassTypeCreatePayload),
  updateApi: (id, payload) => updateClassType(id, payload as ClassTypeUpdatePayload),
  deleteApi: (id) => deleteClassType(id),
  batchDeleteApi: (rows) => batchDeleteClassTypes(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除班型',
      confirmMessage:
        '确定删除班型「{name}」吗？已绑定该班型的班级不会改动，但会显示成"班型 #编号"。',
      successMessage: () => '班型已删除',
    },
  },
}))

/** 换机构：班型范围变了，列表按新机构重查（全量模式没有页码，resetAndReload 会回第一页） */
watch(institutionId, () => {
  void crudPageRef.value?.resetAndReload()
})

onMounted(async () => {
  // 列表范围依赖当前机构；加载失败由列表自身的错误条展示，不在这里重复弹一次
  await institutionStore.loadInstitutions().catch(() => undefined)
})
</script>
