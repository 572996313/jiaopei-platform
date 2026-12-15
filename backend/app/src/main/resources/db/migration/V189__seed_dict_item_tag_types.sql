-- ============================================================================
-- V189：内置字典条目回填默认标签颜色（教培侧）
--
-- 目的：V186 给 sys_dict_item 加了 tag_type 后，把现有列表配置里已经在用的颜色
--       回填到字典条目，保证「字典作默认、列表配置可覆盖」上线时视觉零变化。
--       只填当前 tag_type 为空的行，现场手工改过的颜色不会被覆盖。
--
-- 覆盖：common_status、user_status、student_status、teacher_status。
--       其它业务字典暂不配颜色，仍按纯文本展示，后续可在字典管理页逐条设置。
--
-- 归属：common_status / user_status 是底座字典，core 侧 V172 同步这两组；
--       学员/教师状态只在教培侧，不要求 core 镜像。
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
        WHEN t.`type_code` = 'student_status' AND i.`item_value` IN ('studying', 'withdrawn') THEN 'info'
        WHEN t.`type_code` = 'student_status' AND i.`item_value` = 'suspended' THEN 'warning'
        WHEN t.`type_code` = 'student_status' AND i.`item_value` = 'graduated' THEN 'success'
        WHEN t.`type_code` = 'teacher_status' AND i.`item_value` = 'active' THEN 'success'
        WHEN t.`type_code` = 'teacher_status' AND i.`item_value` = 'suspended' THEN 'warning'
        WHEN t.`type_code` = 'teacher_status' AND i.`item_value` = 'left' THEN 'info'
        ELSE i.`tag_type`
    END
WHERE t.`type_code` IN ('common_status', 'user_status', 'student_status', 'teacher_status')
  AND i.`tag_type` IS NULL;
