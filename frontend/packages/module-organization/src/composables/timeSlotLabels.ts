import { ref } from 'vue'

/**
 * 时段模板 id → 名称的本机缓存。
 * 节次列表的行里只有 templateId（来源时段模板），模板名称要么由页面另拉一份模板、要么在渲染器里按 id 查；
 * 页面拉完模板后记在这里，模板改动/切换机构时覆盖，渲染器读到新值即可重绘。
 */
const labels = new Map<string, string>()

/**
 * Map 本身不是响应式的，写缓存时自增 version；读取方（表格单元格渲染）读一下它，
 * 依赖就会被收集，后到的模板名称才能刷新已经渲染出来的行。
 */
const version = ref(0)

/**
 * 用最新一批模板覆盖缓存（切换机构/新增/删除模板后都走这里）。
 * 只增不删会让已删除模板的名称一直挂在旧行上，所以每次先清空再写入。
 */
export function replaceTimeSlotTemplates(
  items: { id?: string | null; templateName?: string | null }[]
) {
  labels.clear()
  items.forEach((item) => {
    if (!item.id) {
      return
    }
    if (item.templateName) {
      labels.set(String(item.id), item.templateName)
    }
  })
  version.value += 1
}

/** 模板被删掉时回显「模板 #id」，不把脏数据吞成空白 */
export function timeSlotTemplateLabelOf(id?: string | null) {
  void version.value
  if (!id) {
    return ''
  }
  return labels.get(String(id)) || `模板 #${id}`
}
