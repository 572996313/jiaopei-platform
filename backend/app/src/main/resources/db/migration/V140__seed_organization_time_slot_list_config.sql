-- ============================================================================
-- V140：节次明细改为可配置列表（sys_list_config 新增一行）
--
-- 背景：节次是「单主表 + 数组接口」的小档案，GET /organizations/time-slots 直接返回数组，
--       没有 /page 分页端点，因此 page_json 配 paged=false 走全量模式。
--       代码侧装不下的部分保留在宿主页面：
--       - 适用校区下拉（全站校区范围 store 的同一份数据）→ #field-campusId 插槽
--       - 节次编码 CodeInput → #field-slotCode 插槽
--       - 开始/结束时间 el-time-picker 与时长自动重算 → #field-startTime / #field-endTime 插槽
--       - 来源/星期/适用校区/时间四列是多字段合成或查名称 → 模块渲染器
--       - 「查看引用」弹窗（引用课次、清理墓碑）→ custom 动作 + extraActions
--       机构/校区是范围参数，走 crud.fixedParams 强制附加，不进 query_json。
--
-- 归属：节次属于教培业务资源（节次/星期/时段类型/排课），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1016：接在 1015（学期）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1016, 'organization-time-slots', '节次', '/organizations/time-slots', 20,
 '[
   {"prop":"slotCode","label":"节次编码","width":150,"fixed":"left","sortable":true},
   {"prop":"slotName","label":"节次名称","minWidth":180,"showOverflowTooltip":true,"sortable":true},
   {"prop":"templateId","label":"来源","width":150,"showOverflowTooltip":true,"sortable":true,"renderer":"timeSlotSource"},
   {"prop":"weekday","label":"星期","width":90,"sortable":true,"renderer":"timeSlotWeekday"},
   {"prop":"campusId","label":"适用校区","width":150,"showOverflowTooltip":true,"sortable":true,"renderer":"timeSlotCampus"},
   {"prop":"startTime","label":"时间","minWidth":180,"sortable":true,"renderer":"timeSlotRange"},
   {"prop":"durationMinutes","label":"时长","width":100,"align":"right","sortable":true},
   {"prop":"slotType","label":"类型","width":120,"type":"dict","dictType":"slot_type","sortable":true},
   {"prop":"status","label":"状态","width":120,"sortable":true,"renderer":"timeSlotStatus"}
 ]',
 NULL,
 '[
   {"action":"time-slot-create","label":"新增节次","position":"toolbar","buttonType":"primary","actionType":"create"},
   {"action":"time-slot-edit","label":"编辑","position":"row","buttonType":"primary","actionType":"edit"},
   {"action":"time-slot-refs","label":"查看引用","position":"row","buttonType":"primary","actionType":"custom"},
   {"action":"time-slot-delete","label":"删除","position":"row","buttonType":"danger","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"campusId","label":"适用校区","type":"custom","placeholder":"留空表示机构通用"},
     {"field":"slotCode","label":"节次编码","type":"custom","required":true},
     {"field":"slotName","label":"节次名称","type":"input","required":true,"maxlength":64},
     {"field":"slotType","label":"节次类型","type":"dict-select","dictType":"slot_type","placeholder":"选择类型"},
     {"field":"weekday","label":"星期","type":"select","defaultValue":"1","options":[{"label":"周一","value":"1"},{"label":"周二","value":"2"},{"label":"周三","value":"3"},{"label":"周四","value":"4"},{"label":"周五","value":"5"},{"label":"周六","value":"6"},{"label":"周日","value":"7"}]},
     {"field":"startTime","label":"开始时间","type":"custom","required":true},
     {"field":"endTime","label":"结束时间","type":"custom","required":true},
     {"field":"durationMinutes","label":"时长（分钟）","type":"number","defaultValue":90,"min":1,"disabledOn":["create","edit"],"tip":"由开始和结束时间自动计算"},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"inactive"}]}
   ]
 }',
 '{"paged":false,"emptyText":"当前范围暂无节次数据。","description":"节次按校区归属，留空表示机构通用；范围由顶部横幅的校区芯片切换，选中校区时列表同时含本校区与机构通用节次。后端要求时长与起止时间差一致，时长随开始/结束时间自动计算。"}',
 '{
   "width": "560px",
   "createTitle": "新增节次",
   "editTitle": "编辑节次",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "节次已新增",
   "updateMessage": "节次已更新"
 }',
 'active', '组织-节次明细列表（配置化/全量模式）', 0);
