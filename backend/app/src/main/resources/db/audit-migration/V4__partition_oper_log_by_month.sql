-- ============================================================================
-- V4：oper_log 按月 RANGE 分区（分区即归档单元）
--
-- 背景：操作日志只增不改、需要长期留档，单表无限增长后清理只能 DELETE（慢且锁行）。
--       改为按月分区后：清理 = DROP PARTITION（秒级、不锁全表），导出留档可用
--       PARTITION EXCHANGE，带时间条件的查询自动分区裁剪；SQL、实体、查询服务全部不用改。
--
-- 两步必须按序执行（MySQL 硬约束：分区键必须包含在主键里，先改复合主键再建分区）：
--   1. 主键改为 (id, created_at) 复合——雪花 id 全局唯一，语义无损；
--      本表从不 selectById/updateById，MyBatis-Plus 不感知复合主键。
--   2. RANGE COLUMNS(created_at) 建分区：pbegin 收纳 2026-11 之前的历史兜底，
--      p202611 ~ p202812 逐月分区，pmax（MAXVALUE）兜底；下一年分区由
--      OperLogPartitionMaintenanceJob 每日检查，缺则 REORGANIZE pmax 拆出。
--
-- 双轨：底座基线侧见 backend/cornerstone-core/src/main/resources/cornerstone/audit-migration/
--       V102__partition_oper_log_by_month.sql，正文一致仅编号不同。
--
-- 兼容自查：普通 ALTER（重建表），无 CTE/窗口函数/IF()/PREPARE/MariaDB 方言；本地 8.4 实测通过。
--           半实施按脚本尾部注释手工续跑（第一步成功、第二步失败时，从第 2 条 ALTER 续跑）。
-- ============================================================================

ALTER TABLE `oper_log`
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (`id`, `created_at`);

ALTER TABLE `oper_log`
PARTITION BY RANGE COLUMNS (`created_at`) (
    PARTITION pbegin  VALUES LESS THAN ('2026-11-01'),
    PARTITION p202611 VALUES LESS THAN ('2026-12-01'),
    PARTITION p202612 VALUES LESS THAN ('2027-01-01'),
    PARTITION p202701 VALUES LESS THAN ('2027-02-01'),
    PARTITION p202702 VALUES LESS THAN ('2027-03-01'),
    PARTITION p202703 VALUES LESS THAN ('2027-04-01'),
    PARTITION p202704 VALUES LESS THAN ('2027-05-01'),
    PARTITION p202705 VALUES LESS THAN ('2027-06-01'),
    PARTITION p202706 VALUES LESS THAN ('2027-07-01'),
    PARTITION p202707 VALUES LESS THAN ('2027-08-01'),
    PARTITION p202708 VALUES LESS THAN ('2027-09-01'),
    PARTITION p202709 VALUES LESS THAN ('2027-10-01'),
    PARTITION p202710 VALUES LESS THAN ('2027-11-01'),
    PARTITION p202711 VALUES LESS THAN ('2027-12-01'),
    PARTITION p202712 VALUES LESS THAN ('2028-01-01'),
    PARTITION p202801 VALUES LESS THAN ('2028-02-01'),
    PARTITION p202802 VALUES LESS THAN ('2028-03-01'),
    PARTITION p202803 VALUES LESS THAN ('2028-04-01'),
    PARTITION p202804 VALUES LESS THAN ('2028-05-01'),
    PARTITION p202805 VALUES LESS THAN ('2028-06-01'),
    PARTITION p202806 VALUES LESS THAN ('2028-07-01'),
    PARTITION p202807 VALUES LESS THAN ('2028-08-01'),
    PARTITION p202808 VALUES LESS THAN ('2028-09-01'),
    PARTITION p202809 VALUES LESS THAN ('2028-10-01'),
    PARTITION p202810 VALUES LESS THAN ('2028-11-01'),
    PARTITION p202811 VALUES LESS THAN ('2028-12-01'),
    PARTITION p202812 VALUES LESS THAN ('2029-01-01'),
    PARTITION pmax    VALUES LESS THAN (MAXVALUE)
);
