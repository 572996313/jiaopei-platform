<template>
  <TableEditorShell v-model="modelValue" :create-row="createRow">
    <el-table-column prop="label" label="按钮文案 label" min-width="120">
      <template #default="{ row }">
        <el-input v-model="row.label" size="small" placeholder="如 新增用户" />
      </template>
    </el-table-column>

    <el-table-column prop="action" label="动作名 action" min-width="170">
      <template #default="{ row }">
        <el-input v-model="row.action" size="small" placeholder="如 user-create" />
      </template>
    </el-table-column>

    <el-table-column prop="position" label="位置" width="110">
      <template #default="{ row }">
        <el-select v-model="row.position" size="small" filterable>
          <el-option
            v-for="opt in ACTION_POSITION_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="buttonType" label="样式" width="110">
      <template #default="{ row }">
        <el-select v-model="row.buttonType" size="small" clearable filterable placeholder="默认">
          <el-option
            v-for="opt in ACTION_BUTTON_TYPE_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="permission" label="权限码 permission" min-width="200">
      <template #default="{ row }">
        <el-select
          v-model="row.permission"
          size="small"
          allow-create
          filterable
          clearable
          placeholder="可下拉选或手输"
        >
          <el-option
            v-for="item in permissionOptions"
            :key="item.code"
            :label="`${item.label}(${item.code})`"
            :value="item.code"
          />
        </el-select>
      </template>
    </el-table-column>

    <template #expand="{ row }">
      <div class="te-expand-grid">
        <el-form-item label="点击行为 actionType(不填自动按动作名推断)">
          <el-select
            v-model="row.actionType"
            size="small"
            clearable
            filterable
            placeholder="自动推断"
          >
            <el-option
              v-for="opt in ACTION_TYPE_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="row.actionType === 'form'"
          label="表单键 formKey(在「表单配置」页维护)"
        >
          <el-select
            v-model="row.formKey"
            size="small"
            filterable
            allow-create
            clearable
            :loading="optionLoading"
            placeholder="选择启用中的表单，或直接输入 formKey"
            class="full-width"
            @focus="ensureOptions"
          >
            <el-option-group
              v-for="group in formOptionGroups"
              :key="group.label"
              :label="group.label"
            >
              <el-option
                v-for="item in group.items"
                :key="item.formKey"
                :label="`${item.formKey}（${item.formName}·${modeLabel(item.mode)}）`"
                :value="item.formKey"
              />
            </el-option-group>
          </el-select>
          <div v-if="optionError" class="field-hint">{{ optionError }}</div>
        </el-form-item>
      </div>
    </template>

    <template #tip>
      <span class="block-tip">
        action 必须是页面代码里注册的动作名,写错按钮不渲染;权限码控制谁能看到。
        编辑/删除/启停放在 toolbar 时作用于勾选行:编辑需恰好勾选 1 行、启停渲染成「启用/停用」下拉、
        删除走批量通道;actionType=batch-delete 需同时到「页面与弹窗」打开「可多选」。
        <a
          href="https://element-plus.org/zh-CN/component/button.html"
          target="_blank"
          rel="noopener"
          >按钮文档 ↗</a
        >
      </span>
    </template>
  </TableEditorShell>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { permissionGroups } from '@cornerstone/core/constants/permissionLabels'
import { fetchFormConfigOptions } from '@cornerstone/core/api/system'
import type { FormConfigOption } from '@cornerstone/core/api/system'
import TableEditorShell from './TableEditorShell.vue'
import {
  ACTION_BUTTON_TYPE_OPTIONS,
  ACTION_POSITION_OPTIONS,
  ACTION_TYPE_OPTIONS,
  type ActionRow,
} from './types'

const modelValue = defineModel<ActionRow[]>({ required: true })

/** 全部权限码(按分组),供 permission 下拉选择 */
const permissionOptions = permissionGroups().flatMap((group) => group.items)

const formOptions = ref<FormConfigOption[]>([])
const optionLoading = ref(false)
const optionLoaded = ref(false)
const optionError = ref('')

const FORM_MODE_LABELS: Record<string, string> = {
  create: '新增',
  edit: '编辑',
  view: '详情',
  action: '动作',
}

function modeLabel(mode: string) {
  return FORM_MODE_LABELS[mode] ?? mode
}

/**
 * 表单候选只含启用中的表单，接口仅需登录；
 * 失败（网络/权限）不阻断编辑器，下拉仍可手输 formKey 兜底。
 */
async function ensureOptions() {
  if (optionLoaded.value || optionLoading.value) {
    return
  }
  optionLoading.value = true
  optionError.value = ''
  try {
    formOptions.value = await fetchFormConfigOptions()
    optionLoaded.value = true
  } catch {
    optionError.value = '表单候选加载失败，可直接输入 formKey'
  } finally {
    optionLoading.value = false
  }
}

const formOptionGroups = computed(() => {
  const groups = new Map<string, { label: string; items: FormConfigOption[] }>()
  for (const item of formOptions.value) {
    if (!item.formKey || item.mode === 'dialog') {
      // dialog 模式是列表新增/编辑弹窗的字段定义，不作为 actionType=form 的候选
      continue
    }
    const label = item.resourceCode ? `资源：${item.resourceCode}` : '跨资源表单'
    const group = groups.get(label) ?? { label, items: [] }
    group.items.push(item)
    groups.set(label, group)
  }
  return [...groups.values()]
})

onMounted(() => {
  void ensureOptions()
})

function createRow(): ActionRow {
  return {
    action: '',
    label: '',
    position: 'toolbar',
    buttonType: undefined,
    permission: undefined,
    actionType: undefined,
    formKey: undefined,
    formParams: undefined,
  }
}
</script>

<style scoped src="./editor.css"></style>
