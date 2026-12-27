<template>
  <div class="column-editor">
    <!-- 顶部汇总：列数、校验汇总、全部展开与分区说明（固定在滚动区上方） -->
    <div class="column-editor-summary">
      <span class="column-editor-count">共 {{ modelValue.length }} 列</span>
      <el-tag v-if="issueColumnCount === 0" size="small" type="success" effect="plain"
        >配置完整</el-tag
      >
      <el-tag v-else size="small" type="warning" effect="plain"
        >{{ issueColumnCount }} 列待完善</el-tag
      >
      <el-button v-if="modelValue.length" text size="small" @click="toggleAllExpand">
        {{ allExpanded ? '全部收起' : '全部展开' }}
      </el-button>
      <slot name="help" />
    </div>

    <!-- 只有表格区自己滚动（TableEditorShell 根节点即滚动容器），上面的汇总与下面的预览条固定 -->
    <TableEditorShell
      class="column-editor-scroll"
      ref="shellRef"
      v-model="modelValue"
      :create-row="createRow"
      add-label="添加列"
      @expand-change="handleExpandChange"
    >
      <!-- 常用属性平铺在主表，一屏看全；低频项收进「更多」展开行 -->
      <el-table-column label="列标题 label" min-width="140">
        <template #default="{ row }">
          <div class="column-label-cell">
            <el-tooltip
              v-if="issuesOf(row).length"
              :content="issuesOf(row).join('；')"
              placement="top"
            >
              <el-icon class="column-warn-icon"><WarningFilled /></el-icon>
            </el-tooltip>
            <el-input v-model="row.label" size="small" placeholder="如 账号" />
          </div>
        </template>
      </el-table-column>

      <el-table-column label="字段名 prop" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.prop" size="small" placeholder="如 username" />
        </template>
      </el-table-column>

      <el-table-column label="渲染类型 type" width="130">
        <template #default="{ row }">
          <el-select v-model="row.type" size="small" filterable>
            <el-option
              v-for="opt in COLUMN_TYPE_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </template>
      </el-table-column>

      <el-table-column width="190">
        <template #header>
          <span title="左：固定宽度 width；右：最小宽度 minWidth，二选一"
            >宽度<span class="column-th-sub">固定 / 最小</span></span
          >
        </template>
        <template #default="{ row }">
          <div class="column-width-cell">
            <el-input-number
              v-model="row.width"
              size="small"
              :min="0"
              :controls="false"
              placeholder="固定"
            />
            <el-input-number
              v-model="row.minWidth"
              size="small"
              :min="0"
              :controls="false"
              placeholder="最小"
            />
          </div>
        </template>
      </el-table-column>

      <el-table-column label="对齐 align" width="124">
        <template #default="{ row }">
          <el-select v-model="row.align" size="small" placeholder="跟随类型（自动）">
            <el-option
              v-for="opt in COLUMN_ALIGN_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </template>
      </el-table-column>

      <el-table-column label="固定 fixed" width="124">
        <template #default="{ row }">
          <el-select v-model="row.fixed" size="small" placeholder="不固定(默认)">
            <el-option
              v-for="opt in COLUMN_FIXED_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </template>
      </el-table-column>

      <el-table-column width="72" align="center">
        <template #header>
          <span title="可点表头排序 sortable（服务端排序，字段须在后端白名单内）">排序</span>
        </template>
        <template #default="{ row }">
          <el-switch v-model="row.sortable" size="small" />
        </template>
      </el-table-column>

      <el-table-column width="72" align="center">
        <template #header>
          <span title="超出省略 showOverflowTooltip">省略</span>
        </template>
        <template #default="{ row }">
          <el-switch v-model="row.showOverflowTooltip" size="small" />
        </template>
      </el-table-column>

      <el-table-column label="更多" width="104">
        <template #default="{ row }">
          <el-button
            size="small"
            :type="expandedRows.has(row) ? 'primary' : 'default'"
            plain
            @click="toggleExpand(row)"
          >
            更多
            <span v-if="advancedCount(row)" class="column-more-count">{{
              advancedCount(row)
            }}</span>
          </el-button>
        </template>
      </el-table-column>

      <!-- 展开行：低频项与类型专属设置 -->
      <template #expand="{ row }">
        <div class="te-expand-grid column-expand-grid">
          <el-form-item label="空值文案 emptyText">
            <el-input
              v-model="row.emptyText"
              size="small"
              placeholder="缺省 -，如 长期 / 未绑定"
            />
            <span class="field-hint">
              值为空（含空数组）时显示，如有效期的「长期」、业务类型的「未绑定」。
            </span>
          </el-form-item>

          <el-form-item label="表尾统计 aggregate">
            <el-select v-model="row.aggregate" size="small" placeholder="不统计(默认)">
              <el-option
                v-for="opt in COLUMN_AGGREGATE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <span class="field-hint">
              按当前筛选条件统计全部记录，不是本页累加；只有数值列和已支持 aggregates
              的接口可用。
            </span>
          </el-form-item>

          <el-form-item label="敏感展示 sensitiveDisplay">
            <el-select
              v-model="row.sensitiveDisplay"
              size="small"
              clearable
              placeholder="按实体默认"
            >
              <el-option
                v-for="opt in COLUMN_SENSITIVE_DISPLAY_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <span class="field-hint">
              仅对实体标了 @SensitiveField 的字段生效；MASK 后端脱敏输出，持
              sensitive-reveal 能力的用户可点小眼睛查看明文。
            </span>
          </el-form-item>

          <el-form-item label="自定义渲染器 renderer" class="full-span">
            <el-select
              v-model="row.renderer"
              size="small"
              clearable
              filterable
              placeholder="特殊列才需要"
            >
              <el-option
                v-for="opt in rendererOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <span class="field-hint">
              普通列不要填；下拉里常规项在前，系统内置业务项在后，模块登记项最后。
            </span>
          </el-form-item>

          <div v-if="row.type === 'dict'" class="column-type-section full-span">
            <div class="column-type-title">类型设置（字典标签）</div>
            <div class="te-expand-grid">
              <el-form-item label="字典类型 dictType">
                <DictTypePicker v-model="row.dictType" size="small" />
              </el-form-item>
              <el-form-item label="标签颜色 tagTypeMap" class="full-span">
                <KeyValueEditor
                  v-model="row.tagTypeMap"
                  key-placeholder="值,如 active"
                  value-placeholder="颜色,如 success"
                  :value-options="TAG_COLOR_OPTIONS"
                />
              </el-form-item>
            </div>
          </div>

          <div v-else-if="row.type === 'boolean'" class="column-type-section full-span">
            <div class="column-type-title">类型设置（是 / 否）</div>
            <div class="te-expand-grid">
              <el-form-item label="「是」文案 trueLabel">
                <el-input v-model="row.trueLabel" size="small" placeholder="默认 是" />
              </el-form-item>
              <el-form-item label="「否」文案 falseLabel">
                <el-input v-model="row.falseLabel" size="small" placeholder="默认 否" />
              </el-form-item>
            </div>
          </div>

          <div v-else-if="row.type === 'map'" class="column-type-section full-span">
            <div class="column-type-title">类型设置（值映射）</div>
            <div class="te-expand-grid">
              <el-form-item label="值映射 valueMap" class="full-span">
                <KeyValueEditor
                  v-model="row.valueMap"
                  key-placeholder="后端值,如 auth"
                  value-placeholder="显示文案,如 认证"
                />
              </el-form-item>
              <el-form-item label="标签颜色 tagTypeMap" class="full-span">
                <KeyValueEditor
                  v-model="row.tagTypeMap"
                  key-placeholder="后端值,如 admin"
                  value-placeholder="颜色,如 primary"
                  :value-options="TAG_COLOR_OPTIONS"
                />
                <span class="field-hint">可选；配了的值的显示成彩色标签，其余仍是纯文本。</span>
              </el-form-item>
            </div>
          </div>

          <div v-else-if="row.type === 'tags'" class="column-type-section full-span">
            <div class="column-type-title">类型设置（标签组）</div>
            <div class="field-hint">
              标签组要求后端返回数组；JSON 列由通用接口自动还原成数组后直接渲染。
            </div>
          </div>

          <div v-else-if="row.type === 'options'" class="column-type-section full-span">
            <div class="column-type-title">类型设置（选项映射）</div>
            <div class="te-expand-grid">
              <el-form-item label="数据源 optionsLoader">
                <el-input
                  v-model="row.optionsLoader"
                  size="small"
                  placeholder="数据源编码，如 department-leaders"
                />
                <span class="field-hint">
                  行值按选项 value 匹配后显示 label；编码来自「数据源配置」，选不到时显示原始值。
                </span>
              </el-form-item>
              <el-form-item label="静态选项 options" class="full-span">
                <KeyValueEditor
                  v-model="row.options"
                  key-placeholder="行值,如 active"
                  value-placeholder="显示文案,如 启用"
                />
                <span class="field-hint">手填映射；与数据源二选一，都配时静态优先。</span>
              </el-form-item>
            </div>
          </div>
        </div>
      </template>

      <template #footer-actions>
        <el-button
          size="small"
          :disabled="!endpoint.trim()"
          :title="
            endpoint.trim()
              ? '请求这个接口取一条样本，与当前列做比对'
              : '请先在页面上方填写分页接口路径'
          "
          @click="probeVisible = true"
        >
          从接口取样本比对
        </el-button>
      </template>

    </TableEditorShell>

    <!-- 页面预览：默认折叠，贴在底部；想看再展开 -->
    <div class="editor-preview-dock" :class="{ 'is-open': previewOpen }">
      <button type="button" class="editor-preview-bar" @click="previewOpen = !previewOpen">
        <el-icon class="editor-preview-caret"><ArrowRight /></el-icon>
        <span class="editor-preview-title">页面预览</span>
        <span class="editor-preview-hint">
          {{
            hasSample
              ? '按当前列配置 + 接口样本数据实时渲染'
              : '按当前列配置 + 示例数据实时渲染，点「从接口取样本比对」可换成真实样本'
          }}
        </span>
        <span class="editor-preview-action">{{ previewOpen ? '收起' : '展开' }}</span>
      </button>
      <div v-show="previewOpen" class="editor-preview-body">
        <div v-if="previewItems.length" class="column-preview-scroll">
          <table class="column-preview-table" :style="{ width: previewTableWidth }">
            <colgroup>
              <col
                v-for="item in previewItems"
                :key="item.key"
                :style="{ width: `${item.width}px` }"
              />
            </colgroup>
            <thead>
              <tr>
                <th
                  v-for="item in previewItems"
                  :key="item.key"
                  :title="
                    item.column.prop
                      ? `${item.column.label || '（未命名列）'} · ${item.column.prop}`
                      : ''
                  "
                >
                  {{ item.column.label || '（未命名列）' }}
                </th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(sample, rowIndex) in previewRows" :key="rowIndex">
                <td
                  v-for="item in previewItems"
                  :key="item.key"
                  :class="[
                    item.align === 'center' ? 'is-center' : '',
                    item.align === 'right' ? 'is-right' : '',
                    item.column.showOverflowTooltip ? 'is-ellipsis' : '',
                  ]"
                >
                  <PreviewCell :column="item.config" :row="sample" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="column-preview-empty">
          还没有表格列，添加后这里会实时预览表头与单元格
        </div>
      </div>
    </div>

    <ColumnProbeDialog
      v-model="probeVisible"
      :columns="modelValue"
      :endpoint="endpoint"
      :paged="paged"
      @add="handleProbeAdd"
      @sample="handleProbeSample"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, defineComponent, ref, watch, type PropType } from 'vue'
import { ArrowRight, WarningFilled } from '@element-plus/icons-vue'
import DictTypePicker from '@cornerstone/core/components/DictTypePicker.vue'
import { renderCell } from '@cornerstone/core/components/ConfigurableList/renderers'
import { resolveColumnAlign } from '@cornerstone/core/components/ConfigurableList/columnAlign'
import type {
  ListColumnConfig,
  ListColumnType,
} from '@cornerstone/core/components/ConfigurableList/types'
import { useDictStore } from '@cornerstone/core/stores/dict'
import KeyValueEditor from './KeyValueEditor.vue'
import ColumnProbeDialog from './ColumnProbeDialog.vue'
import TableEditorShell from './TableEditorShell.vue'
import {
  COLUMN_AGGREGATE_OPTIONS,
  COLUMN_ALIGN_OPTIONS,
  COLUMN_FIXED_OPTIONS,
  COLUMN_SENSITIVE_DISPLAY_OPTIONS,
  COLUMN_TYPE_OPTIONS,
  TAG_COLOR_OPTIONS,
  rendererChoices,
  type ColumnRow,
  type KeyValuePair,
} from './types'

const modelValue = defineModel<ColumnRow[]>({ required: true })

/** 接口探针需要的上下文：当前配置的分页接口与取数模式（来自编辑弹窗的基本信息 / 页面配置） */
withDefaults(defineProps<{ endpoint?: string; paged?: boolean }>(), {
  endpoint: '',
  paged: true,
})

const dictStore = useDictStore()
const probeVisible = ref(false)
/** 页面预览折叠条：默认收起，想看再展开（每页签实例各自记状态） */
const previewOpen = ref(false)
/** 接口样本行：取到后预览改用真实数据；未取到前用内置示例数据 */
const sampleRow = ref<Record<string, unknown> | null>(null)
const hasSample = computed(() => Boolean(sampleRow.value))

/** 底座内置渲染器 + 已装配业务模块经 registerListRenderer 登记的渲染器;未装配的模块不出现在候选里 */
const rendererOptions = computed(() => rendererChoices())

/* ---------------- 预览：行渲染复用真实列表渲染器 ---------------- */

/**
 * 预览单元格：直接复用 ConfigurableList 的 renderCell，
 * 保证预览里的字典标签、值映射、空值文案等与保存后的真实页面一致。
 * 需要运行时上下文的渲染器（如机构名）在预览里给一个占位实现。
 */
const PreviewCell = defineComponent({
  name: 'ColumnPreviewCell',
  props: {
    column: { type: Object as PropType<ListColumnConfig>, required: true },
    row: { type: Object as PropType<Record<string, any>>, required: true },
  },
  setup(cellProps) {
    return () =>
      renderCell(cellProps.column, cellProps.row, {
        formatInstitution: (id) => (id ? `机构 #${id}` : '总部校区'),
      })
  },
})

/** 行对象 → 稳定键，仅用于列表渲染，不写进配置 JSON */
let nextRowKey = 1
const rowKeys = new WeakMap<object, number>()

function rowKeyOf(row: ColumnRow) {
  let key = rowKeys.get(row)
  if (key === undefined) {
    key = nextRowKey++
    rowKeys.set(row, key)
  }
  return key
}

function trimOrUndefined(value?: string) {
  const text = value?.trim()
  return text ? text : undefined
}

function pairsToRecord(pairs?: KeyValuePair[]) {
  const entries = (pairs ?? [])
    .map((item) => [item.key?.trim(), item.value ?? ''] as const)
    .filter(([key]) => Boolean(key))
  return entries.length
    ? Object.fromEntries(entries.map(([key, value]) => [key as string, value]))
    : undefined
}

/** ColumnRow → ListColumnConfig，供预览复用真实渲染器 */
function toPreviewConfig(column: ColumnRow): ListColumnConfig {
  return {
    prop: column.prop?.trim() ?? '',
    label: column.label?.trim() || '（未命名列）',
    type: (column.type || 'text') as ListColumnType,
    width: column.width ?? undefined,
    minWidth: column.minWidth ?? undefined,
    fixed: column.fixed === 'left' || column.fixed === 'right' ? column.fixed : undefined,
    align:
      column.align === 'center' || column.align === 'right' || column.align === 'left'
        ? column.align
        : undefined,
    sortable: column.sortable === true,
    showOverflowTooltip: column.showOverflowTooltip === true,
    dictType: trimOrUndefined(column.dictType),
    tagTypeMap: pairsToRecord(column.tagTypeMap),
    trueLabel: trimOrUndefined(column.trueLabel),
    falseLabel: trimOrUndefined(column.falseLabel),
    valueMap: pairsToRecord(column.valueMap),
    options: optionsToPreview(column.options),
    optionsLoader: trimOrUndefined(column.optionsLoader),
    emptyText: trimOrUndefined(column.emptyText),
    renderer: trimOrUndefined(column.renderer),
    aggregate:
      column.aggregate === 'sum' || column.aggregate === 'avg' ? column.aggregate : undefined,
  }
}

/** key-value 行 → 预览渲染的选项映射 [{label,value}]，与 columnsToJson 落盘同形状 */
function optionsToPreview(pairs?: KeyValuePair[]) {
  const cleaned = (pairs ?? []).filter((item) => item.key.trim())
  if (cleaned.length === 0) {
    return undefined
  }
  return cleaned.map((item) => ({ label: item.value, value: item.key.trim() }))
}

function previewWidthOf(column: ColumnRow) {
  const width = Number(column.width)
  if (Number.isFinite(width) && width > 0) {
    return width
  }
  const minWidth = Number(column.minWidth)
  if (Number.isFinite(minWidth) && minWidth > 0) {
    return minWidth
  }
  return 120
}

const previewItems = computed(() =>
  modelValue.value.map((column) => {
    const config = toPreviewConfig(column)
    return {
      key: rowKeyOf(column),
      column,
      config,
      // 预览与真实列表同口径：显式 align 优先，否则按类型/数值 renderer 自动推导
      align: resolveColumnAlign(config),
      width: previewWidthOf(column),
    }
  })
)

const previewTableWidth = computed(() => {
  const total = previewItems.value.reduce((sum, item) => sum + item.width, 0)
  return `${Math.max(total, 480)}px`
})

/** 没有接口样本时生成两行示例数据：第一行展示正常值，第二行在有 emptyText 时展示空值文案 */
const previewRows = computed<Record<string, unknown>[]>(() => {
  if (sampleRow.value) {
    return [sampleRow.value]
  }
  return [0, 1].map((index) => buildSyntheticRow(index))
})

function buildSyntheticRow(index: number) {
  const row: Record<string, unknown> = {}
  for (const column of modelValue.value) {
    const prop = column.prop?.trim()
    if (!prop) {
      continue
    }
    row[prop] = syntheticValue(column, index)
  }
  return row
}

function syntheticValue(column: ColumnRow, index: number): unknown {
  // 配了空值文案时，第二行留空专门展示空值效果
  if (index === 1 && column.emptyText?.trim()) {
    return column.type === 'tags' ? [] : null
  }
  if (column.renderer === 'amountCurrency') {
    return index === 0 ? 1234.5 : 880
  }
  if (column.renderer === 'phoneLink') {
    return index === 0 ? '13800000001' : '13800000002'
  }
  if (column.renderer === 'institutionName') {
    return '总部校区'
  }
  switch (column.type) {
    case 'dict': {
      const mappedKeys = (column.tagTypeMap ?? [])
        .map((item) => item.key?.trim())
        .filter((key): key is string => Boolean(key))
      if (mappedKeys.length) {
        return mappedKeys[index % mappedKeys.length]
      }
      if (column.dictType === 'common_status') {
        return ['active', 'disabled'][index] ?? 'active'
      }
      const options = column.dictType ? dictStore.optionsOf(column.dictType.trim()) : []
      if (options.length) {
        return options[index % options.length]?.itemValue ?? ''
      }
      return index === 0 ? '示例值' : '示例值二'
    }
    case 'boolean':
      return index === 0
    case 'tags':
      return index === 0 ? ['标签一', '标签二'] : ['标签一']
    case 'map': {
      const mappedKeys = (column.valueMap ?? [])
        .map((item) => item.key?.trim())
        .filter((key): key is string => Boolean(key))
      if (mappedKeys.length) {
        return mappedKeys[index % mappedKeys.length]
      }
      return index === 0 ? 'A' : 'B'
    }
    case 'datetime':
      return index === 0 ? '2025-03-12 09:24:00' : '2025-04-08 14:10:00'
    default:
      return index === 0 ? '示例内容' : '示例内容二'
  }
}

/** 字典列配置变化时预热字典缓存，预览才能显示中文标签 */
watch(
  () =>
    modelValue.value
      .filter((column) => column.type === 'dict')
      .map((column) => column.dictType?.trim() ?? '')
      .filter(Boolean)
      .join(','),
  (joined) => {
    const codes = joined ? joined.split(',') : []
    if (codes.length) {
      void dictStore.ensureLoaded(codes).catch(() => undefined)
    }
  },
  { immediate: true }
)

/* ---------------- 校验：只做提示，不拦保存（后端另有校验） ---------------- */

const duplicateProps = computed(() => {
  const counts = new Map<string, number>()
  for (const column of modelValue.value) {
    const prop = column.prop?.trim()
    if (!prop) {
      continue
    }
    counts.set(prop, (counts.get(prop) ?? 0) + 1)
  }
  return new Set(
    [...counts.entries()].filter(([, count]) => count > 1).map(([prop]) => prop)
  )
})

function issuesOf(column: ColumnRow) {
  const issues: string[] = []
  if (!column.label?.trim()) {
    issues.push('未填列标题 label')
  }
  if (!column.prop?.trim()) {
    issues.push('未填字段名 prop')
  } else if (duplicateProps.value.has(column.prop.trim())) {
    issues.push('字段名 prop 重复')
  }
  if (column.width && column.minWidth) {
    issues.push('width 与 minWidth 同时填写，建议只填其一')
  }
  if (column.type === 'dict' && !column.dictType?.trim()) {
    issues.push('字典列未选字典类型 dictType')
  }
  if (column.type === 'map' && !(column.valueMap ?? []).some((item) => item.key?.trim())) {
    issues.push('映射列未配置值映射 valueMap')
  }
  if (
    column.type === 'options' &&
    !(column.options ?? []).some((item) => item.key?.trim()) &&
    !column.optionsLoader?.trim()
  ) {
    issues.push('选项映射列未配置数据源 optionsLoader 或静态选项 options')
  }
  return issues
}

const issueColumnCount = computed(
  () => modelValue.value.filter((column) => issuesOf(column).length > 0).length
)

/** 「更多」徽标计数：展开行里已配置的项数，便于一眼看出哪些列配过高级项 */
function advancedCount(column: ColumnRow) {
  let count = 0
  if (column.emptyText?.trim()) {
    count++
  }
  if (column.aggregate) {
    count++
  }
  if (column.sensitiveDisplay?.trim()) {
    count++
  }
  if (column.renderer?.trim()) {
    count++
  }
  if (column.type === 'dict') {
    if (column.dictType?.trim()) {
      count++
    }
    if ((column.tagTypeMap ?? []).some((item) => item.key?.trim())) {
      count++
    }
  }
  if (column.type === 'map') {
    if ((column.valueMap ?? []).some((item) => item.key?.trim())) {
      count++
    }
    if ((column.tagTypeMap ?? []).some((item) => item.key?.trim())) {
      count++
    }
  }
  if (column.type === 'boolean') {
    if (column.trueLabel?.trim()) {
      count++
    }
    if (column.falseLabel?.trim()) {
      count++
    }
  }
  return count
}

/* ---------------- 展开行控制 ---------------- */

const shellRef = ref<{
  toggleRowExpansion: (row: ColumnRow, expanded?: boolean) => void
} | null>(null)

/** 当前已展开的行对象集合；行对象被整组替换时自动清掉失效引用 */
const expandedRows = ref<Set<ColumnRow>>(new Set())

const allExpanded = computed(
  () =>
    modelValue.value.length > 0 &&
    modelValue.value.every((row) => expandedRows.value.has(row))
)

function toggleExpand(row: ColumnRow) {
  shellRef.value?.toggleRowExpansion(row)
}

function handleExpandChange(row: Record<string, any>, expanded: boolean) {
  // 表格里的行就是 ColumnRow 对象本身，这里只做类型收窄
  const column = row as ColumnRow
  const next = new Set(expandedRows.value)
  if (expanded) {
    next.add(column)
  } else {
    next.delete(column)
  }
  expandedRows.value = next
}

function toggleAllExpand() {
  const expand = !allExpanded.value
  for (const row of modelValue.value) {
    if (expandedRows.value.has(row) !== expand) {
      shellRef.value?.toggleRowExpansion(row, expand)
    }
  }
}

watch(
  () => modelValue.value,
  (rows) => {
    if (!expandedRows.value.size) {
      return
    }
    const next = new Set<ColumnRow>()
    for (const row of rows) {
      if (expandedRows.value.has(row)) {
        next.add(row)
      }
    }
    expandedRows.value = next
  }
)

/* ---------------- 探针补列与样本 ---------------- */

/** 探针补列：按 prop 去重，序号顺序就是追加顺序 */
function handleProbeAdd(rows: ColumnRow[]) {
  const existing = new Set(
    modelValue.value.map((row) => row.prop?.trim()).filter((prop): prop is string => Boolean(prop))
  )
  for (const row of rows) {
    const prop = row.prop?.trim()
    if (!prop || existing.has(prop)) {
      continue
    }
    existing.add(prop)
    modelValue.value.push(row)
  }
}

/** 探针取到样本后同步给预览区，用真实数据渲染单元格 */
function handleProbeSample(row: Record<string, unknown>) {
  sampleRow.value = row
}

function createRow(): ColumnRow {
  return {
    prop: '',
    label: '',
    type: 'text',
    width: null,
    minWidth: null,
    fixed: '',
    align: '',
    sortable: false,
    showOverflowTooltip: false,
    aggregate: '',
    dictType: '',
    tagTypeMap: [],
    trueLabel: '',
    falseLabel: '',
    valueMap: [],
    options: [],
    optionsLoader: '',
    emptyText: '',
    renderer: '',
  }
}
</script>

<style scoped src="./editor.css"></style>
