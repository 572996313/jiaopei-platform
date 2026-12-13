import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { ResourcePageDefinition } from '@cornerstone/core/extension/resource-pages'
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
import ClassTypeCodeField from './ClassTypeCodeField.vue'

/**
 * 班型档案（resource_code=education-class-types）的配置化列表定义。
 *
 * 列 / 按钮 / 表单已全部落在 sys_list_config 与 sys_form_config，这里只补「配置装不下」的四件事：
 *   1) 机构范围 fixedParams（安全边界，必须按登录态算，不能进 query_json）；
 *   2) 机构未落定前不挂列表（ready 闸门）——班型接口 institutionId 为空会跨机构返回全部行；
 *   3) 班型编码的 CodeInput（编号规则建议号）；
 *   4) 人数区间「最多 ≥ 最少」的跨字段校验（配置只能表达单字段必填）。
 * 机构切换后的重查由底座在切机构时 refreshAll 重挂页签完成，无需页面各自 watch。
 *
 * 注意：本文件在模块入口被 import 时执行（早于 main.ts 的 app.use(pinia)），
 * 因此绝不能在模块顶层 useXxxStore()——那样在挂载 Pinia 前就会抛错。
 * 机构 store 一律在函数内惰性获取（ready / crud 工厂 / onMounted 都在挂载后才跑）。
 */
function currentInstitutionId(): string | null {
  return useInstitutionStore().currentInstitutionId
}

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

export const classTypeResourcePage: ResourcePageDefinition = {
  ready: () => Boolean(currentInstitutionId()),
  notReadyText: '请先选择机构范围',
  fieldSlots: { typeCode: ClassTypeCodeField },
  crud: () => ({
    resourceName: '班型',
    fixedParams: currentInstitutionId() ? { institutionId: currentInstitutionId() } : {},
    /** 班型主展示字段是名称/编码，不在引擎默认猜的名单里，确认框必须显式给 */
    formatRowName: (row) =>
      String(row?.typeName || row?.typeCode || (row?.id ? `#${row.id}` : '该班型')),
    beforeSubmit: (form) => {
      if (!currentInstitutionId()) {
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
      institutionId: currentInstitutionId() ?? '',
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
  } satisfies CrudPageOptions),
  onMounted: async () => {
    // 列表范围依赖当前机构；加载失败由列表自身的错误条展示，不在这里重复弹一次
    await useInstitutionStore().loadInstitutions().catch(() => undefined)
  },
}
