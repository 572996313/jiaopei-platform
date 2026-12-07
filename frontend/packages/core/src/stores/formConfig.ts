import { defineStore } from 'pinia'
import { ref } from 'vue'
import { fetchFormConfigDefinitions } from '@cornerstone/core/api/system'
import type { FormConfigDefinition } from '@cornerstone/core/api/system'

/**
 * 通用表单定义缓存：按 formKey 缓存 sys_form_config 的运行时定义。
 * 列表动作与 FormSurface 都从这里取配置；管理页保存/删除后调用 invalidate 强制刷新。
 */
export const useFormConfigStore = defineStore('formConfig', () => {
  const definitions = ref<Record<string, FormConfigDefinition>>({})
  /** 已请求但未配置/已停用的键（负缓存，避免每次点击都重复请求） */
  const missingKeys = ref<Set<string>>(new Set())
  const loadingPromises = new Map<string, Promise<FormConfigDefinition | null>>()

  async function loadDefinition(key: string): Promise<FormConfigDefinition | null> {
    const pending = loadingPromises.get(key)
    if (pending) {
      return pending
    }
    const task = (async () => {
      try {
        const map = await fetchFormConfigDefinitions([key])
        const definition = map[key]
        if (definition) {
          definitions.value = { ...definitions.value, [key]: definition }
          const nextMissing = new Set(missingKeys.value)
          nextMissing.delete(key)
          missingKeys.value = nextMissing
          return definition
        }
        missingKeys.value = new Set(missingKeys.value).add(key)
        return null
      } catch (error) {
        // 加载失败不清负缓存：下次调用重试
        throw error
      }
    })().finally(() => loadingPromises.delete(key))
    loadingPromises.set(key, task)
    return task
  }

  /** 按 formKey 取定义；未配置、停用或加载失败返回 null */
  async function getDefinition(key: string): Promise<FormConfigDefinition | null> {
    const cached = definitions.value[key]
    if (cached) {
      return cached
    }
    if (missingKeys.value.has(key)) {
      return null
    }
    return loadDefinition(key)
  }

  async function ensureLoaded(keys: string[]) {
    await Promise.all(
      Array.from(new Set(keys.filter((key) => key && key.trim()))).map((key) => getDefinition(key))
    )
  }

  function invalidate(key?: string) {
    if (!key) {
      definitions.value = {}
      missingKeys.value = new Set()
      return
    }
    const next = { ...definitions.value }
    delete next[key]
    definitions.value = next
    const nextMissing = new Set(missingKeys.value)
    nextMissing.delete(key)
    missingKeys.value = nextMissing
  }

  return { definitions, missingKeys, getDefinition, ensureLoaded, invalidate }
})
