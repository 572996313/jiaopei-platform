<template>
  <!--
    教室管理：配置化列表（resource_code=organization-classrooms）。
    接口 GET /organizations/classrooms 直接返回数组（page_json.paged=false）：
    表头排序走本地比较、不渲染分页器。
    本页只保留代码侧不可配置的部分：归属校区下拉（全站校区范围 store 的同一份数据）、
    教室编码 CodeInput，以及「保存的校区不在当前范围时把全站范围跟过去」的联动。
    机构/校区是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
    当前范围由顶部横幅的校区芯片切换，本页不放第二颗校区下拉。
  -->
  <ConfigurableCrudPage ref="crudPageRef" resource-code="organization-classrooms" :crud="classroomCrud">
    <!-- 归属校区下拉的选项跟着全站校区范围走，静态配置装不下，由宿主提供控件 -->
    <template #field-campusId="{ model, disabled }">
      <el-select v-model="model.campusId" placeholder="选择校区" filterable :disabled="disabled">
        <el-option
          v-for="item in campuses"
          :key="item.id"
          :label="item.campusName || item.campusCode || `校区 #${item.id}`"
          :value="item.id"
        />
      </el-select>
    </template>

    <!-- 教室编码要带编号规则建议号，用 CodeInput 而不是普通输入框 -->
    <template #field-classroomCode="{ model, mode }">
      <CodeInput v-model="model.classroomCode" resource="classroom" :mode="mode" />
    </template>
  </ConfigurableCrudPage>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { trimToUndefined } from '@cornerstone/core/utils/text'
import {
  batchDeleteClassrooms,
  createClassroom,
  deleteClassroom,
  updateClassroom,
  type ClassroomCreatePayload,
  type ClassroomUpdatePayload,
} from '@cornerstone/module-organization/api/organization'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)
/** 校区范围是全站那一份：横幅芯片改，本页只读并据此固定列表范围 */
const { campusId, campuses, prefillCampusId } = storeToRefs(scopeStore)
const crudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

/** 表单字段与后端 DTO 同名原样搬运；空串统一转 undefined */
function buildClassroomPayload(form: Record<string, any>): ClassroomUpdatePayload {
  return {
    campusId: String(form.campusId ?? ''),
    classroomCode: String(form.classroomCode ?? '').trim(),
    classroomName: String(form.classroomName ?? '').trim(),
    roomType: trimToUndefined(form.roomType),
    floorNo: trimToUndefined(form.floorNo),
    seatCapacity: Number(form.seatCapacity ?? 0),
    status: trimToUndefined(form.status),
  }
}

/**
 * 范围已收窄到某个校区、保存的却是另一个校区时，把全站范围跟过去，
 * 否则刚保存的那条会被固定在范围外、刷新后看不见。
 * 切范围会重挂页签（setCampus 的既定行为），所以等本次提交流程（关窗/刷新）走完再切。
 */
function followSavedCampus(savedCampusId?: string | null) {
  const target = savedCampusId ? String(savedCampusId) : ''
  if (!target || !campusId.value || campusId.value === target) {
    return
  }
  window.setTimeout(() => scopeStore.setCampus(target), 0)
}

const classroomCrud = computed<CrudPageOptions>(() => ({
  resourceName: '教室',
  // 校区为 null 表示「全部校区」：此时不传参数，后端按本机构全部校区汇总
  fixedParams: campusId.value ? { campusId: campusId.value } : {},
  /** 教室主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) =>
    String(row?.classroomName || row?.classroomCode || (row?.id ? `#${row.id}` : '该教室')),
  buildInitial: (mode, row) => {
    if (mode === 'edit' && row) {
      return {
        campusId: row.campusId ?? '',
        classroomCode: row.classroomCode ?? '',
        classroomName: row.classroomName ?? '',
        roomType: row.roomType ?? '',
        floorNo: row.floorNo ?? '',
        seatCapacity: row.seatCapacity ?? 20,
        status: row.status ?? 'idle',
      }
    }
    return {
      // 与改造前一致：「全部校区」时留空让操作员自己选，不替他猜
      campusId: prefillCampusId.value ?? '',
      classroomCode: '',
      classroomName: '',
      roomType: '',
      floorNo: '',
      seatCapacity: 20,
      status: 'idle',
    }
  },
  buildCreatePayload: (form) => buildClassroomPayload(form) as ClassroomCreatePayload,
  buildUpdatePayload: (form) => buildClassroomPayload(form),
  createApi: async (payload) => {
    const result = await createClassroom(payload as ClassroomCreatePayload)
    followSavedCampus(payload?.campusId)
    return result
  },
  updateApi: async (id, payload) => {
    const result = await updateClassroom(id, payload as ClassroomUpdatePayload)
    followSavedCampus(payload?.campusId)
    return result
  },
  deleteApi: (id) => deleteClassroom(id),
  batchDeleteApi: (rows) => batchDeleteClassrooms(rows.map((row) => String(row.id))),
  actionExtras: {
    delete: {
      confirmTitle: '删除教室',
      confirmMessage: '确定删除教室「{name}」吗？',
      successMessage: () => '教室已删除',
    },
  },
}))

/** 横幅切校区：列表按新范围重查（全量模式没有页码，resetAndReload 会回第一页） */
watch(campusId, () => {
  void crudPageRef.value?.resetAndReload()
})

onMounted(async () => {
  // 机构加载失败由列表自身的错误条展示；校区清单供表单下拉用，拉不到时下拉为空、不影响列表
  await institutionStore.loadInstitutions().catch(() => undefined)
  await scopeStore.loadCampuses(institutionId.value)
})
</script>
