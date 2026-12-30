-- ============================================================================
-- V205：动态单表登记支持只读视图（sys_dynamic_table 加 table_kind 列）
--
-- 背景：通用列表新增「schema 驱动」零代码通道——sys_dynamic_table 里登记为
--       VIEW_READONLY 的视图，可直接作为 sys_list_config.query_table 使用，
--       不需要写实体存根和 Mapper（查询能力由 INFORMATION_SCHEMA 现场推导）。
--       物理表登记不受影响：table_kind 缺省 TABLE，行为与历史完全一致。
--
-- 约定：
--   1. TABLE（缺省）：物理表，走通用数据接口的增删改查，仍按 13 系统列校验；
--   2. VIEW_READONLY：只读视图，登记时只要求视图存在、列名合法、带出 id 稳定键列；
--      动态数据接口对它一律拒绝（读写都拦），正式通道是通用列表接口；
--   3. 视图的查询安全闸门不变：能查什么由登记决定（管理员在动态表登记页操作），
--      sys_list_config 的编辑者不能给自己开新视图。
--
-- 教培侧镜像见 app 的 V240，两份 ALTER 语句须一字不差。
--
-- 生产兼容自查：普通 ALTER ADD COLUMN（带缺省值，MySQL 8 即时生效不重建表）；
-- 未使用 CTE / 窗口函数 / IF() / MariaDB 方言。若半实施失败（列已存在），
-- 按脚本尾部注释手工续跑。
-- ============================================================================

ALTER TABLE `sys_dynamic_table`
    ADD COLUMN `table_kind` VARCHAR(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'TABLE'
        COMMENT '对象类型(TABLE=物理表,VIEW_READONLY=只读视图)' AFTER `physical_table`;

-- 脚本尾部注释：若上一条 ALTER 因列已存在而失败，说明本迁移被手工执行过，
-- 直接在 flyway_schema_history 补一行占位后跳过本脚本即可，无需重放。
