<template>
  <section class="education-page workbench-page">
    <div class="table-toolbar">
      <el-button :icon="Refresh" circle :loading="boardLoading" @click="refreshBoard" />
      <el-select
        v-if="workbenches.length > 1"
        :model-value="activeCode"
        class="workbench-switcher"
        placeholder="切换工作台"
        @change="switchWorkbench($event as string)"
      >
        <el-option
          v-for="item in workbenches"
          :key="item.workbenchCode"
          :label="item.workbenchName"
          :value="item.workbenchCode"
        />
      </el-select>

      <template v-if="!layoutEditing">
        <el-button v-if="workbench" @click="startLayoutEditing">调整布局</el-button>
      </template>
      <template v-else>
        <el-button type="primary" :loading="layoutSaving" @click="saveLayout">保存布局</el-button>
        <el-button @click="resetLayoutEditing">恢复默认</el-button>
        <el-button @click="cancelLayoutEditing">取消</el-button>
      </template>

      <el-tag effect="plain" size="small" class="workbench-date-tag">{{ todayLabel }}</el-tag>
      <div class="education-context-text">
        <template v-if="layoutEditing">
          拖动卡片或用「上移/下移」排序；可改单列/双列/三列/整行宽度与卡片高度，点「隐藏」收起不常用的卡片，改完记得保存。
        </template>
        <template v-else>{{ workbench?.description || contextTip }}</template>
      </div>
    </div>

    <article v-if="boardError" class="panel-card">
      <el-alert :title="boardError" type="error" show-icon :closable="false" />
    </article>

    <article v-if="!boardLoading && !workbench" class="panel-card">
      <div class="education-empty">
        当前账号还没有可用的工作台。请联系管理员在「低代码配置 → 工作台配置」里为角色绑定工作台。
      </div>
    </article>

    <div v-else class="dashboard-grid workbench-grid">
      <article
        v-for="(card, index) in visbleCards"
        :key="card.cardKey"
        class="panel-card workbench-card"
        :class="[
          {
            'panel-card-wide': effectiveSpanOf(card) === '2',
            'panel-card-span3': effectiveSpanOf(card) === '3',
            'panel-card-full': effectiveSpanOf(card) === 'full',
            'workbench-card-stat': card.cardType === 'stat',
            'is-editing': layoutEditing,
            'is-dragging': draggingKey === card.cardKey,
            'is-drop-before': dropKey === card.cardKey,
          },
          cardSizeClassOf(effectiveSizeOf(card)),
        ]"
        :draggable="layoutEditing ? 'true' : 'false'"
        v-loading="!!cardStateOf(card.cardKey).loading"
        @dragstart="onCardDragStart(card.cardKey, $event)"
        @dragover.prevent="onCardDragOver(card.cardKey)"
        @drop.prevent="onCardDrop(card.cardKey)"
        @dragend="onCardDragEnd"
      >
        <div class="workbench-section-head">
          <div>
            <div class="panel-title">
              {{ card.cardName }}
              <span v-if="layoutEditing" class="workbench-card-meta"
                >{{ card.cardKey }} · {{ card.cardType }}</span
              >
            </div>
            <div v-if="cardHintOf(card)" class="education-context-text">
              {{ cardHintOf(card) }}
            </div>
          </div>
          <div class="workbench-card-actions">
            <template v-if="layoutEditing">
              <el-select
                class="workbench-span-select"
                size="small"
                title="卡片宽度"
                :model-value="effectiveSpanOf(card)"
                @update:model-value="(value: string) => setCardSpanEditing(card.cardKey, value)"
              >
                <el-option label="单列" value="1" />
                <el-option label="双列" value="2" />
                <el-option label="三列" value="3" />
                <el-option label="整行" value="full" />
              </el-select>
              <el-select
                class="workbench-size-select"
                size="small"
                title="卡片高度"
                :model-value="effectiveSizeOf(card)"
                @update:model-value="(value: string) => setCardSizeEditing(card.cardKey, value)"
              >
                <el-option
                  v-for="option in cardSizeOptions"
                  :key="option.value"
                  :label="option.label"
                  :value="option.value"
                />
              </el-select>
              <el-button
                text
                type="primary"
                :disabled="index === 0"
                title="上移"
                @click="moveCardEditing(card.cardKey, -1)"
                >上移</el-button
              >
              <el-button
                text
                type="primary"
                :disabled="index >= visbleCards.length - 1"
                title="下移"
                @click="moveCardEditing(card.cardKey, 1)"
                >下移</el-button
              >
              <el-button
                text
                type="danger"
                title="隐藏这张卡片"
                @click="hideCardEditing(card.cardKey)"
                >隐藏</el-button
              >
            </template>
            <el-button
              v-else-if="entryOf(card).to"
              link
              type="primary"
              @click="goCardEntry(card)"
              >{{ entryOf(card).label || '查看' }}</el-button
            >
          </div>
        </div>

        <div v-if="cardStateOf(card.cardKey).error" class="education-empty">
          {{ cardStateOf(card.cardKey).error }}
        </div>
        <div v-else-if="cardTypeComponentOf(card)" class="workbench-card-body">
          <component
            :is="cardTypeComponentOf(card)"
            :data="cardStateOf(card.cardKey).data"
            :config="cardConfigs[card.cardKey]"
            :entry="entryOf(card)"
          />
        </div>
        <div v-else class="education-empty">未登记的卡片类型：{{ card.cardType }}</div>
      </article>
    </div>

    <div v-if="layoutEditing && hiddenCards.length" class="panel-card workbench-hidden-panel">
      <div class="panel-title">已隐藏的卡片</div>
      <div class="workbench-hidden-list">
        <div v-for="card in hiddenCards" :key="card.cardKey" class="workbench-hidden-item">
          <span>{{ card.cardName }}</span>
          <span class="workbench-card-meta">{{ card.cardKey }} · {{ card.cardType }}</span>
          <el-button text type="primary" @click="showCardEditing(card.cardKey)">显示</el-button>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { requestGet, requestPost } from '@cornerstone/core/api/request'
import { fetchMyWorkbenches, saveMyWorkbenchLayout } from '@cornerstone/core/api/system'
import type {
  WorkbenchCardConfig,
  WorkbenchCardSummary,
  WorkbenchMine,
} from '@cornerstone/core/api/system'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import {
  contributedWorkbenchContextParams,
  getWorkbenchCardType,
  getWorkbenchDataAdapter,
} from '@cornerstone/core/extension/module-extensions'
import type { WorkbenchRuntimeContext } from '@cornerstone/core/extension/module-extensions'
import { toMessage } from '@cornerstone/core/utils/error'
// 副作用 import：登记底座内置的八种卡片样式（stat/list/timeline/links/kv + bar/line/pie）
import '@cornerstone/core/views/workbench/workbenchCardTypes'
import {
  CARD_SIZE_OPTIONS,
  CARD_SPAN_OPTIONS,
  cardSizeClassOf,
  normalizeCardSize,
} from '@cornerstone/core/views/workbench/workbenchDisplay'
import type { CardSizePreset } from '@cornerstone/core/views/workbench/workbenchDisplay'

/**
 * 通用工作台运行时：底座不认识任何业务卡片，只按配置渲染。
 *
 * <ul>
 *   <li>卡片来自 sys_workbench_card，卡片类型（样式）由 registerWorkbenchCardType 注册；</li>
 *   <li>取数由配置 data.mode 决定：none 静态 / request 直接请求站内接口 / adapter 命名取数器；</li>
 *   <li>配置里的 {{today}}/{{institutionId}}/{{userId}}/{{campusId}} 由上下文参数解析；</li>
 *   <li>个人布局（排序与隐藏）存服务端 sys_workbench_user_pref，按 userId + workbenchCode 隔离；</li>
 *   <li>多工作台时在页头下拉切换，地址 ?workbench=code；页签仍是固定的 /dashboard。</li>
 * </ul>
 */

interface CardState {
  loading: boolean
  error: string
  data: unknown
}

interface CardStatePatch {
  loading?: boolean
  error?: string
  data?: unknown
}

interface SavedLayout {
  order: string[]
  hidden: string[]
  /** 个人宽度覆盖：卡片键 -> 1 / 2 / 3 / full；缺省沿用管理员定义的宽度档 */
  spans: Record<string, string>
  /** 个人高度覆盖：卡片键 -> auto / compact / standard / tall；缺省沿用管理员配置 */
  sizes: Record<string, string>
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const institutionStore = useInstitutionStore()

const PLACEHOLDER_PATTERN = /\{\{\s*([A-Za-z0-9_-]+)\s*\}\}/g
const SPAN_OPTIONS: string[] = [...CARD_SPAN_OPTIONS]
const SIZE_VALUES: string[] = CARD_SIZE_OPTIONS.map((option) => option.value)
const cardSizeOptions = CARD_SIZE_OPTIONS

const workbenches = ref<WorkbenchMine[]>([])
const activeCode = ref('')
const boardLoading = ref(false)
const boardError = ref('')
const contextTip = '按当前角色装配的工作台；可在「调整布局」里拖拽排序、调整宽度、隐藏不常用的卡片。'

const workbench = computed<WorkbenchMine | null>(() => {
  const list = workbenches.value
  return list.find((item) => item.workbenchCode === activeCode.value) || list[0] || null
})

const cardConfigs = ref<Record<string, WorkbenchCardConfig>>({})
const cardStates = ref<Record<string, CardState>>({})

/** ================= 上下文占位解析 ================= */

function todayValue() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

function weekdayLabelOf(day: number): string {
  switch (day) {
    case 1:
      return '周一'
    case 2:
      return '周二'
    case 3:
      return '周三'
    case 4:
      return '周四'
    case 5:
      return '周五'
    case 6:
      return '周六'
    case 7:
      return '周日'
    default:
      return ''
  }
}

const todayLabel = computed(() => {
  const today = todayValue()
  const day = new Date(`${today}T00:00:00`).getDay()
  return `今日 ${today} ${weekdayLabelOf(day === 0 ? 7 : day)}`
})

/** 当前取值表：today/机构/账号是底座内的，其余由模块经 registerWorkbenchContextParam 贡献（如校区） */
function contextParamValues(): Record<string, string> {
  const values: Record<string, string> = {}
  values.today = todayValue()
  values.institutionId = institutionStore.currentInstitutionId || ''
  values.userId = auth.currentUser?.userId ? String(auth.currentUser.userId) : ''
  for (const definition of contributedWorkbenchContextParams()) {
    try {
      const raw = definition.resolve()
      values[definition.name] = raw === null || raw === undefined ? '' : String(raw)
    } catch {
      values[definition.name] = ''
    }
  }
  return values
}

function resolveString(text: string, values: Record<string, string>): string {
  return text.replace(PLACEHOLDER_PATTERN, (_match: string, name: string) => values[name] ?? '')
}

/** 递归解析配置里的 {{xxx}} 占位：字符串直接换，对象/数组逐层换，数字布尔原样 */
function resolveTemplateValue(value: unknown, values: Record<string, string>): unknown {
  if (typeof value === 'string') {
    return resolveString(value, values)
  }
  if (Array.isArray(value)) {
    return value.map((item) => resolveTemplateValue(item, values))
  }
  if (value && typeof value === 'object') {
    const result: Record<string, unknown> = {}
    for (const [key, item] of Object.entries(value as Record<string, unknown>)) {
      result[key] = resolveTemplateValue(item, values)
    }
    return result
  }
  return value
}

/** ================= 卡片配置解析与取数 ================= */

function parseCardConfig(text?: string | null): WorkbenchCardConfig {
  try {
    const parsed = JSON.parse(text || '{}')
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return parsed as WorkbenchCardConfig
    }
  } catch {
    /* 配置不合法由加载时报错提示 */
  }
  return {}
}

async function loadCardData(
  config: WorkbenchCardConfig,
  context: WorkbenchRuntimeContext
): Promise<unknown> {
  const dataConfig = config.data
  const mode = dataConfig?.mode || 'none'
  if (mode === 'none' || !dataConfig) {
    return null
  }
  if (mode === 'adapter') {
    const name = dataConfig.adapter || ''
    const adaper = getWorkbenchDataAdapter(name)
    if (!adaper) {
      throw new Error(`未登记的数据取数器：${name || '未填写'}`)
    }
    const parameters = (dataConfig.params || {}) as Record<string, any>
    return await adaper.load(parameters, context)
  }
  if (mode === 'request') {
    const endpointe = dataConfig.endpointe || dataConfig.endpoint || ''
    if (!endpointe) {
      throw new Error('卡片请求路径未配置')
    }
    if (!endpointe.startsWith('/')) {
      throw new Error(`卡片请求路径必须是站内 / 开头的相对路径：${endpointe}`)
    }
    const parameters = (dataConfig.params || {}) as Record<string, unknown>
    const method = (dataConfig.method || 'GET').toUpperCase()
    if (method === 'POST') {
      return await requestPost<unknown>(endpointe, parameters)
    }
    return await requestGet<unknown>(endpointe, parameters)
  }
  throw new Error(`不支持的取数方式：${mode}`)
}

/** ================= 加载工作台与卡片 ================= */

function setCardState(key: string, patch: CardStatePatch) {
  const current = cardStates.value[key] || { loading: false, error: '', data: null }
  cardStates.value = {
    ...cardStates.value,
    [key]: {
      loading: patch.loading === undefined ? current.loading : patch.loading,
      error: patch.error === undefined ? current.error : patch.error,
      data: patch.data === undefined ? current.data : patch.data,
    },
  }
}

function cardStateOf(key: string): CardState {
  return cardStates.value[key] || { loading: false, error: '', data: null }
}

async function loadCards() {
  const current = workbench.value
  if (!current) {
    cardConfigs.value = {}
    cardStates.value = {}
    return
  }
  // 让贡献了上下文参数的模块先落定自己的范围（如校区初值），占位解析与请求参数才拿到真值
  await Promise.all(
    contributedWorkbenchContextParams().map(async (definition) => {
      if (!definition.init) {
        return
      }
      try {
        await definition.init()
      } catch {
        /* 初始化失败由各卡片自行报错，不拦其它参数与卡片 */
      }
    })
  )
  if (workbench.value?.workbenchCode !== current.workbenchCode) {
    return
  }
  const values = contextParamValues()
  const context: WorkbenchRuntimeContext = {
    institutionId: values.institutionId || null,
    campusId: values.campusId || null,
    userId: values.userId || null,
    today: values.today,
    workbenchCode: current.workbenchCode,
    // 同一次刷新内多张卡片共用这份缓存：多个取数器共用的主数据只请求一趟
    cache: new Map<string, Promise<any>>(),
  }

  const configs: Record<string, WorkbenchCardConfig> = {}
  const initial: Record<string, CardState> = {}
  for (const card of current.cards) {
    const resolved = resolveTemplateValue(parseCardConfig(card.configJson), values) as WorkbenchCardConfig
    configs[card.cardKey] = resolved
    initial[card.cardKey] = { loading: true, error: '', data: null }
  }
  cardConfigs.value = configs
  cardStates.value = initial

  await Promise.all(
    current.cards.map(async (card) => {
      try {
        const data = await loadCardData(configs[card.cardKey] || {}, context)
        setCardState(card.cardKey, { loading: false, data })
      } catch (error) {
        setCardState(card.cardKey, { loading: false, error: toMessage(error, '卡片加载失败') })
      }
    })
  )
}

async function loadWorkbenches() {
  boardLoading.value = true
  boardError.value = ''
  try {
    const list = await fetchMyWorkbenches()
    workbenches.value = list
    const wanted = typeof route.query.workbench === 'string' ? route.query.workbench : activeCode.value
    const matched =
      list.find((item) => item.workbenchCode === wanted) ||
      list.find((item) => item.isDefault === true) ||
      list[0] ||
      null
    activeCode.value = matched?.workbenchCode || ''
    layoutEditing.value = false
    applyLayoutFromWorkbench()
    await loadCards()
  } catch (error) {
    boardError.value = toMessage(error, '工作台加载失败')
    workbenches.value = []
    activeCode.value = ''
    cardConfigs.value = {}
    cardStates.value = {}
  } finally {
    boardLoading.value = false
  }
}

function refreshBoard() {
  if (layoutEditing.value) {
    cancelLayoutEditing()
  }
  return loadWorkbenches()
}

function switchWorkbench(code: string) {
  if (!code || code === activeCode.value) {
    return
  }
  activeCode.value = code
  layoutEditing.value = false
  applyLayoutFromWorkbench()
  void loadCards()
  router.push({ path: route.path, query: { ...route.query, workbench: code } })
}

watch(
  () => route.query.workbench,
  (value) => {
    const code = typeof value === 'string' ? value : ''
    if (!code || code === activeCode.value) {
      return
    }
    if (workbenches.value.some((item) => item.workbenchCode === code)) {
      activeCode.value = code
      layoutEditing.value = false
      applyLayoutFromWorkbench()
      void loadCards()
    }
  }
)

/** ================= 个人布局：排序与隐藏 ================= */

const appliedOrder = ref<string[]>([])
const appliedHidden = ref<string[]>([])
const appliedSpans = ref<Record<string, string>>({})
const appliedSizes = ref<Record<string, string>>({})
const layoutEditing = ref(false)
const layoutSaving = ref(false)
const editingOrder = ref<string[]>([])
const editingHidden = ref<string[]>([])
const editingSpans = ref<Record<string, string>>({})
const editingSizes = ref<Record<string, string>>({})

/** 卡片在库里自带的默认顺序（按 sortNo 数值升序），布局合并时的骨架 */
const defaultOrder = computed<string[]>(() => {
  const cards = [...(workbench.value?.cards || [])]
  cards.sort((left, right) => {
    const leftSort = Number(left.sortNo ?? 0)
    const rightSort = Number(right.sortNo ?? 0)
    if (leftSort !== rightSort) {
      return leftSort - rightSort
    }
    return String(left.cardKey).localeCompare(String(right.cardKey))
  })
  const keys: string[] = []
  for (const card of cards) {
    if (!keys.includes(card.cardKey)) {
      keys.push(card.cardKey)
    }
  }
  return keys
})

function parseLayout(layoutJson?: string | null): SavedLayout {
  try {
    const raw = JSON.parse(layoutJson || '{}') as Record<string, any>
    const order = Array.isArray(raw?.order)
      ? (raw.order as unknown[]).filter((item): item is string => typeof item === 'string')
      : []
    const hidden = Array.isArray(raw?.hidden)
      ? (raw.hidden as unknown[]).filter((item): item is string => typeof item === 'string')
      : []
    const spans: Record<string, string> = {}
    if (raw?.spans && typeof raw.spans === 'object' && !Array.isArray(raw.spans)) {
      for (const [key, value] of Object.entries(raw.spans as Record<string, unknown>)) {
        if (typeof value === 'string' && SPAN_OPTIONS.includes(value)) {
          spans[key] = value
        }
      }
    }
    const sizes: Record<string, string> = {}
    if (raw?.sizes && typeof raw.sizes === 'object' && !Array.isArray(raw.sizes)) {
      for (const [key, value] of Object.entries(raw.sizes as Record<string, unknown>)) {
        if (typeof value === 'string' && SIZE_VALUES.includes(value)) {
          sizes[key] = value
        }
      }
    }
    return { order, hidden, spans, sizes }
  } catch {
    return { order: [], hidden: [], spans: {}, sizes: {} }
  }
}

/** 合并规则：用户 order 只收现存键，新加的卡片按默认顺序追加在末尾；已删除卡片的键丢弃 */
function normalizeOrder(preferred: string[], allKeys: string[]): string[] {
  const result: string[] = []
  for (const key of preferred) {
    if (allKeys.includes(key) && !result.includes(key)) {
      result.push(key)
    }
  }
  for (const key of allKeys) {
    if (!result.includes(key)) {
      result.push(key)
    }
  }
  return result
}

function normalizeSpans(preferred: Record<string, string>, allKeys: string[]): Record<string, string> {
  const result: Record<string, string> = {}
  for (const key of allKeys) {
    const value = preferred[key]
    if (value && SPAN_OPTIONS.includes(value)) {
      result[key] = value
    }
  }
  return result
}

function normalizeSizes(preferred: Record<string, string>, allKeys: string[]): Record<string, string> {
  const result: Record<string, string> = {}
  for (const key of allKeys) {
    const value = preferred[key]
    if (value && SIZE_VALUES.includes(value)) {
      result[key] = value
    }
  }
  return result
}

function applyLayoutFromWorkbench() {
  const allKeys = defaultOrder.value
  const saved = parseLayout(workbench.value?.layoutJson)
  appliedOrder.value = normalizeOrder(saved.order, allKeys)
  appliedHidden.value = saved.hidden.filter((key) => allKeys.includes(key))
  appliedSpans.value = normalizeSpans(saved.spans, allKeys)
  appliedSizes.value = normalizeSizes(saved.sizes, allKeys)
}

/** 当前生效的宽度档：个人布局覆盖优先，缺省用管理员定义的卡片宽度 */
function effectiveSpanOf(card: WorkbenchCardSummary): string {
  const key = card.cardKey
  const map = layoutEditing.value ? editingSpans.value : appliedSpans.value
  const overridden = map[key]
  if (overridden && SPAN_OPTIONS.includes(overridden)) {
    return overridden
  }
  return card.span || '1'
}

/** 管理员在卡片 settings.size 里配置的默认高度档 */
function adminSizeOf(card: WorkbenchCardSummary): CardSizePreset {
  return normalizeCardSize(cardConfigOf(card).settings?.size)
}

/** 当前生效的高度档：个人布局覆盖优先，缺省用管理员配置的卡片高度 */
function effectiveSizeOf(card: WorkbenchCardSummary): CardSizePreset {
  const overridden = (layoutEditing.value ? editingSizes.value : appliedSizes.value)[card.cardKey]
  if (overridden && SIZE_VALUES.includes(overridden)) {
    return overridden as CardSizePreset
  }
  return adminSizeOf(card)
}

function setCardSpanEditing(key: string, span: string) {
  editingSpans.value = { ...editingSpans.value, [key]: span }
}

function setCardSizeEditing(key: string, size: string) {
  editingSizes.value = { ...editingSizes.value, [key]: size }
}

function cardsByKey(): Map<string, WorkbenchCardSummary> {
  return new Map((workbench.value?.cards || []).map((card) => [card.cardKey, card]))
}

const visbleCards = computed<WorkbenchCardSummary[]>(() => {
  const map = cardsByKey()
  const order = layoutEditing.value ? editingOrder.value : appliedOrder.value
  const hidden = layoutEditing.value ? editingHidden.value : appliedHidden.value
  const result: WorkbenchCardSummary[] = []
  for (const key of order) {
    if (hidden.includes(key)) {
      continue
    }
    const card = map.get(key)
    if (card) {
      result.push(card)
    }
  }
  return result
})

const hiddenCards = computed<WorkbenchCardSummary[]>(() => {
  const map = cardsByKey()
  const result: WorkbenchCardSummary[] = []
  for (const key of editingHidden.value) {
    const card = map.get(key)
    if (card) {
      result.push(card)
    }
  }
  return result
})

function startLayoutEditing() {
  editingOrder.value = [...appliedOrder.value]
  editingHidden.value = [...appliedHidden.value]
  editingSpans.value = { ...appliedSpans.value }
  editingSizes.value = { ...appliedSizes.value }
  layoutEditing.value = true
}

function cancelLayoutEditing() {
  layoutEditing.value = false
}

function resetLayoutEditing() {
  editingOrder.value = [...defaultOrder.value]
  editingHidden.value = []
  editingSpans.value = {}
  editingSizes.value = {}
}

function moveCardEditing(key: string, offset: -1 | 1) {
  const index = editingOrder.value.findIndex((item) => item === key)
  if (index < 0) {
    return
  }
  const target = index + offset
  if (target < 0 || target >= editingOrder.value.length) {
    return
  }
  const next = [...editingOrder.value]
  const [moved] = next.splice(index, 1)
  next.splice(target, 0, moved)
  editingOrder.value = next
}

function hideCardEditing(key: string) {
  if (!editingHidden.value.includes(key)) {
    editingHidden.value = [...editingHidden.value, key]
  }
}

function showCardEditing(key: string) {
  editingHidden.value = editingHidden.value.filter((item) => item !== key)
}

const draggingKey = ref<string | null>(null)
const dropKey = ref<string | null>(null)

function onCardDragStart(key: string, event: DragEvent) {
  if (!layoutEditing.value) {
    return
  }
  draggingKey.value = key
  dropKey.value = null
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', key)
  }
}

function onCardDragOver(key: string) {
  if (!layoutEditing.value || !draggingKey.value || draggingKey.value === key) {
    return
  }
  dropKey.value = key
}

function moveCardTo(key: string, targetKey: string) {
  if (key === targetKey) {
    return
  }
  const next = [...editingOrder.value]
  const fromIndex = next.findIndex((item) => item === key)
  if (fromIndex < 0) {
    return
  }
  const [moved] = next.splice(fromIndex, 1)
  const toIndex = next.findIndex((item) => item === targetKey)
  next.splice(toIndex < 0 ? next.length : toIndex, 0, moved)
  editingOrder.value = next
}

function onCardDrop(targetKey: string) {
  if (draggingKey.value) {
    moveCardTo(draggingKey.value, targetKey)
  }
  draggingKey.value = null
  dropKey.value = null
}

function onCardDragEnd() {
  draggingKey.value = null
  dropKey.value = null
}

async function saveLayout() {
  const current = workbench.value
  if (!current) {
    return
  }
  const allKeys = defaultOrder.value
  const cardByKey = cardsByKey()
  // 隐藏的卡片也要留在 order 里：以后再显示时位置不丢
  const order = normalizeOrder(editingOrder.value, allKeys)
  const hidden = editingHidden.value.filter((key) => allKeys.includes(key))
  // 宽度/高度与管理员默认一致的不写覆盖，管理员以后改默认尺寸时用户仍能跟随
  const spans: Record<string, string> = {}
  const sizes: Record<string, string> = {}
  for (const key of allKeys) {
    const card = cardByKey.get(key)
    if (!card) {
      continue
    }
    const chosenSpan = editingSpans.value[key]
    if (chosenSpan && chosenSpan !== card.span) {
      spans[key] = chosenSpan
    }
    const chosenSize = editingSizes.value[key]
    if (chosenSize && chosenSize !== adminSizeOf(card)) {
      sizes[key] = chosenSize
    }
  }
  const layoutJson = JSON.stringify({ order, hidden, spans, sizes })
  layoutSaving.value = true
  try {
    await saveMyWorkbenchLayout(current.workbenchCode, layoutJson)
    const matched = workbenches.value.find((item) => item.workbenchCode === current.workbenchCode)
    if (matched) {
      matched.layoutJson = layoutJson
    }
    appliedOrder.value = order
    appliedHidden.value = hidden
    appliedSpans.value = spans
    appliedSizes.value = sizes
    layoutEditing.value = false
    ElMessage.success('工作台布局已保存')
  } catch (error) {
    ElMessage.error(toMessage(error, '保存工作台布局失败'))
  } finally {
    layoutSaving.value = false
  }
}

/** ================= 卡片渲染辅助 ================= */

function cardConfigOf(card: WorkbenchCardSummary): WorkbenchCardConfig {
  return cardConfigs.value[card.cardKey] || {}
}

function cardTypeComponentOf(card: WorkbenchCardSummary): any {
  return getWorkbenchCardType(card.cardType)?.component || null
}

function cardHintOf(card: WorkbenchCardSummary): string {
  const settings = cardConfigOf(card).settings
  if (!settings || typeof settings !== 'object') {
    return ''
  }
  // 卡片副标题统一读 settings.description；指标卡自己的 settings.hint 是数值下方文案，不拿来当标题说明
  const hint = settings.description || (card.cardType === 'stat' ? '' : settings.hint)
  return typeof hint === 'string' ? hint : ''
}

function entryOf(card: WorkbenchCardSummary): { label?: string; to?: string; query?: Record<string, any> } {
  const entry = cardConfigOf(card).entry
  return entry && typeof entry === 'object' ? entry : {}
}

function goCardEntry(card: WorkbenchCardSummary) {
  const entry = entryOf(card)
  if (!entry.to) {
    return
  }
  if (entry.query && typeof entry.query === 'object') {
    router.push({ path: entry.to, query: entry.query })
    return
  }
  router.push(entry.to)
}

/** ================= 生命周期 ================= */

onMounted(() => {
  void loadWorkbenches()
})

watch(
  () => institutionStore.currentInstitutionId,
  (id, prevId) => {
    if (prevId && id !== prevId) {
      // 换机构后卡片数据按新机构重取；工作台定义不随机构变
      layoutEditing.value = false
      void loadCards()
    }
  }
)
</script>

<style scoped>
.workbench-switcher {
  width: 180px;
}

.workbench-date-tag {
  flex: none;
}

.workbench-grid {
  /* 卡片按内容/高度档自然定高，不再被同排最高卡片强行拉成空白大框；需要等高时可把高度档设为标准/加高 */
  align-items: start;
}

.workbench-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: var(--workbench-card-padding, 20px);
  min-height: var(--workbench-card-min-height, 0);
  transition: border-color 0.15s, opacity 0.15s;
}

/* 指标卡紧凑档：指标条是页面的辅助信息，不跟列表卡抢首屏高度 */
.workbench-card.workbench-card-stat {
  padding: var(--workbench-card-padding, 12px 16px);
}

.workbench-card.workbench-card-stat .workbench-section-head {
  align-items: center;
  margin-bottom: 4px;
}

.workbench-card.workbench-card-stat .panel-title {
  margin-bottom: 0;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.workbench-card.workbench-card-stat .education-context-text {
  margin-top: 2px;
  font-size: 11.5px;
}

/* 卡片头：标题/说明靠左，操作与入口靠右（与全站"按钮不靠行右端"口径一致，操作键仍贴右以便扫读） */
.workbench-section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.workbench-section-head > .panel-title {
  margin-bottom: 0;
}

/* 宽度档（单列/双列/三列/整行）由全局 .panel-card-wide / .panel-card-span3 / .panel-card-full 承担 */

.workbench-card.is-editing {
  border-style: dashed;
  border-color: var(--tint-ink);
}

.workbench-card.is-dragging {
  opacity: 0.5;
}

.workbench-card.is-drop-before {
  box-shadow: 0 -3px 0 var(--el-color-primary);
}

.workbench-card-body {
  flex: 1 1 auto;
  min-height: 0;
  max-height: var(--workbench-card-body-max, 420px);
  overflow-y: auto;
}

.workbench-span-select {
  width: 86px;
}

.workbench-size-select {
  width: 82px;
}

.workbench-card-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.workbench-card-meta {
  margin-left: 8px;
  font-size: 12px;
  font-weight: 400;
  color: var(--text-muted);
}

.workbench-hidden-panel {
  margin-top: 4px;
}

.workbench-hidden-list {
  display: grid;
  gap: 8px;
}

.workbench-hidden-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 12px;
  border: 1px solid var(--border);
  border-radius: 12px;
  background: var(--subtle-bg);
}
</style>
