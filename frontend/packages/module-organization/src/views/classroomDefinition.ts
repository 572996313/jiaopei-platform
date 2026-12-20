import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { ResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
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
import ClassroomCampusField from './components/ClassroomCampusField.vue'
import ClassroomCodeField from './components/ClassroomCodeField.vue'

/**
 * 教室管理（resource_code=organization-classrooms）的配置化列表定义。
 *
 * 列 / 按钮 / 表单已全部落在 sys_list_config 与 sys_form_config，这里只补「配置装不下」的部分：
 *   1) 校区范围 fixedParams（跟随顶部横幅的校区芯片，安全边界，不能进 query_json）；
 *   2) 归属校区下拉（选项来自全站校区范围 store 的同一份数据）；
 *   3) 教室编码 CodeInput；
 *   4) 「保存的校区不在当前范围时把全站范围跟过去」的联动副作用。
 * 校区/机构切换后的重查由底座 refreshAll 重挂页签完成，无需页面各自 watch。
 *
 * 注意：本文件在模块入口被 import 时执行（早于 main.ts 的 app.use(pinia)），
 * 因此绝不能在模块顶层 useXxxStore()——那样在挂载 Pinia 前就会抛错。
 * 机构/校区 store 一律在函数内惰性获取（crud 工厂 / onMounted / 副作用都在挂载后才跑）。
 */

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
  if (!target) {
    return
  }
  const scopeStore = useEducationScopeStore()
  if (!scopeStore.campusId || scopeStore.campusId === target) {
    return
  }
  window.setTimeout(() => useEducationScopeStore().setCampus(target), 0)
}

export const classroomResourcePage: ResourcePageDefinition = {
  fieldSlots: {
    campusId: ClassroomCampusField,
    classroomCode: ClassroomCodeField,
  },
  crud: () => {
    // 校区范围是全站那一份：横幅芯片改，本页只读并据此固定列表范围
    const scopeStore = useEducationScopeStore()
    return {
      resourceName: '教室',
      // 校区为 null 表示「全部校区」：此时不传参数，后端按本机构全部校区汇总
      fixedParams: scopeStore.campusId ? { campusId: scopeStore.campusId } : {},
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
            status: row.status ?? 'active',
          }
        }
        return {
          // 与改造前一致：「全部校区」时留空让操作员自己选，不替他猜
          campusId: scopeStore.prefillCampusId ?? '',
          classroomCode: '',
          classroomName: '',
          roomType: '',
          floorNo: '',
          seatCapacity: 20,
          // 状态只有 启用/停用 两档（V207 口径），新建默认启用
          status: 'active',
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
    } satisfies CrudPageOptions
  },
  onMounted: async () => {
    // 机构加载失败由列表自身的错误条展示；校区清单供表单下拉用，拉不到时下拉为空、不影响列表
    const institutionStore = useInstitutionStore()
    await institutionStore.loadInstitutions().catch(() => undefined)
    await useEducationScopeStore().loadCampuses(institutionStore.currentInstitutionId)
  },
}
