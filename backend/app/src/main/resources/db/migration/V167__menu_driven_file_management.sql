-- ============================================================================
-- V167：文件管理改为「菜单驱动」并启用内置删除动作
--
-- 背景：文件管理页已使用通用配置化列表（resource_code=system-files），
--       但仍保留专用 FileManagementView.vue 与静态路由。本脚本把菜单节点
--       切到前端注册表里的「通用配置化列表页」，与系统参数/操作日志一致；
--       同时把 file-delete 从 custom 改为内置 delete，删除统一走引擎的
--       确认/批量/刷新样板（宿主只提供 deleteApi 与禁删规则）。
--
-- 口径：
--   1) component = configurable-list；props_json 指向 sys_list_config；
--   2) 与前端 platform-routes.ts 移除 /system/files 静态路由、
--      删除 FileManagementView.vue 同一版本发布；
--   3) 双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/
--      V156__menu_driven_file_management.sql
--
-- 兼容自查：纯 DML；UPDATE 按 menu_code / resource_code 幂等，
--          JSON_SEARCH 未命中时自动 no-op，整脚本重放结果一致；
--          未使用 DDL / CTE / 窗口函数 / IF() / PREPARE。
-- ============================================================================

UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"system-files"}'
WHERE `menu_code` = 'system_file'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

-- file-delete: custom → delete（宿主不再注册同名 extraActions，改由引擎内置处理）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.actionType'), 'delete')
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;
