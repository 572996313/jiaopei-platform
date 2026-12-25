-- ============================================================================
-- V217：表单配置新增「提交按钮所需页面功能键」（底座侧镜像见 cornerstone-core 的 V187，
--       两份 DDL 一字不差）
--
-- 提交按钮的显隐从旧权限码切到页面功能键：逗号分隔、任一命中即可见；
-- 存量 submit_permission 保留作过渡兜底，由 FormSubmitFeatureBackfill（@Order(130)）
-- 按「同页同旧码」回填功能键。
--
-- 生产兼容自查：MySQL 8 普通 DDL；不使用 IF NOT EXISTS 方言，Flyway 只执行一次。
-- ============================================================================

ALTER TABLE sys_form_config
    ADD COLUMN `submit_feature_keys` VARCHAR(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL
        COMMENT '提交按钮所需页面功能键(逗号分隔,任一命中即可见)' AFTER `submit_permission`;
