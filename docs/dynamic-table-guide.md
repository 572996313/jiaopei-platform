# 动态单表接口使用指南

> 想从头到尾做一个完整功能？看实战教程：[`低代码实战教程-客户跟进.md`](低代码实战教程-客户跟进.md)。

一套通用后端接口，按 `tableCode` 对「管理员先建好的物理表」做基础 CRUD、分页、批量删除和启停。
不运行期建表、不改列；业务字段在接口运行期从 `INFORMATION_SCHEMA.COLUMNS` 读取。

适用场景：结构简单的单表数据（客户跟进、登记表、简单台账等）。
复杂业务（多表关联、审批流、独立数据权限）仍应写专用接口。

## 一、物理表约定

物理表由管理员提前建好（可用任意表名，不需要前缀），但必须带下面 13 个系统列：

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT NOT NULL` | 主键，由接口用雪花 ID 写入 |
| `status` | `VARCHAR(16) NOT NULL DEFAULT 'active'` | `active` / `disabled` |
| `created_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建时间 |
| `created_by` | `BIGINT NULL` | 创建人 ID |
| `updated_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | 更新时间 |
| `updated_by` | `BIGINT NULL` | 更新人 ID |
| `enabled_at` / `enabled_by` | `DATETIME NULL` / `BIGINT NULL` | 最近一次启用时间/人 |
| `disabled_at` / `disabled_by` | `DATETIME NULL` / `BIGINT NULL` | 最近一次停用时间/人 |
| `deleted` | `TINYINT(1) NOT NULL DEFAULT 0` | 逻辑删除标识 |
| `deleted_at` / `deleted_by` | `DATETIME NULL` / `BIGINT NULL` | 删除时间/人 |

规则：

- 必须显式写 `COLLATE=utf8mb4_unicode_ci`（只写 CHARSET 会随服务器默认漂移）。
- 启停/删除的 6 个事件列必须可空；它们只在对应事件发生时写入，接口不会清空另一对。
- `id` 必须是主键；列名只允许字母、数字、下划线。
- 业务字段任意，支持 `varchar/char/text/enum/set/time`（文本）、数值、`tinyint(1)`（布尔）、`date`、`datetime/timestamp`、`json`。
  `blob/geometry` 等不会出现在接口读写结果里。
- 可选 `institution_id BIGINT`：登记表里有这一列时，新增会强制写登录账号的归属机构，前端传值被忽略。
- 唯一键要包含 `deleted`，否则逻辑删除后无法重建相同业务键。

建表模板：

```sql
CREATE TABLE `demo_customer_follow` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `status` VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT NULL COMMENT '更新人ID',
    `enabled_at` DATETIME NULL COMMENT '最近启用时间',
    `enabled_by` BIGINT NULL COMMENT '最近启用人ID',
    `disabled_at` DATETIME NULL COMMENT '最近停用时间',
    `disabled_by` BIGINT NULL COMMENT '最近停用人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
    `deleted_at` DATETIME NULL COMMENT '删除时间',
    `deleted_by` BIGINT NULL COMMENT '删除人ID',
    `customer_name` VARCHAR(64) NOT NULL COMMENT '客户姓名',
    `phone` VARCHAR(32) NULL COMMENT '手机号',
    `follow_type` VARCHAR(32) NULL COMMENT '跟进方式',
    `amount` DECIMAL(12,2) NULL COMMENT '金额',
    `next_follow_date` DATE NULL COMMENT '下次跟进日期',
    `remark` VARCHAR(500) NULL COMMENT '备注',
    PRIMARY KEY (`id`),
    KEY `idx_customer_follow_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='客户跟进（演示）';
```

## 二、登记接口

需要权限码 `system:dynamic-table:manage`。页面入口：**低代码配置 → 动态表登记**，
可下拉选物理表、查看字段结构、启停和删除登记；下面是对应的 HTTP 接口。
登记只写 `sys_dynamic_table` 映射，不动物理表。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/system/dynamic-tables` | 登记列表，附字段数与结构异常信息 |
| GET | `/api/system/dynamic-tables/available` | 当前库可登记的基础表及是否已登记 |
| GET | `/api/system/dynamic-tables/{id}/columns` | 按 `INFORMATION_SCHEMA` 实时读字段 |
| POST | `/api/system/dynamic-tables` | 登记物理表 |
| PUT | `/api/system/dynamic-tables/{id}` | 只改显示名称/备注 |
| PUT | `/api/system/dynamic-tables/{id}/status` | 启用/停用登记 |
| DELETE | `/api/system/dynamic-tables/{id}` | 只删登记，不删物理表和数据 |

登记请求体：

```json
{
  "tableCode": "demo-customer-follow",
  "physicalTable": "demo_customer_follow",
  "tableName": "演示客户跟进",
  "remark": "本地验证"
}
```

- `tableCode`：接口路径使用，`^[a-z][a-z0-9_-]{0,63}$`，全局唯一。
- `physicalTable`：物理表名，`^[A-Za-z0-9_]{1,64}$`，创建后不可改。
- 登记时校验：物理表存在、13 个必备列齐全、`id` 是主键、事件列可空。

## 三、数据接口

统一前缀 `/api/system/dynamic/{tableCode}`；写操作需要权限码 `system:dynamic-data:write`。
查询与详情只要求登录。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/page` | 分页查询 |
| GET | `/{id}` | 详情 |
| POST | `/` | 新增 |
| PUT | `/{id}` | 编辑（只写请求体里出现的业务字段） |
| DELETE | `/{id}` | 逻辑删除 |
| POST | `/batch-delete` | 批量逻辑删除，单次最多 500 条 |
| PUT | `/{id}/status` | 启用/停用 |

分页参数：

| 参数 | 说明 |
| --- | --- |
| `page` / `pageSize` | 默认 1 / 20，`pageSize` 上限 1000 |
| `keyword` | 在可搜索文本列（非系统列）上做 `LIKE` 模糊匹配 |
| `字段名` | 等值筛选，例如 `status=active`、`followType=电话` |
| `字段名Gte` / `字段名Lte` | 数值/日期/时间区间，例如 `amountGte=100`、`nextFollowDateLte=2026-12-31` |
| `sortField` + `sortOrder` | 单列排序，`sortOrder=asc/desc`，缺省按 `created_at DESC, id DESC` |
| `sorts` | 多列排序 JSON 数组，例如 `[{"field":"amount","order":"desc"}]`，最多 5 列 |
| `aggregates` | 表尾统计 JSON 数组，例如 `[{"field":"amount","op":"sum"}]`；按当前筛选条件对全部记录另算，与分页无关；字段必须是数值列，`op` 只支持 `sum` / `avg`，最多 5 项 |

字段名可用数据库列名（`follow_type`）或驼峰（`followType`），解析后只认 `INFORMATION_SCHEMA` 里的真实列；
不认识的字段直接返回 400，不会拼进 SQL。

分页响应里的 `aggregates` 是表尾统计（键为请求的字段名）；未请求聚合时该字段不返回。
列表配置给列配了 `aggregate` 后会自动带上这个参数，并在表尾显示「合计 / 平均」。

新增/编辑请求体只放业务字段：

```json
{
  "customerName": "张三",
  "phone": "13800000000",
  "followType": "电话",
  "amount": 1200.50,
  "nextFollowDate": "2026-12-20",
  "remark": "首次跟进"
}
```

`id`、`status`、审计列、启停时间列、删除列由接口维护，传了也会忽略（`status` 除外：新增可指定初始状态，编辑走状态变更审计）。
字段类型、长度、必填按物理表校验；未知字段返回 400。

启停请求体：

```json
{ "status": "disabled" }
```

状态只接受 `active` / `disabled`；写入时同步记录对应的时间与人，另一对保留最近一次，不清空。
登记停用后，该 `tableCode` 的所有数据接口返回 400。

## 四、接到通用配置化列表

在 `sys_list_config` 的 `crud_json` 里配置 `api.base` 和 `api.status`，前端 `ConfigurableCrudPage`
即可直接使用分页、增删改、批量删除和启停，不需要为这张表写页面代码。

```json
{
  "api": {
    "mode": "rest",
    "base": "/system/dynamic/demo-customer-follow",
    "idField": "id",
    "batchDelete": { "path": "/batch-delete", "idsField": "ids" },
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

说明：

- `api.base` 不写 `/api` 前缀（前端请求实例统一带）。
- `api.status` 配好后，「启用/停用」按钮由引擎直接调接口，不需要宿主传 `toggleStatusApi`。
- 列展示、查询条件、表单字段仍按常规 `columns` / `query` / `dialog` 配置。

## 五、边界

- 不做表级权限：有 `system:dynamic-data:write` 即可写任意已登记表。后续要数据权限时，在
  `DynamicDataServiceImpl` 的 `buildWhere`/校验处按登记信息扩展，不要把任意表名/列名放进来。
- 不建表、不改表、不删物理表；结构变更仍走迁移脚本。
- 删除是逻辑删除，查询固定带 `deleted = 0`；批量删除与单条删除都记录删除时间/人。
- 登记表本身的迁移：底座 `cornerstone/migration/V154__create_sys_dynamic_table.sql`，
  教培侧镜像 `db/migration/V165__create_sys_dynamic_table.sql`，两份内容须保持一致。
