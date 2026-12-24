<template>
  <section class="education-page feature-page">
    <div class="feature-mgmt-layout">
      <aside class="panel-card feature-page-panel">
        <div class="feature-page-head">
          <span class="panel-title">页面</span>
          <el-tag v-if="!loadingPages" size="small" type="info" effect="plain">
            {{ pages.length }} 页
          </el-tag>
        </div>
        <el-input
          v-model="pageKeyword"
          class="feature-page-search"
          placeholder="搜索页面名称"
          clearable
        />
        <div class="feature-page-scroll">
          <template v-for="group in filteredPageGroups" :key="group.id">
            <div v-if="!isStandaloneGroup(group)" class="feature-page-group">
              {{ group.name }}
            </div>
            <button
              v-for="page in group.pages"
              :key="page.menuId"
              type="button"
              class="feature-page-row"
              :class="{
                'is-active': page.menuId === activePageId,
                'is-child': !isStandaloneGroup(group),
              }"
              @click="activePageId = page.menuId"
            >
              <span class="feature-page-name" :title="page.menuName">{{ page.menuName }}</span>
              <span class="feature-page-count">{{ page.features.length }}</span>
            </button>
          </template>
          <div v-if="filteredPageGroups.length === 0" class="feature-page-empty">
            没有匹配的页面
          </div>
        </div>
      </aside>

      <article class="panel-card education-panel feature-main-panel">
        <el-alert
          v-if="pageError"
          :title="pageError"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <template v-if="activePage">
          <div class="feature-main-head">
            <div>
              <div class="feature-main-title">{{ activePage.menuName }}</div>
              <div class="feature-main-sub">
                {{ activePage.path || '无独立路由' }} · {{ activePage.features.length }} 项功能
              </div>
            </div>
            <el-button :icon="Refresh" circle :loading="loadingPages" @click="loadAll" />
          </div>

          <el-alert
            v-if="unboundWriteCount > 0"
            class="education-alert"
            type="warning"
            show-icon
            :closable="false"
          >
            <template #title>
              还有 {{ unboundWriteCount }} 个写接口没有绑定到任何功能，这些接口目前拒绝普通角色访问。
              <el-button link type="primary" @click="unboundVisible = true">查看未绑定接口</el-button>
            </template>
          </el-alert>

          <div class="table-toolbar">
            <el-button type="primary" @click="openCreateFeature">新增功能</el-button>
            <el-button :disabled="!activePage.features.length" @click="openEditFeature(activePage.features[0])">
              编辑首个功能
            </el-button>
            <NoteHint label="功能怎么维护" :width="720">
              <p>
                这里维护的是<b>客户能理解的功能</b>：例如「新增学员」「导出名单」「重置密码」。
                功能名称与说明直接展示在角色授权弹窗里，业务人员勾选功能即可授权，不需要理解权限码。
              </p>
              <p>
                <b>一个功能绑定一组接口</b>：保存后，角色只有获得该功能，才能访问这些接口。
                同一个接口可以同时属于多个功能（例如详情页和编辑页共用查询接口），任一功能被授予即可访问。
              </p>
              <p>
                <b>没有绑定任何接口的功能</b>只表示页面上的按钮/入口可见性，不会放开后端接口；
                <b>没有绑定到功能的写接口</b>会拒绝普通角色访问，页面顶部会持续提示。
              </p>
              <p>
                内置功能（例如「维护页面功能」）不允许删除；如不再使用请停用。
                保存后相关角色的在线用户会在下一次接口访问时按新绑定判定。
              </p>
            </NoteHint>
            <div class="education-context-text">
              角色授权只勾选功能，不再维护权限码；接口目录来自运行时控制器，不需要手工录入路径。
            </div>
          </div>

          <TableFillBox v-slot="{ height }">
            <el-table
              :data="activePage.features"
              v-loading="loadingPages"
              border
              row-key="id"
              :height="height"
              empty-text="本页暂无功能，点击「新增功能」开始维护"
            >
              <el-table-column label="功能名称" min-width="220" show-overflow-tooltip>
                <template #default="{ row }">
                  <div class="feature-name-cell">
                    <strong>{{ row.featureName }}</strong>
                    <el-tag v-if="row.sensitive" size="small" type="danger" effect="plain">
                      敏感
                    </el-tag>
                    <el-tag v-if="row.builtIn" size="small" type="info" effect="plain">
                      内置
                    </el-tag>
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                prop="description"
                label="说明"
                min-width="240"
                show-overflow-tooltip
              />
              <el-table-column label="可访问接口" min-width="220" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.apis.length === 0" class="feature-muted">未绑定接口</span>
                  <span v-else>
                    {{ row.apis.length }} 个 ·
                    {{ row.apis.slice(0, 2).map((api: FeatureApiView) => api.summary).join('、') }}
                    <span v-if="row.apis.length > 2">…</span>
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-switch
                    :model-value="row.status === 'active'"
                    :loading="statusSavingId === row.id"
                    @change="toggleFeatureStatus(row, $event as boolean)"
                  />
                </template>
              </el-table-column>
              <el-table-column prop="sortNo" label="排序" width="80" sortable />
              <el-table-column label="操作" width="140" fixed="right">
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button text type="primary" @click="openEditFeature(row)">编辑</el-button>
                    <el-button
                      text
                      type="danger"
                      :disabled="row.builtIn"
                      :title="row.builtIn ? '内置功能不允许删除，请改为停用' : '删除功能'"
                      @click="handleDeleteFeature(row)"
                      >删除</el-button
                    >
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
        </template>
        <div v-else class="education-empty">请选择左侧页面</div>
      </article>
    </div>

    <!-- 功能编辑：左侧基础信息 + 右侧接口选择 -->
    <el-dialog
      v-model="editorVisible"
      :title="editorMode === 'create' ? '新增页面功能' : '编辑页面功能'"
      width="1120px"
      top="4vh"
      destroy-on-close
    >
      <el-alert
        v-if="editorError"
        :title="editorError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form ref="featureFormRef" :model="featureForm" :rules="featureRules" label-position="top">
        <div class="feature-editor-grid">
          <section class="feature-editor-basic">
            <el-form-item label="所属页面">
              <el-input :model-value="activePage?.menuName || ''" disabled />
            </el-form-item>
            <el-form-item label="功能名称" prop="featureName">
              <el-input
                v-model="featureForm.featureName"
                maxlength="128"
                show-word-limit
                placeholder="如：新增学员、导出名单、重置密码"
              />
            </el-form-item>
            <el-form-item label="功能说明">
              <el-input
                v-model="featureForm.description"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
                placeholder="用业务语言说明这个功能能做什么，会展示在角色授权弹窗"
              />
            </el-form-item>
            <div class="feature-editor-row">
              <el-form-item label="敏感操作">
                <el-switch v-model="featureForm.sensitive" />
              </el-form-item>
              <el-form-item label="状态">
                <el-select v-model="featureForm.status" class="feature-status-select">
                  <el-option label="启用" value="active" />
                  <el-option label="停用" value="disabled" />
                </el-select>
              </el-form-item>
              <el-form-item label="排序">
                <el-input-number v-model="featureForm.sortNo" :min="0" :step="10" controls-position="right" />
              </el-form-item>
            </div>
            <el-form-item label="备注">
              <el-input
                v-model="featureForm.remark"
                maxlength="500"
                show-word-limit
                placeholder="可选，只给管理员看"
              />
            </el-form-item>
          </section>

          <section class="feature-editor-endpoints">
            <div class="feature-endpoint-head">
              <div>
                <b>可访问列表资源</b>
                <span class="feature-muted">已选 {{ selectedListResourceCodes.length }} 个</span>
              </div>
            </div>
            <div v-if="listResources.length" class="feature-list-resource-panel">
              <el-checkbox
                v-for="resource in listResources"
                :key="resource.resourceCode"
                :model-value="selectedListResourceCodes.includes(resource.resourceCode)"
                @change="toggleListResource(resource.resourceCode, $event as boolean)"
              >
                {{ resource.resourceName }}
                <span class="feature-muted">{{ resource.resourceCode }}</span>
              </el-checkbox>
            </div>
            <div v-else class="feature-muted feature-list-resource-empty">
              暂无配置了通用查询的列表资源
            </div>
            <div class="feature-endpoint-head">
              <div>
                <b>可访问接口</b>
                <span class="feature-muted">已选 {{ selectedHandlerKeys.length }} 个</span>
              </div>
              <div class="feature-endpoint-head-actions">
                <el-checkbox
                  v-model="selectedOnly"
                  size="small"
                  :disabled="!selectedHandlerKeys.length"
                  >只看已选</el-checkbox
                >
                <el-button
                  size="small"
                  :disabled="!selectedHandlerKeys.length"
                  @click="clearSelectedHandlers"
                  >清空已选</el-button
                >
              </div>
            </div>
            <!-- 已选清单：选中的接口可能被搜索/方法筛选藏起来，这里始终平铺出来，点一下跳到列表位置 -->
            <div v-if="selectedEndpoints.length" class="feature-selected-panel">
              <el-tag
                v-for="endpoint in selectedEndpoints"
                :key="endpoint.handlerKey"
                :type="methodTagType(endpoint.httpMethod)"
                size="small"
                closable
                class="feature-selected-tag"
                :title="`${endpoint.httpMethod} ${endpoint.path}\n${endpoint.summary}`"
                @close="removeSelectedHandler(endpoint.handlerKey)"
              >
                <span class="feature-selected-body" @click="focusEndpoint(endpoint)">
                  <span class="feature-selected-method">{{ endpoint.httpMethod }}</span>
                  <span class="feature-selected-name">{{ endpoint.summary }}</span>
                </span>
              </el-tag>
            </div>
            <div class="feature-endpoint-toolbar">
              <el-input
                v-model="endpointKeyword"
                placeholder="搜索路径、接口说明或控制器"
                clearable
                size="small"
              />
              <el-select v-model="methodFilter" size="small" class="feature-method-filter">
                <el-option label="全部方法" value="" />
                <el-option label="写接口" value="WRITE" />
                <el-option label="GET" value="GET" />
                <el-option label="POST" value="POST" />
                <el-option label="PUT" value="PUT" />
                <el-option label="DELETE" value="DELETE" />
                <el-option label="PATCH" value="PATCH" />
              </el-select>
              <el-button
                v-if="!selectedOnly"
                size="small"
                :disabled="!filteredEndpoints.length"
                @click="selectFilteredHandlers"
              >
                全选筛选结果
              </el-button>
            </div>
            <div class="feature-endpoint-list">
              <div v-for="group in endpointGroups" :key="group.key" class="feature-endpoint-group">
                <div class="feature-endpoint-group-head">
                  <span>
                    {{ group.label }}
                    <span class="feature-group-count">
                      已选 {{ selectedCountInGroup(group) }}/{{ group.endpoints.length }}
                    </span>
                  </span>
                  <el-button link type="primary" size="small" @click="toggleEndpointGroup(group)">
                    {{ isGroupAllSelected(group) ? '取消本组' : '全选本组' }}
                  </el-button>
                </div>
                <label
                  v-for="endpoint in group.endpoints"
                  :key="endpoint.handlerKey"
                  class="feature-endpoint-row"
                  :class="{ 'is-selected': isEndpointSelected(endpoint) }"
                  :data-endpoint-key="endpoint.handlerKey"
                >
                  <el-checkbox
                    :model-value="selectedHandlerKeys.includes(endpoint.handlerKey)"
                    @change="toggleEndpoint(endpoint, $event as boolean)"
                  />
                  <span class="feature-method" :class="`is-${methodClass(endpoint.httpMethod)}`">
                    {{ endpoint.httpMethod }}
                  </span>
                  <span class="feature-endpoint-main">
                    <span class="feature-endpoint-summary">{{ endpoint.summary }}</span>
                    <span class="feature-endpoint-path">{{ endpoint.path || '（接口已不存在）' }}</span>
                  </span>
                  <el-tooltip
                    v-if="endpoint.boundFeatureNames.length"
                    placement="top"
                    :content="`已被功能使用：${endpoint.boundFeatureNames.join('、')}`"
                  >
                    <el-tag size="small" type="info" effect="plain">
                      {{ endpoint.boundFeatureNames.length }} 个功能在用
                    </el-tag>
                  </el-tooltip>
                </label>
              </div>
              <div v-if="endpointGroups.length === 0" class="education-empty">
                {{ selectedOnly ? '还没有勾选任何接口，取消「只看已选」可浏览全部' : '没有匹配的接口' }}
              </div>
            </div>
          </section>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingFeature" @click="submitFeature">
          保存功能
        </el-button>
      </template>
    </el-dialog>

    <!-- 未绑定写接口：让管理员知道还有哪些操作没纳入功能 -->
    <el-dialog v-model="unboundVisible" title="未绑定写接口" width="960px" top="6vh">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        class="education-alert"
        title="以下写接口没有绑定任何启用功能。普通角色调用会被拒绝；平台管理员直通。请到对应页面新增或编辑功能把它们纳入授权。"
      />
      <el-table :data="unboundWriteEndpoints" border height="440" empty-text="没有未绑定写接口">
        <el-table-column label="方法" width="90">
          <template #default="{ row }">
            <span class="feature-method" :class="`is-${methodClass(row.httpMethod)}`">
              {{ row.httpMethod }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="summary" label="接口说明" min-width="220" show-overflow-tooltip />
        <el-table-column prop="path" label="路径" min-width="260" show-overflow-tooltip />
        <el-table-column prop="controllerName" label="控制器" width="160" show-overflow-tooltip />
      </el-table>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  createSystemFeature,
  deleteSystemFeature,
  fetchFeatureEndpointCatalog,
  fetchFeaturePages,
  updateSystemFeature,
} from '@cornerstone/core/api/system'
import type {
  FeatureApiView,
  FeatureEndpointView,
  FeatureListResourceView,
  FeaturePage,
  FeatureSavePayload,
  FeatureView,
} from '@cornerstone/core/api/system'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { toMessage, trimToUndefined } from './shared'

interface FeaturePageGroup {
  id: string
  name: string
  pages: FeaturePage[]
}

interface EndpointGroup {
  key: string
  label: string
  endpoints: FeatureEndpointView[]
}

interface FeatureForm {
  featureName: string
  description: string
  sensitive: boolean
  sortNo: number
  status: string
  remark: string
}

const pages = ref<FeaturePage[]>([])
const endpoints = ref<FeatureEndpointView[]>([])
const listResources = ref<FeatureListResourceView[]>([])
const unboundWriteCount = ref(0)
const loadingPages = ref(false)
const pageError = ref('')
const pageKeyword = ref('')
const activePageId = ref('')

const editorVisible = ref(false)
const editorMode = ref<'create' | 'edit'>('create')
const editorError = ref('')
const savingFeature = ref(false)
const editingFeature = ref<FeatureView | null>(null)
const featureFormRef = ref<FormInstance>()
const featureForm = ref<FeatureForm>(emptyFeatureForm())
const selectedHandlerKeys = ref<string[]>([])
const selectedListResourceCodes = ref<string[]>([])
const endpointKeyword = ref('')
const methodFilter = ref('')
const selectedOnly = ref(false)
const unboundVisible = ref(false)
const statusSavingId = ref('')

const featureRules: FormRules = {
  featureName: [{ required: true, message: '功能名称不能为空', trigger: 'blur' }],
}

const filteredPageGroups = computed<FeaturePageGroup[]>(() => {
  const keyword = pageKeyword.value.trim().toLowerCase()
  const groups: FeaturePageGroup[] = []
  for (const page of pages.value) {
    if (
      keyword &&
      !page.menuName.toLowerCase().includes(keyword) &&
      !page.menuCode.toLowerCase().includes(keyword)
    ) {
      continue
    }
    const groupId = page.groupId || page.menuId
    const current = groups[groups.length - 1]
    if (current && current.id === groupId) {
      current.pages.push(page)
      continue
    }
    groups.push({
      id: groupId,
      name: page.groupName || page.menuName,
      pages: [page],
    })
  }
  return groups
})

function isStandaloneGroup(group: FeaturePageGroup) {
  return group.pages.length === 1 && group.pages[0].menuId === group.id
}

const activePage = computed<FeaturePage | null>(() => {
  const found = pages.value.find((page) => page.menuId === activePageId.value)
  return found ?? pages.value[0] ?? null
})

const unboundWriteEndpoints = computed(() =>
  endpoints.value.filter(
    (endpoint) => endpoint.write && endpoint.boundFeatureNames.length === 0
  )
)

/** 编辑时把已失效的历史接口补进列表，避免它悄悄占着授权却无法取消 */
const allEndpoints = computed<FeatureEndpointView[]>(() => {
  const known = new Set(endpoints.value.map((endpoint) => endpoint.handlerKey))
  const stale: FeatureEndpointView[] = (editingFeature.value?.apis ?? [])
    .filter((api) => !api.resourceCode && !known.has(api.handlerKey))
    .map((api: FeatureApiView) => ({
      handlerKey: api.handlerKey,
      httpMethod: api.httpMethod,
      path: api.path || '（接口已不存在）',
      summary: api.summary,
      controllerName: api.controllerName || '已失效接口',
      moduleLabel: '已失效接口',
      write: null,
      boundFeatureNames: [],
    }))
  return [...stale, ...endpoints.value]
})

const endpointByKey = computed(
  () => new Map(allEndpoints.value.map((endpoint) => [endpoint.handlerKey, endpoint]))
)

/** 已选清单按勾选顺序展示，包含已失效的历史接口，避免它们只体现在计数里。 */
const selectedEndpoints = computed<FeatureEndpointView[]>(() =>
  selectedHandlerKeys.value
    .map((key) => endpointByKey.value.get(key))
    .filter((endpoint): endpoint is FeatureEndpointView => Boolean(endpoint))
)

const endpointGroups = computed<EndpointGroup[]>(() => {
  const keyword = endpointKeyword.value.trim().toLowerCase()
  const groups: EndpointGroup[] = []
  for (const endpoint of allEndpoints.value) {
    if (selectedOnly.value && !selectedHandlerKeys.value.includes(endpoint.handlerKey)) {
      continue
    }
    if (!matchMethod(endpoint) || !matchEndpointKeyword(endpoint, keyword)) {
      continue
    }
    const label = [endpoint.moduleLabel, endpoint.controllerName].filter(Boolean).join(' · ')
    const key = label || '其他接口'
    const current = groups[groups.length - 1]
    if (current && current.key === key) {
      current.endpoints.push(endpoint)
      continue
    }
    groups.push({ key, label: key, endpoints: [endpoint] })
  }
  return groups
})

const filteredEndpoints = computed(() => endpointGroups.value.flatMap((group) => group.endpoints))

function matchMethod(endpoint: FeatureEndpointView) {
  const filter = methodFilter.value
  if (!filter) {
    return true
  }
  if (filter === 'WRITE') {
    return endpoint.write === true
  }
  return endpoint.httpMethod === filter
}

function matchEndpointKeyword(endpoint: FeatureEndpointView, keyword: string) {
  if (!keyword) {
    return true
  }
  return [endpoint.path, endpoint.summary, endpoint.controllerName, endpoint.moduleLabel]
    .filter(Boolean)
    .some((value) => String(value).toLowerCase().includes(keyword))
}

function emptyFeatureForm(): FeatureForm {
  return {
    featureName: '',
    description: '',
    sensitive: false,
    sortNo: 0,
    status: 'active',
    remark: '',
  }
}

async function loadPages() {
  loadingPages.value = true
  pageError.value = ''
  try {
    const result = await fetchFeaturePages()
    pages.value = result
    if (!result.some((page) => page.menuId === activePageId.value)) {
      activePageId.value = result[0]?.menuId ?? ''
    }
  } catch (error) {
    pageError.value = toMessage(error, '页面功能加载失败')
  } finally {
    loadingPages.value = false
  }
}

async function loadEndpointCatalog() {
  try {
    const catalog = await fetchFeatureEndpointCatalog()
    endpoints.value = catalog.endpoints
    listResources.value = catalog.listResources
    unboundWriteCount.value = catalog.unboundWriteCount
  } catch {
    // 接口目录失败不挡功能列表维护；打开编辑器时再试
  }
}

async function loadAll() {
  await Promise.all([loadPages(), loadEndpointCatalog()])
}

function openCreateFeature() {
  if (!activePage.value) {
    ElMessage.warning('请先选择左侧页面')
    return
  }
  editingFeature.value = null
  editorMode.value = 'create'
  editorError.value = ''
  featureForm.value = emptyFeatureForm()
  selectedHandlerKeys.value = []
  selectedListResourceCodes.value = []
  resetEndpointFilter()
  editorVisible.value = true
}

function openEditFeature(feature: FeatureView) {
  editingFeature.value = feature
  activePageId.value = feature.pageMenuId
  editorMode.value = 'edit'
  editorError.value = ''
  featureForm.value = {
    featureName: feature.featureName,
    description: feature.description || '',
    sensitive: Boolean(feature.sensitive),
    sortNo: feature.sortNo ?? 0,
    status: feature.status || 'active',
    remark: feature.remark || '',
  }
  selectedHandlerKeys.value = feature.apis
    .filter((api) => !api.resourceCode)
    .map((api) => api.handlerKey)
  selectedListResourceCodes.value = [
    ...new Set(
      feature.apis
        .map((api) => api.resourceCode)
        .filter((code): code is string => Boolean(code))
    ),
  ]
  resetEndpointFilter()
  editorVisible.value = true
}

function toggleListResource(resourceCode: string, checked: boolean | string | number) {
  const next = new Set(selectedListResourceCodes.value)
  if (Boolean(checked)) {
    next.add(resourceCode)
  } else {
    next.delete(resourceCode)
  }
  selectedListResourceCodes.value = [...next]
}

function resetEndpointFilter() {
  endpointKeyword.value = ''
  methodFilter.value = ''
  selectedOnly.value = false
}

function clearSelectedHandlers() {
  selectedHandlerKeys.value = []
  selectedOnly.value = false
}

function isEndpointSelected(endpoint: FeatureEndpointView) {
  return selectedHandlerKeys.value.includes(endpoint.handlerKey)
}

function selectedCountInGroup(group: EndpointGroup) {
  return group.endpoints.filter(isEndpointSelected).length
}

function removeSelectedHandler(handlerKey: string) {
  selectedHandlerKeys.value = selectedHandlerKeys.value.filter((key) => key !== handlerKey)
  if (!selectedHandlerKeys.value.length) {
    selectedOnly.value = false
  }
}

/** 点已选标签：清掉筛选条件并滚到列表里对应的接口，方便看它属于哪个控制器。 */
async function focusEndpoint(endpoint: FeatureEndpointView) {
  selectedOnly.value = false
  endpointKeyword.value = ''
  methodFilter.value = ''
  await nextTick()
  const row = document.querySelector(
    `[data-endpoint-key="${CSS.escape(endpoint.handlerKey)}"]`
  )
  row?.scrollIntoView({ block: 'center', behavior: 'smooth' })
}

function methodTagType(method: string): 'success' | 'primary' | 'warning' | 'danger' | 'info' {
  const value = (method || '').toUpperCase()
  if (value.includes('DELETE')) {
    return 'danger'
  }
  if (value.includes('POST')) {
    return 'primary'
  }
  if (value.includes('PUT') || value.includes('PATCH')) {
    return 'warning'
  }
  if (value.includes('GET')) {
    return 'success'
  }
  return 'info'
}

function toggleEndpoint(endpoint: FeatureEndpointView, checked: boolean | string | number) {
  const next = new Set(selectedHandlerKeys.value)
  if (Boolean(checked)) {
    next.add(endpoint.handlerKey)
  } else {
    next.delete(endpoint.handlerKey)
  }
  selectedHandlerKeys.value = [...next]
}

function isGroupAllSelected(group: EndpointGroup) {
  return group.endpoints.every((endpoint) => selectedHandlerKeys.value.includes(endpoint.handlerKey))
}

function toggleEndpointGroup(group: EndpointGroup) {
  const next = new Set(selectedHandlerKeys.value)
  if (isGroupAllSelected(group)) {
    for (const endpoint of group.endpoints) {
      next.delete(endpoint.handlerKey)
    }
  } else {
    for (const endpoint of group.endpoints) {
      next.add(endpoint.handlerKey)
    }
  }
  selectedHandlerKeys.value = [...next]
}

function selectFilteredHandlers() {
  const next = new Set(selectedHandlerKeys.value)
  for (const endpoint of filteredEndpoints.value) {
    next.add(endpoint.handlerKey)
  }
  selectedHandlerKeys.value = [...next]
}

async function submitFeature() {
  if (!activePage.value) {
    return
  }
  const valid = await featureFormRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  savingFeature.value = true
  editorError.value = ''
  try {
    const payload: FeatureSavePayload = {
      pageMenuId: activePage.value.menuId,
      featureName: featureForm.value.featureName.trim(),
      description: trimToUndefined(featureForm.value.description),
      sensitive: featureForm.value.sensitive,
      sortNo: featureForm.value.sortNo,
      status: featureForm.value.status,
      remark: trimToUndefined(featureForm.value.remark),
      handlerKeys: [...selectedHandlerKeys.value],
      listResourceCodes: [...selectedListResourceCodes.value],
    }
    if (editorMode.value === 'create') {
      await createSystemFeature(payload)
      ElMessage.success('功能已创建，可到角色管理中授权')
    } else if (editingFeature.value) {
      await updateSystemFeature(editingFeature.value.id, payload)
      ElMessage.success('功能已保存')
    }
    editorVisible.value = false
    await loadAll()
  } catch (error) {
    editorError.value = toMessage(error, '保存功能失败')
  } finally {
    savingFeature.value = false
  }
}

async function toggleFeatureStatus(feature: FeatureView, enabled: boolean | string | number) {
  if (statusSavingId.value) {
    return
  }
  statusSavingId.value = feature.id
  try {
    await updateSystemFeature(feature.id, {
      pageMenuId: feature.pageMenuId,
      featureName: feature.featureName,
      description: trimToUndefined(feature.description),
      sensitive: Boolean(feature.sensitive),
      sortNo: feature.sortNo ?? 0,
      status: Boolean(enabled) ? 'active' : 'disabled',
      remark: trimToUndefined(feature.remark),
      handlerKeys: feature.apis
        .filter((api) => !api.resourceCode)
        .map((api) => api.handlerKey),
      listResourceCodes: [
        ...new Set(
          feature.apis
            .map((api) => api.resourceCode)
            .filter((code): code is string => Boolean(code))
        ),
      ],
    })
    ElMessage.success(Boolean(enabled) ? '功能已启用' : '功能已停用，持有该功能的角色需重新登录')
    await loadPages()
  } catch (error) {
    ElMessage.error(toMessage(error, '修改功能状态失败'))
  } finally {
    statusSavingId.value = ''
  }
}

async function handleDeleteFeature(feature: FeatureView) {
  if (feature.builtIn) {
    ElMessage.warning('内置功能不允许删除，请改为停用')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定删除功能「${feature.featureName}」？角色中已勾选的该功能会一并移除，删除后不可恢复。`,
      '删除页面功能',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteSystemFeature(feature.id)
    ElMessage.success('功能已删除')
    await loadAll()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除功能失败'))
  }
}

function methodClass(method: string) {
  const value = (method || '').toUpperCase()
  if (value.includes('DELETE')) {
    return 'danger'
  }
  if (value.includes('POST')) {
    return 'primary'
  }
  if (value.includes('PUT') || value.includes('PATCH')) {
    return 'warning'
  }
  if (value.includes('GET')) {
    return 'success'
  }
  return 'info'
}

onMounted(() => {
  void loadAll()
})
</script>

<style scoped>
.feature-page {
  min-height: 0;
}

.feature-mgmt-layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 16px;
  min-height: 0;
}

.feature-page-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
  padding: 12px;
}

.feature-page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.feature-page-search {
  flex: 0 0 auto;
}

.feature-page-scroll {
  flex: 1 1 auto;
  min-height: 0;
  max-height: calc(100vh - 280px);
  overflow: auto;
  padding-right: 2px;
}

.feature-page-group {
  position: sticky;
  top: 0;
  z-index: 1;
  margin: 8px 0 2px;
  padding: 4px 6px;
  background: var(--card-bg);
  color: var(--text-faint);
  font-size: 12px;
  font-weight: 600;
}

.feature-page-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 7px 8px;
  border: 0;
  border-radius: 6px;
  color: var(--text-primary);
  font-size: 13px;
  text-align: left;
  background: transparent;
  cursor: pointer;
}

.feature-page-row.is-child {
  padding-left: 22px;
}

.feature-page-row:hover {
  background: var(--tint-bg);
}

.feature-page-row.is-active {
  background: var(--tint-bg);
  font-weight: 600;
}

.feature-page-name {
  flex: 1 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.feature-page-count {
  flex: 0 0 auto;
  min-width: 22px;
  padding: 0 6px;
  border-radius: 10px;
  background: var(--tint-bg);
  color: var(--text-faint);
  font-size: 11px;
  line-height: 18px;
  text-align: center;
}

.feature-page-empty {
  padding: 24px 8px;
  color: var(--text-faint);
  font-size: 13px;
  text-align: center;
}

.feature-main-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.feature-main-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.feature-main-title {
  font-size: 16px;
  font-weight: 600;
}

.feature-main-sub {
  margin-top: 4px;
  color: var(--text-faint);
  font-size: 12px;
}

.feature-name-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.feature-muted {
  color: var(--text-faint);
  font-size: 12px;
}

.feature-editor-grid {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 16px;
  min-height: 480px;
}

.feature-editor-basic {
  padding-right: 16px;
  border-right: 1px solid var(--border);
}

.feature-editor-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.feature-status-select {
  width: 100px;
}

.feature-editor-endpoints {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}

.feature-endpoint-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.feature-endpoint-head b {
  margin-right: 8px;
}

.feature-endpoint-head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.feature-list-resource-panel {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-bottom: 12px;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--tint-bg);
}

.feature-list-resource-empty {
  margin-bottom: 12px;
}

.feature-selected-panel {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  max-height: 76px;
  margin-bottom: 8px;
  padding: 7px 8px;
  overflow: auto;
  border: 1px dashed var(--border);
  border-radius: var(--radius-block);
  background: var(--tint-bg);
}

.feature-selected-tag {
  max-width: 300px;
}

.feature-selected-tag :deep(.el-tag__content) {
  display: flex;
  min-width: 0;
}

.feature-selected-body {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
  cursor: pointer;
}

.feature-selected-method {
  flex: 0 0 auto;
  font-family: var(--font-mono, monospace);
  font-size: 10px;
  font-weight: 600;
}

.feature-selected-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.feature-endpoint-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.feature-method-filter {
  width: 120px;
  flex: 0 0 auto;
}

.feature-endpoint-list {
  flex: 1 1 auto;
  min-height: 0;
  max-height: 540px;
  overflow: auto;
  padding: 4px 8px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

.feature-endpoint-group + .feature-endpoint-group {
  margin-top: 10px;
}

.feature-endpoint-group-head {
  position: sticky;
  top: 0;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 5px 4px;
  background: var(--card-bg);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
}

.feature-group-count {
  margin-left: 6px;
  color: var(--text-faint);
  font-size: 11px;
  font-weight: 400;
}

.feature-endpoint-row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 6px 4px;
  border-radius: 6px;
  cursor: pointer;
}

.feature-endpoint-row:hover {
  background: var(--tint-bg);
}

.feature-endpoint-row.is-selected {
  background: var(--tint-bg);
  box-shadow: inset 3px 0 0 var(--el-color-primary, #409eff);
}

.feature-endpoint-row.is-selected .feature-endpoint-summary {
  font-weight: 600;
}

.feature-method {
  flex: 0 0 auto;
  min-width: 54px;
  margin-top: 1px;
  padding: 1px 6px;
  border: 1px solid currentColor;
  border-radius: 4px;
  font-family: var(--font-mono, monospace);
  font-size: 11px;
  line-height: 17px;
  text-align: center;
}

.feature-method.is-success {
  color: var(--el-color-success, #67c23a);
}

.feature-method.is-primary {
  color: var(--el-color-primary, #409eff);
}

.feature-method.is-warning {
  color: var(--el-color-warning, #e6a23c);
}

.feature-method.is-danger {
  color: var(--el-color-danger, #f56c6c);
}

.feature-method.is-info {
  color: var(--text-faint);
}

.feature-endpoint-main {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-width: 0;
}

.feature-endpoint-summary {
  overflow: hidden;
  color: var(--text-primary);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.feature-endpoint-path {
  overflow: hidden;
  color: var(--text-faint);
  font-family: var(--font-mono, monospace);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>