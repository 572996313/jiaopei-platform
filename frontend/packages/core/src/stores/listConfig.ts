import { defineStore } from 'pinia'
import { ref } from 'vue'
import { fetchListConfigByCode } from '@cornerstone/core/api/system'
import type { ListConfigSummary } from '@cornerstone/core/api/system'

/**
 * 列表页配置缓存:按 resourceCode 缓存 sys_list_config 记录,供 ConfigurableList 组件消费。
 * 列表配置管理页保存后调用 invalidate() 强制刷新,前端无需重新构建即可生效。
 */
export const useListConfigStore = defineStore('listConfig', () => {
  const configs = ref<Record<string, ListConfigSummary>>({})
  const loadingPromises = new Map<string, Promise<ListConfigSummary>>()
  /**
   * 配置数据版本号:编辑页签保存/列表页删除后自增。
   * 管理列表页被 keep-alive 缓存、不会重新挂载,靠监听它来刷新右表与左树徽标。
   */
  const revision = ref(0)

  async function getOf(resourceCode: string): Promise<ListConfigSummary> {
    const cached = configs.value[resourceCode]
    if (cached) {
      return cached
    }
    const pending = loadingPromises.get(resourceCode)
    if (pending) {
      return pending
    }
    const task = loadConfig(resourceCode)
    loadingPromises.set(resourceCode, task)
    try {
      return await task
    } finally {
      loadingPromises.delete(resourceCode)
    }
  }

  async function loadConfig(resourceCode: string) {
    const config = await fetchListConfigByCode(resourceCode)
    configs.value = { ...configs.value, [resourceCode]: config }
    return config
  }

  function invalidate(resourceCode?: string) {
    if (!resourceCode) {
      configs.value = {}
      return
    }
    const next = { ...configs.value }
    delete next[resourceCode]
    configs.value = next
  }

  /** 配置有增删改后调用：清缓存并通知列表页刷新（页签缓存下不会重新挂载） */
  function bumpRevision() {
    revision.value += 1
  }

  return { configs, revision, getOf, invalidate, bumpRevision }
})
