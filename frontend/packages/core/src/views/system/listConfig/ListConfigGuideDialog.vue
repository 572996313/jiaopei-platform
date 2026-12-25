<template>
    <el-dialog v-model="visible" title="列表配置使用教程" width="820px" top="6vh">
      <el-tabs>
        <el-tab-pane label="常见操作">
          <div class="guide-section">
            <h4 class="guide-title">这个功能是什么?</h4>
            <p class="guide-text">
              「列表配置」把页面的 <b>表格列</b>、<b>查询条件</b>、<b>按钮</b>、<b>新增/编辑弹窗</b>
              收敛成一条配置。 改完保存立即生效,不用改代码、不用重新发版。系统设置里的「用户管理 /
              角色管理 / 系统参数」就是用它搭的(内置配置)。
            </p>
            <p class="guide-text">
              左侧按后台菜单归类：绿色「已配置」表示该菜单页面已接入可配置列表；灰色「未配置」
              表示还没接入（可能是手写页面，也可能只是尚未配置）。「未挂菜单的配置」收纳还没关联
              菜单的配置，不会因为归类而丢失。
            </p>
          </div>
          <div v-for="step in guideSteps" :key="step.title" class="guide-section">
            <h4 class="guide-title">{{ step.title }}</h4>
            <ol class="guide-list">
              <li v-for="(line, i) in step.lines" :key="i">{{ line }}</li>
            </ol>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">常见提醒</h4>
            <ul class="guide-list">
              <li>
                所有「字段名 prop / field /
                action」都必须跟后端/页面代码对得上,写错该列不显示、该按钮不渲染。
              </li>
              <li>
                状态列想显示彩色标签:列类型选 <code>dict</code>,填字典类型(如
                <code>common_status</code>),再在标签颜色里给值配颜色。
              </li>
              <li>不确定怎么做时,先点「新增配置 → 从现有配置复制」,复制一条改,最省事。</li>
              <li>配置改完保存即生效,不需要发版。</li>
            </ul>
          </div>
        </el-tab-pane>

        <el-tab-pane label="字段速查">
          <div v-for="group in fieldGuideGroups" :key="group.title" class="guide-section">
            <h4 class="guide-title">{{ group.title }}</h4>
            <table class="guide-table">
              <thead>
                <tr>
                  <th>字段</th>
                  <th>含义</th>
                  <th>可选值 / 示例</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in group.rows" :key="row.field">
                  <td>
                    <code>{{ row.field }}</code>
                  </td>
                  <td>{{ row.meaning }}</td>
                  <td>{{ row.values }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="学习资料">
          <div class="guide-section">
            <h4 class="guide-title">前端控件长什么样、有哪些属性?</h4>
            <p class="guide-text">
              本系统的页面是基于 <b>Element Plus</b>(一个 Vue
              组件库)搭的。表格、输入框、下拉、按钮、表单的所有显示属性, 都以 Element Plus
              官方中文文档为准。按需点进对应组件页查:
            </p>
            <ul class="guide-list">
              <li>
                <a href="https://element-plus.org/zh-CN/" target="_blank" rel="noopener"
                  >Element Plus 官方中文文档(总入口)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/table.html"
                  target="_blank"
                  rel="noopener"
                  >表格 Table(查列的宽度/省略/对齐等)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/form.html"
                  target="_blank"
                  rel="noopener"
                  >表单 Form(查字段布局、校验)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/button.html"
                  target="_blank"
                  rel="noopener"
                  >按钮 Button(查颜色/禁用)↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/select.html"
                  target="_blank"
                  rel="noopener"
                  >下拉选择 Select↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/date-picker.html"
                  target="_blank"
                  rel="noopener"
                  >日期选择 DatePicker↗</a
                >
              </li>
              <li>
                <a
                  href="https://element-plus.org/zh-CN/component/tag.html"
                  target="_blank"
                  rel="noopener"
                  >标签 Tag(查颜色取值)↗</a
                >
              </li>
            </ul>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">完全不懂 JSON?</h4>
            <p class="guide-text">表单编辑模式下你不需要写 JSON。但如果想了解 JSON 是什么:</p>
            <ul class="guide-list">
              <li>
                <a
                  href="https://www.runoob.com/json/json-tutorial.html"
                  target="_blank"
                  rel="noopener"
                  >JSON 教程(菜鸟教程,含语法与示例)↗</a
                >
              </li>
            </ul>
          </div>
          <div class="guide-section">
            <h4 class="guide-title">完整配置契约文档</h4>
            <p class="guide-text">
              仓库内
              <code>docs/config-contract.md</code>
              有更详细的配置结构说明,交给后端/前端同事对细节即可。
            </p>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>
</template>

<script setup lang="ts">
import {
  fieldGuideGroups,
  guideSteps,
} from '@cornerstone/core/views/system/listConfig/listConfigGuide'

/** 列表配置使用教程弹窗：纯静态内容，数据来自 listConfigGuide.ts */
const visible = defineModel<boolean>({ required: true })
</script>

<style scoped>
.guide-section {
  margin-bottom: 18px;
}

.guide-title {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tint-ink);
}

.guide-text {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.guide-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
  color: var(--text-primary);
}

.guide-list a {
  color: var(--tint-ink);
}

.guide-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.guide-table th,
.guide-table td {
  border: 1px solid var(--border);
  padding: 6px 10px;
  text-align: left;
  vertical-align: top;
  line-height: 1.6;
}

.guide-table th {
  background: var(--tint-bg);
  font-weight: 600;
  white-space: nowrap;
}

.guide-table code {
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 5px;
  font-size: 12px;
  white-space: nowrap;
}

</style>
