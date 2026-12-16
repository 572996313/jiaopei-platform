import {
  Grid,
  Histogram,
  Link,
  List,
  Odometer,
  PieChart,
  Tickets,
  TrendCharts,
} from '@element-plus/icons-vue'
import { registerWorkbenchCardType } from '@cornerstone/core/extension/module-extensions'
import StatCard from '@cornerstone/core/components/WorkbenchCards/StatCard.vue'
import ListCard from '@cornerstone/core/components/WorkbenchCards/ListCard.vue'
import TimelineCard from '@cornerstone/core/components/WorkbenchCards/TimelineCard.vue'
import LinksCard from '@cornerstone/core/components/WorkbenchCards/LinksCard.vue'
import KvCard from '@cornerstone/core/components/WorkbenchCards/KvCard.vue'
import BarChartCard from '@cornerstone/core/components/WorkbenchCards/BarChartCard.vue'
import LineChartCard from '@cornerstone/core/components/WorkbenchCards/LineChartCard.vue'
import PieChartCard from '@cornerstone/core/components/WorkbenchCards/PieChartCard.vue'
import { CARD_SIZE_OPTIONS } from '@cornerstone/core/views/workbench/workbenchDisplay'

/**
 * 底座内置的八种卡片样式能力：指标/列表/时间线/入口/键值 + 条形/折线/环形三种纯 SVG 图表。
 * 业务模块可继续用 registerWorkbenchCardType 追加自定义样式；卡片类型只决定"怎么画"，
 * 数据怎么来由卡片配置的 data.mode（none/request/adapter）决定，两者解耦。
 *
 * 每种类型都带一个通用字段 description（卡片副标题）：展示在卡片标题下方，
 * 与管理页实时预览共用，管理员不用翻源码就知道这张卡看什么。
 * group/icon 供搭建器左侧组件面板分组与展示。
 */

const DESCRIPTION_FIELD = {
  key: 'description',
  label: '卡片副标题',
  kind: 'text' as const,
  placeholder: '选填，展示在卡片标题下方的口径说明',
}

const EMPTY_TEXT_FIELD = {
  key: 'emptyText',
  label: '空态文案',
  kind: 'text' as const,
  placeholder: '缺省 暂无数据',
}

/** 所有卡片共用的高度档配置，运行时按它给卡片挂尺寸样式、管理页画布同步生效 */
const SIZE_FIELD = {
  key: 'size',
  label: '卡片高度',
  kind: 'select' as const,
  options: CARD_SIZE_OPTIONS.map((option) => ({ label: option.label, value: option.value })),
  placeholder: '自动（随内容）',
}

registerWorkbenchCardType({
  type: 'stat',
  label: '指标卡 stat',
  description: '一个数加一行说明。取数结果为 { value, hint } 或直接是数字/字符串，可用 settings.valueField 指字段。',
  group: '功能组件',
  icon: Odometer,
  component: StatCard,
  fields: [
    DESCRIPTION_FIELD,
    SIZE_FIELD,
    { key: 'hint', label: '数值下的说明文案（覆盖取数提示）', kind: 'text', placeholder: '如 今日的日课表' },
    { key: 'unit', label: '数值单位', kind: 'text', placeholder: '如 节、人' },
    { key: 'valueField', label: '数值字段路径', kind: 'text', placeholder: '缺省读 value' },
    { key: 'hintField', label: '说明字段路径', kind: 'text', placeholder: '缺省读 hint' },
  ],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'list',
  label: '列表卡 list',
  description: '逐条列出待办/提醒条目，取数结果为数组（每项含 title/text/meta 与可选 to/query）。',
  group: '功能组件',
  icon: List,
  component: ListCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'timeline',
  label: '时间线卡 timeline',
  description: '按时间顺序回看执行节奏，取数结果为数组（每项含 time/title/text/progress 与可选 tag）。',
  group: '功能组件',
  icon: Tickets,
  component: TimelineCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'links',
  label: '入口卡 links',
  description: '直达页面的静态入口，不请求数据；入口写在 settings.items [{ label, hint, to, query? }]。',
  group: '功能组件',
  icon: Link,
  component: LinksCard,
  fields: [
    DESCRIPTION_FIELD,
    SIZE_FIELD,
    {
      key: 'columns',
      label: '入口排列',
      kind: 'select',
      options: [
        { label: '自动（按宽度分栏）', value: 'auto' },
        { label: '单列', value: '1' },
        { label: '双列', value: '2' },
        { label: '三列', value: '3' },
      ],
      placeholder: '自动（按宽度分栏）',
    },
    { key: 'emptyText', label: '空态文案', kind: 'text', placeholder: '缺省 还没有配置入口' },
    {
      key: 'items',
      label: '入口条目',
      kind: 'items',
      placeholder: '每个条目是一个直达按钮',
      itemFields: [
        { key: 'label', label: '入口文案', kind: 'text', placeholder: '如 课表与点名' },
        { key: 'hint', label: '入口提示', kind: 'text', placeholder: '如 点名、结课、日周课表' },
        { key: 'to', label: '目标路径', kind: 'text', placeholder: '如 /schedule' },
      ],
    },
  ],
  defaultSettings: () => ({ size: 'auto', columns: 'auto', items: [] }),
})

registerWorkbenchCardType({
  type: 'kv',
  label: '键值卡 kv',
  description: '几行标签与值的摘要，取数结果为数组或 { 标签: 值 } 对象。',
  group: '功能组件',
  icon: Grid,
  component: KvCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'bar',
  label: '条形卡 bar',
  description:
    '横向条形图，适合排名或分类对比；取数结果为数组 [{ label, value }]，或 { labels: [], values: [] } / { items: [] }。',
  group: '图表组件',
  icon: Histogram,
  component: BarChartCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'line',
  label: '折线卡 line',
  description:
    '趋势折线图，支持多序列；取数结果为数组 [{ label, value }]，或 { labels: [], values: [] } / { labels: [], series: [{ name, values }] }。',
  group: '图表组件',
  icon: TrendCharts,
  component: LineChartCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})

registerWorkbenchCardType({
  type: 'pie',
  label: '环形卡 pie',
  description:
    '占比环形图；取数结果为数组 [{ label, value }]，或 { labels: [], values: [] } / { 标签: 数值 } 对象。',
  group: '图表组件',
  icon: PieChart,
  component: PieChartCard,
  fields: [DESCRIPTION_FIELD, SIZE_FIELD, EMPTY_TEXT_FIELD],
  defaultSettings: () => ({ size: 'auto' }),
})
