import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { fetchDictOptions } from '@cornerstone/core/api/system'
import type { DictItemSummary, DictTagType } from '@cornerstone/core/api/system'

/**
 * 业务字典缓存:按 typeCode 缓存启用的字典条目,供表单下拉与列表回显使用。
 * 调用 ensureLoaded(typeCodes) 批量加载缺失的类型;下拉选项用 optionsOf,回显文本一律用 displayLabel。
 * 字典在 /system/dicts 页面维护,维护后可调用 invalidate 强制刷新。
 */
export const useDictStore = defineStore('dict', () => {
  const itemsByType = ref<Record<string, DictItemSummary[]>>({})
  const loadingPromises = new Map<string, Promise<unknown>>()

  const loadedTypeCodes = computed(() => Object.keys(itemsByType.value))

  async function ensureLoaded(typeCodes: string[]) {
    const missing = Array.from(
      new Set(typeCodes.filter((code) => code && !(code in itemsByType.value)))
    )
    if (missing.length === 0) {
      return
    }
    const pending = Promise.all(missing.map((code) => loadType(code)))
    await Promise.all(missing.map((code) => trackLoading(code, pending)))
  }

  async function loadType(typeCode: string) {
    try {
      const groups = await fetchDictOptions([typeCode])
      const items = groups.find((group) => group.typeCode === typeCode)?.items || []
      itemsByType.value = { ...itemsByType.value, [typeCode]: items }
    } catch (error) {
      // 加载失败时缓存空列表,避免每次渲染重复请求;需要时调用 invalidate 重试
      itemsByType.value = { ...itemsByType.value, [typeCode]: [] }
      throw error
    }
  }

  function trackLoading(typeCode: string, pending: Promise<unknown>) {
    const existing = loadingPromises.get(typeCode)
    if (existing) {
      return existing
    }
    const tracked = pending.catch(() => undefined).finally(() => loadingPromises.delete(typeCode))
    loadingPromises.set(typeCode, tracked)
    return tracked
  }

  function optionsOf(typeCode: string) {
    return itemsByType.value[typeCode] || []
  }

  function labelOf(typeCode: string, value?: string | null) {
    if (value === null || value === undefined || value === '') {
      return undefined
    }
    return optionsOf(typeCode).find((item) => item.itemValue === value)?.itemName
  }

  /**
   * 字典条目自带的默认标签颜色。
   * 列表列配置的 tagTypeMap 仍优先于它（页面级自定义覆盖字典默认）。
   */
  function tagTypeOf(typeCode: string, value?: string | null): DictTagType | undefined {
    if (!typeCode || value === null || value === undefined || value === '') {
      return undefined
    }
    return optionsOf(typeCode).find((item) => item.itemValue === value)?.tagType || undefined
  }

  /**
   * 字典列回显:中文标签只取 item_name;字典没命中(未加载/条目被删/脏数据)时回显原始值,
   * 不显示空白也不硬映射成"未知"。见 AGENTS「枚举值/字典规范」第 4 条。
   */
  function displayLabel(typeCode: string, value?: string | null) {
    return labelOf(typeCode, value) ?? (value?.trim() || '-')
  }

  function invalidate(typeCode?: string) {
    if (!typeCode) {
      itemsByType.value = {}
      return
    }
    const next = { ...itemsByType.value }
    delete next[typeCode]
    itemsByType.value = next
  }

  return {
    itemsByType,
    loadedTypeCodes,
    ensureLoaded,
    optionsOf,
    labelOf,
    tagTypeOf,
    displayLabel,
    invalidate,
  }
})
