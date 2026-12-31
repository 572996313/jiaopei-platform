-- ============================================================================
-- V245：组织架构详情接口改挂到「编辑」按钮动作上
--
-- 背景：详情接口属于「按钮打开弹窗」的读取动作，与 submit 一样放在 actions_json[]
--   的动作级配置里；上一版 V244 放在资源级 crud_json.api.detail，这里迁到 org-edit
--   动作的 detail.api，并清掉资源级配置（避免两处配置、改一处不生效）。
--
-- 归属：底座组织能力，教培侧 V245 与核心侧 V210（cornerstone/migration/）的 SQL
--   内容须一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数（JSON_SEARCH / JSON_CONTAINS_PATH / JSON_SET /
--   JSON_REMOVE / JSON_EXTRACT / JSON_UNQUOTE / JSON_OBJECT），无 CTE / 窗口函数 /
--   JSON_TABLE / IF() / PREPARE；动作已配 detail 时跳过，可重复执行。
-- ============================================================================

-- 1) 给 org-edit 动作补 detail.api（actions_json 是数组：JSON_SEARCH 定位元素返回
--    "$[n].action"，剥掉 .action 尾巴得到 $[n] 再挂 .detail）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(
        `actions_json`,
        CONCAT(
            LEFT(
                JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'org-edit', NULL, '$[*].action')),
                CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'org-edit', NULL, '$[*].action'))) - 7),
            '.detail'),
        JSON_OBJECT('api', '/organizations/institutions/{id}'))
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'org-edit', NULL, '$[*].action') IS NOT NULL
  AND JSON_CONTAINS_PATH(
        `actions_json`, 'one',
        CONCAT(
            LEFT(
                JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'org-edit', NULL, '$[*].action')),
                CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'org-edit', NULL, '$[*].action'))) - 7),
            '.detail')) = 0;

-- 2) 清掉 V244/V209 的资源级 crud_json.api.detail，详情统一由按钮动作声明
UPDATE `sys_list_config`
SET `crud_json` = JSON_REMOVE(`crud_json`, '$.api.detail')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_EXTRACT(`crud_json`, '$.api.detail') IS NOT NULL;
