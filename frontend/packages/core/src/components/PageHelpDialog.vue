<script setup lang="ts">
/**
 * 页面级「帮助」弹窗：把培养使用习惯的口径说明从常驻提示条收进弹窗。
 * 用户用熟后不会再看，常驻反而每天占一行、还会随页面改动过期。
 *
 * 内容按「小节」声明，宿主只传数据、不写样式；样式与数据源配置页原有帮助弹窗同一套。
 */
interface HelpSection {
  /** 小节标题 */
  title: string
  /** 段落说明，与 items 二选一或并存（先段落、后列表） */
  text?: string
  /** 逐条说明，按顺序渲染成列表 */
  items?: string[]
}

withDefaults(
  defineProps<{
    /** 弹窗标题，如「分班与名册说明」 */
    title: string
    /** 帮助内容小节 */
    sections: HelpSection[]
    /** 弹窗宽度，内容多时可放宽 */
    width?: string
  }>(),
  { width: '640px' }
)

/** 显隐由宿主控制，按钮放工具栏里 */
const visible = defineModel<boolean>({ default: false })
</script>

<template>
  <el-dialog v-model="visible" :title="title" :width="width">
    <div v-for="(section, index) in sections" :key="index" class="help-section">
      <h4 class="help-title">{{ section.title }}</h4>
      <p v-if="section.text" class="help-text">{{ section.text }}</p>
      <ul v-if="section.items?.length" class="help-list">
        <li v-for="(item, itemIndex) in section.items" :key="itemIndex">{{ item }}</li>
      </ul>
    </div>
  </el-dialog>
</template>

<style scoped>
.help-section {
  margin-bottom: 18px;
}

/* 最后一节不再留底边距，避免弹窗底部空一截 */
.help-section:last-child {
  margin-bottom: 0;
}

.help-title {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tint-ink);
}

.help-text {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
  /* 配置化列表的 page_json.description 是一段纯文本，允许用换行分段 */
  white-space: pre-line;
}

.help-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
  color: var(--text-primary);
}
</style>
