-- V172：字典类型增加分类
--
-- 背景：字典类型随业务板块增长，管理页需要按业务域分组、快速检索；条目本身不多，
--   增长压力集中在「类型」这一侧。分类先按现有菜单目录回填，值为展示文本、允许为空，
--   底座不预置任何行业分类（行业词表守护见 AGENTS「底座边界」）。
--
-- 双轨：底座「从零建库」路径同步新增 cornerstone/migration/V161__add_dict_type_category.sql，
--   两份 ALTER 一字不差；本文件额外回填本项目已种下的业务字典类型分类。
--
-- 兼容自查：普通 DDL；显式 COLLATE=utf8mb4_unicode_ci；无 CTE、窗口函数、JSON_TABLE、
--   IF( 函数、PREPARE；不建索引、不改既有列；回填均带 category IS NULL，可重复执行。
--   唯一注意：脚本重放时 ALTER 会报 1060（列已存在），属预期半实施状态，按脚本尾部说明续跑。
--
-- 半实施恢复：若 ALTER 已成功、后续 UPDATE 失败，手工补跑下列 UPDATE 即可；
--   若 Flyway 记录失败，按 AGENTS「生产修复流程」删失败行后重启重放。

ALTER TABLE `sys_dict_type`
    ADD COLUMN `category` VARCHAR(64) COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL
        COMMENT '字典分类(展示文本,可空;用于管理页按业务域归类)' AFTER `type_name`;

UPDATE `sys_dict_type` SET `category` = '系统通用' WHERE `type_code` = 'common_status' AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '组织与场地' WHERE `type_code` IN ('campus_type', 'room_type') AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '学员与班级' WHERE `type_code` IN ('student_status', 'parent_relation', 'enrollment_channel', 'gender') AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '教师人事' WHERE `type_code` IN ('teacher_status', 'teacher_role', 'employment_type') AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '排课与教学' WHERE `type_code` IN ('term_season', 'teaching_method', 'slot_type') AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '收费与财务' WHERE `type_code` = 'fee_payment_method' AND `category` IS NULL;
UPDATE `sys_dict_type` SET `category` = '消息与事项' WHERE `type_code` IN ('announcement_type', 'message_category') AND `category` IS NULL;

-- 未在以上清单内的类型（运维后续手工新建）保持 NULL，页面归入「未分类」。
