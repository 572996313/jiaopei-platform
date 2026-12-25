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
    <FeatureEditorDialog
      v-if="editorVisible"
      :mode="editorMode"
      :source-feature="editingFeature"
      :page-menu-id="activePage?.menuId || ''"
      :page-name="activePage?.menuName || ''"
      :endpoints="endpoints"
      :list-resources="listResources"
      @close="editorVisible = false"
      @saved="loadAll"
    />

    <!-- 未绑定写接口：让管理员知道还有哪些操作没纳入功能 -->
    <FeatureUnboundDialog
      v-if="unboundVisible"
      :endpoints="unboundWriteEndpoints"
      @close="unboundVisible = false"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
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
  FeatureView,
} from '@cornerstone/core/api/system'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { toMessage, trimToUndefined } from '@cornerstone/core/views/system/shared'
import FeatureEditorDialog from './feature/FeatureEditorDialog.vue'
import FeatureUnboundDialog from './feature/FeatureUnboundDialog.vue'
import { buildFeaturePageGroups, isStandaloneGroup } from './feature/featureModel'

/**
 * 页面功能维护页：左侧页面清单 + 右侧功能表格。
 *
 * <p>功能编辑弹窗（基础信息 + 接口选择）在 feature/FeatureEditorDialog.vue，
 * 未绑定写接口清单在 feature/FeatureUnboundDialog.vue；页面分组、接口目录分组
 * 等纯逻辑在 feature/featureModel.ts。本文件只负责数据加载与页面选择。</p>
 */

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
const editingFeature = ref<FeatureView | null>(null)
const unboundVisible = ref(false)
const statusSavingId = ref('')

const filteredPageGroups = computed(() =>
  buildFeaturePageGroups(pages.value, pageKeyword.value)
)

const activePage = computed<FeaturePage | null>(() => {
  const found = pages.value.find((page) => page.menuId === activePageId.value)
  return found ?? pages.value[0] ?? null
})

const unboundWriteEndpoints = computed(() =>
  endpoints.value.filter(
    (endpoint) => endpoint.write && endpoint.boundFeatureNames.length === 0
  )
)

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
  editorVisible.value = true
}

function openEditFeature(feature: FeatureView) {
  activePageId.value = feature.pageMenuId
  editingFeature.value = feature
  editorMode.value = 'edit'
  editorVisible.value = true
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
</style>
