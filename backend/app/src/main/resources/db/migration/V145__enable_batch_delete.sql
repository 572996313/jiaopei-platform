-- ============================================================================
-- V145：9 个常规资源打开「多选 + 批量删除」
--
-- 背景：此前批量删除只能由前端逐条调单删接口，选一大片时请求数等于行数。
--       后端已为下列资源补齐 POST /batch-delete（一次事务、全有或全无），
--       这里把列表配置的页面壳打开 selectable，并在工具栏追加 batch-delete 动作。
--
-- 范围：学员、教师、课程、班型、收费项、教室、校区、学期、系统参数。
--       文件（对象存储）、公告（仅草稿）、时间段（课次引用/墓碑语义）不在本批，
--       它们的删除有额外语义，继续只允许逐行删除。
--
-- 兼容自查：纯 DML；只用 JSON_ARRAY_APPEND / JSON_SET / JSON_SEARCH /
--          COALESCE / NULLIF，均为 MySQL 8.0 可用函数，无 DDL、无 CTE/窗口函数/
--          IF()/PREPARE。actions 段按 JSON_SEARCH 判重，page 段 JSON_SET 幂等，
--          整脚本重复执行结果一致；只追加一个动作、只把 selectable 置 true，
--          不覆盖管理员已调整过的其它配置。
-- ============================================================================

-- 学员
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'student-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'education:profile:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'education-students' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'education-students' AND `deleted` = 0;

-- 教师
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'teacher-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'education:profile:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'education-teachers' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'education-teachers' AND `deleted` = 0;

-- 课程
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'course-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'education:catalog:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'education-courses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'education-courses' AND `deleted` = 0;

-- 班型
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'class-type-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'education:catalog:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'education-class-types' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'education-class-types' AND `deleted` = 0;

-- 收费项
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'fee-item-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'education:fee:config:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'education-fee-items' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'education-fee-items' AND `deleted` = 0;

-- 教室
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'classroom-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'organization:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'organization-classrooms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'organization-classrooms' AND `deleted` = 0;

-- 校区
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'campus-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'organization:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'organization-campuses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'organization-campuses' AND `deleted` = 0;

-- 学期
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'term-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'organization:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'organization-terms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'organization-terms' AND `deleted` = 0;

-- 系统参数
UPDATE `sys_list_config`
SET `actions_json` = JSON_ARRAY_APPEND(
        COALESCE(NULLIF(`actions_json`, ''), JSON_ARRAY()),
        '$',
        JSON_OBJECT('action', 'system-config-batch-delete', 'label', '批量删除',
                    'position', 'toolbar', 'buttonType', 'danger',
                    'permission', 'system:config:write', 'actionType', 'batch-delete'))
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'batch-delete') IS NULL;
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` = 'system-configs' AND `deleted` = 0;
