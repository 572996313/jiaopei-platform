<script setup lang="ts">
import { ElMessage } from 'element-plus'

/**
 * 置灰按钮的提示触发器。
 *
 * <p>原生 disabled 按钮不派发鼠标事件，tooltip 与点击都收不到，所以悬停提示必须挂在外层 span 上。
 * 但 0 延迟的 tooltip 会让鼠标路过就弹一下，用户反馈很打扰。这里统一两件事：</p>
 * <ul>
 *   <li>悬停先等一会儿（默认 1.5 秒）再浮出禁用原因，划过不弹；</li>
 *   <li>用户真的去点时立即弹一条提示，说明"为什么不能点"——比悬停更容易被发现。</li>
 * </ul>
 *
 * <p>禁用的按钮本身保持 disabled 语义与置灰外观，只是把指针事件让给外层 span。</p>
 */
const props = withDefaults(
  defineProps<{
    /** 禁用原因；为空时不渲染提示 */
    tip?: string
    /** 是否处于禁用态，由宿主传入 */
    disabled?: boolean
    /** 悬停多久才显示提示（毫秒），避免鼠标划过就弹 */
    showAfter?: number
  }>(),
  { tip: '', disabled: false, showAfter: 1500 }
)

/** 点击置灰区：禁用按钮吞掉 click，由外层 span 兜住并立即说明原因 */
function warn() {
  if (!props.tip) {
    return
  }
  // grouping：连续点同一颗按钮时合并提示，不叠出一串消息
  ElMessage({ message: props.tip, type: 'warning', grouping: true })
}
</script>

<template>
  <el-tooltip v-if="disabled && tip" :content="tip" placement="top" :show-after="showAfter">
    <span class="disabled-action-tip" @click.stop="warn">
      <slot />
    </span>
  </el-tooltip>
  <slot v-else />
</template>

<style>
/* 提示挂在外层 span 上，保持与按钮一致的行内排布；禁用时整块显示禁止光标 */
.disabled-action-tip {
  display: inline-flex;
  cursor: not-allowed;
}

/* 禁用的按钮不派发事件，把指针让给外层 span，点击才能落到提示上 */
.disabled-action-tip > .el-button.is-disabled {
  pointer-events: none;
}
</style>
