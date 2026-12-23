-- ============================================================================
-- V183：数据范围配置页面（应用侧镜像见 app 的 V210，两份内容须一字不差）
--
-- 用途：在「低代码配置」分组下新增「数据范围配置」页 (id=223)，
--       集中配置代码声明业务表与已登记动态表的行级数据范围维度绑定。
-- 口径：
--   1. 页面与后端接口沿用 system:dynamic-table:manage 权限码；
--   2. 先只授平台管理员角色（role_id=1），其他角色需要时在角色管理里勾选；
--   3. INSERT IGNORE + 显式 id，整脚本重放结果一致。
--
-- 生产兼容自查：纯 DML；未使用 CTE / 窗口函数 / IF() / MariaDB 方言。
-- ============================================================================

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (223, 'admin', 216, 'system_data_scope_configs', '数据范围配置', 'menu',
     '/system/data-scope-resources', 'system/data-scope-resources',
     'system:dynamic-table:manage', 'Lock', 60, 1, 'active',
     '配置代码声明业务表与动态表的行级数据范围维度绑定', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`)
VALUES (2230001, 1, 223, 0);
