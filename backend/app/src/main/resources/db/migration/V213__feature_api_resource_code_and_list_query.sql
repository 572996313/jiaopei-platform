-- ============================================================================
-- V213：页面功能接口绑定增加列表资源维度 + 列表配置增加通用查询元数据
--
-- 背景：通用列表查询接口（/api/system/lists/{resourceCode}/page|list）所有资源共用
--       同一对 handler_key，原有 sys_feature_api 只按 handler_key 绑定，无法区分资源。
--       在 sys_feature_api 增加 resource_code：
--         1) 普通接口保持 resource_code = ''，唯一键与行为不变；
--         2) 通用列表接口的绑定行填写 sys_list_config.resource_code，一个资源可绑定多个功能。
--       sys_list_config 增加 query_table / data_scope_resource_key / query_meta_json，
--       让简单单表列表的查询表、数据范围资源、固定过滤、默认排序、前置校验都落到配置里。
--
-- 归属：sys_feature_api / sys_list_config 是底座表，本脚本只做结构变更，不种业务资源；
--       业务资源的查询元数据与绑定迁移在 app 侧后续迁移脚本中处理。
--
-- 兼容自查：普通 DDL，无 CTE / 窗口函数 / IF() / MariaDB 方言；字符列显式
--   COLLATE=utf8mb4_unicode_ci，列带中文 COMMENT；唯一键先删后建，避免同语句改键歧义；
--   半实施失败时按脚本尾部注释手工续跑。
-- ============================================================================

ALTER TABLE `sys_feature_api`
    ADD COLUMN `resource_code` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT ''
        COMMENT '列表资源编码(sys_list_config.resource_code)；普通接口为空串' AFTER `handler_key`;

ALTER TABLE `sys_feature_api`
    DROP INDEX `uk_sys_feature_api`;

ALTER TABLE `sys_feature_api`
    ADD UNIQUE KEY `uk_sys_feature_api` (`feature_id`, `handler_key`, `resource_code`, `deleted`);

ALTER TABLE `sys_feature_api`
    ADD KEY `idx_sys_feature_api_resource` (`handler_key`, `resource_code`);

ALTER TABLE `sys_list_config`
    ADD COLUMN `query_table` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL
        COMMENT '通用查询物理表名；为空表示不走通用查询' AFTER `endpoint`;

ALTER TABLE `sys_list_config`
    ADD COLUMN `data_scope_resource_key` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL
        COMMENT '数据范围资源键；为空表示不做数据范围收窄' AFTER `query_table`;

ALTER TABLE `sys_list_config`
    ADD COLUMN `query_meta_json` text COLLATE utf8mb4_unicode_ci DEFAULT NULL
        COMMENT '通用查询元数据 JSON(固定过滤/默认排序/前置校验 hook/旧接口路径)' AFTER `data_scope_resource_key`;

-- 半实施失败续跑说明：
--   1) 若 sys_feature_api.resource_code 已存在，跳过第一条 ALTER；
--   2) 若 uk_sys_feature_api 仍是旧键，执行 DROP INDEX 与 ADD UNIQUE KEY 两条；
--   3) 若 sys_list_config 某列已存在，跳过对应 ALTER；
--   4) 索引/列均为结构变更，重跑前请先 SHOW INDEX / DESC 核对。
