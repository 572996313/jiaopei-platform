-- ============================================================================
-- V186：字典条目增加标签颜色字段（教培侧）
--
-- 背景：列表的标签颜色此前只写在 sys_list_config 的 tagTypeMap 里，改颜色必须
--       改列表配置；字典条目没有自己的默认颜色。本次给 sys_dict_item 增加
--       tag_type，作为「列级未配置时」的默认标签颜色。
--
-- 取值：primary / success / info / warning / danger（与 Element Plus 标签类型一致），
--       空表示该条目默认不渲染成标签，仍按纯文本展示。
--
-- 归属：sys_dict_item 是底座表，本文件须与核心侧
--       cornerstone-core/src/main/resources/cornerstone/migration/V169__add_dict_item_tag_type.sql
--       的 SQL 内容一字不差。
--
-- 生产兼容自查：
--   1) 普通 ALTER TABLE + ADD COLUMN，无 CTE/窗口函数/JSON_TABLE/IF()；
--   2) VARCHAR 显式 COLLATE（不随服务器默认排序规则漂移）；
--   3) 未使用 MariaDB 方言 IF NOT EXISTS；
--   4) 本脚本只加列，可重复执行前先确认列不存在；半实施失败时手工补执行本 ALTER 即可。
-- ============================================================================

ALTER TABLE `sys_dict_item`
    ADD COLUMN `tag_type` VARCHAR(16) COLLATE utf8mb4_unicode_ci NULL
        COMMENT '标签颜色(primary/success/info/warning/danger)，空表示不显示标签'
        AFTER `status`;
