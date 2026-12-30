-- ============================================================================
-- V240：动态单表登记支持只读视图（sys_dynamic_table 加 table_kind 列）
--
-- 底座 V205 的教培侧镜像，ALTER 语句与底座一字不差（建表镜像见 V154/V165）。
-- 背景与约定详见底座 V205__dynamic_table_kind_view_readonly.sql 头注释：
-- table_kind 缺省 TABLE 行为不变；VIEW_READONLY 表示只读视图登记，
-- 作为通用列表的零代码查询通道，动态数据接口对其一律拒绝。
--
-- 生产兼容自查：普通 ALTER ADD COLUMN；未使用 CTE / 窗口函数 / IF()。
-- ============================================================================

ALTER TABLE `sys_dynamic_table`
    ADD COLUMN `table_kind` VARCHAR(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'TABLE'
        COMMENT '对象类型(TABLE=物理表,VIEW_READONLY=只读视图)' AFTER `physical_table`;

-- 脚本尾部注释：若上一条 ALTER 因列已存在而失败，说明本迁移被手工执行过，
-- 直接在 flyway_schema_history 补一行占位后跳过本脚本即可，无需重放。
