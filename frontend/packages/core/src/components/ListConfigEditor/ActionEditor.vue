<template>
  <div class="action-editor">
    <div class="action-editor-toolbar">
      <div>
        <span class="action-editor-title">操作卡片</span>
        <span class="field-hint">卡片顺序就是按钮顺序；新增、编辑各自独立配置</span>
      </div>
      <div class="action-add-group">
        <el-button size="small" text @click="expandAll">展开全部</el-button>
        <el-button size="small" text @click="collapseAll">收起全部</el-button>
        <el-button
          v-for="preset in ACTION_PRESETS"
          :key="preset.type"
          size="small"
          plain
          @click="addPreset(preset)"
        >
          + {{ preset.label }}
        </el-button>
      </div>
    </div>

    <div v-if="!actions.length" class="action-editor-empty">
      <div class="field-hint" style="margin-bottom: 10px">
        还没有操作按钮。先添加一个常用动作，再在卡片里选表单、填接口。
      </div>
      <div class="action-add-group" style="justify-content: center">
        <el-button
          v-for="preset in ACTION_PRESETS"
          :key="preset.type"
          size="small"
          plain
          @click="addPreset(preset)"
        >
          + {{ preset.label }}
        </el-button>
      </div>
    </div>

    <div
      v-for="(row, index) in actions"
      :key="rowKeyOf(row)"
      class="action-card"
      :class="{ 'is-collapsed': !isOpen(row, index) }"
    >
      <div class="action-card-head" @click="toggle(row, index)">
        <div class="action-card-head-main">
          <span class="action-card-index">{{ index + 1 }}</span>
          <span class="action-card-title">{{ row.label || '未命名按钮' }}</span>
          <el-tag size="small" :type="actionTypeTagType(effectiveType(row))">
            {{ actionTypeLabel(effectiveType(row)) }}
          </el-tag>
          <el-tag size="small" effect="plain">{{ positionLabel(row.position) }}</el-tag>
          <span class="action-card-summary">{{ summary(row) }}</span>
        </div>
        <div class="action-card-head-ops" @click.stop>
          <el-button text size="small" :disabled="index === 0" @click="move(index, -1)">
            上移
          </el-button>
          <el-button
            text
            size="small"
            :disabled="index === actions.length - 1"
            @click="move(index, 1)"
          >
            下移
          </el-button>
          <el-button text size="small" @click="duplicate(row)">复制</el-button>
          <el-button text type="danger" size="small" @click="remove(row)">删除</el-button>
          <el-button text size="small" @click="toggle(row, index)">
            {{ isOpen(row, index) ? '收起' : '展开' }}
          </el-button>
        </div>
      </div>

      <div v-show="isOpen(row, index)" class="action-card-body">
        <!-- 按钮本身 -->
        <div class="action-section">
          <div class="action-section-title">按钮</div>
          <div class="form-grid">
            <el-form-item label="按钮文案 label">
              <el-input v-model="row.label" size="small" placeholder="如 新增客户" />
            </el-form-item>
            <el-form-item label="动作名 action">
              <el-input v-model="row.action" size="small" placeholder="如 customer-create" />
            </el-form-item>
            <el-form-item label="位置 position">
              <el-select v-model="row.position" size="small" filterable>
                <el-option
                  v-for="opt in ACTION_POSITION_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="样式 buttonType">
              <el-select
                v-model="row.buttonType"
                size="small"
                clearable
                filterable
                placeholder="默认"
              >
                <el-option
                  v-for="opt in ACTION_BUTTON_TYPE_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="权限码 permission" class="full-span">
              <el-select
                v-model="row.permission"
                size="small"
                allow-create
                filterable
                clearable
                placeholder="可下拉选或手输；不选=所有人可见"
              >
                <el-option
                  v-for="item in permissionOptions"
                  :key="item.code"
                  :label="`${item.label}(${item.code})`"
                  :value="item.code"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="点击行为 actionType" class="full-span">
              <el-radio-group v-model="row.actionType" size="small" class="action-type-group">
                <el-radio v-for="opt in ACTION_TYPE_OPTIONS" :key="opt.value" :value="opt.value">
                  {{ opt.label }}
                </el-radio>
              </el-radio-group>
              <div class="field-hint">
                决定点击后的默认行为，全部类型如上；custom 表示由页面代码注册的处理器执行，
                action 必须与注册名一致，否则按钮不生效。
              </div>
            </el-form-item>
          </div>
        </div>

        <!-- 勾选语义：工具栏动作要求恰好一条 / 新增下级从勾选行预填 -->
        <div
          v-if="['create', 'delete', 'batch-delete'].includes(effectiveType(row))"
          class="action-section"
        >
          <div class="action-section-title">勾选语义</div>
          <div class="form-grid">
            <el-form-item label="勾选数量 selectionMode">
              <el-select
                v-model="row.selectionMode"
                size="small"
                clearable
                placeholder="不限制（多选）"
              >
                <el-option value="multi" label="多选（不限制）" />
                <el-option value="single" label="恰好一条" />
              </el-select>
              <div class="field-hint">
                选「恰好一条」时，未勾选或勾选多条会把按钮置灰并提示，适合工具栏编辑/删除/新增下级。
              </div>
            </el-form-item>
            <el-form-item
              v-if="effectiveType(row) === 'create'"
              label="新增时从勾选行预填 seedFromSelection"
              class="full-span"
            >
              <KeyValueEditor
                v-model="row.seedFromSelection"
                key-placeholder="表单字段，如 parentId"
                value-placeholder="勾选行字段，如 id"
              />
              <div class="field-hint">
                键是表单字段、值是勾选行的字段。例如新增下级：parentId ← id、orgType ←
                orgType；配了它，新增动作会要求先勾选一行。
              </div>
            </el-form-item>
          </div>
        </div>

        <!-- 新增/编辑：弹窗与表单 -->
        <template v-if="needsDialogForm(row)">
          <div class="action-section">
            <div class="action-section-head">
              <div class="action-section-title">弹窗与表单</div>
              <el-button text type="primary" size="small" @click="materializeDialog(row)">
                复制页面默认值
              </el-button>
            </div>
            <div class="form-grid">
              <el-form-item label="弹窗表单 formKey" class="full-span">
                <el-select
                  v-model="row.formKey"
                  size="small"
                  filterable
                  allow-create
                  clearable
                  :loading="optionLoading"
                  :placeholder="formKeyPlaceholder(row)"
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
                  留空跟随页面默认：{{
                    dialog.formKey || '未设置'
                  }}；新增和编辑可以各选一张不同的表单。
                </div>
                <div v-if="optionError" class="field-hint">{{ optionError }}</div>
              </el-form-item>
              <el-form-item label="弹窗标题 title">
                <el-input
                  v-model="row.dialogTitle"
                  size="small"
                  :placeholder="dialogTitlePlaceholder(row)"
                />
              </el-form-item>
              <el-form-item label="弹窗宽度 width">
                <el-input
                  v-model="row.dialogWidth"
                  size="small"
                  :placeholder="dialogWidthPlaceholder(row)"
                />
              </el-form-item>
              <el-form-item label="提交按钮 submitText">
                <el-input
                  v-model="row.dialogSubmitText"
                  size="small"
                  :placeholder="`跟随默认：${dialog.submitText || '保存'}`"
                />
              </el-form-item>
              <el-form-item label="取消按钮 cancelText">
                <el-input
                  v-model="row.dialogCancelText"
                  size="small"
                  :placeholder="`跟随默认：${dialog.cancelText || '取消'}`"
                />
              </el-form-item>
              <el-form-item label="成功提示 successMessage" class="full-span">
                <el-input
                  v-model="row.dialogSuccessMessage"
                  size="small"
                  :placeholder="successPlaceholder(row)"
                />
              </el-form-item>
              <el-form-item label="提交后刷新 reloadAfterSubmit">
                <el-select
                  v-model="row.dialogReloadAfterSubmit"
                  size="small"
                  clearable
                  :placeholder="reloadPlaceholder"
                >
                  <el-option :value="true" label="刷新列表" />
                  <el-option :value="false" label="不刷新" />
                </el-select>
              </el-form-item>
            </div>
          </div>
        </template>

        <!-- 独立表单 actionType=form -->
        <div v-if="effectiveType(row) === 'form'" class="action-section">
          <div class="action-section-title">独立表单</div>
          <div class="form-grid">
            <el-form-item label="表单 formKey" class="full-span">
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
          </div>
        </div>

        <!-- 新增/编辑/删除/批量删除：提交接口 -->
        <template v-if="needsSubmit(row)">
          <div class="action-section">
            <div class="action-section-head">
              <div class="action-section-title">提交接口</div>
              <el-button
                v-if="hasDefaultSubmit(row)"
                text
                type="primary"
                size="small"
                @click="materializeSubmit(row)"
              >
                复制页面默认值
              </el-button>
            </div>
            <div class="form-grid">
              <el-form-item label="接口 api" class="full-span">
                <el-input v-model="row.submitApi" size="small" :placeholder="apiPlaceholder(row)" />
                <div v-if="hasDefaultSubmit(row)" class="field-hint">
                  留空跟随页面默认：{{ effectiveApi(row) }}（{{ effectiveMethod(row) }}）；
                  必须是站内相对路径，编辑/删除可用 {id} 占位。
                </div>
                <div v-else class="field-hint">
                  必须是站内相对路径；行内动作可用 {id} 或 {字段名} 占位。
                </div>
              </el-form-item>
              <el-form-item label="请求方法 method">
                <el-select
                  v-model="row.submitMethod"
                  size="small"
                  clearable
                  :disabled="effectiveType(row) === 'download'"
                  :placeholder="methodPlaceholder(row)"
                >
                  <el-option
                    v-if="effectiveType(row) === 'download'"
                    value="GET"
                    label="GET(下载固定)"
                  />
                  <template v-else>
                    <el-option v-if="effectiveType(row) === 'request'" value="GET" label="GET" />
                    <el-option value="POST" label="POST" />
                    <el-option value="PUT" label="PUT" />
                    <el-option value="DELETE" label="DELETE" />
                  </template>
                </el-select>
              </el-form-item>
              <el-form-item
                v-if="effectiveType(row) === 'download'"
                label="保存文件名 fileName"
                class="full-span"
              >
                <el-input
                  v-model="row.submitFileName"
                  size="small"
                  placeholder="留空取页面展示字段（displayField）；支持 {name}"
                />
              </el-form-item>
              <el-form-item
                v-if="effectiveType(row) === 'batch-delete'"
                label="批量 id 字段 idsField"
              >
                <el-input
                  v-model="row.submitIdsField"
                  size="small"
                  :placeholder="`跟随默认：${crud.batchDeleteIdsField || 'ids'}`"
                />
              </el-form-item>
              <el-form-item
                v-if="['delete', 'batch-delete', 'request'].includes(effectiveType(row))"
                label="确认框标题 confirmTitle"
              >
                <el-input
                  v-model="row.confirmTitle"
                  size="small"
                  placeholder="留空=删除确认/批量删除确认/操作确认"
                />
              </el-form-item>
              <el-form-item
                v-if="['delete', 'batch-delete', 'request'].includes(effectiveType(row))"
                label="确认正文 confirmMessage"
                class="full-span"
              >
                <el-input
                  v-model="row.confirmMessage"
                  size="small"
                  placeholder="支持 {name} 与 {Resource}；request 两项都留空则直接执行"
                />
              </el-form-item>
              <template v-if="effectiveType(row) === 'request'">
                <el-form-item label="成功提示 successMessage" class="full-span">
                  <el-input
                    v-model="row.successMessage"
                    size="small"
                    placeholder="支持 {result}（响应 data）、{name}；留空=「{按钮文案}成功」"
                  />
                </el-form-item>
                <el-form-item label="成功后刷新 reloadAfterSubmit">
                  <el-select
                    v-model="row.submitReloadAfterSubmit"
                    size="small"
                    clearable
                    placeholder="跟随默认：刷新"
                  >
                    <el-option :value="true" label="刷新列表" />
                    <el-option :value="false" label="不刷新" />
                  </el-select>
                </el-form-item>
              </template>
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
                    :placeholder="fieldsPlaceholder(row)"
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
            </div>
            <div v-if="effectiveType(row) === 'delete'" class="field-hint">
              工具栏删除按勾选行走批量通道；行内删除只作用于当前行。
            </div>
            <div v-if="effectiveType(row) === 'batch-delete'" class="field-hint">
              需要同时在「页面设置」打开「可多选 selectable」，否则页面上没有勾选框。
            </div>
            <div v-if="effectiveType(row) === 'download'" class="field-hint">
              按行取 {id} 拼路径并另存为；工具栏下载需先勾选且只勾选一条。
            </div>
            <div v-if="effectiveType(row) === 'request'" class="field-hint">
              路径不含占位时工具栏直接执行；含 {id} 时需勾选一条。配了确认标题或正文才弹确认。
            </div>
          </div>
        </template>

        <!-- 启用/停用：接口是全局共用的一份 -->
        <div v-if="effectiveType(row) === 'toggle-status'" class="action-section">
          <div class="action-section-title">启用/停用接口</div>
          <div class="field-hint">
            所有启停按钮共用这一份接口；地址 = 接口根路径 + 路径，留空使用默认值。
          </div>
          <div class="form-grid">
            <el-form-item label="路径 status.path" class="full-span">
              <el-input v-model="crud.status.path" size="small" placeholder="留空=/{id}/status" />
            </el-form-item>
            <el-form-item label="请求方法 method">
              <el-select v-model="crud.status.method" size="small" clearable placeholder="留空=PUT">
                <el-option value="PUT" label="PUT" />
                <el-option value="POST" label="POST" />
              </el-select>
            </el-form-item>
            <el-form-item label="状态字段 field">
              <el-input v-model="crud.status.field" size="small" placeholder="留空=status" />
            </el-form-item>
            <el-form-item label="启用值 activeValue">
              <el-input v-model="crud.status.activeValue" size="small" placeholder="留空=active" />
            </el-form-item>
            <el-form-item label="停用值 inactiveValue">
              <el-input
                v-model="crud.status.inactiveValue"
                size="small"
                placeholder="留空=disabled"
              />
            </el-form-item>
            <el-form-item label="实际请求" class="full-span">
              <span class="field-hint">{{ statusRequestHint }}</span>
            </el-form-item>
          </div>
        </div>
      </div>
    </div>

    <div v-if="actions.length" class="action-editor-footer">
      <el-button size="small" @click="addCustom">+ 添加自定义按钮</el-button>
      <span class="field-hint">自定义按钮的 action 必须与页面代码注册的动作名一致。</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { permissionGroups } from '@cornerstone/core/constants/permissionLabels'
import { fetchFormConfigOptions } from '@cornerstone/core/api/system'
import type { FormConfigOption } from '@cornerstone/core/api/system'
import {
  ACTION_BUTTON_TYPE_OPTIONS,
  ACTION_POSITION_OPTIONS,
  ACTION_TYPE_OPTIONS,
  type ActionRow,
  type CrudState,
  type DialogShellState,
  type FormFieldRow,
} from './types'
import KeyValueEditor from './KeyValueEditor.vue'

const actions = defineModel<ActionRow[]>({ required: true })
const crud = defineModel<CrudState>('crud', { required: true })

const props = withDefaults(
  defineProps<{
    /** formKey → 该弹窗表单的字段候选 */
    formFieldsByKey?: Record<string, FormFieldRow[]>
    /** 页面默认弹窗表单的字段候选（动作没单独选表单时使用） */
    defaultFormFields?: FormFieldRow[]
    /** 页面默认弹窗，用于在卡片里显示「跟随默认」的实际值 */
    dialog: DialogShellState
    /** 分页接口，用于推导默认接口根路径 */
    endpoint?: string
  }>(),
  {
    formFieldsByKey: () => ({}),
    defaultFormFields: () => [],
    endpoint: '',
  }
)

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

/** 常用动作预设：点一下生成一张完整卡片，用户再改文案/选表单 */
const ACTION_PRESETS = [
  { type: 'create', label: '新增', actionBase: 'create', buttonLabel: '新增', position: 'toolbar' },
  { type: 'edit', label: '编辑', actionBase: 'edit', buttonLabel: '编辑', position: 'row' },
  { type: 'delete', label: '删除', actionBase: 'delete', buttonLabel: '删除', position: 'row' },
  {
    type: 'batch-delete',
    label: '批量删除',
    actionBase: 'batch-delete',
    buttonLabel: '批量删除',
    position: 'toolbar',
  },
  {
    type: 'toggle-status',
    label: '启用/停用',
    actionBase: 'toggle-status',
    buttonLabel: '启用/停用',
    position: 'row',
  },
  { type: 'form', label: '独立表单', actionBase: 'form', buttonLabel: '打开表单', position: 'row' },
  {
    type: 'download',
    label: '下载/导出',
    actionBase: 'download',
    buttonLabel: '下载',
    position: 'row',
  },
  {
    type: 'request',
    label: '接口操作',
    actionBase: 'request',
    buttonLabel: '执行操作',
    position: 'toolbar',
  },
]

const ACTION_TYPE_LABELS: Record<string, string> = {
  create: '新增',
  edit: '编辑',
  delete: '删除',
  'batch-delete': '批量删除',
  'toggle-status': '启用/停用',
  form: '独立表单',
  download: '下载/导出',
  request: '接口操作',
  custom: '自定义',
}

const ACTION_TYPE_TAG: Record<string, TagType> = {
  create: 'success',
  edit: 'primary',
  delete: 'danger',
  'batch-delete': 'warning',
  'toggle-status': 'info',
  form: 'primary',
  download: 'success',
  request: 'warning',
  custom: 'info',
}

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

/** 未选 actionType 时按 custom 处理，与运行时 parseActions 的缺省值一致 */
function effectiveType(row: ActionRow): string {
  return row.actionType || 'custom'
}

function actionTypeLabel(value: string) {
  return ACTION_TYPE_LABELS[value] ?? value
}

function actionTypeTagType(value: string): TagType {
  return ACTION_TYPE_TAG[value] ?? 'info'
}

function positionLabel(value: string) {
  return value === 'row' ? '行内' : '工具栏'
}

/** create/edit 打开列表弹窗表单；form 打开独立表单；其余动作不绑定表单 */
function needsDialogForm(row: ActionRow): boolean {
  const type = effectiveType(row)
  return type === 'create' || type === 'edit'
}

/** 这些动作支持动作级提交接口覆盖 */
function needsSubmit(row: ActionRow): boolean {
  return ['create', 'edit', 'delete', 'batch-delete', 'download', 'request'].includes(
    effectiveType(row)
  )
}

/** 只有这些动作能按资源约定推导出默认接口,download/request 必须手填 */
function hasDefaultSubmit(row: ActionRow): boolean {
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

/* ---------------- 默认值推导 ---------------- */

/** 接口根路径：crud.base 优先，否则用分页接口去掉末尾 /page */
const basePath = computed(() => {
  const base = crud.value.base?.trim()
  if (base) {
    return base
  }
  const endpoint = props.endpoint?.trim() ?? ''
  return endpoint ? endpoint.replace(/\/page\/?$/, '') : ''
})

function joinPath(base: string, path: string | undefined) {
  const tail = path?.trim() ?? ''
  if (!base) {
    return tail
  }
  if (!tail) {
    return base
  }
  return `${base.replace(/\/+$/, '')}/${tail.replace(/^\/+/, '')}`
}

function defaultApiFor(type: string) {
  if (!basePath.value) {
    return ''
  }
  switch (type) {
    case 'create':
      return joinPath(basePath.value, crud.value.createPath)
    case 'edit':
      return joinPath(basePath.value, crud.value.updatePath || '/{id}')
    case 'delete':
      return joinPath(basePath.value, crud.value.deletePath || '/{id}')
    case 'batch-delete':
      return joinPath(basePath.value, crud.value.batchDeletePath || '/batch-delete')
    default:
      return ''
  }
}

function defaultMethodFor(type: string) {
  switch (type) {
    case 'create':
    case 'batch-delete':
      return 'POST'
    case 'edit':
      return 'PUT'
    case 'delete':
      return 'DELETE'
    case 'toggle-status':
      return 'PUT'
    case 'download':
      return 'GET'
    default:
      return 'POST'
  }
}

function effectiveApi(row: ActionRow) {
  return row.submitApi?.trim() || defaultApiFor(effectiveType(row)) || '（未配置）'
}

function effectiveMethod(row: ActionRow) {
  return row.submitMethod?.trim() || defaultMethodFor(effectiveType(row))
}

function effectiveFields(row: ActionRow) {
  if (row.submitFields?.length) {
    return row.submitFields
  }
  const type = effectiveType(row)
  if (type === 'create') {
    return crud.value.create.fields
  }
  if (type === 'edit') {
    return crud.value.update.fields
  }
  return []
}

function effectiveFormKey(row: ActionRow) {
  return row.formKey?.trim() || props.dialog.formKey?.trim() || ''
}

function effectiveDialogTitle(row: ActionRow) {
  const type = effectiveType(row)
  return (
    row.dialogTitle?.trim() ||
    (type === 'create' ? props.dialog.createTitle : props.dialog.editTitle)?.trim() ||
    (type === 'create' ? '新增' : '编辑')
  )
}

function effectiveSuccessMessage(row: ActionRow) {
  const type = effectiveType(row)
  return (
    row.dialogSuccessMessage?.trim() ||
    (type === 'create' ? props.dialog.createMessage : props.dialog.updateMessage)?.trim() ||
    ''
  )
}

function apiPlaceholder(row: ActionRow) {
  const type = effectiveType(row)
  if (type === 'download') {
    return '如 /system/files/{id}/content'
  }
  if (type === 'request') {
    return '如 /system/files/cleanup-orphans'
  }
  return `跟随页面默认：${effectiveApi(row)}`
}

function methodPlaceholder(row: ActionRow) {
  return `跟随默认：${effectiveMethod(row)}`
}

function fieldsPlaceholder(row: ActionRow) {
  const fields = effectiveFields(row)
  return fields.length ? `跟随默认：${fields.join('、')}` : '留空=提交全部表单字段'
}

function formKeyPlaceholder(row: ActionRow) {
  return `跟随页面默认：${effectiveFormKey(row) || '未设置'}`
}

function dialogTitlePlaceholder(row: ActionRow) {
  return `跟随默认：${effectiveDialogTitle(row)}`
}

function dialogWidthPlaceholder(row: ActionRow) {
  return `跟随默认：${row.dialogWidth?.trim() || props.dialog.width || '640px'}`
}

function successPlaceholder(row: ActionRow) {
  return `跟随默认：${effectiveSuccessMessage(row) || '未设置'}`
}

const reloadPlaceholder = computed(
  () => `跟随默认：${props.dialog.reloadAfterSubmit ? '刷新' : '不刷新'}`
)

const statusRequestHint = computed(() => {
  const status = crud.value.status
  const path = status.path?.trim() || '/{id}/status'
  const method = (status.method?.trim() || 'PUT').toUpperCase()
  const field = status.field?.trim() || 'status'
  const active = status.activeValue?.trim() || 'active'
  const inactive = status.inactiveValue?.trim() || 'disabled'
  const url = joinPath(basePath.value, path) || path
  return `${method} ${url}；请求体 {"${field}":"${active}"} / {"${field}":"${inactive}"}`
})

function summary(row: ActionRow) {
  const type = effectiveType(row)
  if (type === 'create' || type === 'edit') {
    return `表单：${effectiveFormKey(row) || '未选'} · ${effectiveMethod(row)} ${effectiveApi(row)}`
  }
  if (['delete', 'batch-delete', 'download', 'request'].includes(type)) {
    return `${effectiveMethod(row)} ${effectiveApi(row)}`
  }
  if (type === 'toggle-status') {
    const status = crud.value.status
    return `${(status.method?.trim() || 'PUT').toUpperCase()} ${joinPath(
      basePath.value,
      status.path?.trim() || '/{id}/status'
    )}`
  }
  if (type === 'form') {
    return `表单：${row.formKey || '未选'}`
  }
  return row.action || '未填写动作名'
}

/** 把页面默认弹窗复制到当前动作，之后这个按钮不再跟随页面默认 */
function materializeDialog(row: ActionRow) {
  if (!needsDialogForm(row)) {
    return
  }
  const type = effectiveType(row)
  row.formKey = row.formKey?.trim() || props.dialog.formKey?.trim() || undefined
  row.dialogTitle = row.dialogTitle?.trim() || effectiveDialogTitle(row)
  row.dialogWidth = row.dialogWidth?.trim() || props.dialog.width?.trim() || undefined
  row.dialogSubmitText =
    row.dialogSubmitText?.trim() || props.dialog.submitText?.trim() || undefined
  row.dialogCancelText =
    row.dialogCancelText?.trim() || props.dialog.cancelText?.trim() || undefined
  row.dialogSuccessMessage =
    row.dialogSuccessMessage?.trim() || effectiveSuccessMessage(row) || undefined
  row.dialogReloadAfterSubmit = row.dialogReloadAfterSubmit ?? props.dialog.reloadAfterSubmit
  ElMessage.success(
    type === 'create' ? '已把页面默认新增弹窗复制到本操作' : '已把页面默认编辑弹窗复制到本操作'
  )
}

/** 把页面默认接口复制到当前动作，之后这个按钮不再跟随页面默认 */
function materializeSubmit(row: ActionRow) {
  const type = effectiveType(row)
  if (!needsSubmit(row)) {
    return
  }
  row.submitApi = row.submitApi?.trim() || defaultApiFor(type) || undefined
  row.submitMethod = row.submitMethod?.trim() || defaultMethodFor(type)
  if (type === 'batch-delete') {
    row.submitIdsField =
      row.submitIdsField?.trim() || crud.value.batchDeleteIdsField?.trim() || 'ids'
  }
  if (type === 'create' || type === 'edit') {
    const rule = type === 'create' ? crud.value.create : crud.value.update
    row.submitFields = row.submitFields?.length ? row.submitFields : [...rule.fields]
    row.submitTrim = row.submitTrim?.length ? row.submitTrim : [...rule.trim]
    row.submitEmptyToNull = row.submitEmptyToNull?.length
      ? row.submitEmptyToNull
      : [...rule.emptyToNull]
  }
  ElMessage.success('已把页面默认接口复制到本操作')
}

/* ---------------- 卡片操作 ---------------- */

let nextRowKey = 1
const rowKeys = new WeakMap<object, number>()

function rowKeyOf(row: ActionRow) {
  let key = rowKeys.get(row)
  if (key === undefined) {
    key = nextRowKey++
    rowKeys.set(row, key)
  }
  return key
}

/** 卡片展开状态：第一张默认打开，其余默认收起；展开后仍可在卡片里看到全部配置 */
const openState = reactive<Record<number, boolean>>({})

function isOpen(row: ActionRow, index: number) {
  return openState[rowKeyOf(row)] ?? index === 0
}

function toggle(row: ActionRow, index: number) {
  openState[rowKeyOf(row)] = !isOpen(row, index)
}

function expandAll() {
  for (const row of actions.value) {
    openState[rowKeyOf(row)] = true
  }
}

function collapseAll() {
  for (const row of actions.value) {
    openState[rowKeyOf(row)] = false
  }
}

function uniqueAction(base: string) {
  const used = new Set(actions.value.map((row) => row.action.trim()).filter(Boolean))
  if (!used.has(base)) {
    return base
  }
  let index = 2
  while (used.has(`${base}-${index}`)) {
    index += 1
  }
  return `${base}-${index}`
}

function addPreset(preset: (typeof ACTION_PRESETS)[number]) {
  const row: ActionRow = {
    action: uniqueAction(preset.actionBase),
    label: preset.buttonLabel,
    position: preset.position,
    actionType: preset.type,
    submitFields: [],
    submitTrim: [],
    submitEmptyToNull: [],
  }
  actions.value.push(row)
  const added = actions.value[actions.value.length - 1]
  if (added) {
    openState[rowKeyOf(added)] = true
  }
}

function addCustom() {
  const row: ActionRow = {
    action: uniqueAction('custom'),
    label: '自定义按钮',
    position: 'row',
    actionType: 'custom',
    submitFields: [],
    submitTrim: [],
    submitEmptyToNull: [],
  }
  actions.value.push(row)
  const added = actions.value[actions.value.length - 1]
  if (added) {
    openState[rowKeyOf(added)] = true
  }
}

function duplicate(row: ActionRow) {
  const index = actions.value.indexOf(row)
  if (index < 0) {
    return
  }
  const copy = JSON.parse(JSON.stringify(row)) as ActionRow
  actions.value.splice(index + 1, 0, copy)
  const added = actions.value[index + 1]
  if (added) {
    openState[rowKeyOf(added)] = true
  }
}

function remove(row: ActionRow) {
  const index = actions.value.indexOf(row)
  if (index >= 0) {
    actions.value.splice(index, 1)
  }
}

function move(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= actions.value.length) {
    return
  }
  const [row] = actions.value.splice(index, 1)
  actions.value.splice(target, 0, row)
}

onMounted(() => {
  void ensureOptions()
})
</script>

<style scoped src="./editor.css"></style>
