<template>
  <el-select
    v-model="value"
    :placeholder="field.placeholder || '选择负责人（可空）'"
    :disabled="disabled"
    :loading="loading"
    :clearable="field.clearable !== false"
    filterable
    class="configurable-form-control"
    @visible-change="handleVisibleChange"
  >
    <el-option
      v-for="option in options"
      :key="option.value"
      :label="option.label"
      :value="option.value"
    />
  </el-select>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { fetchSystemUserPage, type SystemUserSummary } from '@cornerstone/core/api/system'
import type { FormFieldConfig, FormMode } from '@cornerstone/core/components/ConfigurableList/types'

/**
 * 部门负责人选（注册表控件 departmentLeaderSelect，部门管理弹窗用）。
 *
 * 负责人必须是「所属组织」下的账号，所以候选跟着表单里的 institutionId 走：
 * 弹窗里换组织后重拉用户。换组织后旧负责人失效，清空由表单配置的
 * clearsOn（"institutionId"）声明给 ConfigurableForm 统一处理，本控件只管候选。
 * 用户查询可能因权限 403，属于辅助数据，静默降级为空候选，不打断填表。
 *
 * 候选只取前 200 条（与改造前口径一致）；编辑时若负责人不在候选里，
 * 用整行数据里的 leaderName 补一条只读选项，避免下拉框显示裸雪花 id。
 */
const props = defineProps<{
  field: FormFieldConfig
  model: Record<string, any>
  disabled?: boolean
  mode?: FormMode
  /** 弹窗初值：编辑态是整行数据，含 leaderName */
  initial?: Record<string, any>
}>()

const users = ref<SystemUserSummary[]>([])
const loading = ref(false)

const institutionId = computed(() => {
  const raw = props.model.institutionId
  return raw === null || raw === undefined || raw === '' ? '' : String(raw)
})

const value = computed<string | null>({
  get: () => {
    const raw = props.model[props.field.field]
    return raw === null || raw === undefined || raw === '' ? null : String(raw)
  },
  set: (next) => {
    // 控件与 ConfigurableForm 共用同一份响应式 model，这里就是表单值的写入口
    // eslint-disable-next-line vue/no-mutating-props
    props.model[props.field.field] = next ?? null
  },
})

interface LeaderOption {
  value: string
  label: string
}

const options = computed<LeaderOption[]>(() => {
  const result: LeaderOption[] = users.value.map((user) => ({
    value: String(user.id),
    label: user.displayName || user.username,
  }))
  // 当前负责人不在候选里（超过 200 条或已停用）：用行上的 leaderName 兜底回显
  const current = value.value
  if (current && !result.some((option) => option.value === current)) {
    const fallback = props.initial?.leaderName
    if (fallback) {
      result.unshift({ value: current, label: String(fallback) })
    }
  }
  return result
})

async function loadUsers() {
  const target = institutionId.value
  if (!target) {
    users.value = []
    return
  }
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const page = await fetchSystemUserPage({ page: 1, pageSize: 200, institutionId: target })
    // 请求期间组织又被换掉：丢弃过期结果
    if (target !== institutionId.value) {
      return
    }
    users.value = page.records || []
  } catch {
    // 没有用户查看权限时 403；负责人候选是辅助数据，静默降级
    users.value = []
  } finally {
    loading.value = false
  }
}

/** 弹窗不是 destroy-on-close，每次展开下拉都重拉，新增账号后能立刻看到 */
function handleVisibleChange(visible: boolean) {
  if (visible) {
    void loadUsers()
  }
}

watch(
  [institutionId, () => props.initial],
  () => {
    // 换组织要换候选；编辑另一行时 initial 变成新对象，也顺手重拉一次，
    // 避免沿用上一次打开弹窗时的账号列表
    users.value = []
    void loadUsers()
  },
  { immediate: true }
)
</script>
