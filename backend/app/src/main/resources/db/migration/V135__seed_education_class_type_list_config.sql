-- ============================================================================
-- V135：班型档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：班型是「一次性全量加载的小档案」，接口 GET /education/class-types 直接返回数组，
--       没有 /page 分页端点。本次给列表引擎补了全量模式（page_json.paged=false）：
--       不传 page/pageSize/sortField，表头排序改为 Element Plus 本地比较，隐藏分页器。
--       列 / 按钮 / 新增编辑表单落在这行 JSON；班型编码的 CodeInput（编号规则建议号）
--       与人数区间的跨字段校验保留在宿主页面。
--
-- 归属：班型属于教培业务资源（班型/人数区间/授课方式），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1011：接在 1010（公告中心）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1011, 'education-class-types', '班型档案', '/education/class-types', 20,
 '[
   {"prop":"typeCode","label":"班型编码","width":150,"fixed":"left","sortable":true},
   {"prop":"typeName","label":"班型名称","minWidth":180,"fixed":"left","sortable":true},
   {"prop":"teachingMethod","label":"授课方式","width":140,"type":"dict","dictType":"teaching_method","sortable":true},
   {"prop":"minStudents","label":"人数区间","width":120,"align":"right","sortable":true,"renderer":"classTypeStudentRange"},
   {"prop":"status","label":"状态","width":100,"sortable":true,"renderer":"classTypeStatus"},
   {"prop":"remark","label":"备注","minWidth":220}
 ]',
 NULL,
 '[
   {"action":"class-type-create","label":"新增班型","position":"toolbar","buttonType":"primary","permission":"education:catalog:write","actionType":"create"},
   {"action":"class-type-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:catalog:write","actionType":"edit"},
   {"action":"class-type-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:catalog:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"typeCode","label":"班型编码","type":"custom","required":true},
     {"field":"typeName","label":"班型名称","type":"input","required":true,"maxlength":64},
     {"field":"teachingMethod","label":"授课方式","type":"dict-select","dictType":"teaching_method"},
     {"field":"minStudents","label":"最少人数","type":"number","defaultValue":1,"min":0,"max":9999},
     {"field":"maxStudents","label":"最多人数","type":"number","defaultValue":12,"min":0,"max":9999},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"inactive"}]},
     {"field":"remark","label":"备注","type":"textarea","rows":2}
   ]
 }',
 '{"paged":false,"emptyText":"当前机构还没有班型，点击「新增班型」录入。","description":"班型在「班级档案」建班时选择，用于区分大班、小班、一对一等等。人数区间只是班型的参考口径，班级容量以班级自己的容量字段为准，改班型不会回写已建班级，也不会改变已有班级的容量。"}',
 '{
   "width": "560px",
   "createTitle": "新增班型",
   "editTitle": "编辑班型",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "班型已新增",
   "updateMessage": "班型已更新"
 }',
 'active', '教务-班型档案列表（配置化/全量模式）', 0);
