-- ============================================================================
-- V179：岗位模板三张表 + 「岗位模板」维护入口（教培侧镜像见 app 的 V204，
--       三张建表 SQL 内容一字不差）
--
-- 背景：角色配置「页面 + 功能 + 数据范围」组合重复且易错。岗位模板把一套典型岗位
--   预置成可复用模板（如按关联范围查看数据），业务人员在角色管理里一键套用，
--   也可自行维护模板。内置模板由运行时引导器按模块贡献写入，不在迁移里写业务数据。
--
-- 表结构：
--   1) sys_job_template        岗位模板头（编码、名称、说明、内置标记）；
--   2) sys_job_template_item   模板包含的页面菜单与页面功能（item_type = menu / feature）；
--   3) sys_job_template_scope  模板包含的数据范围档位（只存非自定义档，不含节点值）。
--
-- 归属：岗位模板是底座通用能力，表结构放 core 基线；「岗位模板」菜单节点在
--   两条迁移里都种一份（同 V111/V147 的双轨口径），默认只授平台管理员。
--
-- 生产兼容自查：
--   1) 普通 CREATE TABLE，无 CTE/窗口函数/JSON_TABLE/IF()/MariaDB 方言；
--   2) 表显式 CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci，字符列显式 COLLATE utf8mb4_unicode_ci；
--   3) 每列带中文 COMMENT，唯一键全部含 deleted，与底座既有表同口径；
--   4) 纯 DDL + INSERT IGNORE 显式 id，可整脚本重放。
-- ============================================================================

CREATE TABLE `sys_job_template` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `template_code` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模板编码(全局唯一,内置模板按编码幂等)',
    `template_name` VARCHAR(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模板名称(岗位名称)',
    `description` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '模板说明',
    `built_in` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否内置模板(内置模板不允许删除)',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `status` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_job_template_code` (`template_code`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='岗位模板';

CREATE TABLE `sys_job_template_item` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `template_id` BIGINT NOT NULL COMMENT '模板ID',
    `item_type` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '条目类型 menu=页面/菜单节点,feature=页面功能',
    `item_id` BIGINT NOT NULL COMMENT '条目ID(sys_menu.id 或 sys_feature.id)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_job_template_item` (`template_id`, `item_type`, `item_id`, `deleted`),
    KEY `idx_sys_job_template_item_template` (`template_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='岗位模板条目';

CREATE TABLE `sys_job_template_scope` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `template_id` BIGINT NOT NULL COMMENT '模板ID',
    `dimension_key` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '数据范围维度标识',
    `scope_level` VARCHAR(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '数据范围档位(只允许不选节点的档位)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_job_template_scope` (`template_id`, `dimension_key`, `deleted`),
    KEY `idx_sys_job_template_scope_template` (`template_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='岗位模板数据范围';

-- 岗位模板维护入口：放在「机构与权限」(id=12) 下，默认只授平台管理员。
-- 页面本身不挂权限码；维护接口由功能绑定控制，平台管理员在拦截器里直通。
INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (221, 'admin', 12, 'system_job_templates', '岗位模板', 'menu', '/system/job-templates',
     'system/job-templates', NULL, 'Briefcase', 35, 1, 'active',
     '维护岗位模板：预设页面、功能与数据范围，建角色或已有角色可一键套用', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (2210001, 1, 221, 0);
