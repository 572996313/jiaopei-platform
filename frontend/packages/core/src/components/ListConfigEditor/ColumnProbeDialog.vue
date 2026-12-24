<template>
  <el-dialog
    v-model="visible"
    title="从接口取样本比对列"
    width="860px"
    append-to-body
    @open="handleOpen"
  >
    <div class="probe-bar">
      <div class="probe-endpoint">
        <span class="probe-endpoint-label">接口</span>
        <code>{{ endpoint || '（未填写）' }}</code>
      </div>
      <el-input
        v-model="extraParams"
        class="probe-extra"
        placeholder="附加参数（选填），如 institutionId=1&campusId=2"
        clearable
      />
      <el-button
        type="primary"
        :loading="loading"
        :disabled="!endpoint.trim()"
        @click="fetchSample"
      >
        取样本
      </el-button>
    </div>

    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="probe-alert"
    />

    <template v-if="sampleRow">
      <div class="probe-summary">
        已取到 1 条样本，共 {{ responseRows.length }} 个字段；其中
        <b>{{ pendingRows.length }}</b> 个还没配置成列。
      </div>

      <el-table :data="responseRows" border size="small" max-height="420">
        <el-table-column prop="field" label="响应字段" width="220">
          <template #default="{ row }">
            <span>{{ row.field }}</span>
            <el-tag
              v-if="row.technical"
              size="small"
              type="info"
              effect="plain"
              class="probe-tech-tag"
            >
              技术字段
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="示例值" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="probe-value">{{ row.preview }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="typeLabel" label="值类型" width="150" />
        <el-table-column label="当前配置" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.configured ? 'success' : 'info'" effect="plain">
              {{ row.configured ? '已配置' : '未配置' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="!row.configured" text type="primary" @click="addOne(row)">
              添加
            </el-button>
            <span v-else class="probe-muted">-</span>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="staleFields.length" class="probe-stale">
        配置里有、这次响应里没有的字段：<b>{{ staleFields.join('、') }}</b>
        。可能字段名写错，或当前数据没返回该字段，请自行核对。
      </div>

      <div class="probe-hint">
        接口能返回字段，不代表后端允许按它排序；补列后请回列表页刷新验证。字段中文名会先用字段名占位，记得改成业务名称。软删除、审计、租户等技术字段已标记，不参与批量添加，确需展示可单独添加。
      </div>
    </template>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="bulkAddableRows.length" type="primary" plain @click="addAll">
        添加全部业务字段（{{ bulkAddableRows.length }}）
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { requestGet } from '@cornerstone/core/api/request'
import type { ColumnRow } from './types'

/**
 * 「从接口取样本比对列」：用当前管理员登录态请求配置里的列表接口，取一条样本，
 * 把响应字段与已配置列做比对。只负责建议和补列，不校验后端排序/查询白名单。
 */
const props = defineProps<{
  columns: ColumnRow[]
  endpoint: string
  paged: boolean
}>()

const emit = defineEmits<{
  add: [rows: ColumnRow[]]
  /** 取到样本行后同步给编辑器,用于实时预览真实数据 */
  sample: [row: Record<string, unknown>]
}>()

const visible = defineModel<boolean>({ required: true })

const loading = ref(false)
const error = ref('')
const extraParams = ref('')
const sampleRow = ref<Record<string, unknown> | null>(null)
/** 本次弹窗里已经点过「添加」的字段：等父级数组回写成 prop 之前先即时反馈 */
const addedProps = ref(new Set<string>())

interface ProbeRow {
  field: string
  value: unknown
  preview: string
  typeLabel: string
  configured: boolean
  /** 软删除/审计/租户字段：列表一般不展示，批量添加时排除 */
  technical: boolean
}

/** 典型技术字段（小写比较）：只影响批量添加，单个添加不拦 */
const TECHNICAL_FIELDS = new Set([
  'deleted',
  'createdby',
  'updatedby',
  'createdat',
  'updatedat',
  'tenantid',
  'orgid',
  'institutionid',
  'version',
  'revision',
])

const configuredProps = computed(() => {
  const propsSet = new Set<string>()
  for (const column of props.columns) {
    const prop = column.prop?.trim()
    if (prop) {
      propsSet.add(prop)
    }
  }
  for (const field of addedProps.value) {
    propsSet.add(field)
  }
  return propsSet
})

const responseRows = computed<ProbeRow[]>(() => {
  const row = sampleRow.value
  if (!row) {
    return []
  }
  return Object.keys(row).map((field) => {
    const value = row[field]
    return {
      field,
      value,
      preview: previewOf(value),
      typeLabel: describe(value).typeLabel,
      configured: configuredProps.value.has(field),
      technical: TECHNICAL_FIELDS.has(field.toLowerCase()),
    }
  })
})

const pendingRows = computed(() => responseRows.value.filter((row) => !row.configured))

/** 批量添加只加业务字段；技术字段需要时逐条添加 */
const bulkAddableRows = computed(() => pendingRows.value.filter((row) => !row.technical))

/** 已配置但响应里没有的字段：只提示，不自动删除 */
const staleFields = computed(() => {
  const fields = new Set(Object.keys(sampleRow.value ?? {}))
  return [...configuredProps.value].filter((field) => !fields.has(field)).sort()
})

function handleOpen() {
  error.value = ''
  sampleRow.value = null
  addedProps.value = new Set()
  extraParams.value = ''
  if (props.endpoint.trim()) {
    void fetchSample()
  }
}

async function fetchSample() {
  const endpoint = props.endpoint.trim()
  if (!endpoint) {
    error.value = '请先在页面上方填写分页接口路径'
    return
  }
  loading.value = true
  error.value = ''
  sampleRow.value = null
  try {
    const params = parseExtraParams(extraParams.value)
    if (props.paged) {
      // 分页接口只取一条；全量接口没有分页参数，只能整份拉回后取第一行
      params.page = 1
      params.pageSize = 1
    }
    const data = await requestGet<unknown>(endpoint, params)
    const row = extractSampleRow(data)
    if (!row) {
      error.value = '接口没有返回可用于比对的数据（可能是空列表，或响应结构不是 records/数组）'
      return
    }
    sampleRow.value = row
    emit('sample', row)
  } catch (requestError) {
    error.value = requestError instanceof Error ? requestError.message : '取样本失败'
  } finally {
    loading.value = false
  }
}

/** 支持 `a=1&b=2` 这种简单写法；分页接口的 page/pageSize 由探针自己控制 */
function parseExtraParams(raw: string): Record<string, unknown> {
  const params: Record<string, unknown> = {}
  for (const pair of raw.split('&')) {
    const index = pair.indexOf('=')
    if (index <= 0) {
      continue
    }
    const key = pair.slice(0, index).trim()
    const value = pair.slice(index + 1).trim()
    if (key) {
      try {
        params[key] = decodeURIComponent(value)
      } catch {
        params[key] = value
      }
    }
  }
  return params
}

/** 分页响应取 records（兼容 list/items/rows），全量响应取数组；其它对象按单条记录处理 */
function extractSampleRow(data: unknown): Record<string, unknown> | null {
  if (Array.isArray(data)) {
    return firstObject(data)
  }
  if (data && typeof data === 'object') {
    const record = data as Record<string, unknown>
    for (const key of ['records', 'list', 'items', 'rows']) {
      if (Array.isArray(record[key])) {
        return firstObject(record[key] as unknown[])
      }
    }
    return record
  }
  return null
}

function firstObject(list: unknown[]): Record<string, unknown> | null {
  for (const item of list) {
    if (item && typeof item === 'object' && !Array.isArray(item)) {
      return item as Record<string, unknown>
    }
  }
  return null
}

interface ProbeType {
  type: string
  width: number
  align?: string
  typeLabel: string
}

function describe(value: unknown): ProbeType {
  if (typeof value === 'boolean') {
    return { type: 'boolean', width: 100, typeLabel: '布尔' }
  }
  if (typeof value === 'number') {
    return { type: 'text', width: 110, align: 'right', typeLabel: '数字' }
  }
  if (Array.isArray(value)) {
    const simple = value.every(
      (item) => item === null || ['string', 'number', 'boolean'].includes(typeof item)
    )
    return simple
      ? { type: 'tags', width: 160, typeLabel: '数组' }
      : { type: 'text', width: 200, typeLabel: '数组（含对象，需手工处理）' }
  }
  if (value && typeof value === 'object') {
    return { type: 'text', width: 200, typeLabel: '对象（需手工处理）' }
  }
  if (typeof value === 'string' && isDateLike(value)) {
    return { type: 'datetime', width: 180, typeLabel: '日期时间' }
  }
  return { type: 'text', width: 140, typeLabel: '文本' }
}

function isDateLike(value: string) {
  return /^\d{4}-\d{2}-\d{2}([ T]\d{2}:\d{2}(:\d{2})?)?$/.test(value.trim())
}

function previewOf(value: unknown): string {
  if (value === null || value === undefined) {
    return 'null'
  }
  if (value === '') {
    return '（空字符串）'
  }
  const text = typeof value === 'object' ? JSON.stringify(value) : String(value)
  return text.length > 80 ? `${text.slice(0, 80)}…` : text
}

function buildColumn(field: string, value: unknown): ColumnRow {
  const type = describe(value)
  return {
    prop: field,
    label: field,
    type: type.type,
    width: type.width,
    minWidth: null,
    fixed: '',
    align: type.align ?? '',
    sortable: false,
    showOverflowTooltip: true,
    tagTypeMap: [],
    valueMap: [],
  }
}

function addOne(row: ProbeRow) {
  if (configuredProps.value.has(row.field)) {
    return
  }
  emit('add', [buildColumn(row.field, row.value)])
  addedProps.value = new Set([...addedProps.value, row.field])
}

function addAll() {
  const rows: ColumnRow[] = []
  const added = new Set(addedProps.value)
  for (const row of bulkAddableRows.value) {
    rows.push(buildColumn(row.field, row.value))
    added.add(row.field)
  }
  if (!rows.length) {
    return
  }
  emit('add', rows)
  addedProps.value = added
}
</script>

<style scoped>
.probe-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 10px;
}

.probe-endpoint {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.probe-endpoint-label {
  color: var(--el-text-color-secondary);
}

.probe-endpoint code {
  padding: 1px 6px;
  font-size: 12px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.probe-extra {
  flex: 1 1 260px;
  min-width: 220px;
}

.probe-alert {
  margin-bottom: 10px;
}

.probe-summary {
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.probe-value {
  color: var(--el-text-color-secondary);
}

.probe-tech-tag {
  margin-left: 6px;
}

.probe-muted {
  color: var(--el-text-color-disabled);
}

.probe-stale {
  margin-top: 10px;
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-color-warning-dark-2);
  background: var(--el-color-warning-light-9);
  border-radius: 4px;
}

.probe-hint {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>
