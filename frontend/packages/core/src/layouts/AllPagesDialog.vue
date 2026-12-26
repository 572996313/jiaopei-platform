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
        @keydown.up.prevent="moveFlat(-1)"
        @keydown.down.prevent="moveFlat(1)"
        @keydown.enter.prevent="openFlat"
      />
      <span class="all-pages-hint">{{ toolbarHint }}</span>
      <!-- 两种看法同一份数据：目录式按分组浏览一屏只放一组，应用式按图标磁贴浏览 -->
      <el-radio-group
        v-model="viewMode"
        size="small"
        class="all-pages-view-switch"
        aria-label="页面浏览方式"
      >
        <el-radio-button value="directory">目录式</el-radio-button>
        <el-radio-button value="app">应用式</el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="!groups.length" class="all-pages-empty">
      当前账号还没有任何可用页面的授权，请联系管理员分配角色。
    </div>
    <div v-else-if="searching && !flatResults.length" class="all-pages-empty">
      没有匹配「{{ keyword.trim() }}」的页面。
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
        目录式：左栏是固定的分组目录（组名一列竖着扫，只有一条扫描线），
        右侧只放选中组的页面——每屏信息量从"14 个组挤在 4 列"降到一组，
        这是旧四列瀑布被反馈"太密集、找的眼花"后的答案。参考 macOS 系统设置 /
        飞书管理后台 / Salesforce Setup 的"左目录 + 右内容"。「全部页面」保留
        看全貌的入口（均衡多列），搜索时右侧拍平成单列结果。
      -->
      <div v-if="viewMode === 'directory'" class="all-pages-dir">
        <aside class="all-pages-rail">
          <button
            type="button"
            class="all-pages-rail-item"
            :class="{ 'is-on': !searching && selectedKey === 'all' }"
            @click="selectedKey = 'all'"
          >
            <span class="all-pages-rail-icon is-all">
              <el-icon><Grid /></el-icon>
            </span>
            <span class="all-pages-rail-label">全部页面</span>
            <span class="all-pages-rail-count">{{ totalCount }}</span>
          </button>
          <button
            v-for="group in groups"
            :key="group.key"
            type="button"
            class="all-pages-rail-item"
            :class="{ 'is-on': !searching && selectedKey === group.key }"
            :style="{ '--tone': group.tone }"
            @click="selectedKey = group.key"
          >
            <span class="all-pages-rail-icon">
              <el-icon><component :is="group.icon || Grid" /></el-icon>
            </span>
            <span class="all-pages-rail-label">{{ group.label }}</span>
            <span class="all-pages-rail-count">{{ group.pages.length }}</span>
          </button>
        </aside>

        <div class="all-pages-dir-main">
          <!-- 搜索拍平：不再按四列瀑布过滤，单列结果 + 组名徽标，参考 Linear/Raycast 命令面板 -->
          <div v-if="searching" class="all-pages-flat">
            <div
              v-for="(page, index) in flatResults"
              :key="page.to"
              class="all-pages-flat-row"
              :class="{ 'is-pointed': flatIndex === index, 'is-active': isPageActive(page.to) }"
              :aria-current="isPageActive(page.to) ? 'page' : undefined"
              @click="pick(page.to)"
              @mousemove="flatIndex = index"
            >
              <button
                type="button"
                class="all-pages-flat-main"
                :title="page.label"
                @click.stop="pick(page.to)"
              >
                <el-icon class="all-pages-flat-icon">
                  <component :is="page.icon || Document" />
                </el-icon>
                <span class="all-pages-flat-name">{{ page.label }}</span>
              </button>
              <span class="all-pages-flat-group" :style="{ '--tone': toneOfPage(page) }">
                {{ page.groupLabel }}
              </span>
              <button
                type="button"
                class="all-pages-dir-star"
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

          <!-- 浏览态：右侧显示选中组的页面；「全部页面」时两列瀑布铺开 -->
          <div v-else class="all-pages-dir-blocks" :class="{ 'is-all': selectedKey === 'all' }">
            <section
              v-for="group in shownGroups"
              :key="group.key"
              class="all-pages-dir-group"
              :style="{ '--tone': group.tone }"
            >
              <div class="all-pages-group-head">
                <span class="all-pages-group-icon">
                  <el-icon><component :is="group.icon || Grid" /></el-icon>
                </span>
                <b class="all-pages-group-title">{{ group.label }}</b>
                <span class="all-pages-group-count">{{ group.pages.length }}</span>
              </div>
              <div class="all-pages-dir-rows">
                <div
                  v-for="page in group.pages"
                  :key="page.to"
                  class="all-pages-dir-row"
                  :class="{ 'is-active': isPageActive(page.to) }"
                >
                  <button
                    type="button"
                    class="all-pages-dir-link"
                    :title="page.label"
                    :aria-current="isPageActive(page.to) ? 'page' : undefined"
                    @click="pick(page.to)"
                  >
                    <el-icon class="all-pages-dir-icon">
                      <component :is="page.icon || Document" />
                    </el-icon>
                    <span class="all-pages-dir-name">{{ page.label }}</span>
                  </button>
                  <button
                    type="button"
                    class="all-pages-dir-star"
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
        </div>
      </div>

      <!--
        应用式 = 「桌面画板」：一块对齐网格的画板，图标按分组顺序预铺（组色成簇），
        用户拖到哪放到哪——吸附网格保证"随意摆也不乱"，放进占用格就交换（桌面语义，
        落点可预期）。摆位与隐藏清单记在浏览器（use-app-board）。隐藏只作用于画板，
        目录式/搜索/侧栏照常可达；搜索连隐藏页也能命中并就地恢复。参考
        Windows/macOS 桌面的网格吸附模型。
      -->
      <div v-else ref="boardWrapRef" class="all-pages-board-wrap">
        <div class="all-pages-board-tools">
          <el-button text size="small" @click="resetBoardLayout">恢复默认摆放</el-button>
          <span class="all-pages-board-tip"
            >按住图标拖到任意格，放进占用格会互换；悬停点 ×
            隐藏，底部抽屉可恢复。摆位只听你的，系统不会自动重排。</span
          >
        </div>
        <div
          ref="canvasRef"
          class="all-pages-board-canvas"
          :style="{ width: `${boardCanvasWidth}px`, height: `${boardCanvasHeight}px` }"
          @pointermove="onBoardPointerMove"
          @pointerup="onBoardPointerUp"
          @pointercancel="onBoardPointerCancel"
        >
          <button
            v-for="tile in boardTiles"
            :key="tile.page.to"
            type="button"
            class="all-pages-board-tile"
            :class="{
              'is-active': isPageActive(tile.page.to),
              'is-dim': searching && !matchesPageKeyword(tile.page, keyword),
            }"
            :style="{
              '--tone': toneOfPage(tile.page),
              transform: `translate(${tile.cell.col * BOARD_CELL_W}px, ${tile.cell.row * BOARD_CELL_H}px)`,
            }"
            :title="tile.page.label"
            :aria-current="isPageActive(tile.page.to) ? 'page' : undefined"
            @pointerdown="onBoardTilePointerDown($event, tile)"
            @keydown.enter.prevent="pick(tile.page.to)"
          >
            <span
              class="all-pages-board-hide"
              title="从画板隐藏（可恢复）"
              @pointerdown.stop
              @click.stop="hideTile(tile.page)"
              >×</span
            >
            <span class="all-pages-board-icon">
              <el-icon><component :is="tile.page.icon || Document" /></el-icon>
            </span>
            <span class="all-pages-board-name">{{ tile.page.label }}</span>
          </button>
          <div ref="dropHintRef" class="all-pages-board-drop" hidden></div>
          <div v-if="!boardTiles.length" class="all-pages-board-blank">
            画板上的图标都收进「已隐藏」了，从下面恢复。
          </div>
        </div>

        <!-- 搜索兜底：隐藏页也能命中，点一下就恢复（"搜不到就是没有"是大忌） -->
        <div
          v-if="hiddenHits.length"
          class="all-pages-hidden-block"
          :style="{ width: `${boardCanvasWidth}px` }"
        >
          <div class="all-pages-hidden-bar is-static">
            搜索命中 {{ hiddenHits.length }} 个已隐藏图标，点击恢复：
          </div>
          <div class="all-pages-hidden-list">
            <button
              v-for="page in hiddenHits"
              :key="page.to"
              type="button"
              class="all-pages-hidden-chip"
              :style="{ '--tone': toneOfPage(page) }"
              :title="`恢复「${page.label}」到画板`"
              @click="restoreTile(page)"
            >
              <span class="all-pages-hidden-chip-icon">
                <el-icon><component :is="page.icon || Document" /></el-icon>
              </span>
              <span>{{ page.label }}</span>
              <span class="all-pages-hidden-undo">↩</span>
            </button>
          </div>
        </div>

        <!-- 已隐藏抽屉：默认收起，点开逐个恢复；恢复时原格被占就落到第一个空格 -->
        <div
          v-if="boardHiddenPages.length"
          class="all-pages-hidden-block"
          :class="{ 'is-open': boardHiddenOpen }"
          :style="{ width: `${boardCanvasWidth}px` }"
        >
          <button
            type="button"
            class="all-pages-hidden-bar"
            @click="boardHiddenOpen = !boardHiddenOpen"
          >
            已隐藏 {{ boardHiddenPages.length }} 个图标（隐藏只作用于画板，目录式与搜索不受影响）
            <span class="all-pages-hidden-flex"></span>
            <el-icon class="all-pages-hidden-caret"><ArrowDown /></el-icon>
          </button>
          <div v-if="boardHiddenOpen" class="all-pages-hidden-list">
            <button
              v-for="page in boardHiddenPages"
              :key="page.to"
              type="button"
              class="all-pages-hidden-chip"
              :style="{ '--tone': toneOfPage(page) }"
              :title="`恢复「${page.label}」到画板`"
              @click="restoreTile(page)"
            >
              <span class="all-pages-hidden-chip-icon">
                <el-icon><component :is="page.icon || Document" /></el-icon>
              </span>
              <span>{{ page.label }}</span>
              <span class="all-pages-hidden-undo">↩</span>
            </button>
          </div>
        </div>
      </div>
    </template>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, Document, Grid, Search, Star, StarFilled } from '@element-plus/icons-vue'
import type { ElInput } from 'element-plus'
import {
  matchesPageKeyword,
  pathMatchesPrefix,
  useNavModel,
  type NavPageGroup,
  type SearchablePage,
} from '@cornerstone/core/composables/use-nav-model'
import { useFavoritePages } from '@cornerstone/core/composables/use-favorites'
import {
  resolveBoardLayout,
  useAppBoard,
  type BoardCell,
} from '@cornerstone/core/composables/use-app-board'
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
 * 版式有两种，同一份数据、同一套收藏逻辑：
 * - 目录式（默认）：左栏分组目录 + 右侧选中组的页面。曾经是"四列文字瀑布"，
 *   实际用下来反馈太密集、找的眼花——14 个组头散在 4 列里，眼睛要在列间来回跳。
 *   改成目录后组名只有一条竖向扫描线，每屏只放一组的页面；搜索时右侧拍平成
 *   单列结果（组名徽标 + ↑↓/回车），找已知页名的路径最短。参考 macOS 系统设置、
 *   飞书管理后台的"左目录 + 右内容"与 Linear/Raycast 命令面板的结果拍平。
 * - 应用式：一块「桌面」画板——图标按分组顺序预铺（组色成簇），拖到哪放到哪
 *   （吸附网格、占用格交换），不想要的图标可隐藏（只影响画板）；摆位与隐藏
 *   清单记在浏览器（use-app-board）。参考 Windows/macOS 桌面的网格吸附模型。
 * 切换结果记在浏览器。图标窄栏只放常用/收藏，这里是"看全貌"的地方。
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

/**
 * 版式偏好按浏览器记住；默认目录式。旧的 'overview'（四列瀑布）已退役，
 * 存过它的浏览器直接迁到目录式——那批用户正是反馈瀑布太密的人。
 */
const VIEW_MODE_STORAGE_KEY = 'cornerstone.all-pages.view-mode'
type ViewMode = 'directory' | 'app'

function initialViewMode(): ViewMode {
  try {
    const stored = localStorage.getItem(VIEW_MODE_STORAGE_KEY)
    if (stored === 'app') {
      return 'app'
    }
    return 'directory'
  } catch {
    return 'directory'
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
const { pageGroups, searchablePages, pageByPath } = useNavModel()
const { isFavorite, toggleFavorite } = useFavoritePages()

const keyword = ref('')
const viewMode = ref<ViewMode>(initialViewMode())
const searchRef = ref<InstanceType<typeof ElInput> | null>(null)

/** 目录式左栏当前选中的分组；'all' 是「全部页面」 */
const selectedKey = ref<string>('all')
/** 搜索拍平结果里的键盘焦点行（↑↓ 移动，回车打开） */
const flatIndex = ref(0)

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

/** 是否正在搜索：目录式右侧从"选中组"切到"拍平结果"的开关 */
const searching = computed(() => keyword.value.trim().length > 0)

watch(keyword, () => {
  // 关键词变了旧焦点行大概率指向另一页，回到第一条最不意外
  flatIndex.value = 0
})

/** 搜索拍平结果：保持菜单分组顺序（searchablePages 就是 pageGroups 顺序的摊平） */
const flatResults = computed<SearchablePage[]>(() => {
  const term = keyword.value.trim()
  if (!term) {
    return []
  }
  return searchablePages.value.filter((page) => matchesPageKeyword(page, term))
})

function moveFlat(delta: number) {
  const max = flatResults.value.length - 1
  if (max < 0) {
    return
  }
  flatIndex.value = Math.min(Math.max(flatIndex.value + delta, 0), max)
}

function openFlat() {
  const page = flatResults.value[flatIndex.value]
  if (page) {
    pick(page.to)
  }
}

/** 页面 → 所属组色（拍平结果右上角的组名徽标用）；SearchablePage 只带组名，按组名映射 */
const toneByGroupLabel = computed(() => new Map(groups.value.map((g) => [g.label, g.tone])))

function toneOfPage(page: SearchablePage): string {
  return toneByGroupLabel.value.get(page.groupLabel) ?? '#6b7280'
}

/** 目录式右侧要渲染的分组：单组只有一块，「全部页面」时整棵铺开 */
const shownGroups = computed<GroupWithTone[]>(() => {
  if (selectedKey.value === 'all') {
    return groups.value
  }
  const selected = groups.value.filter((group) => group.key === selectedKey.value)
  // 菜单刷新后选中的组可能已不存在（改名/被收回授权），回落到全部页面而不是空白
  return selected.length ? selected : groups.value
})

const totalCount = computed(() => groups.value.reduce((sum, group) => sum + group.pages.length, 0))

/*
 * ===================== 应用式：桌面画板 =====================
 *
 * 拖拽用 pointer 事件而不是 HTML5 DnD：后者拖起来只有一张幽灵影，
 * "图标跟手走 + 落点虚线格"的桌面手感必须用 pointer 自己画。
 * 拖动中的样式（跟手位移、落点格）直接改 DOM，不进响应式——
 * pointermove 一秒几十帧，没必要让 Vue 跟着重渲染。
 */
const BOARD_CELL_W = 112
const BOARD_CELL_H = 90
/** 画板内边距（网格线与图标共用这个原点，吸附才对得上） */
const BOARD_PADDING = 8
const BOARD_COLS_MIN = 2
const BOARD_COLS_MAX = 12

const {
  boardCells,
  boardHidden,
  placeBoardTiles,
  hideBoardTile,
  restoreBoardTile,
  resetBoardLayout,
} = useAppBoard()

const boardWrapRef = ref<HTMLElement | null>(null)
const canvasRef = ref<HTMLElement | null>(null)
const dropHintRef = ref<HTMLElement | null>(null)
const boardHiddenOpen = ref(false)
/** 面板宽度能放下的列数（画板列数的下限；摆位记录可以把它撑得更宽） */
const boardFitCols = ref(9)

/** 面板可拖宽/缩窄，能放下的列数跟着变——只影响画板宽度和新图标的追加打包，已有摆位永不重排 */
function syncBoardCols(width: number) {
  boardFitCols.value = Math.min(
    BOARD_COLS_MAX,
    Math.max(BOARD_COLS_MIN, Math.floor((width - BOARD_PADDING * 2) / BOARD_CELL_W))
  )
}

let boardResizeObserver: ResizeObserver | null = null
watch(boardWrapRef, (el, prevEl) => {
  if (prevEl && boardResizeObserver) {
    boardResizeObserver.unobserve(prevEl)
  }
  if (!el) {
    return
  }
  syncBoardCols(el.clientWidth)
  boardResizeObserver ??= new ResizeObserver((entries) => {
    syncBoardCols(entries[entries.length - 1]?.contentRect.width ?? 0)
  })
  boardResizeObserver.observe(el)
})
onBeforeUnmount(() => {
  boardResizeObserver?.disconnect()
  boardResizeObserver = null
})

/** 摆放顺序 = 菜单分组顺序（预铺时同组颜色成簇） */
const boardOrder = computed<SearchablePage[]>(() => groups.value.flatMap((group) => group.pages))

/**
 * 画板列数：面板宽度放得下的列数，与可见图标里最靠右的摆位取大——
 * 面板缩窄时已有摆位一格不动，画板加宽出横向滚动，拖宽后原样回来。
 */
const boardCanvasCols = computed(() => {
  let storedMaxCol = -1
  for (const page of boardOrder.value) {
    if (boardHidden.value.includes(page.to)) {
      continue
    }
    const cell = boardCells.value[page.to]
    if (cell && cell.col > storedMaxCol) {
      storedMaxCol = cell.col
    }
  }
  return Math.max(boardFitCols.value, storedMaxCol + 1)
})

/** 画板上的可见图标：隐藏的剔除；摆位只认存储，没有记录的（新页面等）由解析追加到末尾 */
const boardTiles = computed(() => {
  const visible = boardOrder.value.filter((page) => !boardHidden.value.includes(page.to))
  const resolved = resolveBoardLayout(
    visible.map((page) => page.to),
    boardCanvasCols.value,
    boardCells.value
  )
  return visible.map((page) => ({ page, cell: resolved.get(page.to)! }))
})

const boardRows = computed(() =>
  boardTiles.value.length ? Math.max(...boardTiles.value.map((tile) => tile.cell.row)) + 1 : 1
)
const boardCanvasWidth = computed(() => boardCanvasCols.value * BOARD_CELL_W + BOARD_PADDING * 2)
const boardCanvasHeight = computed(() => boardRows.value * BOARD_CELL_H + BOARD_PADDING * 2)

/** 已隐藏的页面：只按当前授权渲染，被收回授权的路径静默不出现 */
const boardHiddenPages = computed<SearchablePage[]>(() =>
  boardHidden.value
    .map((path) => pageByPath.value.get(path))
    .filter((page): page is SearchablePage => Boolean(page))
)

/** 搜索连隐藏页也能命中——面板里以"点击恢复"的条目出现 */
const hiddenHits = computed(() =>
  searching.value
    ? boardHiddenPages.value.filter((page) => matchesPageKeyword(page, keyword.value))
    : []
)

interface BoardDrag {
  path: string
  el: HTMLElement
  startX: number
  startY: number
  moved: boolean
  fromCell: BoardCell
}

let boardDrag: BoardDrag | null = null

function onBoardTilePointerDown(
  event: PointerEvent,
  tile: { page: SearchablePage; cell: BoardCell }
) {
  if (event.button !== 0) {
    return
  }
  event.preventDefault()
  boardDrag = {
    path: tile.page.to,
    el: event.currentTarget as HTMLElement,
    startX: event.clientX,
    startY: event.clientY,
    moved: false,
    fromCell: { ...tile.cell },
  }
  boardDrag.el.setPointerCapture(event.pointerId)
}

/** 屏幕坐标 → 画板格子：-1 是边框，-8 是内边距，与背景网格线同原点 */
function boardSnapCell(event: PointerEvent): BoardCell {
  const rect = canvasRef.value?.getBoundingClientRect()
  if (!rect) {
    return { col: 0, row: 0 }
  }
  return {
    col: Math.min(
      Math.max(Math.floor((event.clientX - rect.left - 1 - BOARD_PADDING) / BOARD_CELL_W), 0),
      boardCanvasCols.value - 1
    ),
    row: Math.min(
      Math.max(Math.floor((event.clientY - rect.top - 1 - BOARD_PADDING) / BOARD_CELL_H), 0),
      boardRows.value - 1
    ),
  }
}

function onBoardPointerMove(event: PointerEvent) {
  if (!boardDrag) {
    return
  }
  const dx = event.clientX - boardDrag.startX
  const dy = event.clientY - boardDrag.startY
  if (!boardDrag.moved) {
    if (Math.hypot(dx, dy) < 5) {
      return
    }
    boardDrag.moved = true
    boardDrag.el.classList.add('is-dragging')
  }
  const x = boardDrag.fromCell.col * BOARD_CELL_W + dx
  const y = boardDrag.fromCell.row * BOARD_CELL_H + dy
  boardDrag.el.style.transform = `translate(${x}px, ${y}px) scale(1.06)`
  const cell = boardSnapCell(event)
  const hint = dropHintRef.value
  if (hint) {
    hint.hidden = false
    hint.style.transform = `translate(${cell.col * BOARD_CELL_W}px, ${cell.row * BOARD_CELL_H}px)`
  }
}

function onBoardPointerUp(event: PointerEvent) {
  if (!boardDrag) {
    return
  }
  const drag = boardDrag
  boardDrag = null
  if (dropHintRef.value) {
    dropHintRef.value.hidden = true
  }
  // 没过拖动阈值 = 原地点击，打开页面（画板图标不绑 click，避免与拖拽双触发）
  if (!drag.moved) {
    pick(drag.path)
    return
  }
  drag.el.classList.remove('is-dragging')
  const target = boardSnapCell(event)
  // 无论落点是否变化都把内联 transform 抹平：落在原格时 Vue 不会重写 style，
  // 拖拽残留的 scale(1.06) 会一直挂在图标上
  drag.el.style.transform = `translate(${target.col * BOARD_CELL_W}px, ${target.row * BOARD_CELL_H}px)`
  if (target.col === drag.fromCell.col && target.row === drag.fromCell.row) {
    return
  }
  // 占用格交换：被占的可见图标换到拖动起点（隐藏图标的格子视为空格，可以直接落）
  const occupant = boardTiles.value.find(
    (tile) =>
      tile.page.to !== drag.path && tile.cell.col === target.col && tile.cell.row === target.row
  )
  // 整版快照落库：从第一次拖拽起每个图标都有自己的摆位记录，之后解析只认存储。
  // 不快照的话，没拖过的图标没有记录，下次解析会"补位重排"，整版跳来跳去。
  const updates: Array<{ path: string; cell: BoardCell }> = boardTiles.value.map((tile) => ({
    path: tile.page.to,
    cell:
      tile.page.to === drag.path
        ? target
        : occupant && tile.page.to === occupant.page.to
          ? drag.fromCell
          : tile.cell,
  }))
  placeBoardTiles(updates)
}

function onBoardPointerCancel() {
  if (!boardDrag) {
    return
  }
  const drag = boardDrag
  boardDrag = null
  if (dropHintRef.value) {
    dropHintRef.value.hidden = true
  }
  drag.el.classList.remove('is-dragging')
  drag.el.style.transform = `translate(${drag.fromCell.col * BOARD_CELL_W}px, ${drag.fromCell.row * BOARD_CELL_H}px)`
}

function hideTile(page: SearchablePage) {
  // 隐藏前先整版快照：留下的空格属于用户的布局，剩下的图标一格不动
  // （不快照的话，没摆位记录的图标会在下次解析时往前补位，整版跳动）
  placeBoardTiles(boardTiles.value.map((tile) => ({ path: tile.page.to, cell: tile.cell })))
  hideBoardTile(page.to)
}

function restoreTile(page: SearchablePage) {
  restoreBoardTile(page.to)
}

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

/** 顶部提示按版式切换：画板上没有星标（收藏在目录式里点），提示要说这一版式自己的话 */
const toolbarHint = computed(() =>
  viewMode.value === 'app'
    ? '应用式是可摆位的「桌面画板」，摆位与隐藏记在本机；搜索时 ↑↓ 选择、回车直接打开。'
    : '搜索时 ↑↓ 选择、回车直接打开；点页面右侧星标收进左侧导航，收藏的图标可上下拖动排序。'
)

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
/*
 * 注意：el-dialog 走 Teleport（append-to-body），弹窗根节点拿不到本组件的 data-v 作用域属性，
 * 所以要命中 .all-pages-dialog 本身与它的 .el-dialog__body 必须用 :global()，
 * 写成 `.all-pages-dialog :deep(...)` 编译出 `.all-pages-dialog[data-v-x] ...`，永远匹配不到。
 *
 * 面板吃满视口可用高度（全局 .el-dialog 已限 max-height: calc(100vh - 48px) + margin 24），
 * 头部/底部固定，主体占满剩余高度且自己不滚——滚动只交给左栏目录与右侧内容区各自承担。
 */
:global(.all-pages-dialog.el-dialog) {
  height: calc(100vh - 48px);
}

:global(.all-pages-dialog.el-dialog .el-dialog__body) {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding-top: 6px;
  overflow: hidden;
}

.all-pages-toolbar {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  padding-bottom: 10px;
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
  flex: 1;
  display: grid;
  place-items: center;
  color: var(--text-secondary);
  text-align: center;
}

/* ================= 最近打开 ================= */

.all-pages-recents {
  flex: 0 0 auto;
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

/* ================= 目录式：左目录 + 右内容 ================= */

.all-pages-dir {
  flex: 1;
  min-height: 0;
  display: flex;
}

.all-pages-rail {
  flex: 0 0 216px;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 2px 10px 8px 2px;
  border-right: 1px solid var(--border);
}

.all-pages-rail-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  height: 34px;
  padding: 0 8px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--nav-ink);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition:
    background 0.12s,
    color 0.12s;
}

.all-pages-rail-item:hover {
  background: var(--hover-bg);
}

.all-pages-rail-item.is-on {
  background: var(--tint-bg);
  color: var(--accent);
  font-weight: 600;
}

.all-pages-rail-icon {
  display: grid;
  place-items: center;
  flex: 0 0 auto;
  width: 22px;
  height: 22px;
  border-radius: 6px;
  font-size: 13px;
  background: color-mix(in srgb, var(--tone) 11%, transparent);
  color: var(--tone);
}

/* 「全部页面」不属于任何组色：中性底，选中态由行底色表达 */
.all-pages-rail-icon.is-all {
  background: var(--hover-bg);
  color: var(--text-secondary);
}

.all-pages-rail-item.is-on .all-pages-rail-icon {
  background: transparent;
}

.all-pages-rail-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.all-pages-rail-count {
  flex: 0 0 auto;
  color: var(--text-faint);
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
}

.all-pages-dir-main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 2px 4px 14px 20px;
}

.all-pages-dir-blocks.is-all {
  /*
   * 「全部页面」均衡多列排布：用 CSS 多列（整组不拆、列高自动配平），
   * 而不是"一行两个组、行高取较高者"的 row-major 网格——后者遇到 1 个页面的
   * 组挨着 5 个页面的组，矮组下方会空出一大片，整块内容被无谓拉长。
   * 列宽下限 240、最多 3 列：宽屏三列尽量一屏铺满，窄下来自动退两列。
   * 阅读顺序是列优先（左列自上而下，再接下一列），和纸质目录一致。
   */
  columns: 240px 3;
  column-gap: 28px;
}

.all-pages-dir-blocks.is-all .all-pages-dir-group {
  /* 组不被拆到两列，标题和它的页面永远在一起 */
  break-inside: avoid;
}

.all-pages-dir-group {
  margin: 0 0 20px;
}

.all-pages-dir-group .all-pages-group-head {
  margin-bottom: 6px;
}

.all-pages-dir-rows {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.all-pages-dir-row {
  position: relative;
  display: flex;
  min-width: 0;
  border-radius: 8px;
  transition:
    background 0.12s,
    color 0.12s;
}

.all-pages-dir-row:hover {
  background: var(--hover-bg);
}

.all-pages-dir-row.is-active {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-dir-link {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 8px;
  min-width: 0;
  height: 34px;
  /* 右侧留出星标位置，文字不压到星上 */
  padding: 0 30px 0 6px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  font-size: 13.2px;
  text-align: left;
  cursor: pointer;
}

.all-pages-dir-icon {
  flex: 0 0 auto;
  color: var(--tone);
  font-size: 15px;
  opacity: 0.78;
}

.all-pages-dir-row.is-active .all-pages-dir-icon,
.all-pages-dir-row:hover .all-pages-dir-icon {
  opacity: 1;
}

.all-pages-dir-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ================= 目录式：搜索拍平结果 ================= */

.all-pages-flat {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.all-pages-flat-row {
  position: relative;
  display: flex;
  align-items: center;
  min-width: 0;
  border-radius: 8px;
  transition:
    background 0.12s,
    color 0.12s;
}

.all-pages-flat-row.is-pointed {
  background: var(--hover-bg);
  box-shadow: inset 0 0 0 1px var(--hover-line);
}

.all-pages-flat-row.is-active {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-flat-main {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 8px;
  min-width: 0;
  height: 34px;
  padding: 0 6px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  font-size: 13.2px;
  text-align: left;
  cursor: pointer;
}

.all-pages-flat-icon {
  flex: 0 0 auto;
  color: var(--text-secondary);
  font-size: 15px;
  opacity: 0.8;
}

.all-pages-flat-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 组名徽标：拍平后页面脱离了组上下文，靠它回答"这是哪一组的那一页" */
.all-pages-flat-group {
  flex: 0 0 auto;
  max-width: 132px;
  /* 右侧让开绝对定位的星标，徽标不压到星上 */
  margin-right: 26px;
  padding: 2px 8px;
  border-radius: 999px;
  background: color-mix(in srgb, var(--tone) 10%, transparent);
  color: var(--tone);
  font-size: 11px;
  line-height: 1.4;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 星标（目录行/拍平行共用）：平时半透明，悬停或已收藏时常亮 */
.all-pages-dir-star {
  position: absolute;
  top: 50%;
  right: 4px;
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

.all-pages-dir-star .el-icon {
  font-size: 12px;
}

.all-pages-dir-row:hover .all-pages-dir-star,
.all-pages-flat-row:hover .all-pages-dir-star,
.all-pages-dir-star.is-on,
.all-pages-dir-star:focus-visible {
  opacity: 1;
}

.all-pages-dir-star:hover {
  background: var(--tint-bg);
  color: var(--accent);
}

.all-pages-dir-star.is-on {
  color: var(--accent);
}

@media (max-width: 900px) {
  /* 窄屏优先保证搜索和版式切换，提示文字让位 */
  .all-pages-hint {
    display: none;
  }

  .all-pages-search {
    flex: 1 1 auto;
    width: auto;
  }
}

@media (max-width: 760px) {
  /* 手机宽度放不下两栏：收起目录，内容独占整行 */
  .all-pages-rail {
    display: none;
  }

  .all-pages-dir-blocks.is-all {
    columns: 1;
  }
}

/* ================= 应用式：桌面画板 ================= */

.all-pages-board-wrap {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 0 2px 4px;
}

.all-pages-board-tools {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.all-pages-board-tip {
  min-width: 0;
  color: var(--text-faint);
  font-size: 12px;
}

/*
 * 画板：一块对齐网格的「桌面」。网格线用 1px 渐变画出来、随背景从内边距
 * （8px）起算，图标的 translate 坐标 = 格子坐标 × 格子尺寸——两者共享同一
 * 原点，拖拽落点的吸附才严格对得上。列数由脚本按面板宽度算好写在行内样式。
 */
.all-pages-board-canvas {
  position: relative;
  margin: 0 auto;
  padding: 8px;
  border: 1px solid var(--border);
  border-radius: 12px;
  background-color: var(--card-bg);
  background-image:
    linear-gradient(to right, var(--border) 1px, transparent 1px),
    linear-gradient(to bottom, var(--border) 1px, transparent 1px);
  background-size: 112px 90px;
  user-select: none;
  touch-action: none;
  overflow: hidden;
}

.all-pages-board-tile {
  position: absolute;
  top: 0;
  left: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 104px;
  height: 82px;
  border: 1px solid transparent;
  border-radius: 12px;
  background: transparent;
  color: var(--nav-ink);
  font: inherit;
  cursor: grab;
  transition: transform 0.18s ease;
  will-change: transform;
}

.all-pages-board-tile:hover {
  background: var(--hover-bg);
  border-color: var(--hover-line);
}

.all-pages-board-tile:focus-visible {
  border-color: var(--accent);
  outline: none;
}

.all-pages-board-tile.is-dragging {
  z-index: 5;
  transition: none;
  background: var(--card-bg);
  border-color: var(--hover-line);
  box-shadow: 0 10px 30px rgba(31, 35, 41, 0.18);
  cursor: grabbing;
}

/* 搜索不挪位置只变淡：摆位是空间记忆，过滤掉反而毁记忆 */
.all-pages-board-tile.is-dim {
  opacity: 0.14;
}

.all-pages-board-icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  font-size: 18px;
  background: color-mix(in srgb, var(--tone) 11%, transparent);
  color: var(--tone);
}

.all-pages-board-name {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  max-width: 100%;
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.3;
  text-align: center;
}

.all-pages-board-tile.is-active .all-pages-board-name {
  color: var(--accent);
  font-weight: 600;
}

/* 图标右上角的 × 隐藏钮：悬停才出现，点击收进底部「已隐藏」抽屉 */
.all-pages-board-hide {
  position: absolute;
  top: 3px;
  right: 3px;
  display: grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 6px;
  background: var(--hover-bg);
  color: var(--text-faint);
  font-size: 13px;
  line-height: 1;
  opacity: 0;
  transition: opacity 0.12s;
}

.all-pages-board-tile:hover .all-pages-board-hide {
  opacity: 1;
}

.all-pages-board-hide:hover {
  background: var(--el-color-danger-light-9, var(--hover-bg));
  color: var(--el-color-danger, #be123c);
}

/* 拖拽时的落点虚线格：直接改 transform 定位，不走响应式（拖动一秒几十帧） */
.all-pages-board-drop {
  position: absolute;
  top: 0;
  left: 0;
  width: 104px;
  height: 82px;
  border: 1.5px dashed var(--accent);
  border-radius: 12px;
  background: color-mix(in srgb, var(--accent) 7%, transparent);
  pointer-events: none;
}

.all-pages-board-blank {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  color: var(--text-faint);
  font-size: 13px;
}

/* ================= 应用式：已隐藏抽屉 ================= */

.all-pages-hidden-block {
  margin: 12px auto 0;
}

.all-pages-hidden-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 7px 14px;
  border: 1px dashed var(--border);
  border-radius: 10px;
  background: var(--hover-bg);
  color: var(--text-secondary);
  font: inherit;
  font-size: 12.5px;
  text-align: left;
}

button.all-pages-hidden-bar {
  cursor: pointer;
}

button.all-pages-hidden-bar:hover {
  color: var(--text-primary);
}

.all-pages-hidden-flex {
  flex: 1;
}

.all-pages-hidden-caret {
  color: var(--text-faint);
  transition: transform 0.15s;
}

.all-pages-hidden-block.is-open .all-pages-hidden-caret {
  transform: rotate(180deg);
}

.all-pages-hidden-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 2px 2px;
}

.all-pages-hidden-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px 5px 6px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--card-bg);
  color: var(--nav-ink);
  font: inherit;
  font-size: 12.5px;
  cursor: pointer;
  transition:
    border-color 0.12s,
    color 0.12s;
}

.all-pages-hidden-chip:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.all-pages-hidden-chip-icon {
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border-radius: 6px;
  font-size: 12px;
  background: color-mix(in srgb, var(--tone) 11%, transparent);
  color: var(--tone);
}

.all-pages-hidden-undo {
  color: var(--text-faint);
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
.all-pages-group-icon {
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

/*
 * 夜档：深色卡上直接压浅色相图标底会发闷，把图标提亮一档；
 * 底色同步加浓一点，保证小尺寸的图标底仍然看得出分组色。
 */
:global(html.dark) .all-pages-group-icon,
:global(html.dark) .all-pages-board-icon,
:global(html.dark) .all-pages-hidden-chip-icon,
:global(html.dark) .all-pages-rail-icon,
:global(html.dark) .all-pages-flat-group {
  background: color-mix(in srgb, var(--tone) 18%, transparent);
}

:global(html.dark) .all-pages-group-icon .el-icon,
:global(html.dark) .all-pages-board-icon .el-icon,
:global(html.dark) .all-pages-hidden-chip-icon .el-icon,
:global(html.dark) .all-pages-rail-icon .el-icon {
  filter: brightness(1.55) saturate(0.92);
}
</style>
