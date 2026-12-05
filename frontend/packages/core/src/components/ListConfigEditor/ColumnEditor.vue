<template>
  <TableEditorShell v-model="modelValue" :create-row="createRow" class="te-col-editor">
    <!-- 主列:字段名 / 标题 / 渲染类型 / 宽度 —— 一行一条,上下对齐方便对比 -->
    <el-table-column prop="prop" label="数据字段名 prop" width="150">
      <template #default="{ row }">
        <el-input v-model="row.prop" size="small" placeholder="如 username" />
      </template>
    </el-table-column>

    <el-table-column prop="label" label="列标题 label" width="130">
      <template #default="{ row }">
        <el-input v-model="row.label" size="small" placeholder="如 账号" />
      </template>
    </el-table-column>

    <el-table-column prop="type" label="渲染类型 type" width="150">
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

    <el-table-column prop="width" label="宽度 width" width="100">
      <template #default="{ row }">
        <el-input-number
          v-model="row.width"
          size="small"
          :min="0"
          :controls="false"
          placeholder="自适应"
        />
      </template>
    </el-table-column>

    <el-table-column prop="minWidth" label="最小宽" width="90">
      <template #default="{ row }">
        <el-input-number
          v-model="row.minWidth"
          size="small"
          :min="0"
          :controls="false"
          placeholder="自适应"
        />
      </template>
    </el-table-column>

    <el-table-column prop="fixed" label="固定列" width="110">
      <template #default="{ row }">
        <el-select v-model="row.fixed" size="small" placeholder="不固定">
          <el-option
            v-for="opt in COLUMN_FIXED_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="align" label="对齐" width="100">
      <template #default="{ row }">
        <el-select v-model="row.align" size="small" placeholder="left(默认)">
          <el-option
            v-for="opt in COLUMN_ALIGN_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <!-- 展开行:跟类型相关的次要属性 -->
    <template #expand="{ row }">
      <div class="te-expand-grid">
        <el-form-item label="可点表头排序(服务端排序,字段须在后端白名单内)">
          <el-switch v-model="row.sortable" />
        </el-form-item>

        <el-form-item label="超出省略(内容过长显示…+悬浮全文)">
          <el-switch v-model="row.showOverflowTooltip" />
        </el-form-item>

        <el-form-item label="表尾统计(按当前筛选条件统计全部记录,非本页累加)">
          <el-select v-model="row.aggregate" size="small" placeholder="不统计(默认)">
            <el-option
              v-for="opt in COLUMN_AGGREGATE_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>

        <template v-if="row.type === 'dict'">
          <el-form-item label="字典类型 dictType">
            <el-input v-model="row.dictType" size="small" placeholder="如 common_status" />
          </el-form-item>
          <el-form-item label="标签颜色 tagTypeMap" class="full-span">
            <KeyValueEditor
              v-model="row.tagTypeMap"
              key-placeholder="值,如 active"
              value-placeholder="颜色,如 success"
              :value-options="TAG_COLOR_OPTIONS"
            />
          </el-form-item>
        </template>

        <template v-if="row.type === 'boolean'">
          <el-form-item label="「是」文案 trueLabel">
            <el-input v-model="row.trueLabel" size="small" placeholder="默认 是" />
          </el-form-item>
          <el-form-item label="「否」文案 falseLabel">
            <el-input v-model="row.falseLabel" size="small" placeholder="默认 否" />
          </el-form-item>
        </template>

        <el-form-item v-if="row.type === 'map'" label="值映射 valueMap" class="full-span">
          <KeyValueEditor
            v-model="row.valueMap"
            key-placeholder="后端值,如 auth"
            value-placeholder="显示文案,如 认证"
          />
        </el-form-item>

        <el-form-item label="自定义渲染器 renderer">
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
        </el-form-item>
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

    <template #tip>
      <span class="block-tip">
        prop 必须与后端返回的字段名一致;label 是表头中文。「对齐」只管数据格(表头全站居中):
        人数、时长、容量、排序号这类要比大小/求和的量值选 right,id 与手机号等标识符保持默认。查看
        <a href="https://element-plus.org/zh-CN/component/table.html" target="_blank" rel="noopener"
          >表格文档 ↗</a
        >
      </span>
    </template>
  </TableEditorShell>

  <ColumnProbeDialog
    v-model="probeVisible"
    :columns="modelValue"
    :endpoint="endpoint"
    :paged="paged"
    @add="handleProbeAdd"
  />
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import KeyValueEditor from './KeyValueEditor.vue'
import TableEditorShell from './TableEditorShell.vue'
import ColumnProbeDialog from './ColumnProbeDialog.vue'
import {
  COLUMN_AGGREGATE_OPTIONS,
  COLUMN_ALIGN_OPTIONS,
  COLUMN_FIXED_OPTIONS,
  COLUMN_TYPE_OPTIONS,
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
  }
}

const TAG_COLOR_OPTIONS = [
  { value: 'primary', label: 'primary(蓝色)' },
  { value: 'success', label: 'success(绿色)' },
  { value: 'warning', label: 'warning(橙色)' },
  { value: 'info', label: 'info(灰色)' },
  { value: 'danger', label: 'danger(红色)' },
]
</script>

<style scoped src="./editor.css"></style>
