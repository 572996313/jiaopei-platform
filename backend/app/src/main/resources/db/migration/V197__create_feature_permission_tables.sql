-- ============================================================================
-- V197：页面功能权限三张表 + 「页面功能」维护入口（底座侧镜像见 cornerstone-core
--       的 V177，三张建表 SQL 内容一字不差）
--
-- 背景：角色授权从「权限码」改为业务视角的「页面 → 功能 → 接口」：
--   1) sys_feature          页面功能（业务可维护，如 新增班级/编辑学员/导出名单）；
--   2) sys_feature_api      功能可访问的接口集合（按 HandlerMethod 精确绑定）；
--   3) sys_role_feature     角色与功能的授权关系（登录时写入权限快照）。
--
-- 过渡：sys_feature.legacy_permission_code 保存旧权限码，启动引导器据此把
--   存量 @RequiresPermission / sys_role.permission_codes / 已授权菜单节点迁移到
--   功能授权；前端 v-permission 与列表按钮在第二阶段前继续使用派生出的旧权限码。
--   新功能不需要填写权限码，legacy_permission_code 为 NULL。
--
-- 归属：功能权限是底座通用能力，表结构放 core 基线；「页面功能」菜单节点在
--   两条迁移里都种一份（同 V111/V147 的双轨口径），只授平台管理员。
--
-- 生产兼容自查：
--   1) 普通 CREATE TABLE，无 CTE/窗口函数/JSON_TABLE/IF()/MariaDB 方言；
--   2) 表显式 CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci，字符列显式 COLLATE utf8mb4_unicode_ci；
--   3) 每列带中文 COMMENT，唯一键全部含 deleted，与底座既有表同口径；
--   4) 纯 DDL + INSERT IGNORE 显式 id，可整脚本重放。
-- ============================================================================

CREATE TABLE `sys_feature` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `page_menu_id` BIGINT NOT NULL COMMENT '所属页面菜单ID(sys_menu.menu_type=menu)',
    `feature_key` VARCHAR(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '功能业务键,全局唯一;新功能由系统生成,不要求业务填写',
    `feature_name` VARCHAR(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '功能名称,如 新增/编辑/删除/导出(面向业务人员)',
    `description` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '功能说明:这个功能能做什么',
    `legacy_permission_code` VARCHAR(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '过渡用旧权限码;仅存量功能有值,新功能为空',
    `sensitive` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否敏感操作(删除/重置密码/批量导入等)',
    `built_in` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否内置功能(内置功能不允许删除)',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `status` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_feature_key` (`feature_key`, `deleted`),
    KEY `idx_sys_feature_page` (`page_menu_id`, `status`, `sort_no`),
    KEY `idx_sys_feature_legacy_code` (`legacy_permission_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='页面功能定义';

CREATE TABLE `sys_feature_api` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `feature_id` BIGINT NOT NULL COMMENT '所属功能ID',
    `handler_key` VARCHAR(512) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '接口处理器键:全限定类名#方法名(参数全限定名逗号分隔)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_feature_api` (`feature_id`, `handler_key`, `deleted`),
    KEY `idx_sys_feature_api_handler` (`handler_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='功能可访问接口集合';

CREATE TABLE `sys_role_feature` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `role_id` BIGINT NOT NULL COMMENT '角色ID',
    `feature_id` BIGINT NOT NULL COMMENT '功能ID',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_feature` (`role_id`, `feature_id`, `deleted`),
    KEY `idx_sys_role_feature_feature` (`feature_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色功能授权关系';

-- 页面功能维护入口：放在「配置中心」(id=13) 下，默认只授平台管理员。
-- 页面本身不挂权限码；维护接口由功能绑定控制，平台管理员在拦截器里直通。
INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (220, 'admin', 13, 'system_features', '页面功能', 'menu', '/system/features',
     'system/features', NULL, 'Key', 70, 1, 'active',
     '按页面维护功能与可访问接口;角色授权在这里勾选功能，不再直接维护权限码', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (2200001, 1, 220, 0);