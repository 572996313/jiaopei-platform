-- ============================================================================
-- V168：文件管理的业务差异全部下沉到 sys_list_config
--
-- 背景：V167 已把文件管理改为菜单驱动，但行主键、展示字段、勾选规则、
--       删除接口与确认文案仍写在 resourcePageDefinitions.ts。本脚本把这些
--       「配置能表达」的部分写进 JSON，宿主只保留下载/清理孤儿文件两个
--       必须用函数的动作。
--
-- 写入内容（resource_code=system-files）：
--   1) resource_name = '文件'（确认框/toast 用「文件」，页面标题仍取菜单名）；
--   2) page_json.rowKey = fileId、displayField = fileName；
--   3) page_json.selectableWhen = {field:bizId,op:empty}
--      → 已绑定业务数据的行不渲染勾选框；
--   4) file-delete：
--      - confirmTitle = 删除文件；
--      - disabledWhen = {field:bizId,op:notEmpty}（批量通道的兜底过滤）；
--      - skippedLabel = 已绑定业务数据；
--      - submit = {api:/system/files/{id},method:DELETE}。
--
-- 口径：纯 DML；UPDATE 按 resource_code 幂等，JSON_SEARCH 未命中时自动 no-op，
--       整脚本重放结果一致；未使用 DDL / CTE / 窗口函数 / IF() / PREPARE。
--       双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/
--       V157__file_management_config_driven.sql
-- ============================================================================

UPDATE `sys_list_config`
SET `resource_name` = '文件'
WHERE `resource_code` = 'system-files' AND `deleted` = 0;

-- 页面壳：主键、展示字段、勾选规则；selectable 一并确保为 true
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
      COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
      '$.selectable', true,
      '$.rowKey', 'fileId',
      '$.displayField', 'fileName',
      '$.selectableWhen', JSON_OBJECT('field', 'bizId', 'op', 'empty')
    )
WHERE `resource_code` = 'system-files' AND `deleted` = 0;

-- 删除动作：确认框标题
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.confirmTitle'), '删除文件')
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;

-- 删除动作：批量通道的禁删规则与跳过原因
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.disabledWhen'), JSON_OBJECT('field', 'bizId', 'op', 'notEmpty'))
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.skippedLabel'), '已绑定业务数据')
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;

-- 删除动作：动作级提交接口（不再依赖宿主 deleteApi）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.submit'), JSON_OBJECT('api', '/system/files/{id}', 'method', 'DELETE'))
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;
