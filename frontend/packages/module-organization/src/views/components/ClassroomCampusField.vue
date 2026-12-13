<template>
  <el-select v-model="value" placeholder="选择校区" filterable :disabled="disabled">
    <el-option
      v-for="item in campuses"
      :key="item.id"
      :label="optionLabel(item)"
      :value="item.id"
    />
  </el-select>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { storeToRefs } from 'pinia'
import type { FormFieldConfig } from '@cornerstone/core/components/ConfigurableList/types'
import type { CampusSummary } from '@cornerstone/module-organization/api/organization'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'

/**
 * 教室「归属校区」字段控件：选项来自全站校区范围 store 的同一份数据，
 * 静态配置的下拉装不下。供 ConfigurableListPage 的 #field-campusId 插槽使用。
 * 校区清单由定义 onMounted 预加载，这里只读同一份 store。
 */
const props = defineProps<{
  field: FormFieldConfig
  model: Record<string, any>
  disabled?: boolean
}>()

const scopeStore = useEducationScopeStore()
const { campuses } = storeToRefs(scopeStore)

const value = computed<string>({
  get: () => String(props.model[props.field.field] ?? ''),
  set: (next) => {
    // eslint-disable-next-line vue/no-mutating-props
    props.model[props.field.field] = next ?? ''
  },
})

function optionLabel(item: CampusSummary) {
  return item.campusName || item.campusCode || `校区 #${item.id}`
}
</script>
