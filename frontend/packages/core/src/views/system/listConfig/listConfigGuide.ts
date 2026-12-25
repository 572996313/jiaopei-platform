import {
  OPTIONS_LOADER_OPTIONS,
  rendererChoices,
} from '@cornerstone/core/components/ListConfigEditor/types'

/**
 * 列表配置页「教程」弹窗的步骤与「字段速查」表内容。
 * 纯静态说明数据，从 ListConfigManagementView.vue 抽取，便于单独维护文案。
 */

export const guideSteps = [
  {
    title: '怎么加一列?',
    lines: [
      '进入「编辑」→「表格列」→ 点「添加列」。',
      '「数据字段名 prop」填后端返回的字段名(如 username);「列标题 label」填表头中文(如 账号)。',
      '想显示成日期、字典标签、开关样式,在表格的「渲染类型 type」里选对应类型；其余高级项点「更多」展开。',
      '顶部预览会按当前列配置实时渲染；点「从接口取样本比对」可取真实样本预览。',
      '调完点「创建配置 / 保存编辑」,保存后回到列表页刷新即可看到效果。',
    ],
  },
  {
    title: '怎么加一个查询条件(筛选)?',
    lines: [
      '进「编辑」→「查询条件」→ 点「添加查询条件」。',
      '「查询参数名 field」填查询参数(如 status);「标签 label」填筛选框前的文字。',
      '「控件类型 type」选输入框 / 下拉 / 字典下拉 / 日期。下拉可手填选项或引用现成数据源。',
      '注意:field 必须是后端分页接口支持的参数,否则填了不生效(详见字段速查)。',
    ],
  },
  {
    title: '怎么加一个按钮(比如「新增」)?',
    lines: [
      '进「编辑」→「操作」→ 点顶部「添加按钮 ▾」，选「新增/编辑/删除/批量删除/启用停用/独立表单/下载/接口操作」生成对应按钮，也可选「自定义按钮」。',
      '常用项直接在左侧表格里改：「按钮文案 label」「动作名 action」「位置」「点击行为 actionType」「样式」「功能键 featureKey」。',
      '功能键 featureKey 决定按钮对谁可见：从当前页面的页面功能里选，缺权限的人看不到也调不通；留空表示公开按钮。',
      '选中一行，右侧同屏配置：新增/编辑在「弹窗与表单」里选表单，在「提交接口」里填接口地址、请求方法；勾选语义与行规则也在右侧配。',
      '新增和编辑是两行独立按钮，可以各用一张表单、各走一个接口。',
      '行内留空时才回落到最下方「高级：页面默认值」里的默认配置。',
      '顶部「按钮预览」会按当前配置模拟工具栏与行内操作列；action 写错会不渲染，不确定动作名时看同页面已有按钮。',
    ],
  },
  {
    title: '怎么设置进页面先按哪列排?',
    lines: [
      '进「编辑」→「页面设置」→「默认排序 defaultSort」。',
      '点「添加排序列」可配多列,按行顺序生效:第一行是主排序,第二行起是次级排序(如「状态 asc → 创建时间 desc」);最多 5 列。',
      '排序字段只能从「表格列」里已勾选 sortable 的列中选,同一列不能重复;方向选倒序 desc 或正序 asc。',
      '留空则由后端实体注解/框架默认序兜底(通常创建时间倒序)。',
      '这些字段还必须在后端接口的排序白名单内,否则列表取数会返回 400(报错会列出可选字段)。',
    ],
  },
  {
    title: '怎么给「新增/编辑」弹窗加一个输入框?',
    lines: [
      '字段不再在列表配置里维护:进「表单配置」新建或编辑一张 mode=列表弹窗的表单,在里面加字段。',
      '回到「列表配置」→「操作」:分别选中「新增」「编辑」行，在右侧「弹窗与表单」里各选一张弹窗表单。',
      '字段名 field 填保存接口的字段名(如 displayName);标签 label 填弹窗里的文案。',
      '弹窗整页没配置字段时,页面上点新增/编辑会提示先配置。',
    ],
  },
  {
    title: '想改弹窗的标题、宽度或提交接口?',
    lines: [
      '页面级默认:进「编辑」→「操作」→ 最下方「高级：页面默认值」,改默认表单、标题、宽度与按钮文案。',
      '单个动作覆盖:选中「新增」「编辑」行，在右侧展开「弹窗外壳覆盖」直接填弹窗和提交接口;留空则用页面默认。',
      '新增和编辑可以是两张不同的表单、两个不同的接口,适合字段或提交规则不同的业务表单。',
    ],
  },
]

export interface FieldGuideRow {
  field: string
  meaning: string
  values: string
}

export interface FieldGuideGroup {
  title: string
  rows: FieldGuideRow[]
}

/** 说明表里的渲染器名字 = 底座内置 + 已装配业务模块登记的(未装配的模块不出现) */
const rendererValues = rendererChoices()
  .map((item) => item.value)
  .join(' / ')

/** 说明表里的数据源编码 = 底座内置候选;业务编码由「数据源配置」提供,编辑器可直接输入 */
const loaderValues = OPTIONS_LOADER_OPTIONS.map((item) => item.value).join(' / ')

export const fieldGuideGroups: FieldGuideGroup[] = [
  {
    title: '表格列(columns)',
    rows: [
      { field: 'prop', meaning: '数据字段名,对应后端返回的字段', values: '如 username、status' },
      { field: 'label', meaning: '列标题,表头显示的中文', values: '如 账号、状态' },
      {
        field: 'type',
        meaning: '渲染类型',
        values: 'text(默认) / datetime / dict / boolean / tags / map',
      },
      { field: 'width', meaning: '列固定宽度', values: '数字,如 150' },
      { field: 'minWidth', meaning: '列最小宽度', values: '数字,如 140' },
      {
        field: 'showOverflowTooltip',
        meaning: '内容过长时显示省略 + 悬浮全文',
        values: 'true / false',
      },
      {
        field: 'dictType',
        meaning: 'type=dict 时的字典类型编码',
        values: '如 common_status(启用/停用)',
      },
      {
        field: 'tagTypeMap',
        meaning: '值 → 标签颜色(配色板见图册)',
        values: '如 active→success(绿)、disabled→info(灰)',
      },
      {
        field: 'trueLabel / falseLabel',
        meaning: 'type=boolean 的是/否文案',
        values: '如 是 / 否',
      },
      { field: 'valueMap', meaning: 'type=map 的值翻译映射', values: '如 auth→认证、system→系统' },
      {
        field: 'renderer',
        meaning: '特殊渲染器(普通列不要填)',
        values: rendererValues,
      },
    ],
  },
  {
    title: '查询条件(query)',
    rows: [
      {
        field: 'field',
        meaning: '查询参数名,必须后端支持',
        values: '如 keyword、status、institutionId',
      },
      { field: 'label', meaning: '筛选框前的文字', values: '如 关键字、状态' },
      { field: 'type', meaning: '控件类型', values: 'input / select / dict-select / date' },
      { field: 'placeholder', meaning: '输入框内的灰色提示', values: '如 请输入账号' },
      { field: 'defaultValue', meaning: '进入页面时默认带上的值', values: '如 active' },
      {
        field: 'options / optionsLoader',
        meaning: '下拉选项:手填列表 / 引用现成数据源',
        values: `数据源:${loaderValues};业务数据源编码在「数据源配置」里维护,可直接输入`,
      },
      { field: 'dictType', meaning: 'type=dict-select 时的字典类型', values: '如 common_status' },
    ],
  },
  {
    title: '按钮(actions)',
    rows: [
      {
        field: 'action',
        meaning: '页面代码里注册的动作名',
        values: '如 user-create、role-delete (写错不渲染)',
      },
      { field: 'label', meaning: '按钮显示文字', values: '如 新增用户、删除' },
      {
        field: 'position',
        meaning: '按钮位置(toolbar 的编辑/删除/启停作用于勾选行)',
        values: 'toolbar(表格上方) / row(行内)',
      },
      { field: 'buttonType', meaning: '按钮样式', values: 'primary / default / text / danger' },
      {
        field: 'featureKey',
        meaning: '按钮可见所需的页面功能键(不填=公开按钮)；须属于当前页面',
        values: '从「页面功能」里本页启用的功能中选，如 user-create',
      },
      {
        field: 'actionType',
        meaning: '点击后的行为；全部类型在编辑器里平铺可选，留空按 custom 处理（不再按名称推断）',
        values:
          'create / edit / delete / batch-delete / toggle-status / form / download / request / custom（分配角色、重置密码等业务动作选 custom，由页面代码实现）',
      },
      {
        field: 'formKey',
        meaning: '该按钮打开哪张表单:create/edit 选列表弹窗表单；form 选独立表单',
        values: '在「表单配置」页维护，如 system-configs:create',
      },
      {
        field: 'dialog',
        meaning: 'create/edit 的动作级弹窗外壳覆盖(标题/宽度/按钮/成功提示/是否刷新)',
        values: '{"title":"新增参数","width":"680px","successMessage":"已创建"}',
      },
      {
        field: 'submit',
        meaning: '右侧「提交接口」里的接口地址；留空才走「高级：页面默认值」',
        values:
          '{"api":"/system/config","method":"POST","payload":{"fields":["configKey"]}}；编辑用 {id} 占位',
      },
      {
        field: 'submit(下载/请求)',
        meaning: 'download 走 Blob 另存为，request 走普通请求后刷新；两者都支持 {id}/{字段名} 占位',
        values:
          '{"api":"/system/files/{id}/content","method":"GET","fileName":"{name}"} / {"api":"/system/files/cleanup-orphans","method":"POST","reloadAfterSubmit":true}',
      },
      {
        field: 'confirmTitle / confirmMessage',
        meaning: 'delete/batch-delete/request 的确认框标题与正文；正文支持 {name} 与 {Resource}',
        values: '{"confirmTitle":"删除文件"}；request 两项都留空则直接执行',
      },
      {
        field: 'successMessage',
        meaning: 'request 的成功提示；{result} 为响应 data（如清理条数）',
        values: '{"successMessage":"本次清理 {result} 个文件"}',
      },
      {
        field: 'selectionMode / seedFromSelection',
        meaning: '工具栏动作的勾选数量（single=恰好一条）；create 可从勾选行预填表单字段',
        values: 'selectionMode="single"；seedFromSelection={"parentId":"id"}',
      },
      {
        field: 'visibleWhen / disabledWhen',
        meaning: '行内按钮：条件不成立就不显示 / 条件成立就置灰',
        values: '{"field":"isSystem","op":"eq","value":true}；op 支持 eq/ne/in/notIn/empty/notEmpty/truthy/falsy',
      },
      {
        field: 'skipWhen / skippedLabel',
        meaning: '工具栏删除 / 批量删除：命中的行自动跳过，及跳过原因短语',
        values: '{"field":"bizId","op":"notEmpty"} / "已绑定业务数据"',
      },
    ],
  },
  {
    title: '弹窗表单字段(form，在「表单配置」维护)',
    rows: [
      {
        field: 'field',
        meaning: '表单字段名(与保存接口字段一致)',
        values: '如 displayName、phone',
      },
      { field: 'label', meaning: '字段标题', values: '如 显示名称' },
      {
        field: 'type',
        meaning: '控件类型',
        values:
          'input / password / textarea / number / select / dict-select / switch / checkbox-group / radio / permission-groups / date / tags / custom',
      },
      { field: 'placeholder', meaning: '输入提示', values: '如 请输入姓名' },
      { field: 'tip', meaning: '字段下方的辅助说明', values: '可空' },
      { field: 'gridSpan', meaning: '占一行 / 半行', values: '1(半行,默认) / 2(整行)' },
      {
        field: 'showOn / disabledOn',
        meaning: '新增/编辑时的显示与禁用',
        values: '["create"] / ["edit"] / ["create","edit"]',
      },
      {
        field: 'options / optionsLoader',
        meaning: '下拉/单选/多选的选项来源',
        values: '同查询条件',
      },
      { field: 'dictType', meaning: 'type=dict-select 的字典类型', values: '如 common_status' },
      { field: 'required', meaning: '是否必填', values: 'true / false' },
      { field: 'defaultValue', meaning: '新增时的初始值', values: '开关填 true/false,数字填数字' },
      {
        field: 'maxlength / min / max / rows',
        meaning: '输入限制(按控件类型显示)',
        values: '数字',
      },
      { field: 'clearable', meaning: '是否可一键清空', values: 'true / false' },
      { field: 'onChange', meaning: '字段联动钩子(普通配置不用填)', values: '页面注册的钩子名' },
    ],
  },
  {
    title: '页面设置(page)',
    rows: [
      {
        field: 'description',
        meaning: '说明行(只写「怎么生效」;页面标题取菜单名,条数由分页器承担)',
        values: '如 配置改完保存即生效',
      },
      { field: 'emptyText', meaning: '表格空数据文案', values: '暂无数据' },
      {
        field: 'paged',
        meaning: '是否分页取数;填 false 走全量数组接口(不显示分页器,排序仍走后端)',
        values: 'true / false(缺省 true)',
      },
      {
        field: 'queryConditions',
        meaning:
          '筛选是否统一走 conditions 协议(后端须已接入 QueryConditionSupport 或 @QueryField 注解)',
        values: 'true / false(缺省 false)',
      },
      {
        field: 'defaultSort',
        meaning: '页面默认排序,可多列、按数组顺序生效;前端进页面时显式下发,覆盖后端注解默认序',
        values:
          '{"field":"createdAt","order":"desc"} 或数组 [{...},{...}](最多 5 列);field 须是 sortable 列且在后端白名单内',
      },
      {
        field: 'rowKey / displayField',
        meaning: '行主键与行展示字段;缺省 id / 按 name、displayName 等猜测',
        values: '如 fileId / fileName',
      },
      {
        field: 'selectableWhen',
        meaning: '勾选框可用规则;条件不成立的行不渲染勾选框,也不会被批量操作选中',
        values: '{"field":"bizId","op":"empty"}；op 同动作行规则',
      },
    ],
  },
  {
    title: '弹窗显示(dialog，页面默认)',
    rows: [
      {
        field: 'formKey',
        meaning: '默认弹窗表单键；动作没单独选表单时使用',
        values: '如 system-configs:dialog',
      },
      { field: 'width', meaning: '弹窗宽度', values: '如 680px' },
      { field: 'createTitle / editTitle', meaning: '新增/编辑标题', values: '如 新增用户' },
      { field: 'submitText / cancelText', meaning: '底部按钮文案', values: '保存 / 取消' },
      { field: 'createMessage / updateMessage', meaning: '成功提示', values: '如 用户已创建' },
      { field: 'reloadAfterSubmit', meaning: '提交后是否刷新列表', values: 'true / false' },
    ],
  },
]
