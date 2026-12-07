-- ============================================================================
-- V149：操作日志的查询协议开关下沉到 page_json（底座镜像）
--
-- 与 app 侧 V160 保持一致：给 system-operlogs 的 page_json 增加
-- queryConditions=true，保留 description / emptyText 等其它键。
-- 操作日志是底座概念，故该行在底座基线里同步调整；业务资源的同类配置只在 app 迁移里做。
--
-- 兼容自查：纯 DML；只用 JSON_SET / COALESCE / NULLIF，均为 MySQL 8.0 可用函数，
--          无 DDL、无 CTE/窗口函数/IF()/PREPARE。JSON_SET 重复执行结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
        '$.queryConditions', true)
WHERE `resource_code` = 'system-operlogs' AND `deleted` = 0;
