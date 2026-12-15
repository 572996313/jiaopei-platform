-- ============================================================================
-- V188：用户管理/小程序账号的状态引用切到 user_status（教培侧）
--
-- 范围只动「用户域」两张列表配置与两张弹窗表单：
--   system-users / system-users-miniapp 的 columns_json、query_json；
--   system-users:dialog / system-users-miniapp:dialog 的 config_json。
-- 角色、菜单、列表配置、数据源、字典自身继续使用 common_status（现在只有启用/停用）。
--
-- 写法说明：
--   1) 不用整段覆盖 JSON——现场可能已经改过列宽/字段，按 JSON_SEARCH 找到的位置只替换
--      dictType / type / optionsLoader 三处；
--   2) 每一步都有「当前值仍是 common_status / optionsLoader=status」的守卫，整脚本重放幂等；
--   3) 表单只处理标准种子形态（optionsLoader=status）；如果现场已改成 dict-select，
--      这里会跳过，交给现场既有配置继续工作；
--   4) sys_list_config.form_json 是旧版表单回退数据，dialog_json.formKey 存在时不参与渲染，
--      本次不改；引用索引也会在存在 formKey 时忽略它。
--
-- 归属：sys_list_config / sys_form_config 都是底座表，本文件须与核心侧
--       cornerstone-core/src/main/resources/cornerstone/migration/V171__switch_user_configs_to_user_status.sql
--       的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数（JSON_SEARCH/JSON_REPLACE/JSON_SET/JSON_REMOVE），
--   无 CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE；SET 用户变量与 UPDATE 分句执行。
--   半实施失败处理：从失败语句起重跑即可，守卫会让已改过的位置保持不动。
-- ============================================================================

-- 1) system-users：状态列与状态筛选
SET @user_col_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'common_status', NULL, '$[*].dictType'))
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1
);
UPDATE `sys_list_config`
SET `columns_json` = JSON_REPLACE(`columns_json`, @user_col_path, 'user_status')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND @user_col_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`columns_json`, @user_col_path)) = 'common_status';

SET @user_query_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'common_status', NULL, '$[*].dictType'))
    FROM `sys_list_config` WHERE `resource_code` = 'system-users' AND `deleted` = 0 LIMIT 1
);
UPDATE `sys_list_config`
SET `query_json` = JSON_REPLACE(`query_json`, @user_query_path, 'user_status')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND @user_query_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`query_json`, @user_query_path)) = 'common_status';

-- 2) system-users-miniapp：状态列与状态筛选
SET @miniapp_col_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'common_status', NULL, '$[*].dictType'))
    FROM `sys_list_config` WHERE `resource_code` = 'system-users-miniapp' AND `deleted` = 0 LIMIT 1
);
UPDATE `sys_list_config`
SET `columns_json` = JSON_REPLACE(`columns_json`, @miniapp_col_path, 'user_status')
WHERE `resource_code` = 'system-users-miniapp' AND `deleted` = 0
  AND @miniapp_col_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`columns_json`, @miniapp_col_path)) = 'common_status';

SET @miniapp_query_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'common_status', NULL, '$[*].dictType'))
    FROM `sys_list_config` WHERE `resource_code` = 'system-users-miniapp' AND `deleted` = 0 LIMIT 1
);
UPDATE `sys_list_config`
SET `query_json` = JSON_REPLACE(`query_json`, @miniapp_query_path, 'user_status')
WHERE `resource_code` = 'system-users-miniapp' AND `deleted` = 0
  AND @miniapp_query_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`query_json`, @miniapp_query_path)) = 'common_status';

-- 3) system-users:dialog：状态字段 select/optionsLoader=status → dict-select/user_status
SET @user_field_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'status', NULL, '$.fields[*].field'))
    FROM `sys_form_config` WHERE `form_key` = 'system-users:dialog' AND `deleted` = 0 LIMIT 1
);
SET @user_obj_path = LEFT(@user_field_path, CHAR_LENGTH(@user_field_path) - 6);
UPDATE `sys_form_config`
SET `config_json` = JSON_REMOVE(
        JSON_SET(`config_json`,
                 CONCAT(@user_obj_path, '.type'), 'dict-select',
                 CONCAT(@user_obj_path, '.dictType'), 'user_status'),
        CONCAT(@user_obj_path, '.optionsLoader'))
WHERE `form_key` = 'system-users:dialog' AND `deleted` = 0
  AND @user_field_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`config_json`, CONCAT(@user_obj_path, '.optionsLoader'))) = 'status';

-- 4) system-users-miniapp:dialog：同上
SET @miniapp_field_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'status', NULL, '$.fields[*].field'))
    FROM `sys_form_config` WHERE `form_key` = 'system-users-miniapp:dialog' AND `deleted` = 0 LIMIT 1
);
SET @miniapp_obj_path = LEFT(@miniapp_field_path, CHAR_LENGTH(@miniapp_field_path) - 6);
UPDATE `sys_form_config`
SET `config_json` = JSON_REMOVE(
        JSON_SET(`config_json`,
                 CONCAT(@miniapp_obj_path, '.type'), 'dict-select',
                 CONCAT(@miniapp_obj_path, '.dictType'), 'user_status'),
        CONCAT(@miniapp_obj_path, '.optionsLoader'))
WHERE `form_key` = 'system-users-miniapp:dialog' AND `deleted` = 0
  AND @miniapp_field_path IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(`config_json`, CONCAT(@miniapp_obj_path, '.optionsLoader'))) = 'status';
