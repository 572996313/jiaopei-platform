<template>
  <section class="education-page">
    <!-- 页头 h1 已是"字典管理",这里不再重复标题;两张子表各自带标题作区分 -->
    <div class="system-dict-grid">
      <div class="panel-card resource-card">
        <div class="education-table-head">
          <div class="panel-title">字典类型</div>
          <div class="education-context-text">共 {{ typeTotal }} 个</div>
        </div>
        <ConfigurableCrudPage
          ref="typePageRef"
          resource-code="system-dict-types"
          bare
          :crud="typeCrud"
          @loaded="handleTypesLoaded"
          @current-change="handleTypeCurrentChange"
        />
      </div>

      <div class="panel-card resource-card">
        <div class="education-table-head">
          <div class="panel-title">字典条目</div>
          <div class="education-context-text">{{ selectedContextText }}</div>
        </div>
        <ConfigurableCrudPage
          ref="itemPageRef"
          resource-code="system-dict-items"
          bare
          :crud="itemCrud"
          :highlight-row-keys="highlightItemKeys"
        />
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useDataSourceStore } from '@cornerstone/core/stores/dataSource'
import { invalidateDictTypeCatalog } from '@cornerstone/core/composables/use-dict-type-catalog'
import {
  createSystemDictItem,
  createSystemDictType,
  deleteSystemDictItem,
  deleteSystemDictType,
  fetchSystemDictItems,
  updateSystemDictItem,
  updateSystemDictType,
} from '@cornerstone/core/api/system'
import type {
  DictItemCreatePayload,
  DictItemUpdatePayload,
  DictTypeCreatePayload,
  DictTypeUpdatePayload,
} from '@cornerstone/core/api/system'
import { refreshStatusDictCache, trimToUndefined } from './shared'

/**
 * 字典管理 = 两张配置化列表的主从组合。
 * 列/筛选/按钮/弹窗/接口路径全部落在 sys_list_config + sys_form_config；
 * 这里只保留配置装不下的联动与缓存副作用:
 *   - 左侧类型选中 → 右侧条目按 typeId 取数;
 *   - 类型搜索命中的条目 → 右侧行淡底高亮;
 *   - 增删改后失效字典/分类缓存,并刷新另一张表的条目数。
 */
const dictStore = useDictStore()
const dataSourceStore = useDataSourceStore()

const typePageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const itemPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const typeTotal = ref(0)
const selectedType = ref<Record<string, any> | null>(null)
/** 类型写操作后希望刷新列表时落到的 typeCode(新增类型后直接选中它) */
const pendingTypeCode = ref('')

const selectedTypeId = computed(() => String(selectedType.value?.id ?? ''))
const selectedTypeCode = computed(() => String(selectedType.value?.typeCode ?? ''))
const selectedHitItemIds = computed(() =>
  (Array.isArray(selectedType.value?.matchedItems) ? selectedType.value?.matchedItems : []).map(
    (item: Record<string, any>) => String(item.id)
  )
)
const highlightItemKeys = computed(() => selectedHitItemIds.value)

const selectedContextText = computed(() => {
  const type = selectedType.value
  const label = type ? `${type.typeName || type.typeCode}（${type.typeCode}）` : '未选择'
  const hitCount = selectedHitItemIds.value.length
  return `当前类型：${label}${hitCount ? ` · 条目命中 ${hitCount} 个` : ''}`
})

function text(value: unknown): string {
  return String(value ?? '').trim()
}

/**
 * 切换类型后重取右侧条目:fixedParams 走 props 更新,必须等下一帧子组件拿到新 typeId,
 * 否则 resetAndReload 会按上一次的类型发请求。
 */
function scheduleItemReload() {
  void nextTick(() => {
    void itemPageRef.value?.resetAndReload()
  })
}

/** 分类下拉由类型数据派生:改写类型后只失效这两个编码,不动机构/角色等无关缓存 */
function refreshCategoryOptions() {
  const codes = ['dict-categories', 'dict-category-filters']
  dataSourceStore.invalidateCodes(codes)
  void dataSourceStore.preloadCodes(codes)
}

/** common_status 被维护后,状态选项的模块级缓存也要同步,其它页面不用重新登录才看到新条目 */
function refreshCommonStatusCache() {
  void fetchSystemDictItems('common_status')
    .then((items) => refreshStatusDictCache(items))
    .catch(() => undefined)
}

function invalidateTypeCaches(typeCode?: string) {
  dictStore.invalidate(typeCode || undefined)
  invalidateDictTypeCatalog()
  refreshCategoryOptions()
  // 维护 common_status 本身时,列表状态列/其它页面下拉要重新拉一次字典
  if (!typeCode || typeCode === 'common_status') {
    refreshCommonStatusCache()
    void dictStore.ensureLoaded(['common_status'])
  }
}

function handleTypesLoaded(payload: {
  total: number
  records: Record<string, any>[]
  aggregates: Record<string, number | string | null> | null
}) {
  typeTotal.value = payload.total
  const preferredCode =
    pendingTypeCode.value || selectedTypeCode.value || 'common_status'
  pendingTypeCode.value = ''
  const target =
    payload.records.find((row) => row.typeCode === preferredCode) || payload.records[0] || null
  if (!target) {
    const hadSelection = Boolean(selectedType.value)
    selectedType.value = null
    if (hadSelection) {
      scheduleItemReload()
    }
    return
  }
  const sameType =
    selectedType.value && String(selectedType.value.id) === String(target.id)
  selectedType.value = target
  typePageRef.value?.setCurrentRow(target)
  // 同一类型只更新行数据(搜索命中/条目数),不重拉右侧;换成新类型才切明细
  if (!sameType) {
    scheduleItemReload()
  }
}

function handleTypeCurrentChange(row: Record<string, any> | null) {
  // 取数换行时 el-table 会先发 null;这里忽略,等 loaded 回调恢复选中行
  if (!row) {
    return
  }
  const sameType =
    selectedType.value && String(selectedType.value.id) === String(row.id)
  selectedType.value = row
  if (!sameType) {
    scheduleItemReload()
  }
}

const typeCrud = computed<CrudPageOptions>(() => ({
  rowKey: 'id',
  buildInitial: (mode, row) =>
    mode === 'create' ? { status: 'active' } : row ? { ...row } : {},
  buildCreatePayload: (form) => ({
    typeCode: text(form.typeCode),
    typeName: text(form.typeName),
    category: trimToUndefined(form.category),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  buildUpdatePayload: (form) => ({
    typeName: text(form.typeName),
    category: trimToUndefined(form.category),
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  createApi: async (payload) => {
    const created = await createSystemDictType(payload as DictTypeCreatePayload)
    pendingTypeCode.value = created.typeCode
    invalidateTypeCaches(created.typeCode)
    return created
  },
  updateApi: async (id, payload) => {
    const updated = await updateSystemDictType(id, payload as DictTypeUpdatePayload)
    pendingTypeCode.value = updated.typeCode
    invalidateTypeCaches(updated.typeCode)
    return updated
  },
  deleteApi: async (id) => {
    await deleteSystemDictType(id)
    // 删除行不一定还是当前选中行,分类/条目缓存统一全量失效
    invalidateTypeCaches()
    if (String(selectedType.value?.id ?? '') === id) {
      selectedType.value = null
    }
  },
}))

const itemCrud = computed<CrudPageOptions>(() => ({
  rowKey: 'id',
  // 没选中类型时不带 typeId,后端返回空数组;新增按钮也一并隐藏
  fixedParams: selectedTypeId.value ? { typeId: selectedTypeId.value } : {},
  toolbarVisible: (action) =>
    action !== 'dict-item-create' || Boolean(selectedTypeId.value),
  buildInitial: (mode, row) =>
    mode === 'create'
      ? { sortNo: 0, status: 'active' }
      : row
        ? { ...row }
        : {},
  buildCreatePayload: (form) => ({
    typeId: selectedTypeId.value,
    itemCode: text(form.itemCode),
    itemName: text(form.itemName),
    itemValue: text(form.itemValue),
    sortNo: form.sortNo ?? 0,
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  buildUpdatePayload: (form) => ({
    itemName: text(form.itemName),
    itemValue: text(form.itemValue),
    sortNo: form.sortNo ?? 0,
    status: form.status || 'active',
    remark: trimToUndefined(form.remark),
  }),
  createApi: async (payload) => {
    const created = await createSystemDictItem(payload as DictItemCreatePayload)
    afterItemMutation()
    return created
  },
  updateApi: async (id, payload) => {
    const updated = await updateSystemDictItem(id, payload as DictItemUpdatePayload)
    afterItemMutation()
    return updated
  },
  deleteApi: async (id) => {
    await deleteSystemDictItem(id)
    afterItemMutation()
  },
}))

/** 条目写操作的共同副作用:失效字典缓存、同步状态选项、刷新左侧条目数 */
function afterItemMutation() {
  const typeCode = selectedTypeCode.value
  dictStore.invalidate(typeCode || undefined)
  invalidateDictTypeCatalog()
  if (typeCode === 'common_status') {
    refreshCommonStatusCache()
    void dictStore.ensureLoaded(['common_status'])
  }
  // 弹窗/删除处理器自己会刷新右侧;这里只补左侧条目数
  void typePageRef.value?.reload()
}
</script>

<style scoped>
/* 搜索命中条目在右侧表中淡底标出;优先级低于悬停,鼠标经过仍能看清当前行 */
:deep(.configurable-list-row-highlight) > td.el-table__cell {
  background-color: var(--tint-bg);
}
</style>
