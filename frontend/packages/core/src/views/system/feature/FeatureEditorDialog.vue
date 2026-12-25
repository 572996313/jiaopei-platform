<template>
  <el-dialog
    v-model="visible"
    :title="mode === 'create' ? '新增页面功能' : '编辑页面功能'"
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
            <el-input :model-value="pageName" disabled />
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
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="savingFeature" @click="submitFeature">
        保存功能
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { createSystemFeature, updateSystemFeature } from '@cornerstone/core/api/system'
import type {
  FeatureEndpointView,
  FeatureListResourceView,
  FeatureSavePayload,
  FeatureView,
} from '@cornerstone/core/api/system'
import { toMessage, trimToUndefined } from '@cornerstone/core/views/system/shared'
import {
  buildEndpointGroups,
  emptyFeatureForm,
  mergeStaleEndpoints,
  methodClass,
  methodTagType,
  type EndpointGroup,
  type FeatureForm,
} from './featureModel'

/**
 * 页面功能编辑弹窗：左侧基础信息 + 右侧接口选择。
 *
 * <p>从 FeatureManagementView.vue 拆出，由父级用 v-if 控制挂载。接口目录与列表资源
 * 由父级传入；编辑时把已失效的历史接口合并进目录（mergeStaleEndpoints），
 * 保证它们能被看见并取消勾选。</p>
 */

const props = defineProps<{
  mode: 'create' | 'edit'
  /** 编辑时的功能原文；新建传 null。只在挂载时读一次 */
  sourceFeature: FeatureView | null
  pageMenuId: string
  pageName: string
  endpoints: FeatureEndpointView[]
  listResources: FeatureListResourceView[]
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'saved'): void
}>()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})

const editorError = ref('')
const savingFeature = ref(false)
const featureFormRef = ref<FormInstance>()

const source = props.mode === 'edit' ? props.sourceFeature : null

const featureForm = ref<FeatureForm>(
  source
    ? {
        featureName: source.featureName,
        description: source.description || '',
        sensitive: Boolean(source.sensitive),
        sortNo: source.sortNo ?? 0,
        status: source.status || 'active',
        remark: source.remark || '',
      }
    : emptyFeatureForm()
)

const selectedHandlerKeys = ref<string[]>(
  source ? source.apis.filter((api) => !api.resourceCode).map((api) => api.handlerKey) : []
)

const selectedListResourceCodes = ref<string[]>(
  source
    ? [
        ...new Set(
          source.apis
            .map((api) => api.resourceCode)
            .filter((code): code is string => Boolean(code))
        ),
      ]
    : []
)

const endpointKeyword = ref('')
const methodFilter = ref('')
const selectedOnly = ref(false)

const featureRules: FormRules = {
  featureName: [{ required: true, message: '功能名称不能为空', trigger: 'blur' }],
}

const allEndpoints = computed<FeatureEndpointView[]>(() =>
  mergeStaleEndpoints(props.endpoints, source)
)

const endpointByKey = computed(
  () => new Map(allEndpoints.value.map((endpoint) => [endpoint.handlerKey, endpoint]))
)

/** 已选清单按勾选顺序展示，包含已失效的历史接口，避免它们只体现在计数里。 */
const selectedEndpoints = computed<FeatureEndpointView[]>(() =>
  selectedHandlerKeys.value
    .map((key) => endpointByKey.value.get(key))
    .filter((endpoint): endpoint is FeatureEndpointView => Boolean(endpoint))
)

const endpointGroups = computed<EndpointGroup[]>(() =>
  buildEndpointGroups(allEndpoints.value, {
    selectedHandlerKeys: selectedHandlerKeys.value,
    selectedOnly: selectedOnly.value,
    keyword: endpointKeyword.value,
    methodFilter: methodFilter.value,
  })
)

const filteredEndpoints = computed(() => endpointGroups.value.flatMap((group) => group.endpoints))

function toggleListResource(resourceCode: string, checked: boolean | string | number) {
  const next = new Set(selectedListResourceCodes.value)
  if (Boolean(checked)) {
    next.add(resourceCode)
  } else {
    next.delete(resourceCode)
  }
  selectedListResourceCodes.value = [...next]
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
  if (!props.pageMenuId) {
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
      pageMenuId: props.pageMenuId,
      featureName: featureForm.value.featureName.trim(),
      description: trimToUndefined(featureForm.value.description),
      sensitive: featureForm.value.sensitive,
      sortNo: featureForm.value.sortNo,
      status: featureForm.value.status,
      remark: trimToUndefined(featureForm.value.remark),
      handlerKeys: [...selectedHandlerKeys.value],
      listResourceCodes: [...selectedListResourceCodes.value],
    }
    if (props.mode === 'create') {
      await createSystemFeature(payload)
      ElMessage.success('功能已创建，可到角色管理中授权')
    } else if (source) {
      await updateSystemFeature(source.id, payload)
      ElMessage.success('功能已保存')
    }
    visible.value = false
    emit('saved')
  } catch (error) {
    editorError.value = toMessage(error, '保存功能失败')
  } finally {
    savingFeature.value = false
  }
}
</script>

<style scoped>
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
