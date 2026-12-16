-- ============================================================================
-- V192：工作台配置四张表（教培侧镜像，须与 cornerstone-core 的 V175 一字不差）
--
-- 背景：工作台从壳工程的硬编码页升级为可配置的通用能力：
--   1) sys_workbench            工作台定义（编码唯一、默认开关、启停、排序）；
--   2) sys_workbench_card       工作台卡片（卡片键、名称、通用类型、宽度档、配置 JSON、排序）；
--   3) sys_workbench_role_rel   工作台与角色的绑定（请求期解析，不写登录快照）；
--   4) sys_workbench_user_pref  用户个人布局（一人一工作台一条，order/hidden 按卡片键对齐）。
--
-- 归属：工作台是底座通用能力，表结构放 core 基线；教培业务种子（今日教务工作台、
--   教学卡片、角色绑定、菜单）只放 app 侧迁移（ExternalIdVocabularyGuardTest 约束）。
--
-- 生产兼容自查：
--   1) 普通 CREATE TABLE，无 CTE/窗口函数/JSON_TABLE/IF()/MariaDB 方言；
--   2) 表显式 CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci，字符列显式 COLLATE utf8mb4_unicode_ci；
--   3) 每列带中文 COMMENT，唯一键全部含 deleted，与底座既有表同口径；
--   4) 全脚本可重放：CREATE TABLE 只在空库路径执行一次，种子另有幂等脚本。
-- ============================================================================

CREATE TABLE `sys_workbench` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `workbench_code` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工作台编码,全局唯一,如 today-education',
    `workbench_name` VARCHAR(80) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工作台名称,如 今日教务',
    `description` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '工作台说明',
    `is_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否默认工作台(无角色绑定时回退到此工作台)',
    `status` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_workbench_code` (`workbench_code`, `deleted`),
    KEY `idx_sys_workbench_status` (`status`, `sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作台定义';

CREATE TABLE `sys_workbench_card` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `workbench_id` BIGINT NOT NULL COMMENT '所属工作台ID',
    `card_key` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '卡片键,同一工作台内唯一,用户布局按它对齐',
    `card_name` VARCHAR(80) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '卡片名称(展示标题)',
    `card_type` VARCHAR(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '卡片类型(通用能力名:stat/list/timeline/links/kv)',
    `span` VARCHAR(8) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '1' COMMENT '宽度档 1单列/2双列/full整行',
    `config_json` MEDIUMTEXT NOT NULL COMMENT '卡片配置 JSON:settings/data/entry',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `status` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_workbench_card_key` (`workbench_id`, `card_key`, `deleted`),
    KEY `idx_sys_workbench_card_sort` (`workbench_id`, `sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作台卡片定义';

CREATE TABLE `sys_workbench_role_rel` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `workbench_id` BIGINT NOT NULL COMMENT '工作台ID',
    `role_id` BIGINT NOT NULL COMMENT '角色ID',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '优先级排序号(小的在前)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_workbench_role_rel` (`workbench_id`, `role_id`, `deleted`),
    KEY `idx_sys_workbench_role_rel_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作台与角色绑定关系';

CREATE TABLE `sys_workbench_user_pref` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `workbench_code` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工作台编码',
    `layout_json` MEDIUMTEXT DEFAULT NULL COMMENT '布局 JSON(order/hidden 卡片键数组)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_workbench_user_pref` (`user_id`, `workbench_code`, `deleted`),
    KEY `idx_sys_workbench_user_pref_code` (`workbench_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户工作台布局偏好';
