<template>
  <section class="education-page">
    <article v-if="dictSectionError" class="education-empty">
      {{ dictSectionError }}
    </article>
    <template v-else>
      <!-- 页头 h1 已是"字典管理",这里不再重复标题;两张子表各自带标题作区分 -->
      <div class="system-dict-grid">
        <div class="panel-card resource-card">
          <div class="education-table-head">
            <div class="panel-title">字典类型</div>
            <div class="education-context-text">共 {{ filteredDictTypes.length }} 个</div>
          </div>
          <div class="table-toolbar">
            <el-button
              v-if="permissions.canManageDicts"
              type="primary"
              @click="openCreateDictTypeDialog"
              >新增类型</el-button
            >
            <el-button
              :icon="Refresh"
              circle
              :loading="dictTypesLoading"
              @click="refreshDictTypes()"
            />
          </div>
          <FilterBar
            :loading="dictTypeSearchLoading"
            @query="handleTypeQuery"
            @reset="resetTypeFilters"
          >
            <el-input
              v-model="typeKeywordInput"
              :prefix-icon="Search"
              clearable
              placeholder="搜编码/名称/条目"
              style="width: 180px"
              @keyup.enter="handleTypeQuery"
            />
            <el-select
              v-model="typeCategoryInput"
              clearable
              filterable
              placeholder="全部分类"
              style="width: 128px"
            >
              <el-option
                v-for="category in categoryOptions"
                :key="category"
                :label="category"
                :value="category"
              />
            </el-select>
            <el-select
              v-model="typeStatusInput"
              clearable
              placeholder="全部状态"
              style="width: 104px"
            >
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </FilterBar>
          <TableFillBox v-slot="{ height }">
            <el-table
              :data="filteredDictTypes"
              border
              row-key="id"
              highlight-current-row
              :current-row-key="selectedDictTypeId || ''"
              v-loading="dictTypesLoading || dictTypeSearchLoading"
              :height="height"
              @current-change="handleDictTypeChange"
            >
              <el-table-column
                prop="typeCode"
                label="类型编码"
                min-width="132"
                show-overflow-tooltip
                fixed="left"
                sortable
              />
              <el-table-column label="分类" prop="category" width="102" sortable>
                <template #default="{ row }">
                  <el-tag v-if="row.category" size="small" effect="plain">{{
                    row.category
                  }}</el-tag>
                  <span v-else class="dict-category-empty">未分类</span>
                </template>
              </el-table-column>
              <el-table-column prop="typeName" label="类型名称" min-width="148" sortable>
                <template #default="{ row }">
                  <div class="dict-type-name">
                    <span class="dict-type-name-text">{{ row.typeName }}</span>
                    <el-tooltip v-if="row.remark" :content="row.remark" placement="top">
                      <el-icon class="dict-type-remark"><InfoFilled /></el-icon>
                    </el-tooltip>
                  </div>
                  <div
                    v-if="matchedItemSummary(row)"
                    class="dict-type-hit"
                    :title="matchedItemTitle(row)"
                  >
                    条目命中：{{ matchedItemSummary(row) }}
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="itemCount" label="条目" width="68" align="right" sortable />
              <el-table-column label="状态" width="88" prop="status" sortable>
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)">{{
                    statusLabel(row.status, statusLabelMap)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column v-if="permissions.canManageDicts" label="操作" width="112">
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button link type="primary" @click.stop="openEditDictTypeDialog(row)"
                      >编辑</el-button
                    >
                    <el-button link type="danger" @click.stop="removeDictType(row)">删除</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
        </div>

        <div class="panel-card resource-card">
          <div class="education-table-head">
            <div class="panel-title">字典条目</div>
          </div>
          <div class="table-toolbar">
            <el-button
              v-if="permissions.canManageDicts"
              type="primary"
              :disabled="!selectedDictTypeCode"
              @click="openCreateDictItemDialog"
              >新增条目</el-button
            >
            <el-button
              :icon="Refresh"
              circle
              :loading="dictItemsLoading"
              :disabled="!selectedDictTypeCode"
              @click="loadDictItems(selectedDictTypeCode)"
            />
            <div class="education-context-text">{{ selectedContextText }}</div>
          </div>
          <TableFillBox v-slot="{ height }">
            <el-table
              :data="selectedDictItems"
              border
              row-key="id"
              highlight-current-row
              :row-class-name="dictItemRowClass"
              v-loading="dictItemsLoading"
              :height="height"
            >
              <el-table-column prop="itemCode" label="编码" width="110" fixed="left" sortable />
              <el-table-column
                prop="itemName"
                label="名称"
                min-width="110"
                show-overflow-tooltip
                sortable
              />
              <el-table-column
                prop="itemValue"
                label="值"
                min-width="110"
                show-overflow-tooltip
                sortable
              />
              <el-table-column prop="sortNo" label="排序" width="60" align="right" sortable />
              <el-table-column label="状态" width="80" prop="status" sortable>
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)">{{
                    statusLabel(row.status, statusLabelMap)
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column v-if="permissions.canManageDicts" label="操作" width="100">
                <template #default="{ row }">
                  <div class="system-operation-group">
                    <el-button link type="primary" @click="openEditDictItemDialog(row)"
                      >编辑</el-button
                    >
                    <el-button link type="danger" @click="removeDictItem(row)">删除</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </TableFillBox>
        </div>
      </div>
    </template>

    <el-dialog
      v-model="dictTypeDialogVisible"
      :title="dictTypeDialogMode === 'create' ? '新增字典类型' : '编辑字典类型'"
      width="520px"
    >
      <el-alert
        v-if="dictTypeFormError"
        :title="dictTypeFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form
        ref="dictTypeFormRef"
        :model="dictTypeForm"
        :rules="dictTypeRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="类型编码" prop="typeCode">
          <el-input
            v-model="dictTypeForm.typeCode"
            :disabled="dictTypeDialogMode === 'edit'"
            placeholder="如 order_status"
          />
        </el-form-item>
        <el-form-item label="类型名称" prop="typeName">
          <el-input v-model="dictTypeForm.typeName" placeholder="请输入字典类型名称" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select
            v-model="dictTypeForm.category"
            clearable
            filterable
            placeholder="可选,留空表示未分类"
          >
            <el-option
              v-for="category in formCategoryOptions"
              :key="category"
              :label="category"
              :value="category"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="dictTypeForm.status">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="dictTypeForm.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            placeholder="选填"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dictTypeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="dictTypeSubmitting" @click="submitDictType">
          {{ dictTypeDialogMode === 'create' ? '创建类型' : '保存编辑' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="dictItemDialogVisible"
      :title="dictItemDialogMode === 'create' ? '新增字典条目' : '编辑字典条目'"
      width="520px"
    >
      <el-alert
        v-if="dictItemFormError"
        :title="dictItemFormError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <div class="education-context-text">所属类型:{{ selectedDictTypeCode || '未选择' }}</div>
      <el-form
        ref="dictItemFormRef"
        :model="dictItemForm"
        :rules="dictItemRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="条目编码" prop="itemCode">
          <el-input
            v-model="dictItemForm.itemCode"
            :disabled="dictItemDialogMode === 'edit'"
            placeholder="如 enabled"
          />
        </el-form-item>
        <el-form-item label="条目名称" prop="itemName">
          <el-input v-model="dictItemForm.itemName" placeholder="展示名称,如 启用" />
        </el-form-item>
        <el-form-item label="条目值" prop="itemValue">
          <el-input v-model="dictItemForm.itemValue" placeholder="业务存储值,一般与编码一致" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="dictItemForm.sortNo" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="dictItemForm.status">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="dictItemForm.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            placeholder="选填"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dictItemDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="dictItemSubmitting" @click="submitDictItem">
          {{ dictItemDialogMode === 'create' ? '创建条目' : '保存编辑' }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import FilterBar from '@cornerstone/core/components/FilterBar.vue'
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { InfoFilled, Refresh, Search } from '@element-plus/icons-vue'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { invalidateDictTypeCatalog } from '@cornerstone/core/composables/use-dict-type-catalog'
import {
  createSystemDictItem,
  createSystemDictType,
  deleteSystemDictItem,
  deleteSystemDictType,
  fetchSystemDictItems,
  fetchSystemDictTypes,
  searchSystemDictTypes,
  updateSystemDictItem,
  updateSystemDictType,
} from '@cornerstone/core/api/system'
import type { DictItemSummary, DictTypeSummary } from '@cornerstone/core/api/system'
import {
  ensureStatusDictLoaded,
  refreshStatusDictCache,
  statusLabel,
  statusTagType,
  toMessage,
  trimToUndefined,
  useStatusLabelMap,
  useStatusOptions,
  useSystemPermissions,
} from './shared'

const dictStore = useDictStore()
const permissions = useSystemPermissions()
const statusOptions = useStatusOptions()
const statusLabelMap = useStatusLabelMap()

const dictSectionError = ref('')
const dictTypesLoading = ref(false)
const dictItemsLoading = ref(false)
const dictTypeSearchLoading = ref(false)
const dictTypes = ref<DictTypeSummary[]>([])
const searchedDictTypes = ref<DictTypeSummary[]>([])
const dictItemsMap = ref<Record<string, DictItemSummary[]>>({})
const selectedDictTypeCode = ref('common_status')
const selectedDictType = ref<DictTypeSummary | null>(null)
const selectedDictItem = ref<DictItemSummary | null>(null)
const selectedDictItems = computed(() => dictItemsMap.value[selectedDictTypeCode.value] || [])

const typeKeywordInput = ref('')
const typeCategoryInput = ref('')
const typeStatusInput = ref('')
const appliedKeyword = ref('')
const appliedCategory = ref('')
const appliedStatus = ref('')
let searchSequence = 0

const selectedDictTypeId = computed(() => selectedDictType.value?.id)

function categoryOf(row: DictTypeSummary): string {
  return row.category?.trim() || '未分类'
}

const categoryOptions = computed(() => {
  const categories = new Set<string>()
  for (const row of dictTypes.value) {
    categories.add(categoryOf(row))
  }
  return Array.from(categories).sort((left, right) => {
    if (left === '未分类') return 1
    if (right === '未分类') return -1
    return left.localeCompare(right, 'zh-CN')
  })
})

const filteredDictTypes = computed(() => {
  const source = appliedKeyword.value ? searchedDictTypes.value : dictTypes.value
  return source.filter((row) => {
    if (appliedCategory.value && categoryOf(row) !== appliedCategory.value) {
      return false
    }
    if (appliedStatus.value && (row.status || 'active') !== appliedStatus.value) {
      return false
    }
    return true
  })
})

/** 搜索命中条目按类型收集成 id 集合，右侧条目表据此高亮 */
const hitItemIdsByType = computed(() => {
  const result = new Map<string, Set<string>>()
  for (const type of searchedDictTypes.value) {
    if (!type.matchedItems?.length) {
      continue
    }
    result.set(type.typeCode, new Set(type.matchedItems.map((item) => item.id)))
  }
  return result
})

const selectedHitIds = computed(
  () => hitItemIdsByType.value.get(selectedDictTypeCode.value) || new Set<string>()
)

const selectedContextText = computed(() => {
  const type = selectedDictType.value
  const label = type ? `${type.typeName}（${type.typeCode}）` : selectedDictTypeCode.value
  const hitCount = selectedHitIds.value.size
  return `当前类型：${label || '未选择'}${hitCount ? ` · 条目命中 ${hitCount} 个` : ''}`
})

function matchedItemSummary(row: DictTypeSummary): string {
  const items = row.matchedItems || []
  if (!items.length) {
    return ''
  }
  const names = items.slice(0, 3).map((item) => item.itemName || item.itemCode)
  return names.join('、') + (items.length > 3 ? ` 等 ${items.length} 条` : '')
}

function matchedItemTitle(row: DictTypeSummary): string {
  return (row.matchedItems || []).map((item) => item.itemName || item.itemCode).join('、')
}

function dictItemRowClass({ row }: { row: DictItemSummary }): string {
  return selectedHitIds.value.has(row.id) ? 'is-dict-item-hit' : ''
}

const dictTypeDialogVisible = ref(false)
const dictTypeDialogMode = ref<'create' | 'edit'>('create')
const dictTypeSubmitting = ref(false)
const dictTypeFormError = ref('')
const dictTypeFormRef = ref<FormInstance | null>(null)
const dictTypeForm = reactive({
  typeCode: '',
  typeName: '',
  category: '',
  status: 'active',
  remark: '',
})

const formCategoryOptions = computed(() => {
  // 「未分类」只是筛选时的展示哨兵,不能当真实分类存回;置空即未分类
  const realCategories = categoryOptions.value.filter((category) => category !== '未分类')
  const current = dictTypeForm.category?.trim()
  if (current && current !== '未分类' && !realCategories.includes(current)) {
    return [current, ...realCategories]
  }
  return realCategories
})

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
function requiredText(label: string): FormRules[string] {
  return [{ required: true, whitespace: true, message: `请填写${label}`, trigger: 'blur' }]
}

const dictTypeRules: FormRules = {
  typeCode: requiredText('类型编码'),
  typeName: requiredText('类型名称'),
}

const dictItemDialogVisible = ref(false)
const dictItemDialogMode = ref<'create' | 'edit'>('create')
const dictItemSubmitting = ref(false)
const dictItemFormError = ref('')
const dictItemFormRef = ref<FormInstance | null>(null)
const dictItemForm = reactive({
  itemCode: '',
  itemName: '',
  itemValue: '',
  sortNo: 0,
  status: 'active',
  remark: '',
})

const dictItemRules: FormRules = {
  itemCode: requiredText('条目编码'),
  itemName: requiredText('条目名称'),
  itemValue: requiredText('条目值'),
}

async function loadDictItems(typeCode: string) {
  const items = await fetchSystemDictItems(typeCode)
  dictItemsMap.value = {
    ...dictItemsMap.value,
    [typeCode]: items,
  }
  syncItemCount(typeCode, items.length)
  if (typeCode === 'common_status') {
    refreshStatusDictCache(items)
  }
}

/** 条目增删后把左侧类型表的条目数就地刷新，不为一个数字重新拉整张类型表 */
function syncItemCount(typeCode: string, count: number) {
  for (const list of [dictTypes.value, searchedDictTypes.value]) {
    const row = list.find((item) => item.typeCode === typeCode)
    if (row) {
      row.itemCount = count
    }
  }
}

async function reloadDictTypes(preferTypeCode?: string) {
  dictTypes.value = await fetchSystemDictTypes()
  const target = preferTypeCode || selectedDictTypeCode.value
  if (target && dictTypes.value.some((item) => item.typeCode === target)) {
    selectedDictTypeCode.value = target
    selectedDictType.value =
      dictTypes.value.find((item) => item.typeCode === target) || selectedDictType.value
    if (!dictItemsMap.value[target]) {
      await loadDictItems(target)
    }
  }
}

/** 刷新按钮：搜索态下要连同搜索结果一起重取，否则左侧还停在旧命中集 */
async function refreshDictTypes() {
  await reloadDictTypes()
  if (appliedKeyword.value) {
    await handleTypeQuery()
  }
}

async function handleTypeQuery() {
  const sequence = ++searchSequence
  appliedKeyword.value = typeKeywordInput.value.trim()
  appliedCategory.value = typeCategoryInput.value
  appliedStatus.value = typeStatusInput.value
  if (!appliedKeyword.value) {
    searchedDictTypes.value = []
    dictTypeSearchLoading.value = false
    return
  }

  dictTypeSearchLoading.value = true
  searchedDictTypes.value = []
  try {
    const results = await searchSystemDictTypes(appliedKeyword.value)
    if (sequence !== searchSequence) {
      return
    }
    searchedDictTypes.value = results
    // 搜索后当前类型不在结果里时，落到第一条，避免左侧空高亮、右侧还停在旧类型
    if (
      filteredDictTypes.value.length &&
      !filteredDictTypes.value.some((row) => row.typeCode === selectedDictTypeCode.value)
    ) {
      await handleDictTypeChange(filteredDictTypes.value[0])
    }
  } catch (error) {
    if (sequence === searchSequence) {
      ElMessage.error(toMessage(error, '字典类型搜索失败'))
    }
  } finally {
    if (sequence === searchSequence) {
      dictTypeSearchLoading.value = false
    }
  }
}

function resetTypeFilters() {
  searchSequence += 1
  typeKeywordInput.value = ''
  typeCategoryInput.value = ''
  typeStatusInput.value = ''
  appliedKeyword.value = ''
  appliedCategory.value = ''
  appliedStatus.value = ''
  searchedDictTypes.value = []
  dictTypeSearchLoading.value = false
}

function openCreateDictTypeDialog() {
  dictTypeDialogMode.value = 'create'
  dictTypeForm.typeCode = ''
  dictTypeForm.typeName = ''
  dictTypeForm.category =
    appliedCategory.value && appliedCategory.value !== '未分类' ? appliedCategory.value : ''
  dictTypeForm.status = statusOptions.value[0]?.value || 'active'
  dictTypeForm.remark = ''
  dictTypeFormError.value = ''
  dictTypeDialogVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => dictTypeFormRef.value?.clearValidate())
}

function openEditDictTypeDialog(row: DictTypeSummary) {
  dictTypeDialogMode.value = 'edit'
  selectedDictType.value = row
  dictTypeForm.typeCode = row.typeCode
  dictTypeForm.typeName = row.typeName || ''
  dictTypeForm.category = row.category || ''
  dictTypeForm.status = row.status || 'active'
  dictTypeForm.remark = row.remark || ''
  dictTypeFormError.value = ''
  dictTypeDialogVisible.value = true
  void nextTick(() => dictTypeFormRef.value?.clearValidate())
}

async function submitDictType() {
  // 校验失败时 el-form 已经在各字段上标红并给出提示，这里不再补一条顶部总文案
  const valid = await dictTypeFormRef.value?.validate().catch(() => false)
  if (valid === false) {
    return
  }
  const typeCode = dictTypeForm.typeCode.trim()
  const typeName = dictTypeForm.typeName.trim()

  dictTypeSubmitting.value = true
  dictTypeFormError.value = ''
  try {
    if (dictTypeDialogMode.value === 'create') {
      const created = await createSystemDictType({
        typeCode,
        typeName,
        category: trimToUndefined(dictTypeForm.category),
        status: dictTypeForm.status || 'active',
        remark: trimToUndefined(dictTypeForm.remark),
      })
      await reloadDictTypes(created.typeCode)
      dictStore.invalidate(created.typeCode)
      invalidateDictTypeCatalog()
      ElMessage.success('字典类型已创建')
    } else if (selectedDictType.value) {
      const updated = await updateSystemDictType(selectedDictType.value.id, {
        typeName,
        category: trimToUndefined(dictTypeForm.category),
        status: dictTypeForm.status || 'active',
        remark: trimToUndefined(dictTypeForm.remark),
      })
      await reloadDictTypes(updated.typeCode)
      dictStore.invalidate(updated.typeCode)
      invalidateDictTypeCatalog()
      ElMessage.success('字典类型已保存')
    }
    if (appliedKeyword.value) {
      await handleTypeQuery()
    }
    dictTypeDialogVisible.value = false
  } catch (error) {
    dictTypeFormError.value = toMessage(error, '字典类型保存失败')
  } finally {
    dictTypeSubmitting.value = false
  }
}

async function removeDictType(row: DictTypeSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除字典类型「${row.typeName || row.typeCode}」吗?类型下存在条目时将无法删除。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await deleteSystemDictType(row.id)
    const nextItems = { ...dictItemsMap.value }
    delete nextItems[row.typeCode]
    dictItemsMap.value = nextItems
    if (selectedDictTypeCode.value === row.typeCode) {
      selectedDictTypeCode.value =
        dictTypes.value.find((item) => item.typeCode !== row.typeCode)?.typeCode || ''
    }
    await reloadDictTypes(selectedDictTypeCode.value || undefined)
    dictStore.invalidate(row.typeCode)
    invalidateDictTypeCatalog()
    if (appliedKeyword.value) {
      await handleTypeQuery()
    }
    ElMessage.success('字典类型已删除')
  } catch (error) {
    ElMessage.error(toMessage(error, '字典类型删除失败'))
  }
}

function openCreateDictItemDialog() {
  if (!selectedDictTypeCode.value) {
    ElMessage.warning('请先选择字典类型')
    return
  }
  dictItemDialogMode.value = 'create'
  selectedDictItem.value = null
  dictItemForm.itemCode = ''
  dictItemForm.itemName = ''
  dictItemForm.itemValue = ''
  dictItemForm.sortNo = 0
  dictItemForm.status = statusOptions.value[0]?.value || 'active'
  dictItemForm.remark = ''
  dictItemFormError.value = ''
  dictItemDialogVisible.value = true
  void nextTick(() => dictItemFormRef.value?.clearValidate())
}

function openEditDictItemDialog(row: DictItemSummary) {
  dictItemDialogMode.value = 'edit'
  selectedDictItem.value = row
  dictItemForm.itemCode = row.itemCode
  dictItemForm.itemName = row.itemName || ''
  dictItemForm.itemValue = row.itemValue || ''
  dictItemForm.sortNo = row.sortNo ?? 0
  dictItemForm.status = row.status || 'active'
  dictItemForm.remark = row.remark || ''
  dictItemFormError.value = ''
  dictItemDialogVisible.value = true
  void nextTick(() => dictItemFormRef.value?.clearValidate())
}

async function submitDictItem() {
  const itemCode = dictItemForm.itemCode.trim()
  const itemName = dictItemForm.itemName.trim()
  const itemValue = dictItemForm.itemValue.trim()

  const targetType = dictTypes.value.find((item) => item.typeCode === selectedDictTypeCode.value)
  if (!targetType) {
    dictItemFormError.value = '请先选择字典类型'
    return
  }

  dictItemSubmitting.value = true
  dictItemFormError.value = ''
  try {
    if (dictItemDialogMode.value === 'create') {
      await createSystemDictItem({
        typeId: targetType.id,
        itemCode,
        itemName,
        itemValue,
        sortNo: dictItemForm.sortNo ?? 0,
        status: dictItemForm.status || 'active',
        remark: trimToUndefined(dictItemForm.remark),
      })
      ElMessage.success('字典条目已创建')
    } else if (selectedDictItem.value) {
      await updateSystemDictItem(selectedDictItem.value.id, {
        itemName,
        itemValue,
        sortNo: dictItemForm.sortNo ?? 0,
        status: dictItemForm.status || 'active',
        remark: trimToUndefined(dictItemForm.remark),
      })
      ElMessage.success('字典条目已保存')
    }
    await loadDictItems(targetType.typeCode)
    dictStore.invalidate(targetType.typeCode)
    dictItemDialogVisible.value = false
  } catch (error) {
    dictItemFormError.value = toMessage(error, '字典条目保存失败')
  } finally {
    dictItemSubmitting.value = false
  }
}

async function removeDictItem(row: DictItemSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除字典条目「${row.itemName || row.itemCode}」吗?删除后业务表单将不再出现该选项。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await deleteSystemDictItem(row.id)
    const typeCode =
      dictTypes.value.find((item) => item.id === row.typeId)?.typeCode || selectedDictTypeCode.value
    await loadDictItems(typeCode)
    dictStore.invalidate(typeCode)
    ElMessage.success('字典条目已删除')
  } catch (error) {
    ElMessage.error(toMessage(error, '字典条目删除失败'))
  }
}

async function handleDictTypeChange(row?: DictTypeSummary | null) {
  if (!row?.typeCode) {
    return
  }
  selectedDictType.value = row
  selectedDictTypeCode.value = row.typeCode
  if (!dictItemsMap.value[row.typeCode]) {
    try {
      dictItemsLoading.value = true
      await loadDictItems(row.typeCode)
    } catch (error) {
      dictSectionError.value = toMessage(error, '字典条目加载失败')
    } finally {
      dictItemsLoading.value = false
    }
  }
}

onMounted(async () => {
  await ensureStatusDictLoaded()
  try {
    dictTypesLoading.value = true
    dictTypes.value = await fetchSystemDictTypes()
    if (
      dictTypes.value.length &&
      !dictTypes.value.some((item) => item.typeCode === selectedDictTypeCode.value)
    ) {
      selectedDictTypeCode.value = dictTypes.value[0].typeCode
    }
    selectedDictType.value =
      dictTypes.value.find((item) => item.typeCode === selectedDictTypeCode.value) || null
    if (selectedDictTypeCode.value && !dictItemsMap.value[selectedDictTypeCode.value]) {
      dictItemsLoading.value = true
      try {
        await loadDictItems(selectedDictTypeCode.value)
      } finally {
        dictItemsLoading.value = false
      }
    }
  } catch (error) {
    dictSectionError.value = toMessage(error, '字典数据加载失败')
  } finally {
    dictTypesLoading.value = false
  }
})
</script>

<style scoped>
.dict-type-name {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.dict-type-name-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dict-type-remark {
  flex: 0 0 auto;
  color: var(--text-muted);
  cursor: help;
}

.dict-type-remark:hover {
  color: var(--accent);
}

.dict-type-hit {
  margin-top: 2px;
  overflow: hidden;
  color: var(--text-muted);
  font-size: 12px;
  line-height: 1.2;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dict-category-empty {
  color: var(--text-muted);
  font-size: 12px;
}

/* 搜索命中条目在右侧表中淡底标出；优先级低于悬停，鼠标经过仍能看清当前行 */
:deep(.is-dict-item-hit) > td.el-table__cell {
  background-color: var(--tint-bg);
}
</style>
