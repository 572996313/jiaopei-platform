-- ============================================================================
-- V144：操作日志「耗时(ms)」列默认开启表尾平均值
--
-- 背景：列表支持表尾统计（sum 合计 / avg 平均值），统计由后端按当前筛选条件
--       对全部记录另算一条聚合 SQL，与当前页无关。操作日志最常见的问题是
--       「这个筛选范围内接口平均多慢」，所以把 durationMs 默认配成 avg。
--
-- 归属：操作日志是底座概念，core 基线有镜像
--       （cornerstone/migration/V133__operlog_duration_aggregate.sql），本仓库只加载 app 侧。
--       镜像与本文件正文一致，仅迁移编号不同。
--
-- 做法：只对 durationMs 那一列做字符串替换，其余列原样保留，不用整段 columns_json
--       覆盖——管理员改过的列宽/标题不能被迁移冲掉。
--       替换模式与 V133 种子里的列定义逐字一致；若管理员改过该列定义导致模式不匹配，
--       本语句不命中（安全空操作），可在列表配置里手工勾选「表尾统计」。
--
-- 幂等：columns_json 已含 aggregate 时不再替换（重复执行第二次无匹配）。
--       注意这也意味着：若管理员已给别的列配了统计，本迁移会整体跳过，不会重复加。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；条件带 deleted=0。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = REPLACE(
        `columns_json`,
        '"prop":"durationMs","label":"耗时(ms)","width":90,"align":"right","sortable":true}',
        '"prop":"durationMs","label":"耗时(ms)","width":90,"align":"right","sortable":true,"aggregate":"avg"}'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-operlogs'
  AND `deleted` = 0
  AND `columns_json` LIKE '%"prop":"durationMs"%'
  AND `columns_json` NOT LIKE '%"aggregate"%';
