-- ============================================================================
-- V134：系统参数打开「多选 + 批量删除」（底座镜像）
--
-- 与 app 侧 V145 对 system-configs 的改动保持一致：追加 batch-delete 工具栏动作，
-- 并把页面壳 selectable 置 true。底座基线只带系统参数这一行，业务资源（学员/教师/
-- 课程等）的同类改动只在 app 迁移里做，避免底座出现行业词汇。
--
-- 兼容自查：纯 DML；只用 JSON_ARRAY_APPEND / JSON_SET / JSON_SEARCH /
--          COALESCE / NULLIF，均为 MySQL 8.0 可用函数，无 DDL、无 CTE/窗口函数/
--          IF()/PREPARE。actions 段按 JSON_SEARCH 判重，page 段 JSON_SET 幂等，
--          重复执行结果一致。
-- ============================================================================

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
