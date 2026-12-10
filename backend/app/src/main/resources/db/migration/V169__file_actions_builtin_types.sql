-- ============================================================================
-- V169：文件管理的下载/清理收敛为内置 actionType，宿主扩展表归零
--
-- 背景：V168 已把行主键、展示字段、勾选规则、删除接口下沉到 sys_list_config，
--       但「下载」和「清理孤儿文件」仍依赖 resourcePageDefinitions.ts 的
--       extraActions 处理器。本脚本把它们改成引擎内置动作：
--   - file-download → actionType=download：
--       submit={api:/system/files/{id}/content,method:GET}；
--       引擎按行取 fileId 拼路径，走 Blob 另存为，文件名取 displayField（fileName）。
--   - file-cleanup → actionType=request：
--       submit={api:/system/files/cleanup-orphans,method:POST}；
--       确认标题/正文、成功提示（{result}=响应 data，即清理条数）全部进配置。
--
-- 口径：纯 DML；UPDATE 按 resource_code 幂等，JSON_SEARCH 未命中时自动 no-op，
--       整脚本重放结果一致；未使用 DDL / CTE / 窗口函数 / IF() / PREPARE。
--       双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/
--       V158__file_actions_builtin_types.sql
-- ============================================================================

-- 下载：内置 download 动作 + 动作级提交接口
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-download', NULL, '$[*].action')),
              '.action', '.actionType'), 'download',
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-download', NULL, '$[*].action')),
              '.action', '.submit'), JSON_OBJECT('api', '/system/files/{id}/content', 'method', 'GET'))
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-download', NULL, '$[*].action') IS NOT NULL;

-- 清理孤儿文件：内置 request 动作 + 接口、确认文案、成功提示
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action')),
              '.action', '.actionType'), 'request',
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action')),
              '.action', '.submit'), JSON_OBJECT('api', '/system/files/cleanup-orphans', 'method', 'POST'),
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action')),
              '.action', '.confirmTitle'), '清理孤儿文件',
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action')),
              '.action', '.confirmMessage'), '将删除所有未绑定业务、且超过保留时长的文件，删除后不可恢复。',
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action')),
              '.action', '.successMessage'), '本次清理 {result} 个文件')
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-cleanup', NULL, '$[*].action') IS NOT NULL;
