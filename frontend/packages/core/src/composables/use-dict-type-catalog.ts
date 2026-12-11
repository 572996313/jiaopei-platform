import { ref } from 'vue'
import { fetchSystemDictTypes } from '@cornerstone/core/api/system'
import type { DictTypeSummary } from '@cornerstone/core/api/system'

/**
 * 字典类型目录，模块级单例：配置编辑器里可能同时挂多个字典类型选择器，
 * 一次请求喂全站，避免每个输入框各拉一遍。
 *
 * 拉不到时按空目录处理（不重试、不弹错）——选择器退化成空下拉，页面其它功能不受影响；
 * 字典管理页增删改后调用 invalidate 让下一次打开重新取。
 */
const types = ref<DictTypeSummary[] | null>(null)
let inflight: Promise<void> | null = null

function ensureLoaded() {
  if (types.value || inflight) {
    return inflight
  }
  inflight = fetchSystemDictTypes()
    .then((items) => {
      types.value = items
    })
    .catch(() => {
      types.value = []
    })
    .finally(() => {
      inflight = null
    })
  return inflight
}

/** 字典管理页保存/删除成功后调用：让配置编辑器下次打开时重新拉取分类与名称 */
export function invalidateDictTypeCatalog() {
  types.value = null
  inflight = null
  void ensureLoaded()
}

export function useDictTypeCatalog() {
  void ensureLoaded()
  return { types, ensureLoaded }
}
