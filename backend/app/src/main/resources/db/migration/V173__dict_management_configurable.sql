-- ============================================================================
-- V173：字典管理改为「两张配置化列表」主从页面
--
-- 背景：字典管理（system/dicts）此前是手写主从表格。列表引擎补上当前行事件、
--   动态固定参数与行命中高亮后，类型/条目两张表都可以交给 sys_list_config +
--   sys_form_config 驱动；宿主 DictManagementView 只保留主从联动与缓存失效。
--
-- 落库内容：
--   1) 两条列表配置：system-dict-types / system-dict-items（全量数组模式，
--      menu_code 挂到 system_dicts「字典管理」菜单，管理页左树据此归类）；
--   2) 两张弹窗表单：system-dict-types:dialog / system-dict-items:dialog；
--   3) 两个分类下拉数据源：dict-categories（表单，不含未分类）与
--      dict-category-filters（筛选，含「未分类」哨兵）。
--
-- 归属：字典是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V162__dict_management_configurable.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键
--   (resource_code, deleted)、(form_key, deleted)、(source_code) 兜底，整脚本重放结果一致；
--   未使用 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
--   半实施失败处理：逐条重跑对应 INSERT IGNORE 即可，已落库的行会被忽略。
-- ============================================================================

-- 1) 字典类型列表（全量模式，接口直接返回数组）
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1019, 'system-dict-types', '字典类型', '/system/dicts/types/search', 20, 'system_dicts',
 '[
   {"prop":"typeCode","label":"类型编码","minWidth":132,"fixed":"left","sortable":true},
   {"prop":"category","label":"分类","width":102,"sortable":true,"renderer":"dictCategory"},
   {"prop":"typeName","label":"类型名称","minWidth":180,"sortable":true,"renderer":"dictTypeName","showOverflowTooltip":false},
   {"prop":"itemCount","label":"条目","width":68,"align":"right","sortable":true},
   {"prop":"status","label":"状态","width":88,"sortable":true,"type":"dict","dictType":"common_status","tagTypeMap":{"active":"success","disabled":"info"}}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","placeholder":"编码/名称/条目"},
   {"field":"category","label":"分类","type":"select","optionsLoader":"dict-category-filters","placeholder":"全部分类"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"common_status"}
 ]',
 '[
   {"action":"dict-type-create","label":"新增类型","position":"toolbar","buttonType":"primary","permission":"system:dict:manage","actionType":"create","formKey":"system-dict-types:dialog"},
   {"action":"dict-type-edit","label":"编辑","position":"row","buttonType":"primary","permission":"system:dict:manage","actionType":"edit","formKey":"system-dict-types:dialog"},
   {"action":"dict-type-delete","label":"删除","position":"row","buttonType":"danger","permission":"system:dict:manage","actionType":"delete","confirmTitle":"删除确认","confirmMessage":"确定删除字典类型「{name}」吗？类型下存在条目时将无法删除。"}
 ]',
 NULL,
 '{"paged":false,"rowKey":"id","displayField":"typeName","emptyText":"当前筛选范围下暂无字典类型。","description":"字典类型按业务域归类；右侧条目随左侧选中类型切换。搜索会同时匹配类型编码/名称/备注与条目编码/名称/值。"}',
 '{"formKey":"system-dict-types:dialog","width":"520px","createTitle":"新增字典类型","editTitle":"编辑字典类型","submitText":"保存","cancelText":"取消","createMessage":"字典类型已创建","updateMessage":"字典类型已更新","reloadAfterSubmit":true}',
 'active', '字典管理-类型列表（配置化/全量模式）', 0);

-- 2) 字典条目列表（右侧明细，按 typeId 固定过滤）
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1020, 'system-dict-items', '字典条目', '/system/dicts/items', 20, 'system_dicts',
 '[
   {"prop":"itemCode","label":"编码","width":110,"fixed":"left","sortable":true},
   {"prop":"itemName","label":"名称","minWidth":110,"sortable":true},
   {"prop":"itemValue","label":"值","minWidth":110,"sortable":true},
   {"prop":"sortNo","label":"排序","width":60,"align":"right","sortable":true},
   {"prop":"status","label":"状态","width":80,"sortable":true,"type":"dict","dictType":"common_status","tagTypeMap":{"active":"success","disabled":"info"}},
   {"prop":"remark","label":"备注","minWidth":140}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","placeholder":"编码/名称/值"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"common_status"}
 ]',
 '[
   {"action":"dict-item-create","label":"新增条目","position":"toolbar","buttonType":"primary","permission":"system:dict:manage","actionType":"create","formKey":"system-dict-items:dialog"},
   {"action":"dict-item-edit","label":"编辑","position":"row","buttonType":"primary","permission":"system:dict:manage","actionType":"edit","formKey":"system-dict-items:dialog"},
   {"action":"dict-item-delete","label":"删除","position":"row","buttonType":"danger","permission":"system:dict:manage","actionType":"delete","confirmTitle":"删除确认","confirmMessage":"确定删除字典条目「{name}」吗？删除后业务表单将不再出现该选项。"}
 ]',
 NULL,
 '{"paged":false,"rowKey":"id","displayField":"itemName","emptyText":"当前类型下暂无字典条目。","description":"条目编码在同一类型下唯一；条目值供业务表单存储，一般与编码一致。"}',
 '{"formKey":"system-dict-items:dialog","width":"520px","createTitle":"新增字典条目","editTitle":"编辑字典条目","submitText":"保存","cancelText":"取消","createMessage":"字典条目已创建","updateMessage":"字典条目已更新","reloadAfterSubmit":true}',
 'active', '字典管理-条目列表（配置化/全量模式）', 0);

-- 3) 类型弹窗表单
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101030, 'system-dict-types:dialog', '字典类型新增/编辑', '系统设置', 'system-dict-types',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"typeCode","label":"类型编码","type":"input","required":true,"disabledOn":["edit"],"maxlength":64,"placeholder":"如 order_status"},
     {"field":"typeName","label":"类型名称","type":"input","required":true,"maxlength":128,"placeholder":"展示名称，如 订单状态"},
     {"field":"category","label":"分类","type":"select","optionsLoader":"dict-categories","clearable":true,"placeholder":"可选，留空表示未分类"},
     {"field":"status","label":"状态","type":"dict-select","dictType":"common_status","defaultValue":"active"},
     {"field":"remark","label":"备注","type":"textarea","rows":2,"maxlength":500,"placeholder":"选填"}
   ]
 }',
 'system:dict:manage', 'active', 0, '字典管理-类型弹窗', 0);

-- 4) 条目弹窗表单
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101031, 'system-dict-items:dialog', '字典条目新增/编辑', '系统设置', 'system-dict-items',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"itemCode","label":"条目编码","type":"input","required":true,"disabledOn":["edit"],"maxlength":64,"placeholder":"如 enabled"},
     {"field":"itemName","label":"条目名称","type":"input","required":true,"maxlength":128,"placeholder":"展示名称，如 启用"},
     {"field":"itemValue","label":"条目值","type":"input","required":true,"maxlength":128,"placeholder":"业务存储值，一般与编码一致"},
     {"field":"sortNo","label":"排序","type":"number","defaultValue":0,"min":0,"max":9999},
     {"field":"status","label":"状态","type":"dict-select","dictType":"common_status","defaultValue":"active"},
     {"field":"remark","label":"备注","type":"textarea","rows":2,"maxlength":500,"placeholder":"选填"}
   ]
 }',
 'system:dict:manage', 'active', 0, '字典管理-条目弹窗', 0);

-- 5) 分类下拉数据源：表单用（不含未分类），筛选用（含未分类哨兵）
INSERT IGNORE INTO `sys_data_source`
    (`id`, `source_code`, `source_name`, `endpoint`, `method`, `value_key`, `label_key`,
     `param_defs`, `source_type`, `dict_type`, `description`, `status`, `remark`, `deleted`)
VALUES
    (8, 'dict-categories', '字典分类', '/system/dicts/types/categories', 'GET', 'value', 'label',
     NULL, 'api', NULL,
     '字典类型已使用的分类，供类型弹窗选择；不含「未分类」哨兵', 'active',
     '内置数据源，对应 /api/system/dicts/types/categories', 0),
    (9, 'dict-category-filters', '字典分类筛选', '/system/dicts/types/categories?includeUncategorized=true', 'GET', 'value', 'label',
     NULL, 'api', NULL,
     '字典类型筛选下拉，末尾追加「未分类」哨兵 __uncategorized__', 'active',
     '内置数据源，对应 /api/system/dicts/types/categories?includeUncategorized=true', 0);
