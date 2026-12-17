<template>
  <el-dialog
    v-model="visible"
    class="all-pages-dialog"
    title="全部功能"
    width="min(1080px, 92vw)"
    append-to-body
    @opened="focusSearch"
    @closed="keyword = ''"
  >
    <div class="all-pages-toolbar">
      <el-input
        ref="searchRef"
        v-model="keyword"
        class="all-pages-search"
        placeholder="搜页面名称，如「排课」「名册」"
        :prefix-icon="Search"
        clearable
      />
      <span class="all-pages-hint"
        >点页面右侧星标即可收进左侧导航；在左栏里右键「常用」图标也能收藏，收藏的图标可上下拖动排序。</span
      >
      <!-- 两种看法同一份数据：总览式按文字瀑布一屏扫完，应用式按图标磁贴浏览 -->
      <el-radio-group
        v-model="viewMode"
        size="small"
        class="all-pages-view-switch"
        aria-label="页面浏览方式"
      >
        <el-radio-button value="overview">总览式</el-radio-button>
        <el-radio-button value="app">应用式</el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="!groups.length" class="all-pages-empty">
      当前账号还没有任何可用页面的授权，请联系管理员分配角色。
    </div>
    <div v-else-if="!matchedGroups.length" class="all-pages-empty">
      没有匹配「{{ keyword }}」的页面。
    </div>

    <template v-else>
      <!-- 空搜索时先给"最近打开"：不记得页名时，刚才点过的往往就是目标 -->
      <div v-if="showRecents" class="all-pages-recents">
        <span class="all-pages-recents-label">最近打开</span>
        <button
          v-for="page in recentPages"
          :key="page.to"
          type="button"
          class="all-pages-recent-chip"
          @click="pick(page.to)"
        >
          <el-icon><component :is="page.icon || Document" /></el-icon>
          <span>{{ page.label }}</span>
        </button>
      </div>

      <!--
        总览式：四列文字瀑布。去掉磁贴的等高约束，46 个页面基本一屏扫完；
        分组标题仍在，星标保留，适合已经知道页名、只想快速扫一眼的场景。
      -->
      <div v-if="viewMode === 'overview'" class="all-pages-overview">
        <section
          v-for="group in matchedGroups"
          :key="group.key"
          class="all-pages-overview-group"
          :style="{ '--tone': group.tone }"
        >
          <div class="all-pages-group-head">
            <span class="all-pages-group-icon">
              <el-icon><component :is="group.icon || Grid" /></el-icon>
            </span>
            <b class="all-pages-group-title">{{ group.label }}</b>
            <span class="all-pages-group-count">{{ group.pages.length }}</span>
          </div>
          <div class="all-pages-overview-rows">
            <div
              v-for="page in group.pages"
              :key="page.to"
              class="all-pages-overview-row"
              :class="{ 'is-active': isPageActive(page.to) }"
            >
              <button
                type="button"
                class="all-pages-overview-main"
                :title="page.label"
                :aria-current="isPageActive(page.to) ? 'page' : undefined"
                @click="pick(page.to)"
              >
                <el-icon class="all-pages-overview-icon">
                  <component :is="page.icon || Document" />
                </el-icon>
                <span class="all-pages-overview-name">{{ page.label }}</span>
              </button>
              <button
                type="button"
                class="all-pages-overview-star"
                :class="{ 'is-on': isFavorite(page.to) }"
                :title="isFavorite(page.to) ? '取消收藏' : '收进左侧收藏'"
                :aria-pressed="isFavorite(page.to)"
                @click.stop="toggleFavorite(page.to)"
              >
                <el-icon>
                  <StarFilled v-if="isFavorite(page.to)" />
                  <Star v-else />
                </el-icon>
              </button>
            </div>
          </div>
        </section>
      </div>

      <!--
        应用式目录：每个分组一条标题（组色图标 + 组名 + 数量）+ 一排图标磁贴。
        组色只染图标底、不铺满整块——46 个页面靠"组标题 / 组色 / 页面图标"三层区分，
        而不是十几张长得一样的白卡。颜色是纯表现层，按分组顺序取色，不按组名写死。
      -->
      <div v-else class="all-pages-board">
        <section
          v-for="group in matchedGroups"
          :key="group.key"
          class="all-pages-group"
          :style="{ '--tone': group.tone }"
        >
          <div class="all-pages-group-head">
            <span class="all-pages-group-icon">
              <el-icon><component :is="group.icon || Grid" /></el-icon>
            </span>
            <b class="all-pages-group-title">{{ group.label }}</b>
            <span class="all-pages-group-count">{{ group.pages.length }}</span>
          </div>

          <div class="all-pages-tiles">
            <div
              v-for="page in group.pages"
              :key="page.to"
              class="all-pages-tile"
              :class="{ 'is-active': isPageActive(page.to) }"
            >
              <button
                type="button"
                class="all-pages-tile-main"
                :title="page.label"
                :aria-current="isPageActive(page.to) ? 'page' : undefined"
                @click="pick(page.to)"
              >
                <span class="all-pages-tile-icon">
                  <el-icon><component :is="page.icon || Document" /></el-icon>
                </span>
                <span class="all-pages-tile-name">{{ page.label }}</span>
              </button>
              <button
                type="button"
                class="all-pages-star"
                :class="{ 'is-on': isFavorite(page.to) }"
                :title="isFavorite(page.to) ? '取消收藏' : '收进左侧收藏'"
                :aria-pressed="isFavorite(page.to)"
                @click.stop="toggleFavorite(page.to)"
              >
                <el-icon>
                  <StarFilled v-if="isFavorite(page.to)" />
                  <Star v-else />
                </el-icon>
              </button>
            </div>
          </div>
        </section>
      </div>
    </template>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Document, Grid, Search, Star, StarFilled } from '@element-plus/icons-vue'
import type { ElInput } from 'element-plus'
import {
  matchesPageKeyword,
  pathMatchesPrefix,
  useNavModel,
  type NavPageGroup,
  type SearchablePage,
} from '@cornerstone/core/composables/use-nav-model'
import { useFavoritePages } from '@cornerstone/core/composables/use-favorites'
import { useTabsStore } from '@cornerstone/core/stores/tabs'

/**
 * 「全部功能」大面板。
 *
 * 存在理由：图标导航不再铺全部分组，客户需要一个"系统里到底有哪些页面"的可见答案。
 * 做成可拖动、可缩放的悬浮面板而不是整页——整页会把人从当前正在做的事里拽走，
 * 找完一个页面回去还得再点一次页签。
 *
 * 数据一律来自 `useNavModel()` 的 `pageGroups`——与侧边栏、搜索面板同源。
 * **不要在这里再按分组名/路径硬编码一份清单，也不要自己再遍历 navGroups**，
 * 那是本仓库反复踩过的"前端第二份导航事实源"，客户在后台改完这里就不跟着变了。
 *
 * 版式有两种，同一份数据、同一套收藏逻辑：应用式（分组标题 + 图标磁贴）适合靠图标扫，
 * 总览式（四列文字瀑布）适合一屏看完、按页名找。默认应用式，切换结果记在浏览器。
 * 图标窄栏只放常用/收藏，这里是"看全貌"的地方，46 个页面必须能快速扫到。
 */

/**
 * 分组色相表：按分组顺序循环取色，组名/图标从菜单树实时取，颜色只做视觉区分。
 * **不要在组件里按组名写死颜色**——后台改名、加组后就会失配；色相在 groups 计算阶段
 * 就固定下来，搜索过滤时颜色也不会跟着重排。
 */
const GROUP_TONES = [
  '#2d6cdf',
  '#0e7490',
  '#0f766e',
  '#b45309',
  '#6d28d9',
  '#047857',
  '#be123c',
  '#4338ca',
  '#a21caf',
  '#c2410c',
  '#475569',
  '#4d7c0f',
  '#0369a1',
  '#6b7280',
] as const

/** 面板顶部「最近打开」最多放几个：再多会把分组区挤下去，失去"顺手打开"的意义 */
const MAX_RECENT_PAGES = 6

/** 版式偏好按浏览器记住；默认沿用原来的应用式，总览式由用户自己切 */
const VIEW_MODE_STORAGE_KEY = 'cornerstone.all-pages.view-mode'
type ViewMode = 'overview' | 'app'

function initialViewMode(): ViewMode {
  try {
    return localStorage.getItem(VIEW_MODE_STORAGE_KEY) === 'overview' ? 'overview' : 'app'
  } catch {
    return 'app'
  }
}

type GroupWithTone = NavPageGroup & { tone: string }

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value),
})

const route = useRoute()
const router = useRouter()
const tabs = useTabsStore()
const { pageGroups, pageByPath } = useNavModel()
const { isFavorite, toggleFavorite } = useFavoritePages()

const keyword = ref('')
const viewMode = ref<ViewMode>(initialViewMode())
const searchRef = ref<InstanceType<typeof ElInput> | null>(null)

watch(viewMode, (mode) => {
  try {
    localStorage.setItem(VIEW_MODE_STORAGE_KEY, mode)
  } catch {
    // 隐私模式/存储被禁用时只影响记忆偏好，不影响使用
  }
})

const groups = computed<GroupWithTone[]>(() =>
  pageGroups.value.map((group, index) => ({
    ...group,
    tone: GROUP_TONES[index % GROUP_TONES.length],
  }))
)

/** 搜索时整组过滤：组里一条都没命中就不出现，命中的组保持菜单顺序 */
const matchedGroups = computed(() => {
  const term = keyword.value.trim()
  if (!term) {
    return groups.value
  }
  return groups.value
    .map((group) => ({
      ...group,
      pages: group.pages.filter((page) => matchesPageKeyword(page, term)),
    }))
    .filter((group) => group.pages.length > 0)
})

/**
 * 最近打开：与页签的 `history` 同源，取最近 6 个仍能解析到菜单的页面。
 * 只存路径，名称/图标从 `pageByPath` 实时取；授权被收回的页面静默跳过。
 * 这里按访问时间倒序——"刚才点过什么"才是它要回答的问题，不需要常用栏那套固定顺序。
 */
const recentPages = computed<SearchablePage[]>(() => {
  const pages: SearchablePage[] = []
  for (const item of tabs.history) {
    if (pages.length >= MAX_RECENT_PAGES) {
      break
    }
    const page = pageByPath.value.get(item.path)
    if (page) {
      pages.push(page)
    }
  }
  return pages
})

const showRecents = computed(() => !keyword.value.trim() && recentPages.value.length > 0)

function isPageActive(path: string) {
  return pathMatchesPrefix(route.path, path)
}

/** 选定即收起面板：留着它挡住新页面没有意义，用户要看的是刚点开的那个页面 */
function pick(path: string) {
  visible.value = false
  if (path !== route.path) {
    router.push(path)
  }
}

function focusSearch() {
  searchRef.value?.focus()
}
</script>

<style scoped>
.all-pages-dialog :deep(.el-dialog__body) {
  /* 面板再大也不许顶出视口：内容在内部滚，标题和关闭按钮始终可见 */
  max-height: calc(100vh - 200px);
  padding-top: 6px;
  overflow-y: auto;
}

/*
 * 搜索栏钉在滚动区顶部：下面有 14 个分组、两屏多内容，滚到一半还能直接换关键词。
 * 背景用卡片底色盖住下面滚过去的磁贴，避免文字叠在一起。
 */
.all-pages-toolbar {
  position: sticky;
  top: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  padding: 6px 0 10px;
  background: var(--card-bg);
}

.all-pages-search {
  flex: 0 0 auto;
  width: 300px;
}

.all-pages-view-switch {
  flex: 0 0 auto;
  margin-left: 4px;
}

.all-pages-hint {
  flex: 1;
  min-width: 0;
  color: var(--text-secondary);
  font-size: 12.5px;
  line-height: 1.55;
}

.all-pages-empty {
  padding: 32px 0;
  color: var(--text-secondary);
  text-align: center;
}

/* ================= 最近打开 ================= */

.all-pages-recents {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--border);
}

.all-pages-recents-label {
  margin-right: 2px;
  color: var(--text-faint);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.08em;
}

.all-pages-recent-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 29px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--card-bg);
  color: var(--nav-ink);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition:
    background 0.12s,
    border-color 0.12s,
    color 0.12s;
}

.all-pages-recent-chip:hover {
  border-color: var(--hover-line);
  background: var(--hover-bg);
  color: var(--accent);
}

.all-pages-recent-chip .el-icon {
  color: var(--text-faint);
  font-size: 13px;
}

.all-pages-recent-chip:hover .el-icon {
  color: var(--accent);
}

/* ================= 总览式：四列文字瀑布 ================= */

.all-pages-overview {
  columns: 4;
  column-gap: 24px;
}

.all-pages-overview-group {
  /* 瀑布流不能把一个分组劈到两列：组标题必须跟着它的页面走 */
  break-inside: avoid;
  margin: 0 0 18px;
  padding-top: 8px;
  border-top: 1px solid var(--border);
}

/* 组头在总览式里更紧凑：上边框已经分隔了分组，不再叠一条虚线 */
.all-pages-overview-group .all-pages-group-head {
  margin-bottom: 2px;
  padding: 2px 0 3px;
  border-bottom: 0;
}

.all-pages-overview-group .all-pages-group-icon {
  width: 20px;
  height: 20px;
  border-radius: 6px;
  font-size: 12px;
}

.all-pages-overview-group .all-pages-group-title {
  font-size: 12.5px;
}

.all-pages-overview-rows {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.all-pages-overview-row {
  position: relative;
  display: flex;
  min-width: 0;
  border-radius: 7px;
  transition:
    background 0.12s,
    color 0.12s;
}

.all-pages-overview-row:hover {
  background: var(--hover-bg);
}

.all-pages-overview-row.is-active {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-overview-main {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 7px;
  min-width: 0;
  height: 30px;
  /* 右侧留出星标位置，文字不压到星上 */
  padding: 0 26px 0 6px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  font-size: 12.8px;
  text-align: left;
  cursor: pointer;
}

.all-pages-overview-icon {
  flex: 0 0 auto;
  color: var(--tone);
  font-size: 14px;
  opacity: 0.78;
}

.all-pages-overview-row.is-active .all-pages-overview-icon,
.all-pages-overview-row:hover .all-pages-overview-icon {
  opacity: 1;
}

.all-pages-overview-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.all-pages-overview-star {
  position: absolute;
  top: 50%;
  right: 3px;
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-faint);
  opacity: 0.25;
  cursor: pointer;
  transform: translateY(-50%);
  transition:
    opacity 0.12s,
    color 0.12s,
    background 0.12s;
}

.all-pages-overview-star .el-icon {
  font-size: 12px;
}

.all-pages-overview-row:hover .all-pages-overview-star,
.all-pages-overview-star.is-on,
.all-pages-overview-star:focus-visible {
  opacity: 1;
}

.all-pages-overview-star:hover {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-overview-star.is-on {
  color: var(--accent);
}

@media (max-width: 900px) {
  .all-pages-overview {
    columns: 2;
  }

  /* 窄屏优先保证搜索和版式切换，提示文字让位 */
  .all-pages-hint {
    display: none;
  }

  .all-pages-search {
    flex: 1 1 auto;
    width: auto;
  }
}

@media (max-width: 560px) {
  .all-pages-overview {
    columns: 1;
  }
}

/* ================= 分组 + 磁贴 ================= */

.all-pages-group {
  margin-bottom: 12px;
}

.all-pages-group-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 5px;
  padding-bottom: 4px;
  border-bottom: 1px dashed var(--border);
}

/*
 * 组色只出现在这两处：圆角图标底 + 图标本身。背景用 color-mix 做半透明，
 * 夜档落在深色卡上仍然是一层同色相的薄底，不需要另存一套深色色值。
 */
.all-pages-group-icon,
.all-pages-tile-icon {
  display: grid;
  place-items: center;
  flex: 0 0 auto;
  background: color-mix(in srgb, var(--tone) 11%, transparent);
  color: var(--tone);
}

.all-pages-group-icon {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  font-size: 14px;
}

.all-pages-tile-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  font-size: 16px;
  transition: transform 0.12s;
}

.all-pages-group-title {
  color: var(--text-primary);
  font-size: 13.5px;
  font-weight: 600;
}

.all-pages-group-count {
  display: inline-grid;
  place-items: center;
  min-width: 20px;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--tint-bg);
  color: var(--text-secondary);
  font-size: 11px;
  font-weight: 600;
}

.all-pages-tiles {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(104px, 1fr));
  gap: 2px;
}

.all-pages-tile {
  position: relative;
  display: flex;
  min-width: 0;
}

.all-pages-tile-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-height: 64px;
  padding: 5px 6px;
  border: 1px solid transparent;
  border-radius: 11px;
  background: transparent;
  color: var(--nav-ink);
  font: inherit;
  text-align: center;
  cursor: pointer;
  transition:
    background 0.12s,
    border-color 0.12s,
    color 0.12s;
}

.all-pages-tile-main:hover {
  background: var(--hover-bg);
  border-color: var(--hover-line);
}

.all-pages-tile-main:hover .all-pages-tile-icon {
  transform: translateY(-1px);
}

.all-pages-tile.is-active .all-pages-tile-main {
  background: var(--tint-bg);
  border-color: var(--hover-line);
  color: var(--accent);
}

.all-pages-tile-name {
  max-width: 100%;
  padding: 0 2px;
  font-size: 12px;
  line-height: 1.25;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  word-break: break-word;
}

/*
 * 星标：平时半透明（不抢页名，但一眼知道这颗磁贴可以收藏）；悬停到磁贴上、
 * 或已收藏时常亮。不要默认完全隐藏——面板顶部的提示写着"点磁贴右上角星标"，
 * 星标却不出现，读起来像坏掉了。
 */
.all-pages-star {
  position: absolute;
  top: 3px;
  right: 3px;
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-faint);
  opacity: 0.35;
  cursor: pointer;
  transition:
    opacity 0.12s,
    color 0.12s,
    background 0.12s;
}

.all-pages-star .el-icon {
  font-size: 12px;
}

.all-pages-tile:hover .all-pages-star,
.all-pages-star.is-on,
.all-pages-star:focus-visible {
  opacity: 1;
}

.all-pages-star:hover {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-star.is-on {
  color: var(--accent);
}

/*
 * 夜档：深色卡上直接压浅色相图标底会发闷，把图标提亮一档；
 * 底色同步加浓一点，保证 36px 的图标底仍然看得出分组色。
 */
:global(html.dark) .all-pages-group-icon,
:global(html.dark) .all-pages-tile-icon {
  background: color-mix(in srgb, var(--tone) 18%, transparent);
}

:global(html.dark) .all-pages-group-icon .el-icon,
:global(html.dark) .all-pages-tile-icon .el-icon {
  filter: brightness(1.55) saturate(0.92);
}
</style>
