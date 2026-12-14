-- ============================================================================
-- V181：班级档案改为「配置化列表 + 档案抽屉」
--
-- 背景：班级档案页原先是「班级下拉选择器 + 主档/风险/任课教师工作台」，进页先选班、
--       列表本身不可浏览。V181 把它统一成学员档案那套交互：列表是主表（可按关键字/
--       状态/开班日期筛选，校区仍由顶部横幅收窄），行内「档案」打开右侧抽屉看主档风险
--       与任课教师，主档新增/编辑/删除走列表行操作与配置化弹窗。
--
-- 落库内容：
--   1) 列表配置 1017（resource_code=education-classes，分页接口 /education/classes/page）；
--   2) 弹窗表单 101035（education-classes:dialog，字段控件见 sys_form_config）。
--
-- 菜单 23 仍指向静态路由 education/ClassManagementView：页面壳（CodeInput、关联下拉、
-- 课时目标复合控件、导入向导、档案抽屉）留在宿主 .vue，不走菜单驱动的通用列表页，
-- 所以本脚本不改菜单节点，已授权角色无需重新授权。
--
-- 归属：班级是教培业务资源，列表配置与表单配置只种在 app 侧，不进核心
--   cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束），故无核心双轨。
--
-- 兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键 (resource_code, deleted)、
--   (form_key, deleted) 兜底，整脚本重放结果一致；无 DDL / CTE / 窗口函数 /
--   JSON_TABLE / IF() / PREPARE。半实施失败逐条重跑对应 INSERT 即可。
-- ============================================================================

-- 班级档案列表：分页 + 条件查询；校区/机构由宿主 fixedParams 强制附加，不在 query_json
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1017, 'education-classes', '班级档案', '/education/classes/page', 20, 'education_classes',
 '[
   {"prop":"classCode","label":"班级编码","width":150,"fixed":"left","sortable":true},
   {"prop":"className","label":"班级名称","minWidth":180,"fixed":"left","showOverflowTooltip":true,"sortable":true},
   {"prop":"campusName","label":"校区","width":120,"showOverflowTooltip":true},
   {"prop":"termName","label":"学期","width":150,"showOverflowTooltip":true},
   {"prop":"courseName","label":"课程","minWidth":140,"showOverflowTooltip":true},
   {"prop":"classTypeName","label":"班型","width":120,"showOverflowTooltip":true},
   {"prop":"teacherName","label":"主讲教师","width":120,"showOverflowTooltip":true},
   {"prop":"currentStudents","label":"在班 / 容量","width":110,"renderer":"classCapacity"},
   {"prop":"weeklyLessons","label":"课时目标","minWidth":170,"renderer":"classLessonTarget"},
   {"prop":"status","label":"状态","width":100,"renderer":"classStatus"},
   {"prop":"openedAt","label":"开班日期","width":120,"sortable":true},
   {"prop":"remark","label":"备注","minWidth":180,"showOverflowTooltip":true}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"班级编码 / 名称"},
   {"field":"status","label":"班级状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"规划中","value":"planning"},{"label":"启用","value":"active"},{"label":"停用","value":"inactive"},{"label":"已结课","value":"closed"}]},
   {"field":"openedAt","modelKey":"openedAtFrom","label":"开班日期起","type":"date","operator":"gte"},
   {"field":"openedAt","modelKey":"openedAtTo","label":"开班日期止","type":"date","operator":"lte"}
 ]',
 '[
   {"action":"class-create","label":"新增班级","position":"toolbar","buttonType":"primary","permission":"education:class:write","actionType":"create"},
   {"action":"class-import","label":"导入班级","position":"toolbar","permission":"education:class:write","actionType":"custom"},
   {"action":"class-profile","label":"档案","position":"row","actionType":"custom"},
   {"action":"class-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:class:write","actionType":"edit"},
   {"action":"class-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:class:write","actionType":"delete"}
 ]',
 NULL,
 '{"paged":true,"rowKey":"id","displayField":"className","queryConditions":true,"defaultSort":[{"field":"classCode","order":"asc"}],"emptyText":"当前筛选范围下暂无班级，点击「新增班级」录入。","description":"班级档案只管「这个班是怎么搭的」——班型、课程、容量、任课教师；入班、退班和家长联系人在「分班与名册」。列表按顶部横幅的校区范围收窄；点行内「档案」看主档风险与任课教师。课时目标按周或按月录入，按月由后端按「每月节数 × 12 ÷ 52」换算成每周节数；整班总课时只用于课时进度，不参与每周应排节数的计算。"}',
 '{"formKey":"education-classes:dialog","width":"760px","createTitle":"新增班级","editTitle":"编辑班级","submitText":"保存","cancelText":"取消","createMessage":"班级主档已新增","updateMessage":"班级主档已更新","reloadAfterSubmit":true}',
 NULL,
 'active', '班级档案列表（配置化，行内档案抽屉）', 0);

-- 班级新增/编辑弹窗；classCode 与五个关联下拉、课时目标复合控件由宿主 #field-* 插槽渲染
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101035, 'education-classes:dialog', '班级新增/编辑', '列表弹窗', 'education-classes',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"classCode","label":"班级编码","type":"custom","required":true},
     {"field":"campusId","label":"所属校区","type":"custom","required":true,"showOn":["create"]},
     {"field":"className","label":"班级名称","type":"input","required":true,"maxlength":64,"placeholder":"如 2026 春季数学提高班"},
     {"field":"termId","label":"所属学期","type":"custom"},
     {"field":"courseId","label":"课程","type":"custom"},
     {"field":"classTypeId","label":"班型","type":"custom"},
     {"field":"teacherId","label":"主讲教师","type":"custom"},
     {"field":"capacityLimit","label":"容量上限","type":"number","defaultValue":0,"min":0,"max":9999,"tip":"0 表示暂不限制；不能小于当前在班人数。"},
     {"field":"lessonTarget","label":"课时目标","type":"custom","gridSpan":2},
     {"field":"status","label":"班级状态","type":"select","defaultValue":"planning","options":[{"label":"规划中","value":"planning"},{"label":"启用","value":"active"},{"label":"停用","value":"inactive"},{"label":"已结课","value":"closed"}]},
     {"field":"openedAt","label":"开班日期","type":"date","showOn":["create"]},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":2,"maxlength":500,"placeholder":"选填，如「与XX机构合作班」"}
   ]
 }',
 'education:class:write', 'active', 0, '班级档案-新增/编辑弹窗', 0);
