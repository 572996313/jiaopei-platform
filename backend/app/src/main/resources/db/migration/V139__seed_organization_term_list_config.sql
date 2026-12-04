-- ============================================================================
-- V139：学期档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：学期是「单主表 + 数组接口」的小档案，GET /organizations/terms 直接返回数组，
--       没有 /page 分页端点，因此 page_json 配 paged=false 走全量模式。
--       学期编码的 CodeInput（编号规则建议号）走宿主 #field-termCode 插槽；
--       「结束日期不能早于开始日期」是跨字段校验，form_json 的 rules 表达不了，
--       由宿主 beforeSubmit 兜底。
--
-- 归属：学期属于教培业务资源（学期/学年/学季），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1015：接在 1014（校区）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1015, 'organization-terms', '学期', '/organizations/terms', 20,
 '[
   {"prop":"termCode","label":"学期编码","width":150,"fixed":"left","sortable":true},
   {"prop":"termName","label":"学期名称","minWidth":180,"showOverflowTooltip":true,"sortable":true},
   {"prop":"academicYear","label":"学年","width":120,"sortable":true},
   {"prop":"season","label":"学季","width":120,"type":"dict","dictType":"term_season","sortable":true},
   {"prop":"startDate","label":"起止日期","minWidth":220,"sortable":true,"renderer":"termDateRange"},
   {"prop":"status","label":"状态","width":120,"sortable":true,"renderer":"termStatus"}
 ]',
 NULL,
 '[
   {"action":"term-create","label":"新增学期","position":"toolbar","buttonType":"primary","permission":"organization:write","actionType":"create"},
   {"action":"term-edit","label":"编辑","position":"row","buttonType":"primary","permission":"organization:write","actionType":"edit"},
   {"action":"term-delete","label":"删除","position":"row","buttonType":"danger","permission":"organization:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"termCode","label":"学期编码","type":"custom"},
     {"field":"termName","label":"学期名称","type":"input","required":true,"maxlength":64},
     {"field":"academicYear","label":"学年","type":"input","required":true,"maxlength":32,"placeholder":"例如 2026-2027"},
     {"field":"season","label":"学季","type":"dict-select","dictType":"term_season","placeholder":"选择学季"},
     {"field":"startDate","label":"开始日期","type":"date","required":true},
     {"field":"endDate","label":"结束日期","type":"date","required":true},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"草稿","value":"draft"},{"label":"归档","value":"archived"}]}
   ]
 }',
 '{"paged":false,"emptyText":"当前机构还没有学期，点击「新增学期」录入。","description":"学期是排课的周期维度，班级可以不挂学期；结束日期不能早于开始日期。"}',
 '{
   "width": "560px",
   "createTitle": "新增学期",
   "editTitle": "编辑学期",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "学期已新增",
   "updateMessage": "学期已更新"
 }',
 'active', '组织-学期档案列表（配置化/全量模式）', 0);
