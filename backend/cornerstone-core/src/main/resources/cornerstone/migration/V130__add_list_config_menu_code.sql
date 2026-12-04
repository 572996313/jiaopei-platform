-- ============================================================================
-- V130：底座基线补齐 sys_list_config.menu_code
--
-- 背景：列表配置按菜单归类需要「菜单页面 → 列表配置」的关联列，见本项目
--       db/migration/V141 的同名迁移。底座基线（V100 建表）没有这一列，
--       下游新项目启用 cornerstone/migration 后必须补上，否则实体字段落不了库。
--
-- 范围：只改表结构 + 回填底座自己种下的 6 条配置（用户/角色/系统参数/注册凭证/
--       文件/操作日志）。业务资源编码属于各项目自己的迁移，不进底座基线。
--
-- 兼容自查：普通 DDL + DML，无 CTE/窗口函数/IF()/PREPARE；
--          字符列显式 COLLATE=utf8mb4_unicode_ci，列带中文 COMMENT。
--          ALTER 不可重复执行，半实施失败时先注释 ALTER，再重跑 UPDATE（幂等）。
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
