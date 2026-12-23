-- ============================================================================
-- V182：页面可配置的数据范围资源（应用侧镜像见 app 的 V209，两份内容须一字不差）
--
-- 用途：把「动态单表（sys_dynamic_table 登记的物理表）」的行级数据范围声明
-- 从代码搬到数据库，管理员可在前端按维度绑定数字归属列与收窄方式，
-- 通用单表接口读取本配置并自动追加过滤条件；新表接入无需改代码。
-- 约定：
--   1. 资源键固定为动态表的物理表名，代码已声明同名资源时禁止页面覆盖；
--   2. 每个资源同一维度只允许一条绑定，列必须是物理表真实存在的数字列；
--   3. 配置由服务层校验后整体替换保存，物理删除旧绑定。
--
-- 生产兼容自查：普通 DDL；显式 COLLATE=utf8mb4_unicode_ci；
-- 未使用 CTE / 窗口函数 / IF() / MariaDB IF EXISTS 方言。
-- ============================================================================

CREATE TABLE `sys_data_scope_resource` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `resource_key` VARCHAR(128) NOT NULL COMMENT '资源键（固定为动态表物理表名）',
    `label` VARCHAR(128) NOT NULL COMMENT '展示名称',
    `table_code` VARCHAR(64) NOT NULL COMMENT '动态表编码',
    `physical_table` VARCHAR(64) NOT NULL COMMENT '动态表物理表名',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_data_scope_resource_key` (`resource_key`, `deleted`),
    KEY `idx_data_scope_resource_table` (`table_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据范围资源（页面配置）';

CREATE TABLE `sys_data_scope_resource_binding` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `resource_id` BIGINT NOT NULL COMMENT '数据范围资源ID',
    `dimension_key` VARCHAR(64) NOT NULL COMMENT '数据范围维度标识',
    `column_name` VARCHAR(64) NOT NULL COMMENT '物理归属列名',
    `mode` VARCHAR(32) NOT NULL COMMENT '收窄方式(DIRECT/INCLUDING_NULL/WITH_ALL_SENTINEL)',
    `sentinel_value` BIGINT NOT NULL DEFAULT 0 COMMENT '哨兵值（仅哨兵列模式使用）',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_data_scope_binding_dimension` (`resource_id`, `dimension_key`, `deleted`),
    KEY `idx_data_scope_binding_resource` (`resource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据范围资源维度绑定';
