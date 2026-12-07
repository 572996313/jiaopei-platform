import { defineStore } from 'pinia'
import { ref } from 'vue'
import type {
  FormSurfaceEntry,
  FormSurfaceRequest,
} from '@cornerstone/core/components/ConfigurableFormSurface/types'

/**
 * 通用表单运行时栈：全局 FormSurfaceHost 按栈渲染，后打开的压在上层。
 * 列表动作、宿主页面、任意组件都可以调用 open() 打开一张 sys_form_config 表单。
 */
export const useFormSurfaceStore = defineStore('formSurface', () => {
  const surfaces = ref<FormSurfaceEntry[]>([])
  let nextId = 1

  function open(request: FormSurfaceRequest): number {
    const id = nextId++
    surfaces.value = [...surfaces.value, { ...request, id }]
    return id
  }

  function close(id: number) {
    surfaces.value = surfaces.value.filter((surface) => surface.id !== id)
  }

  function closeTop() {
    const top = surfaces.value[surfaces.value.length - 1]
    if (top) {
      close(top.id)
    }
  }

  function clear() {
    surfaces.value = []
  }

  return { surfaces, open, close, closeTop, clear }
})
