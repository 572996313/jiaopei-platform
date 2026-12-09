-- ============================================================================
-- 低代码实战教程示例表：客户跟进记录
--
-- 用途：演示「管理员先建物理表 → 登记到通用单表接口 → 配置列表页」的完整链路。
-- 注意：这是示例脚本，不是 Flyway 迁移；请按你所在环境的库名手工执行。
--      物理表必须带 13 个系统列，业务列可以按需要增减。
-- ============================================================================

CREATE TABLE `crm_customer_follow` (
    `id` BIGINT NOT NULL COMMENT '主键ID',
    `status` VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `created_by` BIGINT NULL COMMENT '创建人ID',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `updated_by` BIGINT NULL COMMENT '更新人ID',
    `enabled_at` DATETIME NULL COMMENT '最近启用时间',
    `enabled_by` BIGINT NULL COMMENT '最近启用人ID',
    `disabled_at` DATETIME NULL COMMENT '最近停用时间',
    `disabled_by` BIGINT NULL COMMENT '最近停用人ID',
    `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
    `deleted_at` DATETIME NULL COMMENT '删除时间',
    `deleted_by` BIGINT NULL COMMENT '删除人ID',
    `customer_name` VARCHAR(64) NOT NULL COMMENT '客户姓名',
    `phone` VARCHAR(32) NULL COMMENT '手机号',
    `follow_type` VARCHAR(32) NULL COMMENT '跟进方式(电话/微信/到访)',
    `customer_level` VARCHAR(16) NULL COMMENT '客户等级(A=高意向,B=中意向,C=一般)',
    `is_key_customer` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否重点客户(0=否,1=是)',
    `amount` DECIMAL(12,2) NULL COMMENT '意向金额',
    `next_follow_date` DATE NULL COMMENT '下次跟进日期',
    `remark` VARCHAR(500) NULL COMMENT '备注',
    `tags` JSON NULL COMMENT '标签(JSON数组,如 ["重点","续费"])',
    PRIMARY KEY (`id`),
    KEY `idx_crm_customer_follow_status` (`status`),
    KEY `idx_crm_customer_follow_next_date` (`next_follow_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='客户跟进记录';
