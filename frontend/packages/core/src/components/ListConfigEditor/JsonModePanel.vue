<template>
  <div class="json-panel">
    <el-alert type="info" :closable="false" show-icon class="json-alert">
      <template #title>JSON 模式适合熟悉配置结构的人;新手建议切回「表单模式」按字段填。</template>
    </el-alert>

    <el-form-item label="列配置 columnsJson">
      <el-input
        v-model="columns"
        type="textarea"
        :rows="9"
        placeholder='[{"prop":"username","label":"账号","width":150}]'
      />
      <div class="education-context-text">
        每列 prop/label 必填;type 可选 text/datetime/dict/boolean/tags/map;type=dict 需
        dictType,可配 tagTypeMap;type=map 需 valueMap;renderer 可选
        {{ rendererNames }}。另有 fixed=left/right(钉列)、sortable=true(服务端排序,字段须在后端白名单内)、
        align=left/center/right(只作用于数据格,量值列用 right)。
      </div>
    </el-form-item>
    <el-form-item label="查询条件 queryJson">
      <el-input
        v-model="query"
        type="textarea"
        :rows="6"
        placeholder='[{"field":"keyword","label":"关键字","type":"input"}]'
      />
      <div class="education-context-text">
        每项 field/label 必填;type 可选 input/select/dict-select/date;type=dict-select 需
        dictType;type=select 可配 options 或 optionsLoader=institutions; field
        必须是后端分页接口支持的查询参数,否则查询不生效。
      </div>
    </el-form-item>
    <el-form-item label="按钮配置 actionsJson">
      <el-input
        v-model="actions"
        type="textarea"
        :rows="7"
        placeholder='[{"action":"xxx-create","label":"新增","position":"toolbar","buttonType":"primary"}]'
      />
      <div class="education-context-text">
        每项 action/label/position 必填;position= toolbar(表格上方)或 row(行内);buttonType 可选
        primary/default/text/danger; permission 为权限码,无权限自动隐藏;action
        必须是对应列表页已注册的动作名,写错会导致按钮不渲染。actionType=form 时需配
        formKey(在「表单配置」页维护),点击后打开对应的详情/审批/跨资源表单。
      </div>
    </el-form-item>
    <el-form-item label="弹窗表单 formJson">
      <el-input
        v-model="form"
        type="textarea"
        :rows="10"
        placeholder='{"labelWidth":"auto","gridColumns":2,"fields":[{"field":"displayName","label":"显示名称","type":"input","required":true}]}'
      />
      <div class="education-context-text">
        可选,描述该资源的"新增/编辑"弹窗;空表示未配置(列表页弹窗会提示先配置)。整体为 JSON
        对象,fields 为非空数组; 每个字段 field/label/type 必填;type 可选
        input/password/textarea/number/select/dict-select/switch/checkbox-group/radio/permission-groups;
        select 可配 options 或 optionsLoader({{ loaderNames }});dict-select 需 dictType;
        showOn/disabledOn 可选 create/edit;required 标必填;gridSpan 1(半行)/2(整行);onChange
        填页面注册的联动钩子名。
      </div>
    </el-form-item>
    <el-form-item label="页面壳配置 pageJson">
      <el-input
        v-model="page"
        type="textarea"
        :rows="8"
        placeholder='{"description":"维护全局键值参数","emptyText":"暂无数据","defaultSort":[{"field":"createdAt","order":"desc"}]}'
      />
      <div class="education-context-text">
        可选,描述该资源页面的说明、空态、分页模式与默认排序,保存后立即生效;空表示未配置,页面走默认。
        均为可选字段:description(标题下方说明,只写「怎么生效」这一类)、
        emptyText(表格空态文案)、paged(布尔,false=全量数组接口)、
        defaultSort(对象 {field,order} 或数组 [{field,order},...],按数组顺序生效,最多 5 列;
        field 必须是 columns 里 sortable=true 的列且在后端排序白名单内,否则取数返回 400)。
        页面标题取菜单名、条数由分页器承担,都不在此配置。
      </div>
    </el-form-item>
    <el-form-item label="弹窗壳配置 dialogJson">
      <el-input
        v-model="dialog"
        type="textarea"
        :rows="8"
        placeholder='{"width":"680px","createTitle":"新增角色","editTitle":"编辑角色","createMessage":"角色已创建","updateMessage":"角色已更新"}'
      />
      <div class="education-context-text">
        可选,描述该资源"新增/编辑"弹窗的展示外壳;空表示未配置,弹窗走默认(640px 宽、"新增/编辑{name}"
        标题)。
        均为可选字段:width(弹窗宽度)、createTitle/editTitle(新增/编辑标题)、submitText/cancelText(底部按钮文案)、
        createMessage/updateMessage(成功提示,{name}
        为资源名占位符)、reloadAfterSubmit(布尔,提交后是否刷新列表)。
      </div>
    </el-form-item>
    <el-form-item label="通用 CRUD 配置 crudJson">
      <el-input
        v-model="crud"
        type="textarea"
        :rows="10"
        placeholder='{"api":{"mode":"rest","base":"/system/config","idField":"id","batchDelete":{"path":"/batch-delete","idsField":"ids"}},"payload":{"create":{"fields":["configKey","configValue"],"trim":["configKey"]}}}'
      />
      <div class="education-context-text">
        可选,常规 CRUD 页面的接口与 payload 策略;空表示由宿主代码接管。
        api.mode 目前只支持 rest:base 缺省取 endpoint 去掉 /page,按 POST base、PUT/DELETE
        base/{id}、POST base/batch-delete 约定拼接;非标准接口用 create/update/delete/batchDelete.path
        覆盖。payload.create/update 支持 fields(只提交这些字段)、trim(去首尾空格)、emptyToNull(空串转
        null)。行规则写在按钮配置里:visibleWhen/disabledWhen/skipWhen + skippedLabel。
      </div>
    </el-form-item>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { OPTIONS_LOADER_OPTIONS, rendererChoices } from './types'

const columns = defineModel<string>('columns', { required: true })
const query = defineModel<string>('query', { required: true })
const actions = defineModel<string>('actions', { required: true })
const form = defineModel<string>('form', { required: true })
const page = defineModel<string>('page', { required: true })
const dialog = defineModel<string>('dialog', { required: true })
const crud = defineModel<string>('crud', { required: true })

/** 帮助文案里的渲染器名字 = 底座内置 + 已装配业务模块登记的 */
const rendererNames = computed(() =>
  rendererChoices()
    .map((item) => item.value)
    .join('/')
)

const loaderNames = OPTIONS_LOADER_OPTIONS.map((item) => item.value).join('/')
</script>

<style scoped>
.json-panel {
  display: grid;
  gap: 12px;
}

.json-alert {
  margin-bottom: 4px;
}
</style>
