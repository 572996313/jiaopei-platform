<template>
  <div class="rule-editor">
    <template v-if="modelValue">
      <el-input
        v-model="modelValue.field"
        size="small"
        class="rule-field"
        placeholder="字段，如 isSystem"
      />
      <el-select v-model="modelValue.op" size="small" class="rule-op" @change="onOpChange">
        <el-option
          v-for="opt in RULE_OP_OPTIONS"
          :key="opt.value"
          :label="opt.label"
          :value="opt.value"
        />
      </el-select>
      <template v-if="needsValue">
        <el-select v-if="!isListOp" v-model="valueKind" size="small" class="rule-kind">
          <el-option value="text" label="文本" />
          <el-option value="number" label="数字" />
          <el-option value="boolean" label="布尔" />
        </el-select>
        <el-input
          v-if="isListOp || valueKind === 'text'"
          :model-value="textValue"
          size="small"
          class="rule-value"
          :placeholder="isListOp ? '多个值用逗号分隔' : '值'"
          @update:model-value="setTextValue"
        />
        <el-select
          v-else-if="valueKind === 'boolean'"
          :model-value="booleanValue"
          size="small"
          class="rule-value"
          @update:model-value="setBooleanValue"
        >
          <el-option :value="true" label="true（真）" />
          <el-option :value="false" label="false（假）" />
        </el-select>
        <el-input-number
          v-else
          :model-value="numberValue"
          size="small"
          :controls="false"
          class="rule-value"
          placeholder="数字"
          @update:model-value="setNumberValue"
        />
      </template>
      <el-button text type="danger" size="small" @click="remove">移除</el-button>
    </template>
    <el-button v-else size="small" @click="add">添加条件</el-button>
    <span v-if="hint" class="rule-hint">{{ hint }}</span>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ActionRuleRow } from './types'

/**
 * 声明式行规则编辑器：一条规则 = 字段 + 操作符 + 值。
 * 操作符白名单与 ConfigurableCrudPage 的 compileRowRule 保持一致；
 * 值类型（文本/数字/布尔）单独选，避免把 isSystem=true 这类布尔条件存成字符串。
 */
const modelValue = defineModel<ActionRuleRow | undefined>()

withDefaults(defineProps<{ hint?: string }>(), { hint: '' })

type ValueKind = 'text' | 'number' | 'boolean'

const RULE_OP_OPTIONS = [
  { value: 'eq', label: 'eq 等于' },
  { value: 'ne', label: 'ne 不等于' },
  { value: 'in', label: 'in 属于(数组)' },
  { value: 'notIn', label: 'notIn 不属于(数组)' },
  { value: 'empty', label: 'empty 为空' },
  { value: 'notEmpty', label: 'notEmpty 非空' },
  { value: 'truthy', label: 'truthy 为真' },
  { value: 'falsy', label: 'falsy 为假' },
]

const VALUE_OPS = new Set(['eq', 'ne', 'in', 'notIn'])

const needsValue = computed(() => VALUE_OPS.has(modelValue.value?.op ?? ''))
const isListOp = computed(
  () => modelValue.value?.op === 'in' || modelValue.value?.op === 'notIn'
)

const valueKind = computed<ValueKind>({
  get() {
    const value = modelValue.value?.value
    if (typeof value === 'boolean') {
      return 'boolean'
    }
    if (typeof value === 'number') {
      return 'number'
    }
    return 'text'
  },
  set(kind) {
    const rule = modelValue.value
    if (!rule || !needsValue.value) {
      return
    }
    if (isListOp.value) {
      rule.value = []
      return
    }
    rule.value = defaultScalar(kind)
  },
})

const textValue = computed(() => {
  const value = modelValue.value?.value
  if (Array.isArray(value)) {
    return value.map((item) => String(item)).join(',')
  }
  return value == null ? '' : String(value)
})

const booleanValue = computed(() => modelValue.value?.value === true)
const numberValue = computed(() => {
  const value = modelValue.value?.value
  return typeof value === 'number' ? value : undefined
})

function defaultScalar(kind: ValueKind): unknown {
  if (kind === 'boolean') {
    return false
  }
  if (kind === 'number') {
    return 0
  }
  return ''
}

function parseScalar(raw: string, kind: ValueKind): unknown {
  if (kind === 'number') {
    const value = Number(raw)
    return Number.isFinite(value) ? value : 0
  }
  if (kind === 'boolean') {
    const normalized = raw.trim().toLowerCase()
    return normalized === 'true' || normalized === '1'
  }
  return raw
}

function add() {
  modelValue.value = { field: '', op: 'eq', value: '' }
}

function remove() {
  modelValue.value = undefined
}

/** 切换操作符：不需要值的清掉 value，需要值的按当前值类型补齐默认值 */
function onOpChange() {
  const rule = modelValue.value
  if (!rule) {
    return
  }
  if (!needsValue.value) {
    rule.value = undefined
    return
  }
  if (isListOp.value) {
    if (rule.value === undefined) {
      rule.value = []
    } else if (!Array.isArray(rule.value)) {
      rule.value = [rule.value]
    }
    return
  }
  if (Array.isArray(rule.value)) {
    rule.value = rule.value[0]
  } else if (rule.value === undefined) {
    rule.value = defaultScalar(valueKind.value)
  }
}

function setTextValue(text: string) {
  const rule = modelValue.value
  if (!rule) {
    return
  }
  const kind = valueKind.value
  if (isListOp.value) {
    rule.value = text
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean)
      .map((item) => parseScalar(item, kind))
    return
  }
  rule.value = kind === 'text' ? text : parseScalar(text, kind)
}

function setBooleanValue(value: boolean) {
  const rule = modelValue.value
  if (!rule) {
    return
  }
  rule.value = value
}

function setNumberValue(value: number | undefined) {
  const rule = modelValue.value
  if (!rule) {
    return
  }
  rule.value = value ?? 0
}
</script>

<style scoped>
.rule-editor {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  width: 100%;
}

.rule-field {
  width: 180px;
}

.rule-op {
  width: 150px;
}

.rule-kind {
  width: 82px;
}

.rule-value {
  width: 200px;
}

.rule-hint {
  flex-basis: 100%;
  font-size: 12px;
  line-height: 1.4;
  color: var(--text-faint);
}
</style>
