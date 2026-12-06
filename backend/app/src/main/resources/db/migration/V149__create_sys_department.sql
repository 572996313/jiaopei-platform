-- ============================================================================
-- V149：部门表 + 用户所属部门（教培侧镜像，须与 cornerstone-core 的 V138 一字不差）
--
-- 背景：组织树解决「企业层级」，部门树解决「企业内部科室」。本轮只铺结构，不给任何
--      现有业务表加 department_id——现有业务仍按机构/校区收口，部门留给后续单据使用。
--
-- sys_department 口径：
--   institution_id  部门只属于一个机构，跨机构不共享；
--   parent_id       NULL=顶级部门；
--   dept_path/dept_level  物化路径与层级，子树查询用前缀 LIKE；
--   leader_user_id  负责人，可空，不做外键（账号注销是物理删，外键会挡住注销）；
--   status          active启用 / disabled停用，默认 active。
--
-- sys_user_account.department_id：个人/部门数据范围的锚点，可空（未分配）。
--
-- 归属：两张都是底座表，本文件须与核心侧 cornerstone/migration/V138 一字不差。
--
-- 生产兼容自查：
--   1) 普通 CREATE TABLE / ALTER，无 CTE/窗口函数/JSON_TABLE/IF()；
--   2) 建表显式 ENGINE/CHARSET/COLLATE=utf8mb4_unicode_ci，VARCHAR 全部带 COLLATE；
--   3) 无 MariaDB IF [NOT] EXISTS 方言；
--   4) 唯一键含 deleted，与底座既有表同口径；半实施失败按恢复指引手工续跑。
-- ============================================================================

CREATE TABLE `sys_department` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `institution_id` BIGINT NOT NULL COMMENT '所属机构ID',
    `parent_id` BIGINT NULL COMMENT '上级部门ID，NULL=顶级部门',
    `dept_path` VARCHAR(512) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '' COMMENT '部门物化路径，形如/1/12/',
    `dept_level` INT NOT NULL DEFAULT 1 COMMENT '部门层级，顶级=1',
    `dept_code` VARCHAR(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '部门编码',
    `dept_name` VARCHAR(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '部门名称',
    `leader_user_id` BIGINT NULL COMMENT '负责人用户ID',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '同级排序',
    `status` VARCHAR(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态 active启用/disabled停用',
    `remark` VARCHAR(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT DEFAULT NULL COMMENT '更新人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_department_code` (`institution_id`, `dept_code`, `deleted`),
    KEY `idx_sys_department_parent` (`institution_id`, `parent_id`),
    KEY `idx_sys_department_path` (`institution_id`, `dept_path`),
    CONSTRAINT `fk_sys_department_institution` FOREIGN KEY (`institution_id`) REFERENCES `sys_institution` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='部门';

ALTER TABLE `sys_user_account`
    ADD COLUMN `department_id` BIGINT NULL COMMENT '所属部门ID' AFTER `institution_id`,
    ADD INDEX `idx_sys_user_account_department` (`department_id`);
