-- 权限洞察页面：页面权限档案 + 权限解释器（只读）。
-- 归属「机构与权限」分组，排在权限码总览之后；默认授予平台管理员角色。
-- 与底座 cornerstone/migration/V181__add_permission_insight_menu.sql 保持同体。
INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (222, 'admin', 12, 'system_permission_insight', '权限洞察', 'menu', '/system/permission-insight',
     'system/permission-insight', NULL, 'View', 36, 1, 'active',
     '看每个页面被哪些权限层管着、某个账号在某个页面实际能看到什么', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`)
VALUES (2220001, 1, 222, 0);
