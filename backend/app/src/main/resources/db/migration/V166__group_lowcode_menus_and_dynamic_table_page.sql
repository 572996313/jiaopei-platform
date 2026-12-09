-- ============================================================================
-- V166：低代码菜单分组与动态表登记页（底座侧镜像见 cornerstone-core 的 V155，两份内容须一字不差）
--
-- 背景：列表配置 / 表单配置 / 菜单管理 / 数据源配置原先分散在
--       「机构与权限」「配置中心」下，页面维护入口不集中。
--       本脚本新建顶层目录「低代码配置」(id=216)，把上述页面挂进去，
--       并新增「动态表登记」页 (id=217，对应 /system/dynamic-tables)。
--
-- 口径：
--   1. 只改 parent_id / sort_no，不重建已有菜单；页面授权按 menu_id 保留，
--      不因父级变化失效。
--   2. 新目录与动态表登记页先只授平台管理员（role_id=1），
--      其他角色需要时在「角色管理」里勾选。
--   3. 动态表登记页权限码 system:dynamic-table:manage，与后端接口一致。
--
-- 生产兼容自查：纯 DML；INSERT IGNORE + 显式 id，UPDATE 按 menu_code 幂等，
-- 整脚本重放结果一致；未使用 CTE / 窗口函数 / MariaDB 方言。
-- ============================================================================

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (216, 'admin', NULL, 'system_lowcode', '低代码配置', 'catalog', NULL, NULL, NULL, 'SetUp',
     125, 1, 'active',
     '低代码相关页面统一入口：列表配置、表单配置、菜单管理、数据源配置、动态表登记', 0),
    (217, 'admin', 216, 'system_dynamic_tables', '动态表登记', 'menu',
     '/system/dynamic-tables', 'system/dynamic-tables', 'system:dynamic-table:manage', 'Grid',
     50, 1, 'active',
     '把已建好的物理表登记给通用单表接口；登记后即可用列表配置搭建页面', 0);

UPDATE `sys_menu` SET `parent_id` = 216, `sort_no` = 10
WHERE `menu_code` = 'system_list_configs' AND `menu_type` = 'menu' AND `deleted` = 0;

UPDATE `sys_menu` SET `parent_id` = 216, `sort_no` = 20
WHERE `menu_code` = 'system_form_configs' AND `menu_type` = 'menu' AND `deleted` = 0;

UPDATE `sys_menu` SET `parent_id` = 216, `sort_no` = 30
WHERE `menu_code` = 'system_menus' AND `menu_type` = 'menu' AND `deleted` = 0;

UPDATE `sys_menu` SET `parent_id` = 216, `sort_no` = 40
WHERE `menu_code` = 'system_data_sources' AND `menu_type` = 'menu' AND `deleted` = 0;

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (7204, 1, 216, 0),
    (7205, 1, 217, 0);
