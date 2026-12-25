import { computed, ref } from 'vue'

/**
 * 「全部功能 · 应用式」桌面画板的摆位与隐藏清单（本机浏览器）。
 *
 * 应用式是一块「桌面」画板：图标按分组顺序预铺，用户拖到哪放到哪，
 * 不想要的图标可从画板隐藏。隐藏**只作用于画板**——目录式、搜索、侧栏
 * 照常可达；搜索连隐藏页也能命中（由面板渲染成"点击恢复"的条目）。
 *
 * 与 `use-favorites` 同一个道理：**只存路径**，名称/图标渲染时从菜单树
 * 实时取——后台改名不影响摆位，页面被收回授权后自然不再出现（记录留着，
 * 重新授权后原位还在）。
 *
 * 存的是逻辑格坐标（col/row）。**摆位神圣，系统永不重排**：存了的格子
 * 原样渲染，面板缩窄时画板只会加宽出横向滚动，绝不把图标"挤回去"；
 * 没有摆位记录的图标（首次使用、新增页面、原格被占的恢复图标）一律
 * **追加到最后一个已占格之后**，用户的布局连同留出的空格原样保留。
 * 想推倒重来就点面板里的「恢复默认摆放」。
 */

/** 画板一个格子坐标：col 从 0 起、row 从 0 起，渲染时乘格子尺寸得像素位置 */
export interface BoardCell {
  col: number
  row: number
}

const STORAGE_KEY = 'cornerstone.all-pages.board'

interface StoredBoard {
  v: 1
  /** 路径 → 摆位。隐藏的图标也留着记录，恢复时好回原格 */
  cells: Record<string, BoardCell>
  /** 被隐藏（不摆上画板）的页面路径 */
  hidden: string[]
}

/** 摆位解析的行数上限：防脏数据把扫描拖死，真实页面量远到不了 */
const MAX_BOARD_ROW = 199

function readStoredBoard(): StoredBoard {
  const empty: StoredBoard = { v: 1, cells: {}, hidden: [] }
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) {
      return empty
    }
    const parsed = JSON.parse(raw) as Partial<StoredBoard>
    if (!parsed || parsed.v !== 1 || typeof parsed.cells !== 'object' || parsed.cells === null) {
      return empty
    }
    const cells: Record<string, BoardCell> = {}
    for (const [path, cell] of Object.entries(parsed.cells)) {
      if (
        path.startsWith('/') &&
        cell &&
        Number.isInteger(cell.col) &&
        Number.isInteger(cell.row) &&
        cell.col >= 0 &&
        cell.row >= 0
      ) {
        cells[path] = { col: cell.col, row: cell.row }
      }
    }
    const hidden = Array.isArray(parsed.hidden)
      ? parsed.hidden.filter(
          (path): path is string => typeof path === 'string' && path.startsWith('/')
        )
      : []
    return { v: 1, cells, hidden }
  } catch {
    return empty
  }
}

const boardState = ref<StoredBoard>(readStoredBoard())

function persistBoard() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(boardState.value))
  } catch {
    // 隐私模式/存储被禁用时摆位只在当前会话内有效
  }
}

// 多标签页同步：另一个窗口挪了图标，这边跟着变（storage 事件只在其它窗口触发）
if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (event.key === STORAGE_KEY) {
      boardState.value = readStoredBoard()
    }
  })
}

/**
 * 摆位解析：**只认存储，绝不重排**。
 *
 * 第一遍把存过摆位的图标原样放回（撞格的记录丢弃——多标签页互踩的兜底）；
 * 第二遍把没有落位的图标（首次使用、新增页面、原格被占的恢复图标）按菜单
 * 顺序**追加到最后一个已占格之后**——绝不填进用户留出的空格，已有图标
 * 一个都不会动。隐藏的页面由调用方从 `paths` 里剔除，它们不占格。
 */
export function resolveBoardLayout(
  paths: string[],
  cols: number,
  cells: Record<string, BoardCell>
): Map<string, BoardCell> {
  const taken = new Set<string>()
  const result = new Map<string, BoardCell>()
  let maxIndex = -1
  for (const path of paths) {
    const cell = cells[path]
    if (!cell || cell.col < 0 || cell.row < 0 || cell.row > MAX_BOARD_ROW) {
      continue
    }
    const key = `${cell.col},${cell.row}`
    if (taken.has(key)) {
      continue
    }
    taken.add(key)
    result.set(path, cell)
    maxIndex = Math.max(maxIndex, cell.row * cols + cell.col)
  }
  for (const path of paths) {
    if (result.has(path)) {
      continue
    }
    maxIndex += 1
    const cell: BoardCell = { col: maxIndex % cols, row: Math.floor(maxIndex / cols) }
    if (cell.row > MAX_BOARD_ROW) {
      break
    }
    taken.add(`${cell.col},${cell.row}`)
    result.set(path, cell)
  }
  return result
}

export function useAppBoard() {
  /** 批量落位（拖拽交换 = 拖动方进目标格 + 被占方回起点的两条更新），写完即持久化 */
  function placeBoardTiles(updates: Array<{ path: string; cell: BoardCell }>) {
    for (const { path, cell } of updates) {
      if (
        !path.startsWith('/') ||
        !Number.isInteger(cell.col) ||
        !Number.isInteger(cell.row) ||
        cell.col < 0 ||
        cell.row < 0
      ) {
        continue
      }
      boardState.value.cells[path] = { col: cell.col, row: cell.row }
    }
    persistBoard()
  }

  /** 隐藏只把页面从画板摘掉：摆位记录保留，恢复时好回原格 */
  function hideBoardTile(path: string) {
    if (!boardState.value.hidden.includes(path)) {
      boardState.value.hidden.push(path)
      persistBoard()
    }
  }

  function restoreBoardTile(path: string) {
    const index = boardState.value.hidden.indexOf(path)
    if (index >= 0) {
      boardState.value.hidden.splice(index, 1)
      persistBoard()
    }
  }

  /** 恢复默认摆放 = 出厂状态：摆位与隐藏清单全部还原（按分组顺序重新预铺） */
  function resetBoardLayout() {
    boardState.value = { v: 1, cells: {}, hidden: [] }
    persistBoard()
  }

  return {
    boardCells: computed(() => boardState.value.cells),
    boardHidden: computed(() => boardState.value.hidden),
    placeBoardTiles,
    hideBoardTile,
    restoreBoardTile,
    resetBoardLayout,
  }
}
