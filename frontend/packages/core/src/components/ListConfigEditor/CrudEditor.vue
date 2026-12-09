<template>
  <div class="editor-blocks">
    <!-- 接口 api -->
    <div class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">接口(api)</span>
        <span class="block-card-sub"
          >留空按 REST 约定:POST base、PUT/DELETE base/{id}、POST base/batch-delete</span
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

    <!-- 启用/停用接口 status -->
    <div class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">启用/停用接口(status)</span>
        <span class="block-card-sub"
          >配置后 actionType=toggle-status 的按钮才可用；地址 = base + path，留空沿用默认值</span
        >
      </div>
      <div class="form-grid">
        <el-form-item label="启停路径 status.path" class="full-span">
          <el-input v-model="crud.status.path" placeholder="留空=/{id}/status" />
        </el-form-item>
        <el-form-item label="请求方法 method">
          <el-select v-model="crud.status.method" clearable placeholder="留空=PUT">
            <el-option value="PUT" label="PUT" />
            <el-option value="POST" label="POST" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态字段 field">
          <el-input v-model="crud.status.field" placeholder="留空=status" />
        </el-form-item>
        <el-form-item label="启用值 activeValue">
          <el-input v-model="crud.status.activeValue" placeholder="留空=active" />
        </el-form-item>
        <el-form-item label="停用值 inactiveValue">
          <el-input v-model="crud.status.inactiveValue" placeholder="留空=disabled" />
        </el-form-item>
        <div class="empty-item" />
        <el-form-item label="请求体" class="full-span">
          <span class="field-hint"
            >请求体只带一个状态字段，如 field=status、启用值=active 时提交 {"status":"active"}；
            路径同样必须是站内相对路径，可用 {id} 占位。</span
          >
        </el-form-item>
      </div>
    </div>

    <!-- 提交字段 payload -->
    <div class="block-card">
      <div class="block-card-head">
        <span class="block-card-title">提交字段(payload)</span>
        <span class="block-card-sub">三项都留空 = 原样提交表单值;只作用于新增/编辑</span>
      </div>
      <div class="payload-grid">
        <div class="payload-card">
          <div class="payload-card-title">新增 create</div>
          <el-form-item label="提交字段 fields">
            <el-select
              v-model="crud.create.fields"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=提交全部字段"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
            <span class="field-hint">只提交选中的字段,用于屏蔽表单里不该发给后端的键。</span>
          </el-form-item>
          <el-form-item label="去首尾空格 trim">
            <el-select
              v-model="crud.create.trim"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=不去空格"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
          </el-form-item>
          <el-form-item label="空串转 null emptyToNull">
            <el-select
              v-model="crud.create.emptyToNull"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=保留空串"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
          </el-form-item>
        </div>

        <div class="payload-card">
          <div class="payload-card-title">编辑 update</div>
          <el-form-item label="提交字段 fields">
            <el-select
              v-model="crud.update.fields"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=提交全部字段"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
            <span class="field-hint">编辑通常只提交可改字段,避免把不可改的键回传。</span>
          </el-form-item>
          <el-form-item label="去首尾空格 trim">
            <el-select
              v-model="crud.update.trim"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=不去空格"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
          </el-form-item>
          <el-form-item label="空串转 null emptyToNull">
            <el-select
              v-model="crud.update.emptyToNull"
              class="full-width"
              multiple
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="留空=保留空串"
            >
              <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
            </el-select>
          </el-form-item>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ColumnRow, CrudState, FormFieldRow } from './types'

const crud = defineModel<CrudState>({ required: true })

const props = defineProps<{
  /** 表格列:作为提交字段候选 */
  columns?: ColumnRow[]
  /** 弹窗表单字段:作为提交字段候选(表格里不展示、但表单会提交的键) */
  formFields?: FormFieldRow[]
}>()

/** 字段候选 = 表格列 prop + 表单字段 field;仍允许手动输入未登记的键 */
const fieldOptions = computed(() => {
  const fields = new Set<string>()
  for (const column of props.columns ?? []) {
    if (column.prop && column.prop.trim()) {
      fields.add(column.prop.trim())
    }
  }
  for (const field of props.formFields ?? []) {
    if (field.field && field.field.trim()) {
      fields.add(field.field.trim())
    }
  }
  return [...fields]
})
</script>

<style scoped src="./editor.css"></style>

<style scoped>
/* 新增/编辑两栏并排,窄屏时由外层弹窗自行横向滚动 */
.payload-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.payload-card {
  display: grid;
  gap: 8px;
  padding: 10px 12px;
  border: 1px dashed var(--border);
  border-radius: var(--radius-block);
}

.payload-card-title {
  font-size: 13px;
  font-weight: 600;
  color: #234c77;
}

.payload-card .el-form-item {
  margin-bottom: 0;
}
</style>
