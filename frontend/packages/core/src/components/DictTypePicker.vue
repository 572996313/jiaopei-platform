<script setup lang="ts">
import { computed, ref } from 'vue'
import type { DictTypeSummary } from '@cornerstone/core/api/system'
import { useDictTypeCatalog } from '@cornerstone/core/composables/use-dict-type-catalog'

/**
 * 字典类型选择器：按分类分组、支持编码/名称/分类名搜索。
 *
 * 用于列表列、查询条件、表单字段等配置界面，替代手打 dictType 编码。
 * 只允许选已有类型（编码是后端唯一键，手填拼错要到运行期才报 400）；
 * 已配置但后来被删除的类型仍回显原始编码，口径同 DictSelect 的 keepUnknownValue。
 */
const props = withDefaults(
  defineProps<{
    placeholder?: string
    clearable?: boolean
    size?: 'small' | 'default' | 'large'
  }>(),
  {
    placeholder: '搜索字典编码或名称',
    clearable: true,
    size: 'small',
  }
)

const modelValue = defineModel<string | null | undefined>()
const catalog = useDictTypeCatalog()

const filterKeyword = ref('')

function labelOf(type: DictTypeSummary): string {
  if (!type.typeName || type.typeName === type.typeCode) {
    return type.typeCode
  }
  return `${type.typeName}（${type.typeCode}）`
}

function matches(type: DictTypeSummary, keyword: string): boolean {
  if (!keyword) {
    return true
  }
  const haystack = `${type.typeCode} ${type.typeName} ${type.category ?? ''}`.toLowerCase()
  return haystack.includes(keyword)
}

/** 按分类分组；「未分类」固定排在最后，避免空分类抢在业务分类前面 */
const groups = computed(() => {
  const keyword = filterKeyword.value.trim().toLowerCase()
  const buckets = new Map<string, DictTypeSummary[]>()
  for (const type of catalog.types.value ?? []) {
    if (!matches(type, keyword)) {
      continue
    }
    const category = type.category?.trim() || '未分类'
    const bucket = buckets.get(category)
    if (bucket) {
      bucket.push(type)
    } else {
      buckets.set(category, [type])
    }
  }
  return Array.from(buckets.entries())
    .sort(([left], [right]) => {
      if (left === '未分类') return 1
      if (right === '未分类') return -1
      return left.localeCompare(right, 'zh-CN')
    })
    .map(([category, items]) => ({
      category,
      items: items.sort((left, right) => left.typeCode.localeCompare(right.typeCode)),
    }))
})

/** 当前值可能是已删除的类型：补一条兜底选项，避免选择器重开后变空白 */
const visibleGroups = computed(() => {
  const current = modelValue.value
  if (!current || (catalog.types.value ?? []).some((type) => type.typeCode === current)) {
    return groups.value
  }
  const fallback: DictTypeSummary = {
    id: current,
    typeCode: current,
    typeName: current,
    category: '未分类',
    status: 'disabled',
  }
  const base = groups.value.filter((group) => group.category !== '未分类')
  return [...base, { category: '未分类', items: [fallback] }]
})

function handleFilter(value: string) {
  filterKeyword.value = value
}

function handleVisibleChange(visible: boolean) {
  if (visible) {
    void catalog.ensureLoaded()
  } else {
    filterKeyword.value = ''
  }
}
</script>

<template>
  <el-select
    v-model="modelValue"
    :size="props.size"
    :placeholder="props.placeholder"
    :clearable="props.clearable"
    filterable
    class="dict-type-picker"
    @filter-method="handleFilter"
    @visible-change="handleVisibleChange"
  >
    <el-option-group
      v-for="group in visibleGroups"
      :key="group.category"
      :label="group.category"
    >
      <el-option
        v-for="type in group.items"
        :key="type.typeCode"
        :label="labelOf(type)"
        :value="type.typeCode"
      >
        <span class="dict-type-picker-name">{{ type.typeName }}</span>
        <span class="dict-type-picker-code">{{ type.typeCode }}</span>
        <el-tag
          v-if="type.status === 'disabled'"
          size="small"
          type="info"
          effect="plain"
          class="dict-type-picker-status"
          >停用</el-tag
        >
      </el-option>
    </el-option-group>
  </el-select>
</template>

<style scoped>
.dict-type-picker {
  width: 100%;
}

.dict-type-picker-name {
  min-width: 0;
}

.dict-type-picker-code {
  margin-left: 8px;
  color: var(--text-muted);
  font-size: 12px;
}

.dict-type-picker-status {
  margin-left: 6px;
}
</style>
