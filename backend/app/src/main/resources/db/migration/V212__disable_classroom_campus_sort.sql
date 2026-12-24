-- ============================================================================
-- V212：教室列表「校区」列关闭表头排序（全量列表改走后端排序）
--
-- 背景：全量数组列表（page_json.paged=false）的表头排序改走后端协议后，
--       organization-classrooms 的第 1 列 campusId 标了 sortable=true，但
--       QueryDefinition.open(ClassroomEntity.class) 按安全边界把机构/校区范围列
--       （institutionId/campusId）排除出排序白名单，点它必然返回 400。
--       与 V200 关闭节次「适用校区」列排序同一处置：只关这一列的 sortable，
--       其余列（classroomCode/classroomName/roomType/floorNo/seatCapacity/status/
--       allowScheduling）都在开放白名单内，保持可排。
--
-- 归属：教室属于教培业务资源，只改 app 侧 organization-classrooms 这一行（V136 种的 1012），
--       无 core 双轨；不改写已提交的 V136，按「已提交迁移只追加」另起 V212。
--
-- 兼容自查：纯 DML；columns_json 只用 JSON_SET 改 $[0].sortable（其余列原样保留）；
--   无 DDL / CTE / 窗口函数 / IF() / PREPARE；WHERE 按唯一 (resource_code, deleted) 命中，
--   整脚本重放结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(`columns_json`, '$[0].sortable', FALSE)
WHERE `resource_code` = 'organization-classrooms'
  AND `deleted` = 0;
