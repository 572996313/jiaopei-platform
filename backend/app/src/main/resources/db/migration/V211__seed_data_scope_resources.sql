-- ============================================================================
-- V211：初始化业务表的数据范围资源绑定（从代码 Contributor 迁移到数据库配置）
--
-- 用途：把原先写在 Java Contributor 里的 13 个业务表资源及其默认维度绑定
--       落到 sys_data_scope_resource / sys_data_scope_resource_binding，
--       之后统一由「数据范围配置」页面维护，代码不再声明具体列绑定。
-- 口径：
--   1. 资源键与物理表名一致，table_code 为空串表示非动态表业务资源；
--   2. 资源与绑定都使用固定小 ID，INSERT IGNORE 保证整脚本重放结果一致；
--   3. 绑定通过 resource_key 反查资源 ID，避免已有资源使用不同主键时挂错；
--   4. 业务表资源不允许在页面清除，只允许修改维度绑定。
--
-- 生产兼容自查：纯 DML；未使用 CTE / 窗口函数 / IF() / MariaDB 方言。
-- ============================================================================

INSERT IGNORE INTO `sys_data_scope_resource`
    (`id`, `resource_key`, `label`, `table_code`, `physical_table`, `deleted`)
VALUES
    (1821001, 'jp_campus', '校区', '', 'jp_campus', 0),
    (1821002, 'jp_classroom', '教室', '', 'jp_classroom', 0),
    (1821003, 'jp_time_slot_template', '时段模板', '', 'jp_time_slot_template', 0),
    (1821004, 'jp_time_slot', '节次明细', '', 'jp_time_slot', 0),
    (1821005, 'jp_teacher', '教师档案', '', 'jp_teacher', 0),
    (1821006, 'jp_class', '班级档案', '', 'jp_class', 0),
    (1821007, 'jp_fee_price', '收费价目', '', 'jp_fee_price', 0),
    (1821008, 'jp_fee_ledger', '收费台账', '', 'jp_fee_ledger', 0),
    (1821009, 'jp_school_calendar_day', '校区日历', '', 'jp_school_calendar_day', 0),
    (1821010, 'jp_schedule_plan', '排课计划', '', 'jp_schedule_plan', 0),
    (1821011, 'schedule_lesson', '课次', '', 'schedule_lesson', 0),
    (1821012, 'jp_schedule_auto_batch', '自动排课批次', '', 'jp_schedule_auto_batch', 0),
    (1821013, 'jp_class_change_notice', '班级异动通知', '', 'jp_class_change_notice', 0);

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821101, r.`id`, 'CAMPUS', 'id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_campus' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821102, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_campus' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821103, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_classroom' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821104, r.`id`, 'CAMPUS', 'campus_id', 'INCLUDING_NULL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_time_slot_template' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821105, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_time_slot_template' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821106, r.`id`, 'CAMPUS', 'campus_id', 'INCLUDING_NULL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_time_slot' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821107, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_time_slot' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821108, r.`id`, 'CAMPUS', 'campus_id', 'INCLUDING_NULL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_teacher' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821109, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_teacher' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821110, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821111, r.`id`, 'CLASS', 'id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821112, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821113, r.`id`, 'CAMPUS', 'campus_id', 'WITH_ALL_SENTINEL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_price' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821114, r.`id`, 'CLASS', 'class_id', 'WITH_ALL_SENTINEL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_price' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821115, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_price' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821116, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_ledger' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821117, r.`id`, 'CLASS', 'class_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_ledger' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821118, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_fee_ledger' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821119, r.`id`, 'CAMPUS', 'campus_id', 'WITH_ALL_SENTINEL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_school_calendar_day' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821120, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_school_calendar_day' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821121, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_schedule_plan' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821122, r.`id`, 'CLASS', 'class_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_schedule_plan' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821123, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_schedule_plan' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821124, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'schedule_lesson' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821125, r.`id`, 'CLASS', 'class_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'schedule_lesson' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821126, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'schedule_lesson' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821127, r.`id`, 'CAMPUS', 'campus_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_schedule_auto_batch' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821128, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_schedule_auto_batch' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821129, r.`id`, 'CAMPUS', 'campus_id', 'INCLUDING_NULL', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class_change_notice' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821130, r.`id`, 'CLASS', 'class_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class_change_notice' AND r.`deleted` = 0;

INSERT IGNORE INTO `sys_data_scope_resource_binding`
    (`id`, `resource_id`, `dimension_key`, `column_name`, `mode`, `sentinel_value`, `deleted`)
SELECT 1821131, r.`id`, 'ORG', 'institution_id', 'DIRECT', 0, 0
FROM `sys_data_scope_resource` r
WHERE r.`resource_key` = 'jp_class_change_notice' AND r.`deleted` = 0;
