<template>
  <!--
    菜单驱动的兜底页面：静态路由优先，走不到静态路由的地址落到这里。
    用当前用户已授权的菜单树按路径精确匹配节点，再按 component 注册键渲染组件。
    这样新增一个「通用列表页」只需要在菜单管理选组件、填资源编码，不用改路由文件。
  -->
  <component :is="definition.component" v-if="definition" v-bind="componentProps" />
  <section v-else class="menu-page-fallback">
    <div class="menu-page-fallback-card">
      <h2>{{ fallbackTitle }}</h2>
      <p class="menu-page-fallback-message">{{ fallbackMessage }}</p>
      <p class="menu-page-fallback-hint">{{ fallbackHint }}</p>
      <p class="menu-page-fallback-path">当前地址：{{ route.path }}</p>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import type { SystemMenuTreeNode } from '@cornerstone/core/api/system'
import { findPageComponentDefinition } from '@cornerstone/core/router/page-components'

const route = useRoute()
const auth = useAuthStore()

function normalizePath(path?: string | null) {
  const trimmed = (path || '').trim()
  if (trimmed.length > 1 && trimmed.endsWith('/')) {
    return trimmed.replace(/\/+$/, '')
  }
  return trimmed
}

function flattenMenus(nodes: SystemMenuTreeNode[]): SystemMenuTreeNode[] {
  const result: SystemMenuTreeNode[] = []
  const walk = (items: SystemMenuTreeNode[]) => {
    for (const item of items) {
      result.push(item)
      if (item.children?.length) {
        walk(item.children)
      }
    }
  }
  walk(nodes)
  return result
}

/** 只在当前用户已授权的菜单树里找：未授权的页面直接落到「不存在或无权访问」 */
const menuNode = computed<SystemMenuTreeNode | undefined>(() => {
  const path = normalizePath(route.path)
  if (!path) {
    return undefined
  }
  return flattenMenus(auth.currentMenus).find(
    (node) => node.menuType === 'menu' && normalizePath(node.path) === path
  )
})

const componentKey = computed(() => menuNode.value?.component?.trim() || '')

const registryEntry = computed(() => {
  if (!menuNode.value || !componentKey.value) {
    return undefined
  }
  const found = findPageComponentDefinition(componentKey.value)
  if (!found) {
    console.warn(
      `[MenuDrivenPage] 菜单「${menuNode.value.menuName}」配置的前端组件「${componentKey.value}」未注册`
    )
  }
  return found
})

const propsResult = computed<{ props: Record<string, string>; error: string }>(() => {
  const raw = menuNode.value?.propsJson?.trim()
  if (!raw) {
    return { props: {}, error: '' }
  }
  try {
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return { props: {}, error: '组件参数必须是 JSON 对象' }
    }
    const props: Record<string, string> = {}
    for (const [key, value] of Object.entries(parsed)) {
      props[key] = value == null ? '' : String(value)
    }
    return { props, error: '' }
  } catch {
    return { props: {}, error: '组件参数不是合法的 JSON' }
  }
})

/** 只传注册表里声明过的参数，避免把脏键透给组件 */
const componentProps = computed<Record<string, string>>(() => {
  const declared = registryEntry.value?.props ?? []
  const source = propsResult.value.props
  const result: Record<string, string> = {}
  for (const prop of declared) {
    const value = source[prop.name]
    if (value !== undefined) {
      result[prop.name] = value
    }
  }
  return result
})

const missingProps = computed(() =>
  (registryEntry.value?.props ?? []).filter(
    (prop) => prop.required && !componentProps.value[prop.name]?.trim()
  )
)

/** 所有前置条件都满足时才渲染组件；否则给出可操作的中文提示 */
const definition = computed(() => {
  if (!registryEntry.value || propsResult.value.error || missingProps.value.length) {
    return undefined
  }
  return registryEntry.value
})

const fallbackTitle = computed(() => {
  if (!menuNode.value) {
    return '页面不存在或无权访问'
  }
  if (!componentKey.value) {
    return '该页面还没有选择前端组件'
  }
  if (!registryEntry.value) {
    return `前端组件「${componentKey.value}」未注册`
  }
  if (propsResult.value.error) {
    return '页面参数配置有误'
  }
  return '页面参数不完整'
})

const fallbackMessage = computed(() => {
  if (!menuNode.value) {
    return '当前地址没有匹配的页面，或当前账号没有被授予该菜单。'
  }
  if (!componentKey.value) {
    return '菜单节点已存在，但「前端组件」为空，页面无法渲染。'
  }
  if (propsResult.value.error) {
    return propsResult.value.error
  }
  if (missingProps.value.length) {
    return `缺少必填参数：${missingProps.value.map((prop) => prop.label).join('、')}`
  }
  return '当前前端版本没有登记该组件，请确认发布版本或组件注册键。'
})

const fallbackHint = computed(() => {
  if (!menuNode.value) {
    return '请检查地址是否正确；需要访问该页面时，请联系管理员在「角色管理 → 分配菜单」中授权。'
  }
  return '请到「系统设置 → 菜单管理」编辑该页面节点：选择前端组件并按提示填写组件参数，保存后刷新页面。'
})
</script>

<style scoped>
.menu-page-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 320px;
  height: 100%;
  padding: 24px;
}

.menu-page-fallback-card {
  max-width: 560px;
  padding: 28px 32px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 10px;
  background: var(--el-bg-color);
  text-align: left;
}

.menu-page-fallback-card h2 {
  margin: 0 0 12px;
  font-size: 18px;
  color: var(--el-text-color-primary);
}

.menu-page-fallback-message {
  margin: 0 0 8px;
  color: var(--el-text-color-regular);
  line-height: 1.6;
}

.menu-page-fallback-hint {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.menu-page-fallback-path {
  margin: 0;
  color: var(--el-text-color-placeholder);
  font-size: 12px;
  font-family: monospace;
}
</style>
