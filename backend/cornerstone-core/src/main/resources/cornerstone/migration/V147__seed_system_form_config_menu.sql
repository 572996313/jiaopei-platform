-- ============================================================================
-- V158：表单配置管理页菜单（教培侧镜像，须与 cornerstone-core 的 V147 一字不差）
--
-- 归属：系统设置 → 低代码配置（目录 id=13），排在列表配置（sort 30）之后、
--      编号规则（sort 40）之前，sort 取 35。页面 id 取 159（页面段 1~30、130~158 已占用），
--      按钮 id 取 160（按钮段 101~126、130 以后已占用），sys_role_menu 用 2204 段。
--
-- 口径：页面节点不挂权限码，可见性由子按钮 system:form-config:manage 决定；
--      先只授平台管理员，其他角色需要维护表单时再在角色授权里勾这一页。
--
-- 生产兼容自查：纯 DML，INSERT IGNORE + 显式 id，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (159, 'admin', 13, 'system_form_configs', '表单配置', 'menu', '/system/form-configs',
     'system/form-configs', NULL, 'Document', 35, 1, 'active',
     '通用表单配置：详情、审批、跨资源编辑等多张表单的独立维护入口', 0),
    (160, 'admin', 159, 'system_form_configs_manage', '表单配置维护', 'button', NULL, NULL,
     'system:form-config:manage', NULL, 10, 0, 'active', '表单配置页增删改权限', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (2204, 1, 159, 0),
    (2205, 1, 160, 0);

UPDATE `sys_role`
SET `permission_codes` = CONCAT(`permission_codes`, ',system:form-config:manage')
WHERE `role_code` = 'PLATFORM_ADMIN'
  AND `deleted` = 0
  AND `permission_codes` IS NOT NULL
  AND `permission_codes` NOT LIKE '%system:form-config:manage%';
