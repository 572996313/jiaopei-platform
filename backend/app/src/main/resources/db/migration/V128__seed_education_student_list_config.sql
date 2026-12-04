-- ============================================================================
-- V128：学员档案改为可配置列表（sys_list_config 新增一行）
--
-- 背景：学员档案页原本是手写表格 + 手写筛选 + 手写弹窗，是本仓库第一张「配置 + 几十行宿主」
--       的样板页。配置行落在 app 侧迁移，不进底座 cornerstone/migration：
--       底座不携带任何行业词汇（学员/机构/班级），这是 ExternalIdVocabularyGuardTest 的硬约束。
--
-- 与底座的对应关系：底座 V100~V199 只种 system-users / system-roles / system-configs 三行，
-- 教培的学员档案属于业务资源，只在 app 这条迁移里种。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键是 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1004 而不是 4：sys_list_config.id 无自增，界面新建的行走雪花号，
--          小号段留给底座种子(1~3)，业务资源从 1004 起避免撞号。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1004, 'education-students', '学员档案', '/education/students/page', 20,
 '[
   {"prop":"studentNo","label":"学号","width":140,"fixed":"left","sortable":true},
   {"prop":"studentName","label":"姓名","minWidth":120,"fixed":"left","sortable":true},
   {"prop":"gender","label":"性别","width":80,"type":"dict","dictType":"gender","sortable":true},
   {"prop":"guardianName","label":"监护人","minWidth":120,"sortable":true},
   {"prop":"guardianPhone","label":"监护人电话","width":150,"sortable":true},
   {"prop":"status","label":"状态","width":100,"type":"dict","dictType":"student_status","tagTypeMap":{"withdrawn":"info","suspended":"warning","graduated":"success","studying":"info"},"sortable":true},
   {"prop":"enrolledAt","label":"入学日期","width":130,"sortable":true},
   {"prop":"remark","label":"备注","minWidth":180,"sortable":true}
 ]',
 '[
   {"field":"studentNo","label":"学号","type":"input","operator":"contains","placeholder":"按学号模糊匹配"},
   {"field":"studentName","label":"姓名","type":"input","operator":"contains","placeholder":"按姓名模糊匹配"},
   {"field":"gender","label":"性别","type":"dict-select","dictType":"gender","operator":"in"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"student_status","operator":"in"},
   {"field":"enrolledAt","modelKey":"enrolledAtFrom","label":"入学日期起","type":"date","operator":"gte"},
   {"field":"enrolledAt","modelKey":"enrolledAtTo","label":"入学日期止","type":"date","operator":"lte"}
 ]',
 '[
   {"action":"student-create","label":"新增学员","position":"toolbar","buttonType":"primary","permission":"education:profile:write","actionType":"create"},
   {"action":"student-import","label":"导入学员","position":"toolbar","permission":"education:profile:write","actionType":"custom"},
   {"action":"student-help","label":"帮助","position":"toolbar","actionType":"custom"},
   {"action":"student-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:profile:write","actionType":"edit"},
   {"action":"student-contact","label":"联系人","position":"row","actionType":"custom"},
   {"action":"student-attendance","label":"考勤","position":"row","actionType":"custom"},
   {"action":"student-roster","label":"在班","position":"row","actionType":"custom"},
   {"action":"student-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:profile:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     { "field": "studentNo", "label": "学号", "type": "custom", "required": true,
       "placeholder": "留空按编号规则自动生成" },
     { "field": "studentName", "label": "姓名", "type": "input", "required": true, "maxlength": 64,
       "placeholder": "学员真实姓名" },
     { "field": "gender", "label": "性别", "type": "dict-select", "dictType": "gender" },
     { "field": "birthday", "label": "出生日期", "type": "date" },
     { "field": "guardianName", "label": "监护人姓名", "type": "input", "maxlength": 64,
       "placeholder": "家长姓名" },
     { "field": "guardianPhone", "label": "监护人电话", "type": "input", "maxlength": 32,
       "placeholder": "家长手机号" },
     { "field": "status", "label": "学员状态", "type": "dict-select", "dictType": "student_status" },
     { "field": "enrolledAt", "label": "入学日期", "type": "date" },
     { "field": "remark", "label": "备注", "type": "textarea", "rows": 3, "maxlength": 500,
       "placeholder": "补充学员说明" }
   ]
 }',
 '{"description":"","emptyText":"当前筛选范围下暂无学员，点击「新增学员」录入。"}',
 '{
   "width": "560px",
   "createTitle": "新增学员",
   "editTitle": "编辑学员",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "学员已新增",
   "updateMessage": "学员已更新",
   "reloadAfterSubmit": true
 }',
 'active', '教务-学员档案列表（配置化样板）', 0);
