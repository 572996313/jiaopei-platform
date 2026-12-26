<template>
  <TableEditorShell v-model="modelValue" :create-row="createRow">
    <el-table-column prop="field" label="查询参数名 field" min-width="150">
      <template #default="{ row }">
        <el-input v-model="row.field" size="small" placeholder="如 username" />
      </template>
    </el-table-column>

    <el-table-column prop="label" label="标签 label" min-width="110">
      <template #default="{ row }">
        <el-input v-model="row.label" size="small" placeholder="如 账号" />
      </template>
    </el-table-column>

    <el-table-column prop="type" label="控件类型 type" width="160">
      <template #default="{ row }">
        <el-select v-model="row.type" size="small" filterable>
          <el-option
            v-for="opt in QUERY_TYPE_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="operator" label="操作符 operator" width="190">
      <template #default="{ row }">
        <el-select
          :model-value="row.operator || 'eq'"
          size="small"
          @update:model-value="(value: string) => (row.operator = value)"
        >
          <el-option
            v-for="opt in QUERY_OPERATOR_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
      </template>
    </el-table-column>

    <el-table-column prop="modelKey" label="模型键 modelKey" min-width="140">
      <template #default="{ row }">
        <el-input
          v-model="row.modelKey"
          size="small"
          placeholder="留空=同 field；同一字段配多条时必填"
        />
      </template>
    </el-table-column>

    <el-table-column prop="placeholder" label="占位提示" min-width="140">
      <template #default="{ row }">
        <el-input v-model="row.placeholder" size="small" placeholder="框内灰色提示" />
      </template>
    </el-table-column>

    <template #expand="{ row }">
      <div class="te-expand-grid">
        <el-form-item label="默认值 defaultValue">
          <el-input v-model="row.defaultValue" size="small" placeholder="进入页面默认带上的值" />
        </el-form-item>

        <el-form-item v-if="row.field.trim() === 'keyword'" label="关键字匹配字段 keywordFields" class="full-span">
          <el-select
            :model-value="row.keywordFields ?? []"
            size="small"
            multiple
            filterable
            allow-create
            default-first-option
            placeholder="留空=后端声明的全部候选字段；输入字段名后回车"
            @update:model-value="(value: string[]) => (row.keywordFields = value)"
          />
          <div class="education-context-text">
            只能选后端实体标注 keyword=true 的字段；运行期会再校验，越界返回 400。
          </div>
        </el-form-item>

        <template v-if="row.type === 'dict-select'">
          <el-form-item label="字典类型 dictType">
            <DictTypePicker v-model="row.dictType" size="small" />
          </el-form-item>
        </template>

        <template v-if="row.type === 'daterange' || row.type === 'datetimerange'">
          <el-form-item label="区间结束参数 fieldEnd">
            <el-input v-model="row.fieldEnd" size="small" placeholder="如 createdTo" />
          </el-form-item>
          <el-form-item label="传值格式 valueFormat">
            <el-input
              v-model="row.valueFormat"
              size="small"
              placeholder="缺省 YYYY-MM-DD / YYYY-MM-DD HH:mm:ss；后端要 ISO 时填 YYYY-MM-DDTHH:mm:ss"
            />
          </el-form-item>
        </template>

        <template v-if="row.type === 'select'">
          <el-form-item label="选项来源" class="full-span">
            <el-radio-group
              :model-value="modeOf(row)"
              @update:model-value="setMode(row, $event as string)"
            >
              <el-radio value="options">手填选项</el-radio>
              <el-radio value="loader">用现成数据源(optionsLoader)</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item
            v-if="modeOf(row) === 'loader'"
            label="数据源 optionsLoader"
            class="full-span"
          >
            <el-select
              v-model="row.optionsLoader"
              size="small"
              clearable
              filterable
              allow-create
              default-first-option
              placeholder="选择底座数据源,或输入已配置的业务数据源编码"
            >
              <el-option
                v-for="opt in OPTIONS_LOADER_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-else label="静态选项 options" class="full-span">
            <KeyValueEditor
              v-model="row.options"
              key-placeholder="选项值,如 active"
              value-placeholder="显示文案,如 启用"
            />
          </el-form-item>
        </template>
      </div>
    </template>
  </TableEditorShell>
</template>

<script setup lang="ts">
import DictTypePicker from '@cornerstone/core/components/DictTypePicker.vue'
import KeyValueEditor from './KeyValueEditor.vue'
import TableEditorShell from './TableEditorShell.vue'
import {
  OPTIONS_LOADER_OPTIONS,
  QUERY_OPERATOR_OPTIONS,
  QUERY_TYPE_OPTIONS,
  type QueryRow,
} from './types'

const modelValue = defineModel<QueryRow[]>({ required: true })

function createRow(): QueryRow {
  return {
    field: '',
    label: '',
    type: 'input',
    operator: 'eq',
    options: [],
  }
}

/** 读当前「选项来源」:有静态选项行视为手填模式,否则视为数据源模式 */
function modeOf(row: QueryRow): 'options' | 'loader' {
  return (row.options ?? []).length > 0 ? 'options' : 'loader'
}

/** 切换选项来源,清空另一侧,避免同时提交冲突(后端要求二选一) */
function setMode(row: QueryRow, mode: string) {
  if (mode === 'options') {
    row.optionsLoader = undefined
    if (!row.options) {
      row.options = []
    }
  } else {
    row.options = []
    if (!row.optionsLoader) {
      row.optionsLoader = ''
    }
  }
}
</script>

<style scoped src="./editor.css"></style>
