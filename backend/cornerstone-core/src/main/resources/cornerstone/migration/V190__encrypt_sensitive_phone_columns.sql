-- V190: 底座基线手机号字段改为确定性加密存储 + 模糊搜索令牌伴生列（与教培 V222 对齐）。
--
-- 仅覆盖 core jar 自有基线里的表：sys_user_account.phone、sys_institution.contact_phone。
-- 教培存量库不启用 cornerstone/migration，这些表的同构迁移在 app V222；新项目走基线时由本脚本补齐。
-- 落库格式、列宽与搜索列语义同 V222；存量明文加密与令牌生成由 SensitiveBackfillRunner 启动回填。
-- 兼容自查：普通 DDL，无 CTE/窗口函数/MariaDB 方言；JSON 列无排序规则。

ALTER TABLE `sys_user_account`
    MODIFY COLUMN `phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '手机号(确定性加密存储)',
    ADD COLUMN `phone_search` JSON NULL COMMENT '手机号模糊搜索令牌(HMAC子串数组)' AFTER `phone`;

ALTER TABLE `sys_institution`
    MODIFY COLUMN `contact_phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(确定性加密存储)',
    ADD COLUMN `contact_phone_search` JSON NULL COMMENT '联系电话模糊搜索令牌(HMAC子串数组)' AFTER `contact_phone`;

-- 基线种子里的用户相关列表（V101 用户管理、V145 小程序用户）也补敏感展示方式
UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'phone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE JSON_SEARCH(`columns_json`, 'one', 'phone', NULL, '$[*].prop') IS NOT NULL;
