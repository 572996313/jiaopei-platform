<template>
  <section class="education-page permission-overview">
    <div class="table-toolbar">
      <el-button @click="helpVisible = true">帮助</el-button>
      <el-button :icon="Refresh" circle :loading="loading" @click="loadAll" />
    </div>

    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <template v-else>
      <div class="dashboard-grid education-stat-grid">
        <article class="stat-card">
          <div class="stat-label">有功能的页面</div>
          <div class="stat-value">{{ overview?.pageCount ?? 0 }}</div>
          <div class="stat-hint">挂了至少一个页面功能的页面节点</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">页面功能</div>
          <div class="stat-value">{{ overview?.featureCount ?? 0 }}</div>
          <div class="stat-hint">含停用；按钮与表单按功能键判显隐</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">已绑定接口</div>
          <div class="stat-value">{{ overview?.boundApiCount ?? 0 }}</div>
          <div class="stat-hint">功能绑定的普通接口与通用列表资源</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">未纳管写接口</div>
          <div class="stat-value" :class="{ 'stat-value-danger': unboundWriteApis.length > 0 }">
            {{ unboundWriteApis.length }}
          </div>
          <div class="stat-hint">写接口没绑任何功能时，非管理员访问会 403</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">角色功能授权</div>
          <div class="stat-value">{{ overview?.roleGrantCount ?? 0 }}</div>
          <div class="stat-hint">角色持有的页面功能行数</div>
        </article>
      </div>

      <div class="panel-card permission-feature-panel">
        <div class="permission-toolbar">
          <el-input
            v-model="keyword"
            placeholder="搜索页面 / 功能名 / 功能键 / 接口 / 角色"
            clearable
            class="permission-search"
          />
          <el-select
            v-model="groupFilter"
            clearable
            placeholder="全部分组"
            class="permission-group"
          >
            <el-option v-for="group in groupOptions" :key="group" :label="group" :value="group" />
          </el-select>
          <div class="permission-filters">
            <button
              v-for="view in statusViews"
              :key="view.key"
              type="button"
              class="permission-filter"
              :class="{
                'is-active': viewKey === view.key,
                'is-empty': view.count === 0 && view.key !== 'all',
              }"
              @click="switchView(view)"
            >
              {{ view.label }}({{ view.count }})
            </button>
          </div>
        </div>

        <el-table
          :data="filteredFeatures"
          row-key="featureKey"
          class="permission-feature-table"
          :empty-text="features.length ? '没有匹配的功能' : '还没有登记页面功能'"
          @row-click="openFeature"
        >
          <el-table-column label="所属页面" min-width="200">
            <template #default="{ row }">
              <div class="cell-page">
                <span class="cell-page-group">{{ row.groupName || '未分组' }}</span>
                <span class="cell-page-name">
                  {{ row.menuName || '未挂页面' }}
                  <el-tag v-if="row.pageVisible === false" size="small" type="info" effect="plain">
                    隐藏页
                  </el-tag>
                </span>
                <code v-if="row.menuCode" class="cell-code">{{ row.menuCode }}</code>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="页面功能" min-width="280">
            <template #default="{ row }">
              <div class="cell-feature">
                <span class="cell-feature-name">
                  {{ row.featureName }}
                  <el-tag v-if="row.builtIn" size="small" type="info" effect="plain">内置</el-tag>
                  <el-tag v-if="row.sensitive" size="small" type="danger" effect="plain"
                    >敏感</el-tag
                  >
                  <el-tag v-if="row.status !== 'active'" size="small" type="warning" effect="plain">
                    停用
                  </el-tag>
                </span>
                <code class="cell-code">{{ row.featureKey }}</code>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="绑定接口" width="96" align="center">
            <template #default="{ row }">
              <span class="cell-count" :class="{ 'is-warning': row.apiCount === 0 }">
                {{ row.apiCount }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="持有角色" min-width="170">
            <template #default="{ row }">
              <span v-if="row.roles.length" class="cell-roles">
                {{ row.roles.map((role: FeatureRoleRef) => role.roleName).join('、') }}
              </span>
              <span v-else class="permission-muted">未授权</span>
            </template>
          </el-table-column>
          <el-table-column label="过渡期旧权限码" min-width="180">
            <template #default="{ row }">
              <code v-if="row.legacyPermissionCode" class="cell-code">
                {{ row.legacyPermissionCode }}
              </code>
              <span v-else class="permission-muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="72" align="center">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openFeature(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="panel-card permission-unbound-panel">
        <header class="permission-panel-head">
          <strong>未纳管写接口</strong>
          <small>写接口没有绑定任何页面功能，非管理员访问一律 403；按需补功能并绑定</small>
          <span class="permission-panel-count">{{ unboundWriteApis.length }} 条</span>
        </header>
        <el-table
          v-if="unboundWriteApis.length"
          :data="unboundWriteApis"
          row-key="handlerKey"
          max-height="360"
        >
          <el-table-column label="方法" width="92">
            <template #default="{ row }">
              <el-tag
                class="permission-api-method"
                :type="methodTagType(row.httpMethod)"
                size="small"
              >
                {{ row.httpMethod || 'ANY' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="路径" min-width="240">
            <template #default="{ row }">
              <code class="cell-code">{{ row.path || '—' }}</code>
            </template>
          </el-table-column>
          <el-table-column label="接口说明" min-width="220">
            <template #default="{ row }">
              <span class="permission-api-summary">{{ row.summary || '接口说明待补' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="moduleLabel" label="所属模块" min-width="130">
            <template #default="{ row }">
              {{ row.moduleLabel || '—' }}
            </template>
          </el-table-column>
          <el-table-column label="过渡期旧权限码" min-width="180">
            <template #default="{ row }">
              <code v-if="row.legacyPermissionCode" class="cell-code">
                {{ row.legacyPermissionCode }}
              </code>
              <span v-else class="permission-muted">—</span>
            </template>
          </el-table-column>
        </el-table>
        <p v-else class="permission-unbound-ok">所有写接口均已绑定页面功能。</p>
      </div>
    </template>

    <el-drawer
      v-model="drawerVisible"
      :title="activeFeature?.featureName || '功能详情'"
      size="620px"
    >
      <div v-if="activeFeature" class="permission-detail">
        <header class="permission-head">
          <div class="permission-title-row">
            <strong class="permission-title">{{ activeFeature.featureName }}</strong>
            <span class="permission-key">
              <code>{{ activeFeature.featureKey }}</code>
              <button type="button" class="permission-copy" @click="copyKey">复制</button>
            </span>
            <el-tag v-if="activeFeature.builtIn" size="small" type="info" effect="plain">
              内置
            </el-tag>
            <el-tag v-if="activeFeature.sensitive" size="small" type="danger" effect="plain">
              敏感
            </el-tag>
            <el-tag
              v-if="activeFeature.status !== 'active'"
              size="small"
              type="warning"
              effect="plain"
            >
              停用
            </el-tag>
          </div>
          <p v-if="activeFeature.description" class="permission-description">
            {{ activeFeature.description }}
          </p>
          <div class="permission-meta">
            <span>
              所属页面
              <b
                >{{ activeFeature.groupName || '未分组' }} /
                {{ activeFeature.menuName || '未挂页面' }}</b
              >
            </span>
            <span v-if="activeFeature.menuCode">
              页面编码 <code>{{ activeFeature.menuCode }}</code>
            </span>
            <span v-if="activeFeature.pageVisible === false">对侧边栏隐藏</span>
            <span v-if="activeFeature.legacyPermissionCode">
              过渡期旧权限码 <code>{{ activeFeature.legacyPermissionCode }}</code>
            </span>
          </div>
        </header>

        <section class="permission-section">
          <h3 class="permission-section-head">
            绑定的接口
            <small>访问这些接口时按该功能授权放行</small>
            <span class="permission-section-count">{{ activeFeature.apis.length }} 条</span>
          </h3>
          <div v-if="activeFeature.apis.length" class="permission-apis">
            <div
              v-for="api in activeFeature.apis"
              :key="`${api.handlerKey}:${api.resourceCode || api.path || ''}`"
              class="permission-api"
            >
              <el-tag
                class="permission-api-method"
                :type="api.resourceCode ? 'success' : methodTagType(api.httpMethod)"
                size="small"
              >
                {{ api.resourceCode ? '资源' : api.httpMethod || 'ANY' }}
              </el-tag>
              <div class="permission-api-main">
                <code class="permission-api-path">
                  {{ api.resourceCode ? `通用列表资源 · ${api.resourceCode}` : api.path || '—' }}
                </code>
                <span class="permission-api-handler">{{ api.handlerKey }}</span>
              </div>
              <span class="permission-api-summary">{{ api.summary || '接口说明待补' }}</span>
              <el-tag v-if="api.write" size="small" type="warning" effect="plain">写</el-tag>
            </div>
          </div>
          <p v-else class="permission-muted">
            该功能尚未绑定接口。若是给按钮/表单显隐用的纯功能键，可以不绑。
          </p>
        </section>

        <section class="permission-section">
          <h3 class="permission-section-head">
            持有该功能的角色
            <small>角色管理 → 授权页面与功能</small>
            <span class="permission-section-count">{{ activeFeature.roles.length }} 个</span>
          </h3>
          <div v-if="activeFeature.roles.length" class="permission-roles">
            <div
              v-for="role in activeFeature.roles"
              :key="String(role.roleId)"
              class="permission-role"
            >
              <div class="permission-role-name">{{ role.roleName }}</div>
              <code class="permission-role-code">{{ role.roleCode }}</code>
            </div>
          </div>
          <p v-else class="permission-muted">
            当前没有启用角色持有该功能，只有管理员/超管可直接使用。
          </p>
        </section>
      </div>
    </el-drawer>

    <PageHelpDialog v-model="helpVisible" title="权限总览说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import {
  fetchFeatureOverview,
  type FeatureOverview,
  type FeatureOverviewItem,
  type FeatureRoleRef,
} from '@cornerstone/core/api/system'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { toMessage } from './shared'

const overview = ref<FeatureOverview | null>(null)
const loading = ref(false)
const error = ref('')

const helpVisible = ref(false)
const helpSections = [
  {
    title: '数据从哪来',
    text: '按「页面 → 页面功能 → 绑定接口 / 持有角色」聚合后端 sys_feature、接口绑定与角色功能授权，按钮和表单按功能键显隐。',
  },
  {
    title: '未纳管写接口',
    text: '写接口必须绑定到某个页面功能才会放行；这里列出的写接口当前没有绑定，非管理员访问会 403，需要补功能并绑定。',
  },
  {
    title: '过渡期旧权限码',
    text: '旧权限码只作迁移参考，新功能不再填写；角色授权、按钮显隐都以页面功能和功能键为准。',
  },
  {
    title: '只读页',
    text: '数据实时聚合，页面只读；要调整授权去「角色管理 - 授权页面与功能」，要改功能去「页面功能」。',
  },
]

const keyword = ref('')
const groupFilter = ref('')
const viewKey = ref('all')
const drawerVisible = ref(false)
const activeKey = ref('')

const features = computed(() => overview.value?.features ?? [])
const unboundWriteApis = computed(() => overview.value?.unboundWriteApis ?? [])

const groupOptions = computed(() => {
  const groups = new Set<string>()
  for (const item of features.value) {
    if (item.groupName) groups.add(item.groupName)
  }
  return [...groups].sort((left, right) => left.localeCompare(right, 'zh-Hans-CN'))
})

const statusViews = computed(() => [
  { key: 'all', label: '全部', count: features.value.length },
  {
    key: 'noApi',
    label: '未绑定接口',
    count: features.value.filter((item) => item.apiCount === 0).length,
  },
  {
    key: 'noRole',
    label: '未授权角色',
    count: features.value.filter((item) => item.roles.length === 0).length,
  },
  {
    key: 'disabled',
    label: '已停用',
    count: features.value.filter((item) => item.status !== 'active').length,
  },
])

function switchView(view: { key: string; count: number }) {
  if (view.key !== 'all' && view.count === 0) return
  viewKey.value = view.key
}

function matchesKeyword(item: FeatureOverviewItem, text: string): boolean {
  if (!text) return true
  const haystack = [
    item.featureName,
    item.featureKey,
    item.description || '',
    item.menuName || '',
    item.menuCode || '',
    item.groupName || '',
    item.legacyPermissionCode || '',
    ...item.apis.flatMap((api) => [
      api.path || '',
      api.summary || '',
      api.handlerKey,
      api.resourceCode || '',
    ]),
    ...item.roles.flatMap((role) => [role.roleName, role.roleCode]),
  ]
    .join('\n')
    .toLowerCase()
  return haystack.includes(text)
}

const filteredFeatures = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return features.value.filter((item) => {
    if (groupFilter.value && item.groupName !== groupFilter.value) return false
    if (viewKey.value === 'noApi' && item.apiCount !== 0) return false
    if (viewKey.value === 'noRole' && item.roles.length !== 0) return false
    if (viewKey.value === 'disabled' && item.status === 'active') return false
    return matchesKeyword(item, text)
  })
})

const activeFeature = computed(
  () => features.value.find((item) => item.featureKey === activeKey.value) || null
)

function openFeature(row: FeatureOverviewItem) {
  activeKey.value = row.featureKey
  drawerVisible.value = true
}

function methodTagType(
  name?: string | null
): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (!name) return 'info'
  if (name.startsWith('GET')) return 'primary'
  if (name.startsWith('POST')) return 'success'
  if (name.startsWith('PUT')) return 'warning'
  if (name.startsWith('DELETE')) return 'danger'
  return 'info'
}

async function copyKey() {
  const key = activeFeature.value?.featureKey
  if (!key) return
  try {
    await navigator.clipboard.writeText(key)
    ElMessage.success(`已复制功能键 ${key}`)
  } catch {
    // 非安全上下文或浏览器不允许脚本写剪贴板时提示手动复制
    ElMessage.warning(`复制失败,请手动选中复制:${key}`)
  }
}

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await fetchFeatureOverview()
  } catch (err) {
    error.value = toMessage(err, '权限总览加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadAll()
})
</script>

<style scoped>
.permission-overview {
  gap: 12px;
}

.permission-overview .education-stat-grid {
  gap: 12px;
}

.permission-overview .stat-card {
  padding: 8px 12px;
}

.permission-overview .stat-value {
  font-size: 20px;
}

.stat-value-danger {
  color: var(--el-color-danger);
}

.permission-feature-panel,
.permission-unbound-panel {
  padding: 12px 14px;
}

.permission-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 10px;
}

.permission-search {
  width: 320px;
  max-width: 100%;
}

.permission-group {
  width: 160px;
}

.permission-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.permission-filter {
  padding: 1px 9px;
  font-size: 12px;
  line-height: 20px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
  border-radius: 11px;
  cursor: pointer;
}

.permission-filter:hover {
  color: var(--el-color-primary);
}

.permission-filter.is-active {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-7);
}

.permission-filter.is-empty {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
}

.permission-feature-table :deep(.el-table__row) {
  cursor: pointer;
}

.cell-page,
.cell-feature {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.cell-page-group {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cell-page-name,
.cell-feature-name {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.cell-feature-name {
  font-weight: 600;
}

.cell-code {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  word-break: break-all;
}

.cell-count {
  font-size: 13px;
  font-weight: 600;
}

.cell-count.is-warning {
  color: var(--el-color-warning);
}

.cell-roles {
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.permission-muted {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.permission-unbound-panel {
  margin-top: 12px;
}

.permission-panel-head {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.permission-panel-head small {
  font-weight: 400;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.permission-panel-count {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.permission-unbound-ok {
  margin: 0;
  padding: 10px 0 4px;
  font-size: 13px;
  color: var(--el-color-success);
}

.permission-api-summary {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.permission-detail {
  display: flex;
  flex-direction: column;
}

.permission-head {
  padding-bottom: 14px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.permission-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.permission-title {
  font-size: 17px;
}

.permission-key {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 6px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.permission-copy {
  padding: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: none;
  border: none;
  cursor: pointer;
}

.permission-copy:hover {
  color: var(--el-color-primary);
}

.permission-description {
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.permission-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin-top: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.permission-meta b {
  color: var(--el-text-color-primary);
}

.permission-section {
  padding: 14px 0 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.permission-section:last-child {
  border-bottom: none;
}

.permission-section-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 0 0 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.permission-section-head small {
  font-weight: 400;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.permission-section-count {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.permission-apis {
  font-size: 13px;
}

.permission-api {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);
}

.permission-api:last-child {
  border-bottom: none;
}

.permission-api-method {
  flex: 0 0 56px;
  justify-content: center;
}

.permission-api-main {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.permission-api-path {
  font-size: 12px;
  color: var(--el-text-color-primary);
  word-break: break-all;
}

.permission-api-handler {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  word-break: break-all;
}

.permission-roles {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.permission-role {
  min-width: 170px;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.permission-role-name {
  font-size: 13px;
  font-weight: 600;
}

.permission-role-code {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
</style>
