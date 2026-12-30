-- ============================================================================
-- V239：教师/课程/学员/节次 4 个单表列表切通用查询（B 类收尾）
--
-- 范围：教师档案、课程档案、学员档案、节次明细 4 个分页列表，走
--       /system/lists/{resource_code}/page；查询语义全部落进 sys_list_config。
--
-- 口径（与各自旧接口逐一对照，V238 注释同款约定）：
--   1) 教师：ORG_SCOPE（登录机构收窄、平台管理员可跨机构，与旧 InstitutionScopeGuard
--      同一个实现）+ PARAM_EQ(status) + jp_teacher 数据范围 + preGuard
--      TEACHER_CAMPUS_GUARD（campusId 是被动等值筛选，受限角色照旧过校区白名单；
--      PARAM_EQ 底座只认 institutionId/status，业务参数必须走 hook）；
--      query_json 的 keyword 控件补 keywordFields=[teacherCode,teacherName,phone]，
--      phone 加密列走 fuzzySearch 令牌列匹配，与旧注解候选集完全一致；
--   2) 课程：保持旧行为——institutionId/status 是传了才收窄的被动等值（PARAM_EQ），
--      categoryId 走 preGuard COURSE_CATEGORY_GUARD（同为被动等值）；不做数据范围，
--      「未传 institutionId 读全库」的已知缺口原样保留（收紧是另一个决定，不在迁移里
--      夹带）；keywordFields 补 [courseCode,courseName,subjectName]；
--   3) 学员：ORG_SCOPE + preGuard STUDENT_VISIBLE_GUARD（经班级名册 EXISTS 收窄，
--      与旧 pageStudents 的 applyStudentVisible 同一段代码）；旧接口的 6 个筛选
--      （学号/姓名 contains、性别/状态 in、入学日期区间）旧实现靠具名 DTO 字段平铺
--      接收，通用接口接不住平铺参数，所以 page_json 打开 queryConditions 让前端
--      并成 conditions JSON（open() 对这些列全部支持）；query_json 头部补 keyword
--      控件（keywordFields=[studentNo,studentName]，与旧「模糊匹配学号/姓名」同语义）
--      ——小程序学员列表页的搜索框与工作台卡片都靠这个参数，不补则搜索静默失效，
--      PC 学员页也会多出一个「关键字」框（配置驱动，两端共用）；
--   4) 节次：ORG_SCOPE（旧 assertSameInstitution 连平台管理员都拒，这里与校区页
--      口径拉齐为「登录机构收窄、平台管理员可跨机构」）+ preGuard
--      TIME_SLOT_CAMPUS_GUARD（传 campusId 时「本校区 + 机构通用」并校验归属）
--      + jp_time_slot 数据范围；page_json 已是 paged=true + queryConditions=true。
--   5) 默认排序与旧实现一字不差：教师 机构→校区→编码、课程 机构→分类→编码、
--      学员 机构→学号、节次 星期→排序号→开始时间；通用列表自动压主键兜底。
--   6) 通用列表资源绑定由 GenericListBindingBootstrap 按 menu_code 在重启时幂等
--      补绑（这些资源此前没有通用绑定），无需迁移播种。
--
-- 清理：4 个旧 GET #page 接口的方法绑定软删（handler_key 全串精确等值；
--      TeacherController#page 已随代码删除，Course/Student/TimeSlot 同）。
--
-- 兼容自查：纯 DML；teachers/courses/students 的 query_json 整值替换（与 V199 同款，
--   替换值 = 线上现值原样保留原控件、只在头部插入 keyword 控件），page_json 只用
--   JSON_SET 改 queryConditions 一个键（其它键保留，TRUE 产出 JSON 布尔 true）；
--   WHERE 按 (resource_code, deleted=0) 精确命中，整脚本重放结果一致；
--   无 DDL / CTE / 窗口函数 / IF() / PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/education-teachers/page',
    `query_table` = 'jp_teacher',
    `data_scope_resource_key` = 'jp_teacher',
    `query_meta_json` = '{"fixedFilters":[{"type":"ORG_SCOPE","subject":"教师"},{"type":"PARAM_EQ","param":"status","field":"status","valueType":"STRING"}],"preGuard":"TEACHER_CAMPUS_GUARD","defaultSorts":[{"field":"institutionId","order":"asc"},{"field":"campusId","order":"asc"},{"field":"teacherCode","order":"asc"}]}',
    `query_json` = '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"编码/姓名/手机号","keywordFields":["teacherCode","teacherName","phone"]},
   {"field":"status","label":"状态","type":"dict-select","dictType":"teacher_status","operator":"eq","placeholder":"全部状态"}
 ]'
WHERE `resource_code` = 'education-teachers'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/education-courses/page',
    `query_table` = 'jp_course',
    `data_scope_resource_key` = NULL,
    `query_meta_json` = '{"fixedFilters":[{"type":"PARAM_EQ","param":"institutionId","field":"institutionId","valueType":"LONG"},{"type":"PARAM_EQ","param":"status","field":"status","valueType":"STRING"}],"preGuard":"COURSE_CATEGORY_GUARD","defaultSorts":[{"field":"institutionId","order":"asc"},{"field":"categoryId","order":"asc"},{"field":"courseCode","order":"asc"}]}',
    `query_json` = '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"编码/名称/学科","keywordFields":["courseCode","courseName","subjectName"]},
   {"field":"status","label":"状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]}
 ]'
WHERE `resource_code` = 'education-courses'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/education-students/page',
    `query_table` = 'jp_student',
    `data_scope_resource_key` = NULL,
    `query_meta_json` = '{"fixedFilters":[{"type":"ORG_SCOPE","subject":"学员"}],"preGuard":"STUDENT_VISIBLE_GUARD","defaultSorts":[{"field":"institutionId","order":"asc"},{"field":"studentNo","order":"asc"}]}',
    `query_json` = '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"学号/姓名","keywordFields":["studentNo","studentName"]},
   {"field":"studentNo","label":"学号","type":"input","operator":"contains","placeholder":"按学号模糊匹配"},
   {"field":"studentName","label":"姓名","type":"input","operator":"contains","placeholder":"按姓名模糊匹配"},
   {"field":"gender","label":"性别","type":"dict-select","dictType":"gender","operator":"in"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"student_status","operator":"in"},
   {"field":"enrolledAt","modelKey":"enrolledAtFrom","label":"入学日期起","type":"date","operator":"gte"},
   {"field":"enrolledAt","modelKey":"enrolledAtTo","label":"入学日期止","type":"date","operator":"lte"}
 ]',
    `page_json` = JSON_SET(
        COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
        '$.queryConditions', TRUE)
WHERE `resource_code` = 'education-students'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/organization-time-slots/page',
    `query_table` = 'jp_time_slot',
    `data_scope_resource_key` = 'jp_time_slot',
    `query_meta_json` = '{"fixedFilters":[{"type":"ORG_SCOPE","subject":"时间段"}],"preGuard":"TIME_SLOT_CAMPUS_GUARD","defaultSorts":[{"field":"weekday","order":"asc"},{"field":"sortNo","order":"asc"},{"field":"startTime","order":"asc"}]}'
WHERE `resource_code` = 'organization-time-slots'
  AND `deleted` = 0;

-- 下线 4 个旧分页接口的功能绑定（控制器与 Service 方法已随代码删除）
UPDATE `sys_feature_api`
SET `deleted` = 1
WHERE `deleted` = 0
  AND `handler_key` IN (
    'com.cornerstone.module.education.teacher.controller.TeacherController#page(com.cornerstone.module.education.teacher.dto.TeacherPageQuery)',
    'com.cornerstone.module.education.course.controller.CourseController#page(com.cornerstone.module.education.course.dto.CoursePageQuery)',
    'com.cornerstone.module.education.student.controller.StudentController#page(com.cornerstone.module.education.student.dto.StudentPageQuery)',
    'com.cornerstone.module.organization.controller.TimeSlotController#page(com.cornerstone.module.organization.dto.TimeSlotPageQuery)'
  );
