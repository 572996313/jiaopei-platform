-- ============================================================================
-- V231：部门负责人列补 optionsLoader（V230 的第二次补丁）
--
-- 背景：V230 用 JSON_REPLACE 把负责人列改成选项映射列，type 替换成功了
--       （原列本就有 type 键），但 optionsLoader 是**新键**——JSON_REPLACE
--       只替换已存在的路径，对不存在的路径静默忽略，导致 optionsLoader
--       没写入。前端拿不到数据源编码，选项映射列退化成显示原始用户 ID。
--       与 V229 的"JSON_SEARCH 键路径当元素路径用"是同类静默无效坑，
--       根因不同：这次是 REPLACE 与 SET 的语义差异。新增键一律 JSON_SET。
--
-- 修法：JSON_SET 直接插入 '$[i].optionsLoader'；元素路径由 prop 命中路径
--       LEFT 剥掉尾部 5 字符（'.prop'）得到。
--
-- 归属：部门是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V198__department_leader_options_loader.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；WHERE 带找到 leaderUserId 列 + 尚无 department-leaders
--   两个守卫，已补过（loader 已存在）时整条跳过，可重放；无 DDL/CTE/窗口函数/
--   JSON_TABLE/IF()/PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderUserId', NULL, '$[*].prop')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderUserId', NULL, '$[*].prop'))) - 5),
               '.optionsLoader'),
        'department-leaders')
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0
  AND JSON_VALID(`columns_json`)
  AND JSON_SEARCH(`columns_json`, 'one', 'leaderUserId', NULL, '$[*].prop') IS NOT NULL
  AND JSON_SEARCH(`columns_json`, 'one', 'department-leaders', NULL, '$[*].optionsLoader') IS NULL;
