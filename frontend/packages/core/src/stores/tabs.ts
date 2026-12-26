import { defineStore } from 'pinia'

/**
 * 后台多页签：一次会话内打开过的页面各占一个页签，切换时不丢现场（表单草稿、
 * 已加载的数据、滚动位置），刷新靠页签右键菜单，不做自动重拉。
 */

/** 一个访问过的页面：页签与「最近查看」共用这份形状（也是本机持久化的形状） */
export interface VisitedPage {
  /** 页面路径，页签与历史记录的唯一标识 */
  path: string
  /** 最近一次的完整地址（含查询参数），点回去能复原现场 */
  fullPath: string
  /** 标题，菜单树未就绪时的兜底显示 */
  label: string
}

/** 一个页签对应一个路径（查询参数只记最新一次，同一路径不会开出两个页签） */
export interface PageTab extends VisitedPage {
  /** keep-alive 组件 key 的后缀：加号即强制重挂，用于刷新与"关掉后重开要是新页面" */
  seq: number
}

const TABS_STORAGE_KEY = 'cornerstone-open-tabs'
const HISTORY_STORAGE_KEY = 'cornerstone-visited-pages'

/** 右键菜单的关闭范围（相对被右键的那个页签） */
export type TabCloseMode = 'single' | 'others' | 'left' | 'right'

/**
 * 「最近查看」条数上限。再多就不是"最近"了，翻找的成本比省下的点击更高，
 * 而且这份列表的用处很具体：找回被页签上限淘汰掉、或自己关掉的那几页。
 */
export const MAX_VISITED_PAGES = 20

/**
 * keep-alive 缓存条目上限的余量。页签不设数量上限（用户想开多少开多少），
 * 缓存上限跟着打开的页签数走：打开的页签都要能命中缓存、切回来草稿还在；
 * 余量留给刚关掉/刷新的失活实例，超出后由 LRU 挤出。
 * 不用 include 按组件名收口（页签记的是路径，拿不到懒加载组件的 name）。
 */
const CACHED_PAGE_BUFFER = 2

/** keep-alive 缓存上限：打开的页签数 + 少量余量（页签本身不再淘汰） */
export function cachedPageLimit(openTabs: number): number {
  return Math.max(1, openTabs) + CACHED_PAGE_BUFFER
}

function readStoredPages(key: string, limit?: number): VisitedPage[] {
  if (typeof window === 'undefined') {
    return []
  }
  try {
    const stored = JSON.parse(window.localStorage.getItem(key) || '[]')
    if (!Array.isArray(stored)) {
      return []
    }
    return stored
      .filter(
        (item): item is VisitedPage =>
          !!item &&
          typeof item.path === 'string' &&
          item.path.startsWith('/') &&
          typeof item.fullPath === 'string' &&
          typeof item.label === 'string'
      )
      .slice(0, limit ?? undefined)
  } catch {
    return []
  }
}

function writePages(key: string, pages: VisitedPage[]) {
  if (typeof window === 'undefined') {
    return
  }
  window.localStorage.setItem(
    key,
    JSON.stringify(pages.map(({ path, fullPath, label }) => ({ path, fullPath, label })))
  )
}

/**
 * 关闭页签前的守卫，按路径登记（如未保存的编辑页签）。不放进 state：
 * 守卫是函数、不属于可序列化的浏览现场。组件挂载时登记、真正卸载时按引用注销，
 * 页签被关掉后实例还留在 keep-alive 缓存里，同路径重开时新实例会覆盖旧守卫。
 */
type CloseGuard = () => boolean | Promise<boolean>
const closeGuards = new Map<string, CloseGuard>()

/** 恢复时按路径去重，seq 从 0 起算（刷新缓存本来就随页面重载清空） */
const restoredTabs: PageTab[] = []
for (const item of readStoredPages(TABS_STORAGE_KEY)) {
  if (!restoredTabs.some((tab) => tab.path === item.path)) {
    restoredTabs.push({ ...item, seq: 0 })
  }
}

const restoredHistory = readStoredPages(HISTORY_STORAGE_KEY, MAX_VISITED_PAGES)

export const useTabsStore = defineStore('tabs', {
  state: () => ({
    tabs: restoredTabs,
    /** 最近查看的页面，新的在前；不等于页签列表——页签关掉了这里还留着 */
    history: restoredHistory,
    activePath: '' as string,
    /** 每个路径用过的最大 seq，关掉重开要拿到新号，避免命中上次遗留的缓存实例 */
    seqSeed: {} as Record<string, number>,
    /**
     * 固定页签的路径（壳工程经 registerHomePage 登记，底座不写死 /dashboard）。
     * 固定在页签栏最前：没有关闭按钮、右键菜单与批量关闭关不掉、上限淘汰不碰、拖拽不参与排序。
     */
    pinedPaths: [] as string[],
  }),

  getters: {
    /** 只剩一个页签时不提供关闭，否则内容区会空着（底座不知道首页路径） */
    closable(): boolean {
      return this.tabs.length > 1
    },
  },

  actions: {
    /**
     * 登记固定页签路径，并把已在栏内的固定页签按登记顺序排到最前。
     * 由外壳在装配清单登记完首页后调用；重复调用结果不变。
     */
    setPinedPaths(paths: string[]) {
      const normalized: string[] = []
      for (const path of paths) {
        if (path && path.startsWith('/') && !normalized.includes(path)) {
          normalized.push(path)
        }
      }
      this.pinedPaths = normalized
      this.arrangePined()
    },

    /** 某页签是否固定页签（固定页签不提供关闭，也不参与拖拽排序） */
    isPined(path: string): boolean {
      return this.pinedPaths.includes(path)
    },

    /** 把固定页签按登记顺序排到最前，其它页签保持原有相对顺序 */
    arrangePined() {
      const pined: PageTab[] = []
      for (const path of this.pinedPaths) {
        const tab = this.tabs.find((item) => item.path === path)
        if (tab) {
          pined.push(tab)
        }
      }
      const rests = this.tabs.filter((item) => !this.pinedPaths.includes(item.path))
      this.tabs = [...pined, ...rests]
    },

    /**
     * 补齐固定页签：即使还没访问过，固定页签也要出现在页签栏里。
     * 已存在就更新地址与标题（菜单树晚到也能改标题），不抢 activePath。
     */
    ensurePined(pages: VisitedPage[]) {
      let changed = false
      for (const page of pages) {
        if (!this.pinedPaths.includes(page.path)) {
          continue
        }
        const existing = this.tabs.find((item) => item.path === page.path)
        if (existing) {
          existing.fullPath = page.fullPath
          if (page.label) {
            existing.label = page.label
          }
          changed = true
        } else {
          const seq = (this.seqSeed[page.path] ?? -1) + 1
          this.seqSeed[page.path] = seq
          this.tabs.push({ ...page, seq })
          changed = true
        }
      }
      if (changed) {
        this.arrangePined()
      }
    },

    /** 路由落定后登记页签：已存在就更新地址与标题，不存在则新开（不设数量上限、不淘汰） */
    open(tab: VisitedPage) {
      const existing = this.tabs.find((item) => item.path === tab.path)
      if (existing) {
        existing.fullPath = tab.fullPath
        if (tab.label) {
          existing.label = tab.label
        }
      } else {
        const seq = (this.seqSeed[tab.path] ?? -1) + 1
        this.seqSeed[tab.path] = seq
        this.tabs.push({ ...tab, seq })
      }
      this.activePath = tab.path
    },

    /**
     * 页面按数据改写页签标题（如列表配置编辑页签带上资源名）。
     * 标题由页面自己负责的路由（meta.ownTitle）在菜单树变化时不会被 titleOfPath 覆盖。
     */
    setLabel(path: string, label: string) {
      const tab = this.tabs.find((item) => item.path === path)
      if (tab && label && tab.label !== label) {
        tab.label = label
      }
    },

    /** 登记/注销关闭前守卫：关闭或刷新该页签前先问它，返回 false 就中止 */
    registerCloseGuard(path: string, guard: CloseGuard) {
      closeGuards.set(path, guard)
    },

    unregisterCloseGuard(path: string, guard: CloseGuard) {
      // 只注销自己登记的那一个：同路径旧实例的卸载不能把新实例的守卫带走
      if (closeGuards.get(path) === guard) {
        closeGuards.delete(path)
      }
    },

    /** 问某页签的关闭前守卫；没登记过视为放行 */
    async confirmClose(path: string): Promise<boolean> {
      const guard = closeGuards.get(path)
      if (!guard) {
        return true
      }
      try {
        return await guard()
      } catch {
        return false
      }
    },

    /** 当前页在 keep-alive 里的缓存 key；页签还没登记时按 seq 0 算，保证首屏不闪 */
    cacheKey(path: string): string {
      const tab = this.tabs.find((item) => item.path === path)
      return `${path}#${tab ? tab.seq : 0}`
    },

    /** 页签内刷新：换 key 让 keep-alive 认不出旧实例，等于重挂一个干净页面 */
    refresh(path: string) {
      const tab = this.tabs.find((item) => item.path === path)
      if (!tab) {
        return
      }
      tab.seq += 1
      this.seqSeed[tab.path] = tab.seq
    },

    /** 全部页签换号：切换机构后用，失活页签的 watch 不会补跑，只能靠重挂拿新数据 */
    refreshAll() {
      for (const tab of this.tabs) {
        this.refresh(tab.path)
      }
    },

    /**
     * 按关闭范围算出真正会被关掉的页签路径（固定页签不会被任何关闭方式带走）。
     * 关闭前守卫要逐条问这些页签，所以先算出来、再由 closeGroup 真正执行。
     */
    closingPaths(mode: TabCloseMode, path: string): string[] {
      const index = this.tabs.findIndex((item) => item.path === path)
      if (index < 0) {
        return []
      }
      let closing: string[]
      switch (mode) {
        case 'single':
          closing = [path]
          break
        case 'others':
          closing = this.tabs.filter((item) => item.path !== path).map((item) => item.path)
          break
        case 'left':
          closing = this.tabs.slice(0, index).map((item) => item.path)
          break
        default:
          closing = this.tabs.slice(index + 1).map((item) => item.path)
          break
      }
      return closing.filter((item) => !this.pinedPaths.includes(item))
    },

    /**
     * 当前页会被这次关闭带走时，关完之后应该落到的幸存页签地址（与 closeGroup 的选法一致）。
     * 调用方先导航过去、导航成功后再删页签，守卫拦下来时页签与当前页都不动。
     */
    fallbackAfterClose(mode: TabCloseMode, path: string): string | null {
      const closed = new Set(this.closingPaths(mode, path))
      const survivors = this.tabs.filter((item) => !closed.has(item.path))
      if (!survivors.length) {
        return null
      }
      const activeIndex = this.tabs.findIndex((item) => item.path === this.activePath)
      const next = survivors[Math.min(activeIndex, survivors.length - 1)]
      return next ? next.fullPath : null
    },

    /**
     * 关闭页签：页签上的 × 与右键菜单的"关闭其他/左侧/右侧"都走这里。
     * 返回需要跳转的地址——只有当前页被关掉时才给（按索引就近取幸存页签，
     * 关掉一整侧时通常会落到被右键的那个页签），否则返回 null。
     * 不提供"关闭全部"：底座不知道首页在哪，关空了内容区就没东西了。
     */
    closeGroup(mode: TabCloseMode, path: string): string | null {
      const closed = new Set(this.closingPaths(mode, path))
      if (!closed.size) {
        return null
      }
      const activeIndex = this.tabs.findIndex((item) => item.path === this.activePath)
      this.tabs = this.tabs.filter((item) => !closed.has(item.path))
      if (!closed.has(this.activePath)) {
        return null
      }
      const next = this.tabs[Math.min(activeIndex, this.tabs.length - 1)]
      if (!next) {
        this.activePath = ''
        return null
      }
      this.activePath = next.path
      return next.fullPath
    },

    /** 拖拽排序：把 from 位置的页签搬到 to 位置；固定页签不参与排序，只能落在固定区之后 */
    move(from: number, to: number) {
      if (from === to || from < 0 || to < 0 || from >= this.tabs.length) {
        return
      }
      const pinedCount = this.tabs.filter((item) => this.pinedPaths.includes(item.path)).length
      if (from < pinedCount) {
        return
      }
      const [tab] = this.tabs.splice(from, 1)
      const target = Math.max(pinedCount, Math.min(to, this.tabs.length))
      this.tabs.splice(target, 0, tab)
    },

    /**
     * 记下最近查看的页面：同一路径只留最新一次并提到最前（按访问时间排，不是访问堆栈）。
     * 页签上限会淘汰、也会被自己关掉，这份记录就是"回得去刚才那几页"的那条线。
     */
    rememberVisit(page: VisitedPage) {
      const rest = this.history.filter((item) => item.path !== page.path)
      this.history = [page, ...rest].slice(0, MAX_VISITED_PAGES)
      writePages(HISTORY_STORAGE_KEY, this.history)
    },

    /** 菜单树晚到时补标题（历史记录可能是没标题时存下的） */
    renameVisits(labelOf: (path: string) => string | null) {
      let changed = false
      for (const item of this.history) {
        const label = labelOf(item.path)
        if (label && label !== item.label) {
          item.label = label
          changed = true
        }
      }
      if (changed) {
        writePages(HISTORY_STORAGE_KEY, this.history)
      }
    },

    /** 剪掉进不去的历史记录：恢复出来的条目可能指向已卸载的模块 */
    pruneHistory(isReachable: (path: string) => boolean) {
      const kept = this.history.filter((item) => isReachable(item.path))
      if (kept.length !== this.history.length) {
        this.history = kept
        writePages(HISTORY_STORAGE_KEY, this.history)
      }
    },

    /** 退出登录：页签和历史同属上一个账号的浏览现场，一起清掉 */
    clear() {
      this.tabs = []
      this.history = []
      this.activePath = ''
      this.seqSeed = {}
      closeGuards.clear()
      // pinedPaths 属于构建期登记、不属于上一个账号的浏览现场，保留到下个账号登录后照样固定
      writePages(HISTORY_STORAGE_KEY, this.history)
    },

    persist() {
      writePages(TABS_STORAGE_KEY, this.tabs)
    },
  },
})
