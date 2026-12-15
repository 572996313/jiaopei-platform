-- ============================================================================
-- V190：字典条目管理增加「标签颜色」列与表单字段（教培侧）
--
-- 背景：V186 给 sys_dict_item 加了 tag_type，字典管理页需要能看见、能维护。
--   条目列表加一列颜色（按值渲染成标签），条目弹窗加一个可清空的颜色下拉。
--
-- 写法说明：
--   1) 按 JSON_SEARCH 找到 status 列 / itemValue 字段的位置再插入，不写死下标；
--      V140/V151 等历史脚本已经证明现场列顺序会漂移；
--   2) JSON_SEARCH 守卫 tagType 是否已存在，整脚本重放不会重复插入；
--   3) 颜色仍以字典条目为默认，列表配置的 tagTypeMap 继续作为页面级覆盖。
--
-- 归属：sys_list_config / sys_form_config 都是底座表，字典管理又是底座页面，
--   本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V173__dict_items_tag_type_config.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数（JSON_SEARCH/JSON_ARRAY_INSERT/JSON_OBJECT），
--   无 CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
--   半实施失败处理：从失败语句起重跑即可，tagType 守卫会让已插入的列/字段保持不动。
-- ============================================================================

-- 1) 条目列表：在 status 列前插入「颜色」列
SET @status_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'status', NULL, '$[*].prop'))
    FROM `sys_list_config` WHERE `resource_code` = 'system-dict-items' AND `deleted` = 0 LIMIT 1
);
SET @status_idx = CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(@status_path, '[', -1), ']', 1) AS UNSIGNED);

UPDATE `sys_list_config`
SET `columns_json` = JSON_ARRAY_INSERT(
        `columns_json`,
        CONCAT('$[', @status_idx, ']'),
        JSON_OBJECT(
            'prop', 'tagType',
            'label', '颜色',
            'width', 90,
            'type', 'map',
            'valueMap', JSON_OBJECT(
                'primary', '主色',
                'success', '成功',
                'info', '信息',
                'warning', '警告',
                'danger', '危险'
            ),
            'tagTypeMap', JSON_OBJECT(
                'primary', 'primary',
                'success', 'success',
                'info', 'info',
                'warning', 'warning',
                'danger', 'danger'
            )
        ))
WHERE `resource_code` = 'system-dict-items' AND `deleted` = 0
  AND @status_path IS NOT NULL
  AND JSON_SEARCH(`columns_json`, 'one', 'tagType', NULL, '$[*].prop') IS NULL;

-- 2) 条目弹窗：在 itemValue 后插入「标签颜色」下拉
SET @value_path = (
    SELECT JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'itemValue', NULL, '$.fields[*].field'))
    FROM `sys_form_config` WHERE `form_key` = 'system-dict-items:dialog' AND `deleted` = 0 LIMIT 1
);
SET @value_idx = CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(@value_path, '[', -1), ']', 1) AS UNSIGNED);

UPDATE `sys_form_config`
SET `config_json` = JSON_ARRAY_INSERT(
        `config_json`,
        CONCAT('$.fields[', @value_idx + 1, ']'),
        JSON_OBJECT(
            'field', 'tagType',
            'label', '标签颜色',
            'type', 'select',
            'clearable', TRUE,
            'placeholder', '留空表示不显示标签',
            'options', JSON_ARRAY(
                JSON_OBJECT('label', '主色', 'value', 'primary'),
                JSON_OBJECT('label', '成功', 'value', 'success'),
                JSON_OBJECT('label', '信息', 'value', 'info'),
                JSON_OBJECT('label', '警告', 'value', 'warning'),
                JSON_OBJECT('label', '危险', 'value', 'danger')
            )
        ))
WHERE `form_key` = 'system-dict-items:dialog' AND `deleted` = 0
  AND @value_path IS NOT NULL
  AND JSON_SEARCH(`config_json`, 'one', 'tagType', NULL, '$.fields[*].field') IS NULL;
