<template>
  <div class="action-editor">
    <!-- 顶部汇总 + 添加入口 -->
    <div class="action-editor-toolbar">
      <div class="action-editor-summary">
        <span class="action-editor-count">共 {{ actions.length }} 个按钮</span>
        <el-tag v-if="issueActionCount === 0" size="small" type="success" effect="plain">
          配置完整
        </el-tag>
        <el-tag v-else size="small" type="warning" effect="plain">
          {{ issueActionCount }} 个待完善
        </el-tag>
        <span class="action-editor-count">工具栏 {{ toolbarCount }} · 行内 {{ rowCount }}</span>
        <slot name="help" />
      </div>
      <el-dropdown trigger="click" placement="bottom-end" @command="addByCommand">
        <el-button type="primary" plain size="small">＋ 添加按钮 ▾</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-for="preset in ACTION_PRESETS"
              :key="preset.type"
              :command="preset.type"
            >
              {{ preset.label }}
              <span class="action-preset-meta">
                {{ preset.position === 'row' ? '行内' : '工具栏' }}
              </span>
            </el-dropdown-item>
            <el-dropdown-item divided command="__custom">自定义按钮</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 只有表格与详情区自己滚动（顶部汇总与底部预览条固定）；#after 放页签底部的高级折叠区 -->
    <div class="action-editor-scroll">
        <!-- 左表 + 右详情：按钮常驻左侧，选中行在右侧同屏配置，详情再长也只在自己栏内滚动 -->
        <div class="action-split">
        <div class="action-table-pane">
          <el-table
            :data="actions"
            :row-key="rowKeyOf"
            :row-class-name="rowClassName"
            :max-height="428"
            size="small"
            border
            table-layout="fixed"
            class="action-table"
            empty-text="还没有按钮，点右上角「添加按钮」开始配置"
            @row-click="onRowClick"
          >
            <el-table-column label="序号" width="60" align="center">
              <template #default="{ row, $index }">
                <el-input-number
                  :model-value="$index + 1"
                  size="small"
                  :min="1"
                  :max="actions.length"
                  :step="1"
                  :precision="0"
                  :controls="false"
                  :value-on-clear="$index + 1"
                  title="输入目标位置，回车或失焦后移动到该行"
                  @change="(value: number | null | undefined) => moveToIndex(row, value)"
                />
              </template>
            </el-table-column>

            <el-table-column label="按钮文案 label" min-width="118">
              <template #default="{ row }">
                <div class="column-label-cell">
                  <el-tooltip
                    v-if="issuesOf(row).length"
                    :content="issuesOf(row).join('；')"
                    placement="top"
                  >
                    <el-icon class="column-warn-icon"><WarningFilled /></el-icon>
                  </el-tooltip>
                  <el-input v-model="row.label" size="small" placeholder="如 新增学员" />
                </div>
              </template>
            </el-table-column>

            <el-table-column label="动作名 action" min-width="126">
              <template #default="{ row }">
                <el-input v-model="row.action" size="small" placeholder="如 student-create" />
              </template>
            </el-table-column>

            <el-table-column label="位置" width="92">
              <template #default="{ row }">
                <el-select v-model="row.position" size="small">
                  <el-option
                    v-for="opt in ACTION_POSITION_OPTIONS"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </template>
            </el-table-column>

            <el-table-column label="分区 group" width="142">
              <template #default="{ row }">
                <el-select
                  :model-value="row.position === 'row' ? '' : row.group || ''"
                  size="small"
                  clearable
                  filterable
                  allow-create
                  default-first-option
                  :disabled="row.position === 'row'"
                  :placeholder="row.position === 'row' ? '行内不适用' : 'inline（默认）'"
                  @update:model-value="(value: string) => setGroup(row, value)"
                >
                  <el-option
                    v-for="opt in groupOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </template>
            </el-table-column>

            <el-table-column label="菜单名 groupLabel" width="132">
              <template #default="{ row }">
                <el-input
                  v-model="row.groupLabel"
                  size="small"
                  :disabled="!isCustomGroup(row)"
                  :placeholder="
                    isCustomGroup(row)
                      ? `如 ${defaultGroupLabel(row.group?.trim() || '', dictGroupLabels)}`
                      : '仅菜单分组'
                  "
                />
              </template>
            </el-table-column>

            <el-table-column label="点击行为" width="124">
              <template #default="{ row }">
                <el-select
                  :model-value="effectiveType(row)"
                  size="small"
                  @update:model-value="(value: string) => (row.actionType = value)"
                >
                  <el-option
                    v-for="opt in ACTION_TYPE_OPTIONS"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </template>
            </el-table-column>

            <el-table-column label="样式" width="112">
              <template #default="{ row }">
                <el-select v-model="row.buttonType" size="small" clearable placeholder="跟随默认">
                  <el-option
                    v-for="opt in ACTION_BUTTON_TYPE_OPTIONS"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </template>
            </el-table-column>

            <el-table-column label="功能键 featureKey" min-width="168">
              <template #default="{ row }">
                <span
                  class="action-permission-cell"
                  :title="
                    row.featureKey
                      ? `按页面功能授权：${row.featureKey}`
                      : '跟随页面（进入本页即可见）'
                  "
                >
                  <el-select
                    v-model="row.featureKey"
                    size="small"
                    filterable
                    clearable
                    placeholder="跟随页面（公开）"
                    :no-data-text="
                      featureOptions.length
                        ? '没有匹配的功能键'
                        : '当前页面还没有功能：先去「页面功能」建功能并绑定接口'
                    "
                  >
                    <el-option
                      v-for="item in featureOptions"
                      :key="item.key"
                      :label="`${item.name}（${item.key}）`"
                      :value="item.key"
                    />
                  </el-select>
                </span>
              </template>
            </el-table-column>

            <el-table-column label="操作" width="112" align="center">
              <template #default="{ row }">
                <div class="action-table-ops">
                  <el-button
                    text
                    size="small"
                    :type="inspectorRow === row ? 'primary' : undefined"
                    title="在右侧配置这个按钮的专属项与规则"
                    @click.stop="selectRow(row)"
                  >
                    配置<span v-if="advancedCount(row)" class="column-more-count">{{
                      advancedCount(row)
                    }}</span>
                  </el-button>
                  <el-button text size="small" title="复制这个按钮" @click.stop="duplicateRow(row)">
                    <el-icon><CopyDocument /></el-icon>
                  </el-button>
                  <el-button
                    text
                    type="danger"
                    size="small"
                    title="删除这个按钮"
                    @click.stop="removeRow(row)"
                  >
                    <el-icon><Delete /></el-icon>
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <aside class="action-inspector">
          <template v-if="inspectorRow">
            <div class="action-insp-head">
              <div class="action-insp-title">
                <span class="action-insp-index">{{ inspectorIndex }}</span>
                <b class="action-insp-name" :title="inspectorRow.label || '未命名按钮'">
                  {{ inspectorRow.label || '未命名按钮' }}
                </b>
                <el-tag size="small" effect="plain">
                  {{ inspectorRow.position === 'row' ? '行内' : '工具栏' }}
                </el-tag>
                <el-tag
                  size="small"
                  effect="plain"
                  :type="actionTypeTagType(effectiveType(inspectorRow))"
                >
                  {{ actionTypeLabel(effectiveType(inspectorRow)) }}
                </el-tag>
                <el-tooltip
                  v-if="inspectorIssues.length"
                  :content="inspectorIssues.join('；')"
                  placement="top"
                >
                  <el-tag size="small" type="warning" effect="plain">待完善</el-tag>
                </el-tooltip>
              </div>
              <div class="action-insp-actions">
                <el-button text size="small" title="复制这个按钮" @click="duplicateRow(inspectorRow)">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
                <el-button
                  text
                  type="danger"
                  size="small"
                  title="删除这个按钮"
                  @click="removeRow(inspectorRow)"
                >
                  <el-icon><Delete /></el-icon>
                </el-button>
              </div>
            </div>

            <div class="action-insp-note">{{ typeHint(inspectorRow) }}</div>

            <!-- 工具栏分区：主操作 / 连体组 / 自定义菜单分组 -->
            <div v-if="inspectorRow.position !== 'row'" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">工具栏分区</span>
              </div>
              <div class="action-insp-grid">
                <label class="action-fld">
                  <span class="action-fld-label">分区 group</span>
                  <el-select
                    :model-value="inspectorRow.group || ''"
                    size="small"
                    clearable
                    filterable
                    allow-create
                    default-first-option
                    placeholder="inline（默认）"
                    @update:model-value="setInspectorGroup"
                  >
                    <el-option
                      v-for="opt in groupOptions"
                      :key="opt.value"
                      :label="opt.label"
                      :value="opt.value"
                    />
                  </el-select>
                </label>
                <label class="action-fld">
                  <span class="action-fld-label">菜单名 groupLabel</span>
                  <el-input
                    v-model="inspectorRow.groupLabel"
                    size="small"
                    :disabled="!isCustomGroup(inspectorRow)"
                    :placeholder="
                      isCustomGroup(inspectorRow)
                        ? `如 ${defaultGroupLabel(inspectorRow.group?.trim() || '', dictGroupLabels)}`
                        : '仅菜单分组可填'
                    "
                  />
                </label>
              </div>
              <div class="field-hint">
                primary = 最左侧独立主操作（可多个）；inline（默认）= 连体按钮组；其他任意键 =
                下拉菜单分组（候选在字典「列表按钮菜单分组」里维护），菜单名取 groupLabel，留空回退字典名/「更多」/键名。
              </div>
            </div>

            <!-- create / edit：弹窗与表单 -->
            <div v-if="needsDialogForm(inspectorRow)" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">弹窗与表单</span>
                <el-button text type="primary" size="small" @click="materializeDialog(inspectorRow)">
                  复制页面默认值
                </el-button>
              </div>
              <div class="action-insp-grid">
                <label class="action-fld full-span">
                  <span class="action-fld-label">弹窗表单 formKey</span>
                  <el-select
                    v-model="inspectorRow.formKey"
                    size="small"
                    filterable
                    allow-create
                    clearable
                    :loading="optionLoading"
                    :placeholder="formKeyPlaceholder(inspectorRow)"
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
                  <span class="field-hint">
                    留空跟随页面默认：{{ dialog.formKey || '未设置' }}；新增和编辑可以各选一张不同的表单。
                  </span>
                  <span v-if="formModeWarning(inspectorRow)" class="field-hint is-error">
                    {{ formModeWarning(inspectorRow) }}
                  </span>
                  <span v-if="optionError" class="field-hint">{{ optionError }}</span>
                </label>
              </div>

              <div class="action-override-box">
                <button
                  type="button"
                  class="action-override-head"
                  @click="overrideOpen = !overrideOpen"
                >
                  <span class="action-override-title">弹窗外壳覆盖</span>
                  <span class="action-override-sum">{{ overrideSummary(inspectorRow) }}</span>
                  <span class="action-override-caret">{{ overrideOpen ? '收起' : '展开' }}</span>
                </button>
                <div v-if="overrideOpen" class="action-override-body">
                  <div class="action-insp-grid">
                    <label class="action-fld">
                      <span class="action-fld-label">弹窗标题 title</span>
                      <el-input
                        v-model="inspectorRow.dialogTitle"
                        size="small"
                        :placeholder="dialogTitlePlaceholder(inspectorRow)"
                      />
                    </label>
                    <label class="action-fld">
                      <span class="action-fld-label">弹窗宽度 width</span>
                      <el-input
                        v-model="inspectorRow.dialogWidth"
                        size="small"
                        :placeholder="dialogWidthPlaceholder(inspectorRow)"
                      />
                    </label>
                    <label class="action-fld">
                      <span class="action-fld-label">提交按钮 submitText</span>
                      <el-input
                        v-model="inspectorRow.dialogSubmitText"
                        size="small"
                        :placeholder="`跟随默认：${dialog.submitText || '保存'}`"
                      />
                    </label>
                    <label class="action-fld">
                      <span class="action-fld-label">取消按钮 cancelText</span>
                      <el-input
                        v-model="inspectorRow.dialogCancelText"
                        size="small"
                        :placeholder="`跟随默认：${dialog.cancelText || '取消'}`"
                      />
                    </label>
                    <label class="action-fld">
                      <span class="action-fld-label">成功提示 successMessage</span>
                      <el-input
                        v-model="inspectorRow.dialogSuccessMessage"
                        size="small"
                        :placeholder="successPlaceholder(inspectorRow)"
                      />
                    </label>
                    <label class="action-fld">
                      <span class="action-fld-label">提交后刷新 reloadAfterSubmit</span>
                      <el-select
                        v-model="inspectorRow.dialogReloadAfterSubmit"
                        size="small"
                        clearable
                        :placeholder="reloadPlaceholder"
                      >
                        <el-option :value="true" label="刷新列表" />
                        <el-option :value="false" label="不刷新" />
                      </el-select>
                    </label>
                  </div>
                </div>
              </div>
            </div>

            <!-- form：独立表单 -->
            <div v-if="effectiveType(inspectorRow) === 'form'" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">独立表单</span>
              </div>
              <div class="action-insp-grid">
                <label class="action-fld full-span">
                  <span class="action-fld-label">表单 formKey</span>
                  <el-select
                    v-model="inspectorRow.formKey"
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
                  <span v-if="formModeWarning(inspectorRow)" class="field-hint is-error">
                    {{ formModeWarning(inspectorRow) }}
                  </span>
                  <span v-if="optionError" class="field-hint">{{ optionError }}</span>
                  <span class="field-hint">
                    数据源、初始值、提交接口与请求体都由这张表单自己负责；附加参数 formParams
                    如需配置，请切到「JSON 编辑」页签。
                  </span>
                </label>
              </div>
            </div>

            <!-- 提交接口：create/edit/delete/batch-delete/download/request -->
            <div v-if="needsSubmit(inspectorRow)" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">提交接口</span>
                <el-button
                  v-if="hasDefaultSubmit(inspectorRow)"
                  text
                  type="primary"
                  size="small"
                  @click="materializeSubmit(inspectorRow)"
                >
                  复制页面默认值
                </el-button>
              </div>
              <div class="action-insp-grid">
                <label class="action-fld full-span">
                  <span class="action-fld-label">接口 submitApi</span>
                  <el-input
                    v-model="inspectorRow.submitApi"
                    size="small"
                    :placeholder="apiPlaceholder(inspectorRow)"
                  />
                  <span v-if="hasDefaultSubmit(inspectorRow)" class="field-hint">
                    留空跟随页面默认：{{ effectiveApi(inspectorRow) }}（{{
                      effectiveMethod(inspectorRow)
                    }}）；必须是站内相对路径，编辑/删除可用 {id} 占位。
                  </span>
                  <span v-else class="field-hint">
                    必须是站内相对路径；行内动作可用 {id} 或 {字段名} 占位。
                  </span>
                </label>
                <label v-if="effectiveType(inspectorRow) === 'edit'" class="action-fld full-span">
                  <span class="action-fld-label">详情接口 detail.api</span>
                  <el-input
                    v-model="inspectorRow.detailApi"
                    size="small"
                    placeholder="留空不查详情、直接用列表行回填；如 /organizations/institutions/{id}"
                  />
                  <span class="field-hint">
                    打开编辑弹窗前先 GET 详情并与选中行合并回填（详情覆盖行）；支持 {id} 占位。
                  </span>
                </label>
                <label class="action-fld">
                  <span class="action-fld-label">请求方法 submitMethod</span>
                  <el-select
                    v-model="inspectorRow.submitMethod"
                    size="small"
                    clearable
                    :disabled="effectiveType(inspectorRow) === 'download'"
                    :placeholder="methodPlaceholder(inspectorRow)"
                  >
                    <el-option
                      v-if="effectiveType(inspectorRow) === 'download'"
                      value="GET"
                      label="GET(下载固定)"
                    />
                    <template v-else>
                      <el-option v-if="effectiveType(inspectorRow) === 'request'" value="GET" label="GET" />
                      <el-option value="POST" label="POST" />
                      <el-option value="PUT" label="PUT" />
                      <el-option value="DELETE" label="DELETE" />
                    </template>
                  </el-select>
                </label>
                <label
                  v-if="effectiveType(inspectorRow) === 'download'"
                  class="action-fld full-span"
                >
                  <span class="action-fld-label">保存文件名 submitFileName</span>
                  <el-input
                    v-model="inspectorRow.submitFileName"
                    size="small"
                    placeholder="留空取页面展示字段（displayField）；支持 {name}"
                  />
                </label>
                <label v-if="effectiveType(inspectorRow) === 'batch-delete'" class="action-fld">
                  <span class="action-fld-label">批量 id 字段 idsField</span>
                  <el-input
                    v-model="inspectorRow.submitIdsField"
                    size="small"
                    :placeholder="`跟随默认：${crud.batchDeleteIdsField || 'ids'}`"
                  />
                </label>
                <label
                  v-if="['delete', 'batch-delete', 'request'].includes(effectiveType(inspectorRow))"
                  class="action-fld"
                >
                  <span class="action-fld-label">确认标题 confirmTitle</span>
                  <el-input
                    v-model="inspectorRow.confirmTitle"
                    size="small"
                    placeholder="留空=删除确认/批量删除确认/操作确认"
                  />
                </label>
                <label
                  v-if="['delete', 'batch-delete', 'request'].includes(effectiveType(inspectorRow))"
                  class="action-fld full-span"
                >
                  <span class="action-fld-label">确认正文 confirmMessage</span>
                  <el-input
                    v-model="inspectorRow.confirmMessage"
                    size="small"
                    placeholder="支持 {name} 与 {Resource}；request 两项都留空则直接执行"
                  />
                </label>
                <template v-if="effectiveType(inspectorRow) === 'request'">
                  <label class="action-fld full-span">
                    <span class="action-fld-label">成功提示 successMessage</span>
                    <el-input
                      v-model="inspectorRow.successMessage"
                      size="small"
                      placeholder="支持 {result}（响应 data）、{name}；留空=「{按钮文案}成功」"
                    />
                  </label>
                  <label class="action-fld">
                    <span class="action-fld-label">成功后刷新 reloadAfterSubmit</span>
                    <el-select
                      v-model="inspectorRow.submitReloadAfterSubmit"
                      size="small"
                      clearable
                      placeholder="跟随默认：刷新"
                    >
                      <el-option :value="true" label="刷新列表" />
                      <el-option :value="false" label="不刷新" />
                    </el-select>
                  </label>
                </template>
                <label v-if="needsDialogForm(inspectorRow)" class="action-fld full-span">
                  <span class="action-fld-label">提交字段</span>
                  <span class="field-hint submit-source-hint">{{ submitSourceHint(inspectorRow) }}</span>
                </label>
              </div>
              <div v-if="effectiveType(inspectorRow) === 'delete'" class="field-hint">
                工具栏删除按勾选行走批量通道；行内删除只作用于当前行。
              </div>
              <div v-if="effectiveType(inspectorRow) === 'batch-delete'" class="field-hint">
                需要同时在「页面设置」打开「可多选 selectable」，否则页面上没有勾选框。
              </div>
              <div v-if="effectiveType(inspectorRow) === 'download'" class="field-hint">
                按行取 {id} 拼路径并另存为；工具栏下载需先勾选且只勾选一条。
              </div>
              <div v-if="effectiveType(inspectorRow) === 'request'" class="field-hint">
                路径不含占位时工具栏直接执行；含 {id} 时需勾选一条。配了确认标题或正文才弹确认。
              </div>
            </div>

            <!-- 勾选语义 -->
            <div v-if="showSelectionSection(inspectorRow)" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">勾选语义</span>
              </div>
              <div class="action-insp-grid">
                <label v-if="showSelectionModeField(inspectorRow)" class="action-fld">
                  <span class="action-fld-label">勾选数量 selectionMode</span>
                  <el-select
                    v-model="inspectorRow.selectionMode"
                    size="small"
                    clearable
                    placeholder="不限制（多选）"
                  >
                    <el-option value="multi" label="多选（不限制）" />
                    <el-option value="single" label="恰好一条" />
                  </el-select>
                  <span class="field-hint">
                    选「恰好一条」时，未勾选或勾选多条会把按钮置灰并提示，适合工具栏编辑/删除/新增下级。
                  </span>
                </label>
                <label
                  v-if="effectiveType(inspectorRow) === 'create'"
                  class="action-fld full-span"
                >
                  <span class="action-fld-label">新增时从勾选行预填 seedFromSelection</span>
                  <KeyValueEditor
                    v-model="inspectorRow.seedFromSelection"
                    key-placeholder="表单字段，如 parentId"
                    value-placeholder="勾选行字段，如 id"
                  />
                  <span class="field-hint">
                    键是表单字段、值是勾选行的字段。例如新增下级：parentId ← id、orgType ←
                    orgType；配了它，新增动作会要求先勾选一行。
                  </span>
                </label>
              </div>
            </div>

            <!-- toggle-status：接口全局共用，就在这一行里编辑，避免再占页面高度 -->
            <div
              v-if="effectiveType(inspectorRow) === 'toggle-status'"
              class="action-insp-section"
            >
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">启用/停用接口（全局共用）</span>
                <el-popover placement="left" :width="560" trigger="click">
                  <template #reference>
                    <el-button text type="primary" size="small">编辑接口</el-button>
                  </template>
                  <div class="action-shared-popover">
                    <div class="action-insp-grid">
                      <label class="action-fld full-span">
                        <span class="action-fld-label">请求路径 status.path</span>
                        <el-input
                          v-model="crud.status.path"
                          size="small"
                          placeholder="留空=/{id}/status"
                        />
                      </label>
                      <label class="action-fld">
                        <span class="action-fld-label">请求方法 method</span>
                        <el-select
                          v-model="crud.status.method"
                          size="small"
                          clearable
                          placeholder="留空=PUT"
                        >
                          <el-option value="PUT" label="PUT" />
                          <el-option value="POST" label="POST" />
                        </el-select>
                      </label>
                      <label class="action-fld">
                        <span class="action-fld-label">状态字段 field</span>
                        <el-input v-model="crud.status.field" size="small" placeholder="留空=status" />
                      </label>
                      <label class="action-fld">
                        <span class="action-fld-label">启用值 activeValue</span>
                        <el-input
                          v-model="crud.status.activeValue"
                          size="small"
                          placeholder="留空=active"
                        />
                      </label>
                      <label class="action-fld">
                        <span class="action-fld-label">停用值 inactiveValue</span>
                        <el-input
                          v-model="crud.status.inactiveValue"
                          size="small"
                          placeholder="留空=disabled"
                        />
                      </label>
                    </div>
                    <div class="field-hint">
                      所有「启用/停用」按钮共用这套接口与字段；实际请求：{{ statusRequestHint }}
                    </div>
                  </div>
                </el-popover>
              </div>
              <div class="action-insp-note">
                所有「启用/停用」按钮共用这一份接口。当前实际请求：{{ statusRequestHint }}
              </div>
            </div>

            <!-- 行规则：行内按钮控显隐/禁用；工具栏删除类控跳过 -->
            <div v-if="hasRuleSection(inspectorRow)" class="action-insp-section">
              <div class="action-insp-sec-head">
                <span class="action-insp-sec-title">行规则</span>
                <span class="action-insp-sec-sub">
                  {{ inspectorRow.position === 'row' ? '按当前行字段判断' : '按勾选行字段判断' }}
                </span>
              </div>
              <div class="action-insp-grid">
                <template v-if="inspectorRow.position === 'row'">
                  <div class="action-fld full-span">
                    <span class="action-fld-label">显示条件 visibleWhen</span>
                    <ActionRuleEditor
                      v-model="inspectorRow.visibleWhen"
                      hint="条件不成立时该行不显示这个按钮，如草稿才显示「编辑」。"
                    />
                  </div>
                  <div class="action-fld full-span">
                    <span class="action-fld-label">禁用条件 disabledWhen</span>
                    <ActionRuleEditor
                      v-model="inspectorRow.disabledWhen"
                      hint="条件成立时该行按钮置灰。"
                    />
                  </div>
                </template>
                <template v-else>
                  <div class="action-fld full-span">
                    <span class="action-fld-label">跳过条件 skipWhen</span>
                    <ActionRuleEditor
                      :model-value="skipRuleOf(inspectorRow)"
                      hint="命中的行自动跳过；工具栏删除 / 批量删除生效。"
                      @update:model-value="setSkipRule(inspectorRow, $event)"
                    />
                  </div>
                  <div class="action-fld">
                    <span class="action-fld-label">跳过原因 skippedLabel</span>
                    <el-input
                      v-model="inspectorRow.skippedLabel"
                      size="small"
                      placeholder="如 系统内置参数"
                    />
                  </div>
                </template>
              </div>
            </div>

            <div class="action-insp-foot">
              提交字段裁剪 / 空值转 null 等低频项在「JSON 编辑」页签配置。
            </div>
          </template>

          <div v-else class="action-insp-empty">
            <b>还没有按钮</b>
            <span>点右上角「添加按钮」，选一个预设或自定义按钮开始配置。</span>
          </div>
        </aside>
      </div>

      <slot name="after" />
    </div>

    <!-- 按钮预览：默认折叠，贴在底部；想看再展开 -->
    <div class="editor-preview-dock" :class="{ 'is-open': previewOpen }">
      <button type="button" class="editor-preview-bar" @click="previewOpen = !previewOpen">
        <el-icon class="editor-preview-caret"><ArrowRight /></el-icon>
        <span class="editor-preview-title">按钮预览</span>
        <span class="editor-preview-hint">
          按当前配置模拟页面上的工具栏按钮与行内操作列；行内最多平铺 3 个，超出自动收进「更多」
        </span>
        <span class="editor-preview-action">{{ previewOpen ? '收起' : '展开' }}</span>
      </button>
      <div v-show="previewOpen" class="editor-preview-body">
        <div class="action-preview-body">
          <div class="action-preview-line">
            <span class="action-preview-line-label">工具栏</span>
            <div class="action-preview-buttons">
              <template v-if="toolbarActions.length">
                <el-button
                  v-for="row in toolbarPrimaryActions"
                  :key="rowKeyOf(row)"
                  size="small"
                  :type="primaryZonePreviewType(row)"
                  @click="selectRow(row)"
                >
                  {{ row.label || '未命名' }}
                </el-button>
                <el-button-group v-if="toolbarInlineActions.length">
                  <el-button
                    v-for="row in toolbarInlineActions"
                    :key="rowKeyOf(row)"
                    size="small"
                    :type="inlineZonePreviewType(row)"
                    @click="selectRow(row)"
                  >
                    {{ row.label || '未命名' }}
                  </el-button>
                </el-button-group>
                <el-dropdown
                  v-for="group in toolbarMenuGroups"
                  :key="group.key"
                  trigger="click"
                >
                  <el-button size="small">
                    {{ group.label }}
                    <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item
                        v-for="row in group.actions"
                        :key="rowKeyOf(row)"
                        :style="
                          row.buttonType === 'danger'
                            ? { color: 'var(--soft-danger-ink)' }
                            : undefined
                        "
                        @click="selectRow(row)"
                      >
                        {{ row.label || '未命名' }}
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </template>
              <span v-else class="action-preview-empty">暂无工具栏按钮</span>
            </div>
          </div>
          <div class="action-preview-line">
            <span class="action-preview-line-label">行内操作</span>
            <div class="action-preview-buttons">
              <template v-if="rowActions.length">
                <el-button
                  v-for="row in inlineRowActions"
                  :key="rowKeyOf(row)"
                  text
                  size="small"
                  :type="rowPreviewType(row)"
                  @click="selectRow(row)"
                >
                  {{ row.label || '未命名' }}
                </el-button>
                <el-tooltip v-if="overflowRowActions.length" :content="overflowRowTip" placement="top">
                  <el-button text size="small">更多 ▾</el-button>
                </el-tooltip>
              </template>
              <span v-else class="action-preview-empty">暂无行内按钮</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowDown, ArrowRight, CopyDocument, Delete, WarningFilled } from '@element-plus/icons-vue'
import { fetchFormConfigOptions } from '@cornerstone/core/api/system'
import type { FormConfigOption } from '@cornerstone/core/api/system'
import ActionRuleEditor from './ActionRuleEditor.vue'
import KeyValueEditor from './KeyValueEditor.vue'
import {
  ACTION_GROUP_DICT_TYPE,
  ACTION_RESERVED_GROUP_OPTIONS,
  ACTION_RESERVED_GROUPS,
  defaultGroupLabel,
} from '../ConfigurableList/actionGroups'
import {
  ACTION_BUTTON_TYPE_OPTIONS,
  ACTION_POSITION_OPTIONS,
  ACTION_TYPE_OPTIONS,
  type ActionRow,
  type ActionRuleRow,
  type CrudState,
  type DialogShellState,
} from './types'
import { useDictStore } from '@cornerstone/core/stores/dict'

const actions = defineModel<ActionRow[]>({ required: true })
const crud = defineModel<CrudState>('crud', { required: true })

/**
 * 分区候选 = 内置分区（primary/inline，引擎语义）+ 字典 list_action_group 的条目。
 * 字典在「字典管理」按项目业务维护（条目名=菜单名、条目值=分组键），编辑器不再写死业务分组。
 */
const dictStore = useDictStore()
void dictStore.ensureLoaded([ACTION_GROUP_DICT_TYPE])

const groupOptions = computed(() => [
  ...ACTION_RESERVED_GROUP_OPTIONS,
  ...dictStore
    .optionsOf(ACTION_GROUP_DICT_TYPE)
    .map((item) => ({ value: item.itemValue, label: `${item.itemName} ${item.itemValue}` })),
])

/** 字典键 → 中文菜单名映射：缺省菜单名与预览用它兜底 */
const dictGroupLabels = computed<Record<string, string>>(() =>
  Object.fromEntries(
    dictStore.optionsOf(ACTION_GROUP_DICT_TYPE).map((item) => [item.itemValue, item.itemName])
  )
)

/** 按钮预览折叠条：默认收起，想看再展开（每页签实例各自记状态） */
const previewOpen = ref(false)

const props = withDefaults(
  defineProps<{
    /** formKey → 该表单是否已接管提交字段（config_json.submit.payload 是否存在） */
    formPayloadStateByKey?: Record<string, boolean>
    /** 页面默认弹窗，用于在右侧详情里显示「跟随默认」的实际值 */
    dialog: DialogShellState
    /** 分页接口，用于推导默认接口根路径 */
    endpoint?: string
    /** 页面是否打开可多选 selectable；仅用于批量删除的配置提醒 */
    selectable?: boolean
    /** 当前列表页面可选的页面功能（功能键 → 名称），用于按钮显隐授权 */
    featureOptions?: { key: string; name: string }[]
  }>(),
  {
    formPayloadStateByKey: () => ({}),
    endpoint: '',
    selectable: undefined,
    featureOptions: () => [],
  }
)

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

/** 常用动作预设：点一下生成一行完整按钮，再改文案/选表单 */
const ACTION_PRESETS = [
  {
    type: 'create',
    label: '新增',
    actionBase: 'create',
    buttonLabel: '新增',
    position: 'toolbar',
    group: 'primary',
  },
  {
    type: 'edit',
    label: '编辑',
    actionBase: 'edit',
    buttonLabel: '编辑',
    position: 'row',
    group: '',
  },
  {
    type: 'delete',
    label: '删除',
    actionBase: 'delete',
    buttonLabel: '删除',
    position: 'row',
    group: '',
  },
  {
    type: 'batch-delete',
    label: '批量删除',
    actionBase: 'batch-delete',
    buttonLabel: '批量删除',
    position: 'toolbar',
    group: 'inline',
  },
  {
    type: 'toggle-status',
    label: '启用/停用',
    actionBase: 'toggle-status',
    buttonLabel: '启用/停用',
    position: 'row',
    group: '',
  },
  {
    type: 'form',
    label: '独立表单',
    actionBase: 'form',
    buttonLabel: '打开表单',
    position: 'row',
    group: '',
  },
  {
    type: 'download',
    label: '下载/导出',
    actionBase: 'download',
    buttonLabel: '下载',
    position: 'row',
    group: '',
  },
  {
    type: 'request',
    label: '接口操作',
    actionBase: 'request',
    buttonLabel: '执行操作',
    position: 'toolbar',
    group: 'inline',
  },
]

const ACTION_TYPE_LABELS: Record<string, string> = {
  create: '标准新增',
  edit: '标准编辑',
  delete: '删除',
  'batch-delete': '批量删除',
  'toggle-status': '启用/停用',
  form: '打开表单',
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

const TYPE_HINTS: Record<string, string> = {
  create: '标准新增：由列表引擎打开弹窗；表单只管字段，弹窗外壳与提交接口可在这里覆盖。',
  edit: '标准编辑：由列表引擎打开弹窗；留空的弹窗与接口项跟随页面默认。',
  delete: '删除：确认后调接口；行内删除作用于当前行，工具栏删除按勾选行走批量通道。',
  'batch-delete': '批量删除：对勾选行批量提交；需在「页面设置」打开可多选。',
  'toggle-status': '启用/停用：接口全页共用一份，在下方「启用/停用接口（全局共用）」里点「编辑接口」维护。',
  form: '打开自定义表单：数据源、初始值、提交接口由表单自己负责；这里只选表单与传参。',
  download: '下载/导出：按行取 {id} 拼路径并另存为；必须填接口地址。',
  request: '接口操作：确认 → 调接口 → 提示 → 刷新；确认标题与正文都留空则直接执行。',
  custom: '自定义：由页面代码注册的处理器执行，action 必须与注册名一致。',
}

/** 当前页面可选的页面功能，供按钮显隐（featureKey）下拉选择 */
const featureOptions = computed(() => props.featureOptions || [])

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

function typeHint(row: ActionRow) {
  return TYPE_HINTS[effectiveType(row)] ?? ''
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

/** 新增/编辑的提交字段已在「表单配置 → 提交字段」维护，这里只展示来源 */
function submitSourceHint(row: ActionRow): string {
  if (row.submitFields?.length || row.submitTrim?.length || row.submitEmptyToNull?.length) {
    return '本按钮仍有动作级提交字段覆盖（旧 JSON 配置），运行时优先于表单配置；建议清空后改到表单里维护。'
  }
  const key = effectiveFormKey(row)
  if (!key) {
    return '尚未选择弹窗表单：提交时按表单值原样提交。'
  }
  return props.formPayloadStateByKey?.[key]
    ? `由表单配置「${key}」接管；改字段请到「表单配置 → 提交字段」。`
    : `表单「${key}」尚未接管提交字段，提交时沿用列表配置里的旧默认值。`
}

/** 表单模式与点击行为不匹配时即时提示，避免到运行时点按钮才发现 */
function formModeWarning(row: ActionRow): string {
  const type = effectiveType(row)
  if (type !== 'create' && type !== 'edit' && type !== 'form') {
    return ''
  }
  const key = row.formKey?.trim()
  if (!key) {
    return ''
  }
  const option = formOptions.value.find((item) => item.formKey === key)
  if (!option) {
    return ''
  }
  if ((type === 'create' || type === 'edit') && option.mode !== 'dialog') {
    return `表单「${key}」是「${modeLabel(option.mode)}」模式，标准新增/编辑必须选「列表弹窗」表单`
  }
  if (type === 'form' && option.mode === 'dialog') {
    return `表单「${key}」是「列表弹窗」模式，打开自定义表单请选其他模式的表单`
  }
  return ''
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
  ElMessage.success('已把页面默认接口复制到本操作')
}

/* ---------------- 预览 ---------------- */

/** 行对象 → 稳定键，仅用于表格与预览渲染，不写进配置 JSON */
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

/** 运行时 position 非 row 一律按 toolbar 处理 */
const toolbarActions = computed(() => actions.value.filter((row) => row.position !== 'row'))
const rowActions = computed(() => actions.value.filter((row) => row.position === 'row'))
const toolbarCount = computed(() => toolbarActions.value.length)
const rowCount = computed(() => rowActions.value.length)

/** 工具栏分区：缺省 inline；primary 单独主操作；其余键按首次出现顺序归并为菜单分组 */
function effectiveGroup(row: ActionRow): string {
  return row.group?.trim() || 'inline'
}

function isCustomGroup(row: ActionRow): boolean {
  const group = row.group?.trim()
  return Boolean(group) && !ACTION_RESERVED_GROUPS.includes(group!)
}

/** 切换分区：内置分区清掉菜单名；清空分区回到缺省 inline */
function setGroup(row: ActionRow, value: string | undefined) {
  const group = (value ?? '').trim()
  row.group = group || undefined
  if (!group || ACTION_RESERVED_GROUPS.includes(group)) {
    row.groupLabel = undefined
  }
}

/** 右侧详情里切换当前选中按钮的分区 */
function setInspectorGroup(value: string | undefined) {
  if (inspectorRow.value) {
    setGroup(inspectorRow.value, value)
  }
}

const toolbarPrimaryActions = computed(() =>
  toolbarActions.value.filter((row) => effectiveGroup(row) === 'primary')
)
const toolbarInlineActions = computed(() =>
  toolbarActions.value.filter((row) => effectiveGroup(row) === 'inline')
)
const toolbarMenuGroups = computed(() => {
  const groups: Array<{ key: string; label: string; actions: ActionRow[] }> = []
  for (const row of toolbarActions.value) {
    const group = effectiveGroup(row)
    if (ACTION_RESERVED_GROUPS.includes(group)) {
      continue
    }
    let item = groups.find((entry) => entry.key === group)
    if (!item) {
      item = { key: group, label: defaultGroupLabel(group, dictGroupLabels.value), actions: [] }
      groups.push(item)
    }
    item.actions.push(row)
    if (!item.label || item.label === defaultGroupLabel(group, dictGroupLabels.value)) {
      const label = row.groupLabel?.trim()
      if (label) {
        item.label = label
      }
    }
  }
  return groups
})

/** 与 ConfigurableList 的 MAX_INLINE_ROW_ACTIONS 保持一致 */
const MAX_INLINE_ROW_ACTIONS = 3
const inlineRowActions = computed(() => rowActions.value.slice(0, MAX_INLINE_ROW_ACTIONS))
const overflowRowActions = computed(() => rowActions.value.slice(MAX_INLINE_ROW_ACTIONS))
const overflowRowTip = computed(
  () =>
    `收进「更多」：${overflowRowActions.value.map((row) => row.label || '未命名').join('、')}`
)

/** primary 独立按钮：primary 实心蓝 / danger 实心红 / text 文字，其余白底描边 */
function primaryZonePreviewType(row: ActionRow): 'primary' | 'default' | 'danger' {
  if (row.buttonType === 'primary' || row.buttonType === 'danger') {
    return row.buttonType
  }
  return 'default'
}

/** inline 连体组：primary 实心蓝 / danger 危险 / 其余描边 */
function inlineZonePreviewType(row: ActionRow): 'primary' | 'default' | 'danger' {
  if (row.buttonType === 'primary' || row.buttonType === 'danger') {
    return row.buttonType
  }
  return 'default'
}

/** 行内样式：primary/danger 原样，其余归一到默认文字按钮 */
function rowPreviewType(row: ActionRow): 'primary' | 'default' | 'danger' | undefined {
  if (row.buttonType === 'danger') {
    return 'danger'
  }
  if (row.buttonType === 'primary') {
    return 'primary'
  }
  return undefined
}

/* ---------------- 选中行与右侧详情 ---------------- */

/** 用户显式选中的行；失效（被删/被整组替换）时回落到第一行 */
const selectedRow = ref<ActionRow | null>(null)

const inspectorRow = computed<ActionRow | null>(() => {
  const current = selectedRow.value
  if (current && actions.value.includes(current)) {
    return current
  }
  return actions.value[0] ?? null
})

const inspectorIndex = computed(() =>
  inspectorRow.value ? actions.value.indexOf(inspectorRow.value) + 1 : 0
)

const inspectorIssues = computed(() =>
  inspectorRow.value ? issuesOf(inspectorRow.value) : []
)

/** 弹窗外壳覆盖是低频项，默认收成一行摘要；切换按钮行时自动收起 */
const overrideOpen = ref(false)

function selectRow(row: ActionRow) {
  if (selectedRow.value === row) {
    return
  }
  selectedRow.value = row
  overrideOpen.value = false
}

function onRowClick(row: ActionRow) {
  selectRow(row)
}

function rowClassName({ row }: { row: ActionRow }) {
  return row === inspectorRow.value ? 'action-row is-selected' : 'action-row'
}

function overrideSummary(row: ActionRow) {
  const parts: string[] = []
  if (row.dialogTitle?.trim()) {
    parts.push(`标题「${row.dialogTitle.trim()}」`)
  }
  if (row.dialogWidth?.trim()) {
    parts.push(`宽 ${row.dialogWidth.trim()}`)
  }
  if (row.dialogSubmitText?.trim()) {
    parts.push(`提交「${row.dialogSubmitText.trim()}」`)
  }
  if (row.dialogCancelText?.trim()) {
    parts.push(`取消「${row.dialogCancelText.trim()}」`)
  }
  if (row.dialogSuccessMessage?.trim()) {
    parts.push('成功提示')
  }
  if (row.dialogReloadAfterSubmit !== undefined) {
    parts.push(row.dialogReloadAfterSubmit ? '提交后刷新' : '提交后不刷新')
  }
  return parts.length ? parts.join(' · ') : '未设置 · 跟随页面默认'
}

/* ---------------- 校验：只做提示，不拦保存（后端另有校验） ---------------- */

const duplicateActions = computed(() => {
  const counts = new Map<string, number>()
  for (const row of actions.value) {
    const name = row.action?.trim()
    if (!name) {
      continue
    }
    counts.set(name, (counts.get(name) ?? 0) + 1)
  }
  return new Set(
    [...counts.entries()].filter(([, count]) => count > 1).map(([name]) => name)
  )
})

function issuesOf(row: ActionRow): string[] {
  const issues: string[] = []
  const type = effectiveType(row)
  if (!row.label?.trim()) {
    issues.push('未填按钮文案 label')
  }
  if (!row.action?.trim()) {
    issues.push('未填动作名 action')
  } else if (duplicateActions.value.has(row.action.trim())) {
    issues.push('动作名 action 重复')
  }
  if (needsDialogForm(row) && !effectiveFormKey(row)) {
    issues.push('未选弹窗表单，页面默认也未设置')
  }
  if (type === 'form' && !row.formKey?.trim()) {
    issues.push('打开自定义表单必须选 formKey')
  }
  if (type === 'download' && !row.submitApi?.trim()) {
    issues.push('下载/导出必须填接口地址 submit.api')
  }
  if (type === 'request' && !row.submitApi?.trim()) {
    issues.push('接口操作必须填接口地址 submit.api')
  }
  if (type === 'batch-delete' && props.selectable === false) {
    issues.push('批量删除需要在「页面设置」打开「可多选 selectable」')
  }
  const modeWarning = formModeWarning(row)
  if (modeWarning) {
    issues.push(modeWarning)
  }
  if (row.position !== 'row') {
    const group = row.group?.trim()
    if (group && group.length > 32) {
      issues.push('分区 group 不能超过 32 个字符')
    }
    if (row.groupLabel?.trim()) {
      if (!group) {
        issues.push('填了菜单名 groupLabel 但未选分区 group')
      } else if (ACTION_RESERVED_GROUPS.includes(group)) {
        issues.push('primary / inline 是内置分区，不需要菜单名 groupLabel')
      } else if (row.groupLabel.trim().length > 16) {
        issues.push('菜单名 groupLabel 不能超过 16 个字符')
      }
    }
  }
  return issues
}

const issueActionCount = computed(
  () => actions.value.filter((row) => issuesOf(row).length > 0).length
)

/** 「配置」徽标计数：该按钮已配的专属项与规则数，便于一眼看出哪些按钮配过高级项 */
function advancedCount(row: ActionRow) {
  const type = effectiveType(row)
  let count = 0

  const countDialog = () => {
    let total = 0
    if (row.formKey?.trim()) {
      total++
    }
    if (row.dialogTitle?.trim()) {
      total++
    }
    if (row.dialogWidth?.trim()) {
      total++
    }
    if (row.dialogSubmitText?.trim()) {
      total++
    }
    if (row.dialogCancelText?.trim()) {
      total++
    }
    if (row.dialogSuccessMessage?.trim()) {
      total++
    }
    if (row.dialogReloadAfterSubmit !== undefined) {
      total++
    }
    return total
  }

  const countSubmit = () => {
    let total = 0
    if (row.submitApi?.trim()) {
      total++
    }
    if (row.detailApi?.trim()) {
      total++
    }
    if (row.submitMethod?.trim()) {
      total++
    }
    return total
  }

  if (type === 'create' || type === 'edit') {
    count += countDialog()
    count += countSubmit()
    if (row.selectionMode?.trim()) {
      count++
    }
    if ((row.seedFromSelection ?? []).some((pair) => pair.key?.trim())) {
      count++
    }
  } else if (type === 'form') {
    if (row.formKey?.trim()) {
      count++
    }
  } else if (type === 'delete' || type === 'batch-delete') {
    count += countSubmit()
    if (row.submitIdsField?.trim()) {
      count++
    }
    if (row.confirmTitle?.trim()) {
      count++
    }
    if (row.confirmMessage?.trim()) {
      count++
    }
    if (row.selectionMode?.trim()) {
      count++
    }
  } else if (type === 'download') {
    count += countSubmit()
    if (row.submitFileName?.trim()) {
      count++
    }
  } else if (type === 'request') {
    count += countSubmit()
    if (row.confirmTitle?.trim()) {
      count++
    }
    if (row.confirmMessage?.trim()) {
      count++
    }
    if (row.successMessage?.trim()) {
      count++
    }
    if (row.submitReloadAfterSubmit !== undefined) {
      count++
    }
  }

  if (row.position === 'row') {
    if (row.visibleWhen) {
      count++
    }
    if (row.disabledWhen) {
      count++
    }
  } else if (supportsSkipRule(row)) {
    if (row.skipWhen || row.disabledWhen) {
      count++
    }
    if (row.skippedLabel?.trim()) {
      count++
    }
  }
  return count
}

/* ---------------- 类型专属区块显隐 ---------------- */

function showSelectionSection(row: ActionRow) {
  const type = effectiveType(row)
  if (type === 'create') {
    return true
  }
  if (type === 'delete' || type === 'batch-delete') {
    return row.position !== 'row' || Boolean(row.selectionMode?.trim())
  }
  return false
}

function showSelectionModeField(row: ActionRow) {
  const type = effectiveType(row)
  if (type === 'create') {
    return row.position !== 'row' || Boolean(row.selectionMode?.trim())
  }
  return type === 'delete' || type === 'batch-delete'
}

/** 工具栏删除 / 批量删除用 skipWhen 跳过行 */
function supportsSkipRule(row: ActionRow) {
  const type = effectiveType(row)
  return row.position !== 'row' && (type === 'delete' || type === 'batch-delete')
}

function hasRuleSection(row: ActionRow) {
  return row.position === 'row' || supportsSkipRule(row)
}

/** 兼容旧配置：skipWhen 缺失时运行时回落到 disabledWhen */
function skipRuleOf(row: ActionRow): ActionRuleRow | undefined {
  return row.skipWhen ?? row.disabledWhen
}

function setSkipRule(row: ActionRow, rule: ActionRuleRow | undefined) {
  row.skipWhen = rule
  // 运行时 skipWhen 优先；清掉旧字段，避免移除新条件后又回落到旧条件
  row.disabledWhen = undefined
}

/* ---------------- 行操作 ---------------- */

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

function createRow(): ActionRow {
  return {
    action: uniqueAction('custom'),
    label: '自定义按钮',
    position: 'row',
    actionType: 'custom',
  }
}

function addPreset(preset: (typeof ACTION_PRESETS)[number]) {
  const row: ActionRow = {
    action: uniqueAction(preset.actionBase),
    label: preset.buttonLabel,
    position: preset.position,
    actionType: preset.type,
  }
  if (preset.position !== 'row' && preset.group) {
    row.group = preset.group
  }
  actions.value.push(row)
  // 预设按钮通常还要选表单/填接口，添加后直接选中，右侧即可继续配置
  selectRow(row)
}

function addByCommand(command: unknown) {
  const key = String(command ?? '')
  if (key === '__custom') {
    const row = createRow()
    actions.value.push(row)
    selectRow(row)
    return
  }
  const preset = ACTION_PRESETS.find((item) => item.type === key)
  if (preset) {
    addPreset(preset)
  }
}

/** 输入目标位置后移动整行：值会被夹在 1..N，序号始终连续 */
function moveToIndex(row: ActionRow, value: number | null | undefined) {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return
  }
  const list = actions.value
  const from = list.indexOf(row)
  if (from < 0) {
    return
  }
  const to = Math.min(Math.max(Math.trunc(value), 1), list.length) - 1
  if (to === from) {
    return
  }
  const [item] = list.splice(from, 1)
  list.splice(to, 0, item)
  // 移动后详情继续停在这一个按钮上，不跟着「第一行」跳走
  selectedRow.value = row
}

function duplicateRow(row: ActionRow) {
  const index = actions.value.indexOf(row)
  if (index < 0) {
    return
  }
  // 行结构是可 JSON 化的纯数据，深拷贝一份作为副本
  const copy = JSON.parse(JSON.stringify(row)) as ActionRow
  copy.action = uniqueAction(copy.action?.trim() || 'action')
  copy.label = `${copy.label?.trim() || '按钮'} 副本`
  actions.value.splice(index + 1, 0, copy)
  selectRow(copy)
}

function removeRow(row: ActionRow) {
  const index = actions.value.indexOf(row)
  if (index < 0) {
    return
  }
  actions.value.splice(index, 1)
  const next = actions.value[Math.min(index, actions.value.length - 1)]
  selectedRow.value = next ?? null
  overrideOpen.value = false
}

onMounted(() => {
  void ensureOptions()
})
</script>

<style scoped src="./editor.css"></style>
