/**
 * 工具栏按钮分区（group）的共享口径：ConfigurableList 渲染与 ListConfigEditor 编辑共用。
 *
 * group 不是引擎写死的枚举：primary/inline 两个键是内置分区（渲染语义固定，不走字典），
 * 其余任意键都是下拉菜单分组——候选键与中文显示名收在系统字典 list_action_group 里，
 * 由各项目在「字典管理」按业务自行维护（条目名=菜单名、条目值=分组键）。
 * 配置里写了字典没有的键也能用：菜单名回退 more→「更多」、其余回退键名。
 */
export const ACTION_GROUP_DICT_TYPE = 'list_action_group'

/** 引擎内置分区：渲染语义固定，不进字典、不需要 groupLabel */
export const ACTION_RESERVED_GROUPS = ['primary', 'inline']

/** 编辑器下拉里内置分区这部分的固定选项；自定义分组候选来自字典 */
export const ACTION_RESERVED_GROUP_OPTIONS = [
  { value: 'primary', label: '主操作区 primary' },
  { value: 'inline', label: '连体按钮组 inline' },
]

/**
 * 自定义分组的缺省菜单名：字典条目名优先（改字典即改全局缺省名），
 * 没配字典时 more 兜底叫「更多」，其余回退键名。
 * 按钮上显式配置的 groupLabel 仍优先于此缺省值。
 */
export function defaultGroupLabel(group: string, dictLabels?: Record<string, string>): string {
  const dictName = dictLabels?.[group]?.trim()
  if (dictName) {
    return dictName
  }
  return group === 'more' ? '更多' : group
}
