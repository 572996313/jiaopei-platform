-- ============================================================================
-- V244：组织架构编辑弹窗补「组织简称」并接入详情回填
--
-- 背景：
--   1) InstitutionUpdateRequest 可写字段含 shortName，但组织表单与提交字段策略
--      都没有它，保存时会把库里的 short_name 覆盖成 null——本次把 shortName 加进
--      表单字段与 submit.payload（create/update 的 fields/trim/emptyToNull）；
--   2) 给 system-organizations 的 crud_json.api.detail 配上详情接口
--      GET /organizations/institutions/{id}（InstitutionController 新增），
--      编辑弹窗打开前先查详情再合并回填，作为「列表行缺字段时走详情」的样板配置。
--
-- 落库内容：
--   1) sys_form_config 101032（system-organizations:dialog）在「组织名称」后插入
--      shortName 字段，并把 submit.payload 的 create/update 字段策略补上 shortName；
--   2) sys_list_config 1021（system-organizations）crud_json.api.detail.path = /{id}。
--
-- 归属：组织是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V209__organization_short_name_and_detail.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数（JSON_ARRAY_INSERT / JSON_ARRAY_APPEND /
--   JSON_SET / JSON_EXTRACT / JSON_SEARCH / JSON_CONTAINS / JSON_OBJECT / JSON_QUOTE），
--   无 CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE；字段插入用 JSON_SEARCH 守卫 +
--   下标前字段名核对，payload 数组用 JSON_CONTAINS 守卫只追加一次，整脚本可重复执行。
--   注：种子表 UPDATE 在 demo 阶段由 migration-lint 规则二暂停放行（升级迁移控制未落地）。
-- ============================================================================

-- 1) 表单字段：仅在「组织名称」紧跟其后插入一次「组织简称」
UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_INSERT(
        `config_json`, '$.fields[2]',
        JSON_OBJECT('field', 'shortName', 'label', '组织简称', 'type', 'input',
                    'maxlength', 64, 'placeholder', '选填，展示用的简称'))
WHERE `form_key` = 'system-organizations:dialog'
  AND `deleted` = 0
  AND JSON_UNQUOTE(JSON_EXTRACT(`config_json`, '$.fields[1].field')) = 'orgName'
  AND JSON_SEARCH(`config_json`, 'one', 'shortName', NULL, '$.fields[*].field') IS NULL;

-- 2) 提交字段策略：create/update 的 fields / trim / emptyToNull 各补一次 shortName
UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.create.fields', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.create.fields') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.create.fields'), JSON_QUOTE('shortName'));

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.create.trim', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.create.trim') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.create.trim'), JSON_QUOTE('shortName'));

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.create.emptyToNull', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.create.emptyToNull') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.create.emptyToNull'), JSON_QUOTE('shortName'));

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.update.fields', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.update.fields') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.update.fields'), JSON_QUOTE('shortName'));

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.update.trim', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.update.trim') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.update.trim'), JSON_QUOTE('shortName'));

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_APPEND(`config_json`, '$.submit.payload.update.emptyToNull', 'shortName')
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload.update.emptyToNull') IS NOT NULL
  AND NOT JSON_CONTAINS(JSON_EXTRACT(`config_json`, '$.submit.payload.update.emptyToNull'), JSON_QUOTE('shortName'));

-- 3) 列表配置：编辑前先查详情（GET /organizations/institutions/{id}）
UPDATE `sys_list_config`
SET `crud_json` = JSON_SET(`crud_json`, '$.api.detail', JSON_OBJECT('path', '/{id}'))
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_EXTRACT(`crud_json`, '$.api') IS NOT NULL;
