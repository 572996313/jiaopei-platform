import { ref } from 'vue'

/**
 * 表头排序接线(单列、服务端排序)。
 *
 * 排序由后端完成:视图把 sortField/sortOrder 传给分页接口,接口按各自 Service 的列白名单
 * 映射成真实列,白名单外的字段直接 BAD_REQUEST。所以列上开 sortable 之前,先确认这一列的
 * prop 在该接口白名单里;这个 composable 只负责四件事:
 *  1. 把 Element Plus 的 ascending/descending/null 翻成后端的 asc/desc/不传;
 *  2. 点回无序(第三次点击)时清空,让接口回到自己的默认排序;
 *  3. 吃掉 resetSort() 里 clearSort() 的回调,避免重置筛选时多发一次请求;
 *  4. 供出「排序列整列淡底」的单元格类名。
 *
 * 排序方向不在这里说话:正排/倒排由表头那对上下堆叠的细线尖对(⇅)自己表示
 * (生效后只留方向那一支),纯 CSS 的活,见 core/styles/index.css 的「排序指示器」段,
 * 视图与本 composable 都不需要接线。
 *
 * 用法:
 *   const sort = useTableSort({ onSorted: () => { page.value = 1; void load() },
 *     clearTableSort: () => tableRef.value?.clearSort() })
 *   <el-table ref="tableRef" :cell-class-name="sort.cellClass" @sort-change="sort.onSortChange">
 *     <el-table-column prop="username" sortable="custom" />
 *   拉数参数里加 `...sort.sortParams()`,重置筛选时调 `sort.resetSort()`。
 */
export function useTableSort(options: {
  /** 排序变化后由视图执行:一般是回到第一页再拉数 */
  onSorted: () => void
  /** 清掉表头上的排序箭头(视图手里的 el-table 实例) */
  clearTableSort?: () => void
}) {
  const sortField = ref('')
  const sortOrder = ref('')

  /** 拼进分页参数:没有排序就不传这两个键,后端走接口默认排序 */
  function sortParams(): { sortField?: string; sortOrder?: string } {
    return sortField.value ? { sortField: sortField.value, sortOrder: sortOrder.value } : {}
  }

  function onSortChange(payload: { prop?: string; order?: string | null }) {
    const cleared = !payload.order
    const nextField = cleared ? '' : (payload.prop ?? '')
    const nextOrder = cleared ? '' : payload.order === 'descending' ? 'desc' : 'asc'
    // resetSort() 已把状态清空,随后 clearSort() 的回调会带 order=null 再进来,这里直接吃掉
    if (nextField === sortField.value && nextOrder === sortOrder.value) {
      return
    }
    sortField.value = nextField
    sortOrder.value = nextOrder
    options.onSorted()
  }

  /** 回到默认排序(不发请求,由调用方自己拉数) */
  function resetSort() {
    sortField.value = ''
    sortOrder.value = ''
    options.clearTableSort?.()
  }

  /**
   * 设置排序状态(用于列表配置的页面默认排序、重置筛选后恢复默认序)。
   * 只改状态、不发请求;表头箭头由视图调用 el-table.sort() 同步,
   * 由此触发的 sort-change 因字段/方向与当前状态相同会被 onSortChange 直接吃掉。
   */
  function setSort(field: string, order: string) {
    sortField.value = field
    sortOrder.value = order === 'desc' ? 'desc' : 'asc'
  }

  /**
   * 排序列整列淡底。表头居中和数字右对齐本来就让标题与内容错开,角标箭头离文字又有距离,
   * 只靠那 10px 的箭头说不出「这一列在排」,所以整列给一层淡底把三者串起来。
   * 优先级由 styles/index.css 的顺序保证:悬停 > 选中行 > 排序列淡底。
   */
  function cellClass({ column }: { column?: { property?: string } }) {
    return sortField.value !== '' && column?.property === sortField.value ? 'col-sorted' : ''
  }

  return {
    sortField,
    sortOrder,
    sortParams,
    onSortChange,
    resetSort,
    setSort,
    cellClass,
  }
}

export type TableSortHandle = ReturnType<typeof useTableSort>
