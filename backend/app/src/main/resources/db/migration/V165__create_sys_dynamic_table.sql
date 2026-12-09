-- ============================================================================
-- V165：动态单表登记（底座侧镜像见 cornerstone-core 的 V154，两份 UPDATE 一字不差）
--
-- 用途：一套通用接口按 tableCode 对「管理员先建好的物理表」做基础 CRUD。
-- 约定：
--   1. 本表只登记 tableCode → 物理表名的映射，不运行期建表、不改列；
--   2. 物理表必须带 13 个系统列：id、status、created_at/by、updated_at/by、
--      enabled_at/by、disabled_at/by、deleted、deleted_at/by；
--   3. 业务字段由通用接口运行期读 INFORMATION_SCHEMA.COLUMNS 得到，
--      不在本表维护；
--   4. 登记时由服务层校验物理表存在、必备列齐全、事件时间列可空。
--
-- 生产兼容自查：普通 DDL + 普通 UPDATE；显式 COLLATE=utf8mb4_unicode_ci；
-- 未使用 CTE / 窗口函数 / IF()；唯一键含 deleted，删除后可重建同编码。
-- ============================================================================

CREATE TABLE `sys_dynamic_table` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `table_code` VARCHAR(64) NOT NULL COMMENT '表编码，接口路径使用，全局唯一',
    `physical_table` VARCHAR(64) NOT NULL COMMENT '物理表名',
    `table_name` VARCHAR(128) NOT NULL COMMENT '显示名称',
    `status` VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)',
    `remark` VARCHAR(500) NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dynamic_table_code` (`table_code`, `deleted`),
    KEY `idx_dynamic_table_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='动态单表登记';

-- 通用接口权限码：登记维护与数据写入分开，不做表级权限。
-- 先只授平台管理员；其他角色后续在角色授权里按需授予。
-- 两个码分开 UPDATE，避免其中一个已存在时把另一个也跳过。
UPDATE `sys_role`
SET `permission_codes` = TRIM(BOTH ',' FROM CONCAT_WS(',', `permission_codes`,
    'system:dynamic-table:manage'))
WHERE `role_code` = 'PLATFORM_ADMIN'
  AND `deleted` = 0
  AND (`permission_codes` IS NULL
       OR `permission_codes` NOT LIKE '%system:dynamic-table:manage%');

UPDATE `sys_role`
SET `permission_codes` = TRIM(BOTH ',' FROM CONCAT_WS(',', `permission_codes`,
    'system:dynamic-data:write'))
WHERE `role_code` = 'PLATFORM_ADMIN'
  AND `deleted` = 0
  AND (`permission_codes` IS NULL
       OR `permission_codes` NOT LIKE '%system:dynamic-data:write%');
