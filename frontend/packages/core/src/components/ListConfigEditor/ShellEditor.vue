<template>
  <div class="editor-blocks">
    <!-- 页面壳 pageJson -->
    <div v-if="showPage" class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">页面设置</span>
        <span class="block-card-sub"
          >分页、多选、查询协议、默认排序与页面文案(页面标题取菜单名,不在此配置)</span
        >
      </div>
      <div class="form-grid">
        <div class="settings-section-title full-span">数据加载</div>
        <el-form-item label="分页模式 paged" class="full-span toggle-item">
          <el-switch v-model="page.paged" :disabled="page.tree" />
          <span class="field-hint"
            >开启=分页接口(PageResult);关闭=全量数组接口,不带分页参数、不显示分页器,
            表头排序仍走后端(sortField/sortOrder 随请求下发)。树表模式固定关闭分页。</span
          >
        </el-form-item>
        <el-form-item label="树表模式 tree" class="full-span toggle-item">
          <el-switch v-model="page.tree" />
          <span class="field-hint"
            >开启后接口直接返回嵌套 children 的数组,前端按层级渲染;分页固定关闭、表头排序不可用。勾选仍可用,但 Shift 连选/整格点击不生效。</span
          >
        </el-form-item>
        <template v-if="page.tree">
          <el-form-item label="子节点字段 childrenField" class="full-span">
            <el-input v-model="page.childrenField" placeholder="缺省 children" />
            <span class="field-hint">接口里嵌套子节点的字段名,缺省 children;不是这个字段名时必须配。</span>
          </el-form-item>
          <el-form-item label="默认展开 defaultExpandAll" class="full-span toggle-item">
            <el-switch v-model="page.defaultExpandAll" />
            <span class="field-hint">关闭后树默认收起,操作员按需展开。</span>
          </el-form-item>
        </template>
        <el-form-item label="查询协议 queryConditions" class="full-span toggle-item">
          <el-switch v-model="page.queryConditions" />
          <span class="field-hint"
            >开启后本次取数的所有筛选项(含等值)统一走 conditions JSON,时间区间拆成 gte/lte
            两条。只有后端分页接口已接入 QueryConditionSupport 或实体 @QueryField 注解才能打开,
            否则条件会被后端静默忽略(表现为「配了筛选不生效」)</span
          >
        </el-form-item>

        <div class="settings-section-title full-span">表格行为</div>
        <el-form-item label="可多选 selectable" class="full-span toggle-item">
          <el-switch v-model="page.selectable" />
          <span class="field-hint"
            >开启后表格左侧出现勾选框;工具栏的编辑/删除/启停都作用于勾选行 (编辑需恰好 1
            行;启停是「启用/停用」下拉;删除走批量通道)。批量删除还需在「操作」里 加一个
            actionType=batch-delete
            的工具栏动作。翻页/查询/刷新会清空勾选,不会误删当前不在屏上的记录</span
          >
        </el-form-item>
        <el-form-item label="行主键 rowKey" class="full-span">
          <el-input v-model="page.rowKey" placeholder="缺省 id；如文件是 fileId" />
          <span class="field-hint"
            >勾选、行内动作、批量删除、弹窗编辑都按这个字段取行标识。主键不叫 id
            的资源必须配，否则会按下标/错误字段认行。</span
          >
        </el-form-item>
        <el-form-item label="行展示字段 displayField" class="full-span">
          <el-input
            v-model="page.displayField"
            placeholder="缺省按 name/displayName/username/… 猜；如文件是 fileName"
          />
          <span class="field-hint"
            >删除/启停确认框里的「{name}」取这个字段；资源主展示字段不在默认猜测名单里时配。</span
          >
        </el-form-item>
        <el-form-item label="可勾选条件 selectableWhen" class="full-span">
          <div v-if="page.selectableWhen" class="rule-editor">
            <el-input
              v-model="page.selectableWhen.field"
              size="small"
              placeholder="字段，如 bizId"
              style="width: 220px"
            />
            <el-select
              v-model="page.selectableWhen.op"
              size="small"
              style="width: 170px"
              @change="onRuleOpChange"
            >
              <el-option
                v-for="opt in SELECTABLE_RULE_OPS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <el-input
              v-if="ruleNeedsValue(page.selectableWhen.op)"
              :model-value="ruleValueText()"
              size="small"
              placeholder="值；in/notIn 用逗号分隔"
              style="width: 240px"
              @update:model-value="setRuleValue"
            />
            <el-button text type="danger" size="small" @click="removeSelectableRule">
              移除
            </el-button>
          </div>
          <el-button v-else size="small" @click="addSelectableRule">添加条件</el-button>
          <span class="field-hint"
            >条件不成立的行不渲染勾选框，也不会被工具栏批量操作选中。例：已绑定业务数据不可勾选 →
            field=bizId，op=empty。</span
          >
        </el-form-item>
        <el-form-item label="默认排序 defaultSort" class="full-span toggle-item">
          <div class="sort-editor">
            <div v-for="(row, index) in sorts" :key="index" class="sort-row">
              <span class="sort-rank">{{ index + 1 }}</span>
              <el-select
                v-model="row.field"
                filterable
                placeholder="选择排序列"
                style="width: 300px"
              >
                <el-option
                  v-for="column in columnOptionsFor(index)"
                  :key="column.prop"
                  :label="`${column.label || column.prop}（${column.prop}）`"
                  :value="column.prop"
                />
              </el-select>
              <el-select v-model="row.order" style="width: 130px">
                <el-option value="desc" label="倒序 desc" />
                <el-option value="asc" label="正序 asc" />
              </el-select>
              <el-button text :disabled="index === 0" @click="moveSort(index, -1)">上移</el-button>
              <el-button text @click="removeSort(index)">删除</el-button>
            </div>
            <el-button :disabled="!hasAvailableColumn" @click="addSort">添加排序列</el-button>
            <span class="field-hint">
              按行顺序生效:第一行是主排序,后面是次级排序(如「状态 asc → 创建时间 desc」);最多 5
              列。只列出「表格列」里已勾选 sortable 且未被其他行占用的列,这些字段还必须在后端
              接口的排序白名单内,否则取数返回
              400(报错会列出可选字段)。留空则走后端实体注解/框架默认序。
            </span>
          </div>
        </el-form-item>

        <div class="settings-section-title full-span">页面文案</div>
        <el-form-item label="页面说明 description（收进「帮助」弹窗）" class="full-span">
          <el-input
            v-model="page.description"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 6 }"
            placeholder="只写「不看就会用错」或「改完怎么生效」的说明，可换行分段(选填)"
          />
        </el-form-item>
        <el-form-item label="空数据文案 emptyText" class="full-span">
          <el-input v-model="page.emptyText" placeholder="暂无数据" />
        </el-form-item>
      </div>
    </div>

    <!-- 弹窗壳 dialogJson -->
    <div v-if="showDialog" class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">默认弹窗（高级兜底）</span>
        <span class="block-card-sub"
          >动作卡片没有单独指定表单/标题/宽度时使用；单个动作的覆盖在「操作 → 对应卡片」里配</span
        >
      </div>
      <div class="form-grid">
        <el-form-item label="默认弹窗表单 formKey" class="full-span">
          <div class="form-key-row">
            <el-select
              v-model="dialog.formKey"
              size="small"
              filterable
              allow-create
              clearable
              :loading="formOptionLoading"
              placeholder="选择「列表弹窗」模式的表单，或直接输入 formKey"
              class="form-key-select"
              @focus="ensureFormOptions"
            >
              <el-option
                v-for="item in dialogFormOptions"
                :key="item.formKey"
                :label="`${item.formKey}（${item.formName}）`"
                :value="item.formKey"
              />
            </el-select>
            <el-button text type="primary" @click="openFormConfig">去表单配置维护</el-button>
          </div>
          <div class="field-hint">
            新增/编辑动作没有单独选表单时，使用这里的默认表单。字段与布局在「表单配置」中维护；留空表示继续使用旧的
            form_json。
          </div>
        </el-form-item>
        <el-form-item label="弹窗宽度 width">
          <el-input v-model="dialog.width" placeholder="如 680px" />
        </el-form-item>
        <el-form-item label="新增标题 createTitle">
          <el-input v-model="dialog.createTitle" placeholder="如 新增用户" />
        </el-form-item>
        <el-form-item label="编辑标题 editTitle">
          <el-input v-model="dialog.editTitle" placeholder="如 编辑用户" />
        </el-form-item>
        <el-form-item label="提交按钮文案 submitText">
          <el-input v-model="dialog.submitText" placeholder="保存" />
        </el-form-item>
        <el-form-item label="取消按钮文案 cancelText">
          <el-input v-model="dialog.cancelText" placeholder="取消" />
        </el-form-item>
        <div class="empty-item" />
        <el-form-item label="新增成功提示 createMessage">
          <el-input v-model="dialog.createMessage" placeholder="如 用户已创建" />
        </el-form-item>
        <el-form-item label="编辑成功提示 updateMessage">
          <el-input v-model="dialog.updateMessage" placeholder="如 用户已更新" />
        </el-form-item>
        <el-form-item label="提交后刷新列表">
          <el-switch v-model="dialog.reloadAfterSubmit" />
        </el-form-item>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { fetchFormConfigOptions } from '@cornerstone/core/api/system'
import type { FormConfigOption } from '@cornerstone/core/api/system'
import type { ColumnRow, DialogShellState, PageShellState } from './types'

const page = defineModel<PageShellState>('page', { required: true })
const dialog = defineModel<DialogShellState>('dialog', { required: true })
const router = useRouter()

const formOptions = ref<FormConfigOption[]>([])
const formOptionLoading = ref(false)
const formOptionLoaded = ref(false)

/** 树表必须全量取数:开启时自动关分页,避免保存出 tree+paged 的非法组合 */
watch(
  () => page.value.tree,
  (tree) => {
    if (tree) {
      page.value.paged = false
    }
  }
)

/** 弹窗下拉只列 mode=dialog 的表单；当前引用已停用时仍保留在列表里，避免回显空白 */
const dialogFormOptions = computed<FormConfigOption[]>(() => {
  const list = formOptions.value.filter((item) => item.mode === 'dialog')
  const current = dialog.value.formKey?.trim()
  if (current && !list.some((item) => item.formKey === current)) {
    return [
      {
        formKey: current,
        formName: '当前引用（不在启用列表）',
        mode: 'dialog',
        container: 'dialog',
      },
      ...list,
    ]
  }
  return list
})

async function ensureFormOptions() {
  if (formOptionLoaded.value || formOptionLoading.value) {
    return
  }
  formOptionLoading.value = true
  try {
    formOptions.value = await fetchFormConfigOptions()
    formOptionLoaded.value = true
  } catch {
    // 接口失败不阻断编辑器，下拉仍允许手输 formKey
  } finally {
    formOptionLoading.value = false
  }
}

function openFormConfig() {
  void router.push({ name: 'system-form-configs' })
}

onMounted(() => {
  void ensureFormOptions()
})

const props = defineProps<{
  /** 当前正在编辑的表格列:默认排序只能从已开 sortable 的列里选 */
  columns?: ColumnRow[]
  /** page=只渲染页面壳；dialog=只渲染默认弹窗；缺省两者都渲染 */
  mode?: 'all' | 'page' | 'dialog'
}>()

const showPage = computed(() => !props.mode || props.mode === 'all' || props.mode === 'page')
const showDialog = computed(() => !props.mode || props.mode === 'all' || props.mode === 'dialog')

const sortableColumns = computed(() =>
  (props.columns ?? []).filter((column) => column.sortable === true && column.prop.trim())
)

/** 默认排序行(最多 5 列,按顺序生效) */
const sorts = computed(() => page.value.sorts ?? [])

/** 可勾选条件的算子:与 ConfigurableCrudPage 的 compileRowRule 白名单一致 */
const SELECTABLE_RULE_OPS = [
  { value: 'eq', label: 'eq 等于' },
  { value: 'ne', label: 'ne 不等于' },
  { value: 'in', label: 'in 属于(数组)' },
  { value: 'notIn', label: 'notIn 不属于(数组)' },
  { value: 'empty', label: 'empty 为空' },
  { value: 'notEmpty', label: 'notEmpty 非空' },
  { value: 'truthy', label: 'truthy 为真' },
  { value: 'falsy', label: 'falsy 为假' },
]
const VALUE_OPS = new Set(['eq', 'ne', 'in', 'notIn'])

function ruleNeedsValue(op?: string) {
  return VALUE_OPS.has(op ?? '')
}

function addSelectableRule() {
  page.value.selectableWhen = { field: '', op: 'empty' }
}

function removeSelectableRule() {
  page.value.selectableWhen = undefined
}

/** 切换算子时清掉不再需要的值,避免 empty 规则里残留 value */
function onRuleOpChange(op: string) {
  const rule = page.value.selectableWhen
  if (rule && !VALUE_OPS.has(op)) {
    delete rule.value
  }
}

/** 数组值在输入框里用逗号分隔展示 */
function ruleValueText() {
  const value = page.value.selectableWhen?.value
  if (Array.isArray(value)) {
    return value.join(',')
  }
  return value == null ? '' : String(value)
}

function setRuleValue(text: string) {
  const rule = page.value.selectableWhen
  if (!rule) {
    return
  }
  if (rule.op === 'in' || rule.op === 'notIn') {
    rule.value = text
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean)
  } else {
    rule.value = text
  }
}

/** 同一列不能重复选:当前行可选 = 可排序列 - 其它行已占用的列 */
function columnOptionsFor(index: number) {
  const used = new Set(
    sorts.value
      .filter((_, rowIndex) => rowIndex !== index)
      .map((row) => row.field)
      .filter(Boolean)
  )
  return sortableColumns.value.filter((column) => !used.has(column.prop))
}

const hasAvailableColumn = computed(() => {
  if (sorts.value.length >= 5) {
    return false
  }
  const used = new Set(sorts.value.map((row) => row.field))
  return sortableColumns.value.some((column) => !used.has(column.prop))
})

function addSort() {
  if (!page.value.sorts) {
    page.value.sorts = []
  }
  const used = new Set(page.value.sorts.map((row) => row.field))
  const next = sortableColumns.value.find((column) => !used.has(column.prop))
  if (!next) {
    return
  }
  page.value.sorts.push({ field: next.prop, order: 'desc' })
}

function removeSort(index: number) {
  page.value.sorts?.splice(index, 1)
}

/** 上移/下移:行顺序就是 ORDER BY 顺序,第一行是主排序 */
function moveSort(index: number, delta: number) {
  const list = page.value.sorts
  if (!list) {
    return
  }
  const target = index + delta
  if (target < 0 || target >= list.length) {
    return
  }
  const [row] = list.splice(index, 1)
  list.splice(target, 0, row)
}
</script>

<style scoped src="./editor.css"></style>

<style scoped>
.form-key-row {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
}

.form-key-select {
  flex: 1;
}

.rule-editor {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
</style>
