-- ============================================================================
-- V133：操作日志「耗时(ms)」列默认开启表尾平均值（底座基线镜像）
--
-- 背景：列表支持表尾统计（sum 合计 / avg 平均值），统计由后端按当前筛选条件
--       对全部记录另算一条聚合 SQL，与当前页无关。操作日志最常见的问题是
--       「这个筛选范围内接口平均多慢」，所以把 durationMs 默认配成 avg。
--
-- 归属：操作日志是底座概念，本文件是基线镜像；本仓库实际加载的是
--       app 侧 db/migration/V144__operlog_duration_aggregate.sql，二者正文一致。
--
-- 做法：只对 durationMs 那一列做字符串替换，其余列原样保留，不用整段 columns_json
--       覆盖——管理员改过的列宽/标题不能被迁移冲掉。
--       替换模式与 V129 种子里的列定义逐字一致；若管理员改过该列定义导致模式不匹配，
--       本语句不命中（安全空操作），可在列表配置里手工勾选「表尾统计」。
--
-- 幂等：columns_json 已含 aggregate 时不再替换（重复执行第二次无匹配）。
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
