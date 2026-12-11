<template>
  <div class="column-editor">
    <!-- 左:列清单。每一行就是这一列的“列头”,常用状态直接可见 -->
    <aside class="column-list">
      <div class="column-list-head">
        <span class="column-list-title">列清单</span>
        <span class="field-hint">{{ modelValue.length }} 列</span>
      </div>

      <div v-if="modelValue.length" class="column-list-body">
        <div
          v-for="(row, index) in modelValue"
          :key="rowKeyOf(row)"
          class="column-item"
          :class="{ 'is-active': row === selected }"
          @click="selectRow(row)"
        >
          <el-input-number
            class="column-order-input"
            :model-value="index + 1"
            size="small"
            :min="1"
            :max="modelValue.length"
            :step="1"
            :precision="0"
            :controls="false"
            :value-on-clear="index + 1"
            title="输入目标位置，回车或失焦后移动到该行"
            @change="moveToIndex(row, $event)"
          />

          <div class="column-item-main">
            <div class="column-item-title">{{ row.label || row.prop || '未命名列' }}</div>
            <div class="column-item-meta">
              <el-tag size="small" effect="plain">{{ typeLabel(row.type) }}</el-tag>
              <span class="column-item-prop">{{ row.prop || '未填字段名' }}</span>
            </div>
            <div v-if="hasFlags(row)" class="column-item-flags">
              <span v-if="row.sortable" class="column-item-flag">排序</span>
              <span v-if="row.aggregate" class="column-item-flag">
                {{ row.aggregate === 'sum' ? '合计' : '平均' }}
              </span>
              <span v-if="row.fixed" class="column-item-flag">
                {{ row.fixed === 'left' ? '左固定' : '右固定' }}
              </span>
              <span v-if="row.renderer" class="column-item-flag">自定义渲染</span>
            </div>
          </div>

          <div class="column-item-ops" @click.stop>
            <el-button text size="small" title="复制这一列" @click="duplicate(row)">复制</el-button>
            <el-button text type="danger" size="small" title="删除这一列" @click="remove(row)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </div>
        </div>
      </div>

      <div v-else class="column-list-empty">
        <span class="field-hint">还没有表格列</span>
      </div>

      <div class="column-list-footer">
        <el-button size="small" type="primary" plain @click="add">
          <el-icon class="te-add-icon"><Plus /></el-icon>添加列
        </el-button>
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
      </div>
    </aside>

    <!-- 右:当前列的完整设置。常用项全部平铺,类型相关项跟着类型出现 -->
    <section v-if="selected" class="column-detail">
      <div class="column-detail-head">
        <div class="column-detail-head-main">
          <div class="column-detail-title">
            列设置 · {{ selected.label || selected.prop || '未命名列' }}
          </div>
          <div class="field-hint">
            {{ selected.prop || '请填写字段名' }} · 第 {{ selectedIndex + 1 }} 列
          </div>
        </div>
        <el-tag size="small" effect="plain">{{ typeLabel(selected.type) }}</el-tag>
      </div>

      <div class="column-detail-body">
        <div class="detail-section">
          <div class="detail-section-title">基本</div>
          <div class="form-grid">
            <el-form-item label="列标题 label">
              <el-input v-model="selected.label" size="small" placeholder="如 账号" />
            </el-form-item>
            <el-form-item label="数据字段名 prop">
              <el-input v-model="selected.prop" size="small" placeholder="如 username" />
            </el-form-item>
            <el-form-item label="渲染类型 type">
              <el-select v-model="selected.type" size="small" filterable>
                <el-option
                  v-for="opt in COLUMN_TYPE_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="固定列 fixed">
              <el-select v-model="selected.fixed" size="small" placeholder="不固定">
                <el-option
                  v-for="opt in COLUMN_FIXED_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="宽度 width">
              <el-input-number
                v-model="selected.width"
                size="small"
                :min="0"
                :controls="false"
                placeholder="自适应"
              />
            </el-form-item>
            <el-form-item label="最小宽度 minWidth">
              <el-input-number
                v-model="selected.minWidth"
                size="small"
                :min="0"
                :controls="false"
                placeholder="自适应"
              />
            </el-form-item>
            <el-form-item label="对齐 align">
              <el-select v-model="selected.align" size="small" placeholder="left(默认)">
                <el-option
                  v-for="opt in COLUMN_ALIGN_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="field-hint">
            prop 必须与后端返回的字段名一致；label 是表头中文。对齐只管数据格，表头全站居中。
          </div>
        </div>

        <div class="detail-section">
          <div class="detail-section-title">显示与交互</div>
          <div class="form-grid">
            <el-form-item label="可点表头排序 sortable" class="toggle-item">
              <el-switch v-model="selected.sortable" />
              <span class="field-hint">服务端排序，字段须在后端白名单内</span>
            </el-form-item>
            <el-form-item label="超出省略 showOverflowTooltip" class="toggle-item">
              <el-switch v-model="selected.showOverflowTooltip" />
              <span class="field-hint">内容过长显示…，悬浮看全文</span>
            </el-form-item>
            <el-form-item label="空值文案 emptyText" class="full-span">
              <el-input v-model="selected.emptyText" size="small" placeholder="缺省 -" />
              <span class="field-hint">
                值为空（含空数组）时显示，如有效期的「长期」、业务类型的「未绑定」。
              </span>
            </el-form-item>
            <el-form-item label="表尾统计 aggregate" class="full-span">
              <el-select v-model="selected.aggregate" size="small" placeholder="不统计(默认)">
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
          </div>
        </div>

        <div v-if="hasTypeSettings(selected)" class="detail-section">
          <div class="detail-section-title">类型设置（{{ typeLabel(selected.type) }}）</div>
          <div class="form-grid">
            <template v-if="selected.type === 'dict'">
              <el-form-item label="字典类型 dictType">
                <DictTypePicker v-model="selected.dictType" size="small" />
              </el-form-item>
              <el-form-item label="标签颜色 tagTypeMap" class="full-span">
                <KeyValueEditor
                  v-model="selected.tagTypeMap"
                  key-placeholder="值,如 active"
                  value-placeholder="颜色,如 success"
                  :value-options="TAG_COLOR_OPTIONS"
                />
              </el-form-item>
            </template>

            <template v-else-if="selected.type === 'boolean'">
              <el-form-item label="「是」文案 trueLabel">
                <el-input v-model="selected.trueLabel" size="small" placeholder="默认 是" />
              </el-form-item>
              <el-form-item label="「否」文案 falseLabel">
                <el-input v-model="selected.falseLabel" size="small" placeholder="默认 否" />
              </el-form-item>
            </template>

            <template v-else-if="selected.type === 'map'">
              <el-form-item label="值映射 valueMap" class="full-span">
                <KeyValueEditor
                  v-model="selected.valueMap"
                  key-placeholder="后端值,如 auth"
                  value-placeholder="显示文案,如 认证"
                />
              </el-form-item>
              <el-form-item label="标签颜色 tagTypeMap" class="full-span">
                <KeyValueEditor
                  v-model="selected.tagTypeMap"
                  key-placeholder="后端值,如 admin"
                  value-placeholder="颜色,如 primary"
                  :value-options="TAG_COLOR_OPTIONS"
                />
                <span class="field-hint">可选；配了的值的显示成彩色标签，其余仍是纯文本。</span>
              </el-form-item>
            </template>

            <div v-else-if="selected.type === 'tags'" class="field-hint full-span">
              标签组要求后端返回数组；JSON 列由通用接口自动还原成数组后直接渲染。
            </div>
          </div>
        </div>

        <div class="detail-section">
          <div class="detail-section-title">高级</div>
          <div class="form-grid">
            <el-form-item label="自定义渲染器 renderer" class="full-span">
              <el-select
                v-model="selected.renderer"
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
          </div>
        </div>
      </div>
    </section>

    <section v-else class="column-detail column-detail-empty">
      <el-empty description="选择左侧一列开始配置" :image-size="72" />
    </section>
  </div>

  <ColumnProbeDialog
    v-model="probeVisible"
    :columns="modelValue"
    :endpoint="endpoint"
    :paged="paged"
    @add="handleProbeAdd"
  />
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Delete, Plus } from '@element-plus/icons-vue'
import DictTypePicker from '@cornerstone/core/components/DictTypePicker.vue'
import KeyValueEditor from './KeyValueEditor.vue'
import ColumnProbeDialog from './ColumnProbeDialog.vue'
import {
  COLUMN_AGGREGATE_OPTIONS,
  COLUMN_ALIGN_OPTIONS,
  COLUMN_FIXED_OPTIONS,
  COLUMN_TYPE_OPTIONS,
  TAG_COLOR_OPTIONS,
  rendererChoices,
  type ColumnRow,
} from './types'

const modelValue = defineModel<ColumnRow[]>({ required: true })

/** 接口探针需要的上下文：当前配置的分页接口与取数模式（来自编辑弹窗的基本信息 / 页面配置） */
withDefaults(defineProps<{ endpoint?: string; paged?: boolean }>(), {
  endpoint: '',
  paged: true,
})

const probeVisible = ref(false)

/** 当前选中的列。始终保存数组里的代理对象，左侧高亮与右侧表单共用同一份数据 */
const selected = ref<ColumnRow | null>(null)

const selectedIndex = computed(() =>
  selected.value ? modelValue.value.indexOf(selected.value) : -1
)

/**
 * 列清单/详情是同一份数据。配置从接口载入或整组替换时，旧选中对象已经不在数组里，
 * 自动回落到第一列，避免右侧编辑一个已经不存在的数据。
 */
watch(
  () => modelValue.value,
  (rows) => {
    if (!rows.length) {
      selected.value = null
      return
    }
    if (!selected.value || !rows.includes(selected.value)) {
      selected.value = rows[0] ?? null
    }
  },
  { immediate: true }
)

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

const TYPE_LABELS: Record<string, string> = {
  text: '文本',
  datetime: '日期',
  dict: '字典',
  boolean: '是否',
  tags: '标签组',
  map: '映射',
}

function typeLabel(value: string) {
  return TYPE_LABELS[value] ?? value ?? '文本'
}

function selectRow(row: ColumnRow) {
  selected.value = row
}

function hasFlags(row: ColumnRow) {
  return Boolean(row.sortable || row.aggregate || row.fixed || row.renderer)
}

function hasTypeSettings(row: ColumnRow) {
  return ['dict', 'boolean', 'tags', 'map'].includes(row.type)
}

function add() {
  modelValue.value.push(createRow())
  selected.value = modelValue.value[modelValue.value.length - 1] ?? null
}

function duplicate(row: ColumnRow) {
  const index = modelValue.value.indexOf(row)
  if (index < 0) {
    return
  }
  // 行结构是可 JSON 化的纯数据,深拷贝一份作为副本
  const copy = JSON.parse(JSON.stringify(row)) as ColumnRow
  modelValue.value.splice(index + 1, 0, copy)
  selected.value = modelValue.value[index + 1] ?? null
}

function remove(row: ColumnRow) {
  const index = modelValue.value.indexOf(row)
  if (index < 0) {
    return
  }
  const wasSelected = selected.value === row
  modelValue.value.splice(index, 1)
  if (wasSelected) {
    selected.value = modelValue.value[index] ?? modelValue.value[index - 1] ?? null
  }
}

/** 输入目标位置后移动整行：值会被夹在 1..N，序号始终连续 */
function moveToIndex(row: ColumnRow, value: number | null | undefined) {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return
  }
  const list = modelValue.value
  const from = list.indexOf(row)
  if (from < 0) {
    return
  }
  const to = Math.min(Math.max(Math.trunc(value), 1), list.length) - 1
  if (to === from) {
    return
  }
  const [item] = list.splice(from, 1)
  list.splice(to, 0, item)
}

/** 探针补列：按 prop 去重，序号顺序就是追加顺序 */
function handleProbeAdd(rows: ColumnRow[]) {
  const existing = new Set(
    modelValue.value.map((row) => row.prop?.trim()).filter((prop): prop is string => Boolean(prop))
  )
  const start = modelValue.value.length
  for (const row of rows) {
    const prop = row.prop?.trim()
    if (!prop || existing.has(prop)) {
      continue
    }
    existing.add(prop)
    modelValue.value.push(row)
  }
  if (modelValue.value.length > start) {
    selected.value = modelValue.value[start] ?? null
  }
}

/** 底座内置渲染器 + 已装配业务模块经 registerListRenderer 登记的渲染器;未装配的模块不出现在候选里 */
const rendererOptions = computed(() => rendererChoices())

function createRow(): ColumnRow {
  return {
    prop: '',
    label: '',
    type: 'text',
    width: null,
    minWidth: null,
    sortable: false,
    showOverflowTooltip: false,
    aggregate: '',
    tagTypeMap: [],
    valueMap: [],
    emptyText: '',
  }
}

</script>

<style scoped src="./editor.css"></style>
