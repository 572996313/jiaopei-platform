-- ============================================================================
-- V219：状态列统一改用 common_status 字典渲染，退役状态专用列表渲染器
--
-- 背景：V207 统一状态口径后，校区/教室/学期/节次/课程/班型/班级七个列表的状态列
--       都只剩 启用(active)/停用(disabled) 两档，原先注册的前端渲染器
--       （campusStatus/classroomStatus/termStatus/timeSlotStatus/courseStatus/
--       classTypeStatus/classStatus）与 type=dict dictType=common_status 完全同形
--       （字典条目 tag_type 由 V189 回填：active=success、disabled=info）。
--       渲染器已从模块入口删除，本脚本把存量列表配置里引用它们的列改写成字典列，
--       否则删掉渲染器后这些列会退回显示裸的 active/disabled。
--
-- 写法：按 renderer 值用 JSON_SEARCH 定位列下标，JSON_SET 补 type/dictType、
--       JSON_REMOVE 删 renderer；不依赖列宽/列序（现场改过配置也能命中）。
--       WHERE 守卫「仍存在该 renderer 引用」，整脚本重放幂等（第二次命中 0 行）。
--       不改 V131/V135/V136/V138/V139/V140/V181 种子（已发脚本禁原地改）。
--
-- 归属：只涉及教培业务列表配置，全部种在 app/ 侧，底座无对应行，不需要 core 镜像。
--
-- 生产兼容自查：纯 DML；JSON_SEARCH/JSON_SET/JSON_REMOVE 均为 MySQL 5.7+/8.x
--   标准函数（V188 已有 JSON_SEARCH 先例）；无 CTE/窗口函数/IF()/PREPARE；
--   不限定 resource_code——凡是仍引用这些渲染器名的列表配置行一并迁移。
--   半实施失败处理：七条 UPDATE 相互独立，从失败语句起重跑即可。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'campusStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'campusStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'campusStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'campusStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classroomStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classroomStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classroomStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'classroomStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'termStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'termStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'termStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'termStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'timeSlotStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'courseStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'courseStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'courseStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'courseStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classTypeStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classTypeStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classTypeStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'classTypeStatus', NULL, '$[*].renderer') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'dict',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classStatus', NULL, '$[*].renderer')), '.renderer', '.dictType'),
        'common_status'
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'classStatus', NULL, '$[*].renderer'))
    )
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'classStatus', NULL, '$[*].renderer') IS NOT NULL;
