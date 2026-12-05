-- ============================================================================
-- V135：常用操作上移工具栏（底座镜像：用户 / 角色 / 系统参数）
--
-- 与 app 侧 V146 对三个底座资源的改动保持一致：编辑、启停、删除改为优先放工具栏，
-- 作用于勾选行，页面壳打开 selectable。
--
-- 前端语义：编辑 toolbar 需恰好勾选 1 行；启停渲染成「启用/停用」下拉；删除走批量通道。
-- 底座基线只带这三行系统资源，业务资源（学员/教师/课程等）的同类调整只在 app 迁移里做，
-- 避免底座出现行业词汇（ExternalIdVocabularyGuardTest）。
--
-- 兼容自查：纯 DML；只用 JSON_SEARCH / JSON_UNQUOTE / JSON_SET / JSON_REMOVE /
--          REPLACE / COALESCE / NULLIF，均为 MySQL 8.0 可用函数，无 DDL、
--          无 CTE/窗口函数/IF()/PREPARE。每条语句先 JSON_SEARCH 判空，
--          重复执行结果一致；只改命中的键，不覆盖管理员调整过的其它配置。
-- ============================================================================

-- 用户：编辑、启停上移；启停按钮文案改为「启用/停用」
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action')),
              '.action', '.label'), '启用/停用')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action') IS NOT NULL;

-- 角色：编辑、启停上移；启停按钮文案改为「启用/停用」
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action')),
              '.action', '.label'), '启用/停用')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action') IS NOT NULL;

-- 系统参数：编辑上移；行内删除由 V134 追加的批量删除承担
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'config-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'config-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'config-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'config-delete', NULL, '$[*].action') IS NOT NULL;

-- 三个资源都打开多选：工具栏编辑/删除/启停依赖勾选
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` IN ('system-users', 'system-roles', 'system-configs')
  AND `deleted` = 0;
