-- ============================================================================
-- V184：页面功能接口绑定增加列表资源维度 + 列表配置增加通用查询元数据
--
-- 说明：与 app 侧 V213 保持同一结构，供底座独立部署使用；本脚本只做结构变更，
--       不包含任何业务模块资源或列表配置数据。
--
-- 兼容自查：普通 DDL，无 CTE / 窗口函数 / IF() / MariaDB 方言；字符列显式
--   COLLATE=utf8mb4_unicode_ci，列带中文 COMMENT；唯一键先删后建；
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
