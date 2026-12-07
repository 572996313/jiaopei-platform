<template>
  <!--
    全局表单运行时宿主：挂在 AppLayout 一次，任何页面/动作都能通过 useFormSurfaceStore().open()
    打开 sys_form_config 里的表单；后打开的压在上层，关闭后自动出栈。
  -->
  <FormSurface
    v-for="entry in store.surfaces"
    :key="entry.id"
    :entry="entry"
    @close="store.close(entry.id)"
  />
</template>

<script setup lang="ts">
import FormSurface from './FormSurface.vue'
import { useFormSurfaceStore } from '@cornerstone/core/stores/formSurface'

const store = useFormSurfaceStore()
</script>
