-- ============================================================================
-- V162：列表配置的新增/编辑弹窗字段统一到 sys_form_config（引用式）
--
-- 背景：sys_list_config.form_json 原先承载「新增/编辑弹窗的字段与布局」，与
--       sys_form_config 的通用表单能力重复。本次把字段搬进 sys_form_config，
--       列表配置只通过 dialog_json.formKey 引用这张表单；提交仍由列表配置的
--       crud_json 与宿主 crud 负责，内置弹窗行为不变。
--
-- 口径：
--   1) form_key = <resource_code>:dialog，mode=dialog，container=dialog；
--      config_json 原样复制 form_json（含 fields/labelWidth/labelPosition/gridColumns）；
--   2) 列表配置写 dialog_json.formKey；
--   3) 本版保留 form_json，作为旧前端与未迁移配置的兜底；下一版验证后再清空。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--           UPDATE 按 JSON_SET 覆盖同一键，整脚本重放结果一致。
--           id 取 100000 + 列表配置 id，避开既有种子 2001 与运行时雪花 id。
-- 双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/V151__move_list_config_form_to_form_config.sql
-- ============================================================================

-- 1) 把仍有 form_json 的列表配置复制成 mode=dialog 的表单记录
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`,
     `mode`, `container`, `config_json`, `submit_permission`,
     `status`, `sort_no`, `version`, `remark`, `deleted`)
SELECT 100000 + lc.`id`,
       CONCAT(lc.`resource_code`, ':dialog'),
       LEFT(CONCAT(COALESCE(lc.`resource_name`, lc.`resource_code`), '新增/编辑'), 80),
       '列表弹窗',
       lc.`resource_code`,
       'dialog',
       'dialog',
       lc.`form_json`,
       NULL,
       'active',
       0,
       0,
       '由列表配置 form_json 迁移，字段统一在「表单配置」维护',
       0
FROM `sys_list_config` lc
WHERE lc.`deleted` = 0
  AND lc.`form_json` IS NOT NULL
  AND lc.`form_json` <> ''
  AND JSON_VALID(lc.`form_json`);

-- 2) 列表配置的 dialog_json 写入 formKey
--    dialog_json 非法时跳过，保留 form_json 兜底，等人工修正后再迁移。
UPDATE `sys_list_config`
SET `dialog_json` = JSON_SET(
        COALESCE(NULLIF(`dialog_json`, ''), '{}'),
        '$.formKey', CONCAT(`resource_code`, ':dialog'))
WHERE `deleted` = 0
  AND `form_json` IS NOT NULL
  AND `form_json` <> ''
  AND JSON_VALID(`form_json`)
  AND (`dialog_json` IS NULL OR `dialog_json` = '' OR JSON_VALID(`dialog_json`));

-- 迁移后手工自查（不随 Flyway 执行）：
--   仍有 form_json 但 dialog_json 没有 formKey 的列表配置，需要人工修正 dialog_json 后重跑本脚本：
-- SELECT `id`, `resource_code`, `dialog_json`
-- FROM `sys_list_config`
-- WHERE `deleted` = 0 AND `form_json` IS NOT NULL AND `form_json` <> ''
--   AND JSON_VALID(`form_json`)
--   AND (`dialog_json` IS NULL OR `dialog_json` = ''
--        OR (JSON_VALID(`dialog_json`)
--            AND JSON_UNQUOTE(JSON_EXTRACT(`dialog_json`, '$.formKey')) IS NULL));
