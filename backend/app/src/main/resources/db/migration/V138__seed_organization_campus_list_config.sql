-- ============================================================================
-- V138：校区档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：校区是「单主表 + 数组接口」的小档案，GET /organizations/campuses 直接返回数组，
--       没有 /page 分页端点，因此 page_json 配 paged=false 走全量模式：不传 page/pageSize，
--       表头排序改为 Element Plus 本地比较，隐藏分页器。
--       校区编码的 CodeInput（编号规则建议号）与「新增校区按角色校区范围显隐」配置装不下，
--       保留在宿主页面（前者走 #field-campusCode 插槽，后者走 crud.toolbarVisible）。
--
-- 归属：校区属于教培业务资源（校区/校区类型/容量/负责人），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1014：接在 1013（收费项目）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1014, 'organization-campuses', '校区', '/organizations/campuses', 20,
 '[
   {"prop":"campusCode","label":"校区编码","width":150,"fixed":"left","sortable":true},
   {"prop":"campusName","label":"校区名称","minWidth":180,"showOverflowTooltip":true,"sortable":true},
   {"prop":"campusType","label":"校区类型","width":120,"type":"dict","dictType":"campus_type","sortable":true},
   {"prop":"principalName","label":"负责人","width":120,"sortable":true},
   {"prop":"phone","label":"联系电话","width":150,"sortable":true},
   {"prop":"address","label":"地址","minWidth":220,"showOverflowTooltip":true,"sortable":true},
   {"prop":"status","label":"状态","width":120,"sortable":true,"renderer":"campusStatus"}
 ]',
 NULL,
 '[
   {"action":"campus-create","label":"新增校区","position":"toolbar","buttonType":"primary","permission":"organization:write","actionType":"create"},
   {"action":"campus-edit","label":"编辑","position":"row","buttonType":"primary","permission":"organization:write","actionType":"edit"},
   {"action":"campus-delete","label":"删除","position":"row","buttonType":"danger","permission":"organization:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"campusCode","label":"校区编码","type":"custom","required":true},
     {"field":"campusName","label":"校区名称","type":"input","required":true,"maxlength":64},
     {"field":"campusType","label":"校区类型","type":"dict-select","dictType":"campus_type","placeholder":"选择类型"},
     {"field":"principalName","label":"负责人","type":"input","maxlength":32},
     {"field":"phone","label":"联系电话","type":"input","maxlength":32},
     {"field":"address","label":"地址","type":"textarea","required":true,"rows":2},
     {"field":"capacityLimit","label":"容量上限","type":"number","defaultValue":100,"min":0},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"规划中","value":"planning"},{"label":"启用中","value":"active"},{"label":"暂停中","value":"suspended"}]}
   ]
 }',
 '{"paged":false,"emptyText":"当前机构还没有校区，点击「新增校区」录入。","description":"校区决定教室与时间段的归属；账号默认校区在「校区默认账号」维护。受限角色只能维护被授权的校区，此时「新增校区」不显示。"}',
 '{
   "width": "560px",
   "createTitle": "新增校区",
   "editTitle": "编辑校区",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "校区已新增",
   "updateMessage": "校区已更新"
 }',
 'active', '组织-校区档案列表（配置化/全量模式）', 0);
