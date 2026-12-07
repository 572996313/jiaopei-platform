-- ============================================================================
-- V161：列表配置支持 crud_json（通用 CRUD 接口与 payload 策略）
--
-- 背景：系统参数页的 API 调用、payload 字段裁剪/trim/空串转 null、内置行禁删
--       原先写在 views/resourcePageDefinitions.ts。本次把「配置装得下」的部分下沉：
--       - crud_json 描述 REST 接口与 payload 策略；
--       - actions_json 增加 skipWhen/skippedLabel 声明式行规则；
--       - form_json 的 status 改为 dict-select，去掉宿主 statusOptions 注入。
-- 兼容自查：MySQL 8.0；ALTER TABLE 新增列（Flyway 单次执行）；DML 只用
--          JSON_SET/JSON_REMOVE/JSON_SEARCH/JSON_EXTRACT/COALESCE/NULLIF，
--          均为 8.0 可用；无 CTE/窗口函数/IF()/PREPARE。
--          UPDATE 均按 resource_code 限定，crud_json 只在空值时写入，可重复执行。
-- 双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/V150__add_list_config_crud_json.sql
-- ============================================================================

ALTER TABLE `sys_list_config`
    ADD COLUMN `crud_json` TEXT NULL COMMENT '通用 CRUD 配置 JSON(api/payload),为空时由宿主代码接管' AFTER `dialog_json`;

-- 系统参数：REST 接口 + payload 字段策略
UPDATE `sys_list_config`
SET `crud_json` = '{
  "api": {
    "mode": "rest",
    "base": "/system/config",
    "idField": "id",
    "batchDelete": { "path": "/batch-delete", "idsField": "ids" }
  },
  "payload": {
    "create": {
      "fields": ["configKey", "configValue", "valueType", "configGroup", "displayName", "description", "defaultValue", "isSystem", "sortOrder", "status"],
      "trim": ["configKey", "configGroup", "displayName"],
      "emptyToNull": ["description", "defaultValue"]
    },
    "update": {
      "fields": ["configValue", "displayName", "description", "sortOrder", "status"],
      "trim": ["displayName"],
      "emptyToNull": ["description"]
    }
  }
}'
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND (`crud_json` IS NULL OR `crud_json` = '');

-- 系统参数：批量删除声明「系统内置参数跳过」，替代宿主 actionExtras.batchDelete
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(
        `actions_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'system-config-batch-delete', NULL, '$[*].action')), '.action', '.skipWhen'),
        JSON_EXTRACT('{"field":"isSystem","op":"eq","value":true}', '$'),
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'system-config-batch-delete', NULL, '$[*].action')), '.action', '.skippedLabel'),
        '系统内置参数')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'system-config-batch-delete', NULL, '$[*].action') IS NOT NULL;

-- 系统参数：状态下拉改为字典控件，表单自动预加载 common_status
-- 注意：JSON_SEARCH 返回的路径形如 $.fields[7].field，不能直接 REPLACE('.field', ...)——
--       会把 .fields 一起替换成 .types。这里先截掉末尾的 .field，再拼目标键。
UPDATE `sys_list_config` c
JOIN (
    SELECT `id`,
           JSON_UNQUOTE(JSON_SEARCH(`form_json`, 'one', 'status', NULL, '$.fields[*].field')) AS `path`
    FROM `sys_list_config`
    WHERE `resource_code` = 'system-configs' AND `deleted` = 0
) t ON t.`id` = c.`id`
SET c.`form_json` = JSON_SET(
        JSON_REMOVE(
            c.`form_json`,
            CONCAT(LEFT(t.`path`, CHAR_LENGTH(t.`path`) - CHAR_LENGTH('.field')), '.optionsLoader')),
        CONCAT(LEFT(t.`path`, CHAR_LENGTH(t.`path`) - CHAR_LENGTH('.field')), '.type'),
        'dict-select',
        CONCAT(LEFT(t.`path`, CHAR_LENGTH(t.`path`) - CHAR_LENGTH('.field')), '.dictType'),
        'common_status')
WHERE t.`path` IS NOT NULL;
