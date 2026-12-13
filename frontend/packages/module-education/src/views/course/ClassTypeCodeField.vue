<script setup lang="ts">
import { computed } from 'vue'
import CodeInput from '@cornerstone/core/components/CodeInput.vue'
import type { FormFieldConfig, FormMode } from '@cornerstone/core/components/ConfigurableList/types'

/**
 * 班型编码字段控件：新增时给编号规则建议号，编辑时只显示已有编号。
 * 供 ConfigurableListPage 的 #field-typeCode 插槽使用（班型定义登记在 classTypeDefinition.ts）。
 * 与 ConfigurableForm 共用同一份响应式 model，这里就是该字段值的写入口。
 */
const props = defineProps<{
  field: FormFieldConfig
  model: Record<string, any>
  mode?: FormMode
  disabled?: boolean
}>()

const value = computed<string>({
  get: () => String(props.model[props.field.field] ?? ''),
  set: (next) => {
    // eslint-disable-next-line vue/no-mutating-props
    props.model[props.field.field] = next ?? ''
  },
})
</script>

<template>
  <CodeInput v-model="value" resource="class_type" :mode="mode === 'edit' ? 'edit' : 'create'" />
</template>
