-- ============================================================================
-- V160：操作日志的查询协议开关下沉到 page_json（教培侧，须与 cornerstone-core 的 V149 一致）
--
-- 背景：OperLogView.vue 原先只剩 resourceName 与 queryConditions 两项代码配置。
--       resourceName 已由 sys_list_config.resource_name 承担；本次把 queryConditions
--       写进 page_json，操作日志即可直接复用通用列表页模板，不再维护页面 vue。
--
-- 口径：只给 system-operlogs 的 page_json 增加 queryConditions=true，保留管理员已
--       调整过的 description / emptyText 等其它键；JSON_SET 重复执行结果一致。
--
-- 兼容自查：纯 DML；只用 JSON_SET / COALESCE / NULLIF，均为 MySQL 8.0 可用函数，
--          无 DDL、无 CTE/窗口函数/IF()/PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
        '$.queryConditions', true)
WHERE `resource_code` = 'system-operlogs' AND `deleted` = 0;
