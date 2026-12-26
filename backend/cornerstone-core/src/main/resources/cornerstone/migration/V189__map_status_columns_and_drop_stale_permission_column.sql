-- ============================================================================
-- V189：列表渲染器收尾（底座侧）——操作日志状态列改用 type=map，清理失效的权限列
--
-- 背景：V163 之后底座仍剩一个「值→中文」型渲染器 operLogSuccess（boolean →
--       成功/失败 绿/红标签），通用列类型本就能表达：
--   1) 操作日志列表「状态」：operLogSuccess → type=map + valueMap + tagTypeMap；
--   2) 操作日志详情表单「状态」：renderer=operLogSuccess → type=map（详情字段已支持
--      map 的 valueMap/tagTypeMap）；
--   3) 角色列表「权限」列：permissionCodes 挂的 renderer=permissionTags 已不存在，
--      且 sys_role.permission_codes 已随 V188 退役删列，这列只会显示 "-"，整列移除。
--   对应渲染器已从底座 renderers.ts 删除。
--
-- 归属：操作日志/角色是底座持有的行，教培侧 app V220 有镜像
--       （db/migration/V220__map_status_columns_and_drop_stale_permission_column.sql），
--       两份正文须一字不差；教培侧另有业务列表配置的同类改动只在 app 轨。
--
-- 做法：列表列与详情表单都用 JSON_SEARCH 按 renderer 值定位后 JSON_SET/JSON_REMOVE，
--       不依赖列宽/列序/缩进格式（现场改过配置也能命中）；WHERE 守卫「仍存在该
--       renderer 引用」，重放幂等（第二次命中 0 行）。不改已发种子脚本。
--       详情表单 config_json 是 mediumtext，需 CAST(... AS JSON) 再操作，结果以
--       JSON_UNQUOTE 写回并 version+1。
--
-- 兜底：若现场把列/字段删改到 JSON_SEARCH 定位不到，脚本不命中；此时状态显示后端
--       原始值（true/false），可在列表配置里手工改 type=map 并补 valueMap。
--
-- 生产兼容自查：纯 DML；JSON_SEARCH/JSON_SET/JSON_REMOVE/JSON_OBJECT/JSON_VALID
--   均为 MySQL 5.7+/8.x 标准函数（V188 已有 JSON_SEARCH 先例）；
--   无 CTE/窗口函数/IF()/PREPARE；半实施失败时按段重跑即可（均幂等）。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1) 操作日志列表「状态」：operLogSuccess → type=map（与 app V220 一字不差）
-- ----------------------------------------------------------------------------
UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'operLogSuccess', NULL, '$[*].renderer')), '.renderer', '.type'),
        'map',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'operLogSuccess', NULL, '$[*].renderer')), '.renderer', '.valueMap'),
        JSON_OBJECT('true', '成功', 'false', '失败'),
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'operLogSuccess', NULL, '$[*].renderer')), '.renderer', '.tagTypeMap'),
        JSON_OBJECT('true', 'success', 'false', 'danger')
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'operLogSuccess', NULL, '$[*].renderer'))
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'operLogSuccess', NULL, '$[*].renderer') IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 2) 操作日志详情表单「状态」：renderer=operLogSuccess → type=map（与 app V220 一字不差）
-- ----------------------------------------------------------------------------
UPDATE `sys_form_config`
SET `config_json` = JSON_UNQUOTE(
      JSON_REMOVE(
        JSON_SET(
          CAST(`config_json` AS JSON),
          REPLACE(JSON_UNQUOTE(JSON_SEARCH(CAST(`config_json` AS JSON), 'one', 'operLogSuccess', NULL, '$.fields[*].renderer')), '.renderer', '.type'),
          'map',
          REPLACE(JSON_UNQUOTE(JSON_SEARCH(CAST(`config_json` AS JSON), 'one', 'operLogSuccess', NULL, '$.fields[*].renderer')), '.renderer', '.valueMap'),
          JSON_OBJECT('true', '成功', 'false', '失败'),
          REPLACE(JSON_UNQUOTE(JSON_SEARCH(CAST(`config_json` AS JSON), 'one', 'operLogSuccess', NULL, '$.fields[*].renderer')), '.renderer', '.tagTypeMap'),
          JSON_OBJECT('true', 'success', 'false', 'danger')
        ),
        JSON_UNQUOTE(JSON_SEARCH(CAST(`config_json` AS JSON), 'one', 'operLogSuccess', NULL, '$.fields[*].renderer'))
      )
    ),
    `version` = `version` + 1
WHERE `id` = 2001
  AND `form_key` = 'system-operlogs:detail'
  AND `deleted` = 0
  AND (CASE WHEN JSON_VALID(`config_json`) THEN
        JSON_SEARCH(CAST(`config_json` AS JSON), 'one', 'operLogSuccess', NULL, '$.fields[*].renderer')
      END) IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 3) 角色列表移除失效的「权限」列：permissionTags 渲染器已不存在（与 app V220 一字不差）
-- ----------------------------------------------------------------------------
UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      `columns_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'permissionTags', NULL, '$[*].renderer')), '.renderer', '')
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'permissionTags', NULL, '$[*].renderer') IS NOT NULL;
