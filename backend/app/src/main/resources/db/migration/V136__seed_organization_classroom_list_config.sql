-- ============================================================================
-- V136：教室管理改为可配置列表（sys_list_config 新增一行）
--
-- 背景：教室与班型一样是「一次性全量加载的小档案」，接口 GET /organizations/classrooms
--       直接返回数组，没有 /page 分页端点，因此 page_json 配 paged=false 走全量模式。
--       列 / 按钮 / 新增编辑表单落在这行 JSON；归属校区下拉（全站校区范围 store）、
--       教室编码 CodeInput 与「保存后校区范围跟过去」的联动保留在宿主页面。
--
-- 归属：教室属于教培业务资源（校区/教室/座位数/排课），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1012：接在 1011（班型档案）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1012, 'organization-classrooms', '教室管理', '/organizations/classrooms', 20,
 '[
   {"prop":"campusId","label":"校区","width":130,"sortable":true,"renderer":"classroomCampus"},
   {"prop":"classroomCode","label":"教室编码","width":150,"fixed":"left","sortable":true},
   {"prop":"classroomName","label":"教室名称","minWidth":180,"sortable":true},
   {"prop":"roomType","label":"类型","width":120,"type":"dict","dictType":"room_type","sortable":true},
   {"prop":"floorNo","label":"楼层","width":100,"align":"right","sortable":true},
   {"prop":"seatCapacity","label":"容量","width":100,"align":"right","sortable":true},
   {"prop":"status","label":"状态","width":120,"sortable":true,"renderer":"classroomStatus"},
   {"prop":"allowScheduling","label":"可排课","width":100,"type":"boolean","trueLabel":"是","falseLabel":"否","sortable":true},
   {"prop":"remark","label":"备注","minWidth":180}
 ]',
 NULL,
 '[
   {"action":"classroom-create","label":"新增教室","position":"toolbar","buttonType":"primary","permission":"organization:write","actionType":"create"},
   {"action":"classroom-edit","label":"编辑","position":"row","buttonType":"primary","permission":"organization:write","actionType":"edit"},
   {"action":"classroom-delete","label":"删除","position":"row","buttonType":"danger","permission":"organization:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"campusId","label":"归属校区","type":"custom","required":true},
     {"field":"classroomCode","label":"教室编码","type":"custom","required":true},
     {"field":"classroomName","label":"教室名称","type":"input","required":true,"maxlength":64},
     {"field":"roomType","label":"教室类型","type":"dict-select","dictType":"room_type"},
     {"field":"floorNo","label":"楼层","type":"input","maxlength":32},
     {"field":"seatCapacity","label":"座位数","type":"number","defaultValue":20,"min":0,"max":9999},
     {"field":"status","label":"状态","type":"select","defaultValue":"idle","options":[{"label":"空闲","value":"idle"},{"label":"占用","value":"occupied"},{"label":"维护","value":"maintenance"}]}
   ]
 }',
 '{"paged":false,"emptyText":"该范围下暂无教室数据。","description":"教室按校区归属，表格显示当前机构/校区范围内的教室；范围由顶部横幅的校区芯片切换。教室编码与名称在同一校区内唯一。"}',
 '{
   "width": "560px",
   "createTitle": "新增教室",
   "editTitle": "编辑教室",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "教室已新增",
   "updateMessage": "教室已更新"
 }',
 'active', '组织-教室管理列表（配置化/全量模式）', 0);
