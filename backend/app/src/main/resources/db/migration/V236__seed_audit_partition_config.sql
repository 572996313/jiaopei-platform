-- ============================================================================
-- V236：操作日志分区维护的系统参数种子
--
-- 背景：oper_log 自 V4（audit-migration）起按月 RANGE 分区（分区即归档单元），
--       OperLogPartitionMaintenanceJob 每天凌晨补分区 + 可选保留期清理；
--       OperLogQueryService 无时间条件时默认限定查询窗口，避免扫全部分区。
--       三个运行时开关按 AGENTS.md「系统参数优先入库」种进 sys_system_config，
--       系统参数页可见可改，不写死进 application.yml。
--
-- 默认口径：维护开启（补分区必须有人做，否则 pmax 吃下所有新数据）、
--           保留期 0 = 永久保留（长期审计留档是默认要求，要省空间再开）。
--
-- 双轨：底座基线侧见 cornerstone/migration/V203__seed_audit_partition_config.sql
--       （sys_system_config 是底座表），正文一致仅 id 与编号不同。
--
-- 兼容自查：纯 DML（INSERT IGNORE + 显式 id，重复执行结果一致），无 DDL。
-- ============================================================================

INSERT IGNORE INTO sys_system_config (
    id, config_key, config_value, value_type, config_group, display_name, description,
    default_value, is_system, sort_order, status, deleted
) VALUES
    (21, 'audit.partition.maintenance_enabled', 'true', 'boolean', 'audit',
     '操作日志分区自动维护', '每天凌晨自动检查 oper_log 分区水位（提前建下一年分区）并执行保留期清理；false=停止维护。注意：关闭补分区后新数据会落进 pmax 兜底分区，再开启时维护任务会把 pmax 拆开归位',
     'true', 0, 10, 'active', 0),
    (22, 'audit.partition.retention_months', '0', 'int', 'audit',
     '操作日志保留月数', '早于「当前月-N」的月分区整体删除（DROP PARTITION，秒级不锁表）。0=永久保留（长期审计留档口径）；月内数据不受影响，N 是"至少保留"的下限。历史数据要导出留档请在开启前走 PARTITION EXCHANGE',
     '0', 0, 20, 'active', 0),
    (23, 'audit.partition.query_window_months', '6', 'int', 'audit',
     '操作日志默认查询窗口(月)', '列表与聚合统计在未指定时间范围时默认只查最近 N 个月（分区裁剪，避免随历史增长变慢）；显式选了时间范围则以所选为准。0=不限定（查全史）',
     '6', 0, 30, 'active', 0);
