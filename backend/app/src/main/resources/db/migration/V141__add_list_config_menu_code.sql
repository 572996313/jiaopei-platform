-- ============================================================================
-- V141：列表配置关联菜单（sys_list_config 增加 menu_code）
--
-- 背景：列表配置页原先是一张扁平表，看不出每条配置对应哪个菜单页面，也看不出哪些
--       菜单页面还没有接入可配置列表。给 sys_list_config 加一列 menu_code，按
--       sys_menu.menu_code 建立「菜单页面 → 列表配置」的多对一关系：
--       一个菜单页面可以有多条配置（如「校区与学期」同时挂 organization-campuses
--       与 organization-terms），所以 menu_code 不建唯一键。
--
-- 归属：sys_menu / sys_list_config 都是底座表，列结构与底座基线保持一致；
--       下面的回填只作用于本项目已有的 16 条配置，业务资源编码不进底座基线。
--
-- 兼容自查：普通 DDL + DML，无 CTE/窗口函数/IF()/PREPARE；
--          字符列显式 COLLATE=utf8mb4_unicode_ci，列带中文 COMMENT。
--          ALTER 不可重复执行（重复跑会报列已存在）；半实施失败时先注释掉
--          ALTER，再重跑下面的 UPDATE（UPDATE 带 menu_code IS NULL 条件，幂等）。
-- ============================================================================

ALTER TABLE `sys_list_config`
    ADD COLUMN `menu_code` varchar(64) COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL
        COMMENT '关联菜单编码(对应 sys_menu.menu_code,一个菜单可关联多条列表配置)' AFTER `resource_name`;

UPDATE `sys_list_config` SET `menu_code` = 'system_users'
    WHERE `resource_code` = 'system-users' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'system_roles'
    WHERE `resource_code` = 'system-roles' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'system_config'
    WHERE `resource_code` = 'system-configs' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'system_invitations'
    WHERE `resource_code` = 'system-invitations' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'system_file'
    WHERE `resource_code` = 'system-files' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'system_oper_log'
    WHERE `resource_code` = 'system-operlogs' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'announcement_center'
    WHERE `resource_code` = 'education-announcements' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'education_students'
    WHERE `resource_code` = 'education-students' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'education_teachers'
    WHERE `resource_code` = 'education-teachers' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'education_courses'
    WHERE `resource_code` = 'education-courses' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'education_class_types'
    WHERE `resource_code` = 'education-class-types' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'education_fee_items'
    WHERE `resource_code` = 'education-fee-items' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'organization_classrooms'
    WHERE `resource_code` = 'organization-classrooms' AND `menu_code` IS NULL;
-- 「校区与学期」是同一个菜单页面下的两条配置
UPDATE `sys_list_config` SET `menu_code` = 'organization_campus'
    WHERE `resource_code` = 'organization-campuses' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'organization_campus'
    WHERE `resource_code` = 'organization-terms' AND `menu_code` IS NULL;
UPDATE `sys_list_config` SET `menu_code` = 'organization_time_slot_list'
    WHERE `resource_code` = 'organization-time-slots' AND `menu_code` IS NULL;
