<template>
  <section class="list-config-edit-page">
    <div v-if="loading" class="list-config-edit-state">
      <el-skeleton :rows="8" animated />
    </div>
    <div v-else-if="loadError" class="list-config-edit-state">
      <el-empty :description="loadError" :image-size="90">
        <el-button @click="closeSelf">返回列表</el-button>
      </el-empty>
    </div>
    <template v-else>
      <el-form
        ref="formRef"
        :model="listConfigForm"
        :rules="listConfigRules"
        label-position="top"
        class="education-form list-config-edit-form"
        scroll-to-error
        @submit.prevent
      >
        <el-alert
          v-if="formError"
          :title="formError"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <!-- 引用方提示：共享配置的改动会影响所有引用它的页面，改之前让维护者看得见影响面 -->
        <el-alert
          v-if="references.length"
          type="warning"
          show-icon
          :closable="false"
          class="education-alert"
        >
          <template #title>
            该配置被 {{ references.length }} 个菜单引用，保存后这些页面立即按新配置渲染：{{ referenceSummary }}
          </template>
        </el-alert>

        <!-- 从现有配置复制(仅新增模式) -->
        <div v-if="mode === 'create'" class="copy-source">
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

        <!-- 基本信息:横排紧凑条,固定在上方 -->
        <div class="config-meta-bar">
          <el-form-item
            v-if="mode === 'create'"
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
            <el-input
              v-model="listConfigForm.resourceName"
              maxlength="64"
              placeholder="如 用户管理"
            />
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

        <!-- 配置分区编辑:顶部固定(基本信息 + 分区页签 + 汇总行),只有页签内容区自己滚动 -->
        <el-tabs v-model="activeEditTab" class="editor-tabs" @tab-change="onEditTabChange">
          <el-tab-pane label="表格列" name="columns">
            <div class="editor-pane">
              <ColumnEditor
                v-model="formState.columns"
                :endpoint="listConfigForm.endpoint"
                :paged="formState.page.paged"
              >
                <template #help>
                  <EditorPaneHelp>
                    <b>表格列</b>
                    <p>
                      这个页面显示哪些列，以及每列的标题、渲染方式、宽度与统计。常用项直接在表格里改，
                      其余点「更多」展开。
                    </p>
                    <b>字段提示</b>
                    <p>
                      prop 必须与后端返回的字段名一致；label 是表头中文。对齐只管数据格，表头全站居中；
                      宽度「固定」与「最小」二选一，都留空则自适应。
                    </p>
                    <p class="pane-help-note">页面预览在页面底部，点「页面预览」展开查看。</p>
                  </EditorPaneHelp>
                </template>
              </ColumnEditor>
            </div>
          </el-tab-pane>

          <el-tab-pane label="查询条件" name="query">
            <div class="editor-pane">
              <div class="pane-summary">
                <span class="pane-count">共 {{ formState.query.length }} 条查询条件</span>
                <EditorPaneHelp>
                  <b>查询条件</b>
                  <p>列表上方的筛选控件,不填则列表不带筛选栏。</p>
                  <b>字段提示</b>
                  <p>
                    field 必须是后端分页接口支持的查询参数,否则填了不生效。
                    field=keyword 的输入框可配 keywordFields(如 configKey,displayName,description),
                    配置了什么字段就匹配什么字段(配置即事实源);留空则该页关键字不生效。
                    配了不支持的字段查询时会返回中文 400 并列出可选值。
                  </p>
                  <p>
                    操作符缺省「等于」；in(多选)/contains(包含)/gt、gte、lt、lte(日期区间)/isNull、isNotNull(为空、
                    不为空,不需要查询值)只在后端接口接入了可配置条件后才会生效,配置前请先确认接口支持。
                  </p>
                  <p>
                    下拉里混排「为空」这类选项时，可在 JSON 模式给单个选项加
                    op(如 {"label":"手工新增","value":"0","op":"isNull"}),选项级 op 优先于字段级操作符。
                  </p>
                  <p>
                    日期区间用 daterange/datetimerange：打开 queryConditions 的页面把区间拆成同一 field 的
                    gte/lte 两条条件，不需要 fieldEnd；未打开的页面仍用 field/fieldEnd 两个平铺参数。
                    只有确实要对同一字段下两条独立条件时,才用不同的模型键 modelKey,否则两条控件会互相覆盖。
                  </p>
                  <p>
                    业务数据源先在「数据源配置」里配好编码,再在下拉里直接输入该编码。
                    <a
                      href="https://element-plus.org/zh-CN/component/select.html"
                      target="_blank"
                      rel="noopener"
                      >下拉文档 ↗</a
                    >
                  </p>
                </EditorPaneHelp>
              </div>
              <div class="pane-scroll">
                <QueryEditor v-model="formState.query" :columns="formState.columns" />
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="页面设置" name="page">
            <div class="editor-pane">
              <div class="pane-summary">
                <span class="pane-count">页面设置</span>
                <EditorPaneHelp>
                  <b>页面设置</b>
                  <p>页面级行为：分页、多选、查询协议、默认排序与页面文案。</p>
                  <p>分页、多选、查询协议、默认排序与页面文案(页面标题取菜单名,不在此配置)。</p>
                </EditorPaneHelp>
              </div>
              <div class="pane-scroll">
                <ShellEditor
                  v-model:page="formState.page"
                  v-model:dialog="formState.dialog"
                  mode="page"
                  :columns="formState.columns"
                />
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="通用查询" name="genericQuery">
            <div class="editor-pane">
              <div class="pane-summary">
                <span class="pane-count">通用查询</span>
                <EditorPaneHelp>
                  <b>通用查询</b>
                  <p>
                    简单单表列表可改走统一查询接口：填了查询表后，分页接口路径必须改为
                    {{ genericQueryEndpointHint }}；三项都留空表示不走通用查询。
                  </p>
                </EditorPaneHelp>
              </div>
              <div class="pane-scroll">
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
                      支持 fixedFilters（ORG_SCOPE / PARAM_EQ）、defaultSorts（最多 5 列）、
                      preGuard（前置校验 hook key），留空即不配置。
                    </div>
                  </el-form-item>
                </div>
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="操作" name="operations">
            <div class="editor-pane">
              <ActionEditor
                v-model="formState.actions"
                v-model:crud="formState.crud"
                :dialog="formState.dialog"
                :endpoint="listConfigForm.endpoint"
                :feature-options="actionFeatureOptions"
                :form-payload-state-by-key="dialogFormPayloadState"
                :selectable="formState.page.selectable"
              >
                <template #help>
                  <EditorPaneHelp>
                    <b>操作</b>
                    <p>
                      这个页面能做什么：左侧表格一行一个按钮，文案、动作名、位置、点击行为、样式与功能键直接在表格里改；
                      选中一行，右侧同屏配置这个按钮的专属项与规则。
                    </p>
                    <p class="pane-help-note">
                      按钮预览在页面底部，点「按钮预览」展开查看；提交字段裁剪 / 空值转 null
                      等低频项在「JSON 编辑」页签配置。
                    </p>
                  </EditorPaneHelp>
                </template>
                <template #after>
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
                </template>
              </ActionEditor>
            </div>
          </el-tab-pane>

          <el-tab-pane label="JSON 编辑" name="json">
            <div class="editor-pane">
              <div class="pane-summary">
                <span class="pane-count">共 6 段 JSON</span>
                <EditorPaneHelp>
                  <b>JSON 编辑</b>
                  <p>JSON 模式适合熟悉配置结构的人;新手建议切回「表单模式」按字段填。</p>
                </EditorPaneHelp>
              </div>
              <div class="pane-scroll">
                <JsonModePanel
                  v-model:columns="jsonText.columns"
                  v-model:query="jsonText.query"
                  v-model:actions="jsonText.actions"
                  v-model:page="jsonText.page"
                  v-model:dialog="jsonText.dialog"
                  v-model:crud="jsonText.crud"
                />
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </el-form>
      <footer class="list-config-edit-foot">
        <el-button @click="handleCancel">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">
          {{ mode === 'create' ? '创建配置' : '保存编辑' }}
        </el-button>
      </footer>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import ColumnEditor from '@cornerstone/core/components/ListConfigEditor/ColumnEditor.vue'
import QueryEditor from '@cornerstone/core/components/ListConfigEditor/QueryEditor.vue'
import ActionEditor from '@cornerstone/core/components/ListConfigEditor/ActionEditor.vue'
import ShellEditor from '@cornerstone/core/components/ListConfigEditor/ShellEditor.vue'
import CrudEditor from '@cornerstone/core/components/ListConfigEditor/CrudEditor.vue'
import EditorPaneHelp from '@cornerstone/core/components/ListConfigEditor/EditorPaneHelp.vue'
import JsonModePanel from '@cornerstone/core/components/ListConfigEditor/JsonModePanel.vue'
import { parseFormSurfaceConfig } from '@cornerstone/core/components/ConfigurableFormSurface/types'
import {
  createBlankFormState,
  type ListConfigFormState,
} from '@cornerstone/core/components/ListConfigEditor/types'
import {
  createListConfig,
  describeListConfigReferenceRole,
  fetchFeaturePages,
  fetchListConfigDetail,
  fetchListConfigMenuCatalog,
  fetchListConfigOptions,
  fetchListConfigReferences,
  updateListConfig,
} from '@cornerstone/core/api/system'
import type {
  FeaturePage,
  ListConfigOption,
  ListConfigReference,
  ListConfigSummary,
} from '@cornerstone/core/api/system'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import { useTabsStore } from '@cornerstone/core/stores/tabs'
import {
  formStateToJsonTexts,
  jsonTextsFromKeys,
  parseJsonTextsToFormState,
  validateGenericQueryInput,
  validateJsonTexts,
} from '@cornerstone/core/views/system/listConfig/listConfigJson'
import { buildMenuSelectTreeData } from '@cornerstone/core/views/system/listConfig/listConfigMenu'
import {
  ensureStatusDictLoaded,
  toMessage,
  trimToUndefined,
  useStatusOptions,
  useSystemPermissions,
} from '@cornerstone/core/views/system/shared'

/**
 * 列表配置的新增/编辑路由页（原全屏弹窗改造而来）：
 * 基本信息条 + 六个配置分区页签（表格列/查询条件/页面设置/通用查询/操作/JSON 编辑）。
 *
 * <p>走真实路由，复用全站页签栏：编辑按 id 分路径、每条配置各占一个页签，切走由 keep-alive
 * 保留草稿；新增只有一条路径，预选菜单走 query（?menuCode=）。数据自己按路由参数拉
 * （详情、菜单树、页面功能），不依赖列表页传参。保存成功后关闭本页签回到列表页。</p>
 *
 * <p>未保存保护：登记到页签上的关闭前守卫（×/中键/右键关闭与刷新本页签都会先问），
 * 新增页签被另一个菜单的入口复用（同路径换 query）时也会确认。</p>
 */

const LIST_CONFIG_LIST_PATH = '/system/list-configs'

const route = useRoute()
const router = useRouter()
/**
 * 本页签路径在挂载时固定：编辑页按 id 分路径、新增页只换 query 不换路径，
 * 而关闭/跳转之后 route.path 已经变成目标页，所以这里先记下来再拿去做页签操作。
 */
const selfPath = route.path
const tabs = useTabsStore()
const listConfigStore = useListConfigStore()
const formConfigStore = useFormConfigStore()
const permissions = useSystemPermissions()
const statusOptions = useStatusOptions()

const mode = computed<'create' | 'edit'>(() =>
  route.name === 'system-list-config-create' ? 'create' : 'edit'
)
const editingId = computed(() => (mode.value === 'edit' ? String(route.params.id ?? '') : ''))

const loading = ref(true)
const loadError = ref('')
/** 编辑模式的配置详情（含各段 JSON）；新增模式为空 */
const sourceRow = ref<ListConfigSummary | null>(null)
/** 所属菜单下拉树（只有页面节点可选） */
const menuSelectTreeData = ref<Array<Record<string, unknown>>>([])
/** 页面功能清单：操作页签里按钮的功能键 featureKey 从这里选 */
const featurePages = ref<FeaturePage[]>([])
/** 新增时预选的所属菜单编码（来自列表页入口的 ?menuCode=） */
const presetMenuCode = ref('')

const formError = ref('')
const submitting = ref(false)

/**
 * 引用方（哪些菜单把本配置当主列表/左树）。编辑态进页面就拉，常驻展示影响面：
 * 项目上的人不知道哪些页面在引用这份配置，程序必须替他看见（引用关系由后端现场派生）。
 * 拉取失败不阻断编辑，按「无引用方」处理——保存时的后端护栏仍然兜底。
 */
const references = ref<ListConfigReference[]>([])
const referenceSummary = computed(() =>
  references.value
    .map((item) => `${item.menuName}（${describeListConfigReferenceRole(item.propKeys)}）`)
    .join('、')
)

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
        if (mode.value === 'create' && !(value ?? '').trim()) {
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
/** 「从现有配置复制」的下拉:打开页面才拉,只查编码/名称/归属/状态,不含 JSON */
const copySourceOptions = ref<ListConfigOption[]>([])

/** 「通用查询」页签提示里的资源编码前缀：编辑态取已保存的资源编码，新增态取表单输入 */
const genericQueryResourceCode = computed(() =>
  mode.value === 'create'
    ? listConfigForm.resourceCode.trim() || '{资源编码}'
    : sourceRow.value?.resourceCode || listConfigForm.resourceCode.trim() || '{资源编码}'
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
  const page = featurePages.value.find((item) => item.menuCode === menuCode)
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

/* ---------------- 初始化 / 草稿重置 ---------------- */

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

/** 编辑模式：按详情回填基本信息与各段 JSON 草稿 */
function applyEditRow(row: ListConfigSummary) {
  sourceRow.value = row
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
}

/** 新增模式（以及新增页签被另一个菜单的入口复用）：重置为空白草稿 */
function resetBlank(menuCode: string) {
  sourceRow.value = null
  formError.value = ''
  references.value = []
  listConfigForm.resourceCode = ''
  listConfigForm.resourceName = ''
  listConfigForm.menuCode = menuCode
  listConfigForm.endpoint = ''
  listConfigForm.queryTable = ''
  listConfigForm.dataScopeResourceKey = ''
  listConfigForm.queryMetaJson = ''
  listConfigForm.pageSize = 20
  listConfigForm.status = 'active'
  listConfigForm.remark = ''
  formState.value = createBlankFormState()
  activeEditTab.value = 'columns'
  copySourceCode.value = ''
  serializeFormStateToJson(formState.value)
  jsonText.crud = ''
  void ensureCopySourceOptions()
  void nextTick(() => formRef.value?.clearValidate())
}

/** 页签标题：编辑带上资源名称，方便同时开多条配置时分辨 */
function updateTabTitle(title: string) {
  tabs.setLabel(selfPath, title)
}

async function initialize() {
  loading.value = true
  loadError.value = ''
  try {
    if (!permissions.value.canManageListConfigs) {
      loadError.value = '当前账号没有维护列表配置的权限'
      return
    }
    await ensureStatusDictLoaded().catch(() => undefined)
    const [catalog, features] = await Promise.all([
      fetchListConfigMenuCatalog()
        .then((result) => result.menus)
        // 菜单树拉取失败不阻塞编辑：所属菜单下拉退化为空，仍可保存其它配置
        .catch(() => []),
      fetchFeaturePages().catch(() => []),
    ])
    menuSelectTreeData.value = buildMenuSelectTreeData(catalog)
    featurePages.value = features
    if (mode.value === 'edit') {
      const row = await fetchListConfigDetail(editingId.value)
      applyEditRow(row)
      updateTabTitle(`编辑：${row.resourceName || row.resourceCode}`)
      void fetchListConfigReferences(row.resourceCode)
        .then((items) => {
          references.value = items
        })
        .catch(() => {
          references.value = []
        })
    } else {
      presetMenuCode.value = typeof route.query.menuCode === 'string' ? route.query.menuCode : ''
      resetBlank(presetMenuCode.value)
    }
    await nextTick()
    formRef.value?.clearValidate()
    markClean()
    initialized = true
  } catch (error) {
    loadError.value = toMessage(error, '列表配置加载失败')
  } finally {
    loading.value = false
  }
}

/* ---------------- 未保存草稿识别与关闭保护 ---------------- */

/** 初始化完成时的干净快照；判断改动时把当前状态归一成同形状再比，避免把初始加载误判成改动 */
let cleanSnapshot = ''
let initialized = false

/** 当前草稿快照：表单模式由可视化状态序列化，JSON 模式以 jsonText 为准 */
function currentSnapshot(): string {
  const texts = activeEditTab.value === 'json' ? jsonText : formStateToJsonTexts(formState.value)
  return JSON.stringify({
    meta: {
      resourceCode: listConfigForm.resourceCode,
      resourceName: listConfigForm.resourceName,
      menuCode: listConfigForm.menuCode,
      endpoint: listConfigForm.endpoint,
      queryTable: listConfigForm.queryTable,
      dataScopeResourceKey: listConfigForm.dataScopeResourceKey,
      queryMetaJson: listConfigForm.queryMetaJson,
      pageSize: listConfigForm.pageSize,
      status: listConfigForm.status,
      remark: listConfigForm.remark,
    },
    json: {
      columns: texts.columns,
      query: texts.query,
      actions: texts.actions,
      page: texts.page,
      dialog: texts.dialog,
      crud: texts.crud,
    },
  })
}

function markClean() {
  cleanSnapshot = currentSnapshot()
}

function isDirty(): boolean {
  return Boolean(cleanSnapshot) && currentSnapshot() !== cleanSnapshot
}

async function confirmDiscard(): Promise<boolean> {
  if (!isDirty()) {
    return true
  }
  try {
    await ElMessageBox.confirm('当前列表配置有未保存的修改，确定放弃这些修改吗？', '未保存的修改', {
      confirmButtonText: '放弃修改',
      cancelButtonText: '继续编辑',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
}

/** 登记到页签上的关闭前守卫：× / 中键 / 右键关闭与刷新本页签都会先问它 */
const closeGuard = () => confirmDiscard()

/**
 * 新增页签只有一条路径，从另一个菜单的「新增配置」入口进来会复用当前页签（同路径换 query）。
 * 编辑页按 id 分路径，不会走到这里。草稿有改动时先确认再重置。
 */
onBeforeRouteUpdate(async (to) => {
  if (to.name !== 'system-list-config-create') {
    return true
  }
  const nextCode = typeof to.query.menuCode === 'string' ? to.query.menuCode : ''
  if (nextCode === presetMenuCode.value) {
    return true
  }
  return confirmDiscard()
})

watch(
  () => route.query.menuCode,
  (value) => {
    if (route.name !== 'system-list-config-create' || !initialized || loading.value) {
      return
    }
    const nextCode = typeof value === 'string' ? value : ''
    if (nextCode === presetMenuCode.value) {
      return
    }
    presetMenuCode.value = nextCode
    resetBlank(nextCode)
    markClean()
  }
)

/**
 * 关闭本页签并回到列表页（保存成功与取消共用）：先跳列表、导航成功后再删页签，
 * 避免导航失败时页签已经没了；列表页签已开着就切过去，没开就新开。
 */
async function closeSelf() {
  const failure = await router.push(LIST_CONFIG_LIST_PATH)
  if (failure) {
    return
  }
  tabs.closeGroup('single', selfPath)
}

async function handleCancel() {
  if (!(await confirmDiscard())) {
    return
  }
  await closeSelf()
}

onMounted(() => {
  tabs.registerCloseGuard(selfPath, closeGuard)
  void initialize()
})

onBeforeUnmount(() => {
  tabs.unregisterCloseGuard(selfPath, closeGuard)
})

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
    mode.value === 'create'
      ? listConfigForm.resourceCode.trim()
      : sourceRow.value?.resourceCode || listConfigForm.resourceCode.trim()
  return validateGenericQueryInput({
    resourceCode,
    endpoint: listConfigForm.endpoint,
    queryTable: listConfigForm.queryTable,
    dataScopeResourceKey: listConfigForm.dataScopeResourceKey,
    queryMetaJson: listConfigForm.queryMetaJson,
  })
}

async function submit() {
  // 通用查询三项在「通用查询」页签里,失败时切过去把原因显示在页面顶部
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

  // 引用方确认:共享配置不只有本页面在用,改之前让维护者显式选择一次。
  // 这只是软提示(后端另有左树契约/删除引用的硬校验),新增态不存在引用方,不打扰。
  if (mode.value === 'edit' && references.value.length) {
    try {
      await ElMessageBox.confirm(
        `该配置被 ${references.value.length} 个菜单引用（${referenceSummary.value}），`
          + '保存后这些页面立即按新配置渲染。确定保存吗？',
        '保存会影响引用方',
        { confirmButtonText: '仍要保存', cancelButtonText: '再检查一下', type: 'warning' }
      )
    } catch {
      return
    }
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
    if (mode.value === 'create') {
      await createListConfig({ ...savePayload, resourceCode: listConfigForm.resourceCode.trim() })
      ElMessage.success('列表配置已创建')
    } else if (sourceRow.value) {
      await updateListConfig(sourceRow.value.id, savePayload)
      ElMessage.success('列表配置已更新')
    }
    listConfigStore.invalidate()
    // 列表页被 keep-alive 缓存，靠版本号通知它刷新右表与左树徽标
    listConfigStore.bumpRevision()
    markClean()
    await closeSelf()
  } catch (error) {
    formError.value = toMessage(
      error,
      mode.value === 'create' ? '创建列表配置失败' : '保存列表配置失败'
    )
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
/* 路由页壳：撑满内容区，配置区自己滚动，底部操作条常驻（原全屏弹窗的 header/body/footer 排布） */
.list-config-edit-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.list-config-edit-state {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 12px;
}

/* 表单撑满页签区：基本信息条与分区页签头固定，只有页签内容区自己滚动 */
.list-config-edit-form {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.list-config-edit-form > .education-alert,
.list-config-edit-form > .copy-source,
.list-config-edit-form > .config-meta-bar {
  flex: none;
}

.list-config-edit-foot {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 10px;
  margin-top: 4px;
  border-top: 1px solid var(--border);
  background: var(--card-bg);
}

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

/* 新增页顶部「从现有配置复制」 */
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

/* 配置分区编辑：页签头固定，页签内容区占满剩余高度；每个页签内部自己排「汇总行 + 滚动区」 */
.editor-tabs {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.editor-tabs :deep(.el-tabs__header) {
  flex: none;
  margin-bottom: 0;
}

.editor-tabs :deep(.el-tabs__content) {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-top: 0;
}

.editor-tabs :deep(.el-tab-pane) {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

/* 单个页签：汇总行固定在上方，内容区自己滚动 */
.editor-pane {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.pane-summary {
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px solid var(--line);
}

.pane-count {
  font-size: 12px;
  color: var(--text-secondary);
}

.pane-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 10px 8px 12px 0;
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
</style>
