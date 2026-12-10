-- ============================================================================
-- V171: 给存量列表按钮补齐 actionType
-- 背景：前端 ConfigurableCrudPage 不再按动作名/文案推断按钮行为（推断只会把
--   role-assign-menus 这类名字接到一个并不存在的内置实现上），缺省一律按
--   custom（宿主实现）处理。为了让不显式声明的存量配置不出现「按钮变哑」，
--   这里把底座三张列表页的已知动作一次性写实。
-- 只补空值：已显式配置的 actionType 原样保留，管理页手工改过的类型不会被覆盖。
-- 双胞胎脚本：backend/cornerstone-core/src/main/resources/cornerstone/migration/
--   V160__backfill_list_action_type.sql，两份 DML 内容一字不差。
-- 生产兼容自查：纯 DML；JSON_SEARCH/JSON_SET/JSON_EXTRACT/JSON_UNQUOTE/
--   SUBSTRING_INDEX/CONCAT/COALESCE 均为 MySQL 8.0 标准函数，无 CTE/窗口函数/
--   IF()；动作不存在时 @idx 为 NULL，UPDATE 的 WHERE 直接拦住，重复执行无副作用。
-- 半实施失败处理：逐条 UPDATE 互相独立，失败后从失败的那一条继续往下重跑即可。
-- ============================================================================

-- ---------------------------------------------------------------- system-users
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-create', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'create')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-import', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'custom')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-edit', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'edit')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'toggle-status')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- 重置密码没有内置实现，由 UserManagementView 的 extraActions 提供
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-reset-password', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'custom')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- 分配角色同理：业务专属弹窗，宿主实现
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-assign-roles', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'custom')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'user-deregister', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'custom')
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- ---------------------------------------------------------------- system-roles
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'role-create', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-roles' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'create')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'role-edit', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-roles' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'edit')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- 授权页面与按钮由 RoleManagementView 的 extraActions 提供，显式标 custom，
-- 不再让它被名字里的 assign/role 带到某个并不存在的内置动作上
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'role-assign-menus', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-roles' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'custom')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-roles' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'toggle-status')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- -------------------------------------------------------------- system-configs
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'config-create', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-configs' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'create')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'config-edit', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-configs' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'edit')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- config-delete 在教培库里已被 V146 换成工具栏批量删除，底座基线仍保留这一行；
-- 存在才补，不存在时 @idx 为 NULL 直接跳过
SET @idx = (SELECT SUBSTRING_INDEX(SUBSTRING_INDEX(JSON_UNQUOTE(JSON_SEARCH(
        `actions_json`, 'one', 'config-delete', NULL, '$[*].action')), '[', -1), ']', 1)
    FROM `sys_list_config` WHERE `resource_code` = 'system-configs' AND `deleted` = 0 LIMIT 1);
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, CONCAT('$[', @idx, '].actionType'), 'delete')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0 AND @idx IS NOT NULL
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, CONCAT('$[', @idx, '].actionType'))), '') = '';

-- --------------------------------------------------- 已下线的两个旧枚举值
-- reset-password / assign-roles 已从枚举里移除：它们本来就没有内置实现，等价于 custom。
-- 存量里若有人手工选过这两个值，这里改回 custom，否则后端保存校验会直接拒绝。
UPDATE `sys_list_config`
SET `actions_json` = REPLACE(REPLACE(REPLACE(REPLACE(`actions_json`,
        '"actionType": "assign-roles"', '"actionType": "custom"'),
        '"actionType":"assign-roles"', '"actionType":"custom"'),
        '"actionType": "reset-password"', '"actionType": "custom"'),
        '"actionType":"reset-password"', '"actionType":"custom"')
WHERE `deleted` = 0
  AND (`actions_json` LIKE '%"assign-roles"%' OR `actions_json` LIKE '%"reset-password"%');
