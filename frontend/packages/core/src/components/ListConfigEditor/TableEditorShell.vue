<template>
  <div class="table-editor-wrap">
    <!--
      row-key 必须给：el-table 对 data 是 deep watch，输入任何字符都会走一次 setData；
      没有 row-key 时 setData 会把已展开行清空，表现为"点展开内容就自动收起"。
      配置行没有业务 id，用 WeakMap 按行对象发一个稳定键，不写进配置 JSON。
    -->
    <el-table
      ref="tableRef"
      :data="modelValue"
      :row-key="rowKeyOf"
      border
      size="small"
      class="table-editor"
      @expand-change="onExpandChange"
    >
      <!-- 展开行:高级属性放在这里,默认收起,主表保持紧凑 -->
      <el-table-column type="expand" width="36" class-name="te-expand-col">
        <template #default="{ row }">
          <div class="te-expand-body">
            <slot name="expand" :row="row" />
          </div>
        </template>
      </el-table-column>

      <!-- 序号:输入目标位置,回车/失焦后整行移动到该位置;序号本身由数组顺序实时算,不进配置 -->
      <el-table-column label="序号" width="68" class-name="te-sort-col">
        <template #default="{ row, $index }">
          <el-input-number
            :model-value="$index + 1"
            size="small"
            :min="1"
            :max="modelValue.length"
            :step="1"
            :precision="0"
            :controls="false"
            :value-on-clear="$index + 1"
            title="输入目标位置，回车或失焦后移动到该行"
            @change="moveToIndex(row, $event)"
          />
        </template>
      </el-table-column>

      <!-- 主列(由使用者传入) -->
      <slot />

      <!-- 行操作:复制 / 删除(顺序由左侧序号控制) -->
      <el-table-column label="操作" width="90" fixed="right" class-name="te-ops-col">
        <template #default="{ row }">
          <div class="te-ops">
            <el-button text size="small" title="复制这一行" @click="duplicate(row)">复制</el-button>
            <el-button text type="danger" size="small" title="删除" @click="remove(row)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <div class="te-footer">
      <el-button size="small" type="primary" plain @click="add">
        <el-icon class="te-add-icon"><Plus /></el-icon>{{ addLabel }}
      </el-button>
      <slot name="footer-actions" />
      <slot name="tip" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Delete, Plus } from '@element-plus/icons-vue'
import type { TableInstance } from 'element-plus'

/**
 * 通用表格编辑器壳:一行一条配置,主属性直接以表格行内控件编辑(对齐、紧凑),
 * 次要属性放进「展开行」,行操作(复制/删除/添加)统一在此处理。
 * 使用者通过默认插槽传入若干 el-table-column(绑 row 字段),通过 #expand 传入展开行内容。
 */

/** 新增一行时的初始值工厂(由使用者提供,保证每类配置的默认字段齐全) */
const props = withDefaults(
  defineProps<{
    createRow: () => Record<string, any>
    /** 底部新增按钮文案,缺省「添加一行」 */
    addLabel?: string
  }>(),
  { addLabel: '添加一行' }
)

const emit = defineEmits<{
  /** 展开行变化:第二项统一归一为「当前行是否展开」 */
  'expand-change': [row: Record<string, any>, expanded: boolean]
}>()

const modelValue = defineModel<Record<string, any>[]>({ required: true })

const tableRef = ref<TableInstance>()

/**
 * el-table 的 expand-change 对展开行回传的是「已展开行数组」,对树表回传的是布尔值;
 * 这里统一归一成布尔再往外发,使用方不用关心 Element Plus 的内部口径。
 */
function onExpandChange(row: Record<string, any>, expanded: boolean | Record<string, any>[]) {
  const isExpanded = Array.isArray(expanded) ? expanded.includes(row) : expanded
  emit('expand-change', row, isExpanded)
}

/** 供使用方从表格外部(如「更多」按钮)展开或收起某一行 */
function toggleRowExpansion(row: Record<string, any>, expanded?: boolean) {
  tableRef.value?.toggleRowExpansion(row, expanded)
}

defineExpose({ toggleRowExpansion })

/**
 * 行对象 → 稳定键。WeakMap 不持有行对象的强引用，dialog 关闭后随行对象一起回收；
 * 键只用于 el-table 内部识别行，绝不参与序列化。
 */
let nextRowKey = 1
const rowKeys = new WeakMap<object, number>()

function rowKeyOf(row: Record<string, any>) {
  let key = rowKeys.get(row)
  if (key === undefined) {
    key = nextRowKey++
    rowKeys.set(row, key)
  }
  return key
}

function add() {
  modelValue.value.push(props.createRow())
}

function duplicate(row: Record<string, any>) {
  const index = modelValue.value.indexOf(row)
  if (index < 0) {
    return
  }
  // 行结构是可 JSON 化的纯数据,深拷贝一份作为副本
  const copy = JSON.parse(JSON.stringify(row)) as Record<string, any>
  modelValue.value.splice(index + 1, 0, copy)
}

function remove(row: Record<string, any>) {
  const index = modelValue.value.indexOf(row)
  if (index >= 0) {
    modelValue.value.splice(index, 1)
  }
}

/** 输入目标位置后移动整行：值会被夹在 1..N，序号始终连续 */
function moveToIndex(row: Record<string, any>, value: number | null | undefined) {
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
</script>

<style scoped src="./editor.css"></style>
