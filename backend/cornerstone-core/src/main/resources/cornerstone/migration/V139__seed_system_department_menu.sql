-- ============================================================================
-- V139：部门管理页菜单（底座基线镜像）
--
-- 归属：系统设置 → 机构与权限（目录 id=12），排在组织架构（sort 5）之后。
--      页面 id 取 30（1~29 已占用），按钮 id 取 126（101~125 已占用），
--      sys_role_menu 用 2202 段。本文件须与教培侧 app/db/migration/V150 一字不差。
--
-- 口径：页面节点不挂权限码，可见性由子按钮 tenant:write 决定；先只授平台管理员，
--      机构管理员要维护自己的部门时再在角色授权里勾这一页。
--
-- 生产兼容自查：纯 DML，INSERT IGNORE + 显式 id，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (30, 'admin', 12, 'system_department', '部门管理', 'menu', '/system/departments', 'system/departments',
     NULL, 'office-building', 8, 1, 'active', '部门树维护', 0),
    (126, 'admin', 30, 'system_department_manage', '部门维护', 'button', NULL, NULL,
     'tenant:write', NULL, 10, 0, 'active', '新增/编辑/移动/删除部门所需权限', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (2202, 1, 30, 0),
    (2203, 1, 126, 0);
