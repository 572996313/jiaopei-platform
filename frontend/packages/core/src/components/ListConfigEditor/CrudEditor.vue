<template>
  <div class="editor-blocks">
    <!-- 接口 api -->
    <div class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">资源默认接口（高级兜底）</span>
        <span class="block-card-sub"
          >操作卡片留空时才使用；留空按 REST 约定:POST base、PUT/DELETE base/{id}、POST
          base/batch-delete</span
        >
      </div>
      <div class="form-grid">
        <el-form-item label="请求模式 mode">
          <el-select v-model="crud.mode" class="full-width">
            <el-option value="rest" label="rest(标准 REST)" />
          </el-select>
        </el-form-item>
        <el-form-item label="主键字段 idField">
          <el-input v-model="crud.idField" placeholder="id" />
        </el-form-item>
        <el-form-item label="接口根路径 base" class="full-span">
          <el-input
            v-model="crud.base"
            placeholder="留空=分页接口去掉末尾 /page,如 /system/config"
          />
        </el-form-item>
        <el-form-item label="新增路径 create.path">
          <el-input v-model="crud.createPath" placeholder="留空=base" />
        </el-form-item>
        <el-form-item label="编辑路径 update.path">
          <el-input v-model="crud.updatePath" placeholder="留空=base/{id},支持 {id}" />
        </el-form-item>
        <el-form-item label="删除路径 delete.path">
          <el-input v-model="crud.deletePath" placeholder="留空=base/{id},支持 {id}" />
        </el-form-item>
        <el-form-item label="批量删除路径 batchDelete.path">
          <el-input v-model="crud.batchDeletePath" placeholder="留空=/batch-delete" />
        </el-form-item>
        <el-form-item label="批量删除 id 字段 idsField">
          <el-input v-model="crud.batchDeleteIdsField" placeholder="ids" />
        </el-form-item>
        <div class="empty-item" />
        <el-form-item label="路径规则" class="full-span">
          <span class="field-hint"
            >必须是站内相对路径(以 / 开头),不能包含 ://、..、? 或 #;编辑/删除路径可用 {id}
            占位。留空表示沿用上面的默认拼接。</span
          >
        </el-form-item>
      </div>
    </div>

    <div class="field-hint">
      启用/停用接口已移到「操作 → 启用/停用」卡片；提交字段已移到「表单配置 →
      提交字段」，这里不再维护。
    </div>
  </div>
</template>

<script setup lang="ts">
import type { CrudState } from './types'

const crud = defineModel<CrudState>({ required: true })
</script>

<style scoped src="./editor.css"></style>
