<template>
  <section class="education-page list-config-page">
    <div class="list-config-layout">
      <!-- 左树：按后台菜单结构归类。绿色=该菜单页面已接入可配置列表，灰色=未接入 -->
      <aside class="panel-card list-config-tree-panel">
        <div class="list-config-tree-head">
          <span class="panel-title">菜单结构</span>
          <el-tag v-if="!menuCatalogLoading" size="small" type="info" effect="plain"
            >{{ menuPageCount }} 个页面</el-tag
          >
        </div>
        <el-input
          v-model="menuFilterText"
          class="list-config-menu-search"
          placeholder="搜索菜单名称"
          clearable
        />
        <div class="list-config-legend">
          <span><i class="legend-dot is-configured" />已配置</span>
          <span><i class="legend-dot is-unconfigured" />未配置</span>
        </div>
        <div class="list-config-tree-scroll">
          <el-tree
            ref="menuTreeRef"
            class="list-config-tree"
            :data="menuTreeData"
            node-key="key"
            :props="{ label: 'name', children: 'children' }"
            :filter-node-method="filterMenuNode"
            :default-expanded-keys="expandedMenuKeys"
            highlight-current
            :expand-on-click-node="false"
            @node-click="handleMenuNodeClick"
          >
            <template #default="{ data }">
              <span
                class="menu-tree-row"
                :class="{
                  'is-synthetic': data.synthetic,
                  'is-empty-page': data.nodeType === 'menu' && data.configCount === 0,
                }"
              >
                <span class="menu-tree-name">{{ data.name }}</span>
                <el-tag
                  v-if="data.nodeType === 'menu'"
                  size="small"
                  :type="data.configCount > 0 ? 'success' : 'info'"
                  effect="plain"
                  >{{ data.configCount > 0 ? `已配置 ${data.configCount}` : '未配置' }}</el-tag
                >
                <span v-else class="menu-tree-count">{{ data.configCount || '' }}</span>
              </span>
            </template>
          </el-tree>
          <div v-if="menuCatalogFailed" class="list-config-tree-empty">
            菜单结构加载失败，暂只能查看全部配置
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel list-config-main">
        <article v-if="listConfigSectionError" class="education-empty">
          {{ listConfigSectionError }}
        </article>
        <template v-else>
          <div class="list-config-scope-bar">
            <span class="list-config-scope-title">{{ selectedScopeTitle }}</span>
            <span class="education-context-text"
              >共 {{ listConfigTotal }} 条配置{{ selectedScopeHint }}</span
            >
          </div>
          <div class="table-toolbar">
            <el-button @click="guideDialogVisible = true">使用教程</el-button>
            <el-button
              v-if="permissions.canManageListConfigs"
              type="primary"
              @click="openCreateListConfigDialog()"
              >新增配置</el-button
            >
            <el-button
              :icon="Refresh"
              circle
              :loading="listConfigLoading"
              @click="refreshConfigData"
            />
          </div>

          <TableFillBox v-if="listConfigRecords.length" v-slot="{ height }">
            <el-table
              ref="listConfigTableRef"
              :data="listConfigRecords"
              border
              row-key="id"
              highlight-current-row
              v-loading="listConfigLoading"
              :height="height"
              :cell-class-name="sort.cellClass"
              @sort-change="sort.onSortChange"
            >
              <el-table-column
                prop="resourceCode"
                label="资源编码"
                min-width="150"
                show-overflow-tooltip
                fixed="left"
                sortable="custom"
              />
              <el-table-column
                prop="resourceName"
                label="资源名称"
                min-width="120"
                show-overflow-tooltip
                sortable="custom"
              />
              <el-table-column label="所属菜单" min-width="140" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="menuNameOf(row.menuCode)">{{ menuNameOf(row.menuCode) }}</span>
                  <el-tag v-else-if="row.menuCode" size="small" type="warning" effect="plain"
                    >菜单已删除</el-tag
                  >
                  <span v-else class="education-context-text">未挂菜单</span>
                </template>
              </el-table-column>
              <el-table-column prop="endpoint" label="分页接口" min-width="220" sortable="custom">
                <template #default="{ row }">
                  <div class="endpoint-cell">
                    <span class="endpoint-text">{{ row.endpoint }}</span>
                    <el-tag
                      v-if="row.queryTable"
                      size="small"
                      type="success"
                      effect="plain"
                      :title="`通用查询表:${row.queryTable}`"
                      >通用 · {{ row.queryTable }}</el-tag
                    >
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="关联数据源" min-width="220">
                <template #default="{ row }">
                  <template v-if="referencedLoaders(row).length">
                    <el-tooltip
                      v-for="code in referencedLoaders(row)"
                      :key="code"
                      :content="dataSourceEndpointHint(code)"
                      placement="top"
                    >
                      <el-tag size="small" class="source-ref-tag" :type="sourceRefTagType(code)">
                        {{ code }}
                      </el-tag>
                    </el-tooltip>
                  </template>
                  <span v-else class="education-context-text">-</span>
                </template>
              </el-table-column>
              <el-table-column
                prop="pageSize"
                label="每页条数"
                width="90"
                align="right"
                sortable="custom"
              />
              <el-table-column label="状态" width="100" prop="status" sortable="custom">
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)">{{
                    statusLabel(row.status, statusLabelMap)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column
                prop="remark"
                label="备注"
                min-width="150"
                show-overflow-tooltip
                sortable="custom"
              />
              <el-table-column
                v-if="permissions.canManageListConfigs"
                label="操作"
                width="150"
                fixed="right"
              >
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button text type="primary" @click="openEditListConfigDialog(row)"
                      >编辑</el-button
                    >
                    <el-button
                      text
                      type="danger"
                      :disabled="seedListConfigIds.has(row.id)"
                      @click="handleDeleteListConfig(row)"
                      >删除</el-button
                    >
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
          <div v-else class="list-config-scope-empty">
            <el-empty :description="emptyScopeText" :image-size="80">
              <el-button
                v-if="permissions.canManageListConfigs && selectedPageMenuCode"
                type="primary"
                @click="openCreateListConfigDialog(selectedPageMenuCode || undefined)"
                >为该菜单新增配置</el-button
              >
            </el-empty>
          </div>
          <el-pagination
            v-if="listConfigTotal > 0"
            v-model:current-page="listConfigPage"
            v-model:page-size="listConfigPageSize"
            :total="listConfigTotal"
            :page-sizes="[20, 50, 100, 200]"
            layout="total, sizes, prev, pager, next, jumper"
            @current-change="handlePageChange"
            @size-change="handlePageSizeChange"
          />
        </template>
      </article>
    </div>

    <el-dialog
      v-model="listConfigDialogVisible"
      :title="listConfigDialogMode === 'create' ? '新增列表配置' : '编辑列表配置'"
      fullscreen
      class="list-config-dialog"
    >
      <el-alert
        v-if="listConfigFormError"
        :title="listConfigFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <!-- 从现有配置复制(仅新增模式) -->
      <div v-if="listConfigDialogMode === 'create'" class="copy-source">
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
        ref="listConfigFormRef"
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
            v-if="listConfigDialogMode === 'create'"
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

        <!-- 配置分区编辑:一级页签,不再套二级页签 -->
        <el-tabs v-model="activeEditTab" class="editor-tabs" @tab-change="onEditTabChange">
          <el-tab-pane label="表格列" name="columns">
            <div class="editor-block-desc tab-pane-desc">
              这个页面显示哪些列，以及每列的标题、渲染方式、宽度与统计。常用项直接在表格里改，
              其余点「更多」展开；顶部预览按当前配置实时渲染。
            </div>
            <ColumnEditor
              v-model="formState.columns"
              :endpoint="listConfigForm.endpoint"
              :paged="formState.page.paged"
            />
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
        <el-button @click="listConfigDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="listConfigSubmitting" @click="submitListConfig">
          {{ listConfigDialogMode === 'create' ? '创建配置' : '保存编辑' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 使用教程弹窗 -->
    <el-dialog v-model="guideDialogVisible" title="列表配置使用教程" width="820px" top="6vh">
      <el-tabs>
        <el-tab-pane label="常见操作">
          <div class="guide-section">
            <h4 class="guide-title">这个功能是什么?</h4>
            <p class="guide-text">
              「列表配置」把页面的 <b>表格列</b>、<b>查询条件</b>、<b>按钮</b>、<b>新增/编辑弹窗</b>
              收敛成一条配置。 改完保存立即生效,不用改代码、不用重新发版。系统设置里的「用户管理 /
              角色管理 / 系统参数」就是用它搭的(内置配置)。
            </p>
            <p class="guide-text">
              左侧按后台菜单归类：绿色「已配置」表示该菜单页面已接入可配置列表；灰色「未配置」
              表示还没接入（可能是手写页面，也可能只是尚未配置）。「未挂菜单的配置」收纳还没关联
              菜单的配置，不会因为归类而丢失。
            </p>
          </div>
          <div v-for="step in guideSteps" :key="step.title" class="guide-section">
            <h4 class="guide-title">{{ step.title }}</h4>
            <ol class="guide-list">
              <li v-for="(line, i) in step.lines" :key="i">{{ line }}</li>
            </ol>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">常见提醒</h4>
            <ul class="guide-list">
              <li>
                所有「字段名 prop / field /
                action」都必须跟后端/页面代码对得上,写错该列不显示、该按钮不渲染。
              </li>
              <li>
                状态列想显示彩色标签:列类型选 <code>dict</code>,填字典类型(如
                <code>common_status</code>),再在标签颜色里给值配颜色。
              </li>
              <li>不确定怎么做时,先点「新增配置 → 从现有配置复制」,复制一条改,最省事。</li>
              <li>配置改完保存即生效,不需要发版。</li>
            </ul>
          </div>
        </el-tab-pane>

        <el-tab-pane label="字段速查">
          <div v-for="group in fieldGuideGroups" :key="group.title" class="guide-section">
            <h4 class="guide-title">{{ group.title }}</h4>
            <table class="guide-table">
              <thead>
                <tr>
                  <th>字段</th>
                  <th>含义</th>
                  <th>可选值 / 示例</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in group.rows" :key="row.field">
                  <td>
                    <code>{{ row.field }}</code>
                  </td>
                  <td>{{ row.meaning }}</td>
                  <td>{{ row.values }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="学习资料">
          <div class="guide-section">
            <h4 class="guide-title">前端控件长什么样、有哪些属性?</h4>
            <p class="guide-text">
              本系统的页面是基于 <b>Element Plus</b>(一个 Vue
              组件库)搭的。表格、输入框、下拉、按钮、表单的所有显示属性, 都以 Element Plus
              官方中文文档为准。按需点进对应组件页查:
            </p>
            <ul class="guide-list">
              <li>
                <a href="https://element-plus.org/zh-CN/" target="_blank" rel="noopener"
                  >Element Plus 官方中文文档(总入口)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/table.html"
                  target="_blank"
                  rel="noopener"
                  >表格 Table(查列的宽度/省略/对齐等)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/form.html"
                  target="_blank"
                  rel="noopener"
                  >表单 Form(查字段布局、校验)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/button.html"
                  target="_blank"
                  rel="noopener"
                  >按钮 Button(查颜色/禁用)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/select.html"
                  target="_blank"
                  rel="noopener"
                  >下拉选择 Select↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/date-picker.html"
                  target="_blank"
                  rel="noopener"
                  >日期选择 DatePicker↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/tag.html"
                  target="_blank"
                  rel="noopener"
                  >标签 Tag(查颜色取值)↗</a
                >
              </li>
            </ul>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">完全不懂 JSON?</h4>
            <p class="guide-text">表单编辑模式下你不需要写 JSON。但如果想了解 JSON 是什么:</p>
            <ul class="guide-list">
              <li>
                <a
                  href="https://www.runoob.com/json/json-tutorial.html"
                  target="_blank"
                  rel="noopener"
                  >JSON 教程(菜鸟教程,含语法与示例)↗</a
                >
              </li>
            </ul>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">完整配置契约文档</h4>
            <p class="guide-text">
              仓库内
              <code>docs/config-contract.md</code>
              有更详细的配置结构说明,交给后端/前端同事对细节即可。
            </p>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { useTableSort } from '@cornerstone/core/composables/use-table-sort'
import { useListConfigStore } from '@cornerstone/core/stores/listConfig'
import { useFormConfigStore } from '@cornerstone/core/stores/formConfig'
import {
  createListConfig,
  deleteListConfig,
  fetchListConfigDetail,
  fetchListConfigMenuCatalog,
  fetchListConfigOptions,
  fetchListConfigPage,
  fetchFeaturePages,
  updateListConfig,
} from '@cornerstone/core/api/system'
import type {
  FeaturePage,
  ListConfigOption,
  ListConfigSummary,
  SystemMenuTreeNode,
} from '@cornerstone/core/api/system'
import ColumnEditor from '@cornerstone/core/components/ListConfigEditor/ColumnEditor.vue'
import QueryEditor from '@cornerstone/core/components/ListConfigEditor/QueryEditor.vue'
import ActionEditor from '@cornerstone/core/components/ListConfigEditor/ActionEditor.vue'
import ShellEditor from '@cornerstone/core/components/ListConfigEditor/ShellEditor.vue'
import CrudEditor from '@cornerstone/core/components/ListConfigEditor/CrudEditor.vue'
import JsonModePanel from '@cornerstone/core/components/ListConfigEditor/JsonModePanel.vue'
import { parseFormSurfaceConfig } from '@cornerstone/core/components/ConfigurableFormSurface/types'
import {
  OPTIONS_LOADER_OPTIONS,
  actionsToJson,
  columnsToJson,
  createBlankFormState,
  crudToJson,
  dialogShellToJson,
  pageShellToJson,
  parseActions,
  parseColumns,
  parseCrud,
  parseDialogShell,
  parsePageShell,
  parseQuery,
  queryToJson,
  rendererChoices,
  type ListConfigFormState,
} from '@cornerstone/core/components/ListConfigEditor/types'
import {
  ensureStatusDictLoaded,
  statusLabel,
  statusTagType,
  toMessage,
  trimToUndefined,
  useStatusLabelMap,
  useStatusOptions,
  useSystemPermissions,
} from './shared'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'

const listConfigStore = useListConfigStore()
const formConfigStore = useFormConfigStore()
const dataSourceStore = useDataSourceStore()
const permissions = useSystemPermissions()
const statusOptions = useStatusOptions()
const statusLabelMap = useStatusLabelMap()

const listConfigSectionError = ref('')
const listConfigLoading = ref(false)
const listConfigRecords = ref<ListConfigSummary[]>([])
const listConfigDialogVisible = ref(false)
const listConfigDialogMode = ref<'create' | 'edit'>('create')
const listConfigSubmitting = ref(false)
const listConfigFormError = ref('')
const selectedListConfig = ref<ListConfigSummary | null>(null)
// V20 种子的三条内置配置(id 1-3)支撑系统设置三个列表页,后端禁删,前端同步禁用删除按钮
const seedListConfigIds = new Set(['1', '2', '3'])

/* ---------------- 右表分页与排序 ---------------- */

/**
 * 配置数量会持续增长,进页面只取第一页;左树点击时带着范围参数重新查询。
 * 全量记录既撑不住首屏,也让徽标/复制下拉依赖"数据恰好都在内存里"。
 */
const listConfigPage = ref(1)
const listConfigPageSize = ref(20)
const listConfigTotal = ref(0)
/** 请求令牌:连续切左树/翻页时只认最后一次请求的响应 */
let listConfigFetchToken = 0
const listConfigTableRef = ref<{ clearSort: () => void } | null>(null)
const sort = useTableSort({
  onSorted: () => {
    listConfigPage.value = 1
    void loadListConfigPage()
  },
  clearTableSort: () => listConfigTableRef.value?.clearSort(),
})
/** 新增弹窗「从现有配置复制」的下拉:打开弹窗才拉,只查编码/名称/归属/状态,不含 JSON */
const copySourceOptions = ref<ListConfigOption[]>([])

/* ---------------- 菜单归类 ---------------- */

/**
 * 左树节点。key 用 menu:<menuCode> 与 @@all/@@unlinked 前缀，
 * 不用 menuCode 直接当 key：同一个菜单下可能挂多条配置，但节点只需一个键。
 */
interface ListConfigMenuNode {
  key: string
  name: string
  menuCode?: string
  nodeType?: 'catalog' | 'menu'
  configCount: number
  synthetic?: boolean
  children?: ListConfigMenuNode[]
}

const menuCatalog = ref<SystemMenuTreeNode[]>([])
const menuCatalogLoading = ref(false)
const menuCatalogFailed = ref(false)
const menuFilterText = ref('')
const selectedMenuCode = ref('@@all')
const menuTreeRef = ref<{
  filter: (value: string) => void
  setCurrentKey?: (key: string) => void
} | null>(null)

/**
 * 菜单编码 → 该菜单直接关联的配置条数。由后端随菜单目录一次返回:
 * 右表分页后前端手里只有当前页,不能再靠全量记录统计徽标。
 */
const configCountByMenuCode = ref<Record<string, number>>({})
/** 「全部列表配置」与「未挂菜单的配置」徽标条数,同样来自后端统计 */
const configTotalAll = ref(0)
const configUnlinkedTotal = ref(0)

/** 菜单编码 → 菜单名，列表「所属菜单」列与左树共用 */
const menuLabelByCode = computed(() => {
  const labels = new Map<string, string>()
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      labels.set(node.menuCode, node.menuName)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return labels
})

/** 后台页面节点总数：左树头部徽标 */
const menuPageCount = computed(() => {
  let count = 0
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      if (node.menuType === 'menu') {
        count += 1
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return count
})

/**
 * 默认展开的节点键。菜单目录是异步加载的，default-expand-all 只在初始挂载时生效，
 * 数据晚到就只剩折叠状态；用响应式的 default-expanded-keys 才能在加载后自动展开。
 */
const expandedMenuKeys = computed(() => {
  const keys: string[] = []
  const walk = (nodes: SystemMenuTreeNode[]) => {
    for (const node of nodes) {
      keys.push(`menu:${node.menuCode}`)
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menuCatalog.value)
  return keys
})

const menuTreeData = computed<ListConfigMenuNode[]>(() => {
  const build = (nodes: SystemMenuTreeNode[]): ListConfigMenuNode[] =>
    nodes.map((node) => {
      const children = node.children?.length ? build(node.children) : undefined
      const own = node.menuType === 'menu' ? (configCountByMenuCode.value[node.menuCode] ?? 0) : 0
      const childCount = children?.reduce((sum, child) => sum + child.configCount, 0) ?? 0
      return {
        key: `menu:${node.menuCode}`,
        name: node.menuName,
        menuCode: node.menuCode,
        nodeType: node.menuType === 'menu' ? 'menu' : 'catalog',
        configCount: own + childCount,
        children,
      }
    })
  return [
    {
      key: '@@all',
      name: '全部列表配置',
      configCount: configTotalAll.value,
      synthetic: true,
    },
    ...build(menuCatalog.value),
    {
      key: '@@unlinked',
      name: '未挂菜单的配置',
      configCount: configUnlinkedTotal.value,
      synthetic: true,
    },
  ]
})

/** 编辑弹窗「所属菜单」下拉：只有页面节点可选，目录置灰但仍可展开定位 */
const menuSelectTreeData = computed(() => {
  const build = (nodes: SystemMenuTreeNode[]): Array<Record<string, unknown>> =>
    nodes.map((node) => ({
      value: node.menuCode,
      label: node.menuName,
      disabled: node.menuType !== 'menu',
      children: node.children?.length ? build(node.children) : undefined,
    }))
  return build(menuCatalog.value)
})

const selectedMenuNode = computed<ListConfigMenuNode | null>(() => {
  const find = (nodes: ListConfigMenuNode[]): ListConfigMenuNode | null => {
    for (const node of nodes) {
      if (node.key === selectedMenuCode.value) {
        return node
      }
      const hit = node.children ? find(node.children) : null
      if (hit) {
        return hit
      }
    }
    return null
  }
  return find(menuTreeData.value)
})

/** 「为该菜单新增配置」只在选中单个页面节点时出现（目录/全部/未挂菜单没有唯一归属） */
const selectedPageMenuCode = computed(() =>
  selectedMenuNode.value?.nodeType === 'menu' ? (selectedMenuNode.value.menuCode ?? null) : null
)

/** 当前左树范围 → 分页接口参数：目录节点的后代页面展开由后端完成，前端不再持有全量编码表 */
function selectedScopeParams(): { menuCode?: string; unlinked?: boolean } {
  if (selectedMenuCode.value === '@@all') {
    return {}
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return { unlinked: true }
  }
  const menuCode = selectedMenuNode.value?.menuCode
  return menuCode ? { menuCode } : {}
}

function handlePageChange() {
  void loadListConfigPage()
}

function handlePageSizeChange() {
  listConfigPage.value = 1
  void loadListConfigPage()
}

const selectedScopeTitle = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '全部列表配置'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '未挂菜单的配置'
  }
  return selectedMenuNode.value?.name ?? '列表配置'
})

const selectedScopeHint = computed(() => {
  if (selectedMenuCode.value === '@@all') {
    return '，按菜单查看请点左侧节点'
  }
  if (selectedMenuCode.value === '@@unlinked') {
    return '，这些配置还没关联到菜单页面'
  }
  if (selectedMenuNode.value?.nodeType === 'menu' && selectedMenuNode.value.configCount === 0) {
    return '，该菜单页面尚未接入可配置列表'
  }
  return ''
})

const emptyScopeText = computed(() => {
  if (selectedMenuCode.value === '@@unlinked') {
    return '没有未挂菜单的配置'
  }
  if (selectedMenuNode.value?.nodeType === 'catalog') {
    return '该目录下暂无列表配置'
  }
  if (selectedMenuNode.value?.nodeType === 'menu') {
    return '该菜单页面还没有列表配置（可能是手写页面，或尚未接入）'
  }
  return '暂无列表配置'
})

function menuNameOf(menuCode?: string | null) {
  if (!menuCode) {
    return ''
  }
  return menuLabelByCode.value.get(menuCode.trim()) ?? ''
}

function filterMenuNode(value: string, data: ListConfigMenuNode) {
  // 合成节点（全部/未挂菜单）始终保留，避免筛选后看不到全局入口
  return !value || Boolean(data.synthetic) || data.name.includes(value)
}

function handleMenuNodeClick(data: ListConfigMenuNode) {
  if (selectedMenuCode.value === data.key) {
    return
  }
  selectedMenuCode.value = data.key
  // 换范围回到第一页并重新查询:目录节点由后端展开后代页面,前端只传节点编码
  listConfigPage.value = 1
  void loadListConfigPage()
}

watch(menuFilterText, (value) => menuTreeRef.value?.filter(value))

async function loadMenuCatalog() {
  menuCatalogLoading.value = true
  menuCatalogFailed.value = false
  try {
    const catalog = await fetchListConfigMenuCatalog()
    menuCatalog.value = catalog.menus
    configCountByMenuCode.value = catalog.configCounts || {}
    configTotalAll.value = catalog.total
    configUnlinkedTotal.value = catalog.unlinkedTotal
    // 选中的菜单被删后树里已找不到:回落到「全部」,避免标题与右侧查询范围不一致
    if (
      selectedMenuCode.value !== '@@all' &&
      selectedMenuCode.value !== '@@unlinked' &&
      !selectedMenuNode.value
    ) {
      selectedMenuCode.value = '@@all'
      listConfigPage.value = 1
    }
    await nextTick()
    menuTreeRef.value?.setCurrentKey?.(selectedMenuCode.value)
  } catch {
    menuCatalog.value = []
    configCountByMenuCode.value = {}
    configTotalAll.value = 0
    configUnlinkedTotal.value = 0
    menuCatalogFailed.value = true
  } finally {
    menuCatalogLoading.value = false
  }
}

/** 页面功能清单：操作页签里按钮的功能键 featureKey 从这里选 */
const featurePages = ref<FeaturePage[]>([])

async function loadFeaturePages() {
  try {
    featurePages.value = await fetchFeaturePages()
  } catch {
    // 功能清单拉取失败不阻塞配置维护：按钮功能键退化为手填
    featurePages.value = []
  }
}

/** 顶级编辑分区:表格列 / 查询条件 / 页面设置 / 操作 / JSON */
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

/** 「通用查询」页签提示里的资源编码前缀：编辑态取已保存的资源编码，新增态取表单输入 */
const genericQueryResourceCode = computed(() =>
  listConfigDialogMode.value === 'create'
    ? listConfigForm.resourceCode.trim() || '{资源编码}'
    : selectedListConfig.value?.resourceCode || listConfigForm.resourceCode.trim() || '{资源编码}'
)
const genericQueryEndpointHint = computed(
  () => `/system/lists/${genericQueryResourceCode.value}/page 或 /system/lists/${genericQueryResourceCode.value}/list`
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

const listConfigFormRef = ref<FormInstance | null>(null)

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const listConfigRules: FormRules = {
  resourceCode: [
    {
      // required 只负责标签红星；真正的判定在 validator 里，因为编辑时这一格不渲染、不该拦
      required: true,
      validator: (_rule, value: string, callback) => {
        if (listConfigDialogMode.value === 'create' && !(value ?? '').trim()) {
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

const guideDialogVisible = ref(false)
const copySourceCode = ref('')

/* ---------------- 教程弹窗内容 ---------------- */

const guideSteps = [
  {
    title: '怎么加一列?',
    lines: [
      '进入「编辑」→「表格列」→ 点「添加列」。',
      '「数据字段名 prop」填后端返回的字段名(如 username);「列标题 label」填表头中文(如 账号)。',
      '想显示成日期、字典标签、开关样式,在表格的「渲染类型 type」里选对应类型；其余高级项点「更多」展开。',
      '顶部预览会按当前列配置实时渲染；点「从接口取样本比对」可取真实样本预览。',
      '调完点「创建配置 / 保存编辑」,保存后回到列表页刷新即可看到效果。',
    ],
  },
  {
    title: '怎么加一个查询条件(筛选)?',
    lines: [
      '进「编辑」→「查询条件」→ 点「添加查询条件」。',
      '「查询参数名 field」填查询参数(如 status);「标签 label」填筛选框前的文字。',
      '「控件类型 type」选输入框 / 下拉 / 字典下拉 / 日期。下拉可手填选项或引用现成数据源。',
      '注意:field 必须是后端分页接口支持的参数,否则填了不生效(详见字段速查)。',
    ],
  },
  {
    title: '怎么加一个按钮(比如「新增」)?',
    lines: [
      '进「编辑」→「操作」→ 点顶部「添加按钮 ▾」，选「新增/编辑/删除/批量删除/启用停用/独立表单/下载/接口操作」生成对应按钮，也可选「自定义按钮」。',
      '常用项直接在左侧表格里改：「按钮文案 label」「动作名 action」「位置」「点击行为 actionType」「样式」「功能键 featureKey」。',
      '功能键 featureKey 决定按钮对谁可见：从当前页面的页面功能里选，缺权限的人看不到也调不通；留空表示公开按钮。',
      '选中一行，右侧同屏配置：新增/编辑在「弹窗与表单」里选表单，在「提交接口」里填接口地址、请求方法；勾选语义与行规则也在右侧配。',
      '新增和编辑是两行独立按钮，可以各用一张表单、各走一个接口。',
      '行内留空时才回落到最下方「高级：页面默认值」里的默认配置。',
      '顶部「按钮预览」会按当前配置模拟工具栏与行内操作列；action 写错会不渲染，不确定动作名时看同页面已有按钮。',
    ],
  },
  {
    title: '怎么设置进页面先按哪列排?',
    lines: [
      '进「编辑」→「页面设置」→「默认排序 defaultSort」。',
      '点「添加排序列」可配多列,按行顺序生效:第一行是主排序,第二行起是次级排序(如「状态 asc → 创建时间 desc」);最多 5 列。',
      '排序字段只能从「表格列」里已勾选 sortable 的列中选,同一列不能重复;方向选倒序 desc 或正序 asc。',
      '留空则由后端实体注解/框架默认序兜底(通常创建时间倒序)。',
      '这些字段还必须在后端接口的排序白名单内,否则列表取数会返回 400(报错会列出可选字段)。',
    ],
  },
  {
    title: '怎么给「新增/编辑」弹窗加一个输入框?',
    lines: [
      '字段不再在列表配置里维护:进「表单配置」新建或编辑一张 mode=列表弹窗的表单,在里面加字段。',
      '回到「列表配置」→「操作」:分别选中「新增」「编辑」行，在右侧「弹窗与表单」里各选一张弹窗表单。',
      '字段名 field 填保存接口的字段名(如 displayName);标签 label 填弹窗里的文案。',
      '弹窗整页没配置字段时,页面上点新增/编辑会提示先配置。',
    ],
  },
  {
    title: '想改弹窗的标题、宽度或提交接口?',
    lines: [
      '页面级默认:进「编辑」→「操作」→ 最下方「高级：页面默认值」,改默认表单、标题、宽度与按钮文案。',
      '单个动作覆盖:选中「新增」「编辑」行，在右侧展开「弹窗外壳覆盖」直接填弹窗和提交接口;留空则用页面默认。',
      '新增和编辑可以是两张不同的表单、两个不同的接口,适合字段或提交规则不同的业务表单。',
    ],
  },
]

interface FieldGuideRow {
  field: string
  meaning: string
  values: string
}

interface FieldGuideGroup {
  title: string
  rows: FieldGuideRow[]
}

/** 说明表里的渲染器名字 = 底座内置 + 已装配业务模块登记的(未装配的模块不出现) */
const rendererValues = rendererChoices()
  .map((item) => item.value)
  .join(' / ')

/** 说明表里的数据源编码 = 底座内置候选;业务编码由「数据源配置」提供,编辑器可直接输入 */
const loaderValues = OPTIONS_LOADER_OPTIONS.map((item) => item.value).join(' / ')

const fieldGuideGroups: FieldGuideGroup[] = [
  {
    title: '表格列(columns)',
    rows: [
      { field: 'prop', meaning: '数据字段名,对应后端返回的字段', values: '如 username、status' },
      { field: 'label', meaning: '列标题,表头显示的中文', values: '如 账号、状态' },
      {
        field: 'type',
        meaning: '渲染类型',
        values: 'text(默认) / datetime / dict / boolean / tags / map',
      },
      { field: 'width', meaning: '列固定宽度', values: '数字,如 150' },
      { field: 'minWidth', meaning: '列最小宽度', values: '数字,如 140' },
      {
        field: 'showOverflowTooltip',
        meaning: '内容过长时显示省略 + 悬浮全文',
        values: 'true / false',
      },
      {
        field: 'dictType',
        meaning: 'type=dict 时的字典类型编码',
        values: '如 common_status(启用/停用)',
      },
      {
        field: 'tagTypeMap',
        meaning: '值 → 标签颜色(配色板见图册)',
        values: '如 active→success(绿)、disabled→info(灰)',
      },
      {
        field: 'trueLabel / falseLabel',
        meaning: 'type=boolean 的是/否文案',
        values: '如 是 / 否',
      },
      { field: 'valueMap', meaning: 'type=map 的值翻译映射', values: '如 auth→认证、system→系统' },
      {
        field: 'renderer',
        meaning: '特殊渲染器(普通列不要填)',
        values: rendererValues,
      },
    ],
  },
  {
    title: '查询条件(query)',
    rows: [
      {
        field: 'field',
        meaning: '查询参数名,必须后端支持',
        values: '如 keyword、status、institutionId',
      },
      { field: 'label', meaning: '筛选框前的文字', values: '如 关键字、状态' },
      { field: 'type', meaning: '控件类型', values: 'input / select / dict-select / date' },
      { field: 'placeholder', meaning: '输入框内的灰色提示', values: '如 请输入账号' },
      { field: 'defaultValue', meaning: '进入页面时默认带上的值', values: '如 active' },
      {
        field: 'options / optionsLoader',
        meaning: '下拉选项:手填列表 / 引用现成数据源',
        values: `数据源:${loaderValues};业务数据源编码在「数据源配置」里维护,可直接输入`,
      },
      { field: 'dictType', meaning: 'type=dict-select 时的字典类型', values: '如 common_status' },
    ],
  },
  {
    title: '按钮(actions)',
    rows: [
      {
        field: 'action',
        meaning: '页面代码里注册的动作名',
        values: '如 user-create、role-delete (写错不渲染)',
      },
      { field: 'label', meaning: '按钮显示文字', values: '如 新增用户、删除' },
      {
        field: 'position',
        meaning: '按钮位置(toolbar 的编辑/删除/启停作用于勾选行)',
        values: 'toolbar(表格上方) / row(行内)',
      },
      { field: 'buttonType', meaning: '按钮样式', values: 'primary / default / text / danger' },
      {
        field: 'featureKey',
        meaning: '按钮可见所需的页面功能键(不填=公开按钮)；须属于当前页面',
        values: '从「页面功能」里本页启用的功能中选，如 user-create',
      },
      {
        field: 'actionType',
        meaning: '点击后的行为；全部类型在编辑器里平铺可选，留空按 custom 处理（不再按名称推断）',
        values:
          'create / edit / delete / batch-delete / toggle-status / form / download / request / custom（分配角色、重置密码等业务动作选 custom，由页面代码实现）',
      },
      {
        field: 'formKey',
        meaning: '该按钮打开哪张表单:create/edit 选列表弹窗表单；form 选独立表单',
        values: '在「表单配置」页维护，如 system-configs:create',
      },
      {
        field: 'dialog',
        meaning: 'create/edit 的动作级弹窗外壳覆盖(标题/宽度/按钮/成功提示/是否刷新)',
        values: '{"title":"新增参数","width":"680px","successMessage":"已创建"}',
      },
      {
        field: 'submit',
        meaning: '右侧「提交接口」里的接口地址；留空才走「高级：页面默认值」',
        values:
          '{"api":"/system/config","method":"POST","payload":{"fields":["configKey"]}}；编辑用 {id} 占位',
      },
      {
        field: 'submit(下载/请求)',
        meaning: 'download 走 Blob 另存为，request 走普通请求后刷新；两者都支持 {id}/{字段名} 占位',
        values:
          '{"api":"/system/files/{id}/content","method":"GET","fileName":"{name}"} / {"api":"/system/files/cleanup-orphans","method":"POST","reloadAfterSubmit":true}',
      },
      {
        field: 'confirmTitle / confirmMessage',
        meaning: 'delete/batch-delete/request 的确认框标题与正文；正文支持 {name} 与 {Resource}',
        values: '{"confirmTitle":"删除文件"}；request 两项都留空则直接执行',
      },
      {
        field: 'successMessage',
        meaning: 'request 的成功提示；{result} 为响应 data（如清理条数）',
        values: '{"successMessage":"本次清理 {result} 个文件"}',
      },
      {
        field: 'selectionMode / seedFromSelection',
        meaning: '工具栏动作的勾选数量（single=恰好一条）；create 可从勾选行预填表单字段',
        values: 'selectionMode="single"；seedFromSelection={"parentId":"id"}',
      },
      {
        field: 'visibleWhen / disabledWhen',
        meaning: '行内按钮：条件不成立就不显示 / 条件成立就置灰',
        values: '{"field":"isSystem","op":"eq","value":true}；op 支持 eq/ne/in/notIn/empty/notEmpty/truthy/falsy',
      },
      {
        field: 'skipWhen / skippedLabel',
        meaning: '工具栏删除 / 批量删除：命中的行自动跳过，及跳过原因短语',
        values: '{"field":"bizId","op":"notEmpty"} / "已绑定业务数据"',
      },
    ],
  },
  {
    title: '弹窗表单字段(form，在「表单配置」维护)',
    rows: [
      {
        field: 'field',
        meaning: '表单字段名(与保存接口字段一致)',
        values: '如 displayName、phone',
      },
      { field: 'label', meaning: '字段标题', values: '如 显示名称' },
      {
        field: 'type',
        meaning: '控件类型',
        values:
          'input / password / textarea / number / select / dict-select / switch / checkbox-group / radio / permission-groups / date / tags / custom',
      },
      { field: 'placeholder', meaning: '输入提示', values: '如 请输入姓名' },
      { field: 'tip', meaning: '字段下方的辅助说明', values: '可空' },
      { field: 'gridSpan', meaning: '占一行 / 半行', values: '1(半行,默认) / 2(整行)' },
      {
        field: 'showOn / disabledOn',
        meaning: '新增/编辑时的显示与禁用',
        values: '["create"] / ["edit"] / ["create","edit"]',
      },
      {
        field: 'options / optionsLoader',
        meaning: '下拉/单选/多选的选项来源',
        values: '同查询条件',
      },
      { field: 'dictType', meaning: 'type=dict-select 的字典类型', values: '如 common_status' },
      { field: 'required', meaning: '是否必填', values: 'true / false' },
      { field: 'defaultValue', meaning: '新增时的初始值', values: '开关填 true/false,数字填数字' },
      {
        field: 'maxlength / min / max / rows',
        meaning: '输入限制(按控件类型显示)',
        values: '数字',
      },
      { field: 'clearable', meaning: '是否可一键清空', values: 'true / false' },
      { field: 'onChange', meaning: '字段联动钩子(普通配置不用填)', values: '页面注册的钩子名' },
    ],
  },
  {
    title: '页面设置(page)',
    rows: [
      {
        field: 'description',
        meaning: '说明行(只写「怎么生效」;页面标题取菜单名,条数由分页器承担)',
        values: '如 配置改完保存即生效',
      },
      { field: 'emptyText', meaning: '表格空数据文案', values: '暂无数据' },
      {
        field: 'paged',
        meaning: '是否分页取数;填 false 走全量数组接口(不显示分页器,排序仍走后端)',
        values: 'true / false(缺省 true)',
      },
      {
        field: 'queryConditions',
        meaning:
          '筛选是否统一走 conditions 协议(后端须已接入 QueryConditionSupport 或 @QueryField 注解)',
        values: 'true / false(缺省 false)',
      },
      {
        field: 'defaultSort',
        meaning: '页面默认排序,可多列、按数组顺序生效;前端进页面时显式下发,覆盖后端注解默认序',
        values:
          '{"field":"createdAt","order":"desc"} 或数组 [{...},{...}](最多 5 列);field 须是 sortable 列且在后端白名单内',
      },
      {
        field: 'rowKey / displayField',
        meaning: '行主键与行展示字段;缺省 id / 按 name、displayName 等猜测',
        values: '如 fileId / fileName',
      },
      {
        field: 'selectableWhen',
        meaning: '勾选框可用规则;条件不成立的行不渲染勾选框,也不会被批量操作选中',
        values: '{"field":"bizId","op":"empty"}；op 同动作行规则',
      },
    ],
  },
  {
    title: '弹窗显示(dialog，页面默认)',
    rows: [
      {
        field: 'formKey',
        meaning: '默认弹窗表单键；动作没单独选表单时使用',
        values: '如 system-configs:dialog',
      },
      { field: 'width', meaning: '弹窗宽度', values: '如 680px' },
      { field: 'createTitle / editTitle', meaning: '新增/编辑标题', values: '如 新增用户' },
      { field: 'submitText / cancelText', meaning: '底部按钮文案', values: '保存 / 取消' },
      { field: 'createMessage / updateMessage', meaning: '成功提示', values: '如 用户已创建' },
      { field: 'reloadAfterSubmit', meaning: '提交后是否刷新列表', values: 'true / false' },
    ],
  },
]

/* ---------------- 数据加载 ---------------- */

/**
 * 提取某条列表配置引用的全部 optionsLoader 数据源编码(列渲染/查询条件/弹窗表单)。
 * 用于「关联数据源」列:让用户看清这个页面用到了哪些下拉数据接口。
 */
function referencedLoaders(row: ListConfigSummary): string[] {
  const codes = new Set<string>()
  const scan = (raw: string | null | undefined) => {
    if (!raw || !raw.trim()) {
      return
    }
    try {
      const parsed: unknown = JSON.parse(raw)
      if (!Array.isArray(parsed)) {
        return
      }
      for (const item of parsed) {
        if (item && typeof item === 'object') {
          const loader = (item as Record<string, unknown>).optionsLoader
          if (typeof loader === 'string' && loader.trim()) {
            codes.add(loader.trim())
          }
        }
      }
    } catch {
      // 忽略单条 JSON 解析失败,不阻断整页
    }
  }
  scan(row.columnsJson)
  scan(row.queryJson)
  try {
    const form = row.formJson ? JSON.parse(row.formJson) : null
    const fields =
      form && Array.isArray((form as { fields?: unknown }).fields)
        ? (form as { fields: unknown[] }).fields
        : []
    for (const field of fields) {
      if (field && typeof field === 'object') {
        const loader = (field as Record<string, unknown>).optionsLoader
        if (typeof loader === 'string' && loader.trim()) {
          codes.add(loader.trim())
        }
      }
    }
  } catch {
    // 表单 JSON 解析失败忽略
  }
  return Array.from(codes).sort()
}

/** 数据源编码 → 接口路径/字典类型提示(来自已配置的数据源定义) */
function dataSourceEndpointHint(code: string): string {
  const definition = dataSourceStore.getDefinition(code)
  if (definition) {
    return definition.sourceType === 'dict'
      ? `${code}:字典 ${definition.dictType || ''}`
      : `${code}:${definition.endpoint || ''}`
  }
  return code
}

function sourceRefTagType(code: string): 'primary' | 'warning' | 'info' {
  if (dataSourceStore.getDefinition(code)) {
    return 'primary'
  }
  // 已请求但不存在的数据源(负缓存)标灰;未请求的暂作 info
  return 'info'
}

/**
 * 按当前左树范围 + 分页 + 排序取一页。左树点击、翻页、排序、保存/删除后都走它;
 * 删除最后一页的最后一条时会自动回退一页,避免停在空白页。
 * 连续点左树时用 fetchToken 丢弃晚到的旧响应,避免范围和列表错位。
 */
async function loadListConfigPage() {
  const token = ++listConfigFetchToken
  listConfigLoading.value = true
  listConfigSectionError.value = ''
  try {
    const result = await fetchListConfigPage({
      page: listConfigPage.value,
      pageSize: listConfigPageSize.value,
      ...selectedScopeParams(),
      ...sort.sortParams(),
    })
    if (token !== listConfigFetchToken) {
      return
    }
    listConfigRecords.value = result.records
    listConfigTotal.value = result.total
    if (!result.records.length && result.total > 0 && listConfigPage.value > 1) {
      listConfigPage.value = Math.max(1, Math.ceil(result.total / listConfigPageSize.value))
      await loadListConfigPage()
      return
    }
    // 预加载当前页引用的数据源定义,供「关联数据源」列展示接口路径
    const loaderCodes = listConfigRecords.value
      .flatMap((row) => referencedLoaders(row))
      .filter((code) => !dataSourceStore.getDefinition(code))
    if (loaderCodes.length) {
      await dataSourceStore.preloadDefinitions(loaderCodes)
    }
  } catch (error) {
    if (token !== listConfigFetchToken) {
      return
    }
    listConfigRecords.value = []
    listConfigTotal.value = 0
    listConfigSectionError.value = toMessage(error, '列表配置加载失败')
  } finally {
    if (token === listConfigFetchToken) {
      listConfigLoading.value = false
    }
  }
}

/** 工具栏刷新:配置条数会变,左树徽标要跟着一起刷;先刷树再刷表,范围以最新菜单结构为准 */
async function refreshConfigData() {
  await loadMenuCatalog()
  await loadListConfigPage()
}

/* ---------------- JSON 工具 ---------------- */

function prettyJson(raw: string) {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

function validateJsonArray(raw: string, name: string) {
  const trimmed = raw.trim()
  try {
    const parsed: unknown = JSON.parse(trimmed)
    if (!Array.isArray(parsed)) {
      throw new Error(`${name} 必须是 JSON 数组`)
    }
  } catch (error) {
    throw new Error(toMessage(error, `${name} 不是合法的 JSON`))
  }
  return trimmed
}

/** page_json / dialog_json 校验:JSON 对象(拒绝数组),结构权威校验在后端,此处只挡明显错误 */
function validateJsonObject(raw: string, name: string) {
  const trimmed = raw.trim()
  let parsed: unknown
  try {
    parsed = JSON.parse(trimmed)
  } catch (error) {
    throw new Error(toMessage(error, `${name} 不是合法的 JSON`))
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error(`${name} 必须是 JSON 对象,如 {"title":"系统参数"}`)
  }
  return trimmed
}

/* ---------------- 可视化状态 ↔ JSON 文本 ---------------- */

/** 由可视化状态生成全部 JSON 文本(表单模式提交/切 JSON 模式前调用) */
function serializeFormStateToJson(state: ListConfigFormState) {
  jsonText.columns = columnsToJson(state.columns)
  jsonText.query = queryToJson(state.query)
  jsonText.actions = actionsToJson(state.actions) ?? ''
  jsonText.page = pageShellToJson(state.page) ?? ''
  jsonText.dialog = dialogShellToJson(state.dialog) ?? ''
  jsonText.crud = crudToJson(state.crud) ?? ''
}

/** 由 JSON 文本解析为可视化状态(切表单模式前调用,调用方需确保 JSON 合法) */
function parseJsonToFormState() {
  formState.value.columns = parseColumns(jsonText.columns)
  formState.value.query = parseQuery(jsonText.query)
  formState.value.actions = parseActions(jsonText.actions)
  formState.value.page = parsePageShell(jsonText.page)
  formState.value.dialog = parseDialogShell(jsonText.dialog)
  formState.value.crud = parseCrud(jsonText.crud)
  void loadDialogFormPayloadState()
}

/** 校验 jsonText 全部字段合法,返回 JSON 内容;非法则抛错 */
function validateJsonText() {
  const columnsJson = validateJsonArray(jsonText.columns, '列配置 columnsJson')
  const queryJson = validateJsonArray(jsonText.query, '查询条件 queryJson')
  const actionsJson = jsonText.actions.trim() || null
  if (actionsJson) {
    validateJsonArray(actionsJson, '按钮配置 actionsJson')
  }
  const pageJson = jsonText.page.trim() || null
  if (pageJson) {
    validateJsonObject(pageJson, '页面壳配置 pageJson')
  }
  const dialogJson = jsonText.dialog.trim() || null
  if (dialogJson) {
    validateJsonObject(dialogJson, '弹窗壳配置 dialogJson')
  }
  const crudJson = jsonText.crud.trim() || null
  if (crudJson) {
    validateJsonObject(crudJson, '通用 CRUD 配置 crudJson')
  }
  return { columnsJson, queryJson, actionsJson, pageJson, dialogJson, crudJson }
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
  jsonText.columns = prettyJson(columnsJson)
  jsonText.query = prettyJson(queryJson)
  jsonText.actions = actionsJson ? prettyJson(actionsJson) : ''
  jsonText.page = pageJson ? prettyJson(pageJson) : ''
  jsonText.dialog = dialogJson ? prettyJson(dialogJson) : ''
  jsonText.crud = crudJson ? prettyJson(crudJson) : ''
  formState.value.columns = parseColumns(columnsJson)
  formState.value.query = parseQuery(queryJson)
  formState.value.actions = parseActions(actionsJson)
  formState.value.page = parsePageShell(pageJson)
  formState.value.dialog = parseDialogShell(dialogJson)
  formState.value.crud = parseCrud(crudJson)
  void loadDialogFormPayloadState()
}

/**
 * @param presetMenuCode 从左侧页面节点进来时带上该菜单；工具栏进来则沿用当前选中的页面节点
 */
function openCreateListConfigDialog(presetMenuCode?: string) {
  listConfigDialogMode.value = 'create'
  selectedListConfig.value = null
  copySourceCode.value = ''
  void ensureCopySourceOptions()
  listConfigForm.resourceCode = ''
  listConfigForm.resourceName = ''
  listConfigForm.menuCode = presetMenuCode ?? selectedPageMenuCode.value ?? ''
  listConfigForm.endpoint = ''
  listConfigForm.queryTable = ''
  listConfigForm.dataScopeResourceKey = ''
  listConfigForm.queryMetaJson = ''
  listConfigForm.pageSize = 20
  listConfigForm.status = 'active'
  listConfigForm.remark = ''
  activeEditTab.value = 'columns'
  const blank = createBlankFormState()
  formState.value = blank
  serializeFormStateToJson(blank)
  jsonText.crud = ''
  listConfigFormError.value = ''
  listConfigDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => listConfigFormRef.value?.clearValidate())
}

function openEditListConfigDialog(row: ListConfigSummary) {
  listConfigDialogMode.value = 'edit'
  selectedListConfig.value = row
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
  activeEditTab.value = 'columns'
  loadFormStateFromKeys(
    row.columnsJson,
    row.queryJson,
    row.actionsJson ?? null,
    row.pageJson ?? null,
    row.dialogJson ?? null,
    row.crudJson ?? null
  )
  listConfigFormError.value = ''
  listConfigDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => listConfigFormRef.value?.clearValidate())
}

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
    listConfigFormError.value = toMessage(error, '切回表单分区失败,请先修正 JSON')
    activeEditTab.value = 'json'
  }
}

/* ---------------- 提交 ---------------- */

/**
 * 通用查询三项的保存前校验,口径对齐后端 ListConfigServiceImpl.validateGenericQuery:
 * 标识符规则 ^[a-z][a-z0-9_]{0,63}$;填了查询表后接口路径必须走 /system/lists/{资源编码}/;
 * 数据范围资源键依赖查询表;查询元数据必须是 JSON 对象。返回空串表示通过。
 */
function validateGenericQueryConfig(): string {
  const resourceCode =
    listConfigDialogMode.value === 'create'
      ? listConfigForm.resourceCode.trim()
      : selectedListConfig.value?.resourceCode || listConfigForm.resourceCode.trim()
  const table = listConfigForm.queryTable.trim()
  const dataScopeResourceKey = listConfigForm.dataScopeResourceKey.trim()
  const queryMetaJson = listConfigForm.queryMetaJson.trim()
  const identifier = /^[a-z][a-z0-9_]{0,63}$/
  if (table && !identifier.test(table)) {
    return '查询表名仅支持小写字母、数字和下划线,且以字母开头,最长 64 个字符'
  }
  if (dataScopeResourceKey && !identifier.test(dataScopeResourceKey)) {
    return '数据范围资源键仅支持小写字母、数字和下划线,且以字母开头,最长 64 个字符'
  }
  if (table) {
    const prefix = `/system/lists/${resourceCode}/`
    if (!listConfigForm.endpoint.trim().startsWith(prefix)) {
      return `填写了查询表「${table}」后,分页接口路径必须是 ${prefix}page 或 ${prefix}list`
    }
  }
  if (dataScopeResourceKey && !table) {
    return '填写了数据范围资源键时必须同时填写查询表名'
  }
  if (queryMetaJson) {
    try {
      const parsed: unknown = JSON.parse(queryMetaJson)
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        return '查询元数据必须是 JSON 对象'
      }
    } catch {
      return '查询元数据不是合法 JSON,请检查格式'
    }
  }
  return ''
}

async function submitListConfig() {
  // 通用查询三项在「通用查询」页签里,失败时切过去把原因显示在弹窗顶部
  const genericQueryError = validateGenericQueryConfig()
  if (genericQueryError) {
    listConfigFormError.value = genericQueryError
    activeEditTab.value = 'genericQuery'
    return
  }

  // 校验失败时 el-form 已经在字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await listConfigFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }

  // 不在 JSON 分区时:先把可视化状态序列化成 JSON,再统一校验(JSON 分区已是最新文本)
  if (activeEditTab.value !== 'json') {
    serializeFormStateToJson(formState.value)
  }
  let payload: {
    columnsJson: string
    queryJson: string
    actionsJson: string | null
    pageJson: string | null
    dialogJson: string | null
    crudJson: string | null
  }
  try {
    payload = validateJsonText()
  } catch (error) {
    listConfigFormError.value = toMessage(error, 'JSON 校验失败')
    return
  }

  listConfigSubmitting.value = true
  listConfigFormError.value = ''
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
    if (listConfigDialogMode.value === 'create') {
      await createListConfig({ ...savePayload, resourceCode: listConfigForm.resourceCode.trim() })
      ElMessage.success('列表配置已创建')
    } else if (selectedListConfig.value) {
      await updateListConfig(selectedListConfig.value.id, savePayload)
      ElMessage.success('列表配置已更新')
    }
    listConfigDialogVisible.value = false
    listConfigStore.invalidate()
    await refreshConfigData()
  } catch (error) {
    listConfigFormError.value = toMessage(
      error,
      listConfigDialogMode.value === 'create' ? '创建列表配置失败' : '保存列表配置失败'
    )
  } finally {
    listConfigSubmitting.value = false
  }
}

async function handleDeleteListConfig(row: ListConfigSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除列表配置「${row.resourceName || row.resourceCode}」吗?使用该配置的列表页将无法展示数据。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  try {
    await deleteListConfig(row.id)
    ElMessage.success('列表配置已删除')
    listConfigStore.invalidate()
    await refreshConfigData()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除列表配置失败'))
  }
}

onMounted(async () => {
  await Promise.allSettled([
    ensureStatusDictLoaded(),
    loadMenuCatalog(),
    loadListConfigPage(),
    loadFeaturePages(),
  ])
})
</script>

<style scoped>
.source-ref-tag {
  margin: 0 4px 4px 0;
}

.endpoint-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  min-width: 0;
}

.endpoint-text {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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

/* 教程弹窗 */
.guide-section {
  margin-bottom: 18px;
}

.guide-title {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tint-ink);
}

.guide-text {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.guide-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
  color: var(--text-primary);
}

.guide-list a {
  color: var(--tint-ink);
}

.guide-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.guide-table th,
.guide-table td {
  border: 1px solid var(--border);
  padding: 6px 10px;
  text-align: left;
  vertical-align: top;
  line-height: 1.6;
}

.guide-table th {
  background: var(--tint-bg);
  font-weight: 600;
  white-space: nowrap;
}

.guide-table code {
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 5px;
  font-size: 12px;
  white-space: nowrap;
}

/* ---------------- 左树 + 右侧列表 ---------------- */

/* 与权限总览同款：左树固定宽、右侧吃掉剩余高度，表格滚动交给 TableFillBox */
.list-config-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  /* basis 必须写 0，写 auto 会按内容长高，左右两栏就永远不滚 */
  flex: 1 1 0;
  min-height: 320px;
}

.list-config-tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px;
}

.list-config-tree-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  flex-shrink: 0;
}

.list-config-menu-search {
  margin-bottom: 8px;
  flex-shrink: 0;
}

.list-config-legend {
  display: flex;
  gap: 12px;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.legend-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  margin-right: 4px;
  border-radius: 50%;
  vertical-align: middle;
}

.legend-dot.is-configured {
  background: var(--el-color-success);
}

.legend-dot.is-unconfigured {
  background: var(--el-text-color-disabled);
}

.list-config-tree-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.list-config-tree {
  background: transparent;
}

.menu-tree-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
  padding-right: 6px;
  font-size: 13px;
}

.menu-tree-name {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-tree-row.is-empty-page .menu-tree-name {
  color: var(--el-text-color-secondary);
}

.menu-tree-row.is-synthetic {
  font-weight: 600;
}

.menu-tree-count {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-secondary);
}

.list-config-tree-empty {
  padding: 16px 4px;
  font-size: 12px;
  color: var(--text-secondary);
  text-align: center;
}

.list-config-main {
  min-width: 0;
}

.list-config-scope-bar {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-shrink: 0;
}

.list-config-scope-title {
  font-size: 14px;
  font-weight: 600;
}

.list-config-scope-empty {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

@media (max-width: 1280px) {
  .list-config-layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }
}
</style>
