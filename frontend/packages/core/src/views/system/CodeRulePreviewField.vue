<script setup lang="ts">
import { computed } from 'vue'
import type { FormFieldConfig } from '@cornerstone/core/components/ConfigurableList/types'

/**
 * 编号规则「编号形态」预览：只读，按当前表单值拼出形态给人看。
 * 日期段显示的是格式本身，不按当天换算；序号用 0 占位表示位数。
 * 供 sys_form_config 里 type=custom 的 preview 字段经 #field-preview 插槽渲染。
 */
const props = defineProps<{
  field: FormFieldConfig
  model: Record<string, any>
}>()

const preview = computed(() => {
  const prefix = String(props.model.prefix ?? '').trim() || '?'
  const separator = String(props.model.separator ?? '')
  const datePattern = String(props.model.datePattern ?? '')
  const serialLength = Math.max(1, Number(props.model.serialLength ?? 1) || 1)
  const parts = [prefix]
  if (datePattern) {
    parts.push(datePattern)
  }
  parts.push('0'.repeat(serialLength))
  return parts.join(separator)
})
</script>

<template>
  <div class="rule-preview-line">
    <code class="rule-preview-text">{{ preview }}</code>
    <span class="rule-muted">（日期段显示的是格式本身，保存后按当天填充；序号用 0 占位表示位数）</span>
  </div>
</template>

<style scoped>
.rule-preview-line {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.rule-preview-text {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.rule-muted {
  color: var(--text-muted);
  font-size: 12px;
}
</style>
