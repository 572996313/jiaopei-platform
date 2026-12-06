-- ============================================================================
-- V137：组织架构页菜单（底座基线镜像）
--
-- 归属：系统设置 → 机构与权限（目录 id=12）。页面 id 取 29（1~28 已占用），
--      按钮 id 取 125（101~124 已占用）；sys_role_menu 用 2200 段（既有到 2100）。
--     本文件须与教培侧 app/db/migration/V148 一字不差。
--
-- 口径：页面节点本身不挂权限码，可见性由子按钮的 tenant:write 决定，与「机构资料」
--      （页面 id=8 + 按钮 108/114）保持同一套写法。组织树只授予平台管理员。
--
-- 生产兼容自查：纯 DML，INSERT IGNORE + 显式 id；唯一键 uk_sys_menu_code(menu_code)
--      与 uk_sys_role_menu(role_id, menu_id) 兜底，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (29, 'admin', 12, 'system_organization', '组织架构', 'menu', '/system/organizations', 'system/organizations',
     NULL, 'share', 5, 1, 'active', '组织层级树维护（平台管理员）', 0),
    (125, 'admin', 29, 'system_organization_manage', '组织架构维护', 'button', NULL, NULL,
     'tenant:write', NULL, 10, 0, 'active', '新增/编辑/移动组织节点所需权限', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (2200, 1, 29, 0),
    (2201, 1, 125, 0);
