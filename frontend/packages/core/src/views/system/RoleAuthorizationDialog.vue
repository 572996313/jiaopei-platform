<template>
  <el-dialog
    :model-value="modelValue"
    title="授权页面与功能"
    width="1000px"
    top="6vh"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="education-dialog-context">
      <div><strong>角色：</strong>{{ role?.roleName || '-' }}</div>
      <div><strong>角色编码：</strong>{{ role?.roleCode || '-' }}</div>
      <div><strong>机构：</strong>{{ institutionStore.currentInstitutionName }}</div>
      <div class="role-auth-summary">
        已授权 {{ checkedPageIds.length }} 个页面、{{ checkedFeatureIds.length }} 项功能
      </div>
    </div>

    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <div v-loading="loading" class="role-auth-layout">
      <aside class="role-auth-pages">
        <el-input v-model="pageKeyword" placeholder="搜索页面名称" clearable size="small" />
        <div class="role-auth-page-list">
          <template v-for="group in filteredPageGroups" :key="group.id">
            <div v-if="!isStandaloneGroup(group)" class="role-auth-group" :title="group.name">
              {{ group.name }}
            </div>
            <div
              v-for="page in group.pages"
              :key="page.menuId"
              class="role-auth-page-item"
              :class="{
                'is-active': page.menuId === activePageId,
                'is-child': !isStandaloneGroup(group),
              }"
              role="button"
              tabindex="0"
              @click="activePageId = page.menuId"
              @keydown.enter="activePageId = page.menuId"
            >
              <el-checkbox
                :model-value="isPageChecked(page)"
                @click.stop
                @change="togglePage(page, $event as boolean)"
              />
              <span class="role-auth-page-name" :title="page.menuName">{{ page.menuName }}</span>
              <el-tag v-if="page.features.length === 0" size="small" type="info" effect="plain">
                只读
              </el-tag>
              <el-tag v-else-if="isPageChecked(page)" size="small" effect="plain">
                {{ checkedFeatureCountOf(page) }}/{{ activeFeaturesOf(page).length }}
              </el-tag>
            </div>
          </template>
          <div v-if="filteredPageGroups.length === 0" class="role-auth-empty">没有匹配的页面</div>
        </div>
      </aside>

      <section class="role-auth-actions">
        <template v-if="activePage">
          <header class="role-auth-actions-head">
            <div>
              <div class="role-auth-actions-title">{{ activePage.menuName }}</div>
              <div class="role-auth-actions-sub">{{ activePageHint }}</div>
            </div>
            <el-checkbox
              :model-value="isPageChecked(activePage)"
              @change="togglePage(activePage, $event as boolean)"
            >
              授予本页访问
            </el-checkbox>
          </header>

          <div v-if="activePage.features.length === 0" class="role-auth-empty">
            本页暂未维护功能；勾选左侧页面即可进入并查看。
          </div>

          <div v-else class="role-auth-action-list">
            <div
              v-for="feature in activePage.features"
              :key="feature.id"
              class="role-auth-action"
              :class="{ 'is-disabled-feature': isFeatureDisabled(feature) }"
            >
              <el-checkbox
                :model-value="isFeatureChecked(feature)"
                :disabled="!isPageChecked(activePage) || isFeatureDisabled(feature)"
                @change="toggleFeature(feature, $event as boolean)"
              >
                <span class="role-auth-action-label">{{ feature.featureName }}</span>
              </el-checkbox>
              <div v-if="feature.description" class="role-auth-action-desc">
                {{ feature.description }}
              </div>
              <div class="role-auth-action-tags">
                <el-tag v-if="feature.sensitive" size="small" type="danger" effect="plain">
                  敏感
                </el-tag>
                <el-tag v-if="isFeatureDisabled(feature)" size="small" type="info" effect="plain">
                  已停用
                </el-tag>
                <el-tag v-else size="small" effect="plain">
                  {{ feature.apis.length }} 个接口
                </el-tag>
              </div>
            </div>
          </div>
        </template>
        <div v-else class="role-auth-empty">请选择左侧页面</div>
      </section>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="role-auth-session-tip"
      title="勾选页面即可进入并按全部功能授权；只读角色取消页内功能即可。保存后，持有该角色的在线用户需重新登录，新授权随即生效。数据范围请在「配置数据范围」里单独维护。"
    />

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading" @click="submit">
        保存授权
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  fetchFeaturePages,
  fetchRoleAuthorization,
  updateRoleAuthorization,
} from '@cornerstone/core/api/system'
import type { FeaturePage, FeatureView, SystemRoleSummary } from '@cornerstone/core/api/system'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from './shared'

const props = defineProps<{
  modelValue: boolean
  role: SystemRoleSummary | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 保存成功后通知宿主刷新角色列表 */
  saved: []
}>()

const institutionStore = useInstitutionStore()
const institutionId = computed(() => institutionStore.currentInstitutionId)

const loading = ref(false)
const saving = ref(false)
const errorText = ref('')
const pages = ref<FeaturePage[]>([])
/** 已勾选进入的页面ID */
const checkedPageIds = ref<string[]>([])
/** 已勾选的功能ID */
const checkedFeatureIds = ref<string[]>([])
const activePageId = ref('')
const pageKeyword = ref('')

interface FeaturePageGroup {
  id: string
  name: string
  pages: FeaturePage[]
}

/**
 * 左侧页面按侧边栏的顶层分组排列（后端已按「分组 sortNo → 组内页面 sortNo」排好），
 * 关键字过滤后空组自然消失。
 */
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

/** 顶层散页自成一组：不再重复渲染与页面同名的组标题 */
function isStandaloneGroup(group: FeaturePageGroup) {
  return group.pages.length === 1 && group.pages[0].menuId === group.id
}

const activePage = computed<FeaturePage | null>(() => {
  const found = pages.value.find((page) => page.menuId === activePageId.value)
  return found ?? pages.value[0] ?? null
})

const activePageHint = computed(() => {
  const page = activePage.value
  if (!page) {
    return ''
  }
  if (!isPageChecked(page)) {
    return '页面未授权：勾选后才能配置本页功能。'
  }
  if (page.features.length === 0) {
    return '本页只提供查看，没有需要单独授权的操作。'
  }
  return '页面已授权：勾选页面时会选中该页当时已有的全部启用功能；取消功能即收回对应按钮与接口，页面本身仍可进入。页面以后新增的功能需要回到这里重新勾选。'
})

function isPageChecked(page: FeaturePage) {
  return checkedPageIds.value.includes(page.menuId)
}

function togglePage(page: FeaturePage, checked: boolean | string | number) {
  const nextPages = new Set(checkedPageIds.value)
  const nextFeatures = new Set(checkedFeatureIds.value)
  if (Boolean(checked)) {
    nextPages.add(page.menuId)
    // 勾页面 = 进入页面并默认获得全部启用功能；停用功能不自动授予。
    for (const feature of page.features) {
      if (!isFeatureDisabled(feature)) {
        nextFeatures.add(feature.id)
      }
    }
  } else {
    nextPages.delete(page.menuId)
    for (const feature of page.features) {
      nextFeatures.delete(feature.id)
    }
  }
  checkedPageIds.value = [...nextPages]
  checkedFeatureIds.value = [...nextFeatures]
}

function activeFeaturesOf(page: FeaturePage) {
  return page.features.filter((feature) => !isFeatureDisabled(feature))
}

function checkedFeatureCountOf(page: FeaturePage) {
  return activeFeaturesOf(page).filter((feature) => isFeatureChecked(feature)).length
}

function isFeatureChecked(feature: FeatureView) {
  return checkedFeatureIds.value.includes(feature.id)
}

function isFeatureDisabled(feature: FeatureView) {
  return feature.status === 'disabled'
}

function toggleFeature(feature: FeatureView, checked: boolean | string | number) {
  if (isFeatureDisabled(feature)) {
    return
  }
  const next = new Set(checkedFeatureIds.value)
  if (Boolean(checked)) {
    next.add(feature.id)
  } else {
    next.delete(feature.id)
  }
  checkedFeatureIds.value = [...next]
}

async function load() {
  const role = props.role
  if (!role) {
    return
  }
  loading.value = true
  errorText.value = ''
  pages.value = []
  checkedPageIds.value = []
  checkedFeatureIds.value = []
  activePageId.value = ''
  pageKeyword.value = ''
  try {
    const [pageResult, authorization] = await Promise.all([
      fetchFeaturePages(),
      fetchRoleAuthorization(role.id, institutionId.value),
    ])
    pages.value = pageResult
    const knownPageIds = new Set(pageResult.map((page) => page.menuId))
    const pageIdByFeatureId = new Map<string, string>()
    for (const page of pageResult) {
      for (const feature of page.features) {
        pageIdByFeatureId.set(feature.id, page.menuId)
      }
    }
    // 页面入口以角色已授权页面为准；功能授权存在但页面授权缺失时补上页面，
    // 避免回显只勾功能却进不去页面的矛盾状态。
    const checkedPages = new Set(
      authorization.menuIds.filter((menuId) => knownPageIds.has(menuId))
    )
    const checkedFeatures = [...authorization.featureIds]
    for (const featureId of checkedFeatures) {
      const pageId = pageIdByFeatureId.get(featureId)
      if (pageId) {
        checkedPages.add(pageId)
      }
    }
    checkedPageIds.value = [...checkedPages]
    checkedFeatureIds.value = checkedFeatures
    activePageId.value = pageResult[0]?.menuId ?? ''
  } catch (error) {
    errorText.value = toMessage(error, '角色授权加载失败')
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!props.role) {
    return
  }
  saving.value = true
  errorText.value = ''
  try {
    await updateRoleAuthorization(
      props.role.id,
      {
        menuIds: [...checkedPageIds.value],
        featureIds: [...checkedFeatureIds.value],
      },
      institutionId.value
    )
    ElMessage.success('角色授权已保存，相关在线用户需重新登录后生效')
    emit('saved')
    emit('update:modelValue', false)
  } catch (error) {
    errorText.value = toMessage(error, '保存角色授权失败')
  } finally {
    saving.value = false
  }
}

watch(
  () => [props.modelValue, props.role?.id, institutionId.value] as const,
  ([visible]) => {
    if (visible) {
      void load()
    }
  }
)
</script>

<style scoped>
.role-auth-summary {
  color: var(--text-secondary);
}

.role-auth-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 16px;
  min-height: 420px;
}

.role-auth-pages {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
}

.role-auth-page-list {
  flex: 1 1 auto;
  min-height: 0;
  max-height: 460px;
  overflow: auto;
  padding: 6px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

/* 分组标题吸顶：列表滚动时当前组名一直可见，按导航里的分组找页面不用来回翻 */
.role-auth-group {
  position: sticky;
  top: 0;
  z-index: 1;
  margin: 8px -2px 2px;
  padding: 4px 8px;
  background: var(--card-bg);
  color: var(--text-faint);
  font-size: 12px;
  font-weight: 600;
}

.role-auth-group:first-child {
  margin-top: 0;
}

.role-auth-page-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 6px 8px;
  border: 0;
  border-radius: 6px;
  color: var(--text-primary);
  font-size: 13px;
  text-align: left;
  background: transparent;
  cursor: pointer;
}

.role-auth-page-item:hover {
  background: var(--tint-bg);
}

.role-auth-page-item.is-child {
  padding-left: 24px;
}

.role-auth-page-item.is-active {
  background: var(--tint-bg);
  font-weight: 600;
}

.role-auth-page-name {
  flex: 1 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.role-auth-actions {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
}

.role-auth-actions-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.role-auth-actions-title {
  font-size: 15px;
  font-weight: 600;
}

.role-auth-actions-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-faint);
}

.role-auth-action-list {
  flex: 1 1 auto;
  min-height: 0;
  max-height: 400px;
  overflow: auto;
  padding-top: 8px;
}

.role-auth-action {
  padding: 9px 6px;
  border-radius: 6px;
}

.role-auth-action + .role-auth-action {
  border-top: 1px dashed var(--border);
}

.role-auth-action.is-disabled-feature {
  opacity: 0.65;
}

.role-auth-action-label {
  font-size: 13px;
  color: var(--text-primary);
}

.role-auth-action-desc {
  margin-left: 24px;
  font-size: 12px;
  color: var(--text-faint);
}

.role-auth-action-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 4px 0 0 24px;
}

.role-auth-empty {
  padding: 24px 8px;
  color: var(--text-faint);
  font-size: 13px;
  text-align: center;
}

.role-auth-session-tip {
  margin-top: 12px;
}
</style>