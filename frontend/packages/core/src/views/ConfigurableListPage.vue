<template>
  <!--
    通用配置化列表页模板。
    零宿主逻辑的页面（列 / 筛选 / 按钮 / 表单 / 详情全部由 sys_list_config 与
    sys_form_config 驱动）直接复用本模板：菜单驱动页由 MenuDrivenPage 按注册键渲染并
    传入 resourceCode；尚未迁移的页仍可由静态路由 props 传入 resourceCode。
    不再为每个页面维护一个只写 resource-code 的薄 .vue。

    有业务实现的页面（API、buildInitial/payload、extraActions、上下文等）在
    resourcePageDefinitions.ts 登记；静态路由仍然只指向这个模板（菜单驱动页同样复用）。
  -->
  <ConfigurableCrudPage
    :resource-code="resourceCode"
    :crud="crud"
    :form-context="formContext"
    :list-context="listContext"
  >
    <!-- 宿主登记的自定义字段控件:按 fieldSlots 的字段名转成 ConfigurableForm 的 #field-<name> -->
    <template
      v-for="entry in fieldSlotEntries"
      :key="entry.slotName"
      #[entry.slotName]="slotProps"
    >
      <component :is="entry.component" v-bind="slotProps ?? {}" />
    </template>
  </ConfigurableCrudPage>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import { resourcePageDefinitions } from './resourcePageDefinitions'

const props = defineProps<{
  /** 列表配置资源编码，对应 sys_list_config.resource_code */
  resourceCode: string
}>()

const definition = computed(() => resourcePageDefinitions[props.resourceCode])

/** 支持静态对象与工厂函数：需要跟随机构/校区变化的页面用函数形式 */
const crud = computed(() => {
  const value = definition.value?.crud
  return typeof value === 'function' ? value() : value
})

const formContext = computed(() => definition.value?.formContext?.())
const listContext = computed(() => definition.value?.listContext?.())

/** 字段级插槽:字段名 → 组件,渲染成 ConfigurableForm 的 #field-<字段名> */
const fieldSlotEntries = computed(() =>
  Object.entries(definition.value?.fieldSlots ?? {}).map(([field, component]) => ({
    slotName: `field-${field}`,
    component,
  }))
)

onMounted(() => {
  void definition.value?.onMounted?.()
})
</script>
