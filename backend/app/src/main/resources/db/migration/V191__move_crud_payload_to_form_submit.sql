-- ============================================================================
-- V191：把新增/编辑的提交字段策略从列表配置迁到 dialog 表单
--
-- 背景：提交字段属于「这张表单怎么提交」，改由
--       sys_form_config.config_json.submit.payload 维护；列表配置的高级区
--       不再可视化维护 payload。本次只迁已有 dialog 表单引用的组织架构与
--       部门管理两页；系统参数页仍使用旧 form_json，没有表单可承接，
--       保留 crud_json.payload 作为运行时兼容兜底。
--
-- 落库内容：
--   1) 表单 101032（system-organizations:dialog）补 submit.payload；
--   2) 表单 101033（system-departments:dialog）补 submit.payload；
--   3) 列表配置 1021 / 1022 的 crud_json 删除 payload（api 保留）。
--
-- 归属：组织/部门是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V174__move_crud_payload_to_form_submit.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；JSON_SET / JSON_EXTRACT / JSON_REMOVE / JSON_MERGE_PATCH /
--   COALESCE 均为 MySQL 8.0 可用；无 CTE / 窗口函数 / IF() / PREPARE / JSON_TABLE。写入前判断
--   submit.payload 是否已存在、列表里 payload 是否还存在，可重复执行。
-- ============================================================================

-- MySQL 的 JSON_SET 不会自动创建不存在的中间层级（submit 不存在时
-- $.submit.payload 会静默不生效），所以先合并 $.submit 再写入 payload。
UPDATE `sys_form_config`
SET `config_json` = JSON_SET(
        `config_json`,
        '$.submit',
        JSON_MERGE_PATCH(
            COALESCE(JSON_EXTRACT(`config_json`, '$.submit'), JSON_OBJECT()),
            JSON_EXTRACT(
                '{"payload": {
                   "create": {
                     "fields": ["orgCode", "orgName", "parentId", "orgType", "sortNo", "status", "contactName", "contactPhone", "address", "remark"],
                     "trim": ["orgCode", "orgName", "contactName", "contactPhone", "address", "remark"],
                     "emptyToNull": ["orgCode", "parentId", "contactName", "contactPhone", "address", "remark"]
                   },
                   "update": {
                     "fields": ["orgName", "parentId", "orgType", "sortNo", "status", "contactName", "contactPhone", "address", "remark"],
                     "trim": ["orgName", "contactName", "contactPhone", "address", "remark"],
                     "emptyToNull": ["parentId", "contactName", "contactPhone", "address", "remark"]
                   }
                 }}',
                '$'
            )
        )
    )
WHERE `form_key` = 'system-organizations:dialog'
  AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload') IS NULL;

UPDATE `sys_form_config`
SET `config_json` = JSON_SET(
        `config_json`,
        '$.submit',
        JSON_MERGE_PATCH(
            COALESCE(JSON_EXTRACT(`config_json`, '$.submit'), JSON_OBJECT()),
            JSON_EXTRACT(
                '{"payload": {
                   "create": {
                     "fields": ["institutionId", "parentId", "deptCode", "deptName", "leaderUserId", "sortNo", "status", "remark"],
                     "trim": ["deptCode", "deptName", "remark"],
                     "emptyToNull": ["parentId", "leaderUserId", "remark"]
                   },
                   "update": {
                     "fields": ["institutionId", "deptName", "parentId", "leaderUserId", "sortNo", "status", "remark"],
                     "trim": ["deptName", "remark"],
                     "emptyToNull": ["institutionId", "parentId", "leaderUserId", "remark"]
                   }
                 }}',
                '$'
            )
        )
    )
WHERE `form_key` = 'system-departments:dialog'
  AND `deleted` = 0
  AND JSON_EXTRACT(`config_json`, '$.submit.payload') IS NULL;

UPDATE `sys_list_config`
SET `crud_json` = JSON_REMOVE(`crud_json`, '$.payload')
WHERE `resource_code` IN ('system-organizations', 'system-departments')
  AND `deleted` = 0
  AND `crud_json` IS NOT NULL
  AND JSON_EXTRACT(`crud_json`, '$.payload') IS NOT NULL;

-- 系统参数（system-configs）继续保留 crud_json.payload：
-- 它的弹窗字段仍来自 form_json，没有 sys_form_config 行可承接；
-- 运行时在表单未接管时会读取该旧策略。