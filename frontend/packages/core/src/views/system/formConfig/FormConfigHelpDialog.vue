<template>
    <el-dialog v-model="visible" title="表单配置说明" width="760px">
      <div class="form-config-help">
        <p>
          <b>表单键</b>全局唯一，格式为 <code>资源:用途</code>，建后不可改；列表动作在
          <code>actions_json</code> 里用 <code>actionType=form</code> +
          <code>formKey</code> 引用它。
        </p>
        <p>
          <b>数据来源</b>：<code>dataSource.type</code> 可选
          <code>none</code>（不取数）、<code>row</code>（直接用列表行）、 <code>api</code>（按
          <code>api</code> + <code>path</code> 拉取，<code>map</code> 可把返回值映射成表单字段）。
        </p>
        <p>
          <b>提交</b>：<code>submit.create / update / action</code> 分别对应新增、编辑、业务动作；
          值为表达式映射，支持 <code>row.*</code>、<code>form.*</code>、<code>data.*</code>、
          <code>params.*</code>、<code>context.*</code>、<code>const:常量</code>。
        </p>
        <p>
          <b>列表弹窗</b>（mode=dialog）给列表页的新增/编辑弹窗提供字段与布局， 在「列表配置 →
          弹窗显示」里用 <code>dialog_json.formKey</code> 引用； 它不配数据源和提交接口，
          初始值与接口仍由列表页负责。弹窗表单可以在「提交字段」页签声明新增/编辑时保留哪些字段
          （<code>submit.payload</code>），不接管时沿用列表配置的旧 <code>crud_json.payload</code>。
        </p>
        <p>
          <b>只读详情</b>（mode=view）不需要 submit；字段用详情类型，
          <code>pre</code> 适合请求参数、异常信息这类长文本。
        </p>
        <p>
          <b>可视化编辑</b>：字段、数据源、初始值、提交分支都可以在页签里改；
          <code>rules/showOn/options</code> 等高级键请切到 JSON 页签，或点字段行的「高级」。
          可视化保存只改它认识的键，其余配置原样保留。
        </p>
        <p>
          <b>预览</b
          >只渲染界面，不会调用数据源或提交接口；可编辑表单的示例数据只用于查看布局与校验效果。
        </p>
        <p>
          <b>启停与删除</b>：列表里可以直接启停；停用后引用它的页面动作打不开表单。
          删除前会扫描所有列表配置的
          <code>actions_json</code>，仍被引用时拒绝删除，「使用处」里能看到具体按钮。
        </p>
        <p class="muted">
          接口路径只允许站内相对路径（以 <code>/</code> 开头），不允许外链、<code>..</code>
          或反斜杠。 目标接口自身仍会校验登录、权限与租户范围，表单配置只决定界面怎么展示与调用。
        </p>
      </div>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
      </template>
    </el-dialog>
</template>

<script setup lang="ts">
/** 表单配置说明弹窗：纯静态说明文案，从 FormConfigManagementView.vue 拆出 */
const visible = defineModel<boolean>({ required: true })
</script>

<style scoped>
.form-config-help p {
  margin: 0 0 10px;
  line-height: 1.7;
}

.form-config-help code {
  padding: 1px 4px;
  border-radius: 3px;
  background: var(--subtle-bg);
  font-size: 12px;
}

</style>
