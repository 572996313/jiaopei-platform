-- V222: 手机号等联系方式改为确定性加密存储，并补齐模糊搜索令牌伴生列。
--
-- 落库格式：enc:v2:<base64(iv + ciphertext)>，由 SensitiveCipher.encryptDeterministic 生成；
-- 同一明文恒得同一密文，所以已有等值查询（4 处 .eq/.in(phone) 已改为传密文）与
-- teacher_phone_guard / parent_phone_guard 生成唯一键仍保持原语义。
-- 列宽从 VARCHAR(32) 扩到 VARCHAR(160)：32 字符明文密文约 87 字符，生成守卫键
-- 「19 位机构/学员 ID + # + 87」约 107 字符，160 足够。守卫列同步重建扩宽。
--
-- 伴生搜索列 *_search 为 JSON 数组，保存该值所有子串的哈希令牌（最多 32 字符）；
-- 通用列表的 contains / keyword 查询通过 JSON_CONTAINS(_search, JSON_QUOTE(HMAC(query)))
-- 实现模糊搜索，不暴露明文或令牌。存量行的加密与令牌由启动回填任务 SensitiveBackfillRunner
-- 幂等完成（SQL 迁移算不出 HMAC，不能只在 SQL 里做）。
--
-- 兼容自查：普通 DDL，无 CTE/窗口函数/MariaDB 方言；JSON 列无排序规则；
-- 先删旧守卫索引再重建，避免唯一键列类型修改时的 1553；执行失败按本文件尾部位置手工续跑。
-- 末段给已有列表配置的手机号列补 sensitiveDisplay=MASK，前端据此渲染小眼睛并默认脱敏。

-- ---------------------------------------------------------------------------
-- 一、扩宽手机号列（7 列）
-- ---------------------------------------------------------------------------

ALTER TABLE `sys_user_account`
    MODIFY COLUMN `phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '手机号(确定性加密存储)';

ALTER TABLE `sys_institution`
    MODIFY COLUMN `contact_phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(确定性加密存储)';

ALTER TABLE `jp_campus`
    MODIFY COLUMN `phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(确定性加密存储)';

ALTER TABLE `jp_teacher`
    MODIFY COLUMN `phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(确定性加密存储)';

ALTER TABLE `jp_student`
    MODIFY COLUMN `guardian_phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '监护人联系电话(确定性加密存储)';

ALTER TABLE `jp_student_parent`
    MODIFY COLUMN `parent_phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家长联系电话(确定性加密存储)',
    MODIFY COLUMN `alipay_phone` VARCHAR(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '支付宝绑定电话(确定性加密存储)';

-- ---------------------------------------------------------------------------
-- 二、新增模糊搜索令牌伴生列（7 列：与 7 个手机号列一一对应，学生家长表占两列）
-- ---------------------------------------------------------------------------

ALTER TABLE `sys_user_account`
    ADD COLUMN `phone_search` JSON NULL COMMENT '手机号模糊搜索令牌(HMAC子串数组)' AFTER `phone`;

ALTER TABLE `sys_institution`
    ADD COLUMN `contact_phone_search` JSON NULL COMMENT '联系电话模糊搜索令牌(HMAC子串数组)' AFTER `contact_phone`;

ALTER TABLE `jp_campus`
    ADD COLUMN `phone_search` JSON NULL COMMENT '联系电话模糊搜索令牌(HMAC子串数组)' AFTER `phone`;

ALTER TABLE `jp_teacher`
    ADD COLUMN `phone_search` JSON NULL COMMENT '联系电话模糊搜索令牌(HMAC子串数组)' AFTER `phone`;

ALTER TABLE `jp_student`
    ADD COLUMN `guardian_phone_search` JSON NULL COMMENT '监护人联系电话模糊搜索令牌(HMAC子串数组)' AFTER `guardian_phone`;

ALTER TABLE `jp_student_parent`
    ADD COLUMN `parent_phone_search` JSON NULL COMMENT '家长联系电话模糊搜索令牌(HMAC子串数组)' AFTER `parent_phone`,
    ADD COLUMN `alipay_phone_search` JSON NULL COMMENT '支付宝绑定电话模糊搜索令牌(HMAC子串数组)' AFTER `alipay_phone`;

-- ---------------------------------------------------------------------------
-- 三、重建教师/家长手机号防重守卫列（扩宽到 160）
-- ---------------------------------------------------------------------------

ALTER TABLE `jp_teacher`
    DROP INDEX `uk_jp_teacher_phone_guard`;

ALTER TABLE `jp_teacher`
    DROP COLUMN `teacher_phone_guard`;

ALTER TABLE `jp_teacher`
    ADD COLUMN `teacher_phone_guard` VARCHAR(160) COLLATE utf8mb4_unicode_ci
        GENERATED ALWAYS AS (
            CASE WHEN `deleted` = 0 AND `phone` IS NOT NULL
                THEN CONCAT_WS('#', `institution_id`, `phone`) END
        ) STORED COMMENT '教师手机号防重键(未删除且手机号非空时取值,软删墓碑与空手机号为 NULL)',
    ADD UNIQUE KEY `uk_jp_teacher_phone_guard` (`teacher_phone_guard`);

ALTER TABLE `jp_student_parent`
    DROP INDEX `uk_jp_student_parent_phone_guard`;

ALTER TABLE `jp_student_parent`
    DROP COLUMN `parent_phone_guard`;

ALTER TABLE `jp_student_parent`
    ADD COLUMN `parent_phone_guard` VARCHAR(160) COLLATE utf8mb4_unicode_ci
        GENERATED ALWAYS AS (
            CASE WHEN `deleted` = 0 AND `parent_phone` IS NOT NULL
                THEN CONCAT_WS('#', `student_id`, `parent_phone`) END
        ) STORED COMMENT '家长手机号防重键(未删除且手机号非空时取值,软删墓碑与空手机号为 NULL)',
    ADD UNIQUE KEY `uk_jp_student_parent_phone_guard` (`parent_phone_guard`);

-- ---------------------------------------------------------------------------
-- 四、存量列表配置：为手机号列补敏感展示方式（MASK=脱敏展示，可点小眼睛查看）
-- 只改这些列表资源（列对应的实体字段确为敏感加密字段），避免误伤低代码配置里同名的普通字段
-- （如 crm-customer-follow.phone 没标 @SensitiveField，硬配 MASK 会让小眼睛点了也看不了明文）。
-- ---------------------------------------------------------------------------

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'phone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE `resource_code` IN ('system-users', 'system-users-miniapp', 'education-teachers', 'organization-campuses')
  AND JSON_SEARCH(`columns_json`, 'one', 'phone', NULL, '$[*].prop') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'guardianPhone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE `resource_code` = 'education-students'
  AND JSON_SEARCH(`columns_json`, 'one', 'guardianPhone', NULL, '$[*].prop') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'contactPhone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE `resource_code` = 'system-organizations'
  AND JSON_SEARCH(`columns_json`, 'one', 'contactPhone', NULL, '$[*].prop') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'parentPhone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE `resource_code` = 'education-students'
  AND JSON_SEARCH(`columns_json`, 'one', 'parentPhone', NULL, '$[*].prop') IS NOT NULL;

UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(
        `columns_json`,
        CONCAT(REPLACE(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'alipayPhone', NULL, '$[*].prop')), '.prop', ''), '.sensitiveDisplay'),
        'MASK')
WHERE `resource_code` = 'education-students'
  AND JSON_SEARCH(`columns_json`, 'one', 'alipayPhone', NULL, '$[*].prop') IS NOT NULL;
