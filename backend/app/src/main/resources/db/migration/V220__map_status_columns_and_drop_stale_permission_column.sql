-- ============================================================================
-- V220：列表渲染器收尾——纯值映射列改用 type=map，清理失效的权限列
--
-- 背景：V174/V219 之后仍剩几个「值→中文」型渲染器，通用列类型本就能表达：
--   1) 节次列表「星期」：timeSlotWeekday 只是 1..7 → 周一..周日，
--      改 type=map + valueMap（与 V184 排课列表 lessonWeekday 同一写法）；
--   2) 公告列表「状态」：announcementStatus 是 draft/published/recalled →
--      草稿/已发布/已撤回，改 type=map + valueMap + tagTypeMap（保留三色标签）；
--   3) 操作日志列表「状态」：operLogSuccess 是 boolean → 成功/失败 绿/红标签，
--      改 type=map + valueMap + tagTypeMap；详情表单同字段同步改 map；
--   4) 角色列表「权限」列：permissionCodes 挂的 renderer=permissionTags 已不存在，
--      且 sys_role.permission_codes 已随 V218 退役删列，这列只会显示 "-"，整列移除。
--   对应渲染器已从前端注册表删除（timeSlotWeekday/announcementStatus 在业务模块，
--   operLogSuccess 在底座 renderers.ts）。
--
-- 归属：1)2) 是教培业务列表配置，只在 app 轨；3)4) 是底座持有的行，
--       core 侧 V189 有镜像，两份正文须一字不差（cornerstone/migration/V189__...）。
--
-- 做法：列表列与详情表单都用 JSON_SEARCH 按 renderer 值定位后 JSON_SET/JSON_REMOVE，
--       不依赖列宽/列序/缩进格式（现场改过配置也能命中）；WHERE 守卫「仍存在该
--       renderer 引用」，重放幂等（第二次命中 0 行）。不改已发种子脚本。
--       详情表单 config_json 是 mediumtext，需 CAST(... AS JSON) 再操作，结果以
--       JSON_UNQUOTE 写回并 version+1。
--
-- 兜底：若现场把列/字段删改到 JSON_SEARCH 定位不到，脚本不命中；此时状态/星期
--       显示后端原始值（active/draft/1），可在列表配置里手工改 type=map 并补 valueMap。
--
-- 生产兼容自查：纯 DML；JSON_SEARCH/JSON_SET/JSON_REMOVE/JSON_OBJECT/JSON_VALID
--   均为 MySQL 5.7+/8.x 标准函数（V188/V219 已有 JSON_SEARCH 先例）；
--   无 CTE/窗口函数/IF()/PREPARE；半实施失败时按段重跑即可（均幂等）。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1) 节次列表「星期」：timeSlotWeekday → type=map
-- ----------------------------------------------------------------------------
UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotWeekday', NULL, '$[*].renderer')), '.renderer', '.type'),
        'map',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotWeekday', NULL, '$[*].renderer')), '.renderer', '.valueMap'),
        JSON_OBJECT('1', '周一', '2', '周二', '3', '周三', '4', '周四', '5', '周五', '6', '周六', '7', '周日')
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'timeSlotWeekday', NULL, '$[*].renderer'))
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'timeSlotWeekday', NULL, '$[*].renderer') IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 2) 公告列表「状态」：announcementStatus → type=map（保留草稿/已发布/已撤回三色）
-- ----------------------------------------------------------------------------
UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      JSON_SET(
        `columns_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'announcementStatus', NULL, '$[*].renderer')), '.renderer', '.type'),
        'map',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'announcementStatus', NULL, '$[*].renderer')), '.renderer', '.valueMap'),
        JSON_OBJECT('draft', '草稿', 'published', '已发布', 'recalled', '已撤回'),
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'announcementStatus', NULL, '$[*].renderer')), '.renderer', '.tagTypeMap'),
        JSON_OBJECT('draft', 'info', 'published', 'success', 'recalled', 'warning')
      ),
      JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'announcementStatus', NULL, '$[*].renderer'))
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'announcementStatus', NULL, '$[*].renderer') IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 3) 操作日志列表「状态」：operLogSuccess → type=map（与 core V189 一字不差）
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
-- 4) 操作日志详情表单「状态」：renderer=operLogSuccess → type=map（与 core V189 一字不差）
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
-- 5) 角色列表移除失效的「权限」列：permissionTags 渲染器已不存在（与 core V189 一字不差）
-- ----------------------------------------------------------------------------
UPDATE `sys_list_config`
SET `columns_json` = JSON_REMOVE(
      `columns_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'permissionTags', NULL, '$[*].renderer')), '.renderer', '')
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'permissionTags', NULL, '$[*].renderer') IS NOT NULL;
