<template>
  <section class="education-page insight-page">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="页面权限档案" name="profile">
        <el-alert
          v-if="errorText"
          :title="errorText"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <div class="table-toolbar">
          <el-input
            v-model="pageKeyword"
            class="insight-search"
            placeholder="搜索页面名称 / 编码 / 路径"
            clearable
          />
          <el-select v-model="guardFilter" class="insight-guard-filter" clearable placeholder="守卫情况">
            <el-option label="已登记守卫" value="registered" />
            <el-option label="无数据范围守卫" value="none" />
            <el-option label="未登记" value="unregistered" />
          </el-select>
          <NoteHint label="这张表怎么看" :width="720">
            <p>
              每个页面被<b>三层权限</b>叠着管：能否进入页面（角色授权）、能点哪些按钮（页面功能）、
              能看到哪些行（数据范围维度）。这里把三层在一处摊开。
            </p>
            <p>
              「数据范围守卫」列显示该页面受哪些维度收窄；
              <b>红色「无守卫」</b>表示数据范围配置对它不生效（仅受页面入口限制）；
              <b>黄色「未登记」</b>表示代码里没有登记收窄情况，需要补登记才能确认。
            </p>
            <p>
              「登录即可读」提示列出没绑定任何功能的读接口——这类接口任何登录账号都能调，
              行可见性完全靠数据范围守卫兜底。
            </p>
          </NoteHint>
          <div class="education-context-text">
            共 {{ filteredPages.length }} 个页面；无守卫 {{ zeroGuardCount }} 个；未绑定读接口
            {{ profile?.unboundReadApiCount ?? 0 }} 个
          </div>
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="filteredPages"
            v-loading="loadingProfile"
            border
            row-key="menuId"
            :height="height"
            empty-text="没有匹配的页面"
          >
            <el-table-column label="分组" width="130" show-overflow-tooltip>
              <template #default="{ row }">
                <span :class="{ 'insight-muted': row.systemGroup }">{{ row.groupName || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="页面" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <strong>{{ row.menuName }}</strong>
                <span class="insight-muted insight-path">{{ row.path }}</span>
              </template>
            </el-table-column>
            <el-table-column label="能进入的角色" min-width="200">
              <template #default="{ row }">
                <span v-if="!row.roleNames.length" class="insight-danger">无（没人能进）</span>
                <el-tooltip v-else placement="top" :content="row.roleNames.join('、')">
                  <span>{{ row.roleNames.length }} 个角色</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="页面功能" width="180" show-overflow-tooltip>
              <template #default="{ row }">
                <span v-if="!row.features.length" class="insight-muted">未维护功能</span>
                <el-tooltip v-else placement="top">
                  <template #content>
                    <div v-for="feature in row.features" :key="feature.featureKey">
                      {{ feature.featureName }}（{{ feature.apiCount }} 接口{{ feature.status !== 'active' ? '，已停用' : '' }}）
                    </div>
                  </template>
                  <span>{{ row.features.length }} 项功能 / {{ totalApiCount(row) }} 接口</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="数据范围守卫" min-width="240">
              <template #default="{ row }">
                <template v-if="row.guardRegistered">
                  <template v-if="row.dimensionKeys.length">
                    <el-tag
                      v-for="key in row.dimensionKeys"
                      :key="key"
                      size="small"
                      effect="plain"
                      class="insight-dim-tag"
                    >
                      {{ dimensionLabel(key) }}
                    </el-tag>
                  </template>
                  <el-tag v-else size="small" type="danger" effect="plain">无守卫</el-tag>
                  <el-tooltip v-if="row.guardNote" :content="row.guardNote" placement="top">
                    <span class="insight-muted insight-note">{{ row.guardNote }}</span>
                  </el-tooltip>
                </template>
                <el-tooltip
                  v-else-if="!row.systemGroup"
                  content="代码里没有登记这个页面的收窄情况，无法确认数据范围配置是否生效"
                  placement="top"
                >
                  <el-tag size="small" type="warning" effect="plain">未登记</el-tag>
                </el-tooltip>
                <span v-else class="insight-muted">底座页面（按功能授权）</span>
              </template>
            </el-table-column>
            <el-table-column label="资源字段绑定" min-width="240">
              <template #default="{ row }">
                <span v-if="!row.dataScopeResources.length" class="insight-muted">未声明</span>
                <el-tooltip v-else placement="top">
                  <template #content>
                    <div
                      v-for="resource in row.dataScopeResources"
                      :key="resource.resourceKey"
                      class="insight-resource-tip"
                    >
                      <strong>{{ resource.label }}（{{ resource.resourceKey }}）</strong>
                      <span>
                        ：{{ resourceBindingText(resource) }}（{{ resource.modes.join(' / ') }}）
                      </span>
                    </div>
                  </template>
                  <span>{{ row.dataScopeResources.length }} 个资源</span>
                </el-tooltip>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>

        <el-collapse v-if="(profile?.unboundReadApis.length ?? 0) > 0" class="insight-unbound">
          <el-collapse-item :title="`登录即可读的接口（${profile?.unboundReadApiCount} 个）——未绑定任何页面功能，任何登录账号都能调`">
            <el-table :data="profile?.unboundReadApis" border size="small" max-height="320">
              <el-table-column prop="moduleLabel" label="模块" width="140" show-overflow-tooltip />
              <el-table-column prop="httpMethod" label="方法" width="80" />
              <el-table-column prop="path" label="路径" min-width="260" show-overflow-tooltip />
              <el-table-column prop="summary" label="说明" min-width="220" show-overflow-tooltip />
            </el-table>
          </el-collapse-item>
        </el-collapse>

        <div class="insight-matrix">
          <div class="insight-matrix-title">
            数据范围维度 × 角色配置（当前机构视角）
            <span class="insight-muted">「未配置」的角色参与该维度但没配——只要有它，该维度对多角色账号整体不限制</span>
          </div>
          <el-table
            :data="matrixRows"
            v-loading="loadingProfile"
            border
            size="small"
            max-height="360"
            row-key="roleId"
          >
            <el-table-column prop="roleName" label="角色" min-width="160" show-overflow-tooltip />
            <el-table-column
              v-for="dimension in profile?.dimensions ?? []"
              :key="dimension.dimensionKey"
              :label="dimension.dimensionLabel"
              min-width="150"
            >
              <template #default="{ row }">
                <span v-if="!row.levels[dimension.dimensionKey]" class="insight-danger">未配置</span>
                <span v-else>{{ row.levels[dimension.dimensionKey] }}</span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="权限解释器" name="explain">
        <div class="insight-explain-bar">
          <el-select
            v-model="explainUserId"
            filterable
            remote
            clearable
            :remote-method="searchUsers"
            :loading="searchingUsers"
            placeholder="选择要解释的账号（可搜索用户名/姓名）"
            class="insight-user-select"
          >
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="`${user.displayName || user.username}（${user.username}）`"
              :value="user.id"
            />
          </el-select>
          <el-select
            v-model="explainMenuCode"
            filterable
            clearable
            placeholder="选择页面"
            class="insight-page-select"
          >
            <el-option
              v-for="page in profile?.pages ?? []"
              :key="page.menuCode"
              :label="`${page.menuName}（${page.groupName || '未分组'}）`"
              :value="page.menuCode"
            />
          </el-select>
          <el-button
            type="primary"
            :loading="loadingExplain"
            :disabled="!explainUserId || !explainMenuCode"
            @click="runExplain"
          >
            解释
          </el-button>
          <div class="education-context-text">
            按登录快照同一套口径离线解析：设完权限跑一遍，结果直接摆在这里。
          </div>
        </div>

        <el-alert
          v-if="explainError"
          :title="explainError"
          type="error"
          show-icon
          :closable="false"
          class="education-alert"
        />

        <template v-if="explain">
          <div class="education-dialog-context insight-explain-user">
            <div>
              <strong>账号：</strong>{{ explain.user.displayName || explain.user.username }}
              （{{ explain.user.username }}）
            </div>
            <div><strong>机构：</strong>{{ explain.user.orgName || '-' }}</div>
            <div><strong>角色：</strong>{{ explain.user.roleNames.join('、') || '无' }}</div>
          </div>

          <el-alert
            :title="entryTitle"
            :type="explain.entry.accessible ? 'success' : 'warning'"
            show-icon
            :closable="false"
            class="education-alert"
            :description="entryDescription"
          />
          <el-alert
            v-if="explain.platformAdmin"
            title="该账号持有平台管理员角色，不受任何数据范围限制。"
            type="warning"
            show-icon
            :closable="false"
            class="education-alert"
          />

          <div v-if="explain.features.length" class="insight-block">
            <div class="insight-block-title">页面功能（按钮）</div>
            <div class="insight-features">
              <span
                v-for="feature in explain.features"
                :key="feature.featureName"
                class="insight-feature"
                :class="{ 'is-granted': feature.granted, 'is-disabled': feature.status !== 'active' }"
              >
                {{ feature.featureName }}
                <span v-if="feature.status !== 'active'" class="insight-muted">（已停用）</span>
              </span>
            </div>
          </div>

          <div v-if="explain.dimensions.length" class="insight-block">
            <div class="insight-block-title">数据范围（能看到哪些行）</div>
            <div class="insight-dimensions">
              <div
                v-for="dimension in explain.dimensions"
                :key="dimension.dimensionKey"
                class="insight-dimension"
                :class="{ 'is-open': !dimension.restricted }"
              >
                <div class="insight-dimension-head">
                  <b>{{ dimension.dimensionLabel }}</b>
                  <el-tag v-if="!dimension.declared" size="small" type="warning" effect="plain">
                    页面未声明受此维度收窄
                  </el-tag>
                  <el-tag
                    v-if="dimension.restricted"
                    size="small"
                    :type="dimension.dynamicRelated ? 'success' : 'info'"
                    effect="plain"
                  >
                    {{ dimension.dynamicRelated ? '动态档（按业务关系现算）' : '静态档' }}
                  </el-tag>
                </div>
                <div class="insight-dimension-level">
                  {{ dimension.restricted ? dimension.levelLabel : '不限制' }}
                  <span v-if="dimension.visibleRowCount != null" class="insight-count">
                    预计可见 {{ dimension.visibleRowCount }} {{ dimension.rowLabel }}
                  </span>
                </div>
                <div v-if="dimension.levelHint" class="insight-muted">{{ dimension.levelHint }}</div>
                <div v-if="dimension.values.length" class="insight-dimension-values">
                  {{ dimension.values.map((item) => item.name || item.value).join('、') }}
                </div>
                <div class="insight-dimension-roles">
                  <span v-if="dimension.configuredRoleNames.length" class="insight-ok">
                    已配置：{{ dimension.configuredRoleNames.join('、') }}
                  </span>
                  <span v-if="dimension.unconfiguredRoleNames.length" class="insight-danger">
                    参与但未配置（放大成不限制）：{{ dimension.unconfiguredRoleNames.join('、') }}
                  </span>
                </div>
                <div v-if="dimension.note" class="insight-muted">{{ dimension.note }}</div>
              </div>
            </div>
            <div v-if="explain.otherRestrictedDimensions.length" class="insight-muted">
              该账号在其他维度受限（{{ explain.otherRestrictedDimensions.join('、') }}），
              但本页面未声明受其收窄，对本页不生效。
            </div>
          </div>

          <el-alert
            v-for="(warning, index) in explain.warnings"
            :key="index"
            :title="warning"
            type="warning"
            show-icon
            :closable="false"
            class="education-alert"
          />
        </template>
        <div v-else-if="!loadingExplain" class="education-empty">
          选择账号与页面后点击「解释」，查看该账号在此页面的真实可见范围
        </div>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  explainPermission,
  fetchPermissionProfile,
  fetchSystemUserPage,
} from '@cornerstone/core/api/system'
import type {
  PageDataScopeResource,
  PermissionExplain,
  PermissionProfile,
  SystemUserSummary,
} from '@cornerstone/core/api/system'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { toMessage } from './shared'

const activeTab = ref('profile')
const loadingProfile = ref(false)
const errorText = ref('')
const profile = ref<PermissionProfile | null>(null)
const pageKeyword = ref('')
const guardFilter = ref<'registered' | 'none' | 'unregistered' | ''>('')

// ---- 解释器 ----
const explainUserId = ref('')
const explainMenuCode = ref('')
const loadingExplain = ref(false)
const explainError = ref('')
const explain = ref<PermissionExplain | null>(null)
const userOptions = ref<SystemUserSummary[]>([])
const searchingUsers = ref(false)

const filteredPages = computed(() => {
  const keyword = pageKeyword.value.trim().toLowerCase()
  return (profile.value?.pages ?? []).filter((page) => {
    if (
      keyword &&
      !`${page.menuName} ${page.menuCode} ${page.path ?? ''}`.toLowerCase().includes(keyword)
    ) {
      return false
    }
    if (guardFilter.value === 'registered' && !page.guardRegistered) {
      return false
    }
    if (guardFilter.value === 'none' && !(page.guardRegistered && page.dimensionKeys.length === 0)) {
      return false
    }
    if (guardFilter.value === 'unregistered' && (page.guardRegistered || page.systemGroup)) {
      return false
    }
    return true
  })
})

const zeroGuardCount = computed(
  () =>
    (profile.value?.pages ?? []).filter(
      (page) => page.guardRegistered && page.dimensionKeys.length === 0
    ).length
)

/** 维度 × 角色矩阵：一行一个角色，一列一个维度 */
const matrixRows = computed(() => {
  const dimensions = profile.value?.dimensions ?? []
  const byRole = new Map<string, { roleName: string; levels: Record<string, string | null> }>()
  for (const dimension of dimensions) {
    for (const item of dimension.roleLevels) {
      const row = byRole.get(item.roleId) ?? {
        roleName: item.roleName,
        levels: {} as Record<string, string | null>,
      }
      row.levels[dimension.dimensionKey] = item.level ? item.levelLabel ?? item.level : null
      byRole.set(item.roleId, row)
    }
  }
  return [...byRole.entries()].map(([roleId, row]) => ({ roleId, ...row }))
})

function dimensionLabel(key: string) {
  return profile.value?.dimensions.find((dimension) => dimension.dimensionKey === key)
    ?.dimensionLabel ?? key
}

function resourceBindingText(resource: PageDataScopeResource) {
  return resource.bindings
    .map((binding) => `${dimensionLabel(binding.dimensionKey)}→${binding.column}`)
    .join('、')
}

function totalApiCount(page: { features: { apiCount?: number | null }[] }) {
  return page.features.reduce((sum, feature) => sum + (feature.apiCount ?? 0), 0)
}

const entryTitle = computed(() => {
  const current = explain.value
  if (!current) {
    return ''
  }
  return current.entry.accessible
    ? `可以进入「${current.page.menuName}」`
    : `无法进入「${current.page.menuName}」`
})

const entryDescription = computed(() => {
  const entry = explain.value?.entry
  if (!entry) {
    return ''
  }
  if (entry.accessible) {
    return entry.grantedByRoleNames.length
      ? `入口来自角色：${entry.grantedByRoleNames.join('、')}`
      : undefined
  }
  return entry.deniedReason ?? undefined
})

async function loadProfile() {
  loadingProfile.value = true
  errorText.value = ''
  try {
    profile.value = await fetchPermissionProfile()
  } catch (error) {
    errorText.value = toMessage(error, '页面权限档案加载失败')
  } finally {
    loadingProfile.value = false
  }
}

async function searchUsers(keyword: string) {
  if (!keyword.trim()) {
    userOptions.value = []
    return
  }
  searchingUsers.value = true
  try {
    const result = await fetchSystemUserPage({ keyword: keyword.trim(), page: 1, pageSize: 20 })
    userOptions.value = result.records ?? []
  } catch {
    userOptions.value = []
  } finally {
    searchingUsers.value = false
  }
}

async function runExplain() {
  if (!explainUserId.value || !explainMenuCode.value) {
    return
  }
  loadingExplain.value = true
  explainError.value = ''
  explain.value = null
  try {
    explain.value = await explainPermission(explainUserId.value, explainMenuCode.value)
  } catch (error) {
    explainError.value = toMessage(error, '权限解释失败')
  } finally {
    loadingExplain.value = false
  }
}

onMounted(() => {
  void loadProfile()
})
</script>

<style scoped>
.insight-search {
  width: 240px;
}

.insight-guard-filter {
  width: 170px;
}

.insight-muted {
  color: var(--text-faint);
  font-size: 12px;
}

.insight-danger {
  color: var(--el-color-danger);
  font-size: 12px;
}

.insight-ok {
  color: var(--el-color-success);
  font-size: 12px;
}

.insight-path {
  margin-left: 8px;
}

.insight-note {
  margin-left: 8px;
}

.insight-resource-tip + .insight-resource-tip {
  margin-top: 4px;
}

.insight-dim-tag {
  margin-right: 4px;
}

.insight-unbound {
  margin-top: 12px;
}

.insight-matrix {
  margin-top: 20px;
}

.insight-matrix-title {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
}

.insight-explain-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.insight-user-select {
  width: 280px;
}

.insight-page-select {
  width: 260px;
}

.insight-explain-user {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
}

.insight-block {
  margin: 14px 0;
}

.insight-block-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}

.insight-features {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.insight-feature {
  padding: 3px 10px;
  border: 1px solid var(--border);
  border-radius: 999px;
  font-size: 12px;
  color: var(--text-faint);
}

.insight-feature.is-granted {
  border-color: var(--el-color-success);
  color: var(--el-color-success);
}

.insight-feature.is-disabled {
  opacity: 0.6;
}

.insight-dimensions {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 10px;
}

.insight-dimension {
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.insight-dimension.is-open {
  border-color: var(--el-color-warning);
}

.insight-dimension-head {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.insight-dimension-level {
  font-size: 15px;
  font-weight: 600;
}

.insight-count {
  margin-left: 10px;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-color-primary);
}

.insight-dimension-values {
  font-size: 12px;
}

.insight-dimension-roles {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
</style>
