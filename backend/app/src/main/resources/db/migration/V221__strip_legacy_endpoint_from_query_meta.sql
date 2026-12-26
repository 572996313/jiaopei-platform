-- ============================================================================
-- V221：清理列表配置 query_meta_json 中已退役的 legacyEndpoint 字段
--
-- 背景：legacyEndpoint 原用于启动时把旧接口的功能绑定迁移到通用列表资源，
--       现已统一为按 menu_code 对应页面功能初始化绑定，代码不再读取该字段。
--       清理 5 个试点配置里残留的 legacyEndpoint 键，避免管理页「通用查询」
--       文本域继续展示失效配置；fixedFilters / defaultSorts / preGuard 原样保留。
--
-- 兼容自查：纯 DML；无 DDL / CTE / 窗口函数 / IF() / PREPARE；只用 MySQL 8
--   支持的 JSON_REMOVE / JSON_CONTAINS_PATH / JSON_VALID，WHERE 限定 5 个试点
--   资源编码且仅当键存在时更新，整脚本重放结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `query_meta_json` = JSON_REMOVE(`query_meta_json`, '$.legacyEndpoint')
WHERE `resource_code` IN ('organization-campuses', 'organization-classrooms', 'organization-terms',
                          'education-class-types', 'education-fee-items')
  AND `deleted` = 0
  AND `query_meta_json` IS NOT NULL
  AND CASE WHEN JSON_VALID(`query_meta_json`)
           THEN JSON_CONTAINS_PATH(`query_meta_json`, 'one', '$.legacyEndpoint')
           ELSE 0 END = 1;
