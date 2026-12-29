-- ============================================================================
-- V235：关键字匹配字段显式进配置（keywordFields 配置即事实源）
--       （底座基线，须与底座侧 cornerstone/migration/V202 一字不差）
--
-- 背景：客户口径——关键字匹配哪些字段要显式体现在配置里，不能藏在代码注解中；
--       代码只做明确禁止（列不存在/非字符串列/加密未开模糊搜索/不开放列），
--       不再做范围缩小（@QueryField(keyword=true) 候选集对通用列表退役）。
--       通用列表（query_table 非空）的关键字匹配字段改由 query_json 里
--       field=keyword 控件的 keywordFields 声明：配置了什么就匹配什么，
--       未配置则关键字不生效（显式优先，不再回退注解候选集）。
--
-- 本脚本：给 3 个走通用列表的配置补 keywordFields，值按注解候选集时期
--       实际生效的字段写（行为不变，仅显式化）：
--   system-users-miniapp：username/displayName/phone（phone 加密有令牌列，放行）
--   system-organizations：orgCode/orgName
--   system-departments：deptCode/deptName
--
-- 写法：JSON_SEARCH 命中 field='keyword' 的元素路径，LEFT 剥掉尾部 6 字符
--       （'.field'）得到元素前缀，JSON_SET 插入 keywordFields 键（新键一律
--       JSON_SET，REPLACE/JSON_REPLACE 对不存在路径静默无效）；带「已有
--       keywordFields 则跳过」护栏，可整脚本重放。
--
-- 归属：sys_list_config 是底座表，本文件与底座侧
--   backend/cornerstone-core/src/main/resources/cornerstone/migration/V202__keyword_fields_config_driven.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数；WHERE 带命中 keyword 控件 +
--   尚无 keywordFields 两个守卫，已补过时整条跳过，可重放；无 DDL/CTE/
--   窗口函数/IF()/PREPARE。写后回读：灰度时核对三条配置的 keywordFields。
-- ============================================================================

UPDATE `sys_list_config`
SET `query_json` = JSON_SET(
        `query_json`,
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field'))) - 6),
               '.keywordFields'),
        JSON_ARRAY('username', 'displayName', 'phone')),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-users-miniapp'
  AND `deleted` = 0
  AND JSON_VALID(`query_json`)
  AND JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field') IS NOT NULL
  AND JSON_SEARCH(`query_json`, 'one', 'keywordFields', NULL, '$[*].keywordFields') IS NULL;

UPDATE `sys_list_config`
SET `query_json` = JSON_SET(
        `query_json`,
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field'))) - 6),
               '.keywordFields'),
        JSON_ARRAY('orgCode', 'orgName')),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`query_json`)
  AND JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field') IS NOT NULL
  AND JSON_SEARCH(`query_json`, 'one', 'keywordFields', NULL, '$[*].keywordFields') IS NULL;

UPDATE `sys_list_config`
SET `query_json` = JSON_SET(
        `query_json`,
        CONCAT(LEFT(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field')),
                    CHAR_LENGTH(JSON_UNQUOTE(JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field'))) - 6),
               '.keywordFields'),
        JSON_ARRAY('deptCode', 'deptName')),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0
  AND JSON_VALID(`query_json`)
  AND JSON_SEARCH(`query_json`, 'one', 'keyword', NULL, '$[*].field') IS NOT NULL
  AND JSON_SEARCH(`query_json`, 'one', 'keywordFields', NULL, '$[*].keywordFields') IS NULL;
