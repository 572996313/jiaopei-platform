<template>
  <el-select
    :model-value="modelValue || ''"
    :placeholder="placeholder || `选择${label}`"
    :clearable="clearable"
    :disabled="disabled"
    filterable
    :loading="loading"
    class="class-option-select"
    @update:model-value="handleInput"
  >
    <el-option
      v-for="item in visibleOptions"
      :key="item.value"
      :label="item.label"
      :value="item.value"
    />
  </el-select>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import { fetchTerms } from '@cornerstone/module-organization/api/organization'
import {
  fetchClassTypes,
  fetchCourses,
  fetchTeachers,
} from '@cornerstone/module-education/api/education'
import type { QueryOption } from '@cornerstone/core/components/ConfigurableList/types'

/**
 * 班级表单里的关联下拉（校区/学期/课程/班型/主讲教师）。
 *
 * <p>这几个下拉的候选都按当前机构（教师再按当前校区）收窄，且机构种子 id 运行期可能是数字，
 * 统一在这里转成字符串，避免 el-select 匹配不上显示裸 id。配置化表单通过
 * `#field-<name>` 插槽引用本组件，`kind` 决定取哪一份候选。</p>
 */
type Kind = 'campus' | 'term' | 'course' | 'classType' | 'teacher'

const props = withDefaults(
  defineProps<{
    modelValue?: string | null
    kind: Kind
    label?: string
    placeholder?: string
    clearable?: boolean
    disabled?: boolean
  }>(),
  {
    modelValue: null,
    label: '选项',
    placeholder: '',
    clearable: true,
    disabled: false,
  }
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()

const options = ref<QueryOption[]>([])
const loading = ref(false)

/** 选中值不在候选里（课程/班型已停用或跨校区）时补一条兜底选项，避免框内退化成裸 id */
const visibleOptions = computed<QueryOption[]>(() => {
  const picked = props.modelValue ? String(props.modelValue) : ''
  if (!picked || options.value.some((item) => String(item.value) === picked)) {
    return options.value
  }
  return [{ value: picked, label: `${props.label} #${picked}` }, ...options.value]
})

function handleInput(value: string | null | undefined) {
  emit('update:modelValue', value ? String(value) : '')
}

async function loadOptions() {
  const institutionId = institutionStore.currentInstitutionId
  if (!institutionId) {
    options.value = []
    return
  }
  loading.value = true
  try {
    switch (props.kind) {
      case 'campus':
        // 校区与横幅芯片同源；横幅已加载过就直接用，没加载才补一次
        if (!scopeStore.campuses.length) {
          await scopeStore.loadCampuses(institutionId)
        }
        options.value = scopeStore.campuses.map((item) => ({
          value: String(item.id),
          label: item.campusName || item.campusCode || `校区 #${item.id}`,
        }))
        break
      case 'term': {
        const list = await fetchTerms(institutionId)
        options.value = list.map((item) => ({
          value: String(item.id),
          label: item.termName || item.termCode || `学期 #${item.id}`,
        }))
        break
      }
      case 'course': {
        const list = await fetchCourses({ institutionId })
        options.value = list.map((item) => ({
          value: String(item.id),
          label: item.courseName || item.courseCode || `课程 #${item.id}`,
        }))
        break
      }
      case 'classType': {
        const list = await fetchClassTypes({ institutionId })
        options.value = list.map((item) => ({
          value: String(item.id),
          label: item.typeName || item.typeCode || `班型 #${item.id}`,
        }))
        break
      }
      case 'teacher': {
        const list = await fetchTeachers({
          institutionId,
          campusId: scopeStore.campusId,
        })
        options.value = list.map((item) => ({
          value: String(item.id),
          label: item.teacherName || item.teacherCode || `教师 #${item.id}`,
        }))
        break
      }
    }
  } catch {
    // 候选取不到时下拉为空，不阻断表单；保存时后端仍会校验归属
    options.value = []
  } finally {
    loading.value = false
  }
}

watch(
  () => [institutionStore.currentInstitutionId, scopeStore.campusId, props.kind] as const,
  () => {
    void loadOptions()
  },
  { immediate: true }
)
</script>

<style scoped>
.class-option-select {
  width: 100%;
}
</style>
