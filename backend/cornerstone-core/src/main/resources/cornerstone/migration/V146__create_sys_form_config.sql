-- ============================================================================
-- V157：通用表单配置表 sys_form_config（教培侧镜像，须与 cornerstone-core 的 V146 一字不差）
--
-- 背景：列表页原先只有 sys_list_config.form_json 一张新增/编辑表单，同一页面要挂
--       详情、审批、跨资源编辑等多张表单时无处安放。本表把「表单」提升为全局可复用的
--       配置资产：form_key 全局唯一，列表动作通过 actions_json[].formKey 引用。
--
-- 口径：
--   form_key      全局唯一，形如 资源:用途（system-operlogs:detail），建后不可改；
--   mode          create新增 / edit编辑 / view只读详情 / action业务动作；
--   container     dialog弹窗 / drawer抽屉；
--   resource_code 所属资源，跨资源表单可为空；
--   config_json   字段、布局、数据来源、提交方式，协议由前端 ConfigurableForm/Detail 消费；
--   version       乐观锁版本号，更新时按 version 条件更新，冲突即拒绝。
--
-- 归属：底座表，本文件须与核心侧 cornerstone/migration/V146 一字不差。
--
-- 生产兼容自查：
--   1) 普通 CREATE TABLE，无 CTE/窗口函数/JSON_TABLE/IF()；
--   2) 显式 ENGINE/CHARSET/COLLATE=utf8mb4_unicode_ci，VARCHAR 全部带 COLLATE；
--   3) 无 MariaDB IF [NOT] EXISTS 方言；
--   4) 唯一键含 deleted，与底座既有表同口径；删除走物理删，避免墓碑占键。
-- ============================================================================

CREATE TABLE `sys_form_config` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `form_key` VARCHAR(80) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '表单唯一键，形如 资源:用途',
    `form_name` VARCHAR(80) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '表单名称',
    `group_name` VARCHAR(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '分组名，用于管理页归类',
    `resource_code` VARCHAR(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所属资源编码，跨资源表单可为空',
    `mode` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '表单模式 create新增/edit编辑/view只读/action动作',
    `container` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'dialog' COMMENT '容器 dialog弹窗/drawer抽屉',
    `config_json` MEDIUMTEXT NOT NULL COMMENT '表单配置 JSON',
    `submit_permission` VARCHAR(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '提交按钮权限码，仅用于前端隐藏',
    `status` VARCHAR(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_form_config_key` (`form_key`, `deleted`),
    KEY `idx_sys_form_config_resource` (`resource_code`),
    KEY `idx_sys_form_config_mode_status` (`mode`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='通用表单配置';
