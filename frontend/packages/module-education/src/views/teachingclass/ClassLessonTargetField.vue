<template>
  <div class="class-lesson-target">
    <div class="class-lesson-target-row">
      <el-select v-model="mode" class="class-lesson-target-mode" :disabled="disabled">
        <el-option label="每周" value="weekly" />
        <el-option label="每月" value="monthly" />
      </el-select>
      <el-input-number
        v-model="input"
        :min="1"
        :step="1"
        :controls="false"
        :disabled="disabled"
        placeholder="未设定"
        class="class-lesson-target-value"
      />
      <span class="class-lesson-target-unit">{{ monthly ? '节 / 月' : '节 / 周' }}</span>
    </div>
    <div class="class-lesson-target-hint">{{ hint }}</div>

    <div class="class-lesson-target-row class-lesson-target-total-row">
      <span class="class-lesson-target-total-label">整班总课时</span>
      <el-input-number
        v-model="total"
        :min="1"
        :step="1"
        :controls="false"
        :disabled="disabled"
        placeholder="未设定"
        class="class-lesson-target-value"
      />
      <span class="class-lesson-target-unit">节</span>
    </div>
    <div class="class-lesson-target-hint">
      这一班合同/教学计划里一共上多少节。填了才在「课时完成度」页显示整班进度，不参与每周应排节数的计算。
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

/**
 * 班级课时目标的一整段表单控件（新增与编辑共用），供配置化表单的
 * `lessonTarget` 自定义字段经 `#field-lessonTarget` 插槽渲染。
 *
 * <p>把「口径 + 原值 + 整班总课时」三件事收进一个对象值，提交时由宿主的
 * buildCreatePayload/buildUpdatePayload 拆回后端 DTO 的三个字段。换算过程与后端
 * LessonTargetConverter 同一式子（每月节数 × 12 ÷ 52 四舍五入），两边必须一致。</p>
 */
const props = withDefaults(
  defineProps<{
    model: Record<string, any>
    disabled?: boolean
  }>(),
  { disabled: false }
)

interface LessonTargetValue {
  mode: string
  input: number | null
  total: number | null
}

function readValue(): LessonTargetValue {
  const value = props.model.lessonTarget
  if (value && typeof value === 'object') {
    return {
      mode: value.mode ?? 'weekly',
      input: value.input ?? null,
      total: value.total ?? null,
    }
  }
  return { mode: 'weekly', input: null, total: null }
}

const mode = computed({
  get: () => readValue().mode,
  set: (value: string) => {
    // eslint-disable-next-line vue/no-mutating-props
    props.model.lessonTarget = { ...readValue(), mode: value }
  },
})
const input = computed({
  get: () => readValue().input,
  set: (value: number | null) => {
    // eslint-disable-next-line vue/no-mutating-props
    props.model.lessonTarget = { ...readValue(), input: value ?? null }
  },
})
const total = computed({
  get: () => readValue().total,
  set: (value: number | null) => {
    // eslint-disable-next-line vue/no-mutating-props
    props.model.lessonTarget = { ...readValue(), total: value ?? null }
  },
})

const monthly = computed(() => mode.value === 'monthly')

const weekly = computed(() =>
  monthly.value ? Math.round(((input.value ?? 0) * 12) / 52) : (input.value ?? 0),
)

const hint = computed(() => {
  const value = input.value
  if (value === null || value === undefined) {
    return '留空表示未设定；课时完成度会回落到该班排课计划的展开口径。'
  }
  if (!monthly.value) {
    return `每周 ${value} 节，自动补排和课时完成度都按这个数算。`
  }
  const exact = ((value * 12) / 52).toFixed(2)
  if (weekly.value >= 1) {
    return `每月 ${value} 节 ≈ 每周 ${weekly.value} 节（${value}×12÷52=${exact}，四舍五入），报表按每周 ${weekly.value} 节算。`
  }
  return `每月 ${value} 节摊到一周不足 1 节（${value}×12÷52=${exact}），按"未设定周目标"处理：课时完成度回落到排课计划展开口径，不报错。`
})
</script>

<style scoped>
.class-lesson-target {
  display: grid;
  gap: 6px;
  width: 100%;
}

.class-lesson-target-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.class-lesson-target-total-row {
  margin-top: 4px;
}

.class-lesson-target-mode {
  flex: 0 0 88px;
}

.class-lesson-target-value {
  flex: 1 1 auto;
  min-width: 0;
}

.class-lesson-target-unit {
  flex: 0 0 auto;
  color: var(--text-secondary);
}

.class-lesson-target-total-label {
  flex: 0 0 88px;
  color: var(--text-secondary);
  font-size: 13px;
}

.class-lesson-target-hint {
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.5;
}
</style>
