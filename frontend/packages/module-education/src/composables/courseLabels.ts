import { ref } from 'vue'

/**
 * 课程分类 id → 名称的本机缓存。
 * 配置化课程列表的行里只有 categoryId，分类名称要么由页面另拉一份分类、要么在渲染器里按 id 查；
 * 页面拉完分类后记在这里，分类改动/切换机构时覆盖，渲染器读到新值即可重绘。
 */
const labels = new Map<string, string>()

/**
 * Map 本身不是响应式的，写缓存时自增 version；读取方（表格单元格渲染）读一下它，
 * 依赖就会被收集，后到的分类名称才能刷新已经渲染出来的行。
 */
const version = ref(0)

/**
 * 用最新一批分类覆盖缓存（切换机构/新增/删除分类后都走这里）。
 * 只增不删会让已删除分类的名称一直挂在旧行上，所以每次先清空再写入。
 */
export function replaceCourseCategories(
  items: { id?: string | null; categoryName?: string | null; categoryCode?: string | null }[]
) {
  labels.clear()
  items.forEach((item) => {
    if (!item.id) {
      return
    }
    const text = item.categoryName || item.categoryCode || ''
    if (text) {
      labels.set(String(item.id), text)
    }
  })
  version.value += 1
}

export function courseCategoryLabelOf(id?: string | null) {
  void version.value
  if (!id) {
    return '未分类'
  }
  return labels.get(String(id)) || `分类 #${id}`
}
