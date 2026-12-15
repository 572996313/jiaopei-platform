-- ============================================================================
-- V172：内置字典条目回填默认标签颜色（底座基线镜像）
--
-- 目的：V169 给 sys_dict_item 加了 tag_type 后，把底座字典的默认颜色回填，
--       保证「字典作默认、列表配置可覆盖」上线时视觉零变化。
--       只填当前 tag_type 为空的行，现场手工改过的颜色不会被覆盖。
--
-- 覆盖：common_status、user_status（底座只持有这两组状态字典）。
--       学员/教师状态等业务字典在教培侧 V189 回填。
--
-- 归属：本文件须与教培侧
--       backend/app/src/main/resources/db/migration/V189__seed_dict_item_tag_types.sql
--       中的底座部分保持一致；教培侧额外覆盖了业务状态字典。
--
-- 生产兼容自查：纯 DML + CASE，无 CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE；
--   整脚本重放幂等（只更新 tag_type IS NULL 的行）。
-- ============================================================================

UPDATE `sys_dict_item` i
JOIN `sys_dict_type` t ON t.`id` = i.`type_id`
SET i.`tag_type` = CASE
        WHEN t.`type_code` = 'common_status' AND i.`item_value` = 'active' THEN 'success'
        WHEN t.`type_code` = 'common_status' AND i.`item_value` = 'disabled' THEN 'info'
        WHEN t.`type_code` = 'user_status' AND i.`item_value` = 'active' THEN 'success'
        WHEN t.`type_code` = 'user_status' AND i.`item_value` = 'disabled' THEN 'info'
        WHEN t.`type_code` = 'user_status' AND i.`item_value` = 'pending_activation' THEN 'warning'
        ELSE i.`tag_type`
    END
WHERE t.`type_code` IN ('common_status', 'user_status')
  AND i.`tag_type` IS NULL;
