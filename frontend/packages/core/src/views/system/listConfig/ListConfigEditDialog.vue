<template>
  <el-dialog
    v-model="visible"
    :title="dialogMode === 'create' ? '新增列表配置' : '编辑列表配置'"
    fullscreen
    class="list-config-dialog"
  >
    <el-alert
      v-if="formError"
      :title="formError"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <!-- 从现有配置复制(仅新增模式) -->
    <div v-if="dialogMode === 'create'" class="copy-source">
      <span class="copy-source-label">从现有配置复制(推荐新手直接复制改):</span>
      <el-select
        v-model="copySourceCode"
        clearable
        filterable
        placeholder="选择要复制的页面配置"
        style="flex: 1; min-width: 260px"
      >
        <el-option
          v-for="item in copySourceOptions"
          :key="item.id"
          :label="`${item.resourceName}(${item.resourceCode})`"
          :value="item.id"
        />
      </el-select>
      <el-button :disabled="!copySourceCode" @click="copyFromExisting">复制</el-button>
    </div>

    <el-form
      ref="formRef"
      :model="listConfigForm"
      :rules="listConfigRules"
      label-position="top"
      class="education-form"
      scroll-to-error
      @submit.prevent
    >
      <!-- 基本信息:横排紧凑条,节省纵向空间给配置编辑 -->
      <div class="config-meta-bar">
        <el-form-item
          v-if="dialogMode === 'create'"
          label="资源编码"
          prop="resourceCode"
          class="meta-item meta-code"
        >
          <el-input
            v-model="listConfigForm.resourceCode"
            placeholder="如 system-users,建后不可改"
          />
        </el-form-item>
        <el-form-item label="资源名称" prop="resourceName" class="meta-item">
          <el-input v-model="listConfigForm.resourceName" maxlength="64" placeholder="如 用户管理" />
        </el-form-item>
        <el-form-item label="所属菜单" class="meta-item meta-menu">
          <el-tree-select
            v-model="listConfigForm.menuCode"
            :data="menuSelectTreeData"
            node-key="value"
            :props="{ label: 'label', children: 'children', disabled: 'disabled' }"
            clearable
            filterable
            default-expand-all
            :render-after-expand="false"
            placeholder="选择对应的菜单页面"
            style="width: 220px"
          />
        </el-form-item>
        <el-form-item label="分页接口路径" prop="endpoint" class="meta-item meta-endpoint">
          <el-input
            v-model="listConfigForm.endpoint"
            maxlength="128"
            placeholder="如 /system/users/page"
          />
        </el-form-item>
        <el-form-item label="每页条数" class="meta-item meta-small">
          <el-input-number v-model="listConfigForm.pageSize" :min="1" :max="1000" />
        </el-form-item>
        <el-form-item label="状态" class="meta-item meta-small">
          <el-select v-model="listConfigForm.status">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注" class="meta-item meta-remark">
          <el-input v-model="listConfigForm.remark" maxlength="500" placeholder="选填" />
        </el-form-item>
      </div>

      <!-- 配置分区编辑:一级页签,不再套二级页签 -->
      <el-tabs v-model="activeEditTab" class="editor-tabs" @tab-change="onEditTabChange">
        <el-tab-pane label="表格列" name="columns">
          <div class="editor-block-desc tab-pane-desc">
            这个页面显示哪些列，以及每列的标题、渲染方式、宽度与统计。常用项直接在表格里改，
            其余点「更多」展开；顶部预览按当前配置实时渲染。
          </div>
          <ColumnEditor v-model="formState.columns" :endpoint="listConfigForm.endpoint" :paged="formState.page.paged" />
        </el-tab-pane>

        <el-tab-pane label="查询条件" name="query">
          <div class="editor-block-desc tab-pane-desc">
            列表上方的筛选控件,不填则列表不带筛选栏。
          </div>
          <QueryEditor v-model="formState.query" />
        </el-tab-pane>

        <el-tab-pane label="页面设置" name="page">
          <div class="editor-block-desc tab-pane-desc">
            页面级行为：分页、多选、查询协议、默认排序与页面文案。
          </div>
          <ShellEditor
            v-model:page="formState.page"
            v-model:dialog="formState.dialog"
            mode="page"
            :columns="formState.columns"
          />
        </el-tab-pane>

        <el-tab-pane label="通用查询" name="genericQuery">
          <div class="editor-block-desc tab-pane-desc">
            简单单表列表可改走统一查询接口：填了查询表后，分页接口路径必须改为
            {{ genericQueryEndpointHint }}；三项都留空表示不走通用查询。
          </div>
          <div class="generic-query-editor">
            <el-form-item label="查询表名（query_table）">
              <el-input
                v-model="listConfigForm.queryTable"
                maxlength="64"
                placeholder="选填，后端实体表名，如 jp_campus"
              />
              <div class="generic-query-hint">
                必须是后端已注册 Mapper 的实体 @TableName 物理表名（小写字母、数字、下划线）；
                填错时保存不会报错，打开列表页才提示“未配置通用查询表”。
              </div>
            </el-form-item>
            <el-form-item label="数据范围资源键（data_scope_resource_key）">
              <el-input
                v-model="listConfigForm.dataScopeResourceKey"
                maxlength="64"
                placeholder="选填，如 jp_campus；须先填查询表名"
              />
              <div class="generic-query-hint">
                填写后按该资源键做数据范围收窄；为空表示不做数据范围。
              </div>
            </el-form-item>
            <el-form-item label="查询元数据 JSON（query_meta_json）">
              <el-input
                v-model="listConfigForm.queryMetaJson"
                type="textarea"
                :rows="6"
                placeholder='选填，如 {"fixedFilters":[{"type":"ORG_SCOPE"}],"defaultSorts":[{"field":"sortNo","order":"asc"}]}'
              />
              <div class="generic-query-hint">
                支持 legacyEndpoint（旧接口路径）、fixedFilters（ORG_SCOPE / PARAM_EQ）、
                defaultSorts（最多 5 列）、preGuard（前置校验 hook key），留空即不配置。
              </div>
            </el-form-item>
          </div>
        </el-tab-pane>

        <el-tab-pane label="操作" name="operations">
          <div class="editor-block-desc tab-pane-desc">
            这个页面能做什么：左侧表格一行一个按钮，文案、动作名、位置、点击行为、样式与功能键直接在表格里改；
            选中一行，右侧同屏配置这个按钮的专属项与规则，顶部预览按当前配置模拟工具栏与行内操作列。
          </div>
          <ActionEditor
            v-model="formState.actions"
            v-model:crud="formState.crud"
            :dialog="formState.dialog"
            :endpoint="listConfigForm.endpoint"
            :feature-options="actionFeatureOptions"
            :form-payload-state-by-key="dialogFormPayloadState"
            :selectable="formState.page.selectable"
          />

          <el-collapse class="defaults-collapse">
            <el-collapse-item name="defaults">
              <template #title>
                <span class="defaults-collapse-title">
                  高级：页面默认值（仅按钮行留空时兜底）
                </span>
              </template>
              <el-alert
                type="info"
                :closable="false"
                show-icon
                class="education-alert"
                title="普通页面只需要配上面的按钮表格"
              >
                新增/编辑按钮行里填了表单或接口，就以按钮行为准；按钮行留空时才回落到这里的
                默认弹窗与接口根路径。提交字段已移到「表单配置 → 提交字段」，
                这里只保留接口路径；旧配置里的 crud_json.payload 仍兼容读取。
              </el-alert>
              <ShellEditor
                v-model:page="formState.page"
                v-model:dialog="formState.dialog"
                mode="dialog"
                :columns="formState.columns"
              />
              <CrudEditor v-model="formState.crud" />
            </el-collapse-item>
          </el-collapse>
        </el-tab-pane>

        <el-tab-pane label="JSON 编辑" name="json">
          <JsonModePanel
            v-model:columns="jsonText.columns"
            v-model:query="jsonText.query"
            v-model:actions="jsonText.actions"
            v-model:page="jsonText.page"
            v-model:dialog="jsonText.dialog"
            v-model:crud="jsonText.crud"
          />
        </el-tab-pane>
      </el-tabs>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">
        {{ dialogMode === 'create' ? '创建配置' : '保存编辑' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import ColumnEditor from '@cornerstone/core/components/ListConfigEditor/ColumnEditor.vue'
import QueryEditor from '@cornerstone/core/components/ListConfigEditor/QueryEditor.vue'
import ActionEditor from '@cornerstone/core/components/ListConfigEditor/ActionEditor.vue'
import ShellEditor from '@cornerstone/core/components/ListConfigEditor/ShellEditor.vue'
import CrudEditor from '@cornerstone/core/components/ListConfigEditor/CrudEditor.vue'
import JsonModePanel from '@cornerstone/core/components/ListConfigEditor/JsonModePanel.vue'
import { parseFormSurfaceConfig } from '@cornerstone/core/components/ConfigurableFormSurface/types'
import {
  createBlankFormState,
  type ListConfigFormState,
} from '@cornerstone/core/components/ListConfigEditor/types'
import { createListConfig, fetchListConfigDetail, fetchListConfigOptions, updateListConfig } from '@cornerstone/core/api/system'
import type { FeaturePage, ListConfigOption, ListConfigSummary } from '@cornerstone/core/api/system'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import {
  formStateToJsonTexts,
  jsonTextsFromKeys,
  parseJsonTextsToFormState,
  validateGenericQueryInput,
  validateJsonTexts,
} from '@cornerstone/core/views/system/listConfig/listConfigJson'
import { toMessage, trimToUndefined, useStatusOptions } from '@cornerstone/core/views/system/shared'

/**
 * 列表配置的全屏编辑弹窗：基本信息条 + 六个配置分区页签（表格列/查询条件/页面设置/
 * 通用查询/操作/JSON 编辑）。
 *
 * <p>从 ListConfigManagementView.vue 拆出。由父级 v-if 控制挂载，打开即重置草稿；
 * 可视化状态与 JSON 文本的互转在 listConfigJson.ts。保存成功后 emit saved，
 * 由列表页负责刷新右表与左树徽标。</p>
 */

const props = defineProps<{
  mode: 'create' | 'edit'
  sourceRow: ListConfigSummary | null
  /** 新增时预选的所属菜单编码（从左侧页面节点「为该菜单新增配置」进来） */
  presetMenuCode?: string
  menuSelectTreeData: Array<Record<string, unknown>>
  featurePages: FeaturePage[]
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'saved'): void
}>()

const listConfigStore = useListConfigStore()
const formConfigStore = useFormConfigStore()
const statusOptions = useStatusOptions()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})

const dialogMode = computed(() => props.mode)
const formError = ref('')
const submitting = ref(false)

/** 顶级编辑分区:表格列 / 查询条件 / 页面设置 / 通用查询 / 操作 / JSON */
type EditTab = 'columns' | 'query' | 'page' | 'genericQuery' | 'operations' | 'json'
const activeEditTab = ref<EditTab>('columns')
/** 可视化状态(表单模式的工作副本;JSON 模式是权威数据) */
const formState = ref<ListConfigFormState>(createBlankFormState())
/** JSON 文本(提交数据的权威来源;form → json 切换时由 formState 序列化) */
const jsonText = reactive({
  columns: '',
  query: '',
  actions: '',
  page: '',
  dialog: '',
  crud: '',
})

const listConfigForm = reactive({
  resourceCode: '',
  resourceName: '',
  menuCode: '',
  endpoint: '',
  queryTable: '',
  dataScopeResourceKey: '',
  queryMetaJson: '',
  pageSize: 20,
  status: 'active',
  remark: '',
})

/** formKey → 该表单是否已接管提交字段（config_json.submit.payload 是否存在） */
const dialogFormPayloadState = ref<Record<string, boolean>>({})

/** 收集页面默认表单 + 所有动作引用的表单,判断各自是否接管提交字段 */
async function loadDialogFormPayloadState() {
  const keys = new Set<string>()
  const defaultKey = formState.value.dialog.formKey?.trim()
  if (defaultKey) {
    keys.add(defaultKey)
  }
  for (const action of formState.value.actions) {
    const key = action.formKey?.trim()
    if (key) {
      keys.add(key)
    }
  }
  await Promise.all(
    [...keys].map(async (key) => {
      if (key in dialogFormPayloadState.value) {
        return
      }
      try {
        const definition = await formConfigStore.getDefinition(key)
        if (!definition) {
          return
        }
        const parsed = parseFormSurfaceConfig(definition.configJson, definition.formName)
        dialogFormPayloadState.value = {
          ...dialogFormPayloadState.value,
          [key]: Boolean(parsed.submitPayload),
        }
      } catch {
        // 表单加载失败不阻断列表配置编辑，这里按「未接管」展示
      }
    })
  )
}

watch(
  () =>
    [formState.value.dialog.formKey, ...formState.value.actions.map((action) => action.formKey)]
      .map((key) => key?.trim() ?? '')
      .join('|'),
  () => void loadDialogFormPayloadState()
)

const formRef = ref<FormInstance | null>(null)

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const listConfigRules: FormRules = {
  resourceCode: [
    {
      // required 只负责标签红星；真正的判定在 validator 里，因为编辑时这一格不渲染、不该拦
      required: true,
      validator: (_rule, value: string, callback) => {
        if (dialogMode.value === 'create' && !(value ?? '').trim()) {
          callback(new Error('请填写资源编码'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  resourceName: [{ required: true, whitespace: true, message: '请填写资源名称', trigger: 'blur' }],
  endpoint: [{ required: true, whitespace: true, message: '请填写分页接口路径', trigger: 'blur' }],
}

const copySourceCode = ref('')
/** 「从现有配置复制」的下拉:打开弹窗才拉,只查编码/名称/归属/状态,不含 JSON */
const copySourceOptions = ref<ListConfigOption[]>([])

/** 「通用查询」页签提示里的资源编码前缀：编辑态取已保存的资源编码，新增态取表单输入 */
const genericQueryResourceCode = computed(() =>
  dialogMode.value === 'create'
    ? listConfigForm.resourceCode.trim() || '{资源编码}'
    : props.sourceRow?.resourceCode || listConfigForm.resourceCode.trim() || '{资源编码}'
)
const genericQueryEndpointHint = computed(
  () =>
    `/system/lists/${genericQueryResourceCode.value}/page 或 /system/lists/${genericQueryResourceCode.value}/list`
)

/**
 * 操作页签的功能键选项：只列当前页面启用中的功能。
 * 按钮显隐按功能授权（auth.hasFeature），后端保存时也会校验功能必须属于该页面。
 */
const actionFeatureOptions = computed(() => {
  const menuCode = listConfigForm.menuCode?.trim()
  if (!menuCode) {
    return []
  }
  const page = props.featurePages.find((item) => item.menuCode === menuCode)
  return (page?.features || [])
    .filter((feature) => feature.status === 'active' && feature.featureKey)
    .map((feature) => ({ key: feature.featureKey, name: feature.featureName }))
})

/* ---------------- 可视化状态 ↔ JSON 文本 ---------------- */

/** 由可视化状态生成全部 JSON 文本(表单模式提交/切 JSON 模式前调用) */
function serializeFormStateToJson(state: ListConfigFormState) {
  Object.assign(jsonText, formStateToJsonTexts(state))
}

/** 由 JSON 文本解析为可视化状态(切表单模式前调用,调用方需确保 JSON 合法) */
function parseJsonToFormState() {
  formState.value = parseJsonTextsToFormState(jsonText)
  void loadDialogFormPayloadState()
}

/** 校验 jsonText 全部字段合法,返回 JSON 内容;非法则抛错 */
function validateJsonText() {
  return validateJsonTexts(jsonText)
}

/* ---------------- 打开 / 切换 / 复制 ---------------- */

function loadFormStateFromKeys(
  columnsJson: string,
  queryJson: string,
  actionsJson: string | null,
  pageJson: string | null,
  dialogJson: string | null,
  crudJson: string | null
) {
  Object.assign(
    jsonText,
    jsonTextsFromKeys(columnsJson, queryJson, actionsJson, pageJson, dialogJson, crudJson)
  )
  formState.value = parseJsonTextsToFormState(jsonText)
  void loadDialogFormPayloadState()
}

// 弹窗由父级 v-if 挂载，这里按 props 初始化一次草稿
if (props.mode === 'edit' && props.sourceRow) {
  const row = props.sourceRow
  listConfigForm.resourceCode = row.resourceCode
  listConfigForm.resourceName = row.resourceName
  listConfigForm.menuCode = row.menuCode ?? ''
  listConfigForm.endpoint = row.endpoint
  listConfigForm.queryTable = row.queryTable ?? ''
  listConfigForm.dataScopeResourceKey = row.dataScopeResourceKey ?? ''
  listConfigForm.queryMetaJson = row.queryMetaJson ?? ''
  listConfigForm.pageSize = row.pageSize ?? 20
  listConfigForm.status = row.status || 'active'
  listConfigForm.remark = row.remark || ''
  loadFormStateFromKeys(
    row.columnsJson,
    row.queryJson,
    row.actionsJson ?? null,
    row.pageJson ?? null,
    row.dialogJson ?? null,
    row.crudJson ?? null
  )
} else {
  // 新增默认也带一份空白 JSON 文本，JSON 页签直接可用
  listConfigForm.menuCode = props.presetMenuCode ?? ''
  serializeFormStateToJson(formState.value)
  jsonText.crud = ''
  void ensureCopySourceOptions()
}
void nextTick(() => formRef.value?.clearValidate())

/**
 * 复制源下拉按需加载:只拿编码/名称/状态,不再依赖全量配置列表;
 * 停用的配置也允许作为复制源(复制后自行启用)。
 */
async function ensureCopySourceOptions() {
  try {
    copySourceOptions.value = await fetchListConfigOptions()
  } catch {
    // 复制只是新增的便利入口,拉取失败不阻断手工配置
    copySourceOptions.value = []
  }
}

async function copyFromExisting() {
  const selected = copySourceOptions.value.find((item) => item.id === copySourceCode.value)
  if (!selected) {
    return
  }
  try {
    const source = await fetchListConfigDetail(selected.id)
    listConfigForm.resourceName = source.resourceName
    listConfigForm.endpoint = source.endpoint
    listConfigForm.queryTable = source.queryTable ?? ''
    listConfigForm.dataScopeResourceKey = source.dataScopeResourceKey ?? ''
    listConfigForm.queryMetaJson = source.queryMetaJson ?? ''
    listConfigForm.pageSize = source.pageSize ?? 20
    listConfigForm.status = source.status || 'active'
    listConfigForm.remark = source.remark || ''
    loadFormStateFromKeys(
      source.columnsJson,
      source.queryJson,
      source.actionsJson ?? null,
      source.pageJson ?? null,
      source.dialogJson ?? null,
      source.crudJson ?? null
    )
    ElMessage.success(
      source.queryTable
        ? `已复制「${source.resourceName}」的配置,通用查询也一并复制;改完记得重新起资源编码并同步通用查询接口路径`
        : `已复制「${source.resourceName}」的配置,改完记得重新起资源编码`
    )
  } catch (error) {
    ElMessage.error(toMessage(error, '复制配置失败'))
  }
}

/** 顶级分区切换:进入 JSON 前先把表单状态序列化成 JSON;从 JSON 切回先校验再解析,非法则拦在 JSON 分区 */
function onEditTabChange(tab: string | number) {
  const next = String(tab) as EditTab
  if (next === activeEditTab.value) {
    return
  }
  if (next === 'json') {
    serializeFormStateToJson(formState.value)
    activeEditTab.value = 'json'
    return
  }
  try {
    validateJsonText()
    parseJsonToFormState()
    activeEditTab.value = next
  } catch (error) {
    formError.value = toMessage(error, '切回表单分区失败,请先修正 JSON')
    activeEditTab.value = 'json'
  }
}

/* ---------------- 提交 ---------------- */

/**
 * 通用查询三项的保存前校验,口径对齐后端 ListConfigServiceImpl.validateGenericQuery;
 * 返回空串表示通过。
 */
function validateGenericQueryConfig(): string {
  const resourceCode =
    dialogMode.value === 'create'
      ? listConfigForm.resourceCode.trim()
      : props.sourceRow?.resourceCode || listConfigForm.resourceCode.trim()
  return validateGenericQueryInput({
    resourceCode,
    endpoint: listConfigForm.endpoint,
    queryTable: listConfigForm.queryTable,
    dataScopeResourceKey: listConfigForm.dataScopeResourceKey,
    queryMetaJson: listConfigForm.queryMetaJson,
  })
}

async function submit() {
  // 通用查询三项在「通用查询」页签里,失败时切过去把原因显示在弹窗顶部
  const genericQueryError = validateGenericQueryConfig()
  if (genericQueryError) {
    formError.value = genericQueryError
    activeEditTab.value = 'genericQuery'
    return
  }

  // 校验失败时 el-form 已经在字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await formRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }

  // 不在 JSON 分区时:先把可视化状态序列化成 JSON,再统一校验(JSON 分区已是最新文本)
  if (activeEditTab.value !== 'json') {
    serializeFormStateToJson(formState.value)
  }
  let payload
  try {
    payload = validateJsonText()
  } catch (error) {
    formError.value = toMessage(error, 'JSON 校验失败')
    return
  }

  submitting.value = true
  formError.value = ''
  try {
    const savePayload = {
      resourceName: listConfigForm.resourceName.trim(),
      menuCode: trimToUndefined(listConfigForm.menuCode) ?? null,
      endpoint: listConfigForm.endpoint.trim(),
      // 通用查询三项始终传字符串:后端 update 约定 null=保持原值、空串=清空,
      // 这里不能用 trimToUndefined(空值会变成 JSON 里缺键,用户清空就不生效)
      queryTable: listConfigForm.queryTable.trim(),
      dataScopeResourceKey: listConfigForm.dataScopeResourceKey.trim(),
      queryMetaJson: listConfigForm.queryMetaJson.trim(),
      pageSize: listConfigForm.pageSize,
      columnsJson: payload.columnsJson,
      queryJson: payload.queryJson,
      actionsJson: payload.actionsJson,
      pageJson: payload.pageJson,
      dialogJson: payload.dialogJson,
      crudJson: payload.crudJson,
      status: listConfigForm.status,
      remark: trimToUndefined(listConfigForm.remark),
    }
    if (dialogMode.value === 'create') {
      await createListConfig({ ...savePayload, resourceCode: listConfigForm.resourceCode.trim() })
      ElMessage.success('列表配置已创建')
    } else if (props.sourceRow) {
      await updateListConfig(props.sourceRow.id, savePayload)
      ElMessage.success('列表配置已更新')
    }
    listConfigStore.invalidate()
    visible.value = false
    emit('saved')
  } catch (error) {
    formError.value = toMessage(
      error,
      dialogMode.value === 'create' ? '创建列表配置失败' : '保存列表配置失败'
    )
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
/* 「通用查询」页签 */
.generic-query-editor {
  display: grid;
  gap: 4px;
  max-width: 720px;
}

.generic-query-editor .el-form-item {
  margin-bottom: 18px;
}

.generic-query-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-faint);
}

/* 新增弹窗顶部「从现有配置复制」 */
.copy-source {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  padding: 10px 12px;
  border-radius: var(--radius-block);
  background: var(--tint-bg);
}

.copy-source-label {
  font-size: 13px;
  color: var(--tint-ink);
  flex: none;
}

/* 配置分区编辑 */
.editor-tabs :deep(.el-tabs__content) {
  padding-top: 8px;
  overflow-x: hidden;
}

/* 操作页签底部的高级默认值折叠区 */
.defaults-collapse {
  margin-top: 12px;
}

.defaults-collapse-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.defaults-collapse :deep(.el-collapse-item__content) {
  display: grid;
  gap: 12px;
  padding-bottom: 8px;
}

/* 全屏弹窗:header/body/footer 纵向排布,body 占满剩余高度并滚动 */
.list-config-dialog :deep(.el-dialog--fullscreen) {
  display: flex;
  flex-direction: column;
}

.list-config-dialog :deep(.el-dialog__body) {
  flex: 1;
  overflow-y: auto;
  padding-top: 8px;
}

/* 基本信息横排条 */
.config-meta-bar {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 0 16px;
  margin-bottom: 4px;
}

.config-meta-bar .el-form-item {
  margin-bottom: 10px;
}

.config-meta-bar .el-form-item__label {
  padding-bottom: 2px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--text-secondary);
  height: auto;
}

.meta-item {
  width: 180px;
  min-width: 150px;
}

.meta-code {
  width: 220px;
}

.meta-menu {
  width: 220px;
}

.meta-endpoint {
  width: 300px;
  flex: 1 1 260px;
}

.meta-remark {
  width: 240px;
  flex: 1 1 200px;
}

.meta-small {
  width: 110px;
  min-width: 100px;
}

.config-meta-bar .el-input-number {
  width: 100%;
}

/* 各分区顶部的一句话说明 */
.tab-pane-desc {
  margin-bottom: 10px;
}

.editor-block-desc {
  font-size: 12px;
  font-weight: 400;
  color: var(--text-faint);
}
</style>
