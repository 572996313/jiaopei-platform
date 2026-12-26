<template>
  <el-popover
    placement="bottom-start"
    :width="440"
    trigger="hover"
    :show-after="120"
    popper-class="editor-pane-help-popper"
  >
    <template #reference>
      <button type="button" class="pane-help-btn" aria-label="使用说明">
        <el-icon><InfoFilled /></el-icon>
      </button>
    </template>
    <div class="pane-help-body">
      <slot />
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { InfoFilled } from '@element-plus/icons-vue'

/**
 * 配置分区汇总行旁的 ⓘ 说明图标：原页签顶部的一整行说明收进这里，悬停/聚焦展开。
 * 浮层内容由调用方通过默认插槽传入（<b> 小标题 + <p> 段落，.pane-help-note 放补充说明）。
 */
</script>

<style scoped>
.pane-help-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--text-faint);
  font-size: 15px;
  line-height: 1;
  cursor: help;
}

.pane-help-btn:hover,
.pane-help-btn:focus-visible {
  color: var(--el-color-primary);
  outline: none;
}
</style>

<style>
/* 浮层会挂到 body 下，不能用 scoped 样式 */
.editor-pane-help-popper {
  font-size: 12px;
  line-height: 1.65;
  color: var(--text-secondary);
}

.editor-pane-help-popper b {
  display: block;
  margin-bottom: 2px;
  color: var(--text-primary);
  font-size: 12px;
}

.editor-pane-help-popper p {
  margin: 0 0 8px;
}

.editor-pane-help-popper p:last-child {
  margin-bottom: 0;
}

.editor-pane-help-popper .pane-help-note {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed var(--line);
  color: var(--text-faint);
}

.editor-pane-help-popper a {
  color: var(--tint-ink);
  text-decoration: none;
}

.editor-pane-help-popper a:hover {
  text-decoration: underline;
}
</style>
