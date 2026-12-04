-- ============================================================================
-- V130：教师档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：教师档案是学员档案之后的第二张「配置 + 几十行宿主」样板页。
--       表格列 / 查询条件 / 按钮 / 新增编辑表单全部落在这行 JSON；
--       导入、导出、匹配账号、统计开关与校区下拉保留在宿主（代码侧不可配置）。
--
-- 归属：教师属于教培业务资源，只种在 app 侧迁移，不进底座 cornerstone/migration
--       （底座不得携带「教师」等行业词汇，ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1006：小号段 1~3 留给底座种子，业务资源从 1004 起顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1006, 'education-teachers', '教师档案', '/education/teachers/page', 20,
 '[
   {"prop":"teacherCode","label":"教师编码","width":160,"fixed":"left","sortable":true},
   {"prop":"teacherName","label":"教师姓名","minWidth":160,"fixed":"left","sortable":true,"showOverflowTooltip":true},
   {"prop":"campusId","label":"校区","minWidth":160,"renderer":"teacherCampus"},
   {"prop":"phone","label":"手机号","width":150,"sortable":true},
   {"prop":"userId","label":"登录账号","width":110,"renderer":"teacherAccountBound"},
   {"prop":"employmentType","label":"用工类型","width":120,"sortable":true,"type":"dict","dictType":"employment_type"},
   {"prop":"status","label":"状态","width":120,"sortable":true,"type":"dict","dictType":"teacher_status","tagTypeMap":{"active":"success","suspended":"warning","left":"info"}},
   {"prop":"hiredAt","label":"入职日期","width":140,"sortable":true},
   {"prop":"remark","label":"备注","minWidth":200,"sortable":true,"showOverflowTooltip":true}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"编码/姓名/手机号"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"teacher_status","operator":"eq","placeholder":"全部状态"}
 ]',
 '[
   {"action":"teacher-create","label":"新增教师","position":"toolbar","buttonType":"primary","permission":"education:profile:write","actionType":"create"},
   {"action":"teacher-import","label":"导入档案","position":"toolbar","permission":"education:profile:write","actionType":"custom"},
   {"action":"teacher-export","label":"导出","position":"toolbar","actionType":"custom"},
   {"action":"teacher-link","label":"匹配账号","position":"toolbar","permission":"education:profile:write","actionType":"custom"},
   {"action":"teacher-stats","label":"统计","position":"toolbar","actionType":"custom"},
   {"action":"teacher-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:profile:write","actionType":"edit"},
   {"action":"teacher-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:profile:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"teacherCode","label":"教师编码","type":"custom","required":true,"placeholder":"例如 TCH-20260609-001"},
     {"field":"teacherName","label":"教师姓名","type":"input","required":true,"maxlength":64,"placeholder":"请输入教师姓名"},
     {"field":"campusId","label":"归属校区","type":"custom","placeholder":"选择校区"},
     {"field":"phone","label":"手机号","type":"input","maxlength":32,"placeholder":"请输入手机号"},
     {"field":"employmentType","label":"用工类型","type":"dict-select","dictType":"employment_type"},
     {"field":"status","label":"状态","type":"dict-select","dictType":"teacher_status"},
     {"field":"hiredAt","label":"入职日期","type":"date"},
     {"field":"maxWeeklyLessons","label":"每周负载上限（节）","type":"number","min":1,"defaultValue":null,"placeholder":"不限"},
     {"field":"maxDailyLessons","label":"每日负载上限（节）","type":"number","min":1,"defaultValue":null,"tip":"留空表示不限；超出时排课只提示不拦。"},
     {"field":"remark","label":"备注","type":"textarea","rows":3,"maxlength":500,"gridSpan":2,"placeholder":"补充教师说明"}
   ]
 }',
 '{"emptyText":"当前筛选范围下暂无教师数据。"}',
 '{
   "width": "720px",
   "createTitle": "新增教师",
   "editTitle": "编辑教师",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "教师已新增",
   "updateMessage": "教师已更新"
 }',
 'active', '教务-教师档案列表（配置化）', 0);
