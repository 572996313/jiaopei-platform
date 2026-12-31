# 页面可配置化 — 配置契约

> 本文档是「配置驱动 CRUD 页面」的**配置结构规范**。前端能读取下列字段;后端
> `sys_list_config` 已为 `columns_json` / `query_json` / `actions_json` / `form_json` /
> `page_json` / `dialog_json` / `crud_json` 建列并透传,可在「列表配置」管理页编辑生效。
> `form_json` 已停用（仅作本版本回退兜底），弹窗表单统一改由 `dialog_json.formKey`
> 指向「表单配置」里 `mode=dialog` 的表单。
> 字段置空仍回到默认行为,不影响现有页面;配置装不下的能力才由
> `views/resourcePageDefinitions.ts` 的宿主扩展接管。

## 目标

把「每个页面写死的部分」收敛成前端可读、后端可存的配置。前端的 `ConfigurableCrudPage`
组件消费 `sys_list_config` 的一条资源配置,并按 `resourceCode` 装配:

- 列表列 / 查询区 / 按钮渲染 —— `columns_json` / `query_json` / `actions_json`
- 弹窗表单 —— `dialog_json.formKey` 引用「表单配置」`sys_form_config` 中 `mode=dialog` 的表单
  （字段 / 布局 / 校验在表单配置维护，列表配置不再内嵌表单字段）
- 页面壳(说明 / 空态 / 分页模式 / 默认排序 / 查询协议) —— `page_json`
- 弹窗壳(宽度 / 标题 / 按钮文案 / 成功提示 / 提交后刷新) —— `dialog_json`(页面默认)，可按动作覆盖
- 按钮动作类型(决定默认点击行为) —— `actions_json[].actionType`
- **按钮级表单 / 弹窗外壳 / 提交接口** —— `actions_json[].formKey` / `dialog` / `submit`
- **行级规则(显隐 / 禁用 / 批量删除跳过)** —— `actions_json[].visibleWhen / disabledWhen / skipWhen`
- **通用 REST 接口与 payload 策略** —— `crud_json`(资源默认，动作级可覆盖)

已配置化能力的详细说明见前端组件的类型定义:
`frontend/packages/core/src/components/ConfigurableCrudPage/types.ts`。

---

## 1. `page_json`(页面壳)

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| description | string | 否 | 空 | 表格上方一行说明,只写「怎么生效」这一类 |
| emptyText | string | 否 | 暂无数据 | 表格空态文案 |
| paged | boolean | 否 | true | 是否分页取数;`false`=全量数组接口,前端本地排序并隐藏分页器 |
| tree | boolean | 否 | false | 树表模式。接口直接返回嵌套 `children` 的数组(必须同时 `paged=false`,保存时校验),前端交给 `el-table` 的树形渲染,不显示分页器与排序箭头 |
| childrenField | string | 否 | `children` | 树表下子节点数组的字段名;后端返回结构不是 `children` 时改这里 |
| defaultExpandAll | boolean | 否 | true | 树表进页面是否默认展开全部节点;层级很深时关掉,只展开第一层 |
| queryConditions | boolean | 否 | false | 是否走 `conditions` 查询协议;打开后所有筛选项(含 `eq`)并入 `conditions` JSON,区间控件拆成 `gte`/`lte` 两条。后端接口必须已接入 `QueryConditionSupport` 或实体 `@QueryField` 注解,否则条件会被静默忽略 |
| defaultSort | object / array | 否 | 无 | 页面默认排序。单个对象 `{"field":"createdAt","order":"desc"}` 为单列(旧形状),数组 `[{"field":"status","order":"asc"},{"field":"createdAt","order":"desc"}]` 为多列,按数组顺序生效(第一项是主排序),最多 5 列。每项 `field` 必须同时是 `columns_json` 里 `sortable=true` 的列(保存时交叉校验,且同一字段不能重复)和后端接口排序白名单内的字段;`order` 取 `asc`/`desc`,缺省 `asc`。前端进页面时显式下发:单列走 `sortField/sortOrder`,多列走 `sorts`(JSON 数组字符串),优先级高于后端实体 `@QueryField(defaultSort=...)` 与框架默认序 |

页面主标题不在此配置:页头 `h1` 取的就是菜单节点名(`sys_menu.menuName`),卡片再写一遍属于重复展示。
条数同样不配:分页表由分页器总数承担,不分页的表都是刻意选定的小体量表(见 AGENTS.md 分页边界)。
因此历史上种过的 `title` / `showCount` / `countFormat` 三个键已由 V49 从 `page_json` 清除,前端也不再解析——
**配了不生效的键一律不留**。

示例:

```json
{
  "description": "维护全局键值参数(token 有效期、密码强度策略等)",
  "emptyText": "暂无数据",
  "defaultSort": [
    { "field": "status", "order": "asc" },
    { "field": "createdAt", "order": "desc" }
  ]
}
```

### 1.1 页面模板与资源定义

页面入口支持两种维护方式，都在「菜单管理」里选：

| 方式 | `component` 存什么 | 页面怎么渲染 |
|---|---|---|
| **自定义组件**（原方式，默认） | 组件路径/标识，原样保存 | 由代码静态路由承载，和以前完全一样 |
| **低代码配置** | 前端组件**注册键** + `props_json` 参数 | 由 `views/MenuDrivenPage.vue` 按注册表渲染 |

低代码配置的一行示例（`menu_type = 'menu'`）：

```sql
-- path       = '/system/operlogs'
-- component  = 'configurable-list'
-- props_json = '{"resourceCode":"system-operlogs"}'
```

低代码页由兜底路由 `:pathMatch(.*)*`（`views/MenuDrivenPage.vue`）承接：用当前用户**已授权**的
菜单树按 `path` 精确匹配节点，再按 `component` 到 `router/page-components.ts` 的注册表取组件，
按注册表声明的 `props` 从 `props_json` 过滤后传入。静态路由按路径打分优先，所以两种方式可以共存：
没迁移的页继续用自定义 + 静态路由；迁完删掉静态路由即可。**不强制所有页面都用低代码。**

- **新增零代码列表页 = 新增菜单节点**：在「列表配置」建好资源，再到「菜单管理」新建页面节点
  （路径自定），「前端组件」切到「低代码配置」→ 选「通用配置化列表页」→ 把「列表配置」选成
  刚才的资源即可，无需改路由文件。
- **零宿主逻辑页**（如操作日志、系统参数）：列 / 筛选 / 按钮 / 表单 / 详情 / 接口 /
  payload / 行规则全部来自配置，不需要登记任何代码。这两页已作为首批迁到菜单驱动（V164）。
- **有宿主实现的页**：只有当能力装不进配置时才把扩展登记在
  `views/resourcePageDefinitions.ts`——如 `fixedParams`（机构/校区安全范围）、
  跨字段校验、自定义多表/工作区弹窗、复杂业务动作、表单 `optionsLoader` 的业务数据源上下文。
  常规 REST 接口、字段裁剪、trim、空串转 null、内置参数跳过都走 `crud_json` / `actions_json`，
  不再为这类逻辑写宿主代码。
  这类页同样走菜单驱动：菜单 `component='configurable-list'` + `props_json.resourceCode`，
  资源定义里按需给 `fieldSlots`（表单自定义字段插槽）、`crud`（接口/初始值/删除副作用）、
  `actions`（自定义动作处理器）等扩展，**不需要静态路由**。组织架构页即此形态：
  只有 `parentId` 的树形选择控件和「删除当前机构后刷新机构 store」两处宿主代码，
  其余全部来自 `sys_list_config` / `sys_form_config`。
- **页面模板也可以自带宿主壳**：注册表里的每个 key 都是一个模板，不限于「纯列表」。
  部门管理用 `org-tree-list`：左侧组织树选范围（算 `fixedParams`）、右侧还是
  `ConfigurableCrudPage`，宿主只负责换组织后 `resetAndReload()`、跨组织跳转、
  两个自定义字段控件（`DepartmentParentSelect` / `DepartmentLeaderSelect`）。
  按组织隔离的树表页优先复用这个模板，别再手写。模板的 `props` 仍只有
  `resourceCode`（`source: 'list-config'`），菜单侧照常选「列表配置」。
- 只有完全手写、不基于配置化列表的页面才继续用静态路由 + 自定义组件。
- `fixedParams`（机构/校区范围）属于安全边界，不作为 `page_json` 配置项，仍由资源定义按当前范围计算。

## 2. `dialog_json`(弹窗壳)

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| formKey | string | 否 | 空 | 引用 `sys_form_config` 中 `mode=dialog` 的表单 key，决定新增/编辑弹窗的字段与布局；留空时回退到旧的 `form_json`（本版本兼容，后续版本移除） |
| width | string | 否 | `640px` | 弹窗宽度 |
| createTitle | string | 否 | `新增{name}` | 新增标题,`{name}`=资源名 |
| editTitle | string | 否 | `编辑{name}` | 编辑标题 |
| submitText | string | 否 | `保存` | 提交按钮文案 |
| cancelText | string | 否 | `取消` | 取消按钮文案 |
| createMessage | string | 否 | `{name}已创建` | 新增成功 toast |
| updateMessage | string | 否 | `{name}已更新` | 编辑成功 toast |
| reloadAfterSubmit | boolean | 否 | true | 提交成功后是否重拉列表 |

示例:

```json
{
  "formKey": "system-configs:dialog",
  "width": "680px",
  "createTitle": "新增角色",
  "editTitle": "编辑角色",
  "submitText": "保存",
  "createMessage": "角色已创建",
  "updateMessage": "角色已更新",
  "reloadAfterSubmit": true
}
```

`mode=dialog` 的表单描述字段与布局（`fields` / `layout`），可额外声明
`submit.payload` 作为新增/编辑的提交字段策略（结构见下）；不含 `dataSource` 与提交分支：
取初始值、提交接口仍由列表页的 `crud_json` 和宿主 `CrudPageOptions`
（`buildInitial` / `beforeSubmit` / `createApi` 等）负责。`FormSurface` 运行时会拒绝
以 `actionType=form` 的方式直接打开 `mode=dialog` 表单。

```json
{
  "submit": {
    "payload": {
      "create": {"fields": ["name", "status"], "trim": ["name"], "emptyToNull": ["remark"]},
      "update": {"fields": ["name", "status"], "trim": ["name"]}
    }
  }
}
```

`submit.payload` 与 `crud_json.payload` 同构，只对 dialog 表单生效；`dialog` 的
`submit` 不允许再写 `api` / `method` / 提交分支（保存时后端会拒绝）。
`mode=action` 等独立表单的 `config_json` 结构（字段类型、`dataSource` / `initial` /
`submit`、`description` / `submitText`）见 [form-config-guide.md](form-config-guide.md)。

## 3. `crud_json`(通用 CRUD 接口与 payload)

描述页面「怎么调接口」；为空时由宿主 `CrudPageOptions` 接管。
`payload` 是旧版提交字段策略，仍兼容读取，但新增配置请改到「表单配置 → 提交字段」
（dialog 表单的 `submit.payload`）。
`api.mode` 目前只支持 `rest`，按 REST 约定拼接：

| 操作 | 默认请求 |
|---|---|
| 新增 | `POST {base}` |
| 编辑 | `PUT {base}/{id}` |
| 删除 | `DELETE {base}/{id}` |
| 批量删除 | `POST {base}/batch-delete`，body `{"ids":[...]}` |

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| api.mode | string | 否 | `rest` | 目前仅支持 `rest` |
| api.base | string | 否 | `endpoint` 去掉末尾 `/page` | REST 根路径，必须相对 `/api`，以 `/` 开头 |
| api.idField | string | 否 | `id` | 行主键字段名；批量删除从这里取 id |
| api.create.path / update.path / delete.path | string | 否 | 见上表 | 覆盖默认路径；`update`/`delete` 支持 `{id}` 占位 |
| api.batchDelete.path | string | 否 | `/batch-delete` | 批量删除路径 |
| api.batchDelete.idsField | string | 否 | `ids` | 批量删除 body 里 id 数组的字段名 |
| api.status.path | string | 否 | `/{id}/status` | 启停路径，支持 `{id}` 占位 |
| api.status.method | string | 否 | `PUT` | 只支持 `PUT` / `POST` |
| api.status.field | string | 否 | `status` | 状态字段名，同时用于提交 body 与行内状态判断 |
| api.status.activeValue | string | 否 | `active` | 启用值 |
| api.status.inactiveValue | string | 否 | `disabled` | 停用值 |
| payload.create.fields | string[] | 否 | 不裁剪 | 新增时只提交这些字段 |
| payload.create.trim | string[] | 否 | 不去空格 | 提交前对这些字段去首尾空格 |
| payload.create.emptyToNull | string[] | 否 | 不转换 | 这些字段的空串转成 `null` |
| payload.update.* | 同上 | 否 | 同上 | 编辑时的字段策略 |

> 路径只接受站内相对路径：含 `://`、`..`、`?`、`#` 或反斜杠的配置会被前端拒绝；
> 后端保存时也会校验 `api.base` 等 path 的形态。`fields` 里的字段不存在时不会凭空虚造，
> 只是不提交。
>
> **编辑回填来源**：默认用列表行数据回填（零请求）。通用列表的实体通道返回整行实体，
> 表单字段只要是实体字段就在行里，**不需要**配详情接口。只有列表行是窄视图/联表视图、
> 或列表刻意不返回大字段时才配详情接口：**按按钮声明**在 `actions_json[].detail.api`
> ——哪个按钮打开弹窗就由哪个按钮负责取详情；同一页面有的按钮读列表行、有的按钮查详情，
> 互不影响。**不做资源级默认**（`crud_json.api.detail` 已废弃）：配了默认会让想走列表行的
> 按钮被迫发详情请求。详情接口也**不要**放表单配置：dialog 表单的 `submit` 本就禁止写 `api`
> （保存时后端拒绝），表单只管字段/布局/提交字段策略，且同一 formKey 可被多个按钮/页面复用。
> 不要做「行里缺字段才查详情」的自动判断：
> 后端 `default-property-inclusion: non_null` 会让值为 `null` 的字段在 JSON 里整个消失，
> 前端无法区分「接口没返回」与「值为 null」。宿主不走 crud_json 时可用
> `CrudPageOptions.loadEditRow` 提供同语义钩子；详情请求失败会回退列表行数据继续打开弹窗。
>
> **写侧防冲写**：编辑表单字段必须是更新 DTO 可写字段的子集；更新 DTO 里存在、表单却没暴露的
> 字段会在保存时被覆盖成 `null`（如组织架构的 `shortName`）。缺字段时 `buildInitial` 不要硬补
> 空串，靠 `payload.update.fields` 白名单与后端忽略 null 语义兜底。

启停示例（配置后 `toggle-status` 不再需要宿主手写 `toggleStatusApi`）：

```json
{
  "api": {
    "base": "/system/dynamic/customer-follow",
    "status": {
      "path": "/{id}/status",
      "method": "PUT",
      "field": "status",
      "activeValue": "active",
      "inactiveValue": "disabled"
    }
  }
}
```

示例（系统参数）：

```json
{
  "api": {
    "mode": "rest",
    "base": "/system/config",
    "idField": "id",
    "batchDelete": { "path": "/batch-delete", "idsField": "ids" }
  },
  "payload": {
    "create": {
      "fields": ["configKey", "configValue", "valueType", "configGroup", "displayName", "description", "defaultValue", "isSystem", "sortOrder", "status"],
      "trim": ["configKey", "configGroup", "displayName"],
      "emptyToNull": ["description", "defaultValue"]
    },
    "update": {
      "fields": ["configValue", "displayName", "description", "sortOrder", "status"],
      "trim": ["displayName"],
      "emptyToNull": ["description"]
    }
  }
}
```

## 4. `actions_json[].actionType`(按钮动作类型)

在既有按钮配置(`action` / `label` / `position` / `buttonType` / `featureKey`)基础上,
新增枚举字段 `actionType`,决定点击按钮的**默认行为**:

| 值 | 默认行为 |
|---|---|
| `create` | 打开内置新增弹窗(调 `buildInitial` create 分支 + `createApi`) |
| `edit` | 打开内置编辑弹窗(回填选中行 + `updateApi`) |
| `delete` | 确认框 → `deleteApi` → reload |
| `batch-delete` | 确认框 → `batchDeleteApi`（无则逐条 `deleteApi`）→ reload |
| `toggle-status` | 确认框(文案随状态切换)→ `toggleStatusApi` → reload |
| `form` | 按 `formKey` 打开 `FormSurface` 独立表单（非 `mode=dialog`） |
| `download` | 按 `submit.api` 取 Blob 另存为；路径支持 `{id}`/`{字段名}`，文件名取 `submit.fileName` 或 `page_json.displayField` |
| `request` | 可选确认 → `submit.api` → 成功提示（`successMessage`，支持 `{result}`）→ 按 `submit.reloadAfterSubmit` 刷新 |
| `custom` | 默认;完全由宿主 `extraActions` 提供 handler |

> 未声明 `actionType` 时一律按 `custom` 处理（宿主 `extraActions` 提供 handler），
> **不再按动作名/文案猜测**：名字里带 create/delete/role 并不代表行为，猜错会把按钮
> 接到错误的内置实现上。管理页把全部类型平铺出来，选定即写实；存量配置由迁移补齐。
> 宿主 `extraActions` 始终优先于任何内置行为。

示例:

```json
[
  { "action": "config-create", "label": "新增参数", "position": "toolbar", "buttonType": "primary", "actionType": "create" },
  { "action": "config-edit", "label": "编辑", "position": "row", "actionType": "edit" },
  { "action": "config-delete", "label": "删除", "position": "row", "buttonType": "danger", "actionType": "delete" }
]
```

### 4.1 动作级表单 / 弹窗外壳 / 提交接口

页面模型是「页面 = 列表视图 + 操作」：`columns_json` / `query_json` / `page_json`
描述视图，`actions_json[]` 描述每个操作。`create` / `edit` 动作可以各自声明：

| 字段 | 适用动作 | 说明 |
|---|---|---|
| `formKey` | `create` / `edit` / `form` | 该按钮打开哪张表单。`create/edit` 必须是 `mode=dialog`；`form` 必须是其他模式。留空时 `create/edit` 回落到 `dialog_json.formKey` |
| `dialog` | `create` / `edit` | 动作级弹窗外壳覆盖：`title` / `width` / `submitText` / `cancelText` / `successMessage` / `reloadAfterSubmit` |
| `submit` | `create` / `edit` / `delete` / `batch-delete` / `download` / `request` | 动作级提交覆盖：`api` / `method` / `payload` / `idsField` / `fileName` / `reloadAfterSubmit` |
| `detail` | `edit` | 动作级详情接口：`api`（完整站内相对路径，支持 `{id}` 占位）。打开编辑弹窗前先 GET 详情与选中行合并回填（详情覆盖行）；留空不查详情，直接用列表行回填 |
| `confirmTitle` / `confirmMessage` | `delete` / `batch-delete` / `request` | 确认框标题与正文；正文支持 `{name}` / `{Resource}`。`request` 两项都留空则直接执行 |
| `successMessage` | `request` | 成功提示模板，支持 `{result}`（响应 data）/ `{name}` / `{Resource}` |

`submit` 结构：

```json
{
  "api": "/system/config/{id}",
  "method": "PUT",
  "payload": {
    "fields": ["configKey", "configValue", "displayName"],
    "trim": ["displayName"],
    "emptyToNull": ["description"]
  },
  "idsField": "ids"
}
```

- `api` 必须是完整站内相对路径（以 `/` 开头，不能含 `://`、`..`、`?`、`#`）；`edit` / `delete` / `download` / `request` 可用 `{id}` 或 `{字段名}` 占位。
- `method` 支持 `GET` / `POST` / `PUT` / `DELETE`；缺省按动作类型：`create=POST`、`edit=PUT`、`delete=DELETE`、`batch-delete=POST`、`download=GET`、`request=POST`。`download` 固定按 GET 取二进制。
- `payload` 与 `crud_json.payload` 同一口径（先 `fields` 裁剪，再 `trim`，最后 `emptyToNull`），仅 `create/edit` 使用。编辑器已不再提供可视化入口，保留为旧配置兼容；新配置请改到 dialog 表单的 `submit.payload`。
- `idsField` 仅 `batch-delete` 使用，缺省 `ids`。
- `fileName` 仅 `download` 使用，支持 `{name}`；留空取 `page_json.displayField` 对应行字段，再退化为行展示名。
- `reloadAfterSubmit` 仅 `request` 使用，缺省 `true`。

`detail` 结构（仅 `edit` 使用，只支持 GET）：

```json
{
  "detail": { "api": "/organizations/institutions/{id}" }
}
```

- `detail.api` 必填，必须是完整站内相对路径（以 `/` 开头，不能含 `://`、`..`、`?`、`#`），支持 `{id}` 占位（选中行主键）。
- 详情请求失败时记日志并回退列表行数据继续打开弹窗，不阻塞编辑。

解析优先级（显式配置优先，避免“配了不生效”）：

1. 表单：`action.formKey` → `dialog_json.formKey` → 旧 `form_json`（本版本兜底）。
2. 弹窗外壳：`action.dialog.*` → `dialog_json.*` → 内置默认。
3. 提交接口：`action.submit.*` → 宿主 `CrudPageOptions` → `crud_json` 的 REST 默认约定。
   动作一旦显式配置 `submit.api`，该按钮不再走宿主/资源默认接口；宿主仍保留
   `beforeSubmit` / `buildInitial` / `onOpenReset` 等钩子。
4. 详情接口（编辑回填）：`action.detail.api` → 宿主 `CrudPageOptions.loadEditRow` →
   都不配则直接用列表行数据回填（零请求）。详情只按按钮声明，没有资源级默认。
5. 提交体（字段裁剪/trim/空串转 null）：`action.submit.payload`（旧 JSON 兼容）→
   宿主 `buildCreatePayload` / `buildUpdatePayload`（业务组装优先）→
   dialog 表单 `submit.payload` → `crud_json.payload` → 原样提交表单值。

新增/编辑示例（两张不同的表单、两个不同的接口）：

```json
[
  {
    "action": "config-create",
    "label": "新增参数",
    "position": "toolbar",
    "actionType": "create",
    "formKey": "system-configs:create",
    "dialog": { "title": "新增参数", "width": "680px", "successMessage": "参数已创建" },
    "submit": { "api": "/system/config", "method": "POST" }
  },
  {
    "action": "config-edit",
    "label": "编辑",
    "position": "row",
    "actionType": "edit",
    "formKey": "system-configs:edit",
    "dialog": { "title": "编辑参数", "width": "680px", "successMessage": "参数已更新" },
    "submit": { "api": "/system/config/{id}", "method": "PUT" }
  }
]
```

### 4.2 行级规则(visibleWhen / disabledWhen / skipWhen)

按钮配置除了 `actionType`，还可以用一组**声明式行规则**替代宿主守卫代码：

| 字段 | 作用范围 | 说明 |
|---|---|---|
| `visibleWhen` | `position=row` | 条件不成立时该行不渲染按钮 |
| `disabledWhen` | `position=row` | 条件成立时该行按钮置灰 |
| `skipWhen` | 工具栏动作（尤其 `actionType=batch-delete`） | 命中的行被跳过；批量删除时若全部命中则不发请求 |
| `skippedLabel` | 与 `skipWhen` 搭配 | 跳过原因文案，如「系统内置参数」，用于提示与确认框 |

规则对象：

```json
{ "field": "isSystem", "op": "eq", "value": true }
```

| 操作符 op | value 要求 | 含义 |
|---|---|---|
| `eq` / `ne` | 需要 `value` | 等于 / 不等于 |
| `in` / `notIn` | `value` 必须是数组 | 在 / 不在集合内 |
| `empty` / `notEmpty` | 不需要 | 空（`null`/`undefined`/空串）/ 非空 |
| `truthy` / `falsy` | 不需要 | 真值 / 假值（兼容 `1`、`"1"`、`"true"`） |

后端保存时会校验字段名与操作符；前端按行数据实时求值。宿主代码里的
`visible` / `disabled` / `toolbarDisabled` 仍然优先，行规则只补齐「配置能表达」的那部分。

### 4.3 工具栏动作的勾选语义(selectionMode / seedFromSelection)

工具栏动作（`position=toolbar`）作用于**勾选行**，行级动作作用于当前行。两个可选键让工具栏
动作表达「只对一行生效」和「新增时从勾选行带出初值」：

| 字段 | 适用动作 | 说明 |
|---|---|---|
| `selectionMode` | `create` / `delete` / `batch-delete`（内置动作） | `single` = 必须恰好勾选 1 行；0 行提示「请先勾选一行」，多行提示「只能选择一行」，按钮同时置灰。`multi` 与缺省一致，即按勾选行批量处理 |
| `seedFromSelection` | `create` | 表单字段 ← 勾选行字段的映射，如 `{"parentId":"id","orgType":"orgType"}`。配了它即要求恰好勾选 1 行；勾选行对应值为 `null`/`undefined`/空串时该项不预填。显式初值仍以 `crud.buildInitial` 打底，勾选行覆盖其上 |

示例（组织架构的「新增下级」）：

```json
{
  "action": "org-create-child",
  "label": "新增下级",
  "position": "toolbar",
  "actionType": "create",
  "formKey": "system-organizations:dialog",
  "selectionMode": "single",
  "seedFromSelection": { "parentId": "id", "orgType": "orgType" }
}
```

后端保存时校验：`selectionMode` 只接受 `single` / `multi`；`seedFromSelection` 必须是
字符串键值对象且键、值都非空。

**树表下的勾选差异**（`page_json.tree=true`）：保留 Element Plus 原生复选框与行点击单选，
父子节点勾选**互不联动**（`tree-props.checkStrictly=true`，勾父级不会连带勾选整棵子树，
否则「恰好一条」永远选不中非叶子行）；整格点击勾选、Shift 连选、「撤销替换勾选」不可用——
树表行数与顶层数组不等，按下标映射会错位。

## 5. 后端存储(已实现)

`sys_list_config` 已增加并透传以下配置列：

- `page_json : TEXT NULL` — 页面壳配置 JSON（`AFTER form_json`，迁移 V25）
- `dialog_json : TEXT NULL` — 弹窗壳配置 JSON（`AFTER page_json`，迁移 V25）
- `crud_json : TEXT NULL` — 通用 CRUD 配置 JSON（`AFTER dialog_json`，教培 V161 / core V150）

对应后端改动:

- 迁移:`backend/app/src/main/resources/db/migration/V25__add_list_config_page_and_dialog_json.sql`
  (含三个内置资源 system-users / system-roles / system-configs 的种子壳配置);
  `V161__add_list_config_crud_json.sql`(双轨 core `V150`)加 `crud_json`，并为系统参数种子
  REST 接口、payload 字段策略、`skipWhen` 行规则，把状态表单字段改为 `dict-select`;
  `V162__move_list_config_form_to_form_config.sql`(双轨 core `V151`)把各资源 `form_json`
  复制为 `sys_form_config` 的 `mode=dialog` 表单（`form_key = {resourceCode}:dialog`），
  并回写 `dialog_json.formKey`。`form_json` 本版本保留作兜底，未清空。
- 实体 / DTO:`ListConfigEntity`、`ListConfigView`、`ListConfigCreateRequest`、
  `ListConfigUpdateRequest` 均已加 `pageJson` / `dialogJson` / `crudJson` 字段。
- Service:`ListConfigServiceImpl` 在 create/update 时对三者做「JSON 对象」轻校验
  (空值跳过)，校验 `dialog_json.formKey`（若存在必须是非空字符串），并校验
  `actions_json[]` 的 `actionType` / `formKey` / `dialog` / `submit` / `detail` 结构
  （`actionType` 词表、`submit.api` 站内相对路径、`detail.api` 必填且站内相对路径、`method` 词表、`payload` 字段数组）
  与 `visibleWhen / disabledWhen / skipWhen` 的行规则结构
  (操作符、`eq/ne` 的 value、`in/notIn` 的数组)，然后赋值、`toView` 透传。
  `actions_json` 中未知的高级键不会被重建丢弃，原样保存。
- 表单配置引用:`FormConfigServiceImpl` 的删除/停用引用扫描同时检查
  `actions_json[].formKey` 与 `dialog_json.formKey`，被列表弹窗引用的表单不允许删除。
- 列表配置接口(`GET /api/system/list-configs/code/{resourceCode}`)原样返回
  `pageJson` / `dialogJson` / `crudJson`,`actions_json` 数组元素额外支持
  `actionType` / `formKey` / `dialog` / `submit` / `detail` / `visibleWhen` /
  `disabledWhen` / `skipWhen` / `skippedLabel`。
- 管理页:编辑弹窗按「表格列 / 查询条件 / 页面设置 / 操作 / JSON 编辑」组织。
  「表格列」是左列清单 + 右属性面板,常用属性直接可见,不再使用展开行;
  「页面设置」维护 `page_json` 的分页、多选、查询协议、默认排序与文案;
  「操作」每个动作一张卡片,卡片内直接维护按钮、`formKey`、动作级弹窗外壳、提交接口与（`edit`）详情接口 `detail.api`。
  「操作」最下方的「高级：页面默认值」维护动作未覆盖时的 `dialog_json` 默认值与
  `crud_json` 的 api 路径；启停接口 `crud_json.api.status` 放在「启用/停用」卡片里维护。
  提交字段策略改在「表单配置 → 提交字段」维护（dialog 表单的 `submit.payload`），
  列表编辑器不再提供 payload 可视化入口，旧 `crud_json.payload` 仅兼容读取。
  另有「JSON 编辑」页签保留
  `pageJson` / `dialogJson` / `crudJson` 编辑框，供高级键或整段粘贴。可视化保存
  会在原始 JSON 上覆盖已知键，编辑器还不认识的键原样保留。

> 注意:种子 UPDATE 仅对新装库自动执行;已有库需执行对应迁移后字段才会补上。
> 置空(NULL/空串)时前端回退默认壳/默认 CRUD,不影响现有页面。

---

## 6. 预留(本次不实现,仅定结构,阶段 B/C 再扩展)

### 6.1 数据源配置(`optionsConfig` 预留)
让 select/下拉的选项数据源从「代码注册表」逐步收敛为「配置声明」:

```json
{
  "field": "institutionId",
  "type": "select",
  "optionsFrom": { "source": "api", "endpoint": "/organization/institutions", "valueKey": "id", "labelKey": "orgName" }
}
```

### 6.2 联动规则(`onChange` 升级为声明式)
当前 `onChange` 只是「代码里函数名」的暗号对接,后续升级为声明式联动:

```json
{
  "field": "institutionId",
  "onChange": {
    "reloadField": "campusId",
    "whenEmptyClear": true
  }
}
```

### 6.3 校验规则扩展(`rules` 支持更多类型)
当前 `rules` 仅支持 `required`,后续扩展:

```json
{
  "field": "phone",
  "rules": [
    { "type": "length", "min": 5, "max": 20, "message": "长度需在 5-20 位" },
    { "type": "regex", "pattern": "^1[0-9]{10}$", "message": "手机号格式不正确" }
  ]
}
```

### 6.4 插件注册表(`renderers.ts` / `optionLoaders` / 动作引擎)
把「列渲染 / 选项加载 / 按钮动作」收口成可注册的插件表,任何新能力通过注册即用;
这是后续「通用插件」的地基,属**代码架构**,不入配置库。

---

## 7. 当前实现范围

- 前端 `ConfigurableCrudPage`(页面壳 + 弹窗壳 + 内置动作 + 提交流程 + 配置化 CRUD)与
  `useCrudModal`;系统参数/角色/用户等页面迁移为配置驱动消费。
- `page_json` / `dialog_json` / `crud_json` / `actionType` / 行规则的前端 schema 与解析
  (向后兼容：未配置时按默认行为运行)。
- 列表组件 `ConfigurableList` 支持 `emptyText` 空态；`ListConfigSummary` 透传
  `pageJson` / `dialogJson` / `crudJson`。
- **系统参数已是零宿主逻辑页**：API 调用、payload 字段裁剪/trim/空串转 null、
  系统内置参数删除跳过全部由 `crud_json` + `actions_json.skipWhen` 表达，
  `resourcePageDefinitions.ts` 中不再登记 `system-configs`。
- **下一步路线**：教务/组织域规模化迁移、配置可视化编辑器、路由/菜单配置化，
  属阶段 B~E，另见路线图。