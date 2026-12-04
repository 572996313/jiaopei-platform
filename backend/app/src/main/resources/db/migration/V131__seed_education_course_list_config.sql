-- ============================================================================
-- V131：课程档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：课程档案是学员/教师之后的第三张「配置 + 几十行宿主」样板页。
--       表格列 / 查询条件 / 按钮 / 新增编辑表单全部落在这行 JSON；
--       课程分类卡（从属档案）、编码建议号控件与分类下拉（动态选项）保留在宿主。
--
-- 归属：课程属于教培业务资源，只种在 app 侧迁移，不进底座 cornerstone/migration
--       （底座不得携带「课程」「学科」等行业词汇，ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1007：接在 1004~1006 之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1007, 'education-courses', '课程档案', '/education/courses/page', 20,
 '[
   {"prop":"courseCode","label":"课程编码","width":150,"fixed":"left","sortable":true},
   {"prop":"courseName","label":"课程名称","minWidth":180,"fixed":"left","sortable":true,"showOverflowTooltip":true},
   {"prop":"categoryId","label":"课程分类","minWidth":160,"renderer":"courseCategory"},
   {"prop":"subjectName","label":"学科","width":120,"sortable":true},
   {"prop":"teachingMethod","label":"授课方式","width":140,"sortable":true,"type":"dict","dictType":"teaching_method"},
   {"prop":"status","label":"状态","width":100,"sortable":true,"renderer":"courseStatus"},
   {"prop":"remark","label":"备注","minWidth":180,"sortable":true,"showOverflowTooltip":true}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"编码/名称/学科"},
   {"field":"status","label":"状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"启用","value":"active"},{"label":"停用","value":"inactive"}]}
 ]',
 '[
   {"action":"course-create","label":"新增课程","position":"toolbar","buttonType":"primary","permission":"education:catalog:write","actionType":"create"},
   {"action":"course-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:catalog:write","actionType":"edit"},
   {"action":"course-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:catalog:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"categoryId","label":"课程分类","type":"custom","placeholder":"选择课程分类"},
     {"field":"courseCode","label":"课程编码","type":"custom","required":true,"placeholder":"例如 CRS-20260609-001"},
     {"field":"courseName","label":"课程名称","type":"input","required":true,"maxlength":128,"placeholder":"请输入课程名称"},
     {"field":"subjectName","label":"学科","type":"input","maxlength":64,"placeholder":"例如 数学"},
     {"field":"teachingMethod","label":"授课方式","type":"dict-select","dictType":"teaching_method"},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"inactive"}]},
     {"field":"remark","label":"备注","type":"textarea","rows":3,"maxlength":500,"gridSpan":2,"placeholder":"补充课程说明"}
   ]
 }',
 '{"emptyText":"当前筛选范围下暂无课程，点击「新增课程」录入。","description":"课程是班级主档与排课的前置档案；课程分类是课程的从属档案，跟着课程同屏维护。列表只列常用列，备注等其余字段在编辑弹窗里看；关键字可检索编码、名称或学科。"}',
 '{
   "width": "560px",
   "createTitle": "新增课程",
   "editTitle": "编辑课程",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "课程已新增",
   "updateMessage": "课程已更新"
 }',
 'active', '教务-课程档案列表（配置化）', 0);
