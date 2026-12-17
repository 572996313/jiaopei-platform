-- ============================================================================
-- V200：节次明细改为服务端分页（endpoint 指向 /page、paged=true，并关闭「适用校区」表头排序）
--
-- 背景：V199 给节次明细补齐了查询条件，但页面当时仍是全量数组模式（V140 种下的
--       page_json.paged=false，GET /organizations/time-slots 直接返回数组）。节次数据量
--       后续还会增长，列表改为服务端分页：
--         - endpoint 改指 GET /organizations/time-slots/page（V200 对应的后端新增接口）；
--         - page_json.paged 置 true，列表渲染分页器，筛选/排序参数随分页请求下发；
--         - 全量数组接口保留给「时段模板」页把已保存节次还原成网格，本页不再调用。
--       分页后表头排序也走服务端，排序字段须在 QueryDefinition.open(TimeSlotEntity.class)
--       的整表开放白名单内。campusId 属于机构/校区范围列、被开放模式排除，因此把
--       「适用校区」列（columns_json 第 5 个，下标 4）的 sortable 关掉，
--       避免点表头触发「字段不在查询白名单」的 400。
--
-- 归属：节次是教培业务资源，只改 app 侧 organization-time-slots 这一行（V140 种的 1016），
--       无 core 双轨；V199 已随 7914cbe 提交，不改写它，按「已提交迁移只追加」另起 V200。
--
-- 兼容自查：纯 DML；endpoint 整值替换，page_json 只用 JSON_SET 改 paged 一个键
--   （V199 写入的 emptyText / queryConditions 及其它键保留），columns_json 只用
--   JSON_SET 改 $[4].sortable（其余列原样保留）；无 DDL / CTE / 窗口函数 / IF() / PREPARE；
--   WHERE 按唯一 (resource_code, deleted) 命中，整脚本重放结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `endpoint` = '/organizations/time-slots/page',
    `columns_json` = JSON_SET(`columns_json`, '$[4].sortable', FALSE),
    `page_json` = JSON_SET(
        COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
        '$.paged', TRUE)
WHERE `resource_code` = 'organization-time-slots'
  AND `deleted` = 0;
