-- V161：字典类型增加分类（底座双轨脚本）
--
-- 与教培侧 backend/app/src/main/resources/db/migration/V172__add_dict_type_category.sql
-- 的 ALTER 语句一字不差；底座基线不种行业分类，只回填底座自己种下的 common_status。
-- 下游如已有自定义分类，需在自己的迁移里追加，不要改这份基线之后的已发布脚本。
--
-- 兼容自查：普通 DDL；显式 COLLATE=utf8mb4_unicode_ci；无 CTE、窗口函数、JSON_TABLE、
--   IF( 函数、PREPARE；不改既有列；回填带 category IS NULL，可重复执行。

ALTER TABLE `sys_dict_type`
    ADD COLUMN `category` VARCHAR(64) COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL
        COMMENT '字典分类(展示文本,可空;用于管理页按业务域归类)' AFTER `type_name`;

UPDATE `sys_dict_type` SET `category` = '系统通用' WHERE `type_code` = 'common_status' AND `category` IS NULL;
