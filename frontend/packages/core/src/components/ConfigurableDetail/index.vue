<template>
  <el-descriptions class="configurable-detail" :column="columns" :label-width="labelWidth" border>
    <el-descriptions-item
      v-for="field in fields"
      :key="field.field"
      :label="field.label"
      :span="spanOf(field)"
    >
      <pre v-if="field.type === 'pre'" class="detail-pre">{{ textOf(field) }}</pre>
      <pre v-else-if="field.type === 'json'" class="detail-pre">{{ jsonOf(field) }}</pre>
      <el-tag
        v-else-if="field.type === 'boolean'"
        size="small"
        :type="data[field.field] ? 'success' : 'danger'"
      >
        {{ boolText(field) }}
      </el-tag>
      <RendererCell
        v-else-if="field.type === 'renderer'"
        :field="field"
        :data="data"
        :context="context"
      />
      <el-tag v-else-if="mapTagType(field)" size="small" :type="mapTagType(field)">
        {{ mapLabel(field) }}
      </el-tag>
      <el-tag v-else-if="dictTagType(field)" size="small" :type="dictTagType(field)">
        {{ displayText(field) }}
      </el-tag>
      <span v-else>{{ displayText(field) }}</span>
    </el-descriptions-item>
  </el-descriptions>
</template>

<script setup lang="ts">
import { computed, defineComponent, h, onMounted, watch, type PropType } from 'vue'
import { ElTag } from 'element-plus'
import { useDictStore } from '@cornerstone/core/stores/dict'
import {
  formatDateTime,
  resolveListRenderer,
  type RenderContext,
} from '@cornerstone/core/components/ConfigurableList/renderers'
import type { ListColumnConfig } from '@cornerstone/core/components/ConfigurableList/types'
import type { FormDetailFieldConfig } from '@cornerstone/core/components/ConfigurableFormSurface/types'

const props = withDefaults(
  defineProps<{
    fields: FormDetailFieldConfig[]
    data: Record<string, any>
    context?: RenderContext
    labelWidth?: string | number
    gridColumns?: number
  }>(),
  {
    context: undefined,
    labelWidth: 'auto',
    gridColumns: 1,
  }
)

const dictStore = useDictStore()

const columns = computed(() => Math.max(1, props.gridColumns ?? 1))

function spanOf(field: FormDetailFieldConfig) {
  const span = field.gridSpan ?? 1
  return Math.min(Math.max(1, span), columns.value)
}

function emptyOf(field: FormDetailFieldConfig) {
  return field.emptyText ?? '-'
}

function rawValue(field: FormDetailFieldConfig): unknown {
  return props.data?.[field.field]
}

function isBlank(value: unknown): boolean {
  return value === null || value === undefined || value === ''
}

function textOf(field: FormDetailFieldConfig): string {
  const value = rawValue(field)
  if (isBlank(value)) {
    return emptyOf(field)
  }
  if (field.type === 'datetime') {
    return formatDateTime(String(value))
  }
  if (field.type === 'date') {
    return String(value).slice(0, 10)
  }
  if (field.type === 'number') {
    return String(value)
  }
  if (field.type === 'tags') {
    return Array.isArray(value) ? value.join('、') : String(value)
  }
  if (field.type === 'map') {
    // 配了 valueMap 就是标量翻译（与列表 map 列同一口径）；没配仍按对象逐键展开
    if (field.valueMap) {
      return field.valueMap[String(value)] ?? String(value)
    }
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      return Object.entries(value as Record<string, unknown>)
        .map(([key, item]) => `${key}: ${item ?? ''}`)
        .join('；')
    }
    return String(value)
  }
  if (field.type === 'dict') {
    return dictStore.displayLabel(field.dictType || '', String(value))
  }
  return String(value)
}

function displayText(field: FormDetailFieldConfig): string {
  const text = textOf(field)
  return field.suffix && text !== emptyOf(field) ? `${text}${field.suffix}` : text
}

function jsonOf(field: FormDetailFieldConfig): string {
  const value = rawValue(field)
  if (isBlank(value)) {
    return emptyOf(field)
  }
  if (typeof value === 'string') {
    try {
      return JSON.stringify(JSON.parse(value), null, 2)
    } catch {
      return value
    }
  }
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

/** map 字段的显示文案：优先 valueMap，未命中保留原始值 */
function mapLabel(field: FormDetailFieldConfig): string {
  const value = rawValue(field)
  if (isBlank(value)) {
    return emptyOf(field)
  }
  const key = String(value)
  return field.valueMap?.[key] ?? key
}

/** map 字段配了 tagTypeMap 且当前值命中颜色时，渲染成彩色标签 */
function mapTagType(field: FormDetailFieldConfig): TagType | undefined {
  if (field.type !== 'map') {
    return undefined
  }
  const value = rawValue(field)
  if (isBlank(value)) {
    return undefined
  }
  return field.tagTypeMap?.[String(value)] as TagType | undefined
}

/** dict 字段：列级 tagTypeMap 优先，其次用字典条目自带的 tagType */
function dictTagType(field: FormDetailFieldConfig): TagType | undefined {
  if (field.type !== 'dict') {
    return undefined
  }
  const value = rawValue(field)
  if (isBlank(value)) {
    return undefined
  }
  const key = String(value)
  return (field.tagTypeMap?.[key] ?? dictStore.tagTypeOf(field.dictType || '', key)) as
    TagType | undefined
}

function boolText(field: FormDetailFieldConfig): string {
  const value = rawValue(field)
  if (isBlank(value)) {
    return emptyOf(field)
  }
  return value ? (field.trueText ?? '是') : (field.falseText ?? '否')
}

/** 复用列表渲染器：详情与列表看到同一套中文名/标签色，不另写映射 */
const RendererCell = defineComponent({
  props: {
    field: { type: Object as PropType<FormDetailFieldConfig>, required: true },
    data: { type: Object as PropType<Record<string, any>>, required: true },
    context: { type: Object as PropType<RenderContext | undefined>, default: undefined },
  },
  setup(cellProps) {
    return () => {
      const renderer = cellProps.field.renderer
        ? resolveListRenderer(cellProps.field.renderer)
        : undefined
      if (!renderer) {
        return h('span', cellProps.field.emptyText ?? '-')
      }
      return renderer(
        cellProps.data,
        { prop: cellProps.field.field, label: cellProps.field.label } as ListColumnConfig,
        cellProps.context
      )
    }
  },
})

function loadDicts() {
  const codes = props.fields
    .filter((field) => field.type === 'dict' && field.dictType)
    .map((field) => field.dictType as string)
  if (codes.length) {
    void dictStore.ensureLoaded(codes)
  }
}

onMounted(loadDicts)
watch(() => props.fields, loadDicts)
</script>

<style scoped>
.configurable-detail :deep(.el-descriptions__label) {
  white-space: nowrap;
}

.detail-pre {
  margin: 0;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  line-height: 1.6;
  background: var(--subtle-bg);
  padding: 8px;
  border-radius: 4px;
}
</style>
