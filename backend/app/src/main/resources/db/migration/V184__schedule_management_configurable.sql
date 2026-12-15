-- ============================================================================
-- V184：「排课管理」改为「配置化列表 + 薄宿主」
--
-- 背景：排课管理页（/scheduling）原来整页手写（FilterBar + 独立日期条 + el-table），
--       列/查询/按钮都散在 .vue 里，与别处的配置化列表口径不一致。
--       后端 /education/schedules/lessons/page 早已是 PageResult + conditions + 排序白名单，
--       本次把页面壳收薄，列/查询/动作全部落进 sys_list_config；排课表单与周期计划/规则弹窗
--       配置装不下，仍留在宿主 .vue。
--
-- 低代码侧配套（本脚本之外）：
--   1) ScheduleLessonView 增加班级/教室/时段/教师名称与关联原课字段：列表直接读行数据，
--      不再靠宿主加载字典映射，也不再逐条拉关联课次详情；
--   2) LESSON_CONDITIONS 增加 termId：学期筛选真正参与课次查询（此前只收窄班级候选）；
--   3) module-education 注册 4 个单元格渲染器（时段/教师/状态/停补关联）；
--   4) 查询区学期/班级/排课日期走 query_json 的 type=custom + 宿主 #query-* 插槽，
--      排课日期选完即 applyQuery（保留「选中即切换」的导航手感）。
--
-- 落库内容：
--   1) 列表配置 1025（resource_code=education-schedule-lessons，分页接口 /education/schedules/lessons/page）。
--   2) 不新增 sys_form_config：新增/编辑排课带冲突预检与状态锁定，表单仍由宿主 ScheduleLessonFormDialog 承接。
--
-- 菜单 16（education_scheduling）仍指向静态路由 education/ScheduleManageView：新增/编辑排课、
-- 周期计划、排课规则、帮助弹窗和三个查询自定义控件留在宿主 .vue，所以本脚本不改菜单节点，
-- 已授权角色无需重新授权。
--
-- 归属：排课是教培业务资源，列表配置只种在 app 侧，不进核心 cornerstone/migration
--   （ExternalIdVocabularyGuardTest 硬约束），故无核心双轨。
--
-- 兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键 (resource_code, deleted) 兜底，
--   整脚本重放结果一致；无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
--   半实施失败逐条重跑对应 INSERT 即可。
-- ============================================================================

-- 排课管理：分页 + 条件查询；机构/校区由宿主 fixedParams 强制附加，不在 query_json
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1025, 'education-schedule-lessons', '排课管理', '/education/schedules/lessons/page', 20, 'education_scheduling',
 '[
   {"prop":"lessonDate","label":"上课日期","width":120,"sortable":true},
   {"prop":"lessonWeekday","label":"星期","width":100,"sortable":true,"type":"map","valueMap":{"1":"周一","2":"周二","3":"周三","4":"周四","5":"周五","6":"周六","7":"周日"}},
   {"prop":"className","label":"班级","minWidth":160,"showOverflowTooltip":true,"emptyText":"-"},
   {"prop":"classroomName","label":"教室","minWidth":150,"showOverflowTooltip":true,"emptyText":"未选择"},
   {"prop":"startTime","label":"时段","minWidth":170,"sortable":true,"renderer":"scheduleTimeSlot"},
   {"prop":"teacherIds","label":"教师","minWidth":200,"renderer":"scheduleTeacherNames"},
   {"prop":"lessonTitle","label":"课程主题","minWidth":160,"showOverflowTooltip":true,"sortable":true},
   {"prop":"lessonStatus","label":"状态","width":120,"sortable":true,"renderer":"scheduleLessonStatus"},
   {"prop":"remark","label":"备注","minWidth":180,"showOverflowTooltip":true,"sortable":true},
   {"prop":"relatedLessonId","label":"停补关联","minWidth":200,"renderer":"scheduleLessonRelation"}
 ]',
 '[
   {"field":"termId","label":"学期","type":"custom","operator":"eq"},
   {"field":"classId","label":"班级","type":"custom","operator":"eq"},
   {"field":"lessonDate","label":"排课日期","type":"custom","operator":"eq"},
   {"field":"lessonStatus","label":"课次状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"已排课","value":"scheduled"},{"label":"已调课","value":"rescheduled"},{"label":"已停课","value":"cancelled"},{"label":"已补课","value":"makeup"},{"label":"已结课","value":"completed"}]}
 ]',
 '[
   {"action":"schedule-create","label":"新增排课","position":"toolbar","buttonType":"primary","permission":"education:schedule:write","actionType":"custom"},
   {"action":"schedule-plan-list","label":"周期计划","position":"toolbar","actionType":"custom"},
   {"action":"schedule-rule-list","label":"排课规则","position":"toolbar","actionType":"custom"},
   {"action":"schedule-help","label":"帮助","position":"toolbar","actionType":"custom"},
   {"action":"schedule-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:schedule:write","actionType":"custom"},
   {"action":"schedule-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:schedule:write","actionType":"delete"},
   {"action":"schedule-related-jump","label":"查看原停课","position":"row","actionType":"custom"}
 ]',
 NULL,
 '{"paged":true,"rowKey":"id","displayField":"lessonTitle","queryConditions":true,"defaultSort":[{"field":"lessonDate","order":"asc"},{"field":"startTime","order":"asc"}],"emptyText":"当前筛选范围下暂无排课记录。"}',
 NULL,
 NULL,
 'active', '排课管理列表（配置化，工具栏动作 + 自定义排课弹窗）', 0);
