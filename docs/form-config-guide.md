# 通用表单配置使用教程

> 目标读者：需要在页面里维护新增/编辑弹窗、详情、审批、跨资源编辑等表单的产品 / 运营 / 实施同学。
> 入口：**低代码配置 → 表单配置**。
> 本文讲清楚三件事：表单配置怎么维护、页面动作怎么引用、出问题时怎么查。

---

## 1. 它和「列表配置」是什么关系？

列表页的**新增/编辑弹窗**也从这里取表单定义：

| | 列表配置 `sys_list_config` | 表单配置 `sys_form_config` |
|---|---|---|
| 归属 | 一条列表配置 | 独立一张表，按 `formKey` 全局唯一 |
| 负责 | 表格列 / 查询条件 / 页面设置 / 操作页按钮（用哪张表单、详情接口、提交接口） | 表单字段、布局、校验、数据源、提交 |
| 新增/编辑弹窗 | 动作级 `actions_json[].formKey` 或页面默认 `dialog_json.formKey` 指向一张 `mode=dialog` 表单 | `mode=dialog`：字段与布局，可选提交字段策略 |
| 详情 / 审批 / 业务动作 | 按钮 `actionType=form` + `formKey` | `view` / `action` / `create` / `edit` 等模式 |

一句话：**表单的字段和布局全在「表单配置」维护；列表配置只负责「用哪张表单」和「怎么提交」。**
新增和编辑可以各自引用不同的 `mode=dialog` 表单：在「列表配置 → 操作」里
分别给「新增」「编辑」卡片选 `formKey`。卡片没选时，才回落到「操作 → 高级：页面默认值 →
默认弹窗」的页面级 `dialog_json.formKey`。
历史上内嵌在列表配置里的 `form_json` 仍作为本版本兜底，但编辑器已不再提供修改入口，
新配置请统一使用 `formKey`。

---

## 2. 管理页能做什么

管理页左侧是按后台菜单结构归类的导航树：**顶级目录 → 菜单页面 → 该页面下的表单**。
表单本身只存 `resourceCode`，菜单归属由同资源的列表配置反查得到；反查不到的表单
（跨资源表单，或资源还没接入列表配置）统一放在「未关联资源的表单」节点下。
树顶部可以搜索菜单名，节点右侧显示表单数量；选中节点后右侧表格只显示该范围内的表单，
原有的关键字 / 资源编码 / 模式 / 状态筛选继续生效。左侧菜单树加载失败时，
仍可通过「全部表单」平铺查看。

| 操作 | 说明 |
|---|---|
| 新增 | 填表单键、名称、模式、容器，再可视化编辑字段与提交行为 |
| 编辑 | 可视化页签改字段/数据源/初始值/提交；高级键切 JSON |
| 预览 | 用示例数据渲染真实表单组件，**不会调用接口、不会写库** |
| 复制 | 以现有表单为模板新建一张，表单键给建议值，保存前需确认不重复 |
| 使用处 | 扫描所有列表配置的 `actions_json` 与 `dialog_json.formKey`，列出引用这张表单的按钮和新增/编辑弹窗 |
| 启停 | 列表内直接切换；停用后运行时取不到定义，引用它的按钮打不开 |
| 删除 | 仍被列表动作引用时**拒绝删除**，并可直接打开「使用处」查看 |

### 表单键 formKey

全局唯一，格式 `资源:用途`，例如：

- `system-operlogs:detail`（操作日志详情）
- `system-configs:dialog`（系统参数新增/编辑共用弹窗；需要区分字段时可新建
  `system-configs:create` / `system-configs:edit`）
- `education-students:approve`（学员审批）
- `education-classes:assign-teacher`（跨资源编辑）

只能用小写字母、数字、中划线；**建好后不可修改**。修改用途请新建一张再切换引用。

### 表单模式 mode

| 模式 | 运行时 | 是否需要 submit |
|---|---|---|
| `view` | 只读详情，渲染 `ConfigurableDetail` | 不需要 |
| `create` | 新增表单，提交分支 `submit.create` | 需要 |
| `edit` | 编辑表单，提交分支 `submit.update` | 需要 |
| `action` | 业务动作，提交分支 `submit.action` | 需要 |
| `dialog` | 仅供列表「新增/编辑」弹窗引用，字段与布局（`fields` / `layout`）；可选 `submit.payload` 声明提交字段策略 | 不需要提交分支；接口仍由列表页动作级 `submit` / `detail` / `crud_json` / 宿主负责 |

`dialog` 模式不能通过按钮 `actionType=form` 直接打开；运行时若发现模式不符会给出中文提示。
`dialog` 表单可在「列表配置 → 操作」的新增/编辑卡片里分别选择，
也可在「操作 → 高级：页面默认值 → 默认弹窗」里设为页面默认。

`dialog` 表单的「提交字段」页签用来维护新增/编辑提交时保留哪些字段、哪些去首尾空格、
哪些空串转 `null`（存 `config_json.submit.payload.create/update`，与 `crud_json.payload` 同构）。
打开「本表单接管提交字段」后，运行时按这里的规则组装请求体；关闭则沿用列表配置里的旧
`crud_json.payload`。某一种模式一个字段都不勾时，该模式也回落到旧配置。
注意 `dialog` 的 `submit` 只允许 `payload`，写 `api` / `method` / 分支不会生效，保存时会被后端拒绝。

运行时提交体优先级：动作级 `submit.payload`（旧 JSON 兼容）→ 宿主代码
`buildCreatePayload` / `buildUpdatePayload`（含业务组装，优先于声明式配置）→
表单 `submit.payload` → `crud_json.payload`（旧页面兜底）→ 原样提交表单值。

### 容器 container

- `dialog`：弹窗，宽度取配置里的 `width`（缺省 640px）
- `drawer`：抽屉，宽度缺省 520px

---

## 3. 页面怎么引用

在「列表配置」的按钮里配：

```json
[
  {
    "action": "operlog-detail",
    "label": "详情",
    "position": "row",
    "permission": "system:operlog:read",
    "actionType": "form",
    "formKey": "system-operlogs:detail"
  }
]
```

- `actionType` 必须是 `form`，`formKey` 必须是启用中的表单。
- 行内按钮直接把当前行作为 `row.*` 表达式数据；工具栏按钮需要恰好勾选 1 行。
- 可用 `formParams` 追加静态参数，供 `params.*` 表达式使用：

```json
{
  "actionType": "form",
  "formKey": "education-students:approve",
  "formParams": { "scene": "roster" }
}
```

> 表单配置编辑器里的 formKey 下拉只列**启用中**的表单；接口失败时仍可手输。

---

## 4. 可视化编辑

编辑弹窗分为五个页签：

### 4.1 字段

| 列 | 说明 |
|---|---|
| 字段名 field | 与后端 DTO 字段一致；重复字段名会被本地校验拦下 |
| 标签 label | 界面显示的中文 |
| 控件类型 type | 只读模式用 `text/pre/json/datetime/date/number/boolean/tags/map/dict/renderer/custom`；可编辑用 `input/password/textarea/number/select/dict-select/switch/checkbox-group/radio/permission-groups/date/tags/code-list/custom` |
| 必填 | 仅可编辑表单；只读表单没有这一列 |
| 跨列 gridSpan | 在栅格中占几列（1~4） |
| 类型专属配置 | 字典编码、渲染器、`optionsLoader`、占位提示等按类型显示 |
| 高级 | 直接编辑该字段的完整 JSON，可配 `options/rules/showOn/disabledOn/defaultValue` 等 |

顶部还可以配 `title/width/labelWidth/labelPosition/gridColumns/description/submitText`。

- `code-list`：文本域录入、**字符串数组提交**。逗号（中英文）、分号、换行都会作为分隔符，保存前自动去空、去重，适合批量粘贴权限码、手机号一类的清单。初始值给数组或文本都能识别；`rows` 控制文本框高度。
- `description`：表单顶部黄色提示条的正文，用于告知风险或操作边界；不配则不显示。
- `submitText`：提交按钮文案；缺省按模式显示「提交」/「保存」。

### 4.2 数据源 dataSource

| type | 含义 |
|---|---|
| `none` | 不取数；新增、业务动作常用 |
| `row` | 直接使用列表当前行（详情常用） |
| `api` | 按站内相对路径拉取，支持 `{id}` 占位、`path/query` 参数、`map` 返回值映射 |

`api` 只允许以 `/` 开头的站内路径，禁止外链、`..`、反斜杠与空格。目标接口自身仍会校验登录、权限与租户范围。

### 4.3 初始值 initial

在数据源结果之上覆盖字段初值，值是表达式：

```json
{
  "status": "const:0",
  "institutionId": "row.institutionId"
}
```

### 4.4 提交 submit

当前模式对应的分支是必填的：

```json
{
  "update": {
    "api": "/education/students/{id}",
    "method": "PUT",
    "path": { "id": "row.id" },
    "payload": {
      "name": "form.name",
      "status": "form.status"
    }
  },
  "successMessage": "已保存",
  "closeOnSuccess": true,
  "reload": "auto"
}
```

公共项：`successMessage`、`confirm`（提交前二次确认文案）、`closeOnSuccess`、`reload`。

### 4.5 JSON

高级配置入口。可视化保存只改它认识的键，`rules/showOn/options` 等会**原样保留**；
切回可视化前 JSON 必须合法，否则会停在 JSON 页签并提示错误。

### 表达式白名单

不做 `eval`，只认这些根：

| 表达式 | 含义 |
|---|---|
| `row.*` | 列表行数据 |
| `params.*` | 打开表单时传入的参数（含 `formParams`） |
| `context.*` | 宿主渲染上下文（`optionsLoader` 等） |
| `form.*` | 当前表单值（提交时可用） |
| `data.*` | 数据来源接口返回的数据 |
| `const:常量` | 布尔/数字/null 会类型化解析；`const:{"a":1}` / `const:[1,2]` 解析为 JSON |
| `{ "const": 任意值 }` | 显式常量对象 |

---

## 5. 预览

- 点列表行的「预览」，左侧是示例数据 JSON，右侧是真实组件渲染。
- 示例数据按字段类型自动生成；可手工修改后点「应用数据」。
- 只读模式渲染 `ConfigurableDetail`；可编辑模式渲染 `ConfigurableForm`，可点「校验表单」「查看当前值」。
- **预览不会调用表单自身的 `dataSource.api`，也不会提交**；`dataSource.type=api` 的表单请在示例数据里直接填值。
  字段的 `optionsLoader` 仍可能读取配置化数据源（只读）。
- 停用中的表单也能预览（直接用管理页手里的 configJson，不走运行时缓存）。

---

## 6. 使用处与删除守卫

「使用处」会逐条解析 `sys_list_config.actions_json` 和 `dialog_json`，做 `formKey` 精确匹配（不是字符串模糊搜索），返回：

- 列表资源编码 / 名称 / 菜单编码
- 按钮动作名、文案、位置（`dialog_json.formKey` 引用显示为「新增/编辑弹窗」）
- 列表配置状态

删除时若仍有引用，后端返回中文 400，前端直接弹出使用处。处理顺序：

1. 如果只是暂时不用：直接**停用**表单。
2. 如果确认要删：先到「列表配置」删除或改掉对应按钮 / 弹窗表单引用。
3. 再回来删除表单。

> 不要靠「先删表单再修页面」——引用还在时按钮运行时会报表单定义不存在。

---

## 7. 接口与权限

| 接口 | 权限 | 用途 |
|---|---|---|
| `GET /api/system/form-configs/definitions?keys=a,b` | 登录 | 运行时按 formKey 批量取启用定义 |
| `GET /api/system/form-configs/options?keyword=` | 登录 | 列表配置编辑器的 formKey 下拉元数据 |
| `GET /api/system/form-configs/menu-options` | `system:form-config:manage` | 管理页左树的菜单目录（后台端目录+页面，不含按钮） |
| `GET /api/system/form-configs` | `system:form-config:manage` | 管理页列表（每条附带由 `resourceCode` 反查出的 `menuCode`） |
| `POST /api/system/form-configs` | 同上 | 新增 |
| `PUT /api/system/form-configs/{id}` | 同上 | 更新（带 version 乐观锁） |
| `PUT /api/system/form-configs/{id}/status` | 同上 | 启停（只改状态） |
| `GET /api/system/form-configs/{id}/usages` | 同上 | 使用处扫描 |
| `DELETE /api/system/form-configs/{id}` | 同上 | 删除（有引用时拒绝） |

运行时定义只返回 `active` 的表单；停用后前端定义缓存会失效，再打开会重新拉取。

---

## 8. 常见问题

**Q：保存提示「控件类型不支持」？**
A：检查表单模式与字段类型。`view` 只能用详情类型，`input/select/switch` 等属于可编辑类型；改模式后要同步改字段类型。

**Q：保存提示「需要配置 update 分支」？**
A：`edit` 模式必须有 `submit.update`，`create`/`action` 同理。到「提交」页签点「配置该分支」并填接口地址。
`dialog` 模式不需要提交分支，它给列表新增/编辑弹窗提供字段、布局，以及可选的
`submit.payload` 提交字段策略。

**Q：列表的新增/编辑弹窗字段去哪改？**
A：到「表单配置」找到对应的 `mode=dialog` 表单改字段/布局；列表配置的「操作」只负责给按钮选 `formKey`、配弹窗外壳和提交接口。
如果列表页提示「弹窗表单不存在或已停用」，检查表单是否启用、key 是否与按钮级 `formKey` 或页面默认 `dialog_json.formKey` 一致、模式是否为 `dialog`。

**Q：页面按钮点了没反应？**
A：依次检查：表单是否启用、`actionType` 是否为 `form`、`formKey` 是否拼写一致、当前用户是否有按钮权限。浏览器控制台会有 `ConfigurableCrudPage` 的中文告警。

**Q：表单改了但页面还是旧的？**
A：前端按 formKey 缓存定义。保存/启停/删除后管理页会自动失效缓存；其他标签页刷新页面即可。

**Q：跨资源表单怎么配？**
A：表单的 `resourceCode` 可以留空；数据源用 `api` 拉目标资源，或直接依赖打开方传入的 `row/params`；提交接口指向目标资源自己的接口。

---

## 9. 当前边界

- 可视化编辑器覆盖常用键；字段级 `rules`、`showOn`、`disabledOn`、`options` 等仍在 JSON / 字段「高级」里编辑。
- 预览不模拟 `dataSource` 的真实接口调用。
- 暂不支持参数化异步 `optionsLoader`、字段级后端错误映射、表单版本历史（后续能力）。
- 表单配置只决定界面怎么展示与调用，**不能绕过**目标接口的权限、租户与数据校验。
