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
        <el-form-item label="点击行为 actionType" class="full-span">
          <el-select
            v-model="row.actionType"
            size="small"
            clearable
            filterable
            placeholder="请选择（不选则运行时按名称推断）"
          >
            <el-option
              v-for="opt in ACTION_TYPE_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
          <div v-if="!row.actionType" class="field-hint">
            当前未显式选择，运行时会按名称推断为「{{
              actionTypeLabel(inferActionType(row.action, row.label))
            }}」。建议在这里选定后保存，避免以后推断规则变化导致行为漂移。
          </div>
        </el-form-item>

        <div
          v-if="effectiveType(row) === 'toggle-status'"
          class="field-hint full-span"
        >
          启停按钮不需要在这里配请求地址：接口统一在「资源默认接口 → 启用/停用接口(status)」里配置；
          这里只决定按钮文案、位置与权限。留空未配 status 时，点击不会有动作。
        </div>

        <el-form-item
          v-if="needsDialogForm(row)"
          label="弹窗表单 formKey（新增/编辑用）"
          class="full-span"
        >
          <el-select
            v-model="row.formKey"
            size="small"
            filterable
            allow-create
            clearable
            :loading="optionLoading"
            placeholder="选择「列表弹窗」模式的表单，或直接输入 formKey"
            class="full-width"
            @focus="ensureOptions"
          >
            <el-option
              v-for="item in dialogFormOptions"
              :key="item.formKey"
              :label="formOptionLabel(item)"
              :value="item.formKey"
            />
          </el-select>
          <div class="field-hint">
            这个按钮打开哪张「列表弹窗」表单；留空则用「操作 → 默认弹窗」里的页面默认表单。
            新增和编辑可以各选一张不同的表单。
          </div>
          <div v-if="optionError" class="field-hint">{{ optionError }}</div>
        </el-form-item>

        <el-form-item
          v-if="effectiveType(row) === 'form'"
          label="独立表单 formKey（actionType=form）"
          class="full-span"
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
            <el-option
              v-for="item in actionFormOptions"
              :key="item.formKey"
              :label="formOptionLabel(item)"
              :value="item.formKey"
            />
          </el-select>
          <div v-if="optionError" class="field-hint">{{ optionError }}</div>
        </el-form-item>

        <template v-if="needsDialogForm(row)">
          <div class="te-expand-section full-span">
            <span class="te-expand-section-title">弹窗外壳（留空跟随页面默认）</span>
            <span class="te-expand-section-hint"
              >只影响这个按钮打开的弹窗，用来区分「新增」「编辑」的标题、宽度与成功提示</span
            >
          </div>
          <el-form-item label="标题 title">
            <el-input v-model="row.dialogTitle" size="small" placeholder="如 新增用户" />
          </el-form-item>
          <el-form-item label="宽度 width">
            <el-input v-model="row.dialogWidth" size="small" placeholder="如 680px" />
          </el-form-item>
          <el-form-item label="提交按钮 submitText">
            <el-input v-model="row.dialogSubmitText" size="small" placeholder="保存" />
          </el-form-item>
          <el-form-item label="取消按钮 cancelText">
            <el-input v-model="row.dialogCancelText" size="small" placeholder="取消" />
          </el-form-item>
          <el-form-item label="成功提示 successMessage" class="full-span">
            <el-input
              v-model="row.dialogSuccessMessage"
              size="small"
              placeholder="如 用户已创建；支持 {name} 占位符"
            />
          </el-form-item>
          <el-form-item label="提交后刷新 reloadAfterSubmit">
            <el-select
              v-model="row.dialogReloadAfterSubmit"
              size="small"
              clearable
              placeholder="跟随页面默认"
            >
              <el-option :value="true" label="刷新列表" />
              <el-option :value="false" label="不刷新" />
            </el-select>
          </el-form-item>
        </template>

        <template v-if="needsSubmit(row)">
          <div class="te-expand-section full-span">
            <span class="te-expand-section-title">提交接口（留空走资源默认）</span>
            <span class="te-expand-section-hint"
              >显式填写后，这个按钮不再使用「资源默认接口」；适合新增/编辑走不同接口，或同一页面接不同后端资源</span
            >
          </div>
          <el-form-item label="接口 api" class="full-span">
            <el-input
              v-model="row.submitApi"
              size="small"
              placeholder="如 /system/config 或 /system/config/{id}"
            />
            <div class="field-hint">
              必须是完整的站内相对路径（以 / 开头，不能含 ://、..、? 或 #）；编辑/删除可用 {id}
              占位。
            </div>
          </el-form-item>
          <el-form-item label="请求方法 method">
            <el-select
              v-model="row.submitMethod"
              size="small"
              clearable
              placeholder="按动作类型默认"
            >
              <el-option value="POST" label="POST" />
              <el-option value="PUT" label="PUT" />
              <el-option value="DELETE" label="DELETE" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="effectiveType(row) === 'batch-delete'" label="批量 id 字段 idsField">
            <el-input v-model="row.submitIdsField" size="small" placeholder="ids" />
          </el-form-item>
          <template v-if="needsPayload(row)">
            <el-form-item label="提交字段 fields" class="full-span">
              <el-select
                v-model="row.submitFields"
                size="small"
                multiple
                filterable
                allow-create
                default-first-option
                clearable
                class="full-width"
                placeholder="留空=提交全部表单字段"
              >
                <el-option
                  v-for="field in fieldOptions(row)"
                  :key="field"
                  :label="field"
                  :value="field"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="去首尾空格 trim">
              <el-select
                v-model="row.submitTrim"
                size="small"
                multiple
                filterable
                allow-create
                default-first-option
                clearable
                class="full-width"
                placeholder="留空=不去空格"
              >
                <el-option
                  v-for="field in fieldOptions(row)"
                  :key="field"
                  :label="field"
                  :value="field"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="空串转 null emptyToNull">
              <el-select
                v-model="row.submitEmptyToNull"
                size="small"
                multiple
                filterable
                allow-create
                default-first-option
                clearable
                class="full-width"
                placeholder="留空=保留空串"
              >
                <el-option
                  v-for="field in fieldOptions(row)"
                  :key="field"
                  :label="field"
                  :value="field"
                />
              </el-select>
            </el-form-item>
          </template>
        </template>
      </div>
    </template>

    <template #tip>
      <span class="block-tip">
        action 必须是页面代码里注册的动作名,写错按钮不渲染;权限码控制谁能看到。 编辑/删除/启停放在
        toolbar 时作用于勾选行:编辑需恰好勾选 1 行、启停渲染成「启用/停用」下拉、
        删除走批量通道;actionType=batch-delete 需同时到「列表视图 → 页面显示」打开「可多选」。
        新增/编辑可在展开项里各选一张弹窗表单，并单独覆盖标题、宽度、成功提示与提交接口。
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
import { inferActionType } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import TableEditorShell from './TableEditorShell.vue'
import {
  ACTION_BUTTON_TYPE_OPTIONS,
  ACTION_POSITION_OPTIONS,
  ACTION_TYPE_OPTIONS,
  type ActionRow,
  type FormFieldRow,
} from './types'

const modelValue = defineModel<ActionRow[]>({ required: true })

const props = defineProps<{
  /** formKey → 该弹窗表单的字段候选 */
  formFieldsByKey?: Record<string, FormFieldRow[]>
  /** 页面默认弹窗表单的字段候选（动作没单独选表单时使用） */
  defaultFormFields?: FormFieldRow[]
}>()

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
  dialog: '列表弹窗',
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

const dialogFormOptions = computed(() =>
  formOptions.value.filter((item) => item.formKey && item.mode === 'dialog')
)

const actionFormOptions = computed(() =>
  formOptions.value.filter((item) => item.formKey && item.mode !== 'dialog')
)

function formOptionLabel(item: FormConfigOption) {
  return `${item.formKey}（${item.formName}·${modeLabel(item.mode)}）`
}

/** 动作未选 actionType 时，编辑器里也按运行时规则显示推断结果 */
function effectiveType(row: ActionRow): string {
  return row.actionType || inferActionType(row.action, row.label)
}

function actionTypeLabel(value: string) {
  return ACTION_TYPE_OPTIONS.find((item) => item.value === value)?.label ?? value
}

/** create/edit 打开列表弹窗表单；form 打开独立表单；其余动作不绑定表单 */
function needsDialogForm(row: ActionRow): boolean {
  const type = effectiveType(row)
  return type === 'create' || type === 'edit'
}

/** 这些动作支持动作级提交接口覆盖 */
function needsSubmit(row: ActionRow): boolean {
  return ['create', 'edit', 'delete', 'batch-delete'].includes(effectiveType(row))
}

/** 只有新增/编辑有请求体字段策略 */
function needsPayload(row: ActionRow): boolean {
  return ['create', 'edit'].includes(effectiveType(row))
}

/** 提交字段候选 = 该动作所选表单的字段 + 页面默认表单字段；仍允许手输 */
function fieldOptions(row: ActionRow): string[] {
  const key = row.formKey?.trim()
  const fields = new Set<string>()
  for (const field of (key ? props.formFieldsByKey?.[key] : undefined) ?? []) {
    if (field.field?.trim()) {
      fields.add(field.field.trim())
    }
  }
  for (const field of props.defaultFormFields ?? []) {
    if (field.field?.trim()) {
      fields.add(field.field.trim())
    }
  }
  return [...fields]
}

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

<style scoped>
.te-expand-section {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
}

.te-expand-section-title {
  font-size: 13px;
  font-weight: 600;
  color: #234c77;
}

.te-expand-section-hint {
  font-size: 12px;
  color: var(--text-faint);
}
</style>
