-- ============================================================================
-- V230：部门负责人列改造修复（V229 第 3 条静默无效的补丁）
--
-- 背景：V229 的负责人列 JSON_REPLACE 里，JSON_SEARCH(..., '$[*].prop') 返回的是
--       **键路径**（"$[4].prop"）而非元素路径，脚本再拼 '.prop' 得到
--       "$[4].prop.prop" 这种不存在的 path——JSON_REPLACE 对不存在的 path 静默
--       忽略，整条 UPDATE 0 行生效且不报错（Flyway 记 success）。endpoint/
--       query_table/query_meta_json/query_json/page_json/数据源四条均正常，
--       只有负责人列这一条无效，本条补齐。
--
-- 修法：JSON_SEARCH 命中路径 LEFT 剥掉尾部 5 字符（'.prop'）得元素路径 "$[4]"，
--       再拼 '.type' / '.optionsLoader'；prop 键直接用命中路径。UPDATE 的 SET
--       右侧全部基于旧行值求值，三处 JSON_SEARCH 独立命中同一路径，结果一致。
--
-- 归属：部门是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V197__department_leader_column_options.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；WHERE 带 JSON_VALID + JSON_SEARCH 空值守卫，已改造过
--   （prop=leaderUserId）时 JSON_SEARCH 找不到 leaderName 整条跳过，可重放；
--   无 DDL/CTE/窗口函数/JSON_TABLE/IF()/PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_REPLACE(
        `columns_json`,
        JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')),
        'leaderUserId',
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop'))) - 5),
               '.type'),
        'options',
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop'))) - 5),
               '.optionsLoader'),
        'department-leaders')
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0
  AND JSON_VALID(`columns_json`)
  AND JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop') IS NOT NULL;
