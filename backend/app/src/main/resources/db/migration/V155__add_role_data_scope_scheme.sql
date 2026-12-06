-- ============================================================================
-- V155：角色数据范围方案（把「哪个端参与哪些维度」从代码判断改成可维护数据）
--
-- 背景：此前 resolveDataScopes 里写死「portal != admin 一律跳过数据范围」，
--       管理员在角色授权弹窗里看不到原因，也无法说明「家长/学生按绑定关系」这件事。
--       本脚本引入「数据范围方案」：方案声明适用端以及包含哪些维度，角色显式挂方案，
--       未显式指定时按「端默认方案」解析；没有任何方案命中则该角色不参与任何维度
--       （失败方向是收紧，不会放大范围）。
--
-- 安全边界：方案只决定「参与哪些维度」，「不限制」仍只属于内置 PLATFORM_ADMIN，
--           不在本表提供任何 unrestricted 开关。
--
-- 兼容自查：普通 DDL + INSERT/UPDATE；建表显式 COLLATE=utf8mb4_unicode_ci；
--           无 CTE / 窗口函数 / JSON_TABLE / IF() / MariaDB 方言。
--           半实施失败时按尾部恢复说明手工续跑。
-- ============================================================================

CREATE TABLE `sys_role_data_scope_scheme` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `scheme_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '方案编码(唯一,创建后不可改)',
  `scheme_name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '方案名称',
  `applies_portal` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '适用端；NULL=未单独配置的端兜底',
  `scheme_hint` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '给管理员看的说明',
  `is_default` tinyint(1) NOT NULL DEFAULT '0' COMMENT '该端未显式指定方案时是否默认使用',
  `is_system` tinyint(1) NOT NULL DEFAULT '0' COMMENT '系统内置方案，不允许删除',
  `status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用 disabled停用',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by` bigint DEFAULT NULL COMMENT '更新人ID',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '逻辑删除 0否 1是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_role_data_scope_scheme_code` (`scheme_code`,`deleted`),
  KEY `idx_sys_role_data_scope_scheme_portal` (`applies_portal`,`is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色数据范围方案';

CREATE TABLE `sys_role_data_scope_scheme_dim` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `scheme_id` bigint NOT NULL COMMENT '方案ID',
  `dimension_key` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '维度标识，对应 RoleDataScopeDimension.dimensionKey',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by` bigint DEFAULT NULL COMMENT '创建人ID',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by` bigint DEFAULT NULL COMMENT '更新人ID',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '逻辑删除 0否 1是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_role_data_scope_scheme_dim` (`scheme_id`,`dimension_key`,`deleted`),
  KEY `idx_sys_role_data_scope_scheme_dim_scheme` (`scheme_id`),
  CONSTRAINT `fk_sys_role_data_scope_scheme_dim_scheme` FOREIGN KEY (`scheme_id`)
    REFERENCES `sys_role_data_scope_scheme` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色数据范围方案包含的维度';

ALTER TABLE `sys_role`
  ADD COLUMN `data_scope_scheme` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL
    COMMENT '数据范围方案编码；NULL=按端默认方案' AFTER `remark`;

-- 内置方案 1：管理后台默认（组织 / 部门 / 校区三维度）
INSERT INTO `sys_role_data_scope_scheme`
  (`id`, `scheme_code`, `scheme_name`, `applies_portal`, `scheme_hint`,
   `is_default`, `is_system`, `status`, `sort_order`, `deleted`)
VALUES
  (9001, 'ADMIN_DEFAULT', '管理后台默认方案', 'admin',
   '管理后台角色默认参与组织、部门、校区三个数据范围维度；小程序端不使用本方案。',
   1, 1, 'active', 10, 0);

INSERT INTO `sys_role_data_scope_scheme_dim`
  (`id`, `scheme_id`, `dimension_key`, `sort_order`, `deleted`)
VALUES
  (9101, 9001, 'ORG', 10, 0),
  (9102, 9001, 'DEPARTMENT', 20, 0),
  (9103, 9001, 'CAMPUS', 30, 0);

-- 内置方案 2：小程序家长/学生端兜底（不参与角色数据范围）
-- 说明：该端的数据可见范围由「家长-学员绑定关系」维护，四个角色数据范围维度在这里不适用。
INSERT INTO `sys_role_data_scope_scheme`
  (`id`, `scheme_code`, `scheme_name`, `applies_portal`, `scheme_hint`,
   `is_default`, `is_system`, `status`, `sort_order`, `deleted`)
VALUES
  (9002, 'MINIAPP_BINDING', '小程序绑定关系方案', NULL,
   '家长/学生端的数据范围由家长-学员绑定关系维护，不参与组织、部门、校区等角色数据范围维度。',
   1, 1, 'active', 90, 0);

-- 存量角色保持现状：未显式挂方案（data_scope_scheme 为 NULL），按端默认方案解析。

-- ---------------------------------------------------------------------------
-- 恢复说明（半实施时手工续跑）：
--   1) 确认 sys_role_data_scope_scheme / _dim 是否已建；
--   2) 确认 sys_role.data_scope_scheme 列是否已加；
--   3) 用 SELECT 校验 9001/9002 与 9101~9103 是否存在，缺失的 INSERT 单独补；
--   4) 全部补齐后再让 Flyway 记录该版本。
-- ---------------------------------------------------------------------------
