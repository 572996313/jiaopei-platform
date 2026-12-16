/** 工作台卡片宽度档：四列网格里占几列，full=整行 */
export const CARD_SPAN_OPTIONS = ['1', '2', '3', 'full'] as const

export type CardSizePreset = 'auto' | 'compact' | 'standard' | 'tall'

export interface CardSizeOption {
  label: string
  value: CardSizePreset
  hint: string
}

export const CARD_SIZE_OPTIONS: CardSizeOption[] = [
  { label: '自动', value: 'auto', hint: '随内容高度，由所在行最高卡片决定' },
  { label: '紧凑', value: 'compact', hint: '压缩内边距与正文高度，适合轻量信息' },
  { label: '标准', value: 'standard', hint: '固定最小高度，适合图表与常规卡片' },
  { label: '加高', value: 'tall', hint: '加大最小高度，适合长列表与趋势图' },
]

export function cardSpanLabel(span: string): string {
  if (span === '2') {
    return '双列'
  }
  if (span === '3') {
    return '三列'
  }
  if (span === 'full') {
    return '整行'
  }
  return '单列'
}

export function normalizeCardSize(value: unknown): CardSizePreset {
  if (value === 'compact' || value === 'standard' || value === 'tall') {
    return value
  }
  return 'auto'
}

export function cardSizeLabelOf(value: unknown): string {
  const normalized = normalizeCardSize(value)
  return CARD_SIZE_OPTIONS.find((option) => option.value === normalized)?.label || '自动'
}

/** 返回卡片高度档对应的样式类；自动档不挂类，沿用类型默认样式 */
export function cardSizeClassOf(value: unknown): string {
  const normalized = normalizeCardSize(value)
  return normalized === 'auto' ? '' : `workbench-card-size-${normalized}`
}
